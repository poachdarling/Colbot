package com.example.engine.mcp

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

object CobaltMcpUrlNetMathPack {
    private val TRACKING_PARAMS = setOf("utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "fbclid", "gclid", "mc_cid", "mc_eid", "ref_src")

    private fun ipv4ToLong(ip: String): Long? {
        val p = ip.trim().split(".")
        if (p.size != 4) return null
        var acc = 0L
        for (s in p) {
            val n = s.toIntOrNull() ?: return null
            if (n !in 0..255) return null
            acc = (acc shl 8) or n.toLong()
        }
        return acc
    }

    private fun longToIpv4(v: Long): String =
        "${(v shr 24) and 255}.${(v shr 16) and 255}.${(v shr 8) and 255}.${v and 255}"

    private fun hexToRgb(hex: String): Triple<Int, Int, Int>? {
        val clean = hex.trim().removePrefix("#").let { if (it.length == 3) "${it[0]}${it[0]}${it[1]}${it[1]}${it[2]}${it[2]}" else it }
        if (clean.length != 6) return null
        return runCatching { Triple(clean.substring(0, 2).toInt(16), clean.substring(2, 4).toInt(16), clean.substring(4, 6).toInt(16)) }.getOrNull()
    }

    private fun luminance(rgb: Triple<Int, Int, Int>): Double {
        fun ch(v: Int): Double { val x = v / 255.0; return if (x <= 0.03928) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch(rgb.first) + 0.7152 * ch(rgb.second) + 0.0722 * ch(rgb.third)
    }

    private fun evalExpr(expr: String): Double {
        val clean = expr.replace(" ", "")
        return object {
            var pos = 0
            fun peek() = if (pos < clean.length) clean[pos] else '\u0000'
            fun parseExpr(): Double {
                var x = parseTerm()
                while (peek() == '+' || peek() == '-') { val op = clean[pos++]; x = if (op == '+') x + parseTerm() else x - parseTerm() }
                return x
            }
            fun parseTerm(): Double {
                var x = parseFactor()
                while (peek() == '*' || peek() == '/' || peek() == '%') { val op = clean[pos++]; val y = parseFactor(); x = when (op) { '*' -> x * y; '/' -> x / y; else -> x % y } }
                return x
            }
            fun parseFactor(): Double {
                if (peek() == '+') { pos++; return parseFactor() }
                if (peek() == '-') { pos++; return -parseFactor() }
                if (peek() == '(') { pos++; val x = parseExpr(); if (peek() == ')') pos++; return x }
                val start = pos
                while (pos < clean.length && (clean[pos].isDigit() || clean[pos] == '.')) pos++
                var x = clean.substring(start, pos).toDouble()
                if (peek() == '^') { pos++; x = x.pow(parseFactor()) }
                return x
            }
        }.parseExpr()
    }

    fun build(): List<McpPackTool> = McpPackBuilder("url_net_math").apply {
        val urlP = "url" to mcpProp("string", "URL")

        tool("net_url_parse", "Parse a URL into scheme, host, port, path, query params, and fragment.", reqSchema(urlP, required = listOf("url"))) { a ->
            runCatching {
                val u = URI(a.optString("url"))
                val q = JSONObject()
                u.rawQuery?.split("&")?.filter { it.isNotBlank() }?.forEach { kv ->
                    val p = kv.split("=", limit = 2)
                    q.put(p[0], p.getOrElse(1) { "" })
                }
                mcpJson(JSONObject().put("scheme", u.scheme ?: "").put("host", u.host ?: "").put("port", u.port).put("path", u.path ?: "").put("query", q).put("fragment", u.fragment ?: ""))
            }.getOrElse { mcpErr("Invalid URL: ${it.message}") }
        }
        tool("net_url_strip_tracking", "Strip utm_*, fbclid, gclid, and similar tracking params from a URL.", reqSchema(urlP, required = listOf("url"))) { a ->
            runCatching {
                val u = URI(a.optString("url"))
                val kept = u.rawQuery?.split("&")?.filter { it.isNotBlank() && !TRACKING_PARAMS.contains(it.substringBefore('=').lowercase()) }.orEmpty()
                val qs = if (kept.isEmpty()) null else kept.joinToString("&")
                mcpText(URI(u.scheme, u.userInfo, u.host, u.port, u.path, qs, u.fragment).toString())
            }.getOrElse { mcpErr("Invalid URL") }
        }
        tool("net_url_join", "Resolve a relative URL against a base URL.", reqSchema("base" to mcpProp("string", "Base URL"), "relative" to mcpProp("string", "Relative path"), required = listOf("base", "relative"))) { a ->
            runCatching { mcpText(URI(a.optString("base")).resolve(a.optString("relative")).toString()) }.getOrElse { mcpErr("Invalid URL") }
        }
        tool("net_url_same_origin", "Check whether two URLs share the exact same scheme, host, and port.", reqSchema("a" to mcpProp("string", "URL A"), "b" to mcpProp("string", "URL B"), required = listOf("a", "b"))) { a ->
            runCatching {
                val ua = URI(a.optString("a")); val ub = URI(a.optString("b"))
                val same = ua.scheme.equals(ub.scheme, true) && ua.host.equals(ub.host, true) && ua.port == ub.port
                mcpJson(JSONObject().put("sameOrigin", same))
            }.getOrElse { mcpErr("Invalid URL") }
        }
        tool("net_url_set_query", "Add or replace a query parameter on a URL.", reqSchema(urlP, "key" to mcpProp("string", "Param key"), "value" to mcpProp("string", "Param value"), required = listOf("url", "key", "value"))) { a ->
            runCatching {
                val u = URI(a.optString("url"))
                val map = linkedMapOf<String, String>()
                u.rawQuery?.split("&")?.filter { it.isNotBlank() }?.forEach { val p = it.split("=", limit = 2); map[p[0]] = p.getOrElse(1) { "" } }
                map[a.optString("key")] = java.net.URLEncoder.encode(a.optString("value"), "UTF-8")
                mcpText(URI(u.scheme, u.userInfo, u.host, u.port, u.path, map.entries.joinToString("&") { "${it.key}=${it.value}" }, u.fragment).toString())
            }.getOrElse { mcpErr("Invalid URL") }
        }
        tool("net_url_extract_domain", "Extract hostname and registrable-ish root domain from a URL.", reqSchema(urlP, required = listOf("url"))) { a ->
            runCatching {
                val host = URI(a.optString("url")).host.orEmpty().lowercase()
                val parts = host.split(".")
                val root = if (parts.size >= 2) parts.takeLast(2).joinToString(".") else host
                mcpJson(JSONObject().put("host", host).put("rootDomain", root))
            }.getOrElse { mcpErr("Invalid URL") }
        }
        tool("net_ipv4_info", "Validate an IPv4 address, convert to 32-bit int, and classify private/loopback/public.", reqSchema("ip" to mcpProp("string", "IPv4 address"), required = listOf("ip"))) { a ->
            val v = ipv4ToLong(a.optString("ip")) ?: return@tool mcpErr("Invalid IPv4")
            val b1 = (v shr 24) and 255; val b2 = (v shr 16) and 255
            val priv = (b1 == 10L) || (b1 == 172L && b2 in 16..31) || (b1 == 192L && b2 == 168L)
            val loop = b1 == 127L
            mcpJson(JSONObject().put("ip", longToIpv4(v)).put("intValue", v).put("isPrivate", priv).put("isLoopback", loop).put("isPublic", !priv && !loop))
        }
        tool("net_cidr_range", "Compute network address, broadcast address, first/last usable host, and host count for IPv4 CIDR.", reqSchema("cidr" to mcpProp("string", "e.g. 192.168.1.0/24"), required = listOf("cidr"))) { a ->
            val parts = a.optString("cidr").split("/")
            val ip = ipv4ToLong(parts.getOrNull(0).orEmpty()) ?: return@tool mcpErr("Invalid CIDR")
            val prefix = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..32 } ?: return@tool mcpErr("Invalid prefix")
            val mask = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
            val net = ip and mask; val bcast = net or (mask.inv() and 0xFFFFFFFFL)
            val total = if (prefix == 32) 1L else (1L shl (32 - prefix))
            mcpJson(JSONObject().put("network", longToIpv4(net)).put("broadcast", longToIpv4(bcast)).put("netmask", longToIpv4(mask)).put("totalAddresses", total).put("usableHosts", if (prefix >= 31) total else (total - 2)))
        }
        tool("net_cidr_contains", "Check whether an IPv4 address falls inside a CIDR block.", reqSchema("cidr" to mcpProp("string", "CIDR"), "ip" to mcpProp("string", "IPv4"), required = listOf("cidr", "ip"))) { a ->
            val parts = a.optString("cidr").split("/")
            val netIp = ipv4ToLong(parts.getOrNull(0).orEmpty()) ?: return@tool mcpErr("Invalid CIDR")
            val target = ipv4ToLong(a.optString("ip")) ?: return@tool mcpErr("Invalid IPv4")
            val prefix = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..32 } ?: return@tool mcpErr("Invalid prefix")
            val mask = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
            mcpJson(JSONObject().put("contains", (netIp and mask) == (target and mask)))
        }
        tool("net_mac_normalize", "Normalize a MAC address to colon-separated uppercase format.", reqSchema("mac" to mcpProp("string", "MAC address"), required = listOf("mac"))) { a ->
            val hex = a.optString("mac").replace(Regex("[^0-9a-fA-F]"), "").uppercase()
            if (hex.length != 12) mcpErr("Expected 12 hex digits")
            else mcpText(hex.chunked(2).joinToString(":"))
        }
        tool("time_now_iso", "Return current UTC ISO-8601 timestamp and Unix epoch seconds/ms.", reqSchema()) {
            val now = Instant.now()
            mcpJson(JSONObject().put("isoUtc", now.toString()).put("epochSeconds", now.epochSecond).put("epochMillis", now.toEpochMilli()))
        }
        tool("time_epoch_to_iso", "Convert Unix epoch seconds or millis to ISO-8601 in UTC and optional timezone.", reqSchema("epoch" to mcpProp("integer", "Unix epoch"), "zone" to mcpProp("string", "IANA zone e.g. America/New_York"), required = listOf("epoch"))) { a ->
            val raw = a.optLong("epoch")
            val inst = if (raw > 1_000_000_000_000L) Instant.ofEpochMilli(raw) else Instant.ofEpochSecond(raw)
            val zone = runCatching { ZoneId.of(a.optString("zone", "UTC")) }.getOrDefault(ZoneId.of("UTC"))
            mcpJson(JSONObject().put("utc", inst.toString()).put("zoned", DateTimeFormatter.ISO_ZONED_DATE_TIME.format(inst.atZone(zone))).put("zone", zone.id))
        }
        tool("time_iso_to_epoch", "Convert an ISO-8601 timestamp string to Unix epoch seconds & millis.", reqSchema("iso" to mcpProp("string", "ISO-8601 timestamp"), required = listOf("iso"))) { a ->
            runCatching { val i = Instant.parse(a.optString("iso")); mcpJson(JSONObject().put("epochSeconds", i.epochSecond).put("epochMillis", i.toEpochMilli())) }.getOrElse { mcpErr("Invalid ISO timestamp") }
        }
        tool("time_diff", "Compute elapsed duration between two ISO-8601 timestamps.", reqSchema("start" to mcpProp("string", "Start ISO"), "end" to mcpProp("string", "End ISO"), required = listOf("start", "end"))) { a ->
            runCatching {
                val secs = abs(Instant.parse(a.optString("end")).epochSecond - Instant.parse(a.optString("start")).epochSecond)
                mcpJson(JSONObject().put("seconds", secs).put("minutes", secs / 60).put("hours", secs / 3600).put("days", secs / 86400))
            }.getOrElse { mcpErr("Invalid timestamps") }
        }
        tool("time_humanize_seconds", "Convert a duration in seconds into readable d/h/m/s text.", reqSchema("seconds" to mcpProp("integer", "Seconds"), required = listOf("seconds"))) { a ->
            var s = a.optLong("seconds").coerceAtLeast(0)
            val d = s / 86400; s %= 86400; val h = s / 3600; s %= 3600; val m = s / 60; s %= 60
            mcpText(listOfNotNull(if (d > 0) "${d}d" else null, if (h > 0) "${h}h" else null, if (m > 0) "${m}m" else null, "${s}s").joinToString(" "))
        }
        tool("time_cron_validate", "Validate a 5-field cron expression and label each field.", reqSchema("cron" to mcpProp("string", "e.g. */15 9-17 * * 1-5"), required = listOf("cron"))) { a ->
            val f = a.optString("cron").trim().split(Regex("\\s+"))
            if (f.size != 5) mcpJson(JSONObject().put("valid", false).put("error", "Expected 5 fields (min hour dom mon dow)"))
            else mcpJson(JSONObject().put("valid", true).put("minute", f[0]).put("hour", f[1]).put("dayOfMonth", f[2]).put("month", f[3]).put("dayOfWeek", f[4]))
        }
        tool("color_hex_to_rgb", "Convert hex color (#RRGGBB or #RGB) to RGB and HSL.", reqSchema("hex" to mcpProp("string", "Hex color"), required = listOf("hex"))) { a ->
            val (r, g, b) = hexToRgb(a.optString("hex")) ?: return@tool mcpErr("Invalid hex color")
            val rf = r / 255.0; val gf = g / 255.0; val bf = b / 255.0
            val max = maxOf(rf, gf, bf); val min = minOf(rf, gf, bf); val l = (max + min) / 2.0
            val d = max - min
            val s = if (d == 0.0) 0.0 else d / (1 - abs(2 * l - 1))
            val h = when { d == 0.0 -> 0.0; max == rf -> 60 * (((gf - bf) / d) % 6); max == gf -> 60 * ((bf - rf) / d + 2); else -> 60 * ((rf - gf) / d + 4) }.let { if (it < 0) it + 360 else it }
            mcpJson(JSONObject().put("rgb", "rgb($r, $g, $b)").put("r", r).put("g", g).put("b", b).put("hsl", "hsl(${h.toInt()}, ${(s * 100).toInt()}%, ${(l * 100).toInt()}%)"))
        }
        tool("color_rgb_to_hex", "Convert RGB (0-255) integers to #RRGGBB hex.", reqSchema("r" to mcpProp("integer", "Red"), "g" to mcpProp("integer", "Green"), "b" to mcpProp("integer", "Blue"), required = listOf("r", "g", "b"))) { a ->
            mcpText("#%02X%02X%02X".format(a.optInt("r").coerceIn(0, 255), a.optInt("g").coerceIn(0, 255), a.optInt("b").coerceIn(0, 255)))
        }
        tool("color_contrast_wcag", "Calculate WCAG 2.1 contrast ratio between two hex colors (AA/AAA pass check).", reqSchema("fg" to mcpProp("string", "Foreground hex"), "bg" to mcpProp("string", "Background hex"), required = listOf("fg", "bg"))) { a ->
            val c1 = hexToRgb(a.optString("fg")) ?: return@tool mcpErr("Invalid fg hex")
            val c2 = hexToRgb(a.optString("bg")) ?: return@tool mcpErr("Invalid bg hex")
            val l1 = luminance(c1); val l2 = luminance(c2)
            val ratio = (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
            mcpJson(JSONObject().put("ratio", "%.2f".format(ratio).toDouble()).put("aaNormal", ratio >= 4.5).put("aaLarge", ratio >= 3.0).put("aaaNormal", ratio >= 7.0))
        }
        tool("color_mix_hex", "Linearly blend two hex colors by ratio (0.0 to 1.0).", reqSchema("a" to mcpProp("string", "Hex A"), "b" to mcpProp("string", "Hex B"), "ratio" to mcpProp("number", "Blend 0-1"))) { a ->
            val ca = hexToRgb(a.optString("a")) ?: return@tool mcpErr("Invalid color A")
            val cb = hexToRgb(a.optString("b")) ?: return@tool mcpErr("Invalid color B")
            val t = a.optDouble("ratio", 0.5).coerceIn(0.0, 1.0)
            fun mix(x: Int, y: Int) = (x * (1 - t) + y * t).toInt().coerceIn(0, 255)
            mcpText("#%02X%02X%02X".format(mix(ca.first, cb.first), mix(ca.second, cb.second), mix(ca.third, cb.third)))
        }
        tool("css_px_to_rem", "Convert pixels to rem units.", reqSchema("px" to mcpProp("number", "Pixels"), "base" to mcpProp("number", "Root font px (default 16)"), required = listOf("px"))) { a ->
            val rem = a.optDouble("px") / a.optDouble("base", 16.0)
            mcpText("${"%.4f".format(rem).trimEnd('0').trimEnd('.')}rem")
        }
        tool("css_rem_to_px", "Convert rem units to pixels.", reqSchema("rem" to mcpProp("number", "rem"), "base" to mcpProp("number", "Root font px (default 16)"), required = listOf("rem"))) { a ->
            mcpText("${"%.2f".format(a.optDouble("rem") * a.optDouble("base", 16.0))}px")
        }
        tool("css_clamp_builder", "Generate a responsive CSS clamp() typography/spacing formula.", reqSchema("minPx" to mcpProp("number", "Min px"), "maxPx" to mcpProp("number", "Max px"), "minVw" to mcpProp("number", "Min vw (default 360)"), "maxVw" to mcpProp("number", "Max vw (default 1280)"), required = listOf("minPx", "maxPx"))) { a ->
            val minP = a.optDouble("minPx"); val maxP = a.optDouble("maxPx"); val minV = a.optDouble("minVw", 360.0); val maxV = a.optDouble("maxVw", 1280.0)
            val slope = (maxP - minP) / (maxV - minV) * 100.0
            val intercept = minP - (slope / 100.0) * minV
            mcpText("clamp(${minP}px, ${"%.2f".format(intercept)}px + ${"%.3f".format(slope)}vw, ${maxP}px)")
        }
        tool("css_gradient_builder", "Generate a CSS linear-gradient rule.", reqSchema("angle" to mcpProp("integer", "Degrees"), "colors" to mcpProp("array", "List of hex colors"), required = listOf("colors"))) { a ->
            val cols = a.optJSONArray("colors") ?: JSONArray()
            val list = (0 until cols.length()).map { cols.optString(it) }.joinToString(", ")
            mcpText("background: linear-gradient(${a.optInt("angle", 135)}deg, $list);")
        }
        tool("math_eval", "Safely evaluate an arithmetic expression (+, -, *, /, %, ^, parens).", reqSchema("expr" to mcpProp("string", "Expression"), required = listOf("expr"))) { a ->
            runCatching { mcpJson(JSONObject().put("expr", a.optString("expr")).put("result", evalExpr(a.optString("expr")))) }.getOrElse { mcpErr("Invalid expression") }
        }
        tool("math_stats", "Calculate count, sum, mean, median, min, max, and stddev for an array of numbers.", reqSchema("values" to mcpProp("array", "Numeric array"), required = listOf("values"))) { a ->
            val arr = a.optJSONArray("values") ?: return@tool mcpErr("Missing 'values'")
            val nums = (0 until arr.length()).mapNotNull { arr.optString(it).toDoubleOrNull() }.sorted()
            if (nums.isEmpty()) return@tool mcpErr("No numeric values")
            val sum = nums.sum(); val mean = sum / nums.size
            val med = if (nums.size % 2 == 1) nums[nums.size / 2] else (nums[nums.size / 2 - 1] + nums[nums.size / 2]) / 2.0
            val std = sqrt(nums.sumOf { (it - mean) * (it - mean) } / nums.size)
            mcpJson(JSONObject().put("count", nums.size).put("sum", sum).put("mean", mean).put("median", med).put("min", nums.first()).put("max", nums.last()).put("stddev", std))
        }
        tool("math_percent_change", "Compute percentage change and delta between old and new values.", reqSchema("oldValue" to mcpProp("number", "Old"), "newValue" to mcpProp("number", "New"), required = listOf("oldValue", "newValue"))) { a ->
            val o = a.optDouble("oldValue"); val n = a.optDouble("newValue")
            val pct = if (o == 0.0) 0.0 else (n - o) / abs(o) * 100.0
            mcpJson(JSONObject().put("delta", n - o).put("percentChange", "%.2f".format(pct).toDouble()))
        }
        tool("math_base_convert", "Convert an integer between binary (2), octal (8), decimal (10), and hex (16).", reqSchema("value" to mcpProp("string", "Input number"), "fromBase" to mcpProp("integer", "Source radix"), "toBase" to mcpProp("integer", "Target radix"), required = listOf("value", "fromBase", "toBase"))) { a ->
            runCatching {
                val n = java.math.BigInteger(a.optString("value").trim(), a.optInt("fromBase", 10))
                mcpText(n.toString(a.optInt("toBase", 16)).uppercase())
            }.getOrElse { mcpErr("Conversion error: ${it.message}") }
        }
        tool("math_convert_bytes", "Convert bytes to KB, MB, GB, TB, KiB, MiB, GiB.", reqSchema("bytes" to mcpProp("integer", "Bytes"), required = listOf("bytes"))) { a ->
            val b = a.optDouble("bytes")
            mcpJson(JSONObject().put("B", b).put("KB", b / 1e3).put("MB", b / 1e6).put("GB", b / 1e9).put("KiB", b / 1024.0).put("MiB", b / 1048576.0).put("GiB", b / 1073741824.0))
        }
        tool("math_convert_temp", "Convert temperature between C, F, and K.", reqSchema("value" to mcpProp("number", "Temp"), "from" to mcpProp("string", "C|F|K"), required = listOf("value", "from"))) { a ->
            val v = a.optDouble("value")
            val c = when (a.optString("from").uppercase()) { "F" -> (v - 32) * 5 / 9; "K" -> v - 273.15; else -> v }
            mcpJson(JSONObject().put("C", "%.2f".format(c).toDouble()).put("F", "%.2f".format(c * 9 / 5 + 32).toDouble()).put("K", "%.2f".format(c + 273.15).toDouble()))
        }
        tool("math_convert_length", "Convert length between m, km, cm, mm, mi, ft, in.", reqSchema("value" to mcpProp("number", "Value"), "from" to mcpProp("string", "Unit"), required = listOf("value", "from"))) { a ->
            val m = when (a.optString("from").lowercase()) { "km" -> a.optDouble("value") * 1000; "cm" -> a.optDouble("value") / 100; "mm" -> a.optDouble("value") / 1000; "mi" -> a.optDouble("value") * 1609.344; "ft" -> a.optDouble("value") * 0.3048; "in" -> a.optDouble("value") * 0.0254; else -> a.optDouble("value") }
            mcpJson(JSONObject().put("m", m).put("km", m / 1000).put("cm", m * 100).put("mi", m / 1609.344).put("ft", m / 0.3048).put("in", m / 0.0254))
        }
        tool("math_convert_weight", "Convert mass between kg, g, lb, oz.", reqSchema("value" to mcpProp("number", "Value"), "from" to mcpProp("string", "kg|g|lb|oz"), required = listOf("value", "from"))) { a ->
            val kg = when (a.optString("from").lowercase()) { "g" -> a.optDouble("value") / 1000; "lb" -> a.optDouble("value") * 0.45359237; "oz" -> a.optDouble("value") * 0.02834952; else -> a.optDouble("value") }
            mcpJson(JSONObject().put("kg", kg).put("g", kg * 1000).put("lb", kg / 0.45359237).put("oz", kg / 0.02834952))
        }
        tool("math_convert_speed", "Convert speed between m/s, km/h, mph, knots.", reqSchema("value" to mcpProp("number", "Value"), "from" to mcpProp("string", "ms|kmh|mph|kn"), required = listOf("value", "from"))) { a ->
            val ms = when (a.optString("from").lowercase()) { "kmh" -> a.optDouble("value") / 3.6; "mph" -> a.optDouble("value") * 0.44704; "kn" -> a.optDouble("value") * 0.514444; else -> a.optDouble("value") }
            mcpJson(JSONObject().put("ms", ms).put("kmh", ms * 3.6).put("mph", ms / 0.44704).put("kn", ms / 0.514444))
        }
        tool("util_semver_compare", "Compare two SemVer versions (a vs b: -1, 0, or 1).", reqSchema("a" to mcpProp("string", "Version A"), "b" to mcpProp("string", "Version B"), required = listOf("a", "b"))) { a ->
            fun parse(s: String) = s.trim().removePrefix("v").substringBefore('-').split(".").map { it.toIntOrNull() ?: 0 }
            val va = parse(a.optString("a")); val vb = parse(a.optString("b"))
            var cmp = 0
            for (i in 0 until maxOf(va.size, vb.size)) {
                val x = va.getOrElse(i) { 0 }; val y = vb.getOrElse(i) { 0 }
                if (x != y) { cmp = x.compareTo(y); break }
            }
            mcpJson(JSONObject().put("a", a.optString("a")).put("b", a.optString("b")).put("compare", cmp))
        }
        tool("util_semver_bump", "Bump a SemVer version (major, minor, or patch).", reqSchema("version" to mcpProp("string", "Version"), "part" to mcpProp("string", "major|minor|patch"), required = listOf("version", "part"))) { a ->
            val p = a.optString("version").removePrefix("v").substringBefore('-').split(".").map { it.toIntOrNull() ?: 0 }.toMutableList()
            while (p.size < 3) p.add(0)
            when (a.optString("part").lowercase()) {
                "major" -> { p[0]++; p[1] = 0; p[2] = 0 }
                "minor" -> { p[1]++; p[2] = 0 }
                else -> p[2]++
            }
            mcpText("${p[0]}.${p[1]}.${p[2]}")
        }
        tool("util_qr_payload_wifi", "Format a standard Wi-Fi QR code payload string.", reqSchema("ssid" to mcpProp("string", "SSID"), "password" to mcpProp("string", "Password"), "auth" to mcpProp("string", "WPA|WEP|nopass"), required = listOf("ssid"))) { a ->
            mcpText("WIFI:T:${a.optString("auth", "WPA")};S:${a.optString("ssid")};P:${a.optString("password")};;")
        }
        tool("util_qr_payload_vcard", "Format a vCard 3.0 payload for QR contact sharing.", reqSchema("name" to mcpProp("string", "Full name"), "email" to mcpProp("string", "Email"), "phone" to mcpProp("string", "Phone"), required = listOf("name"))) { a ->
            mcpText("BEGIN:VCARD\nVERSION:3.0\nFN:${a.optString("name")}\nEMAIL:${a.optString("email")}\nTEL:${a.optString("phone")}\nEND:VCARD")
        }
        tool("util_qr_payload_geo", "Format a geo: URI payload from latitude and longitude.", reqSchema("lat" to mcpProp("number", "Latitude"), "lng" to mcpProp("number", "Longitude"), required = listOf("lat", "lng"))) { a ->
            mcpText("geo:${a.optDouble("lat")},${a.optDouble("lng")}")
        }
        tool("util_qr_payload_mailto", "Format a mailto: URI with optional subject and body.", reqSchema("to" to mcpProp("string", "Recipient"), "subject" to mcpProp("string", "Subject"), "body" to mcpProp("string", "Body"), required = listOf("to"))) { a ->
            mcpText("mailto:${a.optString("to")}?subject=${java.net.URLEncoder.encode(a.optString("subject"), "UTF-8")}&body=${java.net.URLEncoder.encode(a.optString("body"), "UTF-8")}")
        }
        tool("util_lorem_generate", "Generate placeholder lorem ipsum sentences.", reqSchema("sentences" to mcpProp("integer", "Count (1-20)"))) { a ->
            val bank = listOf("Cobalt builds crisp mobile workspaces.", "Autonomous agents inspect live DOM trees quickly.", "Encrypted DNS tunnels keep sessions resilient.", "Modular MCP packs keep Android tooling fast.", "Clean layouts adapt smoothly across screens.")
            mcpText((0 until a.optInt("sentences", 3).coerceIn(1, 20)).joinToString(" ") { bank[it % bank.size] })
        }
    }.build()
}
