package com.example.engine.mcp

import com.example.engine.McpHostBridge
import org.json.JSONArray
import org.json.JSONObject

object CobaltMcpSecurityPack {
    fun build(host: McpHostBridge): List<McpPackTool> = McpPackBuilder("security_privacy").apply {
        tool("sec_audit_headers", "Fetch a URL and grade HTTP security headers (CSP, HSTS, XFO, XCTO, Referrer, Permissions, COOP/COEP).", reqSchema("url" to mcpProp("string", "Target HTTPS URL"), required = listOf("url"))) { a ->
            val resp = host.httpFetch(a.optString("url"), "HEAD", null, null, 2000)
            val hdrs = resp.optJSONObject("headers") ?: JSONObject()
            val lower = JSONObject()
            hdrs.keys().forEach { k -> lower.put(k.lowercase(), hdrs.optString(k)) }
            val required = listOf("strict-transport-security", "content-security-policy", "x-frame-options", "x-content-type-options", "referrer-policy", "permissions-policy", "cross-origin-opener-policy", "cross-origin-resource-policy")
            val present = JSONObject()
            val missing = JSONArray()
            var score = 0
            required.forEach { h ->
                val v = lower.optString(h)
                if (v.isNotBlank()) { present.put(h, v); score += 12 } else missing.put(h)
            }
            mcpJson(JSONObject().put("url", a.optString("url")).put("status", resp.optInt("code")).put("score", score.coerceAtMost(100)).put("present", present).put("missing", missing))
        }
        tool("sec_parse_csp", "Parse a Content-Security-Policy header string into structured directives.", reqSchema("csp" to mcpProp("string", "CSP header value"), required = listOf("csp"))) { a ->
            val dirs = JSONObject()
            val warnings = JSONArray()
            a.optString("csp").split(";").map { it.trim() }.filter { it.isNotEmpty() }.forEach { d ->
                val parts = d.split(Regex("\\s+"))
                val name = parts.first()
                val vals = parts.drop(1)
                dirs.put(name, JSONArray(vals))
                if (vals.contains("'unsafe-inline'")) warnings.put("$name allows 'unsafe-inline'")
                if (vals.contains("'unsafe-eval'")) warnings.put("$name allows 'unsafe-eval'")
                if (vals.contains("*")) warnings.put("$name allows wildcard *")
            }
            mcpJson(JSONObject().put("directives", dirs).put("warnings", warnings))
        }
        tool("sec_cors_probe", "Send an OPTIONS preflight probe with a test Origin to inspect CORS headers.", reqSchema("url" to mcpProp("string", "API URL"), "origin" to mcpProp("string", "Test origin"), required = listOf("url"))) { a ->
            val hdrs = JSONObject().put("Origin", a.optString("origin", "https://example.com")).put("Access-Control-Request-Method", "GET")
            val resp = host.httpFetch(a.optString("url"), "OPTIONS", hdrs, null, 1000)
            mcpJson(resp)
        }
        tool("sec_doh_lookup", "Perform a DNS-over-HTTPS query (A, AAAA, MX, TXT, CNAME, NS, CAA) via Cloudflare 1.1.1.1.", reqSchema("domain" to mcpProp("string", "Domain name"), "type" to mcpProp("string", "Record type e.g. A, TXT, MX"), required = listOf("domain"))) { a ->
            val d = a.optString("domain")
            val t = a.optString("type", "A").uppercase()
            val resp = host.httpFetch("https://cloudflare-dns.com/dns-query?name=${java.net.URLEncoder.encode(d, "UTF-8")}&type=$t", "GET", JSONObject().put("Accept", "application/dns-json"), null, 8000)
            mcpJson(resp)
        }
        tool("sec_check_dmarc", "Look up _dmarc TXT record for email spoofing protection.", reqSchema("domain" to mcpProp("string", "Domain"), required = listOf("domain"))) { a ->
            val d = "_dmarc.${a.optString("domain")}"
            mcpJson(host.httpFetch("https://cloudflare-dns.com/dns-query?name=$d&type=TXT", "GET", JSONObject().put("Accept", "application/dns-json"), null, 6000))
        }
        tool("sec_check_spf", "Look up SPF TXT records for a domain.", reqSchema("domain" to mcpProp("string", "Domain"), required = listOf("domain"))) { a ->
            mcpJson(host.httpFetch("https://cloudflare-dns.com/dns-query?name=${a.optString("domain")}&type=TXT", "GET", JSONObject().put("Accept", "application/dns-json"), null, 6000))
        }
        tool("sec_check_security_txt", "Fetch /.well-known/security.txt disclosure policy for a domain.", reqSchema("origin" to mcpProp("string", "https://example.com"), required = listOf("origin"))) { a ->
            val base = a.optString("origin").trimEnd('/')
            mcpJson(host.httpFetch("$base/.well-known/security.txt", "GET", null, null, 4000))
        }
        tool("sec_audit_cookies", "Audit cookies on the active tab for Secure, HttpOnly, and domain scope.", tabSchema("url" to mcpProp("string", "Optional URL"))) { a ->
            val cookies = host.getCookiesJson(a.optTabId(), a.optString("url").takeIf { it.isNotBlank() })
            var insecure = 0
            var noHttpOnly = 0
            val issues = JSONArray()
            for (i in 0 until cookies.length()) {
                val c = cookies.optJSONObject(i) ?: continue
                if (!c.optBoolean("secure", false)) { insecure++; issues.put("${c.optString("name")}: missing Secure") }
                if (!c.optBoolean("httpOnly", false)) { noHttpOnly++; issues.put("${c.optString("name")}: missing HttpOnly") }
            }
            mcpJson(JSONObject().put("totalCookies", cookies.length()).put("insecureCount", insecure).put("noHttpOnlyCount", noHttpOnly).put("issues", issues))
        }
        tool("sec_scan_storage_keys", "Scan localStorage and sessionStorage keys for token/secret/jwt/key patterns (values redacted).", tabSchema()) { a ->
            val pat = Regex("(token|secret|password|auth|jwt|api[_-]?key|session|bearer)", RegexOption.IGNORE_CASE)
            val hits = JSONArray()
            listOf("localStorage", "sessionStorage").forEach { st ->
                val arr = host.getStorageJson(a.optTabId(), st)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val k = o.optString("key")
                    if (pat.containsMatchIn(k)) hits.put(JSONObject().put("storage", st).put("key", k).put("valueLength", o.optString("value").length))
                }
            }
            mcpJson(JSONObject().put("sensitiveKeyCount", hits.length()).put("matches", hits))
        }
        tool("sec_ssl_grade", "Inspect active tab TLS certificate presence, issuer, and expiry.", tabSchema()) { a ->
            val ssl = host.inspectSslJson(a.optTabId())
            mcpJson(ssl)
        }
        domTool(host, "sec_mixed_content_scan", "Detect http:// resources loaded inside an https:// page.", tabSchema()) {
            "(function(){var isHttps=location.protocol==='https:';var bad=[];if(isHttps){document.querySelectorAll('img[src],script[src],link[href],iframe[src],video[src],audio[src]').forEach(function(e){var u=e.getAttribute('src')||e.getAttribute('href')||'';if(u.indexOf('http://')===0)bad.push({tag:e.tagName.toLowerCase(),url:u.slice(0,140)});});}return JSON.stringify({isHttps:isHttps,mixedCount:bad.length,items:bad.slice(0,50)});})()"
        }
        domTool(host, "sec_third_party_scripts", "List external script origins loaded by the page.", tabSchema()) {
            "(function(){var h=location.hostname,map={};document.querySelectorAll('script[src]').forEach(function(s){try{var u=new URL(s.src);if(u.hostname!==h)map[u.hostname]=(map[u.hostname]||0)+1;}catch(e){}});return JSON.stringify({thirdPartyDomains:Object.keys(map).length,domains:map});})()"
        }
        domTool(host, "sec_inline_scripts_count", "Count inline vs external <script> tags and total inline bytes.", tabSchema()) {
            "(function(){var inl=0,ext=0,bytes=0;document.querySelectorAll('script').forEach(function(s){if(s.src)ext++;else{inl++;bytes+=(s.textContent||'').length;}});return JSON.stringify({inlineCount:inl,externalCount:ext,inlineBytes:bytes});})()"
        }
        domTool(host, "sec_sri_audit", "Find external scripts/stylesheets missing Subresource Integrity (integrity=).", tabSchema()) {
            "(function(){var h=location.hostname,miss=[];document.querySelectorAll('script[src],link[rel=\"stylesheet\"][href]').forEach(function(e){var u=e.src||e.href||'';try{if(new URL(u).hostname!==h&&!e.getAttribute('integrity'))miss.push({tag:e.tagName.toLowerCase(),url:u.slice(0,120)});}catch(x){}});return JSON.stringify({missingSriCount:miss.length,items:miss.slice(0,40)});})()"
        }
        domTool(host, "sec_tabnabbing_audit", "Find target=_blank links missing rel='noopener' or 'noreferrer'.", tabSchema()) {
            "(function(){var bad=Array.from(document.querySelectorAll('a[target=\"_blank\"]')).filter(function(a){var r=(a.rel||'').toLowerCase();return r.indexOf('noopener')===-1&&r.indexOf('noreferrer')===-1;}).slice(0,40).map(function(a){return {href:a.href,text:(a.innerText||'').trim().slice(0,40)};});return JSON.stringify({vulnerableCount:bad.length,links:bad});})()"
        }
        domTool(host, "sec_iframe_sandbox_audit", "List iframes without a sandbox attribute.", tabSchema()) {
            "JSON.stringify(Array.from(document.querySelectorAll('iframe')).filter(function(f){return !f.hasAttribute('sandbox');}).map(function(f){return {src:f.src||'',name:f.name||''};}))"
        }
        domTool(host, "sec_insecure_forms", "Find HTML forms submitting to http:// instead of https://.", tabSchema()) {
            "(function(){var bad=Array.from(document.querySelectorAll('form')).filter(function(f){var act=f.action||location.href;return act.indexOf('http://')===0;}).map(function(f){return {action:f.action,hasPassword:!!f.querySelector('input[type=\"password\"]')};});return JSON.stringify({insecureForms:bad.length,forms:bad});})()"
        }
        domTool(host, "sec_password_fields", "Inspect password inputs for HTTPS context and autocomplete settings.", tabSchema()) {
            "JSON.stringify(Array.from(document.querySelectorAll('input[type=\"password\"]')).map(function(p){return {name:p.name||'',autocomplete:p.autocomplete||'',isHttps:location.protocol==='https:'};}))"
        }
        domTool(host, "sec_open_redirect_scan", "Scan hyperlinks for query params commonly abused as open redirects.", tabSchema()) {
            "(function(){var pat=/[?&](redirect|next|url|return|goto|continue|dest)=https?%3A/i;var hits=Array.from(document.querySelectorAll('a[href]')).filter(function(a){return pat.test(a.href);}).slice(0,30).map(function(a){return a.href;});return JSON.stringify({count:hits.length,links:hits});})()"
        }
        domTool(host, "sec_tracker_detect", "Detect well-known analytics and ad tracker scripts present on the page.", tabSchema()) {
            "(function(){var sigs=['google-analytics','googletagmanager','fbevents','hotjar','mixpanel','segment','amplitude','doubleclick','criteo','taboola','outbrain','clarity.ms','tiktok'];var srcs=Array.from(document.querySelectorAll('script[src],img[src]')).map(function(e){return (e.src||'').toLowerCase();});var found=sigs.filter(function(k){return srcs.some(function(s){return s.indexOf(k)!==-1;});});return JSON.stringify({count:found.length,trackers:found});})()"
        }
        domTool(host, "sec_secret_pattern_scan", "Scan rendered page text for accidentally exposed API key prefixes (AWS, GitHub, Slack, Stripe).", tabSchema()) {
            "(function(){var t=(document.body&&document.body.innerText)||'';var pats={aws:/AKIA[0-9A-Z]{16}/g,github:/ghp_[A-Za-z0-9]{36}/g,slack:/xox[baprs]-[0-9A-Za-z-]{10,}/g,stripe:/sk_live_[0-9A-Za-z]{24,}/g,jwt:/eyJ[A-Za-z0-9_-]{10,}\\.eyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}/g};var res={};Object.keys(pats).forEach(function(k){var m=t.match(pats[k]);if(m)res[k]=m.length;});return JSON.stringify({hits:res});})()"
        }
        domTool(host, "sec_webrtc_status", "Check whether RTCPeerConnection is available or blocked by Cobalt guard.", tabSchema()) {
            "(function(){var st='available';try{if(!window.RTCPeerConnection)st='absent';else new RTCPeerConnection();}catch(e){st='blocked:'+e.message;}return JSON.stringify({status:st});})()"
        }
        domTool(host, "sec_service_workers", "List registered Service Workers for the current origin.", tabSchema()) {
            "navigator.serviceWorker ? JSON.stringify({supported:true,hasController:!!navigator.serviceWorker.controller,scriptURL:navigator.serviceWorker.controller?navigator.serviceWorker.controller.scriptURL:''}) : JSON.stringify({supported:false})"
        }
        domTool(host, "sec_indexeddb_list", "Check IndexedDB availability and enumerate database names if supported.", tabSchema()) {
            "JSON.stringify({supported:!!window.indexedDB,canList:!!(window.indexedDB&&window.indexedDB.databases)})"
        }
        domTool(host, "sec_cache_storage_info", "Check CacheStorage API availability.", tabSchema()) {
            "JSON.stringify({supported:!!window.caches,secureContext:!!window.isSecureContext})"
        }
        domTool(host, "sec_secure_context", "Inspect window.isSecureContext, origin, crossOriginIsolated, and cookieEnabled.", tabSchema()) {
            "JSON.stringify({isSecureContext:!!window.isSecureContext,crossOriginIsolated:!!window.crossOriginIsolated,origin:location.origin,cookieEnabled:navigator.cookieEnabled,doNotTrack:navigator.doNotTrack})"
        }
        domTool(host, "sec_deprecated_tags", "Detect deprecated HTML tags (font, center, marquee, blink, frame, applet).", tabSchema()) {
            "(function(){var tags=['font','center','marquee','blink','frame','frameset','applet','big'];var found={};tags.forEach(function(t){var n=document.querySelectorAll(t).length;if(n>0)found[t]=n;});return JSON.stringify({found:found});})()"
        }
        domTool(host, "sec_window_name_check", "Inspect window.name length (used in legacy cross-origin data leaks).", tabSchema()) {
            "JSON.stringify({length:(window.name||'').length,nonEmpty:!!(window.name&&window.name.length>0)})"
        }
        domTool(host, "sec_referrer_meta", "Inspect meta referrer policy tag.", tabSchema()) {
            "(function(){var m=document.querySelector('meta[name=\"referrer\"]');return JSON.stringify({present:!!m,content:m?m.content:''});})()"
        }
        domTool(host, "sec_external_stylesheets", "List external stylesheet domains.", tabSchema()) {
            "(function(){var h=location.hostname,d={};document.querySelectorAll('link[rel=\"stylesheet\"][href]').forEach(function(l){try{var u=new URL(l.href);if(u.hostname!==h)d[u.hostname]=(d[u.hostname]||0)+1;}catch(e){}});return JSON.stringify(d);})()"
        }
        domTool(host, "sec_window_globals_diff", "List non-empty window global keys matching common SDKs (gtag, fbq, turnstile, grecaptcha).", tabSchema()) {
            "(function(){var keys=['gtag','dataLayer','fbq','_paq','hj','mixpanel','amplitude','Sentry','turnstile','grecaptcha','hcaptcha','__NEXT_DATA__','__NUXT__','React','Vue','angular'];var found={};keys.forEach(function(k){if(typeof window[k]!=='undefined')found[k]=typeof window[k];});return JSON.stringify(found);})()"
        }
        domTool(host, "sec_inline_event_handlers", "Count elements using inline on* event handlers (onclick, onerror, onload).", tabSchema()) {
            "(function(){var c=0;document.querySelectorAll('*').forEach(function(e){Array.from(e.attributes).forEach(function(a){if(a.name.indexOf('on')===0)c++;});});return JSON.stringify({inlineHandlerCount:c});})()"
        }
        domTool(host, "sec_object_embed_scan", "Detect legacy <object>, <embed>, or <applet> elements.", tabSchema()) {
            "JSON.stringify({objects:document.querySelectorAll('object').length,embeds:document.querySelectorAll('embed').length,applets:document.querySelectorAll('applet').length})"
        }
        domTool(host, "sec_crypto_subtle_check", "Check Web Crypto API and SubtleCrypto availability.", tabSchema()) {
            "JSON.stringify({crypto:!!window.crypto,subtle:!!(window.crypto&&window.crypto.subtle),randomUUID:!!(window.crypto&&window.crypto.randomUUID)})"
        }
        domTool(host, "sec_document_cookie_check", "Count cookies readable from JS document.cookie (non-HttpOnly).", tabSchema()) {
            "(function(){var c=document.cookie?document.cookie.split(';').map(function(x){return x.trim().split('=')[0];}).filter(Boolean):[];return JSON.stringify({readableCount:c.length,names:c});})()"
        }
        domTool(host, "sec_clipboard_permission_info", "Check Clipboard & Permissions API support on the page.", tabSchema()) {
            "JSON.stringify({clipboardApi:!!navigator.clipboard,permissionsApi:!!navigator.permissions,credentialsApi:!!navigator.credentials,webdriver:!!navigator.webdriver})"
        }
    }.build()
}
