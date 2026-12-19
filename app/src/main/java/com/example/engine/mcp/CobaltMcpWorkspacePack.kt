package com.example.engine.mcp

import android.os.Build
import com.example.engine.McpHostBridge
import com.example.engine.McpToolSpec
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

object CobaltMcpWorkspacePack {
    private fun hostOf(url: String): String =
        runCatching { URI(url).host?.lowercase().orEmpty() }.getOrDefault("")

    private fun jsonArrayToList(arr: JSONArray): List<JSONObject> =
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }

    fun build(
        host: McpHostBridge,
        catalogProvider: () -> List<Pair<String, McpToolSpec>>
    ): List<McpPackTool> = McpPackBuilder("workspace_android").apply {
        // --- Meta / Discovery Tools ---
        tool("mcp_list_categories", "List every MCP tool category and how many tools belong to it.") {
            val counts = linkedMapOf<String, Int>()
            catalogProvider().forEach { (cat, _) -> counts[cat] = (counts[cat] ?: 0) + 1 }
            val cats = JSONObject()
            counts.forEach { (k, v) -> cats.put(k, v) }
            mcpJson(JSONObject().put("totalTools", counts.values.sum()).put("categoryCount", counts.size).put("categories", cats))
        }
        tool("mcp_search_tools", "Search all 450+ MCP tools by keyword and/or category.", reqSchema("query" to mcpProp("string", "Search keyword"), "category" to mcpProp("string", "Optional category filter"), "limit" to mcpProp("integer", "Max results (default 40)"))) { a ->
            val q = a.optString("query").trim().lowercase()
            val cat = a.optString("category").trim().lowercase().takeIf { it.isNotBlank() }
            val limit = a.optInt("limit", 40).coerceIn(1, 200)
            val hits = catalogProvider().filter { (c, spec) ->
                (cat == null || c.lowercase() == cat) &&
                    (q.isEmpty() || spec.name.lowercase().contains(q) || spec.description.lowercase().contains(q))
            }.take(limit)
            val arr = JSONArray()
            hits.forEach { (c, spec) ->
                arr.put(JSONObject().put("name", spec.name).put("category", c).put("description", spec.description))
            }
            mcpJson(JSONObject().put("matches", arr.length()).put("tools", arr))
        }
        tool("mcp_get_tool_schema", "Inspect the full JSON inputSchema and description of any MCP tool.", reqSchema("name" to mcpProp("string", "Exact tool name"), required = listOf("name"))) { a ->
            val name = a.optString("name").trim()
            val found = catalogProvider().firstOrNull { it.second.name == name }
                ?: return@tool mcpErr("Tool not found: $name")
            mcpJson(
                JSONObject()
                    .put("name", found.second.name)
                    .put("category", found.first)
                    .put("description", found.second.description)
                    .put("inputSchema", found.second.inputSchema)
            )
        }

        // --- Tab Management Batch & Analytics ---
        tool("ws_tabs_summary", "Return statistics about open tabs (total, pinned, hibernated, desktop, top domains).") {
            val tabs = jsonArrayToList(host.listTabsJson())
            val domains = mutableMapOf<String, Int>()
            var pinned = 0; var hibernated = 0; var desktop = 0; var compat = 0
            tabs.forEach { t ->
                val h = hostOf(t.optString("url"))
                if (h.isNotBlank()) domains[h] = (domains[h] ?: 0) + 1
                if (t.optBoolean("isPinned")) pinned++
                if (t.optBoolean("isHibernated")) hibernated++
                if (t.optBoolean("isDesktopMode")) desktop++
                if (t.optBoolean("compatibilityMode")) compat++
            }
            val top = JSONArray()
            domains.entries.sortedByDescending { it.value }.take(15).forEach { (d, c) ->
                top.put(JSONObject().put("domain", d).put("count", c))
            }
            mcpJson(
                JSONObject()
                    .put("total", tabs.size)
                    .put("pinned", pinned)
                    .put("hibernated", hibernated)
                    .put("desktopMode", desktop)
                    .put("compatibilityMode", compat)
                    .put("topDomains", top)
            )
        }
        tool("ws_tabs_find", "Find open tabs matching a query in title or URL.", reqSchema("query" to mcpProp("string", "Search query"), required = listOf("query"))) { a ->
            val q = a.optString("query").lowercase()
            val out = JSONArray()
            jsonArrayToList(host.listTabsJson()).forEach { t ->
                if (t.optString("title").lowercase().contains(q) || t.optString("url").lowercase().contains(q)) out.put(t)
            }
            mcpJson(JSONObject().put("count", out.length()).put("tabs", out))
        }
        tool("ws_tabs_close_by_domain", "Close all non-pinned open tabs matching a domain.", reqSchema("domain" to mcpProp("string", "Hostname substring"), required = listOf("domain"))) { a ->
            val d = a.optString("domain").lowercase()
            var closed = 0
            jsonArrayToList(host.listTabsJson()).forEach { t ->
                if (!t.optBoolean("isPinned") && hostOf(t.optString("url")).contains(d)) {
                    if (host.closeTab(t.optString("id"))) closed++
                }
            }
            mcpJson(JSONObject().put("closedCount", closed).put("domain", d))
        }
        tool("ws_tabs_close_duplicates", "Close duplicate open tabs sharing the exact same URL (keeps first).") {
            val seen = mutableSetOf<String>()
            var closed = 0
            jsonArrayToList(host.listTabsJson()).forEach { t ->
                val url = t.optString("url")
                if (url.isNotBlank() && !seen.add(url) && !t.optBoolean("isPinned")) {
                    if (host.closeTab(t.optString("id"))) closed++
                }
            }
            mcpJson(JSONObject().put("closedCount", closed))
        }
        tool("ws_tabs_close_blank", "Close all non-pinned blank or about:blank tabs.") {
            var closed = 0
            jsonArrayToList(host.listTabsJson()).forEach { t ->
                val url = t.optString("url").trim()
                if (!t.optBoolean("isPinned") && (url.isBlank() || url == "about:blank")) {
                    if (host.closeTab(t.optString("id"))) closed++
                }
            }
            mcpJson(JSONObject().put("closedCount", closed))
        }
        tool("ws_tabs_close_hibernated", "Close all hibernated non-pinned tabs to declutter.") {
            var closed = 0
            jsonArrayToList(host.listTabsJson()).forEach { t ->
                if (!t.optBoolean("isPinned") && t.optBoolean("isHibernated")) {
                    if (host.closeTab(t.optString("id"))) closed++
                }
            }
            mcpJson(JSONObject().put("closedCount", closed))
        }
        tool("ws_tabs_reload_all", "Reload every open tab (optionally bypassing cache).", reqSchema("bypassCache" to mcpProp("boolean", "Hard reload"))) { a ->
            val bypass = a.optBoolean("bypassCache", false)
            var count = 0
            jsonArrayToList(host.listTabsJson()).forEach { t ->
                if (host.reload(t.optString("id"), bypass)) count++
            }
            mcpJson(JSONObject().put("reloadedCount", count).put("bypassCache", bypass))
        }
        tool("ws_tabs_mute_all", "Mute or unmute all open tabs.", reqSchema("muted" to mcpProp("boolean", "true to mute (default true)"))) { a ->
            val m = a.optBoolean("muted", true)
            var count = 0
            jsonArrayToList(host.listTabsJson()).forEach { t ->
                host.toggleTabFeature(t.optString("id"), "mute", m)
                count++
            }
            mcpJson(JSONObject().put("updatedCount", count).put("muted", m))
        }
        tool("ws_tabs_pin_all", "Pin or unpin all currently open tabs.", reqSchema("pinned" to mcpProp("boolean", "true to pin"))) { a ->
            val p = a.optBoolean("pinned", true)
            var count = 0
            jsonArrayToList(host.listTabsJson()).forEach { t ->
                host.toggleTabFeature(t.optString("id"), "pin", p)
                count++
            }
            mcpJson(JSONObject().put("updatedCount", count).put("pinned", p))
        }
        tool("ws_tabs_desktop_all", "Enable or disable desktop user-agent mode across all open tabs.", reqSchema("enabled" to mcpProp("boolean", "true for desktop"))) { a ->
            val e = a.optBoolean("enabled", true)
            var count = 0
            jsonArrayToList(host.listTabsJson()).forEach { t ->
                host.toggleTabFeature(t.optString("id"), "desktop", e)
                count++
            }
            mcpJson(JSONObject().put("updatedCount", count).put("desktopMode", e))
        }
        tool("ws_tabs_open_batch", "Open multiple URLs in background tabs (up to 15).", reqSchema("urls" to mcpProp("array", "List of URLs"), "inBackground" to mcpProp("boolean", "Default true"), required = listOf("urls"))) { a ->
            val urls = a.optJSONArray("urls") ?: JSONArray()
            val bg = a.optBoolean("inBackground", true)
            val ids = JSONArray()
            for (i in 0 until urls.length().coerceAtMost(15)) {
                val u = urls.optString(i).trim()
                if (u.isNotBlank()) ids.put(host.openTab(u, null, bg))
            }
            mcpJson(JSONObject().put("openedCount", ids.length()).put("tabIds", ids))
        }
        tool("ws_tabs_export_markdown", "Export all open tabs as a Markdown bullet list.") {
            val sb = StringBuilder()
            jsonArrayToList(host.listTabsJson()).forEach { t ->
                val title = t.optString("title").ifBlank { t.optString("url") }
                val url = t.optString("url")
                if (url.isNotBlank()) sb.append("- [$title]($url)\n")
            }
            mcpText(sb.toString().ifBlank { "(no open tabs)" })
        }
        tool("ws_tabs_export_json", "Export all open tabs as formatted JSON.") {
            mcpJson(host.listTabsJson())
        }
        tool("ws_tabs_export_urls", "Export newline-separated URLs of all open tabs.") {
            val urls = jsonArrayToList(host.listTabsJson()).map { it.optString("url") }.filter { it.isNotBlank() }
            mcpText(urls.joinToString("\n"))
        }

        // --- Bookmarks Analytics & Export ---
        tool("ws_bookmarks_count", "Return total bookmark count and top bookmarked domains.") {
            val bms = jsonArrayToList(host.listBookmarksJson(null))
            val doms = mutableMapOf<String, Int>()
            bms.forEach { b -> val h = hostOf(b.optString("url")); if (h.isNotBlank()) doms[h] = (doms[h] ?: 0) + 1 }
            val top = JSONArray()
            doms.entries.sortedByDescending { it.value }.take(15).forEach { (d, c) -> top.put(JSONObject().put("domain", d).put("count", c)) }
            mcpJson(JSONObject().put("total", bms.size).put("topDomains", top))
        }
        tool("ws_bookmarks_search_domain", "Filter saved bookmarks belonging to a domain substring.", reqSchema("domain" to mcpProp("string", "Hostname"), required = listOf("domain"))) { a ->
            val d = a.optString("domain").lowercase()
            val out = JSONArray()
            jsonArrayToList(host.listBookmarksJson(null)).forEach { b ->
                if (hostOf(b.optString("url")).contains(d)) out.put(b)
            }
            mcpJson(JSONObject().put("count", out.length()).put("bookmarks", out))
        }
        tool("ws_bookmarks_export_json", "Export all bookmarks as formatted JSON.") {
            mcpJson(host.listBookmarksJson(null))
        }
        tool("ws_bookmarks_export_netscape", "Export all bookmarks in standard Netscape HTML bookmark format.") {
            val sb = StringBuilder("<!DOCTYPE NETSCAPE-Bookmark-file-1>\n<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n<TITLE>Cobalt Bookmarks</TITLE>\n<H1>Bookmarks</H1>\n<DL><p>\n")
            jsonArrayToList(host.listBookmarksJson(null)).forEach { b ->
                val u = b.optString("url").replace("\"", "&quot;")
                val t = b.optString("title").ifBlank { u }.replace("<", "&lt;").replace(">", "&gt;")
                sb.append("  <DT><A HREF=\"$u\">$t</A>\n")
            }
            sb.append("</DL><p>\n")
            mcpText(sb.toString())
        }
        tool("ws_bookmarks_find_duplicates", "Detect duplicate bookmarks sharing the same URL.") {
            val grouped = jsonArrayToList(host.listBookmarksJson(null)).groupBy { it.optString("url") }.filter { it.key.isNotBlank() && it.value.size > 1 }
            val out = JSONArray()
            grouped.forEach { (url, list) -> out.put(JSONObject().put("url", url).put("count", list.size)) }
            mcpJson(JSONObject().put("duplicateUrlCount", out.length()).put("duplicates", out))
        }

        // --- History Analytics & Export ---
        tool("ws_history_top_domains", "Rank most visited domains from recent browsing history.", reqSchema("limit" to mcpProp("integer", "Max domains (default 20)"))) { a ->
            val lim = a.optInt("limit", 20).coerceIn(1, 100)
            val counts = mutableMapOf<String, Int>()
            jsonArrayToList(host.listHistoryJson(null, 500)).forEach { h ->
                val dom = hostOf(h.optString("url"))
                if (dom.isNotBlank()) counts[dom] = (counts[dom] ?: 0) + 1
            }
            val arr = JSONArray()
            counts.entries.sortedByDescending { it.value }.take(lim).forEach { (d, c) -> arr.put(JSONObject().put("domain", d).put("visits", c)) }
            mcpJson(JSONObject().put("topDomains", arr))
        }
        tool("ws_history_stats", "Summarize total history entries inspected and unique hosts.") {
            val hist = jsonArrayToList(host.listHistoryJson(null, 500))
            val uniq = hist.map { hostOf(it.optString("url")) }.filter { it.isNotBlank() }.toSet()
            mcpJson(JSONObject().put("entriesSampled", hist.size).put("uniqueDomains", uniq.size))
        }
        tool("ws_history_search_host", "Search recent history entries matching a specific host.", reqSchema("host" to mcpProp("string", "Hostname"), required = listOf("host"))) { a ->
            val q = a.optString("host").lowercase()
            val out = JSONArray()
            jsonArrayToList(host.listHistoryJson(null, 500)).forEach { h ->
                if (hostOf(h.optString("url")).contains(q)) out.put(h)
            }
            mcpJson(JSONObject().put("count", out.length()).put("items", out))
        }
        tool("ws_history_export_json", "Export recent browsing history as JSON.", reqSchema("limit" to mcpProp("integer", "Max items (default 200)"))) { a ->
            mcpJson(host.listHistoryJson(null, a.optInt("limit", 200).coerceIn(1, 500)))
        }

        // --- Downloads, Sessions, Profiles, Proxies, Extensions ---
        tool("ws_downloads_stats", "Summarize queued, active, completed, and failed downloads.") {
            val dls = jsonArrayToList(host.listDownloadsJson())
            val byStatus = mutableMapOf<String, Int>()
            dls.forEach { d -> val s = d.optString("status", "UNKNOWN"); byStatus[s] = (byStatus[s] ?: 0) + 1 }
            mcpJson(JSONObject().put("total", dls.size).put("byStatus", JSONObject(byStatus as Map<*, *>)))
        }
        tool("ws_downloads_filter", "Filter downloads by status substring.", reqSchema("status" to mcpProp("string", "e.g. COMPLETE, FAILED, RUNNING"), required = listOf("status"))) { a ->
            val s = a.optString("status").uppercase()
            val out = JSONArray()
            jsonArrayToList(host.listDownloadsJson()).forEach { d ->
                if (d.optString("status").uppercase().contains(s)) out.put(d)
            }
            mcpJson(JSONObject().put("count", out.length()).put("downloads", out))
        }
        tool("ws_sessions_stats", "Summarize saved browser sessions.") {
            val sessions = jsonArrayToList(host.listSessionsJson())
            mcpJson(JSONObject().put("count", sessions.size).put("sessions", JSONArray(sessions)))
        }
        tool("ws_profiles_summary", "Return counts and flags for all Cobalt browser profiles.") {
            val profs = jsonArrayToList(host.listProfilesJson())
            val incog = profs.count { it.optBoolean("isIncognito") }
            val adblock = profs.count { it.optBoolean("adBlockEnabled") }
            mcpJson(JSONObject().put("total", profs.size).put("incognitoCount", incog).put("adBlockEnabledCount", adblock).put("profiles", JSONArray(profs)))
        }
        tool("ws_proxies_stats", "Summarize configured proxy servers grouped by protocol.") {
            val proxies = jsonArrayToList(host.listProxiesJson())
            val byProto = mutableMapOf<String, Int>()
            proxies.forEach { p -> val pr = p.optString("protocol", p.optString("type", "HTTP")); byProto[pr] = (byProto[pr] ?: 0) + 1 }
            mcpJson(JSONObject().put("total", proxies.size).put("byProtocol", JSONObject(byProto as Map<*, *>)))
        }
        tool("ws_proxies_filter_protocol", "Filter proxy list by protocol (HTTP, HTTPS, SOCKS5).", reqSchema("protocol" to mcpProp("string", "Protocol"), required = listOf("protocol"))) { a ->
            val proto = a.optString("protocol").uppercase()
            val out = JSONArray()
            jsonArrayToList(host.listProxiesJson()).forEach { p ->
                val pr = p.optString("protocol", p.optString("type", "")).uppercase()
                if (pr.contains(proto)) out.put(p)
            }
            mcpJson(JSONObject().put("count", out.length()).put("proxies", out))
        }
        tool("ws_proxies_export", "Export configured proxies as JSON.") {
            mcpJson(host.listProxiesJson())
        }
        tool("ws_extensions_stats", "Summarize installed extensions/userscripts.") {
            val exts = jsonArrayToList(host.listExtensionsJson())
            mcpJson(JSONObject().put("total", exts.size).put("enabled", exts.count { it.optBoolean("enabled", true) }).put("extensions", JSONArray(exts)))
        }
        tool("ws_android_device_info", "Return Android device, SDK level, ABI, and JVM heap runtime telemetry.") {
            val rt = Runtime.getRuntime()
            mcpJson(
                JSONObject()
                    .put("manufacturer", Build.MANUFACTURER ?: "unknown")
                    .put("model", Build.MODEL ?: "unknown")
                    .put("device", Build.DEVICE ?: "unknown")
                    .put("sdkInt", Build.VERSION.SDK_INT)
                    .put("release", Build.VERSION.RELEASE ?: "unknown")
                    .put("supportedAbis", JSONArray(Build.SUPPORTED_ABIS?.toList() ?: emptyList<String>()))
                    .put("processors", rt.availableProcessors())
                    .put("heapUsedMb", (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024))
                    .put("heapMaxMb", rt.maxMemory() / (1024 * 1024))
                    .put("memoryStatus", host.getMemoryStatusJson())
            )
        }
    }.build()
}
