package com.example.engine.mcp

import com.example.engine.McpHostBridge
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

object CobaltMcpNetApiPack {
    private val STATUS_TEXT = mapOf(
        100 to "Continue", 101 to "Switching Protocols", 200 to "OK", 201 to "Created", 202 to "Accepted",
        204 to "No Content", 206 to "Partial Content", 301 to "Moved Permanently", 302 to "Found",
        304 to "Not Modified", 307 to "Temporary Redirect", 308 to "Permanent Redirect",
        400 to "Bad Request", 401 to "Unauthorized", 403 to "Forbidden", 404 to "Not Found",
        405 to "Method Not Allowed", 408 to "Request Timeout", 409 to "Conflict", 410 to "Gone",
        413 to "Payload Too Large", 415 to "Unsupported Media Type", 422 to "Unprocessable Entity",
        429 to "Too Many Requests", 500 to "Internal Server Error", 502 to "Bad Gateway",
        503 to "Service Unavailable", 504 to "Gateway Timeout"
    )

    private val MIME_MAP = mapOf(
        "html" to "text/html", "htm" to "text/html", "css" to "text/css", "js" to "application/javascript",
        "mjs" to "application/javascript", "json" to "application/json", "xml" to "application/xml",
        "txt" to "text/plain", "csv" to "text/csv", "md" to "text/markdown", "pdf" to "application/pdf",
        "png" to "image/png", "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "gif" to "image/gif",
        "webp" to "image/webp", "avif" to "image/avif", "svg" to "image/svg+xml", "ico" to "image/x-icon",
        "mp3" to "audio/mpeg", "wav" to "audio/wav", "ogg" to "audio/ogg", "mp4" to "video/mp4",
        "webm" to "video/webm", "woff" to "font/woff", "woff2" to "font/woff2", "ttf" to "font/ttf",
        "zip" to "application/zip", "gz" to "application/gzip", "wasm" to "application/wasm", "apk" to "application/vnd.android.package-archive"
    )

    fun build(host: McpHostBridge): List<McpPackTool> = McpPackBuilder("net_api").apply {
        val urlP = "url" to mcpProp("string", "HTTP/HTTPS URL")

        tool("api_http_get", "Shortcut HTTP GET request returning status, headers, and body.", reqSchema(urlP, "maxChars" to mcpProp("integer", "Max chars"), required = listOf("url"))) { a ->
            mcpJson(host.httpFetch(a.optString("url"), "GET", null, null, a.optInt("maxChars", 16000)))
        }
        tool("api_http_post_json", "Send an HTTP POST request with Content-Type: application/json.", reqSchema(urlP, "json" to mcpProp("string", "JSON body string"), "bearer" to mcpProp("string", "Optional Bearer token"), required = listOf("url", "json"))) { a ->
            val hdrs = JSONObject().put("Content-Type", "application/json")
            a.optString("bearer").takeIf { it.isNotBlank() }?.let { hdrs.put("Authorization", "Bearer $it") }
            mcpJson(host.httpFetch(a.optString("url"), "POST", hdrs, a.optString("json"), 16000))
        }
        tool("api_http_put_json", "Send an HTTP PUT request with JSON payload.", reqSchema(urlP, "json" to mcpProp("string", "JSON body string"), required = listOf("url", "json"))) { a ->
            mcpJson(host.httpFetch(a.optString("url"), "PUT", JSONObject().put("Content-Type", "application/json"), a.optString("json"), 16000))
        }
        tool("api_http_patch_json", "Send an HTTP PATCH request with JSON payload.", reqSchema(urlP, "json" to mcpProp("string", "JSON body string"), required = listOf("url", "json"))) { a ->
            mcpJson(host.httpFetch(a.optString("url"), "PATCH", JSONObject().put("Content-Type", "application/json"), a.optString("json"), 16000))
        }
        tool("api_http_delete", "Send an HTTP DELETE request.", reqSchema(urlP, "bearer" to mcpProp("string", "Optional Bearer token"), required = listOf("url"))) { a ->
            val hdrs = JSONObject()
            a.optString("bearer").takeIf { it.isNotBlank() }?.let { hdrs.put("Authorization", "Bearer $it") }
            mcpJson(host.httpFetch(a.optString("url"), "DELETE", hdrs, null, 8000))
        }
        tool("api_http_head", "Send an HTTP HEAD request and return response headers.", reqSchema(urlP, required = listOf("url"))) { a ->
            mcpJson(host.httpFetch(a.optString("url"), "HEAD", null, null, 1000))
        }
        tool("api_http_post_form", "Send an application/x-www-form-urlencoded POST request.", reqSchema(urlP, "fields" to mcpProp("object", "Key-value form map"), required = listOf("url", "fields"))) { a ->
            val f = a.optJSONObject("fields") ?: JSONObject()
            val body = f.keys().asSequence().joinToString("&") { k -> "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(f.optString(k), "UTF-8")}" }
            mcpJson(host.httpFetch(a.optString("url"), "POST", JSONObject().put("Content-Type", "application/x-www-form-urlencoded"), body, 12000))
        }
        tool("api_http_bearer_get", "GET a URL with an Authorization: Bearer token header.", reqSchema(urlP, "token" to mcpProp("string", "Bearer token"), required = listOf("url", "token"))) { a ->
            mcpJson(host.httpFetch(a.optString("url"), "GET", JSONObject().put("Authorization", "Bearer ${a.optString("token")}"), null, 16000))
        }
        tool("api_http_basic_get", "GET a URL with HTTP Basic authentication.", reqSchema(urlP, "username" to mcpProp("string", "Username"), "password" to mcpProp("string", "Password"), required = listOf("url", "username", "password"))) { a ->
            val raw = "${a.optString("username")}:${a.optString("password")}".toByteArray()
            val enc = java.util.Base64.getEncoder().encodeToString(raw)
            mcpJson(host.httpFetch(a.optString("url"), "GET", JSONObject().put("Authorization", "Basic $enc"), null, 16000))
        }
        tool("api_ping_url", "Measure HTTP reachability and round-trip latency for a URL.", reqSchema(urlP, required = listOf("url"))) { a ->
            val start = System.currentTimeMillis()
            val resp = host.httpFetch(a.optString("url"), "HEAD", null, null, 200)
            val ms = System.currentTimeMillis() - start
            mcpJson(JSONObject().put("url", a.optString("url")).put("code", resp.optInt("code")).put("latencyMs", ms).put("ok", resp.optInt("code") in 200..399))
        }
        tool("api_batch_status", "Check HTTP status codes for a list of URLs (up to 15).", reqSchema("urls" to mcpProp("array", "List of URLs"), required = listOf("urls"))) { a ->
            val urls = a.optJSONArray("urls") ?: JSONArray()
            val out = JSONArray()
            for (i in 0 until minOf(urls.length(), 15)) {
                val u = urls.optString(i)
                val t0 = System.currentTimeMillis()
                val r = host.httpFetch(u, "HEAD", null, null, 100)
                out.put(JSONObject().put("url", u).put("code", r.optInt("code")).put("ms", System.currentTimeMillis() - t0))
            }
            mcpJson(out)
        }
        tool("api_fetch_robots_txt", "Fetch /robots.txt for an origin.", reqSchema("origin" to mcpProp("string", "Origin e.g. https://example.com"), required = listOf("origin"))) { a ->
            mcpJson(host.httpFetch("${a.optString("origin").trimEnd('/')}/robots.txt", "GET", null, null, 12000))
        }
        tool("api_fetch_sitemap", "Fetch /sitemap.xml for an origin.", reqSchema("origin" to mcpProp("string", "Origin"), required = listOf("origin"))) { a ->
            mcpJson(host.httpFetch("${a.optString("origin").trimEnd('/')}/sitemap.xml", "GET", null, null, 20000))
        }
        tool("api_fetch_llms_txt", "Fetch /llms.txt AI documentation manifest for an origin.", reqSchema("origin" to mcpProp("string", "Origin"), required = listOf("origin"))) { a ->
            mcpJson(host.httpFetch("${a.optString("origin").trimEnd('/')}/llms.txt", "GET", null, null, 16000))
        }
        tool("api_fetch_manifest", "Fetch /manifest.json or /site.webmanifest for an origin.", reqSchema("origin" to mcpProp("string", "Origin"), required = listOf("origin"))) { a ->
            mcpJson(host.httpFetch("${a.optString("origin").trimEnd('/')}/manifest.json", "GET", null, null, 8000))
        }
        tool("api_probe_openapi", "Probe common OpenAPI/Swagger JSON endpoints for an origin.", reqSchema("origin" to mcpProp("string", "Origin"), required = listOf("origin"))) { a ->
            val base = a.optString("origin").trimEnd('/')
            val hits = JSONArray()
            listOf("/openapi.json", "/swagger.json", "/v3/api-docs", "/api/openapi.json").forEach { p ->
                val r = host.httpFetch(base + p, "HEAD", null, null, 200)
                if (r.optInt("code") in 200..299) hits.put(base + p)
            }
            mcpJson(JSONObject().put("origin", base).put("found", hits))
        }
        tool("api_graphql_query", "Send a GraphQL query/variables payload to an endpoint.", reqSchema(urlP, "query" to mcpProp("string", "GraphQL query"), "variables" to mcpProp("object", "Variables JSON"), "bearer" to mcpProp("string", "Optional token"), required = listOf("url", "query"))) { a ->
            val payload = JSONObject().put("query", a.optString("query"))
            a.optJSONObject("variables")?.let { payload.put("variables", it) }
            val hdrs = JSONObject().put("Content-Type", "application/json")
            a.optString("bearer").takeIf { it.isNotBlank() }?.let { hdrs.put("Authorization", "Bearer $it") }
            mcpJson(host.httpFetch(a.optString("url"), "POST", hdrs, payload.toString(), 24000))
        }
        tool("api_graphql_introspect", "Send a GraphQL schema introspection query to list type names.", reqSchema(urlP, required = listOf("url"))) { a ->
            val q = JSONObject().put("query", "{ __schema { types { name kind } } }").toString()
            mcpJson(host.httpFetch(a.optString("url"), "POST", JSONObject().put("Content-Type", "application/json"), q, 24000))
        }
        tool("api_fetch_rss_items", "Fetch an RSS or Atom XML feed URL and parse item titles + links.", reqSchema(urlP, "limit" to mcpProp("integer", "Max items"), required = listOf("url"))) { a ->
            val r = host.httpFetch(a.optString("url"), "GET", null, null, 30000)
            val body = r.optString("body")
            val itemRx = Regex("<(?:item|entry)[\\s\\S]*?</(?:item|entry)>", RegexOption.IGNORE_CASE)
            val titleRx = Regex("<title[^>]*>(?:<!\\[CDATA\\[)?([\\s\\S]*?)(?:\\]\\]>)?<\\/title>", RegexOption.IGNORE_CASE)
            val linkRx = Regex("<link[^>]*href=[\"']([^\"']+)[\"']|<link[^>]*>([^<]+)</link>", RegexOption.IGNORE_CASE)
            val items = JSONArray()
            itemRx.findAll(body).take(a.optInt("limit", 20)).forEach { m ->
                val chunk = m.value
                val t = titleRx.find(chunk)?.groupValues?.get(1)?.trim().orEmpty()
                val lm = linkRx.find(chunk)
                val l = lm?.groupValues?.get(1)?.ifBlank { lm.groupValues[2] }?.trim().orEmpty()
                items.put(JSONObject().put("title", t).put("link", l))
            }
            mcpJson(JSONObject().put("count", items.length()).put("items", items))
        }
        tool("api_fetch_html_title", "Fetch a remote URL and extract its <title> tag.", reqSchema(urlP, required = listOf("url"))) { a ->
            val r = host.httpFetch(a.optString("url"), "GET", null, null, 12000)
            val m = Regex("<title[^>]*>([\\s\\S]*?)</title>", RegexOption.IGNORE_CASE).find(r.optString("body"))
            mcpJson(JSONObject().put("url", a.optString("url")).put("code", r.optInt("code")).put("title", m?.groupValues?.get(1)?.trim().orEmpty()))
        }
        tool("api_fetch_json_path", "Fetch JSON from a URL and extract a dot-separated field path.", reqSchema(urlP, "path" to mcpProp("string", "Dot path e.g. data.items.0.name"), required = listOf("url", "path"))) { a ->
            val r = host.httpFetch(a.optString("url"), "GET", null, null, 24000)
            var cur: Any? = runCatching { JSONObject(r.optString("body")) }.getOrNull() ?: runCatching { JSONArray(r.optString("body")) }.getOrNull()
            for (seg in a.optString("path").split(".").filter { it.isNotBlank() }) {
                cur = when (cur) {
                    is JSONObject -> cur.opt(seg)
                    is JSONArray -> seg.toIntOrNull()?.let { cur.opt(it) }
                    else -> null
                }
            }
            mcpJson(JSONObject().put("path", a.optString("path")).put("value", cur ?: JSONObject.NULL))
        }
        tool("api_gen_curl", "Generate a cURL command from URL, method, headers, and body.", reqSchema(urlP, "method" to mcpProp("string", "HTTP method"), "headers" to mcpProp("object", "Headers"), "body" to mcpProp("string", "Body"), required = listOf("url"))) { a ->
            val sb = StringBuilder("curl -X ${a.optString("method", "GET").uppercase()} '${a.optString("url")}'")
            a.optJSONObject("headers")?.let { h -> h.keys().forEach { k -> sb.append(" -H '$k: ${h.optString(k)}'") } }
            a.optString("body").takeIf { it.isNotBlank() }?.let { sb.append(" -d '${it.replace("'", "'\\''")}'") }
            mcpText(sb.toString())
        }
        tool("api_gen_fetch_js", "Generate a JavaScript fetch() snippet.", reqSchema(urlP, "method" to mcpProp("string", "HTTP method"), "headers" to mcpProp("object", "Headers"), "body" to mcpProp("string", "Body"), required = listOf("url"))) { a ->
            val opts = JSONObject().put("method", a.optString("method", "GET").uppercase())
            a.optJSONObject("headers")?.let { opts.put("headers", it) }
            a.optString("body").takeIf { it.isNotBlank() }?.let { opts.put("body", it) }
            mcpText("const res = await fetch(${jsQ(a.optString("url"))}, ${opts.toString(2)});\nconst data = await res.text();")
        }
        tool("api_gen_python_requests", "Generate a Python requests code snippet.", reqSchema(urlP, "method" to mcpProp("string", "HTTP method"), "headers" to mcpProp("object", "Headers"), "body" to mcpProp("string", "Body"), required = listOf("url"))) { a ->
            val m = a.optString("method", "GET").lowercase()
            mcpText("import requests\nr = requests.$m(${jsQ(a.optString("url"))})\nprint(r.status_code, r.text[:500])")
        }
        tool("api_http_status_info", "Look up standard meaning and category of an HTTP status code.", reqSchema("code" to mcpProp("integer", "HTTP status code"), required = listOf("code"))) { a ->
            val c = a.optInt("code")
            val cat = when (c) { in 100..199 -> "Informational"; in 200..299 -> "Success"; in 300..399 -> "Redirect"; in 400..499 -> "Client Error"; in 500..599 -> "Server Error"; else -> "Unknown" }
            mcpJson(JSONObject().put("code", c).put("reason", STATUS_TEXT[c] ?: "Unknown").put("category", cat))
        }
        tool("api_mime_lookup", "Resolve MIME type from a file extension or filename.", reqSchema("filename" to mcpProp("string", "Extension or filename"), required = listOf("filename"))) { a ->
            val ext = a.optString("filename").substringAfterLast('.').lowercase()
            mcpJson(JSONObject().put("ext", ext).put("mimeType", MIME_MAP[ext] ?: "application/octet-stream"))
        }
        tool("api_parse_cache_control", "Parse a Cache-Control header into directives.", reqSchema("header" to mcpProp("string", "Cache-Control value"), required = listOf("header"))) { a ->
            val out = JSONObject()
            a.optString("header").split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { p ->
                val eq = p.indexOf('=')
                if (eq > 0) out.put(p.substring(0, eq).trim(), p.substring(eq + 1).trim())
                else out.put(p, true)
            }
            mcpJson(out)
        }
        tool("api_parse_set_cookie", "Parse a Set-Cookie response header into structured attributes.", reqSchema("header" to mcpProp("string", "Set-Cookie value"), required = listOf("header"))) { a ->
            val parts = a.optString("header").split(";").map { it.trim() }
            val nv = parts.firstOrNull().orEmpty().split("=", limit = 2)
            val attrs = JSONObject().put("name", nv.getOrElse(0) { "" }).put("value", nv.getOrElse(1) { "" })
            parts.drop(1).forEach { p ->
                val kv = p.split("=", limit = 2)
                attrs.put(kv[0].lowercase(), kv.getOrElse(1) { "true" })
            }
            mcpJson(attrs)
        }
        tool("api_parse_content_disposition", "Parse a Content-Disposition header to extract type and filename.", reqSchema("header" to mcpProp("string", "Header value"), required = listOf("header"))) { a ->
            val h = a.optString("header")
            val type = h.substringBefore(';').trim()
            val fn = Regex("filename\\*?=(?:UTF-8'')?\"?([^\";]+)\"?", RegexOption.IGNORE_CASE).find(h)?.groupValues?.get(1).orEmpty()
            mcpJson(JSONObject().put("disposition", type).put("filename", fn))
        }
        tool("api_parse_link_header", "Parse an HTTP Link header (rel, pagination next/prev).", reqSchema("header" to mcpProp("string", "Link header value"), required = listOf("header"))) { a ->
            val arr = JSONArray()
            Regex("<([^>]+)>\\s*;?\\s*([^,]*)").findAll(a.optString("header")).forEach { m ->
                val rel = Regex("rel=\"?([^\";]+)\"?").find(m.groupValues[2])?.groupValues?.get(1).orEmpty()
                arr.put(JSONObject().put("url", m.groupValues[1]).put("rel", rel))
            }
            mcpJson(arr)
        }
        tool("api_check_etag", "Check ETag, Last-Modified, and Cache-Control headers for a URL.", reqSchema(urlP, required = listOf("url"))) { a ->
            val r = host.httpFetch(a.optString("url"), "HEAD", null, null, 200)
            val h = r.optJSONObject("headers") ?: JSONObject()
            mcpJson(JSONObject().put("url", a.optString("url")).put("etag", h.optString("ETag").ifBlank { h.optString("etag") }).put("lastModified", h.optString("Last-Modified").ifBlank { h.optString("last-modified") }).put("cacheControl", h.optString("Cache-Control").ifBlank { h.optString("cache-control") }))
        }
        tool("api_netlog_domains", "Aggregate captured WebView network requests by domain.", tabSchema()) { a ->
            val logs = host.getNetworkLogsJson(a.optTabId(), false, 400, null)
            val map = mutableMapOf<String, Int>()
            for (i in 0 until logs.length()) {
                val u = logs.optJSONObject(i)?.optString("url").orEmpty()
                val h = runCatching { java.net.URI(u).host.orEmpty() }.getOrDefault("")
                if (h.isNotEmpty()) map[h] = (map[h] ?: 0) + 1
            }
            val arr = JSONArray()
            map.entries.sortedByDescending { it.value }.forEach { (k, v) -> arr.put(JSONObject().put("domain", k).put("count", v)) }
            mcpJson(arr)
        }
        tool("api_netlog_blocked_domains", "Aggregate blocked ad/tracker requests by domain.", tabSchema()) { a ->
            val logs = host.getNetworkLogsJson(a.optTabId(), true, 400, null)
            val map = mutableMapOf<String, Int>()
            for (i in 0 until logs.length()) {
                val u = logs.optJSONObject(i)?.optString("url").orEmpty()
                val h = runCatching { java.net.URI(u).host.orEmpty() }.getOrDefault("")
                if (h.isNotEmpty()) map[h] = (map[h] ?: 0) + 1
            }
            mcpJson(JSONObject().put("totalBlocked", logs.length()).put("byDomain", JSONObject(map)))
        }
        tool("api_netlog_by_method", "Group captured network requests by HTTP method.", tabSchema()) { a ->
            val logs = host.getNetworkLogsJson(a.optTabId(), false, 400, null)
            val map = mutableMapOf<String, Int>()
            for (i in 0 until logs.length()) {
                val m = logs.optJSONObject(i)?.optString("method", "GET") ?: "GET"
                map[m] = (map[m] ?: 0) + 1
            }
            mcpJson(JSONObject(map))
        }
        tool("api_netlog_export_har_lite", "Export captured network requests in a compact HAR-like JSON format.", tabSchema("limit" to mcpProp("integer", "Max entries"))) { a ->
            val logs = host.getNetworkLogsJson(a.optTabId(), false, a.optInt("limit", 150), null)
            val entries = JSONArray()
            for (i in 0 until logs.length()) {
                val l = logs.optJSONObject(i) ?: continue
                entries.put(JSONObject().put("startedDateTime", l.optLong("timestamp")).put("request", JSONObject().put("method", l.optString("method")).put("url", l.optString("url"))).put("cobaltBlocked", l.optBoolean("wasBlocked")))
            }
            mcpJson(JSONObject().put("log", JSONObject().put("version", "1.2").put("creator", JSONObject().put("name", "Cobalt MCP")).put("entries", entries)))
        }
        tool("api_console_summary", "Summarize captured console logs grouped by severity level.", tabSchema()) { a ->
            val logs = host.getConsoleLogsJson(a.optTabId(), "ALL", 400)
            val counts = mutableMapOf<String, Int>()
            for (i in 0 until logs.length()) {
                val lvl = logs.optJSONObject(i)?.optString("level", "LOG") ?: "LOG"
                counts[lvl] = (counts[lvl] ?: 0) + 1
            }
            mcpJson(JSONObject().put("total", logs.length()).put("byLevel", JSONObject(counts)))
        }
    }.build()
}
