package com.example.engine

import org.json.JSONArray
import org.json.JSONObject

data class McpToolSpec(
    val name: String,
    val description: String,
    val inputSchema: JSONObject
)

object CobaltMcpToolCatalog {

    private fun schema(props: JSONObject = JSONObject(), required: List<String> = emptyList()): JSONObject =
        JSONObject().apply {
            put("type", "object")
            put("properties", props)
            if (required.isNotEmpty()) put("required", JSONArray(required))
        }

    private fun prop(type: String, desc: String): JSONObject =
        JSONObject().put("type", type).put("description", desc)

    fun buildAll(): List<McpToolSpec> {
        val tabIdProp = prop("string", "Target tabId (defaults to active tab)")
        return listOf(
            // --- Vision & Screenshots (3) ---
            McpToolSpec(
                "devtools_screenshot",
                "Capture a live base64 PNG/JPEG screenshot image of the browser tab or a CSS selector crop so Vision AI models can see the page.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("selector", prop("string", "Optional CSS selector to crop just that element"))
                    put("fullPage", prop("boolean", "Capture expanded scrollable page height (up to 3x viewport)"))
                    put("maxWidth", prop("integer", "Max output width in px (200-1440, default 800)"))
                    put("quality", prop("integer", "JPEG quality 25-100 (default 82)"))
                    put("format", prop("string", "jpeg | png (default jpeg)"))
                })
            ),
            McpToolSpec(
                "devtools_screenshot_annotated",
                "Set-of-Marks Vision screenshot: draws numbered [1], [2]... overlays on interactive page elements, returns the annotated image + exact element selector/coordinate map.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("maxWidth", prop("integer", "Max image width in px (default 800)"))
                    put("quality", prop("integer", "JPEG quality 25-100 (default 84)"))
                    put("format", prop("string", "jpeg | png"))
                })
            ),
            McpToolSpec(
                "devtools_viewport_info",
                "Return viewport dimensions, scroll offsets, scrollWidth/Height, DPR, and visibility metrics.",
                schema(JSONObject().put("tabId", tabIdProp))
            ),

            // --- Tab & Navigation Control (12) ---
            McpToolSpec("browser_list_tabs", "List all open Cobalt tabs across every profile with title, url, loading, pin & hibernation states.", schema()),
            McpToolSpec(
                "browser_open_tab",
                "Open a new browser tab with an optional URL, profileId, and background flag.",
                schema(JSONObject().apply {
                    put("url", prop("string", "URL or search term to load"))
                    put("profileId", prop("integer", "Profile ID to bind the tab to"))
                    put("inBackground", prop("boolean", "Open without switching focus"))
                })
            ),
            McpToolSpec(
                "browser_navigate",
                "Navigate the active or target tab to a URL or search query.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("url", prop("string", "Destination URL or search text"))
                }, listOf("url"))
            ),
            McpToolSpec("browser_select_tab", "Switch focus to a specific tabId.", schema(JSONObject().put("tabId", tabIdProp), listOf("tabId"))),
            McpToolSpec("browser_close_tab", "Close a specific or active tab.", schema(JSONObject().put("tabId", tabIdProp))),
            McpToolSpec("browser_duplicate_tab", "Duplicate an existing or active tab with its URL and view settings.", schema(JSONObject().put("tabId", tabIdProp))),
            McpToolSpec(
                "browser_close_other_tabs",
                "Close all tabs except the specified or active tab (optionally preserving pinned tabs).",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("keepPinned", prop("boolean", "Preserve pinned tabs (default true)"))
                })
            ),
            McpToolSpec("browser_go_back", "Navigate back in tab WebView history.", schema(JSONObject().put("tabId", tabIdProp))),
            McpToolSpec("browser_go_forward", "Navigate forward in tab WebView history.", schema(JSONObject().put("tabId", tabIdProp))),
            McpToolSpec(
                "browser_reload",
                "Reload the active or target tab, optionally bypassing cache.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("bypassCache", prop("boolean", "Clear WebView cache before reloading"))
                })
            ),
            McpToolSpec("browser_stop_loading", "Stop active page loading immediately.", schema(JSONObject().put("tabId", tabIdProp))),
            McpToolSpec(
                "browser_wait_for_load",
                "Wait until a tab finishes loading or timeout expires.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("timeoutMs", prop("integer", "Timeout in ms (500-30000)"))
                })
            ),

            // --- DOM, Waiters & Smart Page Automation (17) ---
            McpToolSpec(
                "devtools_wait_for_selector",
                "Wait until a CSS selector appears in the live DOM (and optionally becomes visible).",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("selector", prop("string", "CSS selector to wait for"))
                    put("timeoutMs", prop("integer", "Max wait in ms (default 6000)"))
                    put("visible", prop("boolean", "Require non-zero bounding rect"))
                }, listOf("selector"))
            ),
            McpToolSpec(
                "devtools_eval_js",
                "Execute JavaScript inside the live tab WebView and return its evaluated result.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("code", prop("string", "JavaScript code to evaluate"))
                }, listOf("code"))
            ),
            McpToolSpec(
                "devtools_get_dom",
                "Inspect rendered DOM HTML, visible text, or a CSS selector subtree from the live page.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("selector", prop("string", "Optional CSS selector to scope extraction"))
                    put("mode", prop("string", "html | text"))
                    put("maxChars", prop("integer", "Maximum characters to return"))
                })
            ),
            McpToolSpec(
                "devtools_query_selector",
                "Find DOM elements matching a CSS selector with attributes, text, bounding rects, and optional highlight.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("selector", prop("string", "CSS selector"))
                    put("limit", prop("integer", "Max elements to return"))
                    put("highlight", prop("boolean", "Flash cyan outline around matched elements"))
                }, listOf("selector"))
            ),
            McpToolSpec(
                "devtools_get_accessibility_tree",
                "Extract compact semantic accessibility tree (headings, landmarks, buttons, inputs, ARIA roles & names).",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("maxNodes", prop("integer", "Max nodes (10-250, default 80)"))
                })
            ),
            McpToolSpec("devtools_get_forms", "Inspect all HTML forms, fields, types, options, and current values on the page.", schema(JSONObject().put("tabId", tabIdProp))),
            McpToolSpec(
                "devtools_fill_form",
                "Batch-fill multiple form fields by CSS selector or name map and optionally click submit.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("fields", prop("object", "JSON object mapping selector or field name to value"))
                    put("submitSelector", prop("string", "Optional submit button CSS selector to click after filling"))
                }, listOf("fields"))
            ),
            McpToolSpec(
                "devtools_click",
                "Click an element by CSS selector, Vision Set-of-Marks markId, or viewport (x, y) coordinates.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("selector", prop("string", "CSS selector to click"))
                    put("markId", prop("integer", "Numeric markId from devtools_screenshot_annotated"))
                    put("x", prop("number", "Viewport X coordinate"))
                    put("y", prop("number", "Viewport Y coordinate"))
                    put("doubleClick", prop("boolean", "Also dispatch dblclick event"))
                })
            ),
            McpToolSpec(
                "devtools_hover",
                "Trigger hover/pointerover events on a CSS selector to open dropdown menus or tooltips.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("selector", prop("string", "CSS selector"))
                }, listOf("selector"))
            ),
            McpToolSpec(
                "devtools_select_option",
                "Choose an option in a <select> dropdown by value, visible label, or index.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("selector", prop("string", "<select> CSS selector"))
                    put("value", prop("string", "Option value"))
                    put("label", prop("string", "Option visible label"))
                    put("index", prop("integer", "0-based option index"))
                }, listOf("selector"))
            ),
            McpToolSpec(
                "devtools_press_key",
                "Dispatch keydown/keypress/keyup events (Enter, Escape, Tab, ArrowDown, etc.).",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("key", prop("string", "DOM key name e.g. Enter, Escape, Tab"))
                    put("selector", prop("string", "Optional CSS selector target (defaults to activeElement)"))
                }, listOf("key"))
            ),
            McpToolSpec(
                "devtools_focus_blur",
                "Focus or blur an element matched by CSS selector.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("selector", prop("string", "CSS selector"))
                    put("focus", prop("boolean", "true to focus, false to blur"))
                }, listOf("selector"))
            ),
            McpToolSpec(
                "devtools_type",
                "Type text into an input/textarea matched by CSS selector and optionally submit.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("selector", prop("string", "CSS selector of input/textarea"))
                    put("text", prop("string", "Text value to type"))
                    put("submit", prop("boolean", "Dispatch Enter / submit parent form"))
                }, listOf("selector", "text"))
            ),
            McpToolSpec(
                "devtools_scroll",
                "Scroll the live page by offset, to top/bottom, or scroll a CSS selector into view.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("dx", prop("integer", "Horizontal pixels"))
                    put("dy", prop("integer", "Vertical pixels"))
                    put("selector", prop("string", "CSS selector to scroll into view"))
                    put("position", prop("string", "top | bottom"))
                })
            ),
            McpToolSpec(
                "devtools_find_in_page",
                "Find visible text occurrences on the page and return match count with surrounding snippets.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("query", prop("string", "Text to find"))
                    put("maxMatches", prop("integer", "Max snippets to return"))
                }, listOf("query"))
            ),
            McpToolSpec(
                "devtools_highlight_elements",
                "Outline all elements matching a CSS selector with a custom color.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("selector", prop("string", "CSS selector"))
                    put("color", prop("string", "CSS color (default #00E5FF)"))
                }, listOf("selector"))
            ),
            McpToolSpec("devtools_clear_overlays", "Remove all Set-of-Marks badges, wireframe outlines, zapper bars, and element highlights.", schema(JSONObject().put("tabId", tabIdProp))),

            // --- Content Extraction & Media (8) ---
            McpToolSpec(
                "devtools_extract_links",
                "Extract hyperlinks (text + href) from the active page with optional filter.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("filter", prop("string", "Substring filter on href or text"))
                    put("limit", prop("integer", "Max links"))
                })
            ),
            McpToolSpec(
                "devtools_extract_tables",
                "Parse HTML <table> elements into structured headers and row arrays.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("maxTables", prop("integer", "Max tables to extract"))
                })
            ),
            McpToolSpec(
                "devtools_extract_images",
                "Extract page <img> URLs, alt texts, natural/rendered dimensions, and broken-image flags.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("onlyBroken", prop("boolean", "Return only broken images"))
                    put("limit", prop("integer", "Max images"))
                })
            ),
            McpToolSpec("devtools_extract_media", "List all <video> and <audio> elements with playback state, duration, muted, and volume.", schema(JSONObject().put("tabId", tabIdProp))),
            McpToolSpec(
                "devtools_control_media",
                "Control active <video>/<audio> players: play, pause, mute, unmute, seek, or playback speed.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("action", prop("string", "play | pause | mute | unmute | seek | speed"))
                    put("selector", prop("string", "Optional CSS selector (default video,audio)"))
                    put("seconds", prop("number", "Target timestamp in seconds for seek"))
                    put("rate", prop("number", "Playback speed e.g. 1.5 or 2.0"))
                }, listOf("action"))
            ),
            McpToolSpec(
                "devtools_get_article_markdown",
                "Extract clean Readability-style main article content formatted as Markdown.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("maxChars", prop("integer", "Max markdown characters"))
                })
            ),
            McpToolSpec("devtools_get_selection", "Return currently highlighted/selected text on the page.", schema(JSONObject().put("tabId", tabIdProp))),
            McpToolSpec(
                "devtools_get_computed_styles",
                "Inspect computed CSS properties and bounding rect of an element matched by CSS selector.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("selector", prop("string", "CSS selector"))
                    put("properties", prop("array", "Optional list of CSS property names"))
                }, listOf("selector"))
            ),

            // --- CSS, Rendering & Zoom (4) ---
            McpToolSpec(
                "devtools_inject_css",
                "Inject a live CSS stylesheet into the active page.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("css", prop("string", "CSS rules to inject"))
                }, listOf("css"))
            ),
            McpToolSpec("devtools_remove_injected_css", "Remove all Cobalt-injected stylesheets from the tab.", schema(JSONObject().put("tabId", tabIdProp))),
            McpToolSpec(
                "devtools_toggle_feature",
                "Toggle tab capabilities: desktopMode, forceDark, readerMode, mute, blockImages, pin, or wireframe.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("feature", prop("string", "desktopMode | forceDark | readerMode | mute | blockImages | pin | wireframe"))
                    put("enabled", prop("boolean", "Explicit boolean value (optional, toggles if omitted)"))
                }, listOf("feature"))
            ),
            McpToolSpec(
                "devtools_set_zoom",
                "Set WebView text zoom percentage (60 to 220) for a tab.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("zoomPercent", prop("integer", "Text zoom % (default 100)"))
                }, listOf("zoomPercent"))
            ),

            // --- Network, Console, Storage, Security & Audits (13) ---
            McpToolSpec(
                "devtools_get_console",
                "Read captured browser Console logs (errors, warnings, log lines).",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("level", prop("string", "ALL | ERROR | WARNING | LOG"))
                    put("limit", prop("integer", "Max entries"))
                })
            ),
            McpToolSpec(
                "devtools_get_network",
                "Read captured Network requests, main-frame navigations, and blocked trackers.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("onlyBlocked", prop("boolean", "Return only blocked requests"))
                    put("urlFilter", prop("string", "Optional URL substring filter"))
                    put("limit", prop("integer", "Max entries"))
                })
            ),
            McpToolSpec("devtools_clear_logs", "Clear DevTools console and network logs for a tab.", schema(JSONObject().put("tabId", tabIdProp))),
            McpToolSpec(
                "devtools_http_fetch",
                "Perform a live HTTP/HTTPS request through Cobalt's engine (honoring active proxy) for API inspection.",
                schema(JSONObject().apply {
                    put("url", prop("string", "Full http(s) URL"))
                    put("method", prop("string", "GET | POST | PUT | DELETE | HEAD"))
                    put("headers", prop("object", "Optional HTTP headers map"))
                    put("body", prop("string", "Optional request body"))
                    put("maxChars", prop("integer", "Max response body chars"))
                }, listOf("url"))
            ),
            McpToolSpec("devtools_inspect_ssl", "Inspect active tab's HTTPS/TLS certificate subject, issuer, validity dates, and HTTPS status.", schema(JSONObject().put("tabId", tabIdProp))),
            McpToolSpec(
                "devtools_get_storage",
                "Read localStorage or sessionStorage key-value pairs for the page.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("storageType", prop("string", "localStorage | sessionStorage"))
                })
            ),
            McpToolSpec(
                "devtools_set_storage",
                "Set or delete (null value) an item in localStorage or sessionStorage.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("storageType", prop("string", "localStorage | sessionStorage"))
                    put("key", prop("string", "Storage key"))
                    put("value", prop("string", "Value to store (omit/null to delete)"))
                }, listOf("key"))
            ),
            McpToolSpec(
                "devtools_clear_storage",
                "Clear all keys in localStorage or sessionStorage for the page.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("storageType", prop("string", "localStorage | sessionStorage"))
                })
            ),
            McpToolSpec(
                "devtools_get_cookies",
                "Read profile-isolated cookies for a tab or URL.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("url", prop("string", "Target URL"))
                })
            ),
            McpToolSpec(
                "devtools_set_cookie",
                "Inject or update a cookie in the active profile cookie jar.",
                schema(JSONObject().apply {
                    put("url", prop("string", "Target URL"))
                    put("name", prop("string", "Cookie name"))
                    put("value", prop("string", "Cookie value"))
                    put("domain", prop("string", "Cookie domain"))
                    put("path", prop("string", "Cookie path"))
                    put("secure", prop("boolean", "Secure flag"))
                }, listOf("name", "value"))
            ),
            McpToolSpec(
                "devtools_delete_cookie",
                "Delete a specific cookie or clear all site cookies for a URL.",
                schema(JSONObject().apply {
                    put("url", prop("string", "Target URL"))
                    put("name", prop("string", "Cookie name (omit to clear all site data)"))
                })
            ),
            McpToolSpec("devtools_performance_metrics", "Run live Navigation Timing, DOM complexity, SEO & Accessibility audit.", schema(JSONObject().put("tabId", tabIdProp))),
            McpToolSpec("devtools_audit_page", "Inspect detected web frameworks, meta/OG tags, and active browser fingerprint.", schema(JSONObject().put("tabId", tabIdProp))),

            // --- Bookmarks, History, Downloads, Sessions (10) ---
            McpToolSpec("browser_list_bookmarks", "List saved bookmarks for the active profile.", schema(JSONObject().put("query", prop("string", "Optional filter query")))),
            McpToolSpec(
                "browser_add_bookmark",
                "Bookmark a URL (defaults to active tab URL & title).",
                schema(JSONObject().apply {
                    put("url", prop("string", "URL to bookmark"))
                    put("title", prop("string", "Bookmark title"))
                })
            ),
            McpToolSpec("browser_delete_bookmark", "Delete a bookmark by its numeric id.", schema(JSONObject().put("bookmarkId", prop("integer", "Bookmark ID")), listOf("bookmarkId"))),
            McpToolSpec(
                "browser_list_history",
                "List or search recent browsing history entries for the active profile.",
                schema(JSONObject().apply {
                    put("query", prop("string", "Optional search filter"))
                    put("limit", prop("integer", "Max history entries (default 40)"))
                })
            ),
            McpToolSpec("browser_clear_history", "Clear browsing history for the active profile.", schema()),
            McpToolSpec("browser_list_downloads", "List recent and active downloads managed by Cobalt Download Engine.", schema()),
            McpToolSpec(
                "browser_start_download",
                "Queue a file download through Cobalt's profile proxy & cookie-aware download engine.",
                schema(JSONObject().put("url", prop("string", "File URL to download")), listOf("url"))
            ),
            McpToolSpec("browser_list_sessions", "List saved multi-tab + cookie Session Snapshots.", schema()),
            McpToolSpec("browser_save_session", "Save all active profile tabs and cookies into a named Session Snapshot.", schema(JSONObject().put("name", prop("string", "Snapshot name")))),
            McpToolSpec("browser_restore_session", "Restore a saved Session Snapshot by its sessionId.", schema(JSONObject().put("sessionId", prop("integer", "Session Snapshot ID")), listOf("sessionId"))),

            // --- Profiles, Proxies, Extensions, Memory & Storage (13) ---
            McpToolSpec("browser_list_profiles", "List all browser profiles and their active configurations.", schema()),
            McpToolSpec("browser_switch_profile", "Hot-switch the active browser profile without refreshing open tabs.", schema(JSONObject().put("profileId", prop("integer", "Profile ID")), listOf("profileId"))),
            McpToolSpec(
                "browser_create_profile",
                "Create a new isolated browser profile (or incognito/stealth profile).",
                schema(JSONObject().apply {
                    put("name", prop("string", "Profile display name"))
                    put("isIncognito", prop("boolean", "Stealth/incognito isolation flag"))
                    put("adBlockEnabled", prop("boolean", "Enable tracker/ad blocker"))
                    put("fingerprintProtection", prop("boolean", "Enable canvas/hardware fingerprint shield"))
                }, listOf("name"))
            ),
            McpToolSpec("browser_list_proxies", "List built-in free DoH tunnels and configured HTTP/SOCKS proxies.", schema()),
            McpToolSpec("browser_set_proxy", "Assign a proxyId to the active profile or pass null for direct connection.", schema(JSONObject().put("proxyId", prop("integer", "Proxy ID or null for direct")))),
            McpToolSpec("browser_test_proxy", "Run a live latency & exit-IP check against a configured proxyId.", schema(JSONObject().put("proxyId", prop("integer", "Proxy ID")), listOf("proxyId"))),
            McpToolSpec("browser_list_extensions", "List installed userscripts and ad-block extensions.", schema()),
            McpToolSpec(
                "browser_run_extension",
                "Execute a specific userscript/extension immediately on a tab.",
                schema(JSONObject().apply {
                    put("extensionId", prop("integer", "Extension ID"))
                    put("tabId", tabIdProp)
                }, listOf("extensionId"))
            ),
            McpToolSpec(
                "browser_install_userscript",
                "Install and activate a new Tampermonkey userscript or custom JS/CSS extension.",
                schema(JSONObject().apply {
                    put("name", prop("string", "Extension name"))
                    put("scriptCode", prop("string", "JavaScript or full ==UserScript== block"))
                    put("cssCode", prop("string", "Optional CSS stylesheet"))
                    put("matchPatterns", prop("string", "URL match pattern e.g. *://*/*"))
                }, listOf("scriptCode"))
            ),
            McpToolSpec("browser_memory_status", "Read live process PSS RAM, heap usage, live WebViews, and storage metrics.", schema()),
            McpToolSpec(
                "browser_hibernate_idle",
                "Hibernate idle background tabs to reclaim RAM while preserving state.",
                schema(JSONObject().put("forceAllNonActive", prop("boolean", "Hibernate all non-active tabs")))
            ),
            McpToolSpec("browser_purge_cache", "Purge WebView disk cache and reclaim storage footprint immediately.", schema()),
            McpToolSpec(
                "browser_send_notification",
                "Send an Android notification from Cobalt (useful for long-running AI agent completion alerts).",
                schema(JSONObject().apply {
                    put("title", prop("string", "Notification title"))
                    put("body", prop("string", "Notification message"))
                    put("tabId", tabIdProp)
                }, listOf("title", "body"))
            ),

            // --- Interactive Verification & Human-in-the-Loop Handoff (4) ---
            McpToolSpec(
                "devtools_detect_challenge",
                "Inspect the active or target tab for Cloudflare Turnstile, Cloudflare interstitials, Google reCAPTCHA, hCaptcha, or Arkose widgets; reports iframe state, token presence, and human-handoff guidance.",
                schema(JSONObject().put("tabId", tabIdProp))
            ),
            McpToolSpec(
                "browser_set_compatibility_mode",
                "Toggle clean Compatibility Mode for a tab (disables ad-block/JS prototype overrides and ensures GPU rendering, 3P cookies, and matching system WebView UA so interactive verification widgets load cleanly for human users).",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("enabled", prop("boolean", "true to enable clean compatibility mode, false to restore shields/extensions"))
                    put("reload", prop("boolean", "Recreate clean WebView and reload the tab immediately (default true)"))
                }, listOf("enabled"))
            ),
            McpToolSpec(
                "browser_request_human_verification",
                "Human-in-the-loop handoff: bring the tab to focus, enable Compatibility Mode if needed, alert the human user with an in-app banner + notification to complete the interactive verification, and optionally wait until solved or timeout.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("message", prop("string", "Short prompt shown to the user"))
                    put("enableCompatibilityMode", prop("boolean", "Auto-enable clean Compatibility Mode + reload (default true)"))
                    put("waitForResolution", prop("boolean", "Poll until verification token appears or challenge clears (default false)"))
                    put("timeoutMs", prop("integer", "Max wait time in ms when waitForResolution=true (2000-120000, default 45000)"))
                })
            ),
            McpToolSpec(
                "browser_open_external_browser",
                "Hand off the tab's URL to the device's default standalone browser (e.g., Chrome) when a site requires a full non-WebView browser for human verification.",
                schema(JSONObject().apply {
                    put("tabId", tabIdProp)
                    put("url", prop("string", "Optional URL override (defaults to tab URL)"))
                })
            )
        )
    }
}
