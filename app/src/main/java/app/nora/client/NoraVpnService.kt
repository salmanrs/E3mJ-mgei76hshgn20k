package app.nora.client

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.TrafficStats
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import libXray.DialerController
import libXray.LibXray
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

class NoraVpnService : VpnService() {
    private val executor = Executors.newSingleThreadExecutor()
    private val statsHandler = Handler(Looper.getMainLooper())
    private var tunnel: ParcelFileDescriptor? = null
    @Volatile private var stopping = false
    @Volatile private var externalCore: CoreSession? = null
    private var sessionStartedAt = 0L
    private var rxBaseline: Long? = null
    private var txBaseline: Long? = null

    private val sessionStatsSampler = object : Runnable {
        override fun run() {
            if (sessionStartedAt == 0L) return
            if (externalCore?.isAlive == false) {
                stopConnection()
                NoraState.update(VpnStatus.ERROR, message = serviceText("هستهٔ اتصال متوقف شد.", "The connection core stopped."))
                return
            }
            sampleSessionStats()
            statsHandler.postDelayed(this, 1_000L)
        }
    }

    private val dialerController = object : DialerController {
        override fun protectFd(fd: Long): Boolean = this@NoraVpnService.protect(fd.toInt())
    }

    override fun onCreate() {
        super.onCreate()
        NoraState.protectSocket = { socket -> protect(socket) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopConnection()
            return START_NOT_STICKY
        }

        val outbound = intent?.getStringExtra(EXTRA_OUTBOUND_JSON)
        val profileName = intent?.getStringExtra(EXTRA_PROFILE_NAME)
        val proxyOnly = intent?.getBooleanExtra(EXTRA_PROXY_ONLY, false) ?: false
        val splitMode = intent?.getStringExtra(EXTRA_SPLIT_MODE) ?: "all"
        val splitPackages = intent?.getStringArrayListExtra(EXTRA_SPLIT_PACKAGES).orEmpty()
        val socksPort = intent?.getIntExtra(EXTRA_SOCKS_PORT, 10808)?.coerceIn(1024, 65535) ?: 10808
        if (outbound.isNullOrBlank()) {
            NoraState.update(VpnStatus.ERROR, message = serviceText("پروفایلی برای اتصال انتخاب نشده است.", "No profile is selected."))
            stopSelf(startId)
            return START_NOT_STICKY
        }
        startConnection(outbound, profileName ?: "نورا", proxyOnly, splitMode, splitPackages, socksPort)
        return START_STICKY
    }

    private fun startConnection(
        outboundJson: String,
        profileName: String,
        proxyOnly: Boolean,
        splitMode: String,
        splitPackages: List<String>,
        socksPort: Int
    ) {
        if (NoraState.status.value == VpnStatus.CONNECTED ||
            NoraState.status.value == VpnStatus.CONNECTING
        ) return

        stopping = false
        NoraState.update(VpnStatus.CONNECTING, profileName)
        startForegroundCompat(buildNotification(if (proxyOnly) {
            serviceText("در حال راه‌اندازی پراکسی محلی", "Starting local proxy")
        } else serviceText("در حال اتصال", "Connecting")))

        executor.execute {
            try {
                val outbound = JSONObject(outboundJson)
                val core = ProfileCore.forOutbound(outbound)
                val coreOutbound = if (core == ProfileCore.XRAY) outbound else {
                    CoreProcess.start(this, outbound) { stopping }.also { externalCore = it }.bridgeOutbound
                }
                if (stopping) return@execute
                if (!proxyOnly) {
                    tunnel = establishTunnel(splitMode, splitPackages, core != ProfileCore.XRAY)
                }
                if (stopping) return@execute

                LibXray.registerDialerController(dialerController)
                if (!proxyOnly) LibXray.setDNS(dialerController, "1.1.1.1:53")
                val xrayJson = createXrayConfig(coreOutbound.toString(), tunnel?.fd, proxyOnly, socksPort,
                    dnsThroughTcp = core.isDnsTcp && !proxyOnly)
                val result = invoke("runXray", JSONObject().put("xrayJson", xrayJson))
                if (stopping) return@execute
                if (!result.optBoolean("success")) {
                    throw IllegalStateException(serviceText("هستهٔ اتصال اجرا نشد.", "The connection engine could not start."))
                }
                NoraState.update(VpnStatus.CONNECTED, profileName)
                startSessionStats()
                updateNotification(
                    if (proxyOnly) serviceText("SOCKS5 در 127.0.0.1:", "SOCKS5 on 127.0.0.1:") + socksPort
                    else serviceText("متصل به ", "Connected to ") + profileName
                )
            } catch (error: Exception) {
                if (stopping) return@execute
                finishSessionStats()
                NoraState.update(
                    VpnStatus.ERROR,
                    message = error.message?.take(180) ?: serviceText("اتصال برقرار نشد.", "Connection failed.")
                )
                closeExternalCore()
                closeTunnel()
                stopForegroundCompat()
                stopSelf()
            }
        }
    }

    private fun establishTunnel(splitMode: String, splitPackages: List<String>, external: Boolean): ParcelFileDescriptor {
        val builder = Builder()
            .setSession("Nora VPN")
            .setMtu(1500)
            .addAddress("10.13.0.1", 30)
            .addRoute("0.0.0.0", 0)
            .addAddress("fdfe:dcba:9876::1", 126)
            .addRoute("::", 0)
            .addDnsServer("1.1.1.1")

        if (external && splitMode != "include") builder.addDisallowedApplication(packageName)
        if (splitMode == "include" || splitMode == "exclude") {
            var applied = 0
            for (app in splitPackages.distinct()) {
                if (external && app == packageName) continue
                try {
                    if (splitMode == "include") builder.addAllowedApplication(app)
                    else builder.addDisallowedApplication(app)
                    applied++
                } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
                    // Keep the preference if the app is installed again.
                }
            }
            if (splitMode == "include" && applied == 0) {
                error(serviceText("دست‌کم یک برنامهٔ نصب‌شده برای تونل انتخاب کن.", "Choose at least one installed app for the tunnel."))
            }
        }
        return builder.establish()
            ?: error(serviceText("اندروید نتوانست تونل VPN را بسازد.", "Android could not create the VPN tunnel."))
    }

    private fun createXrayConfig(
        outboundJson: String, tunFd: Int?, proxyOnly: Boolean, socksPort: Int, dnsThroughTcp: Boolean
    ): String {
        val outbound = JSONObject(outboundJson)
        applyMuxPreference(outbound)
        if (NoraPreferences.fragmentEnabled) applyFragmentPreference(outbound)
        val outboundTag = "nora-active"
        outbound.put("tag", outboundTag)

        val inboundTag = if (proxyOnly) "nora-socks" else "nora-tun"
        val inbound = if (proxyOnly) {
            JSONObject()
                .put("listen", "127.0.0.1")
                .put("port", socksPort)
                .put("protocol", "socks")
                .put("tag", inboundTag)
                .put("settings", JSONObject().put("auth", "noauth").put("udp", true))
        } else {
            val inboundSettings = JSONObject()
                .put("name", "nora-tun")
                .put("mtu", 1500)
            JSONObject()
                .put("port", 0)
                .put("protocol", "tun")
                .put("tag", inboundTag)
                .put("settings", inboundSettings)
        }

        val countries = NoraPreferences.directCountries
        val env = JSONObject()
        if (countries.isNotEmpty()) {
            env.put("xray.location.asset", CountryRouting.installAssets(this).absolutePath)
            inbound.put("sniffing", JSONObject()
                .put("enabled", true)
                .put("routeOnly", true)
                .put("destOverride", JSONArray(listOf("http", "tls", "quic"))))
        }
        val rules = CountryRouting.xrayRules(countries, inboundTag)

        val outbounds = JSONArray()
            .put(outbound)
            .put(
                JSONObject()
                    .put("tag", "direct")
                    .put("protocol", "freedom")
                    .put("settings", JSONObject())
            )
        val dns = JSONObject()
        if (dnsThroughTcp) {
            // DNS tunnel cores carry TCP streams. Send the VPN DNS request as HTTPS through SOCKS.
            outbounds.put(JSONObject().put("tag", "nora-dns-handler").put("protocol", "dns"))
            rules.put(JSONObject().put("type", "field").put("inboundTag", JSONArray().put(inboundTag))
                .put("port", "53").put("outboundTag", "nora-dns-handler"))
            dns.put("tag", "nora-dns-client").put("servers", JSONArray().put("https://1.1.1.1/dns-query"))
            rules.put(JSONObject().put("type", "field")
                .put("inboundTag", JSONArray().put("nora-dns-client")).put("outboundTag", outboundTag))
        } else {
            dns.put("servers", JSONArray().put("1.1.1.1").put("8.8.8.8"))
        }
        val routeRule = JSONObject()
            .put("type", "field")
            .put("inboundTag", JSONArray().put(inboundTag))
            .put("outboundTag", outboundTag)

        val config = JSONObject()
            .put("log", JSONObject().put("loglevel", "warning"))
            .put("inbounds", JSONArray().put(inbound))
            .put("outbounds", outbounds)
            .put("routing", JSONObject().put("rules", rules.put(routeRule)))
            .put("dns", dns)
        if (!proxyOnly && tunFd != null) {
            env.put("xray.tun.fd", tunFd.toString())
        }
        if (env.length() > 0) config.put("env", env)
        return config.toString()
    }

    private fun applyMuxPreference(outbound: JSONObject) {
        if (!NoraPreferences.muxEnabled) return

        val protocol = outbound.optString("protocol").lowercase()
        val stream = outbound.optJSONObject("streamSettings")
        val network = stream?.optString("network").orEmpty().lowercase()
        val unsupportedNetworks = setOf("grpc", "xhttp", "hysteria", "masque", "wireguard")
        val isVision = protocol == "vless" && runCatching {
            val users = outbound.optJSONObject("settings")
                ?.optJSONArray("vnext")?.optJSONObject(0)
                ?.optJSONArray("users")
            users?.optJSONObject(0)?.optString("flow").orEmpty().contains("vision", ignoreCase = true)
        }.getOrDefault(false)
        val supportedProtocol = protocol in setOf("vless", "vmess", "shadowsocks", "trojan", "http", "socks")

        if (!supportedProtocol || network in unsupportedNetworks || isVision) {
            outbound.remove("mux")
            return
        }

        outbound.put(
            "mux",
            JSONObject()
                .put("enabled", true)
                .put("concurrency", NoraPreferences.muxConcurrency.coerceIn(1, 64))
        )
    }

    private fun applyFragmentPreference(outbound: JSONObject) {
        val stream = outbound.optJSONObject("streamSettings") ?: return
        val security = stream.optString("security").lowercase()
        val network = stream.optString("network").lowercase()
        if (security !in setOf("tls", "reality") || network in setOf("hysteria", "masque")) return

        val packets = if (security == "reality" && NoraPreferences.fragmentPackets == "tlshello") {
            "1-3"
        } else {
            NoraPreferences.fragmentPackets
        }
        val length = validatedRange(NoraPreferences.fragmentLength, "50-100", 1, 65535)
        val delay = validatedRange(NoraPreferences.fragmentDelay, "10-20", 0, 1000)
        val settings = JSONObject()
            .put("packets", packets)
            .put("lengths", JSONArray().put(length))
            .put("delays", JSONArray().put(delay))
            .put("length", length)
            .put("delay", delay)
            .put("maxSplit", 10)
        val fragment = JSONObject().put("type", "fragment").put("settings", settings)
        val finalmask = stream.optJSONObject("finalmask") ?: JSONObject()
        val tcpMasks = stream.optJSONObject("finalmask")?.optJSONArray("tcp") ?: JSONArray()
        val replaced = JSONArray()
        var didReplace = false
        for (index in 0 until tcpMasks.length()) {
            val mask = tcpMasks.optJSONObject(index)
            if (!didReplace && mask?.optString("type") == "fragment") {
                replaced.put(fragment)
                didReplace = true
            } else {
                replaced.put(tcpMasks.get(index))
            }
        }
        if (!didReplace) replaced.put(fragment)
        finalmask.put("tcp", replaced)
        stream.put("finalmask", finalmask)
        outbound.put("streamSettings", stream)
    }

    private fun validatedRange(value: String, fallback: String, min: Int, max: Int): String {
        val parts = value.trim().split('-')
        if (parts.size !in 1..2) return fallback
        if (parts.any { it.isBlank() }) return fallback
        val first = parts[0].toIntOrNull() ?: return fallback
        val last = parts.getOrNull(1)?.toIntOrNull() ?: first
        return if (first in min..max && last in min..max && first <= last) value.trim() else fallback
    }

    private fun invoke(method: String, payload: JSONObject = JSONObject()): JSONObject {
        val request = JSONObject()
            .put("apiVersion", 3)
            .put("method", method)
            .put("payload", payload)
        return JSONObject(LibXray.invoke(request.toString()))
    }

    private fun stopConnection() {
        if (stopping) return
        stopping = true
        finishSessionStats()
        NoraState.update(VpnStatus.DISCONNECTED)
        executor.execute {
            runCatching { invoke("stopXray") }
            runCatching { LibXray.resetDNS() }
            closeExternalCore()
            closeTunnel()
            stopForegroundCompat()
            stopSelf()
        }
    }

    private fun buildNotification(text: String): Notification {
        val channelId = "nora_vpn_status"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(channelId) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        channelId,
                        getString(R.string.vpn_notification_title),
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
        }

        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, NoraVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle(serviceText(getString(R.string.vpn_notification_title), "Nora is active"))
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, serviceText("قطع اتصال", "Disconnect"), stopIntent)
            .build()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun serviceText(persian: String, english: String): String =
        if (NoraPreferences.language == "en") english else persian

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun closeExternalCore() {
        val core = externalCore
        externalCore = null
        runCatching { core?.close() }
    }

    private fun closeTunnel() {
        runCatching { tunnel?.close() }
        tunnel = null
    }

    private fun startSessionStats() {
        statsHandler.removeCallbacks(sessionStatsSampler)
        sessionStartedAt = SystemClock.elapsedRealtime()
        rxBaseline = TrafficStats.getUidRxBytes(applicationInfo.uid).takeIf { it >= 0L }
        txBaseline = TrafficStats.getUidTxBytes(applicationInfo.uid).takeIf { it >= 0L }
        NoraState.updateSessionStats(
            ConnectionSessionStats(
                active = true,
                hasSession = true,
                elapsedMillis = 0L,
                downloadedBytes = if (rxBaseline == null) null else 0L,
                uploadedBytes = if (txBaseline == null) null else 0L
            )
        )
        statsHandler.post(sessionStatsSampler)
    }

    private fun sampleSessionStats(): ConnectionSessionStats {
        val now = SystemClock.elapsedRealtime()
        val rxNow = TrafficStats.getUidRxBytes(applicationInfo.uid)
        val txNow = TrafficStats.getUidTxBytes(applicationInfo.uid)
        val stats = ConnectionSessionStats(
            active = true,
            hasSession = true,
            elapsedMillis = (now - sessionStartedAt).coerceAtLeast(0L),
            downloadedBytes = trafficDelta(rxNow, rxBaseline),
            uploadedBytes = trafficDelta(txNow, txBaseline)
        )
        NoraState.updateSessionStats(stats)
        return stats
    }

    private fun finishSessionStats() {
        if (sessionStartedAt == 0L) return
        statsHandler.removeCallbacks(sessionStatsSampler)
        val stats = sampleSessionStats().copy(active = false)
        NoraState.updateSessionStats(stats)
        NoraState.persistSessionStats(this, stats)
        sessionStartedAt = 0L
        rxBaseline = null
        txBaseline = null
    }

    private fun trafficDelta(current: Long, baseline: Long?): Long? =
        if (current >= 0L && baseline != null && current >= baseline) current - baseline else null

    override fun onRevoke() {
        stopConnection()
        super.onRevoke()
    }

    override fun onDestroy() {
        finishSessionStats()
        NoraState.protectSocket = null
        if (!stopping) {
            stopping = true
            executor.execute {
                runCatching { invoke("stopXray") }
                runCatching { LibXray.resetDNS() }
                closeExternalCore()
                closeTunnel()
            }
        }
        if (NoraState.status.value != VpnStatus.ERROR) {
            NoraState.update(VpnStatus.DISCONNECTED)
        }
        executor.shutdown()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "app.nora.client.action.STOP"
        const val EXTRA_OUTBOUND_JSON = "app.nora.client.extra.OUTBOUND_JSON"
        const val EXTRA_PROFILE_NAME = "app.nora.client.extra.PROFILE_NAME"
        const val EXTRA_PROXY_ONLY = "app.nora.client.extra.PROXY_ONLY"
        const val EXTRA_SPLIT_MODE = "app.nora.client.extra.SPLIT_MODE"
        const val EXTRA_SPLIT_PACKAGES = "app.nora.client.extra.SPLIT_PACKAGES"
        const val EXTRA_SOCKS_PORT = "app.nora.client.extra.SOCKS_PORT"
        private const val NOTIFICATION_ID = 8701
    }
}
