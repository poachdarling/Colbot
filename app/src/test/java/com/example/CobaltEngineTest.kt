package com.example

import com.example.engine.CookieItem
import com.example.engine.CookieSessionManager
import com.example.engine.ProxyEngine
import com.example.engine.TabSnapshotItem
import com.example.engine.UserscriptParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CobaltEngineTest {

    @Test
    fun userscriptParser_extractsMetadataAndMatchesUrls() {
        val script = """
            // ==UserScript==
            // @name         GitHub Enhancer
            // @namespace    cobalt.test
            // @version      2.1.0
            // @description  Enhances GitHub UI
            // @match        https://github.com/*
            // @exclude      https://github.com/login
            // @run-at       document-start
            // @grant        GM_addStyle
            // ==/UserScript==
            console.log("loaded");
        """.trimIndent()

        val ext = UserscriptParser.parseUserScript(script)
        assertEquals("GitHub Enhancer", ext.name)
        assertEquals("2.1.0", ext.version)
        assertEquals("document-start", ext.runAt)
        assertTrue(UserscriptParser.matchesUrl(ext, "https://github.com/explore"))
        assertFalse(UserscriptParser.matchesUrl(ext, "https://github.com/login"))
        assertFalse(UserscriptParser.matchesUrl(ext, "https://example.com/"))
    }

    @Test
    fun proxyEngine_parsesVariousProxyFormats() {
        val engine = ProxyEngine()
        val raw = """
            # comment line
            192.168.1.50:8080
            10.0.0.2:1080:alice:secret123
            socks5://bob:pass@proxy.example.com:9050
        """.trimIndent()

        val parsed = engine.parseProxyLines(raw)
        assertEquals(3, parsed.size)
        assertEquals("192.168.1.50", parsed[0].host)
        assertEquals(8080, parsed[0].port)
        assertEquals("alice", parsed[1].username)
        assertEquals("secret123", parsed[1].password)
        assertEquals("SOCKS5", parsed[2].protocol)
        assertEquals("bob", parsed[2].username)
        assertEquals(9050, parsed[2].port)
    }

    @Test
    fun cookieSessionManager_exportsJsonAndNetscapeAndTabs() {
        val mgr = CookieSessionManager()
        val cookies = listOf(
            CookieItem("session_id", "abc123", "example.com", "/", secure = true, httpOnly = true)
        )
        val json = mgr.exportCookiesAsJson(cookies)
        assertTrue(json.contains("session_id"))
        assertTrue(json.contains("abc123"))

        val netscape = mgr.exportCookiesAsNetscape(cookies)
        assertTrue(netscape.contains(".example.com\tTRUE\t/\tTRUE"))

        val tabsJson = mgr.serializeTabs(
            listOf(TabSnapshotItem("Home", "https://example.com", desktopMode = true))
        )
        val restored = mgr.deserializeTabs(tabsJson)
        assertEquals(1, restored.size)
        assertEquals("https://example.com", restored[0].url)
        assertTrue(restored[0].desktopMode)
    }

    @Test
    fun builtInProxies_includeWorkingDohTunnels() {
        val defaults = com.example.data.local.BuiltInDefaults.defaultProxies()
        assertTrue(defaults.size >= 12)
        assertTrue(defaults.all { it.protocol == "DOH_TUNNEL" && it.dohUrl.startsWith("https://") })
    }

    @Test
    fun warmTabDefaults_keepTabsAliveAndTelemetryUpdates() {
        val defaults = com.example.data.local.BrowserUiSettings()
        assertFalse(defaults.ultraLowRamMode)
        assertTrue(defaults.keepProfileTabsWarm)
        assertTrue(defaults.maxLiveWebViews >= 8)
        assertFalse(defaults.autoHibernateOnBackground)
        assertTrue(defaults.webNotificationsEnabled)

        com.example.engine.CobaltEngineBridge.updateSnapshot(
            totalTabs = 5,
            liveWebViews = 1,
            hibernatedTabs = 4,
            profileName = "Personal Main",
            proxySummary = "DOH_TUNNEL:443",
            ramMb = 64
        )
        val snap = com.example.engine.CobaltEngineBridge.status.value
        assertEquals(5, snap.totalTabs)
        assertEquals(1, snap.liveWebViews)
        assertEquals(4, snap.hibernatedTabs)
        assertEquals(64, snap.ramMb)

        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val mem = com.example.engine.CobaltEngineBridge.readMemoryTelemetry(ctx)
        assertTrue(mem.javaHeapMaxMb > 0)
    }

    @Test
    fun runtimeWorkspaceSerialization_roundTripsTabsAndFlags() {
        val t1 = com.example.engine.BrowserTab(
            id = "tab-1",
            profileId = 2L,
            url = "https://news.ycombinator.com",
            title = "Hacker News",
            isDesktopMode = true,
            isIncognito = false,
            isPinnedKeepAlive = true,
            isMuted = true,
            blockImages = true,
            safeMode = false,
            useSoftwareRendering = true,
            textZoom = 125,
            forceDark = true,
            compatibilityMode = true,
            lastActiveAt = 1700000000000L
        )
        val t2 = com.example.engine.BrowserTab(
            id = "tab-2",
            profileId = 1L,
            url = "https://developer.android.com",
            title = "Android Developers"
        )
        val json = com.example.engine.CobaltRuntime.serializeWorkspace(listOf(t1, t2), "tab-2")
        val (activeId, restored) = com.example.engine.CobaltRuntime.deserializeWorkspace(json)

        assertEquals("tab-2", activeId)
        assertEquals(2, restored.size)
        assertEquals("https://news.ycombinator.com", restored[0].url)
        assertEquals(2L, restored[0].profileId)
        assertTrue(restored[0].isDesktopMode)
        assertTrue(restored[0].isPinnedKeepAlive)
        assertTrue(restored[0].isMuted)
        assertTrue(restored[0].blockImages)
        assertTrue(restored[0].useSoftwareRendering)
        assertEquals(125, restored[0].textZoom)
        assertTrue(restored[0].forceDark)
        assertTrue(restored[0].compatibilityMode)
        assertEquals("https://developer.android.com", restored[1].url)
        assertEquals(100, restored[1].textZoom)
        assertFalse(restored[1].forceDark)
        assertFalse(restored[1].compatibilityMode)
    }

    @Test
    fun verificationAllowlist_exemptsChallengeDomainsAndMatchesSystemUa() {
        assertTrue(com.example.engine.CobaltWebViewManager.isVerificationUrl("https://challenges.cloudflare.com/turnstile/v0/api.js"))
        assertTrue(com.example.engine.CobaltWebViewManager.isVerificationUrl("https://example.com/cdn-cgi/challenge-platform/scripts/jsd/main.js"))
        assertTrue(com.example.engine.CobaltWebViewManager.isVerificationUrl("https://www.google.com/recaptcha/api.js"))
        assertTrue(com.example.engine.CobaltWebViewManager.isVerificationUrl("https://www.recaptcha.net/recaptcha/api2/anchor"))
        assertTrue(com.example.engine.CobaltWebViewManager.isVerificationUrl("https://js.hcaptcha.com/1/api.js"))
        assertTrue(com.example.engine.CobaltWebViewManager.isVerificationUrl("https://client-api.arkoselabs.com/v2/api.js"))
        assertFalse(com.example.engine.CobaltWebViewManager.isVerificationUrl("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"))
        assertFalse(com.example.engine.CobaltWebViewManager.isVerificationUrl("https://doubleclick.net/pixel"))

        val nativeUa = "Mozilla/5.0 (Linux; Android 16; TestDevice) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/140.0.0.0 Mobile Safari/537.36"
        assertEquals(
            nativeUa,
            com.example.data.model.UserAgentPresets.resolve(
                preset = com.example.data.model.UserAgentPresets.SYSTEM_WEBVIEW,
                customUa = "",
                desktopOverride = false,
                systemDefaultUa = nativeUa
            )
        )
    }

    @Test
    fun rendererRecovery_rebuildsSeamlesslyOnOsTerminationAndGuardsRepeatedCrashes() {
        val initialTab = com.example.engine.BrowserTab(
            id = "tab-arena",
            profileId = 1L,
            url = "https://arena.ai/agent/test",
            title = "Arena | Benchmark"
        )

        // OS low memory / graphics context reset (didCrash = false) should NEVER lock the tab in an error card
        // or downgrade hardware rendering to slow software layers.
        var recovered = initialTab
        repeat(5) { idx ->
            recovered = com.example.engine.CobaltRuntime.recoverTabAfterRendererGone(recovered, didCrash = false)
            assertEquals(idx + 1, recovered.rendererVersion)
            assertEquals(null, recovered.rendererError)
            assertFalse(recovered.useSoftwareRendering)
            assertEquals(0, recovered.rendererCrashCount)
        }

        // Actual renderer crashes auto-recover twice cleanly before showing recovery card
        val crash1 = com.example.engine.CobaltRuntime.recoverTabAfterRendererGone(initialTab, didCrash = true)
        assertEquals(null, crash1.rendererError)
        assertEquals(1, crash1.rendererCrashCount)
        assertEquals(1, crash1.rendererVersion)

        val crash2 = com.example.engine.CobaltRuntime.recoverTabAfterRendererGone(crash1, didCrash = true)
        assertEquals(null, crash2.rendererError)
        assertEquals(2, crash2.rendererCrashCount)
        assertEquals(2, crash2.rendererVersion)

        val crash3 = com.example.engine.CobaltRuntime.recoverTabAfterRendererGone(crash2, didCrash = true)
        assertTrue(crash3.rendererError != null)
    }

    @Test
    fun mcpDefaults_autoStartPort1026() {
        val settings = com.example.data.local.BrowserUiSettings()
        assertTrue(settings.mcpServerEnabled)
        assertEquals(1026, settings.mcpServerPort)
        assertFalse(settings.mcpAllowLan)
        assertEquals(1026, com.example.engine.McpServerState().port)
    }

    @Test
    fun mcpServer_supportsHttpStreamableAndRawStdioTcpAndAllTools() = kotlinx.coroutines.runBlocking {
        val fakeBridge = object : com.example.engine.McpHostBridge {
            var lastNavigated: String? = null
            override fun listTabsJson() = org.json.JSONArray().put(
                org.json.JSONObject().put("id", "tab-1").put("url", "https://cobalt.dev").put("title", "Cobalt")
            )
            override fun getActiveTabId(): String = "tab-1"
            override suspend fun openTab(url: String?, profileId: Long?, inBackground: Boolean) = "tab-2"
            override suspend fun navigate(tabId: String?, input: String): String {
                lastNavigated = input
                return input
            }
            override suspend fun selectTab(tabId: String) = true
            override suspend fun closeTab(tabId: String) = true
            override suspend fun duplicateTab(tabId: String?) = "tab-3"
            override suspend fun closeOtherTabs(keepTabId: String?, keepPinned: Boolean) = 1
            override suspend fun goBack(tabId: String?) = true
            override suspend fun goForward(tabId: String?) = false
            override suspend fun reload(tabId: String?, bypassCache: Boolean) = true
            override suspend fun stopLoading(tabId: String?) = true
            override suspend fun waitForLoad(tabId: String?, timeoutMs: Long) = org.json.JSONObject().put("loaded", true)

            override suspend fun captureScreenshot(
                tabId: String?,
                selector: String?,
                fullPage: Boolean,
                maxWidth: Int,
                quality: Int,
                format: String,
                annotateInteractive: Boolean
            ) = com.example.engine.ScreenshotCaptureResult(
                ok = true,
                base64 = "ZmFrZS1pbWFnZS1ieXRlcw==",
                mimeType = if (format == "png") "image/png" else "image/jpeg",
                width = maxWidth,
                height = 1200,
                byteCount = 16,
                url = "https://cobalt.dev",
                title = "Cobalt",
                annotatedMarksJson = if (annotateInteractive) "{\"count\":1,\"marks\":[{\"markId\":1,\"selector\":\"#go\"}]}" else null
            )
            override suspend fun getViewportInfo(tabId: String?) = "{\"innerWidth\":412,\"innerHeight\":915}"

            override suspend fun waitForSelector(tabId: String?, selector: String, timeoutMs: Long, visibleOnly: Boolean) = "{\"found\":true}"
            override suspend fun evalJs(tabId: String?, code: String) = "\"ok:$code\""
            override suspend fun getDom(tabId: String?, selector: String?, mode: String) = "<html><body><h1>Hi</h1></body></html>"
            override suspend fun querySelector(tabId: String?, selector: String, limit: Int, highlight: Boolean) = "{\"totalMatches\":1}"
            override suspend fun getAccessibilityTree(tabId: String?, maxNodes: Int) = "{\"count\":2,\"nodes\":[{\"role\":\"heading\",\"name\":\"Hi\"}]}"
            override suspend fun getForms(tabId: String?) = "{\"count\":0,\"forms\":[]}"
            override suspend fun fillForm(tabId: String?, fields: org.json.JSONObject, submitSelector: String?) = "{\"ok\":true}"
            override suspend fun click(tabId: String?, selector: String?, markId: Int?, x: Float?, y: Float?, doubleClick: Boolean) = "{\"ok\":true}"
            override suspend fun hover(tabId: String?, selector: String) = "{\"ok\":true}"
            override suspend fun selectOption(tabId: String?, selector: String, value: String?, label: String?, index: Int?) = "{\"ok\":true}"
            override suspend fun pressKey(tabId: String?, key: String, selector: String?) = "{\"ok\":true}"
            override suspend fun focusOrBlur(tabId: String?, selector: String, focus: Boolean) = "{\"ok\":true}"
            override suspend fun type(tabId: String?, selector: String, text: String, submit: Boolean) = "{\"ok\":true}"
            override suspend fun scroll(tabId: String?, dx: Int, dy: Int, selector: String?, position: String?) = "{\"ok\":true}"
            override suspend fun findInPage(tabId: String?, query: String, maxMatches: Int) = "{\"totalMatches\":1}"
            override suspend fun highlightElements(tabId: String?, selector: String, color: String) = "{\"highlighted\":1}"
            override suspend fun clearOverlays(tabId: String?) = "{\"ok\":true}"

            override suspend fun extractLinks(tabId: String?, filter: String?, limit: Int) = "{\"count\":0,\"links\":[]}"
            override suspend fun extractTables(tabId: String?, maxTables: Int) = "{\"count\":1,\"tables\":[{\"headers\":[\"A\"],\"rows\":[[\"1\"]]}]}"
            override suspend fun extractImages(tabId: String?, onlyBroken: Boolean, limit: Int) = "{\"count\":0,\"images\":[]}"
            override suspend fun extractMedia(tabId: String?) = "{\"count\":0,\"media\":[]}"
            override suspend fun controlMedia(tabId: String?, action: String, selector: String?, seconds: Double?, rate: Double?) = "{\"ok\":true}"
            override suspend fun getArticleMarkdown(tabId: String?, maxChars: Int) = "# Cobalt\n\nBody text"
            override suspend fun getSelectionText(tabId: String?) = "{\"text\":\"Cobalt\"}"
            override suspend fun getComputedStyles(tabId: String?, selector: String, properties: List<String>?) = "{\"ok\":true}"

            override suspend fun injectCss(tabId: String?, css: String) = "{\"ok\":true}"
            override suspend fun removeInjectedCss(tabId: String?) = "{\"removed\":1}"
            override suspend fun toggleTabFeature(tabId: String?, feature: String, enabled: Boolean?) = org.json.JSONObject().put("ok", true)
            override suspend fun setTextZoom(tabId: String?, zoomPercent: Int) = true

            override fun getConsoleLogsJson(tabId: String?, level: String?, limit: Int) = org.json.JSONArray()
            override fun getNetworkLogsJson(tabId: String?, onlyBlocked: Boolean, limit: Int, urlFilter: String?) = org.json.JSONArray()
            override fun clearLogs(tabId: String?) {}
            override suspend fun httpFetch(url: String, method: String, headers: org.json.JSONObject?, body: String?, maxChars: Int) =
                org.json.JSONObject().put("code", 200).put("url", url)
            override fun inspectSslJson(tabId: String?) = org.json.JSONObject().put("isHttps", true)

            override suspend fun getStorageJson(tabId: String?, storageType: String) = org.json.JSONArray()
            override suspend fun setStorageItem(tabId: String?, storageType: String, key: String, value: String?) = true
            override suspend fun clearStorage(tabId: String?, storageType: String) = true
            override fun getCookiesJson(tabId: String?, url: String?) = org.json.JSONArray()
            override fun setCookie(url: String?, name: String, value: String, domain: String?, path: String, secure: Boolean) = true
            override fun deleteCookie(url: String?, name: String?) = true

            override suspend fun runPerformanceAudit(tabId: String?) = "{\"ttfbMs\":42}"
            override suspend fun inspectPageTech(tabId: String?) = "{\"tech\":[\"React\"]}"

            override suspend fun listBookmarksJson(query: String?) = org.json.JSONArray()
            override suspend fun addBookmark(url: String?, title: String?) = org.json.JSONObject().put("ok", true)
            override suspend fun deleteBookmark(bookmarkId: Long) = true
            override suspend fun listHistoryJson(query: String?, limit: Int) = org.json.JSONArray()
            override suspend fun clearHistory() = true
            override fun listDownloadsJson() = org.json.JSONArray()
            override fun startDownload(url: String) = true
            override fun listSessionsJson() = org.json.JSONArray()
            override suspend fun saveSession(name: String?) = org.json.JSONObject().put("ok", true)
            override suspend fun restoreSession(sessionId: Long) = true

            override fun listProfilesJson() = org.json.JSONArray()
            override suspend fun switchProfile(profileId: Long) = true
            override suspend fun createProfile(name: String, isIncognito: Boolean, adBlockEnabled: Boolean, fingerprintProtection: Boolean) =
                org.json.JSONObject().put("id", 99L).put("name", name)
            override fun listProxiesJson() = org.json.JSONArray()
            override suspend fun setProfileProxy(proxyId: Long?) = true
            override suspend fun testProxy(proxyId: Long) = org.json.JSONObject().put("reachable", true)
            override fun listExtensionsJson() = org.json.JSONArray()
            override suspend fun runExtension(extensionId: Long, tabId: String?) = true
            override suspend fun installUserscript(name: String?, scriptCode: String, cssCode: String?, matchPatterns: String?) =
                org.json.JSONObject().put("ok", true)

            override fun getMemoryStatusJson() = org.json.JSONObject().put("processPssMb", 55)
            override suspend fun hibernateIdle(forceAllNonActive: Boolean) = 2
            override suspend fun purgeCacheAndStorage() = 4096L
            override fun sendNotification(title: String, body: String, tabId: String?) = true

            override suspend fun detectChallenge(tabId: String?) =
                "{\"detected\":true,\"status\":\"challenge_pending\",\"providers\":[\"cloudflare_turnstile\"]}"
            override suspend fun setCompatibilityMode(tabId: String?, enabled: Boolean, reload: Boolean) = true
            override suspend fun requestHumanVerification(
                tabId: String?,
                message: String?,
                enableCompatibilityMode: Boolean,
                waitForResolution: Boolean,
                timeoutMs: Long
            ) = org.json.JSONObject().put("ok", true).put("status", "awaiting_human")
            override fun openExternalBrowser(tabId: String?, url: String?) = true
        }

        val server = com.example.engine.CobaltMcpServer(fakeBridge)
        val allNames = server.toolDefinitions.map { it.name }
        val uniqueNames = allNames.toSet()
        val duplicates = allNames.groupingBy { it }.eachCount().filter { it.value > 1 }
        assertTrue("Expected zero duplicate MCP tools, found: $duplicates", duplicates.isEmpty())
        assertTrue("Expected 490+ MCP tools, got ${server.toolDefinitions.size} (${server.toolCountByCategory()})", server.toolDefinitions.size >= 490)
        assertTrue("Expected craft_studio category", server.toolCountByCategory().containsKey("craft_studio"))
        assertEquals(allNames.size, uniqueNames.size)

        // Direct stdio line test
        val initOut = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05"}}""")!!
        val initJson = org.json.JSONObject(initOut)
        assertEquals("cobalt-browser-mcp", initJson.getJSONObject("result").getJSONObject("serverInfo").getString("name"))

        // Vision screenshot returns MCP image + text content blocks
        val shotOut = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":21,"method":"tools/call","params":{"name":"devtools_screenshot","arguments":{"maxWidth":720}}}""")!!
        val shotContent = org.json.JSONObject(shotOut).getJSONObject("result").getJSONArray("content")
        assertEquals("image", shotContent.getJSONObject(0).getString("type"))
        assertEquals("image/jpeg", shotContent.getJSONObject(0).getString("mimeType"))
        assertEquals("ZmFrZS1pbWFnZS1ieXRlcw==", shotContent.getJSONObject(0).getString("data"))
        assertEquals("text", shotContent.getJSONObject(1).getString("type"))

        // Annotated Set-of-Marks Vision screenshot returns image + marks map
        val somOut = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":22,"method":"tools/call","params":{"name":"devtools_screenshot_annotated","arguments":{}}}""")!!
        val somContent = org.json.JSONObject(somOut).getJSONObject("result").getJSONArray("content")
        assertEquals("image", somContent.getJSONObject(0).getString("type"))
        assertTrue(somContent.getJSONObject(1).getString("text").contains("marks"))

        // Prompts list + get
        val promptsOut = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":23,"method":"prompts/list"}""")!!
        val promptsArr = org.json.JSONObject(promptsOut).getJSONObject("result").getJSONArray("prompts")
        assertEquals(5, promptsArr.length())

        val promptGetOut = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":24,"method":"prompts/get","params":{"name":"vision_page_analysis"}}""")!!
        assertTrue(promptGetOut.contains("devtools_screenshot_annotated"))

        val hitlPromptOut = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":28,"method":"prompts/get","params":{"name":"human_verification_handoff"}}""")!!
        assertTrue(hitlPromptOut.contains("browser_request_human_verification"))

        // Interactive verification & human-in-the-loop handoff tools
        val challengeOut = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":29,"method":"tools/call","params":{"name":"devtools_detect_challenge","arguments":{}}}""")!!
        assertTrue(challengeOut.contains("cloudflare_turnstile"))

        val compatOut = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":30,"method":"tools/call","params":{"name":"browser_set_compatibility_mode","arguments":{"enabled":true,"reload":true}}}""")!!
        assertTrue(compatOut.contains("compatibilityMode"))

        val verifyOut = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":31,"method":"tools/call","params":{"name":"browser_request_human_verification","arguments":{"enableCompatibilityMode":true}}}""")!!
        assertTrue(verifyOut.contains("awaiting_human"))

        val extOut = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":32,"method":"tools/call","params":{"name":"browser_open_external_browser","arguments":{}}}""")!!
        assertTrue(extOut.contains("true"))

        // Expanded DevTools & Profile tools
        val evalOut = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"devtools_eval_js","arguments":{"code":"1+1"}}}""")!!
        val evalText = org.json.JSONObject(evalOut).getJSONObject("result").getJSONArray("content").getJSONObject(0).getString("text")
        assertTrue(evalText.contains("ok:1+1"))

        val a11yOut = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":25,"method":"tools/call","params":{"name":"devtools_get_accessibility_tree","arguments":{}}}""")!!
        assertTrue(a11yOut.contains("heading"))

        val tableOut = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":26,"method":"tools/call","params":{"name":"devtools_extract_tables","arguments":{}}}""")!!
        assertTrue(tableOut.contains("tables"))

        val profOut = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":27,"method":"tools/call","params":{"name":"browser_create_profile","arguments":{"name":"Research","isIncognito":true}}}""")!!
        assertTrue(profOut.contains("Research"))

        val resOut = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":3,"method":"resources/read","params":{"uri":"cobalt://telemetry"}}""")!!
        assertTrue(resOut.contains("processPssMb"))

        // Verify representative tools from every extra pack execute cleanly without errors
        val packChecks = listOf(
            "dom_count_elements" to """{"selector":"div"}""",
            "seo_get_open_graph" to """{}""",
            "sec_parse_csp" to """{"header":"default-src 'self'; script-src 'unsafe-inline' https://cdn.example.com"}""",
            "perf_navigation_timing" to """{}""",
            "api_http_status_info" to """{"code":429}""",
            "util_hash_sha256" to """{"text":"cobalt"}""",
            "util_jwt_decode" to """{"token":"eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NSJ9.sig"}""",
            "net_cidr_range" to """{"cidr":"192.168.1.0/24"}""",
            "color_contrast_wcag" to """{"fg":"#FFFFFF","bg":"#000000"}""",
            "math_eval" to """{"expr":"(12+8)*3"}""",
            "scrape_extract_emails" to """{}""",
            "qa_assert_url_contains" to """{"substring":"example"}""",
            "ws_tabs_summary" to """{}""",
            "mcp_list_categories" to """{}""",
            "mcp_search_tools" to """{"query":"sha256"}"""
        )
        packChecks.forEachIndexed { idx, (toolName, argsJson) ->
            val out = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":${200 + idx},"method":"tools/call","params":{"name":"$toolName","arguments":$argsJson}}""")!!
            val resp = org.json.JSONObject(out)
            val result = resp.getJSONObject("result")
            assertFalse("Tool $toolName returned error: $out", result.optBoolean("isError", false))
        }

        // Verify pure-Kotlin tool outputs are genuinely computed
        val hashResp = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":301,"method":"tools/call","params":{"name":"util_hash_sha256","arguments":{"text":"abc"}}}""")!!
        assertTrue(hashResp.contains("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"))
        val mathResp = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":302,"method":"tools/call","params":{"name":"math_eval","arguments":{"expr":"(12+8)*3"}}}""")!!
        assertTrue(mathResp.contains("60"))
        val catResp = server.executeRawStdioLine("""{"jsonrpc":"2.0","id":303,"method":"tools/call","params":{"name":"mcp_list_categories","arguments":{}}}""")!!
        assertTrue(catResp.contains("data_crypto_text"))
        assertTrue(catResp.contains("scrape_extract"))
        assertTrue(catResp.contains("automation_qa"))
        assertTrue(catResp.contains("workspace_android"))

        // Start real TCP socket listener on an ephemeral port and test BOTH HTTP /mcp and raw TCP Stdio NDJSON
        server.start(port = 0, allowLan = false)
        try {
            val port = server.state.value.port
            assertTrue(server.state.value.isRunning)
            assertTrue(port > 0)

            // 1. Raw TCP Stdio NDJSON over socket
            java.net.Socket("127.0.0.1", port).use { sock ->
                val out = sock.getOutputStream()
                val reader = java.io.BufferedReader(java.io.InputStreamReader(sock.getInputStream()))
                out.write("""{"jsonrpc":"2.0","id":99,"method":"tools/call","params":{"name":"browser_navigate","arguments":{"url":"https://example.org"}}}""".toByteArray())
                out.write('\n'.code)
                out.flush()
                val line = reader.readLine()!!
                val tcpResp = org.json.JSONObject(line)
                val tcpText = tcpResp.getJSONObject("result").getJSONArray("content").getJSONObject(0).getString("text")
                val navJson = org.json.JSONObject(tcpText)
                assertEquals("https://example.org", navJson.getString("navigatedTo"))
                assertEquals("https://example.org", fakeBridge.lastNavigated)
            }

            // 2. HTTP Streamable POST /mcp
            val conn = (java.net.URL("http://127.0.0.1:$port/mcp").openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            conn.outputStream.use {
                it.write("""{"jsonrpc":"2.0","id":10,"method":"tools/list"}""".toByteArray())
            }
            assertEquals(200, conn.responseCode)
            val httpBody = conn.inputStream.bufferedReader().readText()
            val httpToolsArr = org.json.JSONObject(httpBody).getJSONObject("result").getJSONArray("tools")
            assertTrue("Expected 420+ HTTP tools, got ${httpToolsArr.length()}", httpToolsArr.length() >= 420)
            assertTrue(httpBody.contains("devtools_screenshot"))
            assertTrue(httpBody.contains("devtools_screenshot_annotated"))
            assertTrue(httpBody.contains("devtools_performance_metrics"))
            assertTrue(httpBody.contains("browser_list_tabs"))
            assertTrue(httpBody.contains("mcp_search_tools"))

            // 3. Filtered HTTP POST /mcp tools/list
            val filterConn = (java.net.URL("http://127.0.0.1:$port/mcp").openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            filterConn.outputStream.use {
                it.write("""{"jsonrpc":"2.0","id":11,"method":"tools/list","params":{"category":"data_crypto_text"}}""".toByteArray())
            }
            assertEquals(200, filterConn.responseCode)
            val filterBody = filterConn.inputStream.bufferedReader().readText()
            val filteredArr = org.json.JSONObject(filterBody).getJSONObject("result").getJSONArray("tools")
            assertTrue(filteredArr.length() in 30..60)
            assertTrue(filterBody.contains("util_hash_sha256"))
        } finally {
            server.stop()
        }
    }

    @Test
    fun legacyArtifactPurge_cleansLeftoverUbuntuAndProotDirsOnly() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val leftover = java.io.File(ctx.filesDir, "ubuntu-fs").apply { mkdirs() }
        java.io.File(leftover, "dummy.bin").writeText("123456")
        val keep = java.io.File(ctx.filesDir, "cobalt_keep_dir").apply { mkdirs() }
        val keepFile = java.io.File(keep, "ok.txt").apply { writeText("ok") }

        val freed = com.example.engine.CobaltEngineBridge.purgeLegacyArtifacts(ctx)
        assertTrue(freed >= 6L)
        assertFalse(leftover.exists())
        assertTrue(keepFile.exists())
        keep.deleteRecursively()
    }

    @Test
    fun craftStudio_fileInspector_jsAnalyzer_andDiffEngine() {
        // 1. Magic bytes + Entropy + Strings
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + "COBALT_CRAFT_HELLO".toByteArray()
        val magic = com.example.engine.craft.CraftFileInspector.detectMagicBytes(pngHeader)
        assertEquals("PNG image", magic.getString("type"))
        val strings = com.example.engine.craft.CraftFileInspector.extractPrintableStrings(pngHeader)
        assertTrue(strings.toString().contains("COBALT_CRAFT_HELLO"))
        val ent = com.example.engine.craft.CraftFileInspector.computeEntropy(ByteArray(256) { it.toByte() })
        assertTrue(ent.getDouble("entropy") > 7.9)

        // 2. Synthetic APK/ZIP inspection
        val baos = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(java.util.zip.ZipEntry("AndroidManifest.xml")); zos.write("manifest".toByteArray()); zos.closeEntry()
            zos.putNextEntry(java.util.zip.ZipEntry("classes.dex")); zos.write("dex".toByteArray()); zos.closeEntry()
            zos.putNextEntry(java.util.zip.ZipEntry("lib/arm64-v8a/libdemo.so")); zos.write("elf".toByteArray()); zos.closeEntry()
        }
        val apkReport = com.example.engine.craft.CraftFileInspector.inspectZipOrApk(baos.toByteArray())
        assertTrue(apkReport.getBoolean("looksLikeApk"))
        assertTrue(apkReport.getBoolean("hasAndroidManifest"))
        assertEquals(1, apkReport.getInt("dexCount"))
        assertTrue(apkReport.getJSONArray("nativeAbis").toString().contains("arm64-v8a"))

        // 3. Synthetic libpcap LE packet capture (1 Ethernet/IPv4/TCP frame)
        val pcap = java.nio.ByteBuffer.allocate(24 + 16 + 38).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        pcap.putInt(0xA1B2C3D4.toInt()).putShort(2).putShort(4).putInt(0).putInt(0).putInt(65535).putInt(1)
        pcap.putInt(1700000000).putInt(12345).putInt(38).putInt(38)
        // Ethernet (14 bytes) with EtherType 0x0800 (IPv4)
        pcap.put(ByteArray(12)).put(0x08.toByte()).put(0x00.toByte())
        // IPv4 (20 bytes): ver/ihl=0x45, proto=6 (TCP), src=10.0.0.1, dst=1.1.1.1
        pcap.put(0x45.toByte()).put(ByteArray(8)).put(6.toByte()).put(ByteArray(2))
        pcap.put(byteArrayOf(10, 0, 0, 1)).put(byteArrayOf(1, 1, 1, 1))
        // TCP ports: 44321 -> 443
        pcap.put(byteArrayOf(0xAD.toByte(), 0x21.toByte(), 0x01.toByte(), 0xBB.toByte()))
        val pcapRes = com.example.engine.craft.CraftFileInspector.parsePcap(pcap.array())
        assertTrue(pcapRes.getBoolean("isPcap"))
        assertEquals(1, pcapRes.getInt("totalPackets"))
        assertEquals("TCP", pcapRes.getJSONArray("packets").getJSONObject(0).getString("protocol"))
        assertTrue(pcapRes.getJSONArray("packets").getJSONObject(0).getString("summary").contains("10.0.0.1:44321 -> 1.1.1.1:443"))

        // 4. JS & API Surface Analyzer
        val js = """
            fetch("/api/v2/users");
            const r = { path: "/dashboard/settings" };
            const q = `query GetProfile(${'$'}id: ID!) { user { name } }`;
            //# sourceMappingURL=app.bundle.js.map
            // __NEXT_DATA__
        """.trimIndent()
        val jsRes = com.example.engine.craft.CraftJsApiAnalyzer.analyzeScriptText("app.js", js)
        fun org.json.JSONArray.items(): List<String> = (0 until length()).map { getString(it) }
        assertTrue("APIs: ${jsRes.getJSONArray("apiEndpoints")}", jsRes.getJSONArray("apiEndpoints").items().contains("/api/v2/users"))
        assertTrue("Routes: ${jsRes.getJSONArray("routes")}", jsRes.getJSONArray("routes").items().contains("/dashboard/settings"))
        assertTrue("GQL: ${jsRes.getJSONArray("graphqlOperations")}", jsRes.getJSONArray("graphqlOperations").items().contains("query GetProfile"))
        assertTrue("Maps: ${jsRes.getJSONArray("sourceMaps")}", jsRes.getJSONArray("sourceMaps").items().contains("app.bundle.js.map"))
        assertTrue("Libs: ${jsRes.getJSONArray("libraries")}", jsRes.getJSONArray("libraries").items().contains("Next.js"))

        // 5. Structural Diff Parity
        val base = org.json.JSONObject().put("title", "Home").put("domNodes", 100).put("links", 10).put("missingAlt", 0)
        val same = org.json.JSONObject().put("title", "Home").put("domNodes", 100).put("links", 10).put("missingAlt", 0)
        val changed = org.json.JSONObject().put("title", "Other").put("domNodes", 200).put("links", 20).put("missingAlt", 3)
        assertEquals(100.0, com.example.engine.craft.CraftDiffEngine.diffSnapshotsJson(base, same).getDouble("parityScore"), 0.01)
        assertTrue(com.example.engine.craft.CraftDiffEngine.diffSnapshotsJson(base, changed).getDouble("parityScore") < 60.0)
    }
}
