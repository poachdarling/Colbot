package com.example.engine

import android.util.Base64
import android.util.Log
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.example.data.model.ProxyConfigEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Authenticator
import okhttp3.Credentials
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

data class ProxyStatusState(
    val activeProxy: ProxyConfigEntity? = null,
    val isOverrideSupported: Boolean = false,
    val isRelayRunning: Boolean = false,
    val relayPort: Int = 0,
    val bytesTunneled: Long = 0L,
    val activeConnections: Int = 0,
    val lastError: String? = null
)

data class ProxyTestResult(
    val success: Boolean,
    val latencyMs: Long,
    val exitIp: String?,
    val message: String
)

class ProxyEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var relayJob: Job? = null

    private val _status = MutableStateFlow(
        ProxyStatusState(
            isOverrideSupported = runCatching {
                WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)
            }.getOrDefault(false)
        )
    )
    val status: StateFlow<ProxyStatusState> = _status.asStateFlow()

    private val directExecutor = Executor { runnable -> runnable.run() }
    private var hasActiveOverride = false
    private var activeSignature: String? = null

    private fun computeSignature(proxy: ProxyConfigEntity?): String {
        if (proxy == null) return "DIRECT"
        return "${proxy.id}|${proxy.protocol}|${proxy.host}|${proxy.port}|${proxy.username}|${proxy.password}|${proxy.dohUrl}|${proxy.bypassRules}|${proxy.reverseBypass}|${proxy.useLocalBridge}"
    }

    fun applyProxy(proxy: ProxyConfigEntity?) {
        val nextSig = computeSignature(proxy)
        if (nextSig == activeSignature && (proxy == null || serverSocket?.isClosed != true)) {
            return
        }
        activeSignature = nextSig
        stopRelay()
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            _status.value = _status.value.copy(
                activeProxy = proxy,
                isOverrideSupported = false,
                lastError = "WebView PROXY_OVERRIDE not supported on this device"
            )
            return
        }

        if (proxy == null) {
            if (hasActiveOverride) {
                runCatching {
                    ProxyController.getInstance().clearProxyOverride(directExecutor) { }
                }
                hasActiveOverride = false
            }
            _status.value = ProxyStatusState(
                activeProxy = null,
                isOverrideSupported = true,
                isRelayRunning = false
            )
            return
        }
        hasActiveOverride = true

        val needsRelay = proxy.useLocalBridge ||
            proxy.protocol.equals("DOH_TUNNEL", ignoreCase = true) ||
            proxy.username.isNotBlank() ||
            proxy.protocol.equals("SOCKS5", ignoreCase = true) ||
            proxy.protocol.equals("SOCKS4", ignoreCase = true)

        if (needsRelay) {
            val port = startRelay(proxy)
            if (port > 0) {
                applyWebViewProxyRule(
                    proxyUrl = "http://127.0.0.1:$port",
                    bypassCsv = proxy.bypassRules,
                    reverseBypass = proxy.reverseBypass
                )
                _status.value = ProxyStatusState(
                    activeProxy = proxy,
                    isOverrideSupported = true,
                    isRelayRunning = true,
                    relayPort = port
                )
                return
            }
        }

        val scheme = when (proxy.protocol.uppercase()) {
            "HTTPS" -> "https"
            "SOCKS4" -> "socks4"
            "SOCKS5" -> "socks5"
            else -> "http"
        }
        applyWebViewProxyRule(
            proxyUrl = "$scheme://${proxy.host}:${proxy.port}",
            bypassCsv = proxy.bypassRules,
            reverseBypass = proxy.reverseBypass
        )
        _status.value = ProxyStatusState(
            activeProxy = proxy,
            isOverrideSupported = true,
            isRelayRunning = false
        )
    }

    private fun applyWebViewProxyRule(
        proxyUrl: String,
        bypassCsv: String,
        reverseBypass: Boolean
    ) {
        val builder = ProxyConfig.Builder()
            .addProxyRule(proxyUrl)

        bypassCsv.split(",", "\n", ";")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { builder.addBypassRule(it) }

        if (reverseBypass && WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE_REVERSE_BYPASS)) {
            builder.setReverseBypassEnabled(true)
        }

        runCatching {
            ProxyController.getInstance().setProxyOverride(
                builder.build(),
                directExecutor
            ) { }
        }.onFailure { err ->
            Log.e("ProxyEngine", "setProxyOverride failed", err)
            _status.value = _status.value.copy(lastError = err.message)
        }
    }

    private fun startRelay(upstream: ProxyConfigEntity): Int {
        return try {
            val ss = ServerSocket(0, 64, java.net.InetAddress.getByName("127.0.0.1"))
            serverSocket = ss
            val boundPort = ss.localPort
            relayJob = scope.launch {
                while (isActive && !ss.isClosed) {
                    try {
                        val client = ss.accept()
                        launch { handleClientConnection(client, upstream) }
                    } catch (_: Exception) {
                        break
                    }
                }
            }
            boundPort
        } catch (e: Exception) {
            Log.e("ProxyEngine", "Failed to start local relay", e)
            _status.value = _status.value.copy(lastError = e.message)
            -1
        }
    }

    fun stopRelay() {
        relayJob?.cancel()
        relayJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private suspend fun handleClientConnection(client: Socket, upstream: ProxyConfigEntity) {
        _status.value = _status.value.copy(activeConnections = _status.value.activeConnections + 1)
        var remote: Socket? = null
        try {
            client.soTimeout = 30_000
            val clientIn = BufferedInputStream(client.getInputStream())
            val clientOut = BufferedOutputStream(client.getOutputStream())

            val headerBytes = readUntilDoubleCrlf(clientIn) ?: return
            val headerText = String(headerBytes, StandardCharsets.ISO_8859_1)
            val lines = headerText.split("\r\n")
            if (lines.isEmpty()) return

            val requestLine = lines[0]
            val parts = requestLine.split(" ")
            if (parts.size < 3) return
            val method = parts[0].uppercase()
            val target = parts[1]

            if (method == "CONNECT") {
                val hostPort = target.split(":")
                val targetHost = hostPort[0]
                val targetPort = hostPort.getOrNull(1)?.toIntOrNull() ?: 443

                remote = connectThroughUpstream(upstream, targetHost, targetPort)
                if (remote == null) {
                    clientOut.write("HTTP/1.1 502 Bad Gateway\r\n\r\n".toByteArray())
                    clientOut.flush()
                    return
                }
                clientOut.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
                clientOut.flush()
                pipeBidirectional(clientIn, clientOut, remote.getInputStream(), remote.getOutputStream())
            } else {
                // Plain HTTP request
                val uri = runCatching { java.net.URI(target) }.getOrNull()
                val hostHeader = lines.firstOrNull { it.startsWith("Host:", ignoreCase = true) }
                    ?.substringAfter(":")?.trim()
                val targetHost = uri?.host ?: hostHeader?.substringBefore(":") ?: return
                val targetPort = if (uri != null && uri.port > 0) uri.port else {
                    hostHeader?.substringAfter(":", "")?.toIntOrNull() ?: 80
                }

                if (upstream.protocol.equals("HTTP", ignoreCase = true) ||
                    upstream.protocol.equals("HTTPS", ignoreCase = true)
                ) {
                    val upstreamSocket = Socket()
                    upstreamSocket.connect(InetSocketAddress(upstream.host, upstream.port), 15_000)
                    remote = upstreamSocket
                    val remoteOut = BufferedOutputStream(upstreamSocket.getOutputStream())

                    val rewrittenHeaders = buildString {
                        append(requestLine).append("\r\n")
                        for (i in 1 until lines.size) {
                            val line = lines[i]
                            if (line.isBlank()) continue
                            if (line.startsWith("Proxy-Connection:", ignoreCase = true)) continue
                            append(line).append("\r\n")
                        }
                        if (upstream.username.isNotBlank()) {
                            val token = Base64.encodeToString(
                                "${upstream.username}:${upstream.password}".toByteArray(),
                                Base64.NO_WRAP
                            )
                            append("Proxy-Authorization: Basic ").append(token).append("\r\n")
                        }
                        append("\r\n")
                    }
                    remoteOut.write(rewrittenHeaders.toByteArray(StandardCharsets.ISO_8859_1))
                    remoteOut.flush()
                    pipeBidirectional(clientIn, clientOut, upstreamSocket.getInputStream(), remoteOut)
                } else {
                    remote = connectThroughUpstream(upstream, targetHost, targetPort) ?: return
                    val remoteOut = BufferedOutputStream(remote.getOutputStream())
                    val path = buildString {
                        append(uri?.rawPath?.ifEmpty { "/" } ?: "/")
                        if (!uri?.rawQuery.isNullOrEmpty()) append("?").append(uri?.rawQuery)
                    }
                    val rebuilt = buildString {
                        append("$method $path ${parts[2]}\r\n")
                        for (i in 1 until lines.size) {
                            val line = lines[i]
                            if (line.isBlank()) continue
                            if (line.startsWith("Proxy-", ignoreCase = true)) continue
                            append(line).append("\r\n")
                        }
                        append("\r\n")
                    }
                    remoteOut.write(rebuilt.toByteArray(StandardCharsets.ISO_8859_1))
                    remoteOut.flush()
                    pipeBidirectional(clientIn, clientOut, remote.getInputStream(), remoteOut)
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { client.close() }
            runCatching { remote?.close() }
            _status.value = _status.value.copy(
                activeConnections = (_status.value.activeConnections - 1).coerceAtLeast(0)
            )
        }
    }

    private val dohCache = ConcurrentHashMap<String, Pair<InetAddress, Long>>()
    private val dohHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    private fun resolveViaDoh(dohUrl: String, host: String): InetAddress {
        runCatching {
            val parts = host.split(".")
            if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
                return InetAddress.getByName(host)
            }
        }
        val cacheKey = "$dohUrl|$host"
        val now = System.currentTimeMillis()
        dohCache[cacheKey]?.let { (addr, expiry) ->
            if (now < expiry) return addr
        }
        val resolved = resolveDohJson(dohUrl, host)
            ?: resolveDohWireformat(dohUrl, host)
            ?: InetAddress.getByName(host)
        dohCache[cacheKey] = resolved to (now + 120_000L)
        return resolved
    }

    private fun resolveDohJson(dohUrl: String, host: String): InetAddress? {
        return runCatching {
            val sep = if (dohUrl.contains("?")) "&" else "?"
            val queryUrl = "${dohUrl}${sep}name=${URLEncoder.encode(host, "UTF-8")}&type=A"
            val req = Request.Builder()
                .url(queryUrl)
                .header("Accept", "application/dns-json")
                .build()
            dohHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string().orEmpty()
                if (!body.trimStart().startsWith("{")) return@runCatching null
                val json = JSONObject(body)
                val answers = json.optJSONArray("Answer") ?: return@runCatching null
                for (i in 0 until answers.length()) {
                    val ans = answers.optJSONObject(i) ?: continue
                    if (ans.optInt("type") == 1) {
                        val ip = ans.optString("data")
                        if (ip.isNotBlank()) return@runCatching InetAddress.getByName(ip)
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun resolveDohWireformat(dohUrl: String, host: String): InetAddress? {
        return runCatching {
            val dnsQuery = buildDnsAQueryPacket(host)
            val reqBody = dnsQuery.toRequestBody("application/dns-message".toMediaType())
            val req = Request.Builder()
                .url(dohUrl)
                .post(reqBody)
                .header("Accept", "application/dns-message")
                .header("Content-Type", "application/dns-message")
                .build()
            dohHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val bytes = resp.body?.bytes() ?: return@runCatching null
                parseFirstAFromDnsPacket(bytes)
            }
        }.getOrNull()
    }

    private fun buildDnsAQueryPacket(host: String): ByteArray {
        val baos = ByteArrayOutputStream()
        // Transaction ID = 0x1234, Standard query RD=1
        baos.write(byteArrayOf(0x12, 0x34, 0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
        host.trim('.').split('.').filter { it.isNotEmpty() }.forEach { label ->
            val lb = label.toByteArray(StandardCharsets.US_ASCII)
            baos.write(lb.size and 0x3F)
            baos.write(lb)
        }
        baos.write(0x00) // Root label
        baos.write(byteArrayOf(0x00, 0x01, 0x00, 0x01)) // QTYPE=A, QCLASS=IN
        return baos.toByteArray()
    }

    private fun parseFirstAFromDnsPacket(packet: ByteArray): InetAddress? {
        if (packet.size < 12) return null
        val qdCount = ((packet[4].toInt() and 0xFF) shl 8) or (packet[5].toInt() and 0xFF)
        val anCount = ((packet[6].toInt() and 0xFF) shl 8) or (packet[7].toInt() and 0xFF)
        var offset = 12
        fun skipName(pos: Int): Int {
            var p = pos
            while (p < packet.size) {
                val len = packet[p].toInt() and 0xFF
                if (len == 0) return p + 1
                if ((len and 0xC0) == 0xC0) return p + 2
                p += len + 1
            }
            return p
        }
        repeat(qdCount) {
            offset = skipName(offset) + 4
        }
        repeat(anCount) {
            if (offset >= packet.size) return null
            offset = skipName(offset)
            if (offset + 10 > packet.size) return null
            val type = ((packet[offset].toInt() and 0xFF) shl 8) or (packet[offset + 1].toInt() and 0xFF)
            val rdLength = ((packet[offset + 8].toInt() and 0xFF) shl 8) or (packet[offset + 9].toInt() and 0xFF)
            offset += 10
            if (type == 1 && rdLength == 4 && offset + 4 <= packet.size) {
                return InetAddress.getByAddress(packet.copyOfRange(offset, offset + 4))
            }
            offset += rdLength
        }
        return null
    }

    private fun connectThroughUpstream(
        upstream: ProxyConfigEntity,
        targetHost: String,
        targetPort: Int
    ): Socket? {
        return try {
            if (upstream.protocol.equals("DOH_TUNNEL", ignoreCase = true)) {
                val resolved = resolveViaDoh(
                    upstream.dohUrl.ifBlank { "https://cloudflare-dns.com/dns-query" },
                    targetHost
                )
                val s = Socket()
                s.connect(InetSocketAddress(resolved, targetPort), 15_000)
                s.soTimeout = 30_000
                return s
            }
            val s = Socket()
            s.connect(InetSocketAddress(upstream.host, upstream.port), 15_000)
            s.soTimeout = 30_000
            when (upstream.protocol.uppercase()) {
                "SOCKS5" -> {
                    if (!performSocks5Handshake(s, upstream, targetHost, targetPort)) {
                        s.close()
                        return null
                    }
                    s
                }
                "SOCKS4" -> {
                    if (!performSocks4Handshake(s, targetHost, targetPort)) {
                        s.close()
                        return null
                    }
                    s
                }
                else -> {
                    val out = BufferedOutputStream(s.getOutputStream())
                    val inp = BufferedInputStream(s.getInputStream())
                    val req = buildString {
                        append("CONNECT $targetHost:$targetPort HTTP/1.1\r\n")
                        append("Host: $targetHost:$targetPort\r\n")
                        if (upstream.username.isNotBlank()) {
                            val token = Base64.encodeToString(
                                "${upstream.username}:${upstream.password}".toByteArray(),
                                Base64.NO_WRAP
                            )
                            append("Proxy-Authorization: Basic $token\r\n")
                        }
                        append("\r\n")
                    }
                    out.write(req.toByteArray(StandardCharsets.ISO_8859_1))
                    out.flush()
                    val respBytes = readUntilDoubleCrlf(inp) ?: run { s.close(); return null }
                    val respLine = String(respBytes, StandardCharsets.ISO_8859_1).lineSequence().firstOrNull().orEmpty()
                    if (!respLine.contains(" 200")) {
                        s.close()
                        return null
                    }
                    s
                }
            }
        } catch (e: Exception) {
            _status.value = _status.value.copy(lastError = e.message)
            null
        }
    }

    private fun performSocks5Handshake(
        socket: Socket,
        upstream: ProxyConfigEntity,
        targetHost: String,
        targetPort: Int
    ): Boolean {
        val out = socket.getOutputStream()
        val inp = socket.getInputStream()
        val hasAuth = upstream.username.isNotBlank()
        if (hasAuth) {
            out.write(byteArrayOf(0x05, 0x02, 0x00, 0x02))
        } else {
            out.write(byteArrayOf(0x05, 0x01, 0x00))
        }
        out.flush()

        val methodResp = ByteArray(2)
        if (inp.read(methodResp) != 2 || methodResp[0] != 0x05.toByte()) return false

        if (methodResp[1] == 0x02.toByte()) {
            val u = upstream.username.toByteArray(StandardCharsets.UTF_8)
            val p = upstream.password.toByteArray(StandardCharsets.UTF_8)
            val authPacket = ByteArray(3 + u.size + p.size)
            authPacket[0] = 0x01
            authPacket[1] = u.size.toByte()
            System.arraycopy(u, 0, authPacket, 2, u.size)
            authPacket[2 + u.size] = p.size.toByte()
            System.arraycopy(p, 0, authPacket, 3 + u.size, p.size)
            out.write(authPacket)
            out.flush()
            val authResp = ByteArray(2)
            if (inp.read(authResp) != 2 || authResp[1] != 0x00.toByte()) return false
        } else if (methodResp[1] != 0x00.toByte()) {
            return false
        }

        val hostBytes = targetHost.toByteArray(StandardCharsets.UTF_8)
        val req = ByteArray(7 + hostBytes.size)
        req[0] = 0x05
        req[1] = 0x01 // CONNECT
        req[2] = 0x00
        req[3] = 0x03 // DOMAINNAME
        req[4] = hostBytes.size.toByte()
        System.arraycopy(hostBytes, 0, req, 5, hostBytes.size)
        req[5 + hostBytes.size] = ((targetPort shr 8) and 0xFF).toByte()
        req[6 + hostBytes.size] = (targetPort and 0xFF).toByte()
        out.write(req)
        out.flush()

        val hdr = ByteArray(4)
        if (inp.read(hdr) != 4 || hdr[1] != 0x00.toByte()) return false
        when (hdr[3].toInt() and 0xFF) {
            1 -> inp.read(ByteArray(4 + 2))
            3 -> {
                val len = inp.read()
                if (len > 0) inp.read(ByteArray(len + 2))
            }
            4 -> inp.read(ByteArray(16 + 2))
        }
        return true
    }

    private fun performSocks4Handshake(socket: Socket, targetHost: String, targetPort: Int): Boolean {
        val out = socket.getOutputStream()
        val inp = socket.getInputStream()
        val hostBytes = targetHost.toByteArray(StandardCharsets.UTF_8)
        val buf = ByteArrayOutputStream()
        buf.write(0x04)
        buf.write(0x01)
        buf.write((targetPort shr 8) and 0xFF)
        buf.write(targetPort and 0xFF)
        buf.write(byteArrayOf(0, 0, 0, 1)) // SOCKS4a unresolved marker
        buf.write(0)
        buf.write(hostBytes)
        buf.write(0)
        out.write(buf.toByteArray())
        out.flush()
        val resp = ByteArray(8)
        return inp.read(resp) == 8 && resp[1] == 0x5A.toByte()
    }

    private suspend fun pipeBidirectional(
        clientIn: InputStream,
        clientOut: OutputStream,
        remoteIn: InputStream,
        remoteOut: OutputStream
    ) = withContext(Dispatchers.IO) {
        val job1 = launch {
            copyStream(clientIn, remoteOut)
        }
        val job2 = launch {
            copyStream(remoteIn, clientOut)
        }
        job1.join()
        job2.join()
    }

    private fun copyStream(input: InputStream, output: OutputStream) {
        val buffer = ByteArray(8192)
        try {
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                output.write(buffer, 0, read)
                output.flush()
                _status.value = _status.value.copy(
                    bytesTunneled = _status.value.bytesTunneled + read
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun readUntilDoubleCrlf(input: InputStream): ByteArray? {
        val baos = ByteArrayOutputStream()
        var state = 0
        while (baos.size() < 65536) {
            val b = input.read()
            if (b == -1) return if (baos.size() > 0) baos.toByteArray() else null
            baos.write(b)
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> return baos.toByteArray()
                b == '\r'.code -> 1
                else -> 0
            }
        }
        return baos.toByteArray()
    }

    suspend fun testProxy(proxy: ProxyConfigEntity): ProxyTestResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val clientBuilder = OkHttpClient.Builder()
                .connectTimeout(7, TimeUnit.SECONDS)
                .readTimeout(7, TimeUnit.SECONDS)

            if (proxy.protocol.equals("DOH_TUNNEL", ignoreCase = true)) {
                val dohUrl = proxy.dohUrl.ifBlank { "https://cloudflare-dns.com/dns-query" }
                clientBuilder.dns(object : Dns {
                    override fun lookup(hostname: String): List<InetAddress> {
                        return listOf(resolveViaDoh(dohUrl, hostname))
                    }
                })
            } else {
                val javaProxyType = when (proxy.protocol.uppercase()) {
                    "SOCKS4", "SOCKS5" -> Proxy.Type.SOCKS
                    else -> Proxy.Type.HTTP
                }
                clientBuilder.proxy(Proxy(javaProxyType, InetSocketAddress(proxy.host, proxy.port)))

                if (proxy.username.isNotBlank() && javaProxyType == Proxy.Type.HTTP) {
                    clientBuilder.proxyAuthenticator(Authenticator { _, response ->
                        val credential = Credentials.basic(proxy.username, proxy.password)
                        response.request.newBuilder()
                            .header("Proxy-Authorization", credential)
                            .build()
                    })
                }

                if (proxy.username.isNotBlank() && javaProxyType == Proxy.Type.SOCKS) {
                    java.net.Authenticator.setDefault(object : java.net.Authenticator() {
                        override fun getPasswordAuthentication(): java.net.PasswordAuthentication {
                            return java.net.PasswordAuthentication(proxy.username, proxy.password.toCharArray())
                        }
                    })
                }
            }

            val req = Request.Builder()
                .url("https://api.ipify.org")
                .build()

            clientBuilder.build().newCall(req).execute().use { resp ->
                val elapsed = System.currentTimeMillis() - start
                val ip = resp.body?.string()?.trim()
                if (resp.isSuccessful && !ip.isNullOrBlank()) {
                    ProxyTestResult(
                        success = true,
                        latencyMs = elapsed,
                        exitIp = ip,
                        message = "Connected (${elapsed}ms) • Exit IP: $ip"
                    )
                } else {
                    ProxyTestResult(
                        success = false,
                        latencyMs = elapsed,
                        exitIp = null,
                        message = "HTTP ${resp.code} from probe"
                    )
                }
            }
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - start
            ProxyTestResult(
                success = false,
                latencyMs = elapsed,
                exitIp = null,
                message = e.message ?: "Connection failed"
            )
        }
    }

    suspend fun fetchAndVerifyPublicProxies(
        protocolFilter: String = "ALL",
        maxCandidates: Int = 36
    ): List<ProxyConfigEntity> = withContext(Dispatchers.IO) {
        val sources = buildList {
            if (protocolFilter == "ALL" || protocolFilter == "HTTP") {
                add("HTTP" to "https://api.proxyscrape.com/v2/?request=displayproxies&protocol=http&timeout=4000&country=all&ssl=yes&anonymity=all")
                add("HTTP" to "https://raw.githubusercontent.com/TheSpeedX/PROXY-List/master/http.txt")
                add("HTTP" to "https://raw.githubusercontent.com/monosans/proxy-list/main/proxies/http.txt")
            }
            if (protocolFilter == "ALL" || protocolFilter == "SOCKS5") {
                add("SOCKS5" to "https://api.proxyscrape.com/v2/?request=displayproxies&protocol=socks5&timeout=4000&country=all")
                add("SOCKS5" to "https://raw.githubusercontent.com/TheSpeedX/PROXY-List/master/socks5.txt")
                add("SOCKS5" to "https://raw.githubusercontent.com/monosans/proxy-list/main/proxies/socks5.txt")
            }
            if (protocolFilter == "ALL" || protocolFilter == "SOCKS4") {
                add("SOCKS4" to "https://api.proxyscrape.com/v2/?request=displayproxies&protocol=socks4&timeout=4000&country=all")
                add("SOCKS4" to "https://raw.githubusercontent.com/monosans/proxy-list/main/proxies/socks4.txt")
            }
        }

        val candidates = mutableListOf<ProxyConfigEntity>()
        val seen = HashSet<String>()

        // Also query GeoNode structured JSON directory for tagged country/anonymity nodes
        runCatching {
            val geoProtoParam = if (protocolFilter == "ALL") "http%2Csocks5%2Csocks4" else protocolFilter.lowercase()
            val geoReq = Request.Builder()
                .url("https://proxylist.geonode.com/api/proxy-list?protocols=$geoProtoParam&limit=25&page=1&sort_by=lastChecked&sort_type=desc")
                .build()
            dohHttpClient.newCall(geoReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: return@use
                for (i in 0 until arr.length()) {
                    if (candidates.size >= maxCandidates) break
                    val obj = arr.optJSONObject(i) ?: continue
                    val ip = obj.optString("ip").trim()
                    val port = obj.optString("port").toIntOrNull() ?: continue
                    val country = obj.optString("country", "GLB").uppercase()
                    val protoArr = obj.optJSONArray("protocols")
                    val proto = (protoArr?.optString(0)?.uppercase() ?: "HTTP").let {
                        if (it in listOf("HTTP", "HTTPS", "SOCKS4", "SOCKS5")) it else "HTTP"
                    }
                    if (ip.isNotBlank() && port in 1..65535 && seen.add("$proto:$ip:$port")) {
                        candidates.add(
                            ProxyConfigEntity(
                                name = "[$country] $proto $ip:$port",
                                protocol = proto,
                                host = ip,
                                port = port,
                                useLocalBridge = true,
                                notes = "Free verified GeoNode server ($country)"
                            )
                        )
                    }
                }
            }
        }

        for ((proto, url) in sources) {
            if (candidates.size >= maxCandidates) break
            runCatching {
                val req = Request.Builder().url(url).build()
                dohHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val lines = resp.body?.string().orEmpty().lines()
                    for (line in lines) {
                        if (candidates.size >= maxCandidates) break
                        val trimmed = line.trim().substringAfter("://")
                        val parts = trimmed.split(":")
                        if (parts.size != 2) continue
                        val host = parts[0].trim()
                        val port = parts[1].trim().toIntOrNull() ?: continue
                        if (host.isBlank() || port !in 1..65535) continue
                        val key = "$proto:$host:$port"
                        if (seen.add(key)) {
                            candidates.add(
                                ProxyConfigEntity(
                                    name = "$proto $host:$port",
                                    protocol = proto,
                                    host = host,
                                    port = port,
                                    useLocalBridge = true,
                                    notes = "Synced & verified from free public proxy directory"
                                )
                            )
                        }
                    }
                }
            }
        }

        val sem = Semaphore(8)
        val verified = coroutineScope {
            candidates.map { candidate ->
                async {
                    sem.withPermit {
                        val res = testProxy(candidate)
                        if (res.success) {
                            candidate.copy(
                                lastLatencyMs = res.latencyMs,
                                lastExitIp = res.exitIp
                            )
                        } else {
                            null
                        }
                    }
                }
            }.awaitAll().filterNotNull()
        }
        verified.sortedBy { it.lastLatencyMs ?: Long.MAX_VALUE }
    }

    fun parseProxyLines(raw: String): List<ProxyConfigEntity> {
        return raw.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { line ->
                runCatching {
                    val uriStyle = line.contains("://")
                    if (uriStyle) {
                        val scheme = line.substringBefore("://").uppercase()
                        val rest = line.substringAfter("://")
                        val credsAndHost = if (rest.contains("@")) {
                            val creds = rest.substringBefore("@")
                            val hostPart = rest.substringAfter("@")
                            creds.substringBefore(":") to creds.substringAfter(":", "") to hostPart
                        } else {
                            ("" to "") to rest
                        }
                        val hostPort = credsAndHost.second.substringBefore("/")
                        val host = hostPort.substringBefore(":")
                        val port = hostPort.substringAfter(":").toInt()
                        ProxyConfigEntity(
                            name = "$scheme $host:$port",
                            protocol = if (scheme in listOf("HTTP", "HTTPS", "SOCKS4", "SOCKS5")) scheme else "HTTP",
                            host = host,
                            port = port,
                            username = credsAndHost.first.first,
                            password = credsAndHost.first.second
                        )
                    } else {
                        val parts = line.split(":")
                        if (parts.size < 2) return@mapNotNull null
                        val host = parts[0]
                        val port = parts[1].toInt()
                        val user = parts.getOrNull(2).orEmpty()
                        val pass = parts.getOrNull(3).orEmpty()
                        ProxyConfigEntity(
                            name = "Imported $host:$port",
                            protocol = "HTTP",
                            host = host,
                            port = port,
                            username = user,
                            password = pass
                        )
                    }
                }.getOrNull()
            }
    }
}
