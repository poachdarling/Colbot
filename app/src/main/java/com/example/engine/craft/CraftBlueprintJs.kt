package com.example.engine.craft

import org.json.JSONObject

object CraftBlueprintJs {
    fun buildDesignTokensJs(): String = """
        (function(){
          const bgCounts={}, fgCounts={}, fonts={}, fontSizes={}, radii={}, shadows=new Set();
          const els = Array.from(document.querySelectorAll('body,header,nav,main,section,article,footer,h1,h2,h3,h4,p,a,button,input,div,span')).slice(0,260);
          els.forEach(el=>{
            const cs = getComputedStyle(el);
            const bg = cs.backgroundColor;
            if(bg && bg!=='rgba(0, 0, 0, 0)' && bg!=='transparent') bgCounts[bg]=(bgCounts[bg]||0)+1;
            const fg = cs.color;
            if(fg) fgCounts[fg]=(fgCounts[fg]||0)+1;
            const ff = (cs.fontFamily||'').split(',')[0].replace(/['"]/g,'').trim();
            if(ff) fonts[ff]=(fonts[ff]||0)+1;
            const fs = cs.fontSize;
            if(fs) fontSizes[fs]=(fontSizes[fs]||0)+1;
            const br = cs.borderRadius;
            if(br && br!=='0px') radii[br]=(radii[br]||0)+1;
            if(cs.boxShadow && cs.boxShadow!=='none' && shadows.size<10) shadows.add(cs.boxShadow.slice(0,120));
          });
          const top = (m,n)=>Object.entries(m).sort((a,b)=>b[1]-a[1]).slice(0,n).map(([value,count])=>({value,count}));
          const cssVars={};
          try{
            for(const sheet of Array.from(document.styleSheets)){
              try{
                for(const rule of Array.from(sheet.cssRules||[])){
                  if(rule.selectorText===':root' && rule.style){
                    for(let i=0;i<rule.style.length;i++){
                      const k=rule.style[i];
                      if(k.startsWith('--') && Object.keys(cssVars).length<40) cssVars[k]=rule.style.getPropertyValue(k).trim();
                    }
                  }
                }
              }catch(e){}
            }
          }catch(e){}
          return JSON.stringify({
            backgroundColors: top(bgCounts,12),
            textColors: top(fgCounts,10),
            fontFamilies: top(fonts,8),
            fontSizes: top(fontSizes,12),
            borderRadii: top(radii,8),
            shadows: Array.from(shadows),
            cssVariables: cssVars
          });
        })()
    """.trimIndent()

    fun buildLayoutTreeJs(maxNodes: Int = 50): String = """
        (function(){
          const tags = 'header,nav,main,section,article,aside,footer,form,[role="banner"],[role="main"],[role="navigation"]';
          const nodes = Array.from(document.querySelectorAll(tags)).slice(0,${maxNodes.coerceIn(5, 120)}).map(el=>{
            const r = el.getBoundingClientRect();
            const cs = getComputedStyle(el);
            return {
              tag: el.tagName.toLowerCase(),
              id: el.id||'',
              role: el.getAttribute('role')||'',
              display: cs.display,
              flexDirection: cs.display.includes('flex')?cs.flexDirection:'',
              x: Math.round(r.left), y: Math.round(r.top),
              w: Math.round(r.width), h: Math.round(r.height),
              children: el.children.length,
              heading: (el.querySelector('h1,h2,h3')?.innerText||'').trim().slice(0,80)
            };
          });
          return JSON.stringify({count:nodes.length,layout:nodes});
        })()
    """.trimIndent()

    fun buildComponentsJs(): String = """
        (function(){
          const btns = Array.from(document.querySelectorAll('button,[role="button"],input[type="submit"]')).slice(0,25).map(b=>({text:(b.innerText||b.value||b.getAttribute('aria-label')||'').trim().slice(0,50)}));
          const forms = Array.from(document.querySelectorAll('form')).slice(0,15).map(f=>({action:f.action||'',method:f.method||'get',inputs:f.querySelectorAll('input,select,textarea').length}));
          const navLinks = Array.from(document.querySelectorAll('nav a,header a')).slice(0,25).map(a=>({text:(a.innerText||'').trim().slice(0,40),href:a.getAttribute('href')||''}));
          const tables = document.querySelectorAll('table').length;
          const media = document.querySelectorAll('video,audio,canvas,svg').length;
          return JSON.stringify({
            counts:{buttons:document.querySelectorAll('button,[role="button"]').length,forms:document.querySelectorAll('form').length,inputs:document.querySelectorAll('input,textarea,select').length,navLinks:navLinks.length,tables,media},
            sampleButtons:btns,
            forms,
            navLinks
          });
        })()
    """.trimIndent()

    fun buildFullBlueprintJs(): String = """
        (function(){
          const tokens = JSON.parse(${buildDesignTokensJs()});
          const layout = JSON.parse(${buildLayoutTreeJs(45)});
          const components = JSON.parse(${buildComponentsJs()});
          const imgs = Array.from(document.querySelectorAll('img'));
          return JSON.stringify({
            format:'cobalt-study-blueprint/v1',
            url:location.href,
            title:document.title,
            viewport:{w:window.innerWidth,h:window.innerHeight,scrollHeight:document.documentElement.scrollHeight,dpr:window.devicePixelRatio||1},
            meta:{
              title:document.title,
              description:document.querySelector('meta[name="description"]')?.content||'',
              lang:document.documentElement.lang||'',
              themeColor:document.querySelector('meta[name="theme-color"]')?.content||''
            },
            counts:{
              domNodes:document.querySelectorAll('*').length,
              links:document.querySelectorAll('a').length,
              images:imgs.length,
              brokenImages:imgs.filter(i=>!i.complete||i.naturalWidth===0).length,
              missingAlt:imgs.filter(i=>!i.hasAttribute('alt')||i.getAttribute('alt').trim()==='').length,
              forms:document.querySelectorAll('form').length,
              buttons:document.querySelectorAll('button,[role="button"]').length,
              inputs:document.querySelectorAll('input,select,textarea').length,
              headings:document.querySelectorAll('h1,h2,h3,h4,h5,h6').length,
              h1Count:document.querySelectorAll('h1').length,
              landmarks:document.querySelectorAll('header,nav,main,aside,footer,[role="main"]').length,
              scripts:document.querySelectorAll('script').length,
              stylesheets:document.querySelectorAll('link[rel="stylesheet"]').length
            },
            headings:Array.from(document.querySelectorAll('h1,h2,h3')).slice(0,25).map(h=>({tag:h.tagName.toLowerCase(),text:(h.innerText||'').trim().slice(0,100)})),
            tokens,
            layout:layout.layout,
            components
          });
        })()
    """.trimIndent()

    fun buildSnapshotMetricsJs(): String = """
        (function(){
          const imgs=Array.from(document.querySelectorAll('img'));
          return JSON.stringify({
            url:location.href,
            title:document.title,
            viewport:{w:window.innerWidth,h:window.innerHeight,scrollWidth:document.documentElement.scrollWidth,scrollHeight:document.documentElement.scrollHeight},
            horizontalOverflow:document.documentElement.scrollWidth>window.innerWidth+2,
            domNodes:document.querySelectorAll('*').length,
            links:document.querySelectorAll('a').length,
            images:imgs.length,
            brokenImages:imgs.filter(i=>!i.complete||i.naturalWidth===0).length,
            missingAlt:imgs.filter(i=>!i.hasAttribute('alt')||i.getAttribute('alt').trim()==='').length,
            forms:document.querySelectorAll('form').length,
            buttons:document.querySelectorAll('button,[role="button"]').length,
            inputs:document.querySelectorAll('input,select,textarea').length,
            headings:document.querySelectorAll('h1,h2,h3,h4,h5,h6').length,
            h1Count:document.querySelectorAll('h1').length,
            landmarks:document.querySelectorAll('header,nav,main,aside,footer,[role="main"]').length,
            scripts:document.querySelectorAll('script').length,
            stylesheets:document.querySelectorAll('link[rel="stylesheet"]').length
          });
        })()
    """.trimIndent()

    fun buildScriptListJs(): String = """
        (function(){
          const ext=[];
          const inline=[];
          document.querySelectorAll('script').forEach(s=>{
            if(s.src){ext.push(s.src);}
            else if(s.textContent && s.textContent.trim().length>20 && inline.length<12){inline.push(s.textContent.slice(0,15000));}
          });
          return JSON.stringify({pageUrl:location.href,externalScripts:Array.from(new Set(ext)).slice(0,20),inlineScripts:inline});
        })()
    """.trimIndent()

    fun buildViewportOverrideJs(widthPx: Int): String {
        val safeW = widthPx.coerceIn(320, 1920)
        return """
            (function(){
              let meta=document.querySelector('meta[name="viewport"]');
              if(!meta){meta=document.createElement('meta');meta.name='viewport';document.head.appendChild(meta);}
              if(!window.__cobaltOrigViewport)window.__cobaltOrigViewport=meta.getAttribute('content')||'';
              meta.setAttribute('content','width=$safeW, initial-scale=1.0');
              if(!window.__cobaltOrigBodyStyle)window.__cobaltOrigBodyStyle=document.documentElement.getAttribute('data-cobalt-orig-w')||'';
              document.documentElement.style.maxWidth='${safeW}px';
              document.documentElement.style.margin='0 auto';
              document.body.style.maxWidth='${safeW}px';
              window.dispatchEvent(new Event('resize'));
              return JSON.stringify({appliedWidth:$safeW,actualInnerWidth:window.innerWidth,scrollHeight:document.documentElement.scrollHeight});
            })()
        """.trimIndent()
    }

    fun buildViewportRestoreJs(): String = """
        (function(){
          const meta=document.querySelector('meta[name="viewport"]');
          if(meta && typeof window.__cobaltOrigViewport==='string'){
            if(window.__cobaltOrigViewport)meta.setAttribute('content',window.__cobaltOrigViewport);
            delete window.__cobaltOrigViewport;
          }
          document.documentElement.style.maxWidth='';
          document.documentElement.style.margin='';
          document.body.style.maxWidth='';
          window.dispatchEvent(new Event('resize'));
          return JSON.stringify({restored:true,innerWidth:window.innerWidth});
        })()
    """.trimIndent()

    fun formatBlueprintMarkdown(bp: JSONObject): String = buildString {
        val title = bp.optString("title", "Untitled Page")
        val url = bp.optString("url")
        appendLine("# Study Blueprint: $title")
        if (url.isNotBlank()) appendLine("**URL**: $url")
        val vp = bp.optJSONObject("viewport")
        if (vp != null) appendLine("**Viewport**: ${vp.optInt("w")}×${vp.optInt("h")} (scroll ${vp.optInt("scrollHeight")}px, DPR ${vp.optDouble("dpr", 1.0)})")
        appendLine()

        val counts = bp.optJSONObject("counts")
        if (counts != null) {
            appendLine("## Structure Counts")
            appendLine("- DOM nodes: ${counts.optInt("domNodes")} | Landmarks: ${counts.optInt("landmarks")} | Headings: ${counts.optInt("headings")} (H1: ${counts.optInt("h1Count")})")
            appendLine("- Links: ${counts.optInt("links")} | Images: ${counts.optInt("images")} (missing alt: ${counts.optInt("missingAlt")}, broken: ${counts.optInt("brokenImages")})")
            appendLine("- Forms: ${counts.optInt("forms")} | Buttons: ${counts.optInt("buttons")} | Inputs: ${counts.optInt("inputs")}")
            appendLine()
        }

        val tokens = bp.optJSONObject("tokens")
        if (tokens != null) {
            appendLine("## Design Tokens")
            tokens.optJSONArray("fontFamilies")?.let { arr ->
                val list = (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("value") }
                if (list.isNotEmpty()) appendLine("- **Fonts**: ${list.joinToString(", ")}")
            }
            tokens.optJSONArray("backgroundColors")?.let { arr ->
                val list = (0 until arr.length()).take(8).mapNotNull { arr.optJSONObject(it)?.optString("value") }
                if (list.isNotEmpty()) appendLine("- **Backgrounds**: ${list.joinToString(", ")}")
            }
            tokens.optJSONArray("textColors")?.let { arr ->
                val list = (0 until arr.length()).take(6).mapNotNull { arr.optJSONObject(it)?.optString("value") }
                if (list.isNotEmpty()) appendLine("- **Text colors**: ${list.joinToString(", ")}")
            }
            tokens.optJSONArray("borderRadii")?.let { arr ->
                val list = (0 until arr.length()).take(6).mapNotNull { arr.optJSONObject(it)?.optString("value") }
                if (list.isNotEmpty()) appendLine("- **Radii**: ${list.joinToString(", ")}")
            }
            appendLine()
        }

        val headings = bp.optJSONArray("headings")
        if (headings != null && headings.length() > 0) {
            appendLine("## Heading Outline")
            for (i in 0 until headings.length().coerceAtMost(20)) {
                val h = headings.optJSONObject(i) ?: continue
                appendLine("- `${h.optString("tag")}` ${h.optString("text")}")
            }
            appendLine()
        }

        val layout = bp.optJSONArray("layout")
        if (layout != null && layout.length() > 0) {
            appendLine("## Layout Regions (${layout.length()})")
            for (i in 0 until layout.length().coerceAtMost(20)) {
                val n = layout.optJSONObject(i) ?: continue
                appendLine("- `<${n.optString("tag")}>` ${n.optInt("w")}×${n.optInt("h")} (${n.optString("display")}) ${n.optString("heading")}".trim())
            }
        }
    }
}
