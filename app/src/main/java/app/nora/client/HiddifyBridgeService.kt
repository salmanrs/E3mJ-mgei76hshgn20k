package app.nora.client

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import io.grpc.CallOptions
import io.grpc.Context
import io.grpc.ManagedChannel
import io.grpc.MethodDescriptor
import io.grpc.okhttp.OkHttpChannelBuilder
import io.grpc.stub.ClientCalls
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.security.auth.x500.X500Principal

internal class HiddifyBridgeService : Service() {
    private val worker = Executors.newSingleThreadExecutor()
    private val cancelled = AtomicBoolean(false)
    private var begun = false
    @Volatile private var callScope: Context.CancellableContext? = null
    private var active: HiddifyRuntime? = null

    private val endpoint = Messenger(Handler(Looper.getMainLooper()) { message ->
        when (message.what) {
            HiddifyMessages.START -> {
                val config = message.data.getString(HiddifyMessages.CONFIG)
                val recipient = message.replyTo
                if (begun || config == null || recipient == null) {
                    recipient?.let { notify(it, HiddifyMessages.FAILED) }
                } else {
                    begun = true
                    worker.execute { startEngine(config, recipient) }
                }
                true
            }
            HiddifyMessages.STOP -> {
                cancel()
                true
            }
            else -> false
        }
    })

    override fun onBind(intent: Intent?): IBinder = endpoint.binder

    private fun startEngine(config: String, recipient: Messenger) {
        val scope = Context.current().withCancellation()
        callScope = scope
        try {
            check(!cancelled.get())
            val runtime = HiddifyRuntime(cacheDir) {
                if (!cancelled.get()) notify(recipient, HiddifyMessages.FAILED)
            }
            active = runtime
            val bridge = scope.call { runtime.start(JSONObject(config)) }
            check(!cancelled.get())
            notify(recipient, HiddifyMessages.READY, bridge.toString())
        } catch (_: Exception) {
            active?.close()
            active = null
            if (!cancelled.get()) notify(recipient, HiddifyMessages.FAILED)
        } catch (_: LinkageError) {
            active?.close()
            active = null
            if (!cancelled.get()) notify(recipient, HiddifyMessages.FAILED)
        } finally {
            scope.cancel(null)
            callScope = null
        }
    }

    private fun notify(target: Messenger, type: Int, bridge: String? = null) {
        val message = Message.obtain(null, type)
        if (bridge != null) message.data = Bundle().apply { putString(HiddifyMessages.BRIDGE, bridge) }
        runCatching { target.send(message) }
    }

    private fun cancel() {
        if (!cancelled.compareAndSet(false, true)) return
        callScope?.cancel(null)
        worker.execute {
            active?.close()
            active = null
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        cancel()
        return false
    }

    override fun onDestroy() {
        cancel()
        worker.shutdown()
        super.onDestroy()
    }
}

private class HiddifyRuntime(cacheDir: File, private val onStopped: () -> Unit) {
    private val workspace = File(cacheDir, "nora-hiddify-runtime")
    private var sdkLoaded = false
    private var control: ManagedChannel? = null

    fun start(outbound: JSONObject): JSONObject {
        workspace.deleteRecursively()
        check(File(workspace, "grpc").mkdirs())
        check(File(workspace, "data").mkdir())
        check(File(workspace, "temp").mkdir())
        val client = clientIdentity()
        File(workspace, "grpc/client.crt").writeText(certificatePem(client.getCertificate(CLIENT_ALIAS) as X509Certificate))

        val address = InetAddress.getByName(LOOPBACK)
        val port = localPort(address)
        val socksPort = generateSequence { localPort(address) }.first { it != port }
        val user = UUID.randomUUID().toString()
        val password = UUID.randomUUID().toString()
        val config = CoreProcess.nativeConfig(ProfileCore.HIDDIFY, outbound.getJSONObject("native"), socksPort, user, password)
        sdkLoaded = true
        HiddifyBridgeNative.setup(workspace.absolutePath, port)
        HiddifyBridgeNative.listen(onStopped)
        val clientKeys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(client, null) }
        val server = CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(HiddifyBridgeNative.serverCertificate()))
        val trustStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null)
            setCertificateEntry("hiddify", server)
        }
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(trustStore) }
        val tls = SSLContext.getInstance("TLS").apply { init(clientKeys.keyManagers, trust.trustManagers, null) }
        val channel = OkHttpChannelBuilder.forAddress(LOOPBACK, port).sslSocketFactory(tls.socketFactory).build()
        control = channel

        HiddifyControl.start(channel, config.toString())
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (!CoreProcess.isReady(address, socksPort, requireAuth = true)) {
            check(!Context.current().isCancelled && System.nanoTime() < deadline)
            Thread.sleep(50)
        }
        val proxy = JSONObject().put("address", LOOPBACK).put("port", socksPort)
            .put("user", user).put("pass", password)
        return JSONObject().put("protocol", "socks").put("settings", proxy)
    }

    fun close() {
        control?.shutdownNow()
        if (sdkLoaded) {
            runCatching { HiddifyBridgeNative.close() }
            sdkLoaded = false
        }
        workspace.deleteRecursively()
    }

    private fun localPort(address: InetAddress): Int = ServerSocket(0, 1, address).use { it.localPort }

    private fun clientIdentity(): KeyStore {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!keyStore.containsAlias(CLIENT_ALIAS)) {
            val expiry = Calendar.getInstance().apply { add(Calendar.YEAR, 10) }
            val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore")
            generator.initialize(KeyGenParameterSpec.Builder(
                CLIENT_ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
            ).setKeySize(2048)
                .setCertificateSubject(X500Principal("CN=Nora Hiddify"))
                .setCertificateNotAfter(expiry.time)
                .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1, KeyProperties.SIGNATURE_PADDING_RSA_PSS)
                .build())
            generator.generateKeyPair()
        }
        return keyStore
    }

    private fun certificatePem(cert: X509Certificate): String {
        val encoded = Base64.encodeToString(cert.encoded, Base64.NO_WRAP).chunked(64).joinToString("\n")
        return "-----BEGIN CERTIFICATE-----\n" + encoded + "\n-----END CERTIFICATE-----\n"
    }

    companion object {
        private const val LOOPBACK = "127.0.0.1"
        private const val CLIENT_ALIAS = "nora_hiddify_grpc_client"
    }
}

internal object HiddifyControl {
    private val marshaller = object : MethodDescriptor.Marshaller<ByteArray> {
        override fun stream(value: ByteArray): InputStream = ByteArrayInputStream(value)
        override fun parse(stream: InputStream): ByteArray = stream.readBytes()
    }

    private fun method(name: String, type: MethodDescriptor.MethodType): MethodDescriptor<ByteArray, ByteArray> =
        MethodDescriptor.newBuilder<ByteArray, ByteArray>()
            .setType(type).setFullMethodName(MethodDescriptor.generateFullMethodName("hcore.Core", name))
            .setRequestMarshaller(marshaller).setResponseMarshaller(marshaller).build()

    fun rawStartRequest(config: String): ByteArray {
        val buffer = ByteArrayOutputStream()
        CodedOutputStream.newInstance(buffer).apply {
            // Hiddify's v6.1.0 StartRequest fields: config_content and enable_raw_config.
            writeString(2, config)
            writeBool(6, true)
            flush()
        }
        return buffer.toByteArray()
    }

    fun report(response: ByteArray): Pair<Int, Int> {
        val input = CodedInputStream.newInstance(response)
        var state = 0
        var reason = 0
        while (true) {
            when (val tag = input.readTag()) {
                0 -> return state to reason
                8 -> state = input.readEnum()
                16 -> reason = input.readEnum()
                else -> if (!input.skipField(tag)) return state to reason
            }
        }
    }

    fun start(channel: ManagedChannel, config: String) {
        val accepted = ClientCalls.blockingUnaryCall(channel,
            method("StartService", MethodDescriptor.MethodType.UNARY),
            CallOptions.DEFAULT.withDeadlineAfter(7, TimeUnit.SECONDS), rawStartRequest(config))
        check(report(accepted).second == 0)
        val updates = ClientCalls.blockingServerStreamingCall(channel,
            method("CoreInfoListener", MethodDescriptor.MethodType.SERVER_STREAMING),
            CallOptions.DEFAULT.withDeadlineAfter(14, TimeUnit.SECONDS), ByteArray(0))
        while (updates.hasNext()) {
            val (state, reason) = report(updates.next())
            if (state in setOf(2, 5, 6)) return
            check(state != 0 || reason == 0)
        }
        error("Hiddify stopped before its SOCKS listener started")
    }
}
