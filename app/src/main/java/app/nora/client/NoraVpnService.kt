package app.nora.client

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import libXray.DialerController
import libXray.LibXray
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

class NoraVpnService : VpnService() {
    private val executor = Executors.newSingleThreadExecutor()
    private var tunnel: ParcelFileDescriptor? = null
    private var stopping = false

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

        try {
            if (!proxyOnly) {
                val builder = Builder()
                    .setSession("نورا")
                    .setMtu(1500)
                    .addAddress("10.13.0.1", 30)
                    .addRoute("0.0.0.0", 0)
                    .addAddress("fdfe:dcba:9876::1", 126)
                    .addRoute("::", 0)
                    .addDnsServer("1.1.1.1")

                when (splitMode) {
                    "include" -> {
                        if (splitPackages.isEmpty()) {
                            throw IllegalStateException(serviceText("برای تونل فقط برنامه‌های انتخاب‌شده، دست‌کم یک برنامه انتخاب کن.", "Choose at least one app for the selected-apps tunnel."))
                        }
                        splitPackages.forEach { packageName -> builder.addAllowedApplication(packageName) }
                    }
                    "exclude" -> splitPackages.forEach { packageName -> builder.addDisallowedApplication(packageName) }
                }

                tunnel = builder.establish()
                    ?: throw IllegalStateException(serviceText("اندروید نتوانست تونل VPN را بسازد.", "Android could not create the VPN tunnel."))
            }

            LibXray.registerDialerController(dialerController)
            if (!proxyOnly) LibXray.setDNS(dialerController, "1.1.1.1:53")
            val xrayJson = createXrayConfig(outboundJson, tunnel?.fd, proxyOnly, socksPort)

            executor.execute {
                try {
                    val result = invoke("runXray", JSONObject().put("xrayJson", xrayJson))
                    if (!result.optBoolean("success")) {
                        throw IllegalStateException(result.optString("error", "هستهٔ Xray اجرا نشد."))
                    }
                    NoraState.update(VpnStatus.CONNECTED, profileName)
                    updateNotification(
                        if (proxyOnly) serviceText("SOCKS5 در 127.0.0.1:", "SOCKS5 on 127.0.0.1:") + socksPort
                        else serviceText("متصل به ", "Connected to ") + profileName
                    )
                } catch (error: Exception) {
                    NoraState.update(
                        VpnStatus.ERROR,
                        message = error.message?.take(180) ?: "اتصال برقرار نشد."
                    )
                    closeTunnel()
                    stopForegroundCompat()
                    stopSelf()
                }
            }
        } catch (error: Exception) {
            NoraState.update(VpnStatus.ERROR, message = error.message ?: "اتصال برقرار نشد.")
            closeTunnel()
            stopForegroundCompat()
            stopSelf()
        }
    }

    private fun createXrayConfig(outboundJson: String, tunFd: Int?, proxyOnly: Boolean, socksPort: Int): String {
        val outbound = JSONObject(outboundJson)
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

        val outbounds = JSONArray()
            .put(outbound)
            .put(
                JSONObject()
                    .put("tag", "direct")
                    .put("protocol", "freedom")
                    .put("settings", JSONObject())
            )
        val routeRule = JSONObject()
            .put("type", "field")
            .put("inboundTag", JSONArray().put(inboundTag))
            .put("outboundTag", outboundTag)

        val config = JSONObject()
            .put("log", JSONObject().put("loglevel", "warning"))
            .put("inbounds", JSONArray().put(inbound))
            .put("outbounds", outbounds)
            .put("routing", JSONObject().put("rules", JSONArray().put(routeRule)))
            .put("dns", JSONObject().put("servers", JSONArray().put("1.1.1.1").put("8.8.8.8")))
        if (!proxyOnly && tunFd != null) {
            config.put("env", JSONObject().put("xray.tun.fd", tunFd.toString()))
        }
        return config.toString()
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
        NoraState.update(VpnStatus.DISCONNECTED)
        executor.execute {
            runCatching { invoke("stopXray") }
            runCatching { LibXray.resetDNS() }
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

    private fun closeTunnel() {
        runCatching { tunnel?.close() }
        tunnel = null
    }

    override fun onRevoke() {
        stopConnection()
        super.onRevoke()
    }

    override fun onDestroy() {
        NoraState.protectSocket = null
        if (!stopping) {
            runCatching { invoke("stopXray") }
            runCatching { LibXray.resetDNS() }
        }
        closeTunnel()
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
