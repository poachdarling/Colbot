package com.example.engine.craft

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

object CraftJsApiAnalyzer {
    private val API_PATH_REGEX = Regex("""["'`](/(?:api|v\d+|graphql|rest|auth|oauth|rpc|webhook|trpc)[a-zA-Z0-9_./:${'$'}-]{1,120})["'`]""")
    private val FETCH_URL_REGEX = Regex("""(?:fetch|axios\.(?:get|post|put|patch|delete)|\.open\s*\(\s*["'][A-Z]+["']\s*,)\s*\(?\s*["'`](https?://[^"'`\s]{4,180}|/[^"'`\s]{1,120})["'`]""")
    private val FULL_URL_REGEX = Regex("""https?://[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}(?:/[a-zA-Z0-9_./?=&%:+${'$'}-]{0,120})?""")
    private val GQL_OP_REGEX = Regex("""\b(query|mutation|subscription)\s+([A-Z][a-zA-Z0-9_]{1,60})\s*[({]""")
    private val ROUTE_REGEX = Regex("""(?:path\s*:\s*|route\s*:\s*|to\s*=\s*|href\s*=\s*)["'`](/[a-zA-Z0-9_/:*.-]{0,80})["'`]""")
    private val SOURCEMAP_REGEX = Regex("""//[#@]\s*sourceMappingURL=([^\s]+)""")
    private val WEBSOCKET_REGEX = Regex("""wss?://[a-zA-Z0-9.-]+(?:/[a-zA-Z0-9_./?=&%-]*)?""")

    private val LIB_MARKERS = listOf(
        "React" to Regex("""__react|react-dom|createElement\s*\("""),
        "Next.js" to Regex("""__NEXT_DATA__|_next/static"""),
        "Vue" to Regex("""__vue__|createApp\s*\("""),
        "Nuxt" to Regex("""__NUXT__|_nuxt/"""),
        "Angular" to Regex("""ng-version|platformBrowserDynamic"""),
        "Svelte" to Regex("""__svelte|svelte-"""),
        "TailwindCSS" to Regex("""--tw-backdrop|--tw-ring-"""),
        "GraphQL / Apollo" to Regex("""__APOLLO_STATE__|gql`"""),
        "Three.js" to Regex("""THREE\.WebGLRenderer|three\.module"""),
        "Socket.IO" to Regex("""socket\.io|io\.connect"""),
        "jQuery" to Regex("""jQuery\.fn\.jquery"""),
        "Stripe" to Regex("""js\.stripe\.com|Stripe\("""),
        "Firebase" to Regex("""firebaseapp\.com|firebaseio\.com""")
    )

    fun analyzeScriptText(scriptUrl: String, code: String): JSONObject {
        val sample = if (code.length > 500_000) code.substring(0, 500_000) else code
        val endpoints = linkedSetOf<String>()
        API_PATH_REGEX.findAll(sample).forEach { endpoints.add(it.groupValues[1]) }
        FETCH_URL_REGEX.findAll(sample).forEach { endpoints.add(it.groupValues[1]) }

        val externalUrls = linkedSetOf<String>()
        FULL_URL_REGEX.findAll(sample).take(120).forEach { externalUrls.add(it.value) }

        val wsUrls = linkedSetOf<String>()
        WEBSOCKET_REGEX.findAll(sample).take(40).forEach { wsUrls.add(it.value) }

        val gqlOps = linkedSetOf<String>()
        GQL_OP_REGEX.findAll(sample).take(60).forEach { gqlOps.add("${it.groupValues[1]} ${it.groupValues[2]}") }

        val routes = linkedSetOf<String>()
        ROUTE_REGEX.findAll(sample).take(120).forEach { r ->
            val path = r.groupValues[1]
            if (!path.endsWith(".css") && !path.endsWith(".png") && !path.endsWith(".svg") && !path.endsWith(".js")) {
                routes.add(path)
            }
        }

        val sourceMaps = linkedSetOf<String>()
        SOURCEMAP_REGEX.findAll(sample).take(10).forEach { sourceMaps.add(it.groupValues[1]) }

        val libs = LIB_MARKERS.filter { (_, re) -> re.containsMatchIn(sample) }.map { it.first }

        val lineCount = sample.count { it == '\n' } + 1
        val avgLineLen = if (lineCount > 0) sample.length / lineCount else 0
        val minified = avgLineLen > 240 && sample.length > 1000
        val entropy = CraftFileInspector.computeEntropy(sample.toByteArray(Charsets.UTF_8).copyOf(sample.length.coerceAtMost(32_768))).optDouble("entropy", 0.0)
        val obfuscationHint = when {
            sample.contains("_0x") && Regex("""_0x[0-9a-f]{4,}""").findAll(sample).count() >= 5 -> "likely obfuscated (_0x identifier pattern)"
            entropy > 6.2 -> "high-entropy / heavily packed"
            minified -> "minified production bundle"
            else -> "readable / standard source"
        }

        return JSONObject()
            .put("scriptUrl", scriptUrl)
            .put("sizeChars", code.length)
            .put("lines", lineCount)
            .put("avgLineLen", avgLineLen)
            .put("minified", minified)
            .put("entropy", String.format(Locale.US, "%.2f", entropy).toDouble())
            .put("obfuscationHint", obfuscationHint)
            .put("libraries", JSONArray(libs))
            .put("apiEndpoints", JSONArray(endpoints.take(80)))
            .put("graphqlOperations", JSONArray(gqlOps.take(50)))
            .put("routes", JSONArray(routes.take(80)))
            .put("websockets", JSONArray(wsUrls.take(30)))
            .put("sourceMaps", JSONArray(sourceMaps.toList()))
            .put("externalUrls", JSONArray(externalUrls.take(60)))
    }

    fun mergeBundleReports(pageUrl: String, reports: List<JSONObject>): JSONObject {
        val libs = linkedSetOf<String>()
        val apis = linkedSetOf<String>()
        val gql = linkedSetOf<String>()
        val routes = linkedSetOf<String>()
        val ws = linkedSetOf<String>()
        val maps = linkedSetOf<String>()
        val scriptsSummary = JSONArray()
        var totalChars = 0L

        reports.forEach { r ->
            totalChars += r.optLong("sizeChars", 0L)
            copyStrings(r.optJSONArray("libraries"), libs)
            copyStrings(r.optJSONArray("apiEndpoints"), apis)
            copyStrings(r.optJSONArray("graphqlOperations"), gql)
            copyStrings(r.optJSONArray("routes"), routes)
            copyStrings(r.optJSONArray("websockets"), ws)
            copyStrings(r.optJSONArray("sourceMaps"), maps)
            scriptsSummary.put(
                JSONObject()
                    .put("url", r.optString("scriptUrl"))
                    .put("sizeChars", r.optInt("sizeChars"))
                    .put("obfuscationHint", r.optString("obfuscationHint"))
                    .put("apiCount", r.optJSONArray("apiEndpoints")?.length() ?: 0)
                    .put("routeCount", r.optJSONArray("routes")?.length() ?: 0)
            )
        }

        return JSONObject()
            .put("pageUrl", pageUrl)
            .put("scriptsAnalyzed", reports.size)
            .put("totalChars", totalChars)
            .put("libraries", JSONArray(libs.toList()))
            .put("apiEndpoints", JSONArray(apis.take(150)))
            .put("graphqlOperations", JSONArray(gql.take(80)))
            .put("routes", JSONArray(routes.take(150)))
            .put("websockets", JSONArray(ws.take(40)))
            .put("sourceMaps", JSONArray(maps.toList()))
            .put("scripts", scriptsSummary)
    }

    private fun copyStrings(arr: JSONArray?, target: MutableSet<String>) {
        if (arr == null) return
        for (i in 0 until arr.length()) {
            val s = arr.optString(i)
            if (s.isNotBlank()) target.add(s)
        }
    }
}
