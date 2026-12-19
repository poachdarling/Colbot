package com.example.engine.mcp

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.log2

object CobaltMcpDataTextPack {
    private val rng = SecureRandom()

    private fun digest(algo: String, input: String): String =
        MessageDigest.getInstance(algo).digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun flattenJson(prefix: String, value: Any?, out: JSONObject) {
        when (value) {
            is JSONObject -> value.keys().forEach { k ->
                flattenJson(if (prefix.isEmpty()) k else "$prefix.$k", value.opt(k), out)
            }
            is JSONArray -> for (i in 0 until value.length()) {
                flattenJson(if (prefix.isEmpty()) "$i" else "$prefix.$i", value.opt(i), out)
            }
            else -> out.put(prefix, value ?: JSONObject.NULL)
        }
    }

    fun build(): List<McpPackTool> = McpPackBuilder("data_crypto_text").apply {
        val txt = "text" to mcpProp("string", "Input text")
        val jsonP = "json" to mcpProp("string", "JSON string")

        tool("util_base64_encode", "Encode UTF-8 text to Base64.", reqSchema(txt, required = listOf("text"))) { a ->
            mcpText(Base64.getEncoder().encodeToString(a.optString("text").toByteArray(Charsets.UTF_8)))
        }
        tool("util_base64_decode", "Decode Base64 string to UTF-8 text.", reqSchema(txt, required = listOf("text"))) { a ->
            runCatching { mcpText(String(Base64.getDecoder().decode(a.optString("text").trim()), Charsets.UTF_8)) }.getOrElse { mcpErr("Invalid Base64: ${it.message}") }
        }
        tool("util_base64url_encode", "Encode UTF-8 text to URL-safe Base64 (no padding).", reqSchema(txt, required = listOf("text"))) { a ->
            mcpText(Base64.getUrlEncoder().withoutPadding().encodeToString(a.optString("text").toByteArray(Charsets.UTF_8)))
        }
        tool("util_base64url_decode", "Decode URL-safe Base64 string to UTF-8 text.", reqSchema(txt, required = listOf("text"))) { a ->
            runCatching { mcpText(String(Base64.getUrlDecoder().decode(a.optString("text").trim()), Charsets.UTF_8)) }.getOrElse { mcpErr("Invalid Base64URL: ${it.message}") }
        }
        tool("util_hex_encode", "Encode UTF-8 text to lowercase hex.", reqSchema(txt, required = listOf("text"))) { a ->
            mcpText(a.optString("text").toByteArray(Charsets.UTF_8).joinToString("") { "%02x".format(it) })
        }
        tool("util_hex_decode", "Decode hex string to UTF-8 text.", reqSchema(txt, required = listOf("text"))) { a ->
            val h = a.optString("text").replace(Regex("\\s+"), "")
            if (h.length % 2 != 0) mcpErr("Hex length must be even")
            else runCatching { mcpText(String(ByteArray(h.length / 2) { h.substring(it * 2, it * 2 + 2).toInt(16).toByte() }, Charsets.UTF_8)) }.getOrElse { mcpErr("Invalid hex") }
        }
        tool("util_url_encode", "Percent-encode a string for URLs.", reqSchema(txt, required = listOf("text"))) { a -> mcpText(URLEncoder.encode(a.optString("text"), "UTF-8")) }
        tool("util_url_decode", "Decode a percent-encoded URL string.", reqSchema(txt, required = listOf("text"))) { a ->
            runCatching { mcpText(URLDecoder.decode(a.optString("text"), "UTF-8")) }.getOrElse { mcpErr("Invalid URL encoding") }
        }
        tool("util_html_escape", "Escape HTML special characters (&, <, >, \", ').", reqSchema(txt, required = listOf("text"))) { a ->
            mcpText(a.optString("text").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;"))
        }
        tool("util_html_unescape", "Unescape common HTML entities.", reqSchema(txt, required = listOf("text"))) { a ->
            mcpText(a.optString("text").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ").replace("&amp;", "&"))
        }
        tool("util_hash_md5", "Compute MD5 hex digest of text.", reqSchema(txt, required = listOf("text"))) { a -> mcpText(digest("MD5", a.optString("text"))) }
        tool("util_hash_sha1", "Compute SHA-1 hex digest of text.", reqSchema(txt, required = listOf("text"))) { a -> mcpText(digest("SHA-1", a.optString("text"))) }
        tool("util_hash_sha256", "Compute SHA-256 hex digest of text.", reqSchema(txt, required = listOf("text"))) { a -> mcpText(digest("SHA-256", a.optString("text"))) }
        tool("util_hash_sha512", "Compute SHA-512 hex digest of text.", reqSchema(txt, required = listOf("text"))) { a -> mcpText(digest("SHA-512", a.optString("text"))) }
        tool("util_hmac_sha256", "Compute HMAC-SHA256 hex signature.", reqSchema(txt, "secret" to mcpProp("string", "Secret key"), required = listOf("text", "secret"))) { a ->
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(a.optString("secret").toByteArray(Charsets.UTF_8), "HmacSHA256"))
            mcpText(mac.doFinal(a.optString("text").toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) })
        }
        tool("util_jwt_decode", "Decode a JWT header and payload (without verifying signature) and check exp.", reqSchema("token" to mcpProp("string", "JWT token"), required = listOf("token"))) { a ->
            val parts = a.optString("token").trim().split(".")
            if (parts.size < 2) mcpErr("Invalid JWT format")
            else runCatching {
                val hdr = JSONObject(String(Base64.getUrlDecoder().decode(parts[0]), Charsets.UTF_8))
                val pay = JSONObject(String(Base64.getUrlDecoder().decode(parts[1]), Charsets.UTF_8))
                val exp = pay.optLong("exp", -1L)
                val expired = exp > 0 && (System.currentTimeMillis() / 1000L) > exp
                mcpJson(JSONObject().put("header", hdr).put("payload", pay).put("expired", if (exp > 0) expired else JSONObject.NULL))
            }.getOrElse { mcpErr("JWT decode error: ${it.message}") }
        }
        tool("util_uuid_generate", "Generate 1 to 50 random UUID v4 strings.", reqSchema("count" to mcpProp("integer", "Number of UUIDs (default 1)"))) { a ->
            val arr = JSONArray()
            repeat(a.optInt("count", 1).coerceIn(1, 50)) { arr.put(UUID.randomUUID().toString()) }
            mcpJson(arr)
        }
        tool("util_random_token", "Generate a cryptographically random hex or Base64URL token.", reqSchema("bytes" to mcpProp("integer", "Byte length (default 24)"), "encoding" to mcpProp("string", "hex | base64url"))) { a ->
            val buf = ByteArray(a.optInt("bytes", 24).coerceIn(4, 128)).also { rng.nextBytes(it) }
            mcpText(if (a.optString("encoding") == "hex") buf.joinToString("") { "%02x".format(it) } else Base64.getUrlEncoder().withoutPadding().encodeToString(buf))
        }
        tool("util_random_password", "Generate a secure random password.", reqSchema("length" to mcpProp("integer", "Length (8-64, default 18)"), "symbols" to mcpProp("boolean", "Include symbols"))) { a ->
            val chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789" + if (a.optBoolean("symbols", true)) "!@#$%^&*-_+=?" else ""
            val len = a.optInt("length", 18).coerceIn(8, 64)
            mcpText(buildString { repeat(len) { append(chars[rng.nextInt(chars.length)]) } })
        }
        tool("util_password_entropy", "Estimate Shannon bit entropy of a string/password.", reqSchema(txt, required = listOf("text"))) { a ->
            val s = a.optString("text")
            if (s.isEmpty()) mcpJson(JSONObject().put("bits", 0))
            else {
                val freq = s.groupingBy { it }.eachCount()
                val shannon = -freq.values.sumOf { val p = it.toDouble() / s.length; p * log2(p) }
                mcpJson(JSONObject().put("length", s.length).put("uniqueChars", freq.size).put("bitsPerChar", "%.2f".format(shannon).toDouble()).put("totalBits", "%.2f".format(shannon * s.length).toDouble()))
            }
        }
        tool("util_json_format", "Pretty-print JSON with 2-space indentation.", reqSchema(jsonP, required = listOf("json"))) { a ->
            runCatching { mcpText(JSONObject(a.optString("json")).toString(2)) }
                .recoverCatching { mcpText(JSONArray(a.optString("json")).toString(2)) }
                .getOrElse { mcpErr("Invalid JSON: ${it.message}") }
        }
        tool("util_json_minify", "Minify JSON removing whitespace.", reqSchema(jsonP, required = listOf("json"))) { a ->
            runCatching { mcpText(JSONObject(a.optString("json")).toString()) }
                .recoverCatching { mcpText(JSONArray(a.optString("json")).toString()) }
                .getOrElse { mcpErr("Invalid JSON: ${it.message}") }
        }
        tool("util_json_validate", "Validate JSON syntax and report root type & size.", reqSchema(jsonP, required = listOf("json"))) { a ->
            val s = a.optString("json").trim()
            runCatching { val o = JSONObject(s); mcpJson(JSONObject().put("valid", true).put("type", "object").put("keyCount", o.length())) }
                .recoverCatching { val ar = JSONArray(s); mcpJson(JSONObject().put("valid", true).put("type", "array").put("length", ar.length())) }
                .getOrElse { mcpJson(JSONObject().put("valid", false).put("error", it.message ?: "invalid")) }
        }
        tool("util_json_keys", "Return top-level keys of a JSON object.", reqSchema(jsonP, required = listOf("json"))) { a ->
            runCatching { val arr = JSONArray(); JSONObject(a.optString("json")).keys().forEach { arr.put(it) }; mcpJson(arr) }.getOrElse { mcpErr("Expected JSON object") }
        }
        tool("util_json_flatten", "Flatten nested JSON into dot-separated key paths.", reqSchema(jsonP, required = listOf("json"))) { a ->
            runCatching {
                val root: Any = if (a.optString("json").trim().startsWith("[")) JSONArray(a.optString("json")) else JSONObject(a.optString("json"))
                val out = JSONObject(); flattenJson("", root, out); mcpJson(out)
            }.getOrElse { mcpErr("Invalid JSON: ${it.message}") }
        }
        tool("util_json_query_path", "Read a dot-separated path (e.g. a.b.0.c) from a JSON string.", reqSchema(jsonP, "path" to mcpProp("string", "Dot path"), required = listOf("json", "path"))) { a ->
            var cur: Any? = runCatching { JSONObject(a.optString("json")) }.getOrNull() ?: runCatching { JSONArray(a.optString("json")) }.getOrNull()
            for (seg in a.optString("path").split(".").filter { it.isNotBlank() }) {
                cur = when (cur) { is JSONObject -> cur.opt(seg); is JSONArray -> seg.toIntOrNull()?.let { cur.opt(it) }; else -> null }
            }
            mcpJson(JSONObject().put("path", a.optString("path")).put("value", cur ?: JSONObject.NULL))
        }
        tool("util_json_diff_keys", "Compare two JSON objects and report added, removed, and changed keys.", reqSchema("a" to mcpProp("string", "JSON A"), "b" to mcpProp("string", "JSON B"), required = listOf("a", "b"))) { a ->
            runCatching {
                val oa = JSONObject(a.optString("a")); val ob = JSONObject(a.optString("b"))
                val ka = oa.keys().asSequence().toSet(); val kb = ob.keys().asSequence().toSet()
                val changed = JSONArray()
                (ka intersect kb).forEach { k -> if (oa.opt(k)?.toString() != ob.opt(k)?.toString()) changed.put(k) }
                mcpJson(JSONObject().put("added", JSONArray((kb - ka).toList())).put("removed", JSONArray((ka - kb).toList())).put("changed", changed))
            }.getOrElse { mcpErr("Expected two JSON objects") }
        }
        tool("util_csv_to_json", "Convert CSV text with header row into a JSON array of objects.", reqSchema("csv" to mcpProp("string", "CSV text"), "delimiter" to mcpProp("string", "Delimiter (default ,)"), required = listOf("csv"))) { a ->
            val delim = a.optString("delimiter", ",").ifEmpty { "," }
            val lines = a.optString("csv").lines().filter { it.isNotBlank() }
            if (lines.isEmpty()) mcpJson(JSONArray())
            else {
                val headers = lines.first().split(delim).map { it.trim().trim('"') }
                val arr = JSONArray()
                lines.drop(1).forEach { ln ->
                    val cols = ln.split(delim).map { it.trim().trim('"') }
                    val obj = JSONObject()
                    headers.forEachIndexed { i, h -> obj.put(h, cols.getOrElse(i) { "" }) }
                    arr.put(obj)
                }
                mcpJson(arr)
            }
        }
        tool("util_json_to_csv", "Convert a JSON array of flat objects into CSV text.", reqSchema(jsonP, required = listOf("json"))) { a ->
            runCatching {
                val arr = JSONArray(a.optString("json"))
                val keys = linkedSetOf<String>()
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.keys()?.forEach { keys.add(it) }
                val sb = StringBuilder(keys.joinToString(",") + "\n")
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    sb.append(keys.joinToString(",") { k -> "\"${o.optString(k).replace("\"", "\"\"")}\"" }).append('\n')
                }
                mcpText(sb.toString().trimEnd())
            }.getOrElse { mcpErr("Expected JSON array of objects") }
        }
        tool("util_markdown_to_html", "Convert basic Markdown (headings, bold, italic, links, code, lists) to HTML.", reqSchema("markdown" to mcpProp("string", "Markdown"), required = listOf("markdown"))) { a ->
            val html = a.optString("markdown").lines().joinToString("\n") { ln ->
                when {
                    ln.startsWith("### ") -> "<h3>${ln.drop(4)}</h3>"
                    ln.startsWith("## ") -> "<h2>${ln.drop(3)}</h2>"
                    ln.startsWith("# ") -> "<h1>${ln.drop(2)}</h1>"
                    ln.startsWith("- ") -> "<li>${ln.drop(2)}</li>"
                    ln.isBlank() -> ""
                    else -> "<p>$ln</p>"
                }.replace(Regex("\\*\\*([^*]+)\\*\\*"), "<strong>$1</strong>")
                    .replace(Regex("`([^`]+)`"), "<code>$1</code>")
                    .replace(Regex("\\[([^\\]]+)]\\(([^)]+)\\)"), "<a href=\"$2\">$1</a>")
            }
            mcpText(html)
        }
        tool("util_html_strip_tags", "Strip HTML tags and collapse whitespace into plain text.", reqSchema("html" to mcpProp("string", "HTML string"), required = listOf("html"))) { a ->
            val clean = a.optString("html")
                .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("<[^>]+>"), " ")
                .replace(Regex("\\s+"), " ").trim()
            mcpText(clean)
        }
        tool("util_regex_match_all", "Find all regex matches in text (up to 100).", reqSchema("pattern" to mcpProp("string", "Regex pattern"), txt, "ignoreCase" to mcpProp("boolean", "Case-insensitive"), required = listOf("pattern", "text"))) { a ->
            runCatching {
                val opts = if (a.optBoolean("ignoreCase", false)) setOf(RegexOption.IGNORE_CASE) else emptySet()
                val matches = JSONArray()
                Regex(a.optString("pattern"), opts).findAll(a.optString("text")).take(100).forEach { matches.put(it.value) }
                mcpJson(JSONObject().put("count", matches.length()).put("matches", matches))
            }.getOrElse { mcpErr("Regex error: ${it.message}") }
        }
        tool("util_regex_replace", "Replace regex matches in text.", reqSchema("pattern" to mcpProp("string", "Regex"), txt, "replacement" to mcpProp("string", "Replacement"), required = listOf("pattern", "text", "replacement"))) { a ->
            runCatching { mcpText(Regex(a.optString("pattern")).replace(a.optString("text"), a.optString("replacement"))) }.getOrElse { mcpErr("Regex error: ${it.message}") }
        }
        tool("util_slugify", "Convert text into a URL-friendly slug.", reqSchema(txt, required = listOf("text"))) { a ->
            mcpText(a.optString("text").lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-'))
        }
        tool("util_case_convert", "Convert text to camelCase, snake_case, kebab-case, PascalCase, UPPER, or lower.", reqSchema(txt, "style" to mcpProp("string", "camel|snake|kebab|pascal|upper|lower"), required = listOf("text", "style"))) { a ->
            val words = a.optString("text").replace(Regex("([a-z])([A-Z])"), "$1 $2").split(Regex("[^A-Za-z0-9]+")).filter { it.isNotBlank() }
            val out = when (a.optString("style").lowercase()) {
                "camel" -> words.mapIndexed { i, w -> if (i == 0) w.lowercase() else w.lowercase().replaceFirstChar { it.uppercase() } }.joinToString("")
                "pascal" -> words.joinToString("") { it.lowercase().replaceFirstChar { c -> c.uppercase() } }
                "snake" -> words.joinToString("_") { it.lowercase() }
                "kebab" -> words.joinToString("-") { it.lowercase() }
                "upper" -> a.optString("text").uppercase()
                else -> a.optString("text").lowercase()
            }
            mcpText(out)
        }
        tool("util_lines_sort", "Sort lines alphabetically (optionally descending or numeric).", reqSchema(txt, "desc" to mcpProp("boolean", "Reverse order"), required = listOf("text"))) { a ->
            val lines = a.optString("text").lines()
            mcpText((if (a.optBoolean("desc", false)) lines.sortedDescending() else lines.sorted()).joinToString("\n"))
        }
        tool("util_lines_dedupe", "Remove duplicate lines while preserving order.", reqSchema(txt, required = listOf("text"))) { a ->
            mcpText(a.optString("text").lines().distinct().joinToString("\n"))
        }
        tool("util_lines_stats", "Count lines, non-empty lines, words, chars, and bytes.", reqSchema(txt, required = listOf("text"))) { a ->
            val t = a.optString("text")
            val ls = t.lines()
            mcpJson(JSONObject().put("lines", ls.size).put("nonEmptyLines", ls.count { it.isNotBlank() }).put("words", if (t.isBlank()) 0 else t.trim().split(Regex("\\s+")).size).put("chars", t.length).put("utf8Bytes", t.toByteArray(Charsets.UTF_8).size))
        }
        tool("util_text_reverse", "Reverse characters or lines of input text.", reqSchema(txt, "byLine" to mcpProp("boolean", "Reverse line order instead of chars"), required = listOf("text"))) { a ->
            mcpText(if (a.optBoolean("byLine", false)) a.optString("text").lines().reversed().joinToString("\n") else a.optString("text").reversed())
        }
        tool("util_text_diff_lines", "Compare two text blobs and report added/removed line counts and samples.", reqSchema("a" to mcpProp("string", "Original text"), "b" to mcpProp("string", "New text"), required = listOf("a", "b"))) { a ->
            val la = a.optString("a").lines().toSet(); val lb = a.optString("b").lines().toSet()
            mcpJson(JSONObject().put("addedCount", (lb - la).size).put("removedCount", (la - lb).size).put("addedSample", JSONArray((lb - la).take(20))).put("removedSample", JSONArray((la - lb).take(20))))
        }
        tool("util_unicode_escape", "Escape non-ASCII characters as \\uXXXX sequences.", reqSchema(txt, required = listOf("text"))) { a ->
            mcpText(buildString { a.optString("text").forEach { c -> if (c.code > 127) append("\\u%04x".format(c.code)) else append(c) } })
        }
        tool("util_unicode_unescape", "Unescape \\uXXXX sequences back into UTF-8 text.", reqSchema(txt, required = listOf("text"))) { a ->
            mcpText(Regex("\\\\u([0-9a-fA-F]{4})").replace(a.optString("text")) { it.groupValues[1].toInt(16).toChar().toString() })
        }
        tool("util_word_frequency", "Compute top 25 word frequencies in a text blob.", reqSchema(txt, required = listOf("text"))) { a ->
            val freq = Regex("[a-zA-Z0-9]{2,}").findAll(a.optString("text").lowercase()).map { it.value }.groupingBy { it }.eachCount()
            val top = JSONArray()
            freq.entries.sortedByDescending { it.value }.take(25).forEach { (w, c) -> top.put(JSONObject().put("word", w).put("count", c)) }
            mcpJson(top)
        }
        tool("util_tsv_to_json", "Convert tab-separated text (TSV) into a JSON array of objects.", reqSchema("tsv" to mcpProp("string", "TSV text"), required = listOf("tsv"))) { a ->
            val lines = a.optString("tsv").lines().filter { it.isNotBlank() }
            if (lines.isEmpty()) mcpJson(JSONArray())
            else {
                val headers = lines.first().split('\t').map { it.trim() }
                val arr = JSONArray()
                lines.drop(1).forEach { ln ->
                    val cols = ln.split('\t')
                    val o = JSONObject(); headers.forEachIndexed { i, h -> o.put(h, cols.getOrElse(i) { "" }) }
                    arr.put(o)
                }
                mcpJson(arr)
            }
        }
    }.build()
}
