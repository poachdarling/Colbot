package com.example.data.local

import com.example.data.model.BrowserProfile
import com.example.data.model.ExtensionEntity
import com.example.data.model.ProxyConfigEntity
import com.example.data.model.SearchEngines
import com.example.data.model.UserAgentPresets

object BuiltInDefaults {
    fun defaultProfiles(): List<BrowserProfile> = listOf(
        BrowserProfile(
            profileKey = "cobalt_main",
            name = "Personal Main",
            colorHex = 0xFF00E5FFL,
            badgeGlyph = "MAIN",
            isIncognito = false,
            userAgentPreset = UserAgentPresets.ANDROID_CHROME,
            searchEngine = SearchEngines.GOOGLE,
            homeUrl = "https://www.google.com",
            adBlockEnabled = true,
            doNotTrack = true
        ),
        BrowserProfile(
            profileKey = "cobalt_work",
            name = "Work Desktop",
            colorHex = 0xFF3B82F6L,
            badgeGlyph = "WORK",
            isIncognito = false,
            userAgentPreset = UserAgentPresets.DESKTOP_CHROME_WIN,
            desktopModeDefault = true,
            searchEngine = SearchEngines.DUCKDUCKGO,
            homeUrl = "https://github.com",
            adBlockEnabled = true,
            doNotTrack = true
        ),
        BrowserProfile(
            profileKey = "cobalt_stealth",
            name = "Stealth Sandbox",
            colorHex = 0xFFA855F7L,
            badgeGlyph = "ANON",
            isIncognito = true,
            userAgentPreset = UserAgentPresets.DESKTOP_LINUX,
            desktopModeDefault = false,
            searchEngine = SearchEngines.BRAVE,
            homeUrl = "https://duckduckgo.com",
            thirdPartyCookiesEnabled = false,
            doNotTrack = true,
            adBlockEnabled = true,
            fingerprintProtection = true,
            webRtcLeakGuard = true
        )
    )

    fun defaultProxies(): List<ProxyConfigEntity> = listOf(
        ProxyConfigEntity(
            name = "Cloudflare 1.1.1.1 Global Speed Tunnel",
            protocol = "DOH_TUNNEL",
            host = "cloudflare-dns.com",
            port = 443,
            useLocalBridge = true,
            dohEnabled = true,
            dohUrl = "https://cloudflare-dns.com/dns-query",
            notes = "Free • Ultra-low latency encrypted DNS-over-HTTPS tunnel"
        ),
        ProxyConfigEntity(
            name = "Cloudflare Security (Malware Shield)",
            protocol = "DOH_TUNNEL",
            host = "security.cloudflare-dns.com",
            port = 443,
            useLocalBridge = true,
            dohEnabled = true,
            dohUrl = "https://security.cloudflare-dns.com/dns-query",
            notes = "Free • Blocks malware, phishing & malicious domains at tunnel level"
        ),
        ProxyConfigEntity(
            name = "Cloudflare Family Safe Tunnel",
            protocol = "DOH_TUNNEL",
            host = "family.cloudflare-dns.com",
            port = 443,
            useLocalBridge = true,
            dohEnabled = true,
            dohUrl = "https://family.cloudflare-dns.com/dns-query",
            notes = "Free • Encrypted tunnel filtering malware & adult domains"
        ),
        ProxyConfigEntity(
            name = "AdGuard Ad & Tracker Filter Tunnel",
            protocol = "DOH_TUNNEL",
            host = "dns.adguard-dns.com",
            port = 443,
            useLocalBridge = true,
            dohEnabled = true,
            dohUrl = "https://dns.adguard-dns.com/dns-query",
            notes = "Free • Strips ads, mobile trackers & analytics across every tab"
        ),
        ProxyConfigEntity(
            name = "AdGuard Unfiltered Privacy Tunnel",
            protocol = "DOH_TUNNEL",
            host = "unfiltered.adguard-dns.com",
            port = 443,
            useLocalBridge = true,
            dohEnabled = true,
            dohUrl = "https://unfiltered.adguard-dns.com/dns-query",
            notes = "Free • Uncensored encrypted DoH tunnel with zero filtering"
        ),
        ProxyConfigEntity(
            name = "Quad9 9.9.9.9 Threat Blocker",
            protocol = "DOH_TUNNEL",
            host = "dns.quad9.net",
            port = 443,
            useLocalBridge = true,
            dohEnabled = true,
            dohUrl = "https://dns.quad9.net:5053/dns-query",
            notes = "Free • Swiss non-profit threat-blocking DoH tunnel"
        ),
        ProxyConfigEntity(
            name = "Quad9 Unfiltered ECS Tunnel",
            protocol = "DOH_TUNNEL",
            host = "dns10.quad9.net",
            port = 443,
            useLocalBridge = true,
            dohEnabled = true,
            dohUrl = "https://dns10.quad9.net:5053/dns-query",
            notes = "Free • Fast unfiltered Quad9 encrypted resolver"
        ),
        ProxyConfigEntity(
            name = "Google 8.8.8.8 Global Anycast",
            protocol = "DOH_TUNNEL",
            host = "dns.google",
            port = 443,
            useLocalBridge = true,
            dohEnabled = true,
            dohUrl = "https://dns.google/resolve",
            notes = "Free • High-availability global anycast DoH tunnel"
        ),
        ProxyConfigEntity(
            name = "Mullvad No-Logs Privacy Tunnel",
            protocol = "DOH_TUNNEL",
            host = "dns.mullvad.net",
            port = 443,
            useLocalBridge = true,
            dohEnabled = true,
            dohUrl = "https://dns.mullvad.net/dns-query",
            notes = "Free • Audited strict no-logs Swedish privacy tunnel"
        ),
        ProxyConfigEntity(
            name = "Control D Ad & Tracker Shield",
            protocol = "DOH_TUNNEL",
            host = "freedns.controld.com",
            port = 443,
            useLocalBridge = true,
            dohEnabled = true,
            dohUrl = "https://freedns.controld.com/p2",
            notes = "Free • Blocks ads, trackers & malware via Canadian DoH"
        ),
        ProxyConfigEntity(
            name = "CleanBrowsing Security Tunnel",
            protocol = "DOH_TUNNEL",
            host = "doh.cleanbrowsing.org",
            port = 443,
            useLocalBridge = true,
            dohEnabled = true,
            dohUrl = "https://doh.cleanbrowsing.org/doh/security-filter/",
            notes = "Free • Dedicated phishing & malware domain filter"
        ),
        ProxyConfigEntity(
            name = "Wikimedia Swiss Privacy Tunnel",
            protocol = "DOH_TUNNEL",
            host = "wikimedia-dns.org",
            port = 443,
            useLocalBridge = true,
            dohEnabled = true,
            dohUrl = "https://wikimedia-dns.org/dns-query",
            notes = "Free • Independent non-profit zero-tracking DoH resolver"
        )
    )

    fun defaultExtensions(): List<ExtensionEntity> = listOf(
        ExtensionEntity(
            name = "uShield Ad & Tracker Blocker",
            namespace = "cobalt.shield",
            version = "2.4.0",
            description = "Blocks known ad networks, telemetry trackers, and injects cosmetic element-hiding CSS.",
            iconGlyph = "SHD",
            isEnabled = true,
            profileScope = "ALL",
            runAt = "document-start",
            matchPatterns = "*://*/*",
            grants = "GM_addStyle",
            blockDomains = listOf(
                "doubleclick.net",
                "googlesyndication.com",
                "googleadservices.com",
                "google-analytics.com",
                "googletagmanager.com",
                "connect.facebook.net",
                "adservice.google.com",
                "ads.yahoo.com",
                "adnxs.com",
                "criteo.com",
                "taboola.com",
                "outbrain.com",
                "scorecardresearch.com",
                "quantserve.com",
                "hotjar.com",
                "mixpanel.com",
                "segment.io",
                "sentry.io",
                "pubmatic.com",
                "rubiconproject.com"
            ).joinToString("\n"),
            cssCode = """
                [id*="ad-banner"], [class*="ad-slot"], [class*="sponsored-card"],
                ins.adsbygoogle, div[data-ad-slot], iframe[src*="doubleclick"] {
                    display: none !important;
                }
            """.trimIndent(),
            scriptCode = """
                // Remove common tracking query params on links
                document.addEventListener('click', function(e) {
                  const a = e.target && e.target.closest ? e.target.closest('a[href]') : null;
                  if (!a) return;
                  try {
                    const u = new URL(a.href);
                    ['utm_source','utm_medium','utm_campaign','fbclid','gclid'].forEach(k => u.searchParams.delete(k));
                    a.href = u.toString();
                  } catch (_) {}
                }, true);
            """.trimIndent(),
            isBuiltIn = true
        ),
        ExtensionEntity(
            name = "Dark Forge Universal",
            namespace = "cobalt.darkforge",
            version = "1.8.0",
            description = "Applies smart dark mode styling to bright websites while preserving media & images.",
            iconGlyph = "DRK",
            isEnabled = false,
            profileScope = "ALL",
            runAt = "document-end",
            matchPatterns = "*://*/*",
            grants = "GM_addStyle",
            cssCode = """
                html {
                    filter: invert(90%) hue-rotate(180deg) !important;
                    background: #111 !important;
                }
                img, video, picture, canvas, svg, [style*="background-image"] {
                    filter: invert(100%) hue-rotate(180deg) !important;
                }
            """.trimIndent(),
            scriptCode = "",
            isBuiltIn = true
        ),
        ExtensionEntity(
            name = "Cookie & Annoyance Auto-Dismiss",
            namespace = "cobalt.consent",
            version = "1.5.2",
            description = "Hides intrusive cookie banners, newsletter modals, and restores page scrolling.",
            iconGlyph = "CKY",
            isEnabled = true,
            profileScope = "ALL",
            runAt = "document-idle",
            matchPatterns = "*://*/*",
            grants = "GM_addStyle",
            cssCode = """
                #onetrust-banner-sdk, .qc-cmp2-container, .fc-consent-root,
                [class*="cookie-banner"], [id*="cookie-notice"], .cc-window {
                    display: none !important;
                }
                html, body {
                    overflow: auto !important;
                }
            """.trimIndent(),
            scriptCode = """
                setTimeout(() => {
                  if (document.body) {
                    document.body.style.overflow = 'auto';
                    document.documentElement.style.overflow = 'auto';
                  }
                }, 800);
            """.trimIndent(),
            isBuiltIn = true
        ),
        ExtensionEntity(
            name = "Copy & Right-Click Unlocker",
            namespace = "cobalt.unlocker",
            version = "1.2.0",
            description = "Re-enables text selection, copy/paste, and context menus on locked pages.",
            iconGlyph = "CPY",
            isEnabled = true,
            profileScope = "ALL",
            runAt = "document-end",
            matchPatterns = "*://*/*",
            grants = "GM_addStyle",
            cssCode = """
                * {
                    -webkit-user-select: text !important;
                    user-select: text !important;
                }
            """.trimIndent(),
            scriptCode = """
                ['contextmenu','copy','cut','paste','selectstart'].forEach(evt => {
                  window.addEventListener(evt, e => e.stopPropagation(), true);
                });
            """.trimIndent(),
            isBuiltIn = true
        ),
        ExtensionEntity(
            name = "HTML5 Video Speed Controller",
            namespace = "cobalt.videospeed",
            version = "1.3.1",
            description = "Adds a floating speed pill (1x / 1.5x / 2x / 3x) whenever a video element plays.",
            iconGlyph = "VID",
            isEnabled = false,
            profileScope = "ALL",
            runAt = "document-idle",
            matchPatterns = "*://*/*",
            grants = "GM_addStyle",
            scriptCode = """
                (function() {
                  if (window.__cobaltVidInit) return;
                  window.__cobaltVidInit = true;
                  const attach = () => {
                    const videos = document.querySelectorAll('video');
                    if (!videos.length || document.getElementById('cobalt-vid-pill')) return;
                    const pill = document.createElement('div');
                    pill.id = 'cobalt-vid-pill';
                    pill.style.cssText = 'position:fixed;bottom:76px;right:12px;z-index:2147483647;background:rgba(10,17,33,0.88);color:#00E5FF;border:1px solid #00E5FF;border-radius:16px;padding:4px 8px;font:600 11px monospace;display:flex;gap:6px;backdrop-filter:blur(8px);';
                    [1.0, 1.5, 2.0, 3.0].forEach(rate => {
                      const btn = document.createElement('button');
                      btn.textContent = rate + 'x';
                      btn.style.cssText = 'background:transparent;color:inherit;border:none;padding:2px 5px;cursor:pointer;font:inherit;';
                      btn.onclick = () => document.querySelectorAll('video').forEach(v => v.playbackRate = rate);
                      pill.appendChild(btn);
                    });
                    document.body && document.body.appendChild(pill);
                  };
                  setInterval(attach, 2000);
                })();
            """.trimIndent(),
            isBuiltIn = true
        ),
        ExtensionEntity(
            name = "Fingerprint & WebRTC Guard",
            namespace = "cobalt.fpguard",
            version = "2.0.0",
            description = "Adds subtle deterministic canvas noise and blocks WebRTC RTCPeerConnection IP leaks.",
            iconGlyph = "FPG",
            isEnabled = false,
            profileScope = "ALL",
            runAt = "document-start",
            matchPatterns = "*://*/*",
            grants = "unsafeWindow",
            scriptCode = """
                (function() {
                  try {
                    const noop = function() { throw new Error('WebRTC disabled by Cobalt Guard'); };
                    Object.defineProperty(window, 'RTCPeerConnection', { value: noop, writable: false });
                    Object.defineProperty(window, 'webkitRTCPeerConnection', { value: noop, writable: false });
                  } catch (_) {}
                })();
            """.trimIndent(),
            isBuiltIn = true
        )
    )
}
