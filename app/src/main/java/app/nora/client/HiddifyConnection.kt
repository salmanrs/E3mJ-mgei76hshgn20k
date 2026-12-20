package app.nora.client

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import org.json.JSONObject
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

internal object HiddifyMessages {
    const val START = 1
    const val STOP = 2
    const val READY = 3
    const val FAILED = 4
    const val CONFIG = "profile"
    const val BRIDGE = "bridge"
}

internal class HiddifyConnection private constructor(private val context: Context) : CoreSession {
    private val remote = CompletableFuture<Messenger>()
    private val result = CompletableFuture<JSONObject>()
    private val running = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    private var bound = false
    override lateinit var bridgeOutbound: JSONObject
        private set
    override val isAlive: Boolean get() = running.get() && !closed.get()

    private val handler = Handler(Looper.getMainLooper()) { message ->
        when (message.what) {
            HiddifyMessages.READY -> {
                try {
                    val config = JSONObject(requireNotNull(message.data.getString(HiddifyMessages.BRIDGE)))
                    if (!closed.get()) {
                        running.set(true)
                        result.complete(config)
                    }
                } catch (_: Exception) {
                    failed()
                }
                true
            }
            HiddifyMessages.FAILED -> {
                failed()
                true
            }
            else -> false
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            if (!closed.get()) remote.complete(Messenger(binder))
        }
        override fun onServiceDisconnected(name: ComponentName) = failed()
        override fun onBindingDied(name: ComponentName) = failed()
        override fun onNullBinding(name: ComponentName) = failed()
    }

    private fun failed() {
        running.set(false)
        val error = IllegalStateException(profileLabel("راه‌اندازی هستهٔ Hiddify موفق نبود.", "Hiddify could not start."))
        remote.completeExceptionally(error)
        result.completeExceptionally(error)
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        running.set(false)
        if (remote.isDone && !remote.isCompletedExceptionally) {
            runCatching { remote.getNow(null)?.send(Message.obtain(null, HiddifyMessages.STOP)) }
        }
        if (bound) runCatching { context.unbindService(connection) }
        handler.removeCallbacksAndMessages(null)
    }

    companion object {
        fun start(context: Context, config: JSONObject, cancelled: () -> Boolean): HiddifyConnection {
            val session = HiddifyConnection(context.applicationContext)
            try {
                val intent = Intent(context, HiddifyBridgeService::class.java)
                session.bound = context.applicationContext.bindService(intent, session.connection, Context.BIND_AUTO_CREATE)
                check(session.bound)
                val messenger = await(session.remote, 7, cancelled)
                val request = Message.obtain(null, HiddifyMessages.START).apply {
                    data = Bundle().apply { putString(HiddifyMessages.CONFIG, config.toString()) }
                    replyTo = Messenger(session.handler)
                }
                messenger.send(request)
                session.bridgeOutbound = await(session.result, 25, cancelled)
                return session
            } catch (_: Exception) {
                session.close()
                throw IllegalStateException(profileLabel(
                    "هستهٔ Hiddify با این کانفیگ آماده نشد.", "Hiddify did not start with this profile."
                ))
            }
        }

        private fun <T> await(result: CompletableFuture<T>, seconds: Long, cancelled: () -> Boolean): T {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds)
            while (!cancelled() && System.nanoTime() < deadline) {
                try {
                    return result.get(100, TimeUnit.MILLISECONDS)
                } catch (_: TimeoutException) {
                    continue
                }
            }
            throw TimeoutException("Hiddify setup stopped or timed out")
        }
    }
}
