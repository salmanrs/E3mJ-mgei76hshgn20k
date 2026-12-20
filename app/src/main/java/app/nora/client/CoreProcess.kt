package app.nora.client

import android.content.Context
import android.system.Os
import android.system.OsConstants
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.TimeUnit

internal interface CoreSession : Closeable {
    val bridgeOutbound: JSONObject
    val isAlive: Boolean
}

internal class CoreProcess private constructor(
    private val process: Process,
    private val directory: File,
    override val bridgeOutbound: JSONObject
) : CoreSession {
    override val isAlive: Boolean get() = process.isAlive

    override fun close() {
        process.destroy()
        if (!process.waitFor(400, TimeUnit.MILLISECONDS)) process.destroyForcibly()
        directory.listFiles()?.forEach { it.delete() }
        directory.delete()
    }

    companion object {
        private const val HOST = "127.0.0.1"
        private const val ROUTE = "nora-proxy"

        fun available(context: Context, core: ProfileCore): Boolean {
            val binary = core.binary ?: return true
            if (core in setOf(ProfileCore.SING_BOX, ProfileCore.DNSTT) &&
                Os.sysconf(OsConstants._SC_PAGESIZE) > 4096
            ) return false
            return File(context.applicationInfo.nativeLibraryDir, binary).canExecute()
        }

        fun start(context: Context, config: JSONObject, cancelled: () -> Boolean): CoreSession {
            val core = ProfileCore.forOutbound(config)
            check(available(context, core)) {
                profileLabel("هستهٔ " + core.label + " با معماری یا اندازهٔ صفحهٔ حافظهٔ این دستگاه سازگار نیست.",
                    core.label + " is unavailable for this device architecture or memory page size.")
            }
            if (core == ProfileCore.HIDDIFY) return HiddifyConnection.start(context, config, cancelled)
            val binaryName = requireNotNull(core.binary)
            val binary = File(context.applicationInfo.nativeLibraryDir, binaryName)
            val address = InetAddress.getByName(HOST)
            val port = ServerSocket(0, 1, address).use { it.localPort }
            val authUser = UUID.randomUUID().toString()
            val authPassword = UUID.randomUUID().toString()
            val directory = File(context.cacheDir, "nora-core-" + UUID.randomUUID())
            check(directory.mkdir())
            val file = File(directory, if (core == ProfileCore.MASTERDNS) "client_config.toml" else "config.json")
            var process: Process? = null
            try {
                val proxy = JSONObject(config.getJSONObject("native").toString())
                val rawTcpListener = core == ProfileCore.DNSTT || core == ProfileCore.SLIPSTREAM
                if (!core.isDnsTcp) file.writeText(nativeConfig(core, proxy, port, authUser, authPassword).toString())
                val args = when (core) {
                    ProfileCore.DNSTT -> dnsttArguments(proxy, port)
                    ProfileCore.SLIPSTREAM -> slipstreamArguments(proxy, port)
                    ProfileCore.MASTERDNS -> masterArguments(proxy, port, authUser, authPassword, file)
                    ProfileCore.SING_BOX -> listOf("run", "-D", directory.absolutePath, "-c", file.absolutePath)
                    ProfileCore.MIHOMO -> listOf("-d", directory.absolutePath, "-f", file.absolutePath)
                    ProfileCore.XRAY, ProfileCore.HIDDIFY -> error("This core is embedded")
                }
                process = ProcessBuilder(listOf(binary.absolutePath) + args)
                    .directory(directory)
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.to(File("/dev/null")))
                    .start()
                val seconds = if (core == ProfileCore.MASTERDNS) 25L else 7L
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds)
                while (process.isAlive && !cancelled() && System.nanoTime() < deadline) {
                    if (isReady(address, port, !rawTcpListener)) {
                        file.delete()
                        val settings = JSONObject().put("address", HOST).put("port", port)
                            .put("user", if (rawTcpListener) proxy.optString("username") else authUser)
                            .put("pass", if (rawTcpListener) proxy.optString("password") else authPassword)
                        return CoreProcess(process, directory, JSONObject().put("protocol", "socks").put("settings", settings))
                    }
                    Thread.sleep(60)
                }
                error(profileLabel("هستهٔ " + core.label + " با این کانفیگ آماده نشد.",
                    core.label + " did not start with this configuration."))
            } catch (exception: Exception) {
                process?.destroyForcibly()
                directory.listFiles()?.forEach { it.delete() }
                directory.delete()
                throw exception
            }
        }

        internal fun nativeConfig(
            core: ProfileCore, proxy: JSONObject, port: Int, user: String, password: String
        ): JSONObject = when (core) {
            ProfileCore.SING_BOX, ProfileCore.HIDDIFY -> {
                proxy.put("tag", ROUTE)
                val authentication = JSONArray().put(JSONObject().put("username", user).put("password", password))
                val inbound = JSONObject().put("type", "socks").put("listen", HOST)
                    .put("listen_port", port).put("users", authentication)
                JSONObject().put("log", JSONObject().put("disabled", true))
                    .put("inbounds", JSONArray().put(inbound)).put("outbounds", JSONArray().put(proxy))
                    .put("route", JSONObject().put("final", ROUTE))
            }
            ProfileCore.MIHOMO -> {
                proxy.put("name", ROUTE)
                JSONObject().put("socks-port", port).put("bind-address", HOST)
                    .put("allow-lan", false).put("log-level", "silent")
                    .put("authentication", JSONArray().put("$user:$password"))
                    .put("mode", "rule").put("proxies", JSONArray().put(proxy))
                    .put("rules", JSONArray().put("MATCH," + ROUTE))
            }
            ProfileCore.XRAY, ProfileCore.DNSTT, ProfileCore.SLIPSTREAM, ProfileCore.MASTERDNS ->
                error("A local proxy document is not used by " + core.label)
        }

        private fun dnsttArguments(proxy: JSONObject, port: Int): List<String> {
            ProfileFormats.validateDnsTunnel(proxy, ProfileCore.DNSTT)
            val resolver = proxy.getString("resolver")
            val (mode, address) = when {
                resolver.startsWith("https://", true) -> "-doh" to resolver
                resolver.startsWith("dot://", true) -> "-dot" to resolver.substring(6)
                resolver.startsWith("tls://", true) -> "-dot" to resolver.substring(6)
                resolver.startsWith("udp://", true) -> "-udp" to resolver.substring(6)
                !resolver.contains("://") -> "-udp" to resolver
                else -> error("Unsupported DNSTT resolver")
            }
            return listOf(mode, address, "-pubkey", proxy.getString("pubkey"), proxy.getString("domain"), "$HOST:$port")
        }

        private fun slipstreamArguments(proxy: JSONObject, port: Int): List<String> {
            ProfileFormats.validateDnsTunnel(proxy, ProfileCore.SLIPSTREAM)
            val configured = proxy.getString("resolver")
            val resolver = when {
                ':' !in configured || configured.endsWith(']') -> configured + ":53"
                configured.count { it == ':' } > 1 && !configured.startsWith('[') -> "[$configured]:53"
                else -> configured
            }
            val args = mutableListOf("--tcp-listen-port", port.toString(), "--tcp-listen-host", HOST,
                "--domain", proxy.getString("domain"), "--resolver", resolver,
                "--congestion-control", proxy.optString("congestion_control", "dcubic"),
                "--keep-alive-interval", proxy.optInt("keep_alive_interval", 400).toString())
            if (proxy.optBoolean("gso")) args += "--gso"
            return args
        }

        private fun masterArguments(proxy: JSONObject, port: Int, user: String, password: String, file: File): List<String> {
            ProfileFormats.validateDnsTunnel(proxy, ProfileCore.MASTERDNS)
            fun quote(value: String) = JSONObject.quote(value).replace(92.toChar().toString() + "/", "/")
            val config = listOf(
                "PROTOCOL_TYPE = \"SOCKS5\"",
                "DOMAINS = [" + quote(proxy.getString("domain")) + "]",
                "DATA_ENCRYPTION_METHOD = " + proxy.optInt("encryption_method", 5),
                "ENCRYPTION_KEY = " + quote(proxy.getString("encryption_key")),
                "LISTEN_IP = " + quote(HOST),
                "LISTEN_PORT = " + port,
                "SOCKS5_AUTH = true",
                "SOCKS5_USER = " + quote(user),
                "SOCKS5_PASS = " + quote(password),
                "LOCAL_DNS_ENABLED = false"
            ).joinToString("\n", postfix = "\n")
            file.writeText(config)
            val resolvers = File(file.parentFile, "client_resolvers.txt")
            resolvers.writeText(proxy.getString("resolver").split(',').filter(String::isNotBlank).joinToString("\n", postfix = "\n"))
            return listOf("-config", file.absolutePath, "-resolvers", resolvers.absolutePath)
        }

        internal fun isReady(address: InetAddress, port: Int, requireAuth: Boolean): Boolean = runCatching {
            Socket().use { socket ->
                socket.soTimeout = 250
                socket.connect(InetSocketAddress(address, port), 150)
                if (!requireAuth) true else {
                    socket.getOutputStream().write(byteArrayOf(5, 1, 2))
                    socket.getInputStream().read() == 5 && socket.getInputStream().read() == 2
                }
            }
        }.getOrDefault(false)
    }
}
