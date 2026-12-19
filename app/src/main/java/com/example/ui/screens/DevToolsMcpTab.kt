package com.example.ui.screens

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BrowserUiSettings
import com.example.engine.McpServerState
import com.example.engine.ScreenshotCaptureResult
import com.example.ui.BrowserViewModel
import com.example.ui.theme.CobaltDanger
import com.example.ui.theme.CobaltIcons
import com.example.ui.theme.CobaltSuccess
import org.json.JSONObject

private fun decodeBase64ToImageBitmap(base64: String): ImageBitmap? = runCatching {
    if (base64.isBlank()) return null
    val bytes = Base64.decode(base64, Base64.DEFAULT)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}.getOrNull()

private fun formatRpcResponseForDisplay(rawJson: String): Pair<String, ImageBitmap?> {
    var extractedBitmap: ImageBitmap? = null
    val display = runCatching {
        val root = JSONObject(rawJson)
        val result = root.optJSONObject("result")
        val content = result?.optJSONArray("content")
        if (content != null) {
            for (i in 0 until content.length()) {
                val item = content.optJSONObject(i) ?: continue
                if (item.optString("type") == "image") {
                    val data = item.optString("data")
                    if (data.isNotBlank()) {
                        if (extractedBitmap == null) {
                            extractedBitmap = decodeBase64ToImageBitmap(data)
                        }
                        item.put("data", "<base64 image ${data.length} chars>")
                    }
                }
            }
        }
        root.toString(2)
    }.getOrElse { rawJson }
    return display to extractedBitmap
}

@Composable
fun DevToolsMcpServerTab(
    mcpState: McpServerState,
    uiSettings: BrowserUiSettings,
    context: Context,
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier
) {
    val host = if (uiSettings.mcpAllowLan && mcpState.lanIpAddress != null) mcpState.lanIpAddress else "127.0.0.1"
    val port = mcpState.port
    val httpMcpUrl = "http://$host:$port/mcp"
    val sseUrl = "http://$host:$port/sse"
    val stdioUrl = "http://$host:$port/stdio"
    val categoryCounts = remember { viewModel.getMcpToolCategories() }
    val toolCount = remember(categoryCounts) { categoryCounts.values.sum() }
    var explorerQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("ALL") }
    val filteredTools = remember(explorerQuery, selectedCategory) {
        viewModel.searchMcpTools(
            query = explorerQuery,
            category = selectedCategory.takeIf { it != "ALL" },
            limit = 40
        )
    }
    val clientSnippet = """
        {
          "mcpServers": {
            "cobalt-browser": {
              "url": "$httpMcpUrl"
            },
            "cobalt-stdio-adb": {
              "command": "socat",
              "args": ["STDIO", "TCP:127.0.0.1:$port"]
            }
          }
        }
    """.trimIndent()

    var rpcInput by remember {
        mutableStateOf("""{"jsonrpc":"2.0","id":1,"method":"tools/list"}""")
    }
    var rpcOutput by remember { mutableStateOf("") }
    var rpcDisplayOutput by remember { mutableStateOf("") }
    var previewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var previewMeta by remember { mutableStateOf("") }
    var isCapturing by remember { mutableStateOf(false) }

    val presets = remember {
        listOf(
            "initialize" to """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05"}}""",
            "tools/list" to """{"jsonrpc":"2.0","id":2,"method":"tools/list"}""",
            "screenshot" to """{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"devtools_screenshot","arguments":{"maxWidth":720,"quality":80}}}""",
            "som_vision" to """{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"devtools_screenshot_annotated","arguments":{"maxWidth":720}}}""",
            "a11y_tree" to """{"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"devtools_get_accessibility_tree","arguments":{"maxNodes":50}}}""",
            "markdown" to """{"jsonrpc":"2.0","id":6,"method":"tools/call","params":{"name":"devtools_get_article_markdown","arguments":{"maxChars":6000}}}""",
            "tables" to """{"jsonrpc":"2.0","id":7,"method":"tools/call","params":{"name":"devtools_extract_tables","arguments":{}}}""",
            "ssl" to """{"jsonrpc":"2.0","id":8,"method":"tools/call","params":{"name":"devtools_inspect_ssl","arguments":{}}}""",
            "detect_challenge" to """{"jsonrpc":"2.0","id":9,"method":"tools/call","params":{"name":"devtools_detect_challenge","arguments":{}}}""",
            "human_verify" to """{"jsonrpc":"2.0","id":10,"method":"tools/call","params":{"name":"browser_request_human_verification","arguments":{"enableCompatibilityMode":true,"waitForResolution":false}}}""",
            "compat_on" to """{"jsonrpc":"2.0","id":11,"method":"tools/call","params":{"name":"browser_set_compatibility_mode","arguments":{"enabled":true,"reload":true}}}""",
            "prompts" to """{"jsonrpc":"2.0","id":12,"method":"prompts/list"}""",
            "list_tabs" to """{"jsonrpc":"2.0","id":13,"method":"tools/call","params":{"name":"browser_list_tabs","arguments":{}}}""",
            "perf_audit" to """{"jsonrpc":"2.0","id":14,"method":"tools/call","params":{"name":"devtools_performance_metrics","arguments":{}}}""",
            "memory" to """{"jsonrpc":"2.0","id":15,"method":"tools/call","params":{"name":"browser_memory_status","arguments":{}}}""",
            "categories" to """{"jsonrpc":"2.0","id":16,"method":"tools/call","params":{"name":"mcp_list_categories","arguments":{}}}""",
            "search_tools" to """{"jsonrpc":"2.0","id":17,"method":"tools/call","params":{"name":"mcp_search_tools","arguments":{"query":"hash","limit":15}}}"""
        )
    }

    fun runRpcLine(line: String) {
        viewModel.executeMcpStdioLine(line) { raw ->
            rpcOutput = raw
            val (formatted, bmp) = formatRpcResponseForDisplay(raw)
            rpcDisplayOutput = formatted
            if (bmp != null) {
                previewBitmap = bmp
                previewMeta = "Captured from MCP Vision tool response"
            }
        }
    }

    fun handleVisionCapture(annotated: Boolean) {
        isCapturing = true
        viewModel.captureActiveScreenshot(annotateInteractive = annotated) { res: ScreenshotCaptureResult ->
            isCapturing = false
            if (res.ok) {
                previewBitmap = decodeBase64ToImageBitmap(res.base64)
                val marksCount = runCatching {
                    JSONObject(res.annotatedMarksJson.orEmpty()).optInt("count", 0)
                }.getOrDefault(0)
                val kb = res.byteCount / 1024
                previewMeta = buildString {
                    append("${res.width}x${res.height} • ${res.mimeType.uppercase()} (${kb} KB)")
                    if (annotated) append(" • $marksCount Set-of-Marks boxes")
                }
            } else {
                previewMeta = "Capture failed: ${res.error ?: "No active WebView"}"
            }
        }
    }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            CobaltIcons.Hub,
                            contentDescription = null,
                            tint = if (mcpState.isRunning) CobaltSuccess else CobaltDanger
                        )
                        Column {
                            Text(
                                if (mcpState.isRunning) "MCP Server LIVE on :$port" else "MCP Server Stopped",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (mcpState.isRunning) CobaltSuccess else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "$toolCount tools • ${categoryCounts.size} packs • 9 resources • Vision • ${mcpState.totalRequests} calls",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = mcpState.isRunning,
                        onCheckedChange = { viewModel.setMcpServerEnabled(it) },
                        modifier = Modifier.testTag("mcp_devtools_toggle")
                    )
                }

                if (mcpState.lastError != null) {
                    Text(
                        "Bind warning: ${mcpState.lastError}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CobaltDanger
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        if (uiSettings.mcpAllowLan) "Bind: 0.0.0.0 (LAN ${mcpState.lanIpAddress ?: "N/A"})" else "Bind: 127.0.0.1 (Localhost)",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Switch(
                        checked = uiSettings.mcpAllowLan,
                        onCheckedChange = { viewModel.setMcpAllowLan(it) }
                    )
                }
            }
        }

        // Vision Model Screenshot Preview Card
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Vision Model Screenshot (MCP Image Block)", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Zero-permission WebView capture sends base64 image + text directly to Vision AI agents, with optional Set-of-Marks [1..N] tap labels.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { handleVisionCapture(annotated = false) },
                        enabled = !isCapturing,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("mcp_capture_viewport_btn")
                    ) {
                        Icon(CobaltIcons.FindInPage, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Capture Viewport", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { handleVisionCapture(annotated = true) },
                        enabled = !isCapturing,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("mcp_capture_som_btn")
                    ) {
                        Icon(CobaltIcons.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Annotated SoM", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (previewMeta.isNotBlank()) {
                    Text(
                        previewMeta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                previewBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp,
                        contentDescription = "Captured WebView Screenshot Preview",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    )
                }
            }
        }

        // Transports & Copy Config
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Endpoints (HTTP / SSE / Stdio)", style = MaterialTheme.typography.titleSmall)
                    IconButton(onClick = { copyToClipboard(context, viewModel, "MCP Config JSON", clientSnippet) }) {
                        Icon(CobaltIcons.ContentCopy, contentDescription = "Copy MCP Config")
                    }
                }
                Text("Streamable HTTP: $httpMcpUrl", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace))
                Text("HTTP + SSE: $sseUrl", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace))
                Text("Stdio NDJSON: $stdioUrl", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace))
                Text("Stdio TCP: tcp://$host:$port  |  adb forward tcp:$port tcp:$port", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.primary)
            }
        }

        // Interactive Stdio JSON-RPC Tester
        Text("Live Stdio / JSON-RPC Tool Tester", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            presets.forEach { (label, payload) ->
                FilterChip(
                    selected = rpcInput == payload,
                    onClick = {
                        rpcInput = payload
                        runRpcLine(payload)
                    },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = rpcInput,
                onValueChange = { rpcInput = it },
                label = { Text("JSON-RPC 2.0 NDJSON Line") },
                textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { runRpcLine(rpcInput) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("mcp_run_rpc_button")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Execute JSON-RPC")
            }
        }

        if (rpcDisplayOutput.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Response", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        IconButton(onClick = { copyToClipboard(context, viewModel, "MCP Response", rpcOutput) }) {
                            Icon(CobaltIcons.ContentCopy, contentDescription = "Copy Response", modifier = Modifier.size(16.dp))
                        }
                    }
                    Text(
                        rpcDisplayOutput.take(5000),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace)
                    )
                }
            }
        }

        // Tool Catalog Explorer (450+ Tools)
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Tool Catalog Explorer ($toolCount)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${filteredTools.size} shown",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedTextField(
                    value = explorerQuery,
                    onValueChange = { explorerQuery = it },
                    label = { Text("Search tools (e.g. dom, ssl, sha256, scrape)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mcp_tool_search_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == "ALL",
                        onClick = { selectedCategory = "ALL" },
                        label = { Text("ALL ($toolCount)", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    categoryCounts.forEach { (cat, count) ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = {
                                Text(
                                    "${cat.replace('_', ' ')} ($count)",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                filteredTools.take(25).forEach { (cat, spec) ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                rpcInput = """{"jsonrpc":"2.0","id":100,"method":"tools/call","params":{"name":"${spec.name}","arguments":{}}}"""
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    spec.name,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    cat,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                spec.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Agent Call Feed
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Agent Call Feed (${mcpState.recentLogs.size})", style = MaterialTheme.typography.titleSmall)
            IconButton(onClick = { viewModel.clearMcpLogs() }) {
                Icon(CobaltIcons.DeleteSweep, contentDescription = "Clear MCP Logs")
            }
        }
        if (mcpState.recentLogs.isEmpty()) {
            Text(
                "No MCP requests yet. Agents can connect to port $port via Streamable HTTP (/mcp), SSE (/sse), or Stdio NDJSON (/stdio or raw TCP).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            mcpState.recentLogs.take(20).forEach { log ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(log.transport, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            Text(log.toolName ?: log.method, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.weight(1f))
                            Text("${log.durationMs} ms", style = MaterialTheme.typography.labelSmall, color = if (log.isError) CobaltDanger else CobaltSuccess)
                        }
                        if (log.summary.isNotBlank()) {
                            Text(log.summary, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}
