package com.example.engine.mcp

import com.example.engine.McpHostBridge
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

object CobaltMcpAutomationPack {
    fun build(host: McpHostBridge): List<McpPackTool> = McpPackBuilder("automation_qa").apply {
        domTool(host, "qa_assert_text_present", "Assert that specified text appears anywhere in visible page body.", tabSchema("text" to mcpProp("string", "Expected substring"), "caseSensitive" to mcpProp("boolean", "Case sensitive"), required = listOf("text"))) { a ->
            val q = a.optString("text")
            val cs = a.optBoolean("caseSensitive", false)
            "(function(){const body=document.body?document.body.innerText:'';const ok=$cs?body.includes(${jsQ(q)}):body.toLowerCase().includes(${jsQ(q.lowercase())});return JSON.stringify({pass:ok,assertion:'text_present',expected:${jsQ(q)}});})()"
        }
        domTool(host, "qa_assert_text_absent", "Assert that specified text does NOT appear in visible page body.", tabSchema("text" to mcpProp("string", "Forbidden substring"), required = listOf("text"))) { a ->
            val q = a.optString("text")
            "(function(){const body=(document.body?document.body.innerText:'').toLowerCase();const ok=!body.includes(${jsQ(q.lowercase())});return JSON.stringify({pass:ok,assertion:'text_absent',forbidden:${jsQ(q)}});})()"
        }
        domTool(host, "qa_assert_selector_exists", "Assert that at least one element matches the CSS selector.", tabSchema("selector" to mcpProp("string", "CSS selector"), required = listOf("selector"))) { a ->
            val sel = a.optString("selector")
            "(function(){const n=document.querySelectorAll(${jsQ(sel)}).length;return JSON.stringify({pass:n>0,count:n,selector:${jsQ(sel)}});})()"
        }
        domTool(host, "qa_assert_selector_absent", "Assert that no element matches the CSS selector.", tabSchema("selector" to mcpProp("string", "CSS selector"), required = listOf("selector"))) { a ->
            val sel = a.optString("selector")
            "(function(){const n=document.querySelectorAll(${jsQ(sel)}).length;return JSON.stringify({pass:n===0,count:n,selector:${jsQ(sel)}});})()"
        }
        domTool(host, "qa_assert_selector_visible", "Assert that the first matching element is visibly rendered.", tabSchema("selector" to mcpProp("string", "CSS selector"), required = listOf("selector"))) { a ->
            val sel = a.optString("selector")
            "(function(){const el=document.querySelector(${jsQ(sel)});if(!el)return JSON.stringify({pass:false,reason:'not_found'});const cs=getComputedStyle(el);const r=el.getBoundingClientRect();const vis=cs.display!=='none'&&cs.visibility!=='hidden'&&parseFloat(cs.opacity)!==0&&r.width>0&&r.height>0;return JSON.stringify({pass:vis,width:Math.round(r.width),height:Math.round(r.height)});})()"
        }
        domTool(host, "qa_assert_selector_hidden", "Assert that the element is absent or hidden from layout.", tabSchema("selector" to mcpProp("string", "CSS selector"), required = listOf("selector"))) { a ->
            val sel = a.optString("selector")
            "(function(){const el=document.querySelector(${jsQ(sel)});if(!el)return JSON.stringify({pass:true,reason:'not_found'});const cs=getComputedStyle(el);const r=el.getBoundingClientRect();const hid=cs.display==='none'||cs.visibility==='hidden'||parseFloat(cs.opacity)===0||r.width===0||r.height===0;return JSON.stringify({pass:hid});})()"
        }
        domTool(host, "qa_assert_selector_count", "Assert exact or minimum element count for a CSS selector.", tabSchema("selector" to mcpProp("string", "CSS selector"), "expected" to mcpProp("integer", "Expected count"), "mode" to mcpProp("string", "eq|gte|lte (default eq)"), required = listOf("selector", "expected"))) { a ->
            val sel = a.optString("selector")
            val exp = a.optInt("expected")
            val mode = a.optString("mode", "eq")
            "(function(){const n=document.querySelectorAll(${jsQ(sel)}).length;const pass=${jsQ(mode)}==='gte'?n>=$exp:(${jsQ(mode)}==='lte'?n<=$exp:n===$exp);return JSON.stringify({pass,actual:n,expected:$exp,mode:${jsQ(mode)}});})()"
        }
        domTool(host, "qa_assert_url_contains", "Assert current page URL contains a substring.", tabSchema("substring" to mcpProp("string", "Expected URL substring"), required = listOf("substring"))) { a ->
            val sub = a.optString("substring")
            "(function(){return JSON.stringify({pass:location.href.includes(${jsQ(sub)}),url:location.href,expected:${jsQ(sub)}});})()"
        }
        domTool(host, "qa_assert_url_equals", "Assert current page URL matches exactly.", tabSchema("url" to mcpProp("string", "Expected exact URL"), required = listOf("url"))) { a ->
            val u = a.optString("url")
            "(function(){return JSON.stringify({pass:location.href===${jsQ(u)},actual:location.href,expected:${jsQ(u)}});})()"
        }
        domTool(host, "qa_assert_title_contains", "Assert document.title contains a substring.", tabSchema("substring" to mcpProp("string", "Expected title text"), required = listOf("substring"))) { a ->
            val sub = a.optString("substring")
            "(function(){return JSON.stringify({pass:document.title.toLowerCase().includes(${jsQ(sub.lowercase())}),title:document.title});})()"
        }
        domTool(host, "qa_assert_attr_equals", "Assert an element attribute equals an expected value.", tabSchema("selector" to mcpProp("string", "CSS selector"), "attribute" to mcpProp("string", "Attribute name"), "expected" to mcpProp("string", "Expected value"), required = listOf("selector", "attribute", "expected"))) { a ->
            val sel = a.optString("selector")
            val attr = a.optString("attribute")
            val exp = a.optString("expected")
            "(function(){const el=document.querySelector(${jsQ(sel)});if(!el)return JSON.stringify({pass:false,reason:'not_found'});const actual=el.getAttribute(${jsQ(attr)});return JSON.stringify({pass:actual===${jsQ(exp)},actual,expected:${jsQ(exp)}});})()"
        }
        domTool(host, "qa_assert_js_truthy", "Evaluate a JavaScript expression and assert its result is truthy.", tabSchema("expression" to mcpProp("string", "JS expression"), required = listOf("expression"))) { a ->
            val expr = a.optString("expression")
            "(function(){try{const v=($expr);return JSON.stringify({pass:Boolean(v),value:v});}catch(e){return JSON.stringify({pass:false,error:e.message});}})()"
        }
        tool("qa_assert_http_status", "Assert that an HTTP endpoint returns the expected status code.", reqSchema("url" to mcpProp("string", "Target URL"), "expectedStatus" to mcpProp("integer", "Expected HTTP code (default 200)"), required = listOf("url"))) { a ->
            val url = a.optString("url")
            val exp = a.optInt("expectedStatus", 200)
            val res = host.httpFetch(url, "GET", null, null, 512)
            val code = res.optInt("statusCode", res.optInt("status", -1))
            mcpJson(JSONObject().put("pass", code == exp).put("actualStatus", code).put("expectedStatus", exp).put("url", url))
        }
        tool("qa_wait_for_text", "Poll until text appears in the active page or timeout expires.", tabSchema("text" to mcpProp("string", "Substring to wait for"), "timeoutMs" to mcpProp("integer", "Max wait ms (default 8000)"), required = listOf("text"))) { a ->
            val text = a.optString("text").lowercase()
            val timeout = a.optLong("timeoutMs", 8_000L).coerceIn(200L, 30_000L)
            val start = System.currentTimeMillis()
            var found = false
            while (System.currentTimeMillis() - start < timeout) {
                val res = host.evalUnquoted(a.optTabId(), "(document.body?document.body.innerText:'').toLowerCase().includes(${jsQ(text)})")
                if (res == "true") { found = true; break }
                delay(250)
            }
            mcpJson(JSONObject().put("found", found).put("text", text).put("elapsedMs", System.currentTimeMillis() - start))
        }
        tool("qa_wait_for_url_change", "Wait until the tab URL differs from an initial URL.", tabSchema("initialUrl" to mcpProp("string", "URL before action"), "timeoutMs" to mcpProp("integer", "Max wait ms (default 8000)"))) { a ->
            val tabId = a.optTabId()
            val initial = a.optString("initialUrl").ifBlank { host.evalUnquoted(tabId, "location.href") }
            val timeout = a.optLong("timeoutMs", 8_000L).coerceIn(200L, 30_000L)
            val start = System.currentTimeMillis()
            var current = initial
            while (System.currentTimeMillis() - start < timeout) {
                current = host.evalUnquoted(tabId, "location.href")
                if (current != initial && current.isNotBlank()) break
                delay(250)
            }
            mcpJson(JSONObject().put("changed", current != initial).put("initialUrl", initial).put("currentUrl", current).put("elapsedMs", System.currentTimeMillis() - start))
        }
        tool("qa_wait_for_selector_gone", "Wait until a CSS selector (e.g. loading spinner) disappears.", tabSchema("selector" to mcpProp("string", "CSS selector"), "timeoutMs" to mcpProp("integer", "Max wait ms (default 8000)"), required = listOf("selector"))) { a ->
            val sel = a.optString("selector")
            val timeout = a.optLong("timeoutMs", 8_000L).coerceIn(200L, 30_000L)
            val start = System.currentTimeMillis()
            var gone = false
            while (System.currentTimeMillis() - start < timeout) {
                val res = host.evalUnquoted(a.optTabId(), "document.querySelectorAll(${jsQ(sel)}).length===0")
                if (res == "true") { gone = true; break }
                delay(250)
            }
            mcpJson(JSONObject().put("gone", gone).put("selector", sel).put("elapsedMs", System.currentTimeMillis() - start))
        }
        tool("qa_batch_eval_js", "Execute multiple JavaScript expressions in sequence and return all results.", tabSchema("scripts" to mcpProp("array", "List of JS expressions"), required = listOf("scripts"))) { a ->
            val arr = a.optJSONArray("scripts") ?: JSONArray()
            val out = JSONArray()
            for (i in 0 until arr.length().coerceAtMost(20)) {
                val code = arr.optString(i)
                val res = host.evalUnquoted(a.optTabId(), code)
                out.put(JSONObject().put("index", i).put("result", res.take(2000)))
            }
            mcpJson(JSONObject().put("count", out.length()).put("results", out))
        }
        domTool(host, "qa_scroll_to_percent", "Scroll the page vertically to a percentage (0-100).", tabSchema("percent" to mcpProp("integer", "0 to 100"), required = listOf("percent"))) { a ->
            val p = a.optInt("percent", 0).coerceIn(0, 100)
            "(function(){const h=Math.max(0,document.documentElement.scrollHeight-window.innerHeight);const y=Math.round(h*($p/100));window.scrollTo(0,y);return JSON.stringify({percent:$p,scrollY:y,maxScroll:h});})()"
        }
        domTool(host, "qa_dismiss_cookie_banners", "Attempt to click standard accept/reject/close controls inside cookie consent banners.") {
            "(function(){let clicked=[];document.querySelectorAll('button,a[role=\"button\"]').forEach(b=>{const t=(b.innerText||'').trim().toLowerCase();const inBanner=b.closest('[id*=\"cookie\" i],[class*=\"cookie\" i],[id*=\"consent\" i],[class*=\"consent\" i]');if(inBanner&&['accept all','accept','agree','allow all','reject all','got it','i agree'].includes(t)){b.click();clicked.push(t);}});return JSON.stringify({clickedCount:clicked.length,clicked});})()"
        }
        domTool(host, "qa_remove_fixed_overlays", "Remove fixed/sticky modal overlays and restore body scrolling.") {
            "(function(){let removed=0;document.querySelectorAll('*').forEach(el=>{const cs=getComputedStyle(el);const r=el.getBoundingClientRect();if(cs.position==='fixed'&&parseInt(cs.zIndex||'0',10)>100&&r.width>window.innerWidth*0.4&&r.height>window.innerHeight*0.25){el.remove();removed++;}});document.body.style.overflow='auto';document.documentElement.style.overflow='auto';return JSON.stringify({removed});})()"
        }
        domTool(host, "qa_highlight_broken_images", "Draw a bright red dashed outline around any broken <img> elements.") {
            "(function(){let n=0;document.querySelectorAll('img').forEach(i=>{if(!i.complete||i.naturalWidth===0){i.style.outline='3px dashed #ff3b30';n++;}});return JSON.stringify({highlighted:n});})()"
        }
        domTool(host, "qa_highlight_large_dom_nodes", "Outline DOM containers with more than N direct children.", tabSchema("threshold" to mcpProp("integer", "Child threshold (default 40)"))) { a ->
            val t = a.optInt("threshold", 40).coerceAtLeast(5)
            "(function(){let n=0;document.querySelectorAll('*').forEach(el=>{if(el.children.length>=$t){el.style.outline='2px solid #ff9500';n++;}});return JSON.stringify({highlighted:n,threshold:$t});})()"
        }
        domTool(host, "qa_highlight_forms", "Outline all <form> elements for quick visual inspection.") {
            "(function(){let n=0;document.querySelectorAll('form').forEach(f=>{f.style.outline='2px solid #0a84ff';n++;});return JSON.stringify({highlighted:n});})()"
        }
        domTool(host, "qa_highlight_headings", "Outline h1-h6 headings with color-coded borders.") {
            "(function(){const c={H1:'#ff3b30',H2:'#ff9500',H3:'#34c759',H4:'#0a84ff',H5:'#af52de',H6:'#5ac8fa'};let n=0;document.querySelectorAll('h1,h2,h3,h4,h5,h6').forEach(h=>{h.style.outline='2px solid '+(c[h.tagName]||'#fff');n++;});return JSON.stringify({highlighted:n});})()"
        }
        domTool(host, "qa_highlight_target_blank", "Outline external target=_blank links for security review.") {
            "(function(){let n=0;document.querySelectorAll('a[target=\"_blank\"]').forEach(a=>{const noRef=/noopener|noreferrer/i.test(a.rel||'');a.style.outline=noRef?'2px solid #34c759':'2px solid #ff3b30';n++;});return JSON.stringify({highlighted:n});})()"
        }
        domTool(host, "qa_highlight_external_images", "Outline images loaded from third-party origins.") {
            "(function(){let n=0;document.querySelectorAll('img[src]').forEach(i=>{try{if(new URL(i.src).origin!==location.origin){i.style.outline='2px solid #af52de';n++;}}catch(e){}});return JSON.stringify({highlighted:n});})()"
        }
        domTool(host, "qa_visual_filter", "Apply grayscale, high-contrast, sepia, invert, or clear visual filter on documentElement.", tabSchema("mode" to mcpProp("string", "grayscale|contrast|sepia|invert|none"), required = listOf("mode"))) { a ->
            val mode = a.optString("mode", "none")
            val filter = when (mode) {
                "grayscale" -> "grayscale(1)"
                "contrast" -> "contrast(1.5)"
                "sepia" -> "sepia(0.9)"
                "invert" -> "invert(1) hue-rotate(180deg)"
                else -> ""
            }
            "(function(){document.documentElement.style.filter=${jsQ(filter)};return JSON.stringify({mode:${jsQ(mode)},filter:${jsQ(filter)}});})()"
        }
        domTool(host, "qa_inject_font_family", "Temporarily override body font-family for readability testing.", tabSchema("fontFamily" to mcpProp("string", "CSS font-family value"), required = listOf("fontFamily"))) { a ->
            val ff = a.optString("fontFamily")
            "(function(){let s=document.getElementById('__cobalt_font_css');if(!s){s=document.createElement('style');s.id='__cobalt_font_css';document.head.appendChild(s);}s.textContent='body,body *{font-family:'+${jsQ(ff)}+'!important;}';return JSON.stringify({fontFamily:${jsQ(ff)}});})()"
        }
        domTool(host, "qa_disable_animations", "Inject CSS to disable all transitions and keyframe animations for stable screenshots.") {
            "(function(){let s=document.getElementById('__cobalt_no_anim');if(!s){s=document.createElement('style');s.id='__cobalt_no_anim';s.textContent='*,*::before,*::after{animation-duration:0.001ms!important;transition-duration:0.001ms!important;scroll-behavior:auto!important;}';document.head.appendChild(s);}return JSON.stringify({animationsDisabled:true});})()"
        }
        domTool(host, "qa_page_snapshot_report", "Return a compact JSON QA report (URL, title, counts, errors, broken images, viewport).") {
            "(function(){const imgs=Array.from(document.querySelectorAll('img'));const broken=imgs.filter(i=>!i.complete||i.naturalWidth===0).length;return JSON.stringify({url:location.href,title:document.title,readyState:document.readyState,viewport:{w:window.innerWidth,h:window.innerHeight},domNodes:document.querySelectorAll('*').length,links:document.querySelectorAll('a').length,forms:document.querySelectorAll('form').length,images:imgs.length,brokenImages:broken,scripts:document.querySelectorAll('script').length,h1Count:document.querySelectorAll('h1').length});})()"
        }
        domTool(host, "qa_generate_css_selector", "Generate a concise unique CSS selector for an element matching text or selector.", tabSchema("selector" to mcpProp("string", "Input CSS selector"), required = listOf("selector"))) { a ->
            val sel = a.optString("selector")
            "(function(){const el=document.querySelector(${jsQ(sel)});if(!el)return JSON.stringify({error:'not_found'});const path=[];let cur=el;while(cur&&cur.nodeType===1&&cur!==document.body){let p=cur.tagName.toLowerCase();if(cur.id){path.unshift('#'+cur.id);break;}if(cur.dataset&&cur.dataset.testid){path.unshift('[data-testid=\"'+cur.dataset.testid+'\"]');break;}const sibs=Array.from(cur.parentNode?.children||[]).filter(c=>c.tagName===cur.tagName);if(sibs.length>1)p+=':nth-of-type('+(sibs.indexOf(cur)+1)+')';path.unshift(p);cur=cur.parentElement;}return JSON.stringify({selector:path.join(' > ')});})()"
        }
        domTool(host, "qa_generate_playwright_locator", "Suggest a Playwright locator expression for the matched element.", tabSchema("selector" to mcpProp("string", "CSS selector"), required = listOf("selector"))) { a ->
            val sel = a.optString("selector")
            "(function(){const el=document.querySelector(${jsQ(sel)});if(!el)return JSON.stringify({error:'not_found'});let loc='';const tid=el.getAttribute('data-testid');const role=el.getAttribute('role')||(el.tagName==='BUTTON'?'button':el.tagName==='A'?'link':'');const txt=(el.innerText||'').trim().slice(0,50);if(tid)loc='page.getByTestId('+JSON.stringify(tid)+')';else if(role&&txt)loc='page.getByRole('+JSON.stringify(role)+', { name: '+JSON.stringify(txt)+' })';else if(el.placeholder)loc='page.getByPlaceholder('+JSON.stringify(el.placeholder)+')';else if(el.id)loc='page.locator('+JSON.stringify('#'+el.id)+')';else loc='page.locator('+JSON.stringify(${jsQ(sel)})+')';return JSON.stringify({locator:loc,tag:el.tagName});})()"
        }
    }.build()
}
