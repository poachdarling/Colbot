package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.webkit.ConsoleMessage
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.ConsoleEntry
import com.example.engine.CookieItem
import com.example.engine.NetworkRequestLog
import com.example.ui.BrowserViewModel
import com.example.ui.theme.CobaltDanger
import com.example.ui.theme.CobaltIcons
import com.example.ui.theme.CobaltSuccess
import com.example.ui.theme.CobaltWarning
import org.json.JSONArray
import org.json.JSONObject

internal fun copyToClipboard(context: Context, viewModel: BrowserViewModel, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    viewModel.showBanner("Copied $label")
}

@Composable
fun DevToolsConsoleTab(
    consoleLogs: List<ConsoleEntry>,
    context: Context,
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier
) {
    var replCode by remember { mutableStateOf("document.title + ' | ' + location.href") }
    var replOutput by remember { mutableStateOf("") }
    var levelFilter by remember { mutableStateOf("ALL") }

    val quickSnippets = remember {
        listOf(
            "href" to "location.href",
            "title" to "document.title",
            "dom-count" to "document.querySelectorAll('*').length",
            "cookies" to "document.cookie",
            "links" to "document.links.length",
            "perf-ms" to "Math.round(performance.now()) + ' ms'"
        )
    }
    val filteredLogs = remember(consoleLogs, levelFilter) {
        if (levelFilter == "ALL") consoleLogs.reversed()
        else consoleLogs.filter { it.level.name == levelFilter }.reversed()
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            quickSnippets.forEach { (label, code) ->
                FilterChip(
                    selected = replCode == code,
                    onClick = {
                        replCode = code
                        viewModel.evaluateJsRepl(code) { replOutput = it }
                    },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = replCode,
                onValueChange = { replCode = it },
                label = { Text("Evaluate JS") },
                textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = { viewModel.evaluateJsRepl(replCode) { replOutput = it } }) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Run JS")
            }
        }

        if (replOutput.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "=> $replOutput",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { copyToClipboard(context, viewModel, "JS result", replOutput) }) {
                        Icon(CobaltIcons.ContentCopy, contentDescription = "Copy Output", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("ALL", "ERROR", "WARNING", "LOG").forEach { lvl ->
                FilterChip(
                    selected = levelFilter == lvl,
                    onClick = { levelFilter = lvl },
                    label = { Text(lvl, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(filteredLogs, key = { it.id }) { entry ->
                val tint = when (entry.level) {
                    ConsoleMessage.MessageLevel.ERROR -> CobaltDanger
                    ConsoleMessage.MessageLevel.WARNING -> CobaltWarning
                    else -> MaterialTheme.colorScheme.onSurface
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(entry.message, style = MaterialTheme.typography.labelSmall, color = tint)
                        if (entry.sourceId.isNotBlank()) {
                            Text(
                                "${entry.sourceId}:${entry.lineNumber}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DevToolsNetworkTab(
    networkLogs: List<NetworkRequestLog>,
    context: Context,
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier
) {
    var filterMode by remember { mutableStateOf("ALL") }
    var search by remember { mutableStateOf("") }
    val filtered = remember(networkLogs, filterMode, search) {
        networkLogs.filter { log ->
            val modeOk = when (filterMode) {
                "BLOCKED" -> log.wasBlocked
                "MAIN" -> log.isMainFrame
                else -> true
            }
            val qOk = search.isBlank() || log.url.contains(search, ignoreCase = true)
            modeOk && qOk
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("ALL", "MAIN", "BLOCKED").forEach { mode ->
                FilterChip(
                    selected = filterMode == mode,
                    onClick = { filterMode = mode },
                    label = { Text(mode, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Filter URL / domain...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        LazyColumn(
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(filtered, key = { it.id }) { log ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(log.method, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                if (log.isMainFrame) {
                                    Text("DOC", style = MaterialTheme.typography.labelSmall, color = CobaltWarning)
                                }
                                Text(
                                    if (log.wasBlocked) "BLOCKED" else "ALLOWED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (log.wasBlocked) CobaltDanger else CobaltSuccess
                                )
                            }
                            Text(log.url, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (log.headersSummary.isNotBlank()) {
                                Text(
                                    log.headersSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = {
                            copyToClipboard(context, viewModel, "cURL", "curl -X ${log.method} '${log.url}'")
                        }) {
                            Icon(CobaltIcons.ContentCopy, contentDescription = "Copy cURL")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DevToolsDomInspectorTab(
    pageSource: String,
    onRefreshSource: () -> Unit,
    context: Context,
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier
) {
    var mode by remember { mutableStateOf("QUERY") }
    var selector by remember { mutableStateOf("a, button, h1, input") }
    var queryOutput by remember { mutableStateOf("") }
    var cssInput by remember { mutableStateOf("/* Live CSS */\nbody { scroll-behavior: smooth; }") }
    var linkFilter by remember { mutableStateOf("") }
    var linksOutput by remember { mutableStateOf("") }
    var inspectorOutput by remember { mutableStateOf("") }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(selected = mode == "QUERY", onClick = { mode = "QUERY" }, label = { Text("Selector") }, modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(selected = mode == "A11Y", onClick = {
                mode = "A11Y"
                viewModel.inspectActiveA11yTree { inspectorOutput = it }
            }, label = { Text("A11y Tree") }, modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(selected = mode == "MARKDOWN", onClick = {
                mode = "MARKDOWN"
                viewModel.extractActiveArticleMarkdown { inspectorOutput = it }
            }, label = { Text("Markdown") }, modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(selected = mode == "TABLES", onClick = {
                mode = "TABLES"
                viewModel.extractActiveTables { inspectorOutput = it }
            }, label = { Text("Tables") }, modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(selected = mode == "FORMS", onClick = {
                mode = "FORMS"
                viewModel.inspectActiveForms { inspectorOutput = it }
            }, label = { Text("Forms") }, modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(selected = mode == "MEDIA", onClick = {
                mode = "MEDIA"
                viewModel.extractActiveMedia { inspectorOutput = it }
            }, label = { Text("Media") }, modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(selected = mode == "CSS", onClick = { mode = "CSS" }, label = { Text("CSS Inject") }, modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(selected = mode == "LINKS", onClick = { mode = "LINKS" }, label = { Text("Links") }, modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(selected = mode == "HTML", onClick = { mode = "HTML"; onRefreshSource() }, label = { Text("HTML Source") }, modifier = Modifier.heightIn(min = 48.dp))
        }

        when (mode) {
            "QUERY" -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = selector,
                        onValueChange = { selector = it },
                        label = { Text("CSS Selector (flashes cyan)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        viewModel.querySelector(selector, highlight = true) { queryOutput = it }
                    }) { Text("Find") }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    Text(
                        text = queryOutput.ifBlank { "Enter any CSS selector (e.g. a, img, input, .btn) and tap Find to inspect nodes and highlight them on the page." },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.padding(10.dp).verticalScroll(rememberScrollState())
                    )
                }
            }
            "CSS" -> {
                OutlinedTextField(
                    value = cssInput,
                    onValueChange = { cssInput = it },
                    label = { Text("Inject CSS Stylesheet") },
                    modifier = Modifier.fillMaxWidth().weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            cssInput = "html { filter: invert(0.92) hue-rotate(180deg) !important; } img, video { filter: invert(1) hue-rotate(180deg) !important; }"
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Dark Invert") }
                    Button(
                        onClick = { viewModel.injectCss(cssInput) },
                        modifier = Modifier.weight(1f)
                    ) { Text("Apply CSS") }
                }
            }
            "LINKS" -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = linkFilter,
                        onValueChange = { linkFilter = it },
                        label = { Text("Filter links (optional)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        viewModel.extractLinks(linkFilter.takeIf { it.isNotBlank() }) { linksOutput = it }
                    }) { Text("Scan") }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    Text(
                        text = linksOutput.ifBlank { "Tap Scan to extract all hyperlinks from the live page." },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.padding(10.dp).verticalScroll(rememberScrollState())
                    )
                }
            }
            "HTML" -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("DOM HTML (${pageSource.length} chars)", style = MaterialTheme.typography.labelMedium)
                    Row {
                        IconButton(onClick = { copyToClipboard(context, viewModel, "HTML Source", pageSource) }) {
                            Icon(CobaltIcons.ContentCopy, contentDescription = "Copy Source")
                        }
                        IconButton(onClick = onRefreshSource) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reload Source")
                        }
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    Text(
                        text = pageSource.take(24000),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.padding(10.dp).verticalScroll(rememberScrollState())
                    )
                }
            }
            "A11Y", "MARKDOWN", "TABLES", "FORMS", "MEDIA" -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        when (mode) {
                            "A11Y" -> "Semantic Accessibility Tree"
                            "MARKDOWN" -> "Article Markdown Extraction"
                            "TABLES" -> "Parsed HTML Tables"
                            "FORMS" -> "Detected Forms & Inputs"
                            else -> "HTML5 Video & Audio Players"
                        },
                        style = MaterialTheme.typography.labelMedium
                    )
                    Row {
                        IconButton(onClick = { copyToClipboard(context, viewModel, mode, inspectorOutput) }) {
                            Icon(CobaltIcons.ContentCopy, contentDescription = "Copy Inspector Output")
                        }
                        IconButton(onClick = {
                            when (mode) {
                                "A11Y" -> viewModel.inspectActiveA11yTree { inspectorOutput = it }
                                "MARKDOWN" -> viewModel.extractActiveArticleMarkdown { inspectorOutput = it }
                                "TABLES" -> viewModel.extractActiveTables { inspectorOutput = it }
                                "FORMS" -> viewModel.inspectActiveForms { inspectorOutput = it }
                                "MEDIA" -> viewModel.extractActiveMedia { inspectorOutput = it }
                            }
                        }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh Inspector")
                        }
                    }
                }
                if (mode == "MEDIA") {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(onClick = {
                            viewModel.controlActiveMedia("play") { viewModel.extractActiveMedia { inspectorOutput = it } }
                        }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Play") }
                        OutlinedButton(onClick = {
                            viewModel.controlActiveMedia("pause") { viewModel.extractActiveMedia { inspectorOutput = it } }
                        }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Pause") }
                        OutlinedButton(onClick = {
                            viewModel.controlActiveMedia("mute") { viewModel.extractActiveMedia { inspectorOutput = it } }
                        }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Mute") }
                        OutlinedButton(onClick = {
                            viewModel.controlActiveMedia("speed", rate = 2.0) { viewModel.extractActiveMedia { inspectorOutput = it } }
                        }, modifier = Modifier.heightIn(min = 48.dp)) { Text("2x Speed") }
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    Text(
                        text = inspectorOutput.ifBlank { "Scanning active page..." }.take(24000),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.padding(10.dp).verticalScroll(rememberScrollState())
                    )
                }
            }
        }
    }
}

@Composable
fun DevToolsStorageAndCookiesTab(
    storageType: String,
    storageItems: List<Pair<String, String>>,
    cookies: List<CookieItem>,
    currentUrl: String,
    onChangeStorageType: (String) -> Unit,
    onRefresh: () -> Unit,
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier
) {
    var keyInput by remember { mutableStateOf("") }
    var valInput by remember { mutableStateOf("") }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("localStorage" to "local", "sessionStorage" to "session", "cookies" to "Cookies").forEach { (id, label) ->
                FilterChip(
                    selected = storageType == id,
                    onClick = { onChangeStorageType(id) },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh Storage")
            }
            if (storageType != "cookies") {
                IconButton(onClick = {
                    viewModel.clearWebStorage(storageType)
                    onRefresh()
                }) {
                    Icon(CobaltIcons.DeleteSweep, contentDescription = "Clear Storage")
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = keyInput,
                onValueChange = { keyInput = it },
                label = { Text("Key") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = valInput,
                onValueChange = { valInput = it },
                label = { Text("Value") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = {
                if (keyInput.isNotBlank()) {
                    if (storageType == "cookies") {
                        val domain = runCatching { android.net.Uri.parse(currentUrl).host.orEmpty() }.getOrDefault("")
                        viewModel.saveCookieForActiveProfile(currentUrl, CookieItem(keyInput.trim(), valInput, domain))
                    } else {
                        viewModel.setWebStorageItem(storageType, keyInput.trim(), valInput)
                    }
                    keyInput = ""
                    valInput = ""
                    onRefresh()
                }
            }) { Text("Set") }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
            if (storageType == "cookies") {
                items(cookies) { c ->
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(c.name, style = MaterialTheme.typography.titleSmall)
                                Text(c.value, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = {
                                viewModel.deleteCookieForActiveProfile(currentUrl, c.name)
                                onRefresh()
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Cookie")
                            }
                        }
                    }
                }
            } else {
                items(storageItems) { (k, v) ->
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(k, style = MaterialTheme.typography.titleSmall)
                                Text(v, style = MaterialTheme.typography.labelSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = {
                                viewModel.deleteWebStorageItem(storageType, k)
                                onRefresh()
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Key")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DevToolsPerfAuditTab(
    perfJson: String,
    wireframeEnabled: Boolean,
    onToggleWireframe: (Boolean) -> Unit,
    onRunAudit: () -> Unit,
    onLaunchZapper: () -> Unit,
    modifier: Modifier = Modifier
) {
    val obj = remember(perfJson) { runCatching { JSONObject(perfJson) }.getOrNull() }
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = onRunAudit, modifier = Modifier.weight(1f)) {
                Icon(CobaltIcons.Speed, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Run Live Audit")
            }
            OutlinedButton(onClick = onLaunchZapper, modifier = Modifier.weight(1f)) {
                Icon(CobaltIcons.AutoFixHigh, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Element Zapper")
            }
        }

        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Layout Wireframe Outliner", style = MaterialTheme.typography.titleSmall)
                    Text("Draw cyan bounding boxes around every DOM element", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = wireframeEnabled, onCheckedChange = onToggleWireframe)
            }
        }

        if (obj != null && !obj.has("error")) {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Navigation & DOM Timings", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "TTFB: ${obj.optInt("ttfbMs")} ms • Interactive: ${obj.optInt("domInteractiveMs")} ms • Load: ${obj.optInt("loadEventMs")} ms",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "Transfer: ${obj.optInt("transferKb")} KB • DOM Nodes: ${obj.optInt("domNodes")} • JS Heap: ${if (obj.isNull("jsHeapUsedMb")) "N/A" else "${obj.optInt("jsHeapUsedMb")} MB"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Scripts: ${obj.optInt("scripts")} • CSS: ${obj.optInt("stylesheets")} • Images: ${obj.optInt("images")} • Frames: ${obj.optInt("iframes")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            val issues = obj.optJSONArray("issues") ?: JSONArray()
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (issues.length() == 0) "SEO & Accessibility Audit: 0 issues" else "SEO & Accessibility Findings (${issues.length()})",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (issues.length() == 0) CobaltSuccess else CobaltWarning
                    )
                    if (issues.length() == 0) {
                        Text("Title, description, viewport, headings, and image alt attributes look clean.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        for (i in 0 until issues.length()) {
                            Text("• ${issues.optString(i)}", style = MaterialTheme.typography.bodySmall, color = CobaltWarning)
                        }
                    }
                }
            }
        } else {
            Text(
                perfJson.ifBlank { "Open a webpage and tap Run Live Audit to measure timings, DOM size, and SEO/A11y health." },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun DevToolsTechFingerprintTab(
    techJson: String,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val obj = remember(techJson) { runCatching { JSONObject(techJson) }.getOrNull() }
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Inspect Page Stack & Fingerprint")
        }
        if (obj != null && !obj.has("error")) {
            val tech = obj.optJSONArray("tech") ?: JSONArray()
            val techList = (0 until tech.length()).map { tech.optString(it) }.ifEmpty { listOf("Standard HTML5 / JS") }
            val fp = obj.optJSONObject("fingerprint") ?: JSONObject()
            val metas = obj.optJSONObject("metas") ?: JSONObject()

            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Detected Stack", style = MaterialTheme.typography.titleSmall)
                    Text(techList.joinToString(" • "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text("Lang: ${obj.optString("lang").ifBlank { "unset" }} • Charset: ${obj.optString("charset")}", style = MaterialTheme.typography.bodySmall)
                    if (obj.optString("canonical").isNotBlank()) {
                        Text("Canonical: ${obj.optString("canonical")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Active Browser Fingerprint", style = MaterialTheme.typography.titleSmall)
                    Text("Viewport: ${fp.optString("viewport")}", style = MaterialTheme.typography.bodySmall)
                    Text("Timezone: ${fp.optString("timezone")} • Lang: ${fp.optString("language")}", style = MaterialTheme.typography.bodySmall)
                    Text("Cores: ${fp.optString("hardwareConcurrency")} • WebRTC Guard: ${if (fp.optBoolean("webrtcBlocked")) "BLOCKED" else "OPEN"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    if (fp.optString("webglRenderer").isNotBlank()) {
                        Text("WebGL: ${fp.optString("webglRenderer")}", style = MaterialTheme.typography.labelSmall)
                    }
                    Text("UA: ${fp.optString("userAgent")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (metas.length() > 0) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Meta & OpenGraph Tags (${metas.length()})", style = MaterialTheme.typography.titleSmall)
                        val keys = metas.keys().asSequence().take(12).toList()
                        keys.forEach { k ->
                            Text("$k: ${metas.optString(k)}", style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
