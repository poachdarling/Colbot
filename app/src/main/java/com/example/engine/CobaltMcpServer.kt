package com.example.engine

import com.example.data.local.CraftRepository
import com.example.engine.mcp.CobaltMcpExtraPacks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class McpCallLog(
    val id: String = UUID.randomUUID().toString(),
    val transport: String,
    val method: String,
    val toolName: String? = null,
    val durationMs: Long = 0,
    val isError: Boolean = false,
    val summary: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class McpServerState(
    val isRunning: Boolean = false,
    val port: Int = 1026,
    val bindHost: String = "127.0.0.1",
    val lanIpAddress: String? = null,
    val activeSseClients: Int = 0,
    val totalRequests: Int = 0,
    val lastError: String? = null,
    val recentLogs: List<McpCallLog> = emptyList()
)

sealed interface McpContentBlock {
    data class Text(val text: String) : McpContentBlock
    data class Image(val data: String, val mimeType: String) : McpContentBlock
}

data class McpToolOutput(
    val content: List<McpContentBlock>,
    val isError: Boolean = false
)

interface McpHostBridge {
    fun listTabsJson(): JSONArray
    fun getActiveTabId(): String?
    suspend fun openTab(url: String?, profileId: Long?, inBackground: Boolean): String
    suspend fun navigate(tabId: String?, input: String): String
    suspend fun selectTab(tabId: String): Boolean
    suspend fun closeTab(tabId: String): Boolean
    suspend fun duplicateTab(tabId: String?): String?
    suspend fun closeOtherTabs(keepTabId: String?, keepPinned: Boolean): Int
    suspend fun goBack(tabId: String?): Boolean
    suspend fun goForward(tabId: String?): Boolean
    suspend fun reload(tabId: String?, bypassCache: Boolean = false): Boolean
    suspend fun stopLoading(tabId: String?): Boolean
    suspend fun waitForLoad(tabId: String?, timeoutMs: Long): JSONObject

    suspend fun captureScreenshot(
        tabId: String?,
        selector: String?,
        fullPage: Boolean,
        maxWidth: Int,
        quality: Int,
        format: String,
        annotateInteractive: Boolean
    ): ScreenshotCaptureResult
    suspend fun getViewportInfo(tabId: String?): String

    suspend fun waitForSelector(tabId: String?, selector: String, timeoutMs: Long, visibleOnly: Boolean): String
    suspend fun evalJs(tabId: String?, code: String): String
    suspend fun getDom(tabId: String?, selector: String?, mode: String): String
    suspend fun querySelector(tabId: String?, selector: String, limit: Int, highlight: Boolean): String
    suspend fun getAccessibilityTree(tabId: String?, maxNodes: Int): String
    suspend fun getForms(tabId: String?): String
    suspend fun fillForm(tabId: String?, fields: JSONObject, submitSelector: String?): String
    suspend fun click(tabId: String?, selector: String?, markId: Int?, x: Float?, y: Float?, doubleClick: Boolean): String
    suspend fun hover(tabId: String?, selector: String): String
    suspend fun selectOption(tabId: String?, selector: String, value: String?, label: String?, index: Int?): String
    suspend fun pressKey(tabId: String?, key: String, selector: String?): String
    suspend fun focusOrBlur(tabId: String?, selector: String, focus: Boolean): String
    suspend fun type(tabId: String?, selector: String, text: String, submit: Boolean): String
    suspend fun scroll(tabId: String?, dx: Int, dy: Int, selector: String?, position: String?): String
    suspend fun findInPage(tabId: String?, query: String, maxMatches: Int): String
    suspend fun highlightElements(tabId: String?, selector: String, color: String): String
    suspend fun clearOverlays(tabId: String?): String

    suspend fun extractLinks(tabId: String?, filter: String?, limit: Int): String
    suspend fun extractTables(tabId: String?, maxTables: Int): String
    suspend fun extractImages(tabId: String?, onlyBroken: Boolean, limit: Int): String
    suspend fun extractMedia(tabId: String?): String
    suspend fun controlMedia(tabId: String?, action: String, selector: String?, seconds: Double?, rate: Double?): String
    suspend fun getArticleMarkdown(tabId: String?, maxChars: Int): String
    suspend fun getSelectionText(tabId: String?): String
    suspend fun getComputedStyles(tabId: String?, selector: String, properties: List<String>?): String

    suspend fun injectCss(tabId: String?, css: String): String
    suspend fun removeInjectedCss(tabId: String?): String
    suspend fun toggleTabFeature(tabId: String?, feature: String, enabled: Boolean?): JSONObject
    suspend fun setTextZoom(tabId: String?, zoomPercent: Int): Boolean

    fun getConsoleLogsJson(tabId: String?, level: String?, limit: Int): JSONArray
    fun getNetworkLogsJson(tabId: String?, onlyBlocked: Boolean, limit: Int, urlFilter: String? = null): JSONArray
    fun clearLogs(tabId: String?)
    suspend fun httpFetch(url: String, method: String, headers: JSONObject?, body: String?, maxChars: Int): JSONObject
    fun inspectSslJson(tabId: String?): JSONObject

    suspend fun getStorageJson(tabId: String?, storageType: String): JSONArray
    suspend fun setStorageItem(tabId: String?, storageType: String, key: String, value: String?): Boolean
    suspend fun clearStorage(tabId: String?, storageType: String): Boolean
    fun getCookiesJson(tabId: String?, url: String?): JSONArray
    fun setCookie(url: String?, name: String, value: String, domain: String?, path: String, secure: Boolean): Boolean
    fun deleteCookie(url: String?, name: String?): Boolean

    suspend fun runPerformanceAudit(tabId: String?): String
    suspend fun inspectPageTech(tabId: String?): String

    suspend fun listBookmarksJson(query: String?): JSONArray
    suspend fun addBookmark(url: String?, title: String?): JSONObject
    suspend fun deleteBookmark(bookmarkId: Long): Boolean
    suspend fun listHistoryJson(query: String?, limit: Int): JSONArray
    suspend fun clearHistory(): Boolean
    fun listDownloadsJson(): JSONArray
    fun startDownload(url: String): Boolean
    fun listSessionsJson(): JSONArray
    suspend fun saveSession(name: String?): JSONObject
    suspend fun restoreSession(sessionId: Long): Boolean

    fun listProfilesJson(): JSONArray
    suspend fun switchProfile(profileId: Long): Boolean
    suspend fun createProfile(name: String, isIncognito: Boolean, adBlockEnabled: Boolean, fingerprintProtection: Boolean): JSONObject
    fun listProxiesJson(): JSONArray
    suspend fun setProfileProxy(proxyId: Long?): Boolean
    suspend fun testProxy(proxyId: Long): JSONObject
    fun listExtensionsJson(): JSONArray
    suspend fun runExtension(extensionId: Long, tabId: String?): Boolean
    suspend fun installUserscript(name: String?, scriptCode: String, cssCode: String?, matchPatterns: String?): JSONObject

    fun getMemoryStatusJson(): JSONObject
    suspend fun hibernateIdle(forceAllNonActive: Boolean): Int
    suspend fun purgeCacheAndStorage(): Long
    fun sendNotification(title: String, body: String, tabId: String?): Boolean

    suspend fun detectChallenge(tabId: String?): String
    suspend fun setCompatibilityMode(tabId: String?, enabled: Boolean, reload: Boolean): Boolean
    suspend fun requestHumanVerification(
        tabId: String?,
        message: String?,
        enableCompatibilityMode: Boolean,
        waitForResolution: Boolean,
        timeoutMs: Long
    ): JSONObject
    fun openExternalBrowser(tabId: String?, url: String?): Boolean
}

class CobaltMcpServer(
    private val host: McpHostBridge,
    private val craftRepository: CraftRepository? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var acceptJob: Job? = null

    @Volatile
    private var serverSocket: ServerSocket? = null

    private val sseStreams = ConcurrentHashMap<String, OutputStream>()

    private val _state = MutableStateFlow(McpServerState())
    val state: StateFlow<McpServerState> = _state.asStateFlow()

    private val coreToolDefinitions: List<McpToolSpec> by lazy { CobaltMcpToolCatalog.buildAll() }
    private val extraRegistry by lazy { CobaltMcpExtraPacks.build(host, craftRepository) { coreToolDefinitions } }
    val toolDefinitions: List<McpToolSpec> by lazy { coreToolDefinitions + extraRegistry.specs }

    fun toolCountByCategory(): Map<String, Int> = buildMap {
        put("core", coreToolDefinitions.size)
        putAll(extraRegistry.categories)
    }

    fun categoryOfTool(toolName: String): String =
        extraRegistry.categoryByName[toolName] ?: "core"

    fun searchToolSpecs(query: String = "", category: String? = null, limit: Int = Int.MAX_VALUE): List<Pair<String, McpToolSpec>> {
        val q = query.trim().lowercase()
        val cat = category?.trim()?.lowercase()?.takeIf { it.isNotBlank() && it != "all" }
        val result = ArrayList<Pair<String, McpToolSpec>>()
        for (t in toolDefinitions) {
            val c = categoryOfTool(t.name)
            if (cat != null && c.lowercase() != cat) continue
            if (q.isNotEmpty() && !t.name.lowercase().contains(q) && !t.description.lowercase().contains(q)) continue
            result.add(c to t)
            if (result.size >= limit) break
        }
        return result
    }

    @Synchronized
    fun start(port: Int = 1026, allowLan: Boolean = false) {
        val targetHost = if (allowLan) "0.0.0.0" else "127.0.0.1"
        if (_state.value.isRunning && _state.value.port == port && _state.value.bindHost == targetHost) {
            return
        }
        stop()
        val bindAddr = InetAddress.getByName(targetHost)
        val lanIp = resolveLanIpv4()
        try {
            val socket = ServerSocket(port, 32, bindAddr).apply {
                reuseAddress = true
            }
            serverSocket = socket
            _state.update {
                it.copy(
                    isRunning = true,
                    port = socket.localPort,
                    bindHost = targetHost,
                    lanIpAddress = lanIp,
                    lastError = null
                )
            }
            CobaltEngineBridge.updateMcpStatus(running = true, port = socket.localPort)
            acceptJob = scope.launch {
                while (isActive && !socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch { handleClientSocket(client) }
                }
            }
        } catch (err: Exception) {
            _state.update {
                it.copy(
                    isRunning = false,
                    port = port,
                    bindHost = targetHost,
                    lanIpAddress = lanIp,
                    lastError = err.message ?: "Failed to bind port $port"
                )
            }
            CobaltEngineBridge.updateMcpStatus(running = false, port = port)
        }
    }

    @Synchronized
    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        sseStreams.values.forEach { runCatching { it.close() } }
        sseStreams.clear()
        _state.update { it.copy(isRunning = false, activeSseClients = 0) }
        CobaltEngineBridge.updateMcpStatus(running = false, port = _state.value.port)
    }

    fun clearCallLogs() {
        _state.update { it.copy(recentLogs = emptyList()) }
    }

    /**
     * Executes a single JSON-RPC 2.0 MCP message (stdio NDJSON format).
     * Returns null only for JSON-RPC notifications (messages without an `id`).
     */
    suspend fun executeRawStdioLine(jsonRpcLine: String): String? {
        val trimmed = jsonRpcLine.trim()
        if (trimmed.isEmpty()) return null
        return processJsonRpcPayload(trimmed, transport = "stdio-local")
    }

    private suspend fun handleClientSocket(socket: Socket) {
        socket.use { sock ->
            runCatching {
                sock.soTimeout = 60_000
                val rawIn = BufferedInputStream(sock.getInputStream(), 16 * 1024)
                val out = BufferedOutputStream(sock.getOutputStream())

                rawIn.mark(64)
                var firstNonSpace = -1
                for (i in 0 until 64) {
                    val b = rawIn.read()
                    if (b == -1) break
                    if (!Character.isWhitespace(b)) {
                        firstNonSpace = b
                        break
                    }
                }
                rawIn.reset()

                if (firstNonSpace == '{'.code || firstNonSpace == '['.code) {
                    // Raw Stdio / NDJSON-over-TCP socket (works directly with `nc` / `socat`)
                    handleStdioTcpLoop(sock, rawIn, out)
                } else {
                    handleHttpConnection(sock, rawIn, out)
                }
            }
        }
    }

    private suspend fun handleStdioTcpLoop(sock: Socket, rawIn: BufferedInputStream, out: BufferedOutputStream) {
        sock.soTimeout = 0
        val reader = BufferedReader(InputStreamReader(rawIn, StandardCharsets.UTF_8))
        while (!sock.isClosed) {
            val line = reader.readLine() ?: break
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val reply = processJsonRpcPayload(trimmed, transport = "stdio-tcp")
            if (reply != null) {
                synchronized(out) {
                    out.write(reply.toByteArray(StandardCharsets.UTF_8))
                    out.write('\n'.code)
                    out.flush()
                }
            }
        }
    }

    private suspend fun handleHttpConnection(sock: Socket, rawIn: BufferedInputStream, out: BufferedOutputStream) {
        val request = readHttpRequest(rawIn) ?: return
        val pathOnly = request.path.substringBefore('?')
        val queryParams = parseQueryParams(request.path.substringAfter('?', ""))
        val reqSession = request.headers["mcp-session-id"] ?: queryParams["sessionId"]

        when {
            request.method == "OPTIONS" -> {
                writeHttpResponse(out, 204, "No Content", emptyMap(), ByteArray(0))
            }
            request.method == "GET" && (pathOnly == "/" || pathOnly == "/health" || pathOnly == "/.well-known/mcp.json") -> {
                val s = _state.value
                val body = JSONObject().apply {
                    put("status", "ok")
                    put("server", "cobalt-browser-mcp")
                    put("version", "7.1.0")
                    put("protocolVersion", "2024-11-05")
                    put("port", s.port)
                    put("bindHost", s.bindHost)
                    s.lanIpAddress?.let { put("lanIp", it) }
                    put("transports", JSONArray().apply {
                        put("streamable-http: http://${s.bindHost}:${s.port}/mcp")
                        put("sse: http://${s.bindHost}:${s.port}/sse")
                        put("stdio-http: http://${s.bindHost}:${s.port}/stdio")
                        put("stdio-tcp: tcp://${s.bindHost}:${s.port}")
                    })
                    put("toolsCount", toolDefinitions.size)
                    put("categories", JSONObject(toolCountByCategory() as Map<*, *>))
                }.toString(2)
                writeJsonResponse(out, 200, body)
            }
            request.method == "GET" && pathOnly == "/tools" -> {
                val filtered = searchToolSpecs(
                    query = queryParams["search"].orEmpty(),
                    category = queryParams["category"]
                )
                val arr = JSONArray()
                filtered.forEach { (cat, t) ->
                    arr.put(JSONObject().apply {
                        put("name", t.name)
                        put("category", cat)
                        put("description", t.description)
                        put("inputSchema", t.inputSchema)
                    })
                }
                writeJsonResponse(out, 200, JSONObject().put("total", filtered.size).put("tools", arr).toString(2))
            }
            request.method == "POST" && pathOnly == "/mcp" -> {
                val sessionId = reqSession ?: UUID.randomUUID().toString()
                val respHeaders = mapOf("Mcp-Session-Id" to sessionId)
                val result = processJsonRpcPayload(request.body, transport = "http-mcp")
                if (result == null) {
                    writeHttpResponse(out, 202, "Accepted", respHeaders, ByteArray(0))
                } else {
                    writeJsonResponse(out, 200, result, respHeaders)
                }
            }
            request.method == "DELETE" && pathOnly == "/mcp" -> {
                reqSession?.let { sseStreams.remove(it)?.let { s -> runCatching { s.close() } } }
                updateSseCount()
                writeJsonResponse(out, 200, "{\"closed\":true}")
            }
            request.method == "GET" && (pathOnly == "/sse" || pathOnly == "/mcp") -> {
                val sessionId = reqSession ?: UUID.randomUUID().toString()
                openSseStream(sock, out, sessionId, sendEndpointEvent = pathOnly == "/sse")
            }
            request.method == "POST" && (pathOnly == "/messages" || pathOnly == "/message") -> {
                val sessionId = queryParams["sessionId"] ?: reqSession
                val result = processJsonRpcPayload(request.body, transport = "http-sse")
                val sseOut = sessionId?.let { sseStreams[it] }
                if (result != null && sseOut != null && queryParams["sync"] != "1") {
                    val sent = runCatching {
                        synchronized(sseOut) {
                            sseOut.write("event: message\ndata: $result\n\n".toByteArray(StandardCharsets.UTF_8))
                            sseOut.flush()
                        }
                        true
                    }.getOrDefault(false)
                    if (sent) {
                        writeHttpResponse(out, 202, "Accepted", emptyMap(), ByteArray(0))
                    } else {
                        sseStreams.remove(sessionId)
                        updateSseCount()
                        writeJsonResponse(out, 200, result)
                    }
                } else if (result == null) {
                    writeHttpResponse(out, 202, "Accepted", emptyMap(), ByteArray(0))
                } else {
                    writeJsonResponse(out, 200, result)
                }
            }
            request.method == "POST" && pathOnly == "/stdio" -> {
                val lines = request.body.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
                val responses = mutableListOf<String>()
                for (line in lines) {
                    val resp = processJsonRpcPayload(line, transport = "stdio-http")
                    if (resp != null) responses.add(resp)
                }
                val ndjson = if (responses.isEmpty()) "" else responses.joinToString("\n") + "\n"
                writeHttpResponse(
                    out,
                    200,
                    "OK",
                    mapOf("Content-Type" to "application/x-ndjson; charset=utf-8"),
                    ndjson.toByteArray(StandardCharsets.UTF_8)
                )
            }
            else -> {
                writeJsonResponse(out, 404, JSONObject().put("error", "Unknown MCP route: $pathOnly").toString())
            }
        }
    }

    private suspend fun openSseStream(
        sock: Socket,
        out: BufferedOutputStream,
        sessionId: String,
        sendEndpointEvent: Boolean
    ) {
        sock.soTimeout = 0
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/event-stream; charset=utf-8\r\n")
            append("Cache-Control: no-cache, no-transform\r\n")
            append("Connection: keep-alive\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Mcp-Session-Id: $sessionId\r\n")
            append("\r\n")
        }
        synchronized(out) {
            out.write(headers.toByteArray(StandardCharsets.UTF_8))
            if (sendEndpointEvent) {
                out.write("event: endpoint\ndata: /messages?sessionId=$sessionId\n\n".toByteArray(StandardCharsets.UTF_8))
            } else {
                out.write(": cobalt-mcp stream ready\n\n".toByteArray(StandardCharsets.UTF_8))
            }
            out.flush()
        }
        sseStreams[sessionId] = out
        updateSseCount()
        try {
            while (!sock.isClosed && _state.value.isRunning) {
                delay(15_000)
                synchronized(out) {
                    out.write(": keepalive\n\n".toByteArray(StandardCharsets.UTF_8))
                    out.flush()
                }
            }
        } catch (_: Exception) {
        } finally {
            sseStreams.remove(sessionId)
            updateSseCount()
        }
    }

    private fun updateSseCount() {
        _state.update { it.copy(activeSseClients = sseStreams.size) }
    }

    private suspend fun processJsonRpcPayload(payload: String, transport: String): String? {
        val trimmed = payload.trim()
        if (trimmed.startsWith("[")) {
            val arr = runCatching { JSONArray(trimmed) }.getOrNull()
                ?: return jsonRpcError(JSONObject.NULL, -32700, "Parse error: invalid JSON array").toString()
            val out = JSONArray()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                handleSingleJsonRpc(item, transport)?.let { out.put(it) }
            }
            return if (out.length() == 0) null else out.toString()
        }
        val obj = runCatching { JSONObject(trimmed) }.getOrNull()
            ?: return jsonRpcError(JSONObject.NULL, -32700, "Parse error: invalid JSON object").toString()
        return handleSingleJsonRpc(obj, transport)?.toString()
    }

    private suspend fun handleSingleJsonRpc(req: JSONObject, transport: String): JSONObject? {
        val hasId = req.has("id") && !req.isNull("id")
        val id: Any = if (hasId) req.get("id") else JSONObject.NULL
        val method = req.optString("method")
        val params = req.optJSONObject("params") ?: JSONObject()
        val start = System.currentTimeMillis()

        if (!hasId || method.startsWith("notifications/")) {
            recordCallLog(transport, method.ifBlank { "notification" }, null, 0, false, "notification")
            return null
        }

        var toolNameForLog: String? = null
        var isErr = false
        var summary = "ok"

        val response = try {
            when (method) {
                "initialize" -> {
                    val clientProto = params.optString("protocolVersion").takeIf { it.isNotBlank() } ?: "2024-11-05"
                    val result = JSONObject().apply {
                        put("protocolVersion", clientProto)
                        put("capabilities", JSONObject().apply {
                            put("tools", JSONObject().put("listChanged", true))
                            put("resources", JSONObject().put("subscribe", false).put("listChanged", true))
                            put("prompts", JSONObject().put("listChanged", false))
                            put("logging", JSONObject())
                        })
                        put("serverInfo", JSONObject().apply {
                            put("name", "cobalt-browser-mcp")
                            put("version", "7.1.0")
                        })
                        put(
                            "instructions",
                            "Cobalt Browser MCP Server on port ${_state.value.port} with ${toolDefinitions.size} tools across ${toolCountByCategory().size} categories (including Vision screenshot & Set-of-Marks annotation). Call mcp_list_categories or mcp_search_tools to explore tools, or devtools_screenshot / devtools_screenshot_annotated so vision models can inspect the live viewport."
                        )
                    }
                    jsonRpcSuccess(id, result)
                }
                "ping" -> jsonRpcSuccess(id, JSONObject())
                "tools/list" -> {
                    val catFilter = params.optString("category").takeIf { it.isNotBlank() }
                    val searchFilter = params.optString("search").ifBlank { params.optString("query") }
                    val filtered = searchToolSpecs(searchFilter, catFilter)
                    val toolsArr = JSONArray()
                    filtered.forEach { (_, t) ->
                        toolsArr.put(JSONObject().apply {
                            put("name", t.name)
                            put("description", t.description)
                            put("inputSchema", t.inputSchema)
                        })
                    }
                    summary = "${filtered.size} tools"
                    jsonRpcSuccess(id, JSONObject().put("tools", toolsArr))
                }
                "tools/call" -> {
                    val toolName = params.optString("name")
                    toolNameForLog = toolName
                    val args = params.optJSONObject("arguments") ?: JSONObject()
                    val output = invokeTool(toolName, args)
                    isErr = output.isError
                    val firstText = output.content.filterIsInstance<McpContentBlock.Text>().firstOrNull()?.text
                    val hasImage = output.content.any { it is McpContentBlock.Image }
                    summary = when {
                        hasImage && firstText != null -> "[image] ${firstText.take(80)}"
                        hasImage -> "[image captured]"
                        else -> (firstText ?: "").take(100)
                    }
                    val content = JSONArray()
                    output.content.forEach { block ->
                        when (block) {
                            is McpContentBlock.Text -> content.put(
                                JSONObject().put("type", "text").put("text", block.text)
                            )
                            is McpContentBlock.Image -> content.put(
                                JSONObject()
                                    .put("type", "image")
                                    .put("data", block.data)
                                    .put("mimeType", block.mimeType)
                            )
                        }
                    }
                    jsonRpcSuccess(
                        id,
                        JSONObject().apply {
                            put("content", content)
                            put("isError", output.isError)
                        }
                    )
                }
                "resources/list" -> {
                    val res = JSONArray().apply {
                        put(resourceMeta("cobalt://tabs", "Open Browser Tabs", "Live tabs across all profiles", "application/json"))
                        put(resourceMeta("cobalt://active-tab/dom", "Active Tab DOM", "Rendered outerHTML of the active WebView", "text/html"))
                        put(resourceMeta("cobalt://active-tab/markdown", "Active Tab Markdown", "Clean readable article Markdown", "text/markdown"))
                        put(resourceMeta("cobalt://active-tab/a11y", "Active Tab Accessibility Tree", "Semantic landmarks, headings & interactive nodes", "application/json"))
                        put(resourceMeta("cobalt://active-tab/console", "Active Tab Console", "Captured JS console entries", "application/json"))
                        put(resourceMeta("cobalt://active-tab/network", "Active Tab Network", "Captured HTTP/blocked network requests", "application/json"))
                        put(resourceMeta("cobalt://telemetry", "Engine & Memory Telemetry", "RAM, WebView count, and active proxy state", "application/json"))
                        put(resourceMeta("cobalt://profiles", "Browser Profiles", "Isolated multi-profile configurations", "application/json"))
                        put(resourceMeta("cobalt://proxies", "Proxy Nodes", "Free DoH tunnels and configured proxies", "application/json"))
                    }
                    jsonRpcSuccess(id, JSONObject().put("resources", res))
                }
                "resources/read" -> {
                    val uri = params.optString("uri")
                    summary = uri
                    val contents = readResource(uri)
                    jsonRpcSuccess(id, JSONObject().put("contents", contents))
                }
                "prompts/list" -> {
                    val prompts = JSONArray().apply {
                        put(promptMeta("vision_page_analysis", "Take a Set-of-Marks Vision screenshot + Accessibility Tree to understand and act on the live webpage."))
                        put(promptMeta("devtools_full_audit", "Run Performance, Tech/Fingerprint, SSL, Console, and Network audits on the active tab."))
                        put(promptMeta("extract_structured_data", "Extract article Markdown, tables, links, and forms from the current page."))
                        put(promptMeta("api_cookie_debug", "Inspect profile cookies, localStorage, and live network requests for API debugging."))
                        put(promptMeta("human_verification_handoff", "Detect Cloudflare Turnstile / reCAPTCHA / hCaptcha and cleanly hand verification off to the human user."))
                    }
                    jsonRpcSuccess(id, JSONObject().put("prompts", prompts))
                }
                "prompts/get" -> {
                    val promptName = params.optString("name")
                    summary = promptName
                    val msgText = when (promptName) {
                        "vision_page_analysis" -> "1. Call devtools_screenshot_annotated so you can visually see the live page and interactive [markId] badges. 2. Optionally call devtools_get_accessibility_tree. 3. Click targets via devtools_click with markId or selector."
                        "devtools_full_audit" -> "Run devtools_performance_metrics, devtools_audit_page, devtools_inspect_ssl, devtools_get_console, and devtools_get_network on the active tab and summarize findings."
                        "extract_structured_data" -> "Call devtools_get_article_markdown, devtools_extract_tables, devtools_extract_links, and devtools_get_forms to extract structured page information."
                        "api_cookie_debug" -> "Inspect devtools_get_network, devtools_get_cookies, and devtools_get_storage; use devtools_http_fetch to replay or verify API calls."
                        "human_verification_handoff" -> "1. Call devtools_detect_challenge. 2. If detected, call browser_request_human_verification with enableCompatibilityMode=true so the human user can complete it cleanly in a native WebView. 3. If the site still rejects WebView iframes, call browser_open_external_browser."
                        else -> "Inspect the active Cobalt tab using browser_* and devtools_* tools."
                    }
                    val messages = JSONArray().put(
                        JSONObject().put("role", "user").put(
                            "content",
                            JSONObject().put("type", "text").put("text", msgText)
                        )
                    )
                    jsonRpcSuccess(id, JSONObject().put("description", promptName).put("messages", messages))
                }
                else -> {
                    isErr = true
                    summary = "Method not found: $method"
                    jsonRpcError(id, -32601, "Method not found: $method")
                }
            }
        } catch (err: Exception) {
            isErr = true
            summary = err.message ?: "Internal error"
            jsonRpcError(id, -32603, err.message ?: "Internal error")
        }

        val elapsed = System.currentTimeMillis() - start
        recordCallLog(transport, method, toolNameForLog, elapsed, isErr, summary)
        return response
    }

    private fun recordCallLog(
        transport: String,
        method: String,
        toolName: String?,
        durationMs: Long,
        isError: Boolean,
        summary: String
    ) {
        _state.update { current ->
            val log = McpCallLog(
                transport = transport,
                method = method,
                toolName = toolName,
                durationMs = durationMs,
                isError = isError,
                summary = summary
            )
            current.copy(
                totalRequests = current.totalRequests + 1,
                recentLogs = (listOf(log) + current.recentLogs).take(60)
            )
        }
    }

    private suspend fun readResource(uri: String): JSONArray {
        val tabId = host.getActiveTabId()
        val (mime, text) = when (uri) {
            "cobalt://tabs" -> "application/json" to host.listTabsJson().toString(2)
            "cobalt://active-tab/dom" -> "text/html" to host.getDom(tabId, null, "html")
            "cobalt://active-tab/markdown" -> "text/markdown" to host.getArticleMarkdown(tabId, 24000)
            "cobalt://active-tab/a11y" -> "application/json" to host.getAccessibilityTree(tabId, 120)
            "cobalt://active-tab/console" -> "application/json" to host.getConsoleLogsJson(tabId, null, 100).toString(2)
            "cobalt://active-tab/network" -> "application/json" to host.getNetworkLogsJson(tabId, false, 100, null).toString(2)
            "cobalt://telemetry" -> "application/json" to host.getMemoryStatusJson().toString(2)
            "cobalt://profiles" -> "application/json" to host.listProfilesJson().toString(2)
            "cobalt://proxies" -> "application/json" to host.listProxiesJson().toString(2)
            else -> throw IllegalArgumentException("Unknown resource URI: $uri")
        }
        return JSONArray().put(
            JSONObject().apply {
                put("uri", uri)
                put("mimeType", mime)
                put("text", text)
            }
        )
    }

    private fun textResult(text: String, isError: Boolean = false): McpToolOutput =
        McpToolOutput(listOf(McpContentBlock.Text(text)), isError)

    private suspend fun invokeTool(name: String, args: JSONObject): McpToolOutput {
        val optTabId = args.optString("tabId").takeIf { it.isNotBlank() }
        return try {
            when (name) {
                // --- Vision & Screenshots ---
                "devtools_screenshot", "devtools_screenshot_annotated" -> {
                    val annotate = name == "devtools_screenshot_annotated"
                    val selector = args.optString("selector").takeIf { it.isNotBlank() }
                    val fullPage = args.optBoolean("fullPage", false)
                    val maxWidth = args.optInt("maxWidth", 800)
                    val quality = args.optInt("quality", if (annotate) 84 else 82)
                    val format = args.optString("format", "jpeg").ifBlank { "jpeg" }
                    val shot = host.captureScreenshot(optTabId, selector, fullPage, maxWidth, quality, format, annotate)
                    if (!shot.ok) {
                        textResult(shot.error ?: "Screenshot failed", isError = true)
                    } else {
                        val meta = JSONObject().apply {
                            put("url", shot.url)
                            put("title", shot.title)
                            put("width", shot.width)
                            put("height", shot.height)
                            put("mimeType", shot.mimeType)
                            put("bytes", shot.byteCount)
                            if (shot.annotatedMarksJson != null) {
                                put("marks", runCatching { JSONObject(shot.annotatedMarksJson) }.getOrDefault(shot.annotatedMarksJson))
                            }
                        }.toString(2)
                        McpToolOutput(
                            content = listOf(
                                McpContentBlock.Image(data = shot.base64, mimeType = shot.mimeType),
                                McpContentBlock.Text(meta)
                            ),
                            isError = false
                        )
                    }
                }
                "devtools_viewport_info" -> textResult(host.getViewportInfo(optTabId))

                // --- Tabs & Navigation ---
                "browser_list_tabs" -> textResult(
                    JSONObject().apply {
                        put("activeTabId", host.getActiveTabId() ?: "")
                        put("tabs", host.listTabsJson())
                    }.toString(2)
                )
                "browser_open_tab" -> {
                    val url = args.optString("url").takeIf { it.isNotBlank() }
                    val profileId = if (args.has("profileId") && !args.isNull("profileId")) args.optLong("profileId") else null
                    val bg = args.optBoolean("inBackground", false)
                    val newId = host.openTab(url, profileId, bg)
                    textResult(JSONObject().put("tabId", newId).put("url", url ?: "cobalt://home").toString(2))
                }
                "browser_navigate" -> {
                    val url = args.optString("url").ifBlank { args.optString("query") }
                    if (url.isBlank()) return textResult("Missing required 'url' argument", isError = true)
                    val resolved = host.navigate(optTabId, url)
                    textResult(JSONObject().put("ok", true).put("navigatedTo", resolved).toString(2))
                }
                "browser_select_tab" -> {
                    val tabId = optTabId ?: return textResult("Missing required 'tabId'", isError = true)
                    val ok = host.selectTab(tabId)
                    textResult(JSONObject().put("ok", ok).put("tabId", tabId).toString(), isError = !ok)
                }
                "browser_close_tab" -> {
                    val tabId = optTabId ?: host.getActiveTabId() ?: return textResult("No active tab", isError = true)
                    val ok = host.closeTab(tabId)
                    textResult(JSONObject().put("ok", ok).put("closedTabId", tabId).toString(), isError = !ok)
                }
                "browser_duplicate_tab" -> {
                    val newId = host.duplicateTab(optTabId) ?: return textResult("Tab not found", isError = true)
                    textResult(JSONObject().put("ok", true).put("newTabId", newId).toString())
                }
                "browser_close_other_tabs" -> {
                    val keepPinned = args.optBoolean("keepPinned", true)
                    val closed = host.closeOtherTabs(optTabId, keepPinned)
                    textResult(JSONObject().put("ok", true).put("closedCount", closed).toString())
                }
                "browser_go_back" -> textResult(JSONObject().put("ok", host.goBack(optTabId)).toString())
                "browser_go_forward" -> textResult(JSONObject().put("ok", host.goForward(optTabId)).toString())
                "browser_reload" -> {
                    val bypass = args.optBoolean("bypassCache", false)
                    textResult(JSONObject().put("ok", host.reload(optTabId, bypass)).toString())
                }
                "browser_stop_loading" -> textResult(JSONObject().put("ok", host.stopLoading(optTabId)).toString())
                "browser_wait_for_load" -> {
                    val timeout = args.optLong("timeoutMs", 8000L).coerceIn(500L, 30000L)
                    textResult(host.waitForLoad(optTabId, timeout).toString(2))
                }

                // --- DOM, Waiters & Smart Interaction ---
                "devtools_wait_for_selector" -> {
                    val selector = args.optString("selector")
                    if (selector.isBlank()) return textResult("Missing required 'selector'", isError = true)
                    val timeout = args.optLong("timeoutMs", 6000L).coerceIn(300L, 30000L)
                    val visible = args.optBoolean("visible", false)
                    textResult(host.waitForSelector(optTabId, selector, timeout, visible))
                }
                "devtools_eval_js" -> {
                    val code = args.optString("code")
                    if (code.isBlank()) return textResult("Missing required 'code'", isError = true)
                    textResult(host.evalJs(optTabId, code))
                }
                "devtools_get_dom" -> {
                    val selector = args.optString("selector").takeIf { it.isNotBlank() }
                    val mode = args.optString("mode", "html").ifBlank { "html" }
                    val maxChars = args.optInt("maxChars", 24000).coerceIn(500, 120000)
                    textResult(host.getDom(optTabId, selector, mode).take(maxChars))
                }
                "devtools_query_selector" -> {
                    val selector = args.optString("selector")
                    if (selector.isBlank()) return textResult("Missing required 'selector'", isError = true)
                    val limit = args.optInt("limit", 25)
                    val highlight = args.optBoolean("highlight", true)
                    textResult(host.querySelector(optTabId, selector, limit, highlight))
                }
                "devtools_get_accessibility_tree" -> {
                    val maxNodes = args.optInt("maxNodes", 80)
                    textResult(host.getAccessibilityTree(optTabId, maxNodes))
                }
                "devtools_get_forms" -> textResult(host.getForms(optTabId))
                "devtools_fill_form" -> {
                    val fields = args.optJSONObject("fields") ?: return textResult("Missing 'fields' JSON object", isError = true)
                    val submitSel = args.optString("submitSelector").takeIf { it.isNotBlank() }
                    textResult(host.fillForm(optTabId, fields, submitSel))
                }
                "devtools_click" -> {
                    val selector = args.optString("selector").takeIf { it.isNotBlank() }
                    val markId = if (args.has("markId") && !args.isNull("markId")) args.optInt("markId") else null
                    val x = if (args.has("x")) args.optDouble("x").toFloat() else null
                    val y = if (args.has("y")) args.optDouble("y").toFloat() else null
                    val dbl = args.optBoolean("doubleClick", false)
                    textResult(host.click(optTabId, selector, markId, x, y, dbl))
                }
                "devtools_hover" -> {
                    val selector = args.optString("selector")
                    if (selector.isBlank()) return textResult("Missing required 'selector'", isError = true)
                    textResult(host.hover(optTabId, selector))
                }
                "devtools_select_option" -> {
                    val selector = args.optString("selector")
                    if (selector.isBlank()) return textResult("Missing required 'selector'", isError = true)
                    val value = args.optString("value").takeIf { it.isNotBlank() }
                    val label = args.optString("label").takeIf { it.isNotBlank() }
                    val idx = if (args.has("index") && !args.isNull("index")) args.optInt("index") else null
                    textResult(host.selectOption(optTabId, selector, value, label, idx))
                }
                "devtools_press_key" -> {
                    val key = args.optString("key")
                    if (key.isBlank()) return textResult("Missing required 'key'", isError = true)
                    val selector = args.optString("selector").takeIf { it.isNotBlank() }
                    textResult(host.pressKey(optTabId, key, selector))
                }
                "devtools_focus_blur" -> {
                    val selector = args.optString("selector")
                    if (selector.isBlank()) return textResult("Missing required 'selector'", isError = true)
                    val focus = args.optBoolean("focus", true)
                    textResult(host.focusOrBlur(optTabId, selector, focus))
                }
                "devtools_type" -> {
                    val selector = args.optString("selector")
                    val text = args.optString("text")
                    if (selector.isBlank()) return textResult("Missing required 'selector'", isError = true)
                    val submit = args.optBoolean("submit", false)
                    textResult(host.type(optTabId, selector, text, submit))
                }
                "devtools_scroll" -> {
                    val dx = args.optInt("dx", 0)
                    val dy = args.optInt("dy", 500)
                    val selector = args.optString("selector").takeIf { it.isNotBlank() }
                    val position = args.optString("position").takeIf { it.isNotBlank() }
                    textResult(host.scroll(optTabId, dx, dy, selector, position))
                }
                "devtools_find_in_page" -> {
                    val q = args.optString("query")
                    if (q.isBlank()) return textResult("Missing required 'query'", isError = true)
                    val maxMatches = args.optInt("maxMatches", 20)
                    textResult(host.findInPage(optTabId, q, maxMatches))
                }
                "devtools_highlight_elements" -> {
                    val selector = args.optString("selector")
                    if (selector.isBlank()) return textResult("Missing required 'selector'", isError = true)
                    val color = args.optString("color", "#00E5FF").ifBlank { "#00E5FF" }
                    textResult(host.highlightElements(optTabId, selector, color))
                }
                "devtools_clear_overlays" -> textResult(host.clearOverlays(optTabId))

                // --- Content Extraction & Media ---
                "devtools_extract_links" -> {
                    val filter = args.optString("filter").takeIf { it.isNotBlank() }
                    val limit = args.optInt("limit", 50)
                    textResult(host.extractLinks(optTabId, filter, limit))
                }
                "devtools_extract_tables" -> textResult(host.extractTables(optTabId, args.optInt("maxTables", 10)))
                "devtools_extract_images" -> {
                    val onlyBroken = args.optBoolean("onlyBroken", false)
                    val limit = args.optInt("limit", 60)
                    textResult(host.extractImages(optTabId, onlyBroken, limit))
                }
                "devtools_extract_media" -> textResult(host.extractMedia(optTabId))
                "devtools_control_media" -> {
                    val action = args.optString("action")
                    if (action.isBlank()) return textResult("Missing 'action'", isError = true)
                    val sel = args.optString("selector").takeIf { it.isNotBlank() }
                    val sec = if (args.has("seconds") && !args.isNull("seconds")) args.optDouble("seconds") else null
                    val rate = if (args.has("rate") && !args.isNull("rate")) args.optDouble("rate") else null
                    textResult(host.controlMedia(optTabId, action, sel, sec, rate))
                }
                "devtools_get_article_markdown" -> textResult(host.getArticleMarkdown(optTabId, args.optInt("maxChars", 18000)))
                "devtools_get_selection" -> textResult(JSONObject().put("selection", host.getSelectionText(optTabId)).toString())
                "devtools_get_computed_styles" -> {
                    val selector = args.optString("selector")
                    if (selector.isBlank()) return textResult("Missing required 'selector'", isError = true)
                    val propsArr = args.optJSONArray("properties")
                    val props = propsArr?.let { a -> (0 until a.length()).map { a.optString(it) } }
                    textResult(host.getComputedStyles(optTabId, selector, props))
                }

                // --- CSS, Rendering & Zoom ---
                "devtools_inject_css" -> {
                    val css = args.optString("css")
                    if (css.isBlank()) return textResult("Missing required 'css'", isError = true)
                    textResult(host.injectCss(optTabId, css))
                }
                "devtools_remove_injected_css" -> textResult(host.removeInjectedCss(optTabId))
                "devtools_toggle_feature" -> {
                    val feature = args.optString("feature")
                    if (feature.isBlank()) return textResult("Missing 'feature'", isError = true)
                    val enabled = if (args.has("enabled") && !args.isNull("enabled")) args.optBoolean("enabled") else null
                    textResult(host.toggleTabFeature(optTabId, feature, enabled).toString(2))
                }
                "devtools_set_zoom" -> {
                    val zoom = args.optInt("zoomPercent", 100)
                    val ok = host.setTextZoom(optTabId, zoom)
                    textResult(JSONObject().put("ok", ok).put("zoomPercent", zoom).toString(), isError = !ok)
                }

                // --- Network, Console, Storage & Security ---
                "devtools_get_console" -> {
                    val level = args.optString("level").takeIf { it.isNotBlank() }
                    val limit = args.optInt("limit", 50).coerceIn(1, 200)
                    textResult(host.getConsoleLogsJson(optTabId, level, limit).toString(2))
                }
                "devtools_get_network" -> {
                    val onlyBlocked = args.optBoolean("onlyBlocked", false)
                    val urlFilter = args.optString("urlFilter").takeIf { it.isNotBlank() }
                    val limit = args.optInt("limit", 60).coerceIn(1, 200)
                    textResult(host.getNetworkLogsJson(optTabId, onlyBlocked, limit, urlFilter).toString(2))
                }
                "devtools_clear_logs" -> {
                    host.clearLogs(optTabId)
                    textResult(JSONObject().put("ok", true).toString())
                }
                "devtools_http_fetch" -> {
                    val url = args.optString("url")
                    if (url.isBlank()) return textResult("Missing required 'url'", isError = true)
                    val method = args.optString("method", "GET").ifBlank { "GET" }
                    val headers = args.optJSONObject("headers")
                    val body = args.optString("body").takeIf { it.isNotEmpty() }
                    val maxChars = args.optInt("maxChars", 24000).coerceIn(500, 120000)
                    textResult(host.httpFetch(url, method, headers, body, maxChars).toString(2))
                }
                "devtools_inspect_ssl" -> textResult(host.inspectSslJson(optTabId).toString(2))
                "devtools_get_storage" -> {
                    val type = args.optString("storageType", "localStorage")
                    textResult(host.getStorageJson(optTabId, type).toString(2))
                }
                "devtools_set_storage" -> {
                    val type = args.optString("storageType", "localStorage")
                    val key = args.optString("key")
                    if (key.isBlank()) return textResult("Missing 'key'", isError = true)
                    val value = if (args.has("value") && !args.isNull("value")) args.optString("value") else null
                    val ok = host.setStorageItem(optTabId, type, key, value)
                    textResult(JSONObject().put("ok", ok).put("key", key).toString(), isError = !ok)
                }
                "devtools_clear_storage" -> {
                    val type = args.optString("storageType", "localStorage")
                    val ok = host.clearStorage(optTabId, type)
                    textResult(JSONObject().put("ok", ok).put("storageType", type).toString(), isError = !ok)
                }
                "devtools_get_cookies" -> {
                    val url = args.optString("url").takeIf { it.isNotBlank() }
                    textResult(host.getCookiesJson(optTabId, url).toString(2))
                }
                "devtools_set_cookie" -> {
                    val url = args.optString("url").takeIf { it.isNotBlank() }
                    val cname = args.optString("name")
                    val cval = args.optString("value")
                    if (cname.isBlank()) return textResult("Missing cookie 'name'", isError = true)
                    val domain = args.optString("domain").takeIf { it.isNotBlank() }
                    val path = args.optString("path", "/").ifBlank { "/" }
                    val secure = args.optBoolean("secure", true)
                    val ok = host.setCookie(url, cname, cval, domain, path, secure)
                    textResult(JSONObject().put("ok", ok).put("name", cname).toString(), isError = !ok)
                }
                "devtools_delete_cookie" -> {
                    val url = args.optString("url").takeIf { it.isNotBlank() }
                    val cname = args.optString("name").takeIf { it.isNotBlank() }
                    val ok = host.deleteCookie(url, cname)
                    textResult(JSONObject().put("ok", ok).toString(), isError = !ok)
                }
                "devtools_performance_metrics" -> textResult(host.runPerformanceAudit(optTabId))
                "devtools_audit_page" -> textResult(host.inspectPageTech(optTabId))

                // --- Bookmarks, History, Downloads & Sessions ---
                "browser_list_bookmarks" -> {
                    val q = args.optString("query").takeIf { it.isNotBlank() }
                    textResult(host.listBookmarksJson(q).toString(2))
                }
                "browser_add_bookmark" -> {
                    val url = args.optString("url").takeIf { it.isNotBlank() }
                    val title = args.optString("title").takeIf { it.isNotBlank() }
                    textResult(host.addBookmark(url, title).toString(2))
                }
                "browser_delete_bookmark" -> {
                    val bid = args.optLong("bookmarkId", -1L)
                    if (bid <= 0L) return textResult("Missing valid 'bookmarkId'", isError = true)
                    val ok = host.deleteBookmark(bid)
                    textResult(JSONObject().put("ok", ok).put("bookmarkId", bid).toString(), isError = !ok)
                }
                "browser_list_history" -> {
                    val q = args.optString("query").takeIf { it.isNotBlank() }
                    val lim = args.optInt("limit", 40).coerceIn(1, 200)
                    textResult(host.listHistoryJson(q, lim).toString(2))
                }
                "browser_clear_history" -> textResult(JSONObject().put("ok", host.clearHistory()).toString())
                "browser_list_downloads" -> textResult(host.listDownloadsJson().toString(2))
                "browser_start_download" -> {
                    val url = args.optString("url")
                    if (url.isBlank()) return textResult("Missing 'url'", isError = true)
                    val ok = host.startDownload(url)
                    textResult(JSONObject().put("ok", ok).put("url", url).toString(), isError = !ok)
                }
                "browser_list_sessions" -> textResult(host.listSessionsJson().toString(2))
                "browser_save_session" -> textResult(host.saveSession(args.optString("name").takeIf { it.isNotBlank() }).toString(2))
                "browser_restore_session" -> {
                    val sid = args.optLong("sessionId", -1L)
                    if (sid <= 0L) return textResult("Missing valid 'sessionId'", isError = true)
                    val ok = host.restoreSession(sid)
                    textResult(JSONObject().put("ok", ok).put("sessionId", sid).toString(), isError = !ok)
                }

                // --- Profiles, Proxies, Extensions, Memory & Notifications ---
                "browser_list_profiles" -> textResult(host.listProfilesJson().toString(2))
                "browser_switch_profile" -> {
                    val pid = args.optLong("profileId", -1L)
                    if (pid <= 0L) return textResult("Missing valid 'profileId'", isError = true)
                    val ok = host.switchProfile(pid)
                    textResult(JSONObject().put("ok", ok).put("profileId", pid).toString(), isError = !ok)
                }
                "browser_create_profile" -> {
                    val pname = args.optString("name")
                    if (pname.isBlank()) return textResult("Missing 'name'", isError = true)
                    val incog = args.optBoolean("isIncognito", false)
                    val adBlock = args.optBoolean("adBlockEnabled", true)
                    val fp = args.optBoolean("fingerprintProtection", true)
                    textResult(host.createProfile(pname, incog, adBlock, fp).toString(2))
                }
                "browser_list_proxies" -> textResult(host.listProxiesJson().toString(2))
                "browser_set_proxy" -> {
                    val pid = if (args.has("proxyId") && !args.isNull("proxyId")) args.optLong("proxyId") else null
                    val ok = host.setProfileProxy(pid)
                    textResult(JSONObject().put("ok", ok).put("proxyId", pid ?: JSONObject.NULL).toString(), isError = !ok)
                }
                "browser_test_proxy" -> {
                    val pid = args.optLong("proxyId", -1L)
                    if (pid <= 0L) return textResult("Missing valid 'proxyId'", isError = true)
                    textResult(host.testProxy(pid).toString(2))
                }
                "browser_list_extensions" -> textResult(host.listExtensionsJson().toString(2))
                "browser_run_extension" -> {
                    val extId = args.optLong("extensionId", -1L)
                    if (extId <= 0L) return textResult("Missing valid 'extensionId'", isError = true)
                    val ok = host.runExtension(extId, optTabId)
                    textResult(JSONObject().put("ok", ok).put("extensionId", extId).toString(), isError = !ok)
                }
                "browser_install_userscript" -> {
                    val code = args.optString("scriptCode")
                    if (code.isBlank()) return textResult("Missing 'scriptCode'", isError = true)
                    val ename = args.optString("name").takeIf { it.isNotBlank() }
                    val css = args.optString("cssCode").takeIf { it.isNotBlank() }
                    val patterns = args.optString("matchPatterns").takeIf { it.isNotBlank() }
                    textResult(host.installUserscript(ename, code, css, patterns).toString(2))
                }
                "browser_memory_status" -> textResult(host.getMemoryStatusJson().toString(2))
                "browser_hibernate_idle" -> {
                    val force = args.optBoolean("forceAllNonActive", false)
                    val count = host.hibernateIdle(force)
                    textResult(JSONObject().put("hibernatedCount", count).toString())
                }
                "browser_purge_cache" -> {
                    val freed = host.purgeCacheAndStorage()
                    textResult(JSONObject().put("ok", true).put("freedBytes", freed).put("freedKb", freed / 1024L).toString())
                }
                "browser_send_notification" -> {
                    val title = args.optString("title")
                    val body = args.optString("body")
                    if (title.isBlank() || body.isBlank()) return textResult("Missing 'title' or 'body'", isError = true)
                    val ok = host.sendNotification(title, body, optTabId)
                    textResult(JSONObject().put("ok", ok).toString(), isError = !ok)
                }

                // --- Interactive Verification & Human-in-the-Loop Handoff ---
                "devtools_detect_challenge" -> textResult(host.detectChallenge(optTabId))
                "browser_set_compatibility_mode" -> {
                    val enabled = args.optBoolean("enabled", true)
                    val reload = args.optBoolean("reload", true)
                    val ok = host.setCompatibilityMode(optTabId, enabled, reload)
                    textResult(JSONObject().put("ok", ok).put("compatibilityMode", enabled).put("reloaded", reload).toString(), isError = !ok)
                }
                "browser_request_human_verification" -> {
                    val message = args.optString("message").takeIf { it.isNotBlank() }
                    val compat = args.optBoolean("enableCompatibilityMode", true)
                    val waitFor = args.optBoolean("waitForResolution", false)
                    val timeout = args.optLong("timeoutMs", 45_000L).coerceIn(2_000L, 120_000L)
                    textResult(host.requestHumanVerification(optTabId, message, compat, waitFor, timeout).toString(2))
                }
                "browser_open_external_browser" -> {
                    val url = args.optString("url").takeIf { it.isNotBlank() }
                    val ok = host.openExternalBrowser(optTabId, url)
                    textResult(JSONObject().put("ok", ok).toString(), isError = !ok)
                }

                else -> extraRegistry.byName[name]?.handler?.invoke(args)
                    ?: textResult("Unknown MCP tool: $name", isError = true)
            }
        } catch (err: Exception) {
            textResult("Tool execution error ($name): ${err.message}", isError = true)
        }
    }

    private fun promptMeta(name: String, description: String): JSONObject =
        JSONObject().put("name", name).put("description", description)

    private fun resourceMeta(uri: String, name: String, desc: String, mime: String): JSONObject =
        JSONObject().apply {
            put("uri", uri)
            put("name", name)
            put("description", desc)
            put("mimeType", mime)
        }

    private fun jsonRpcSuccess(id: Any, result: JSONObject): JSONObject =
        JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", id)
            put("result", result)
        }

    private fun jsonRpcError(id: Any, code: Int, message: String): JSONObject =
        JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", id)
            put("error", JSONObject().apply {
                put("code", code)
                put("message", message)
            })
        }

    private data class HttpRequestData(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: String
    )

    private fun readHttpRequest(input: BufferedInputStream): HttpRequestData? {
        val headerBytes = ArrayList<Byte>(1024)
        var prev3 = 0
        var prev2 = 0
        var prev1 = 0
        while (true) {
            val b = input.read()
            if (b == -1) return null
            headerBytes.add(b.toByte())
            if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) break
            if (prev1 == '\n'.code && b == '\n'.code) break
            prev3 = prev2
            prev2 = prev1
            prev1 = b
            if (headerBytes.size > 64 * 1024) return null
        }
        val headerText = String(headerBytes.toByteArray(), StandardCharsets.UTF_8)
        val lines = headerText.split(Regex("\r?\n")).filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val requestLine = lines.first().split(' ')
        if (requestLine.size < 2) return null
        val method = requestLine[0].uppercase()
        val path = requestLine[1]
        val headers = mutableMapOf<String, String>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            val colon = line.indexOf(':')
            if (colon > 0) {
                headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
            }
        }

        val bodyBytes = when {
            headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true -> readChunkedBody(input)
            else -> {
                val len = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 4 * 1024 * 1024) ?: 0
                val buf = ByteArray(len)
                var offset = 0
                while (offset < len) {
                    val read = input.read(buf, offset, len - offset)
                    if (read <= 0) break
                    offset += read
                }
                if (offset == len) buf else buf.copyOf(offset)
            }
        }
        return HttpRequestData(method, path, headers, String(bodyBytes, StandardCharsets.UTF_8))
    }

    private fun readChunkedBody(input: BufferedInputStream): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val lineBuf = StringBuilder()
        fun readLineAscii(): String? {
            lineBuf.setLength(0)
            while (true) {
                val b = input.read()
                if (b == -1) return if (lineBuf.isEmpty()) null else lineBuf.toString()
                if (b == '\n'.code) {
                    if (lineBuf.isNotEmpty() && lineBuf.last() == '\r') {
                        lineBuf.setLength(lineBuf.length - 1)
                    }
                    return lineBuf.toString()
                }
                lineBuf.append(b.toChar())
            }
        }
        while (true) {
            val sizeLine = readLineAscii() ?: break
            val chunkSize = sizeLine.substringBefore(';').trim().toIntOrNull(16) ?: break
            if (chunkSize == 0) {
                readLineAscii()
                break
            }
            val buf = ByteArray(chunkSize)
            var off = 0
            while (off < chunkSize) {
                val n = input.read(buf, off, chunkSize - off)
                if (n <= 0) break
                off += n
            }
            out.write(buf, 0, off)
            readLineAscii()
        }
        return out.toByteArray()
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split('&').mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) null
            else part.substring(0, idx) to java.net.URLDecoder.decode(part.substring(idx + 1), "UTF-8")
        }.toMap()
    }

    private fun writeJsonResponse(
        out: BufferedOutputStream,
        code: Int,
        json: String,
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        val headers = LinkedHashMap<String, String>()
        headers["Content-Type"] = "application/json; charset=utf-8"
        headers.putAll(extraHeaders)
        writeHttpResponse(
            out,
            code,
            if (code == 200) "OK" else "Error",
            headers,
            json.toByteArray(StandardCharsets.UTF_8)
        )
    }

    private fun writeHttpResponse(
        out: BufferedOutputStream,
        code: Int,
        reason: String,
        headers: Map<String, String>,
        body: ByteArray
    ) {
        val head = buildString {
            append("HTTP/1.1 $code $reason\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Connection: close\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, DELETE, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type, Mcp-Session-Id, Authorization\r\n")
            headers.forEach { (k, v) -> append("$k: $v\r\n") }
            append("\r\n")
        }
        out.write(head.toByteArray(StandardCharsets.UTF_8))
        if (body.isNotEmpty()) out.write(body)
        out.flush()
    }

    private fun resolveLanIpv4(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList()
            ?.flatMap { it.inetAddresses.toList() }
            ?.firstOrNull { addr -> !addr.isLoopbackAddress && addr is Inet4Address }
            ?.hostAddress
    }.getOrNull()

}
