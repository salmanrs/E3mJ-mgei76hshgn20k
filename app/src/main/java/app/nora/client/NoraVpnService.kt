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

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopConnection()
            return START_NOT_STICKY
        }

        val outbound = intent?.getStringExtra(EXTRA_OUTBOUND_JSON)
        val profileName = intent?.getStringExtra(EXTRA_PROFILE_NAME)
        if (outbound.isNullOrBlank()) {
            NoraState.update(VpnStatus.ERROR, message = "پروفایلی برای اتصال انتخاب نشده است.")
            stopSelf(startId)
            return START_NOT_STICKY
        }
        startConnection(outbound, profileName ?: "نورا")
        return START_STICKY
    }

    private fun startConnection(outboundJson: String, profileName: String) {
        if (NoraState.status.value == VpnStatus.CONNECTED ||
            NoraState.status.value == VpnStatus.CONNECTING
        ) return

        stopping = false
        NoraState.update(VpnStatus.CONNECTING, profileName)
        startForegroundCompat(buildNotification("در حال اتصال"))

        try {
            tunnel = Builder()
                .setSession("نورا")
                .setMtu(1500)
                .addAddress("10.13.0.1", 30)
                .addRoute("0.0.0.0", 0)
                .addAddress("fdfe:dcba:9876::1", 126)
                .addRoute("::", 0)
                .addDnsServer("1.1.1.1")
                .establish()
                ?: throw IllegalStateException("اندروید نتوانست تونل VPN را بسازد.")

            LibXray.registerDialerController(dialerController)
            LibXray.setDNS(dialerController, "1.1.1.1:53")
            val xrayJson = createXrayConfig(outboundJson, tunnel!!.fd)

            executor.execute {
                try {
                    val result = invoke("runXray", JSONObject().put("xrayJson", xrayJson))
                    if (!result.optBoolean("success")) {
                        throw IllegalStateException(result.optString("error", "هستهٔ Xray اجرا نشد."))
                    }
                    NoraState.update(VpnStatus.CONNECTED, profileName)
                    updateNotification("متصل به " + profileName)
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

    private fun createXrayConfig(outboundJson: String, tunFd: Int): String {
        val outbound = JSONObject(outboundJson)
        val outboundTag = "nora-active"
        outbound.put("tag", outboundTag)

        val inboundSettings = JSONObject()
            .put("name", "nora-tun")
            .put("mtu", 1500)
        val inbound = JSONObject()
            .put("port", 0)
            .put("protocol", "tun")
            .put("tag", "nora-tun")
            .put("settings", inboundSettings)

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
            .put("inboundTag", JSONArray().put("nora-tun"))
            .put("outboundTag", outboundTag)
        val env = JSONObject().put("xray.tun.fd", tunFd.toString())

        return JSONObject()
            .put("log", JSONObject().put("loglevel", "warning"))
            .put("env", env)
            .put("inbounds", JSONArray().put(inbound))
            .put("outbounds", outbounds)
            .put("routing", JSONObject().put("rules", JSONArray().put(routeRule)))
            .put("dns", JSONObject().put("servers", JSONArray().put("1.1.1.1").put("8.8.8.8")))
            .toString()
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
            .setContentTitle(getString(R.string.vpn_notification_title))
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "قطع اتصال", stopIntent)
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
        private const val NOTIFICATION_ID = 8701
    }
}
