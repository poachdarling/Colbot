package com.example.engine.mcp

import com.example.engine.McpHostBridge

object CobaltMcpPerfMediaPack {
    fun build(host: McpHostBridge): List<McpPackTool> = McpPackBuilder("perf_media").apply {
        domTool(host, "perf_navigation_timing", "Return Navigation Timing v2 breakdown (DNS, TCP, TLS, TTFB, DOM, Load).", tabSchema()) {
            "(function(){var n=performance.getEntriesByType('navigation')[0];if(!n)return JSON.stringify({});return JSON.stringify({dnsMs:Math.round(n.domainLookupEnd-n.domainLookupStart),tcpMs:Math.round(n.connectEnd-n.connectStart),tlsMs:n.secureConnectionStart>0?Math.round(n.connectEnd-n.secureConnectionStart):0,ttfbMs:Math.round(n.responseStart-n.requestStart),downloadMs:Math.round(n.responseEnd-n.responseStart),domInteractiveMs:Math.round(n.domInteractive),domCompleteMs:Math.round(n.domComplete),loadEventMs:Math.round(n.loadEventEnd),transferKb:Math.round((n.transferSize||0)/1024),protocol:n.nextHopProtocol||''});})()"
        }
        domTool(host, "perf_resource_summary", "Aggregate Resource Timing count and transfer KB by initiatorType.", tabSchema()) {
            "(function(){var map={};performance.getEntriesByType('resource').forEach(function(r){var t=r.initiatorType||'other';if(!map[t])map[t]={count:0,kb:0,totalMs:0};map[t].count++;map[t].kb+=Math.round((r.transferSize||0)/1024);map[t].totalMs+=Math.round(r.duration||0);});return JSON.stringify(map);})()"
        }
        domTool(host, "perf_slowest_resources", "List the N slowest network resources by duration.", tabSchema("limit" to mcpProp("integer", "Max items"))) { a ->
            "JSON.stringify(performance.getEntriesByType('resource').slice().sort(function(x,y){return y.duration-x.duration;}).slice(0,${a.optInt("limit", 15)}).map(function(r){return {name:r.name.slice(0,140),type:r.initiatorType,ms:Math.round(r.duration),kb:Math.round((r.transferSize||0)/1024)};}))"
        }
        domTool(host, "perf_largest_resources", "List the N largest network resources by transferSize.", tabSchema("limit" to mcpProp("integer", "Max items"))) { a ->
            "JSON.stringify(performance.getEntriesByType('resource').slice().sort(function(x,y){return (y.transferSize||0)-(x.transferSize||0);}).slice(0,${a.optInt("limit", 15)}).map(function(r){return {name:r.name.slice(0,140),type:r.initiatorType,kb:Math.round((r.transferSize||0)/1024),ms:Math.round(r.duration)};}))"
        }
        domTool(host, "perf_paint_metrics", "Read first-paint and first-contentful-paint entries.", tabSchema()) {
            "JSON.stringify(performance.getEntriesByType('paint').map(function(p){return {name:p.name,ms:Math.round(p.startTime)};}))"
        }
        domTool(host, "perf_protocol_breakdown", "Count resources by HTTP protocol (h2, h3, http/1.1).", tabSchema()) {
            "(function(){var p={};performance.getEntriesByType('resource').forEach(function(r){var k=r.nextHopProtocol||'unknown';p[k]=(p[k]||0)+1;});return JSON.stringify(p);})()"
        }
        domTool(host, "perf_cache_ratio", "Estimate cached vs network-fetched resources from transferSize.", tabSchema()) {
            "(function(){var all=performance.getEntriesByType('resource');var cached=all.filter(function(r){return r.transferSize===0&&r.decodedBodySize>0;}).length;return JSON.stringify({total:all.length,cachedOrCrossOriginZero:cached,hitPct:Math.round(cached*100/Math.max(1,all.length))});})()"
        }
        domTool(host, "perf_party_split", "Split resource count and transfer KB between first-party and third-party origins.", tabSchema()) {
            "(function(){var h=location.hostname,fp=0,tp=0,fpKb=0,tpKb=0;performance.getEntriesByType('resource').forEach(function(r){try{var u=new URL(r.name);var kb=(r.transferSize||0)/1024;if(u.hostname===h){fp++;fpKb+=kb;}else{tp++;tpKb+=kb;}}catch(e){}});return JSON.stringify({firstPartyCount:fp,firstPartyKb:Math.round(fpKb),thirdPartyCount:tp,thirdPartyKb:Math.round(tpKb)});})()"
        }
        domTool(host, "perf_render_blocking", "List <link rel='stylesheet'> and synchronous <script> tags in <head>.", tabSchema()) {
            "(function(){var css=document.head?document.head.querySelectorAll('link[rel=\"stylesheet\"]').length:0;var js=document.head?Array.from(document.head.querySelectorAll('script[src]')).filter(function(s){return !s.async&&!s.defer&&s.type!=='module';}).length:0;return JSON.stringify({headStylesheets:css,blockingHeadScripts:js});})()"
        }
        domTool(host, "perf_resource_hints", "List preconnect, dns-prefetch, preload, and prefetch link hints.", tabSchema()) {
            "JSON.stringify(Array.from(document.querySelectorAll('link[rel=\"preconnect\"],link[rel=\"dns-prefetch\"],link[rel=\"preload\"],link[rel=\"prefetch\"]')).map(function(l){return {rel:l.rel,href:l.href,as:l.getAttribute('as')||''};}))"
        }
        domTool(host, "perf_dom_complexity", "Measure total DOM nodes, max depth, and max children per element.", tabSchema()) {
            "(function(){var all=document.querySelectorAll('*');var maxD=0,maxC=0;for(var i=0;i<Math.min(all.length,3000);i++){var e=all[i];if(e.children.length>maxC)maxC=e.children.length;var d=0,p=e;while(p){d++;p=p.parentElement;}if(d>maxD)maxD=d;}return JSON.stringify({totalNodes:all.length,maxDepth:maxD,maxChildren:maxC});})()"
        }
        domTool(host, "perf_tag_histogram", "Return top 20 HTML tag names by frequency.", tabSchema()) {
            "(function(){var h={};document.querySelectorAll('*').forEach(function(e){var t=e.tagName.toLowerCase();h[t]=(h[t]||0)+1;});return JSON.stringify(Object.entries(h).sort(function(a,b){return b[1]-a[1];}).slice(0,20));})()"
        }
        domTool(host, "perf_js_memory", "Read Chrome performance.memory heap metrics if available.", tabSchema()) {
            "performance.memory ? JSON.stringify({usedMb:Math.round(performance.memory.usedJSHeapSize/1048576),totalMb:Math.round(performance.memory.totalJSHeapSize/1048576),limitMb:Math.round(performance.memory.jsHeapSizeLimit/1048576)}) : JSON.stringify({available:false})"
        }
        domTool(host, "perf_css_vars", "Extract CSS custom properties (--*) defined on :root.", tabSchema("limit" to mcpProp("integer", "Max vars"))) { a ->
            "(function(){var out={};try{Array.from(document.styleSheets).forEach(function(ss){try{Array.from(ss.cssRules||[]).forEach(function(r){if(r.selectorText===':root'&&r.style){for(var i=0;i<r.style.length;i++){var p=r.style[i];if(p.indexOf('--')===0)out[p]=r.style.getPropertyValue(p).trim();}}});}catch(e){}});}catch(e){}var keys=Object.keys(out).slice(0,${a.optInt("limit", 80)});var res={};keys.forEach(function(k){res[k]=out[k];});return JSON.stringify({totalFound:Object.keys(out).length,vars:res});})()"
        }
        domTool(host, "perf_css_rules_count", "Count stylesheets and accessible CSS rules.", tabSchema()) {
            "(function(){var sheets=document.styleSheets.length,rules=0,blocked=0;Array.from(document.styleSheets).forEach(function(ss){try{rules+=(ss.cssRules||[]).length;}catch(e){blocked++;}});return JSON.stringify({stylesheets:sheets,accessibleRules:rules,corsBlockedSheets:blocked});})()"
        }
        domTool(host, "perf_loaded_fonts", "List fonts reported by document.fonts API.", tabSchema()) {
            "(function(){if(!document.fonts)return JSON.stringify([]);var out=[];document.fonts.forEach(function(f){if(out.length<60)out.push({family:f.family,weight:f.weight,style:f.style,status:f.status});});return JSON.stringify(out);})()"
        }
        domTool(host, "perf_image_formats", "Count images by file extension / format (webp, avif, png, jpg, svg, data).", tabSchema()) {
            "(function(){var f={};Array.from(document.images).forEach(function(i){var s=(i.currentSrc||i.src||'').toLowerCase();var k=s.indexOf('data:')===0?'data':s.indexOf('.avif')!==-1?'avif':s.indexOf('.webp')!==-1?'webp':s.indexOf('.svg')!==-1?'svg':s.indexOf('.png')!==-1?'png':(s.indexOf('.jpg')!==-1||s.indexOf('.jpeg')!==-1)?'jpg':s.indexOf('.gif')!==-1?'gif':'other';f[k]=(f[k]||0)+1;});return JSON.stringify(f);})()"
        }
        domTool(host, "perf_srcset_audit", "Count responsive images using srcset or <picture>.", tabSchema()) {
            "JSON.stringify({totalImages:document.images.length,withSrcset:document.querySelectorAll('img[srcset]').length,pictureElements:document.querySelectorAll('picture').length})"
        }
        domTool(host, "perf_scroll_depth", "Return current scroll Y, max scrollable height, and scroll depth percentage.", tabSchema()) {
            "(function(){var y=window.scrollY||0,h=window.innerHeight||1,sh=Math.max(document.body.scrollHeight,document.documentElement.scrollHeight);var pct=Math.min(100,Math.round(((y+h)/Math.max(1,sh))*100));return JSON.stringify({scrollY:Math.round(y),viewportHeight:h,scrollHeight:sh,depthPct:pct});})()"
        }
        domTool(host, "perf_display_info", "Inspect screen resolution, DPR, color depth, orientation, and media preferences.", tabSchema()) {
            "JSON.stringify({screenW:screen.width,screenH:screen.height,innerW:innerWidth,innerH:innerHeight,dpr:devicePixelRatio,colorDepth:screen.colorDepth,darkPref:matchMedia('(prefers-color-scheme:dark)').matches,reducedMotion:matchMedia('(prefers-reduced-motion:reduce)').matches,online:navigator.onLine})"
        }
        domTool(host, "perf_webgl_info", "Inspect WebGL support, vendor, and renderer strings.", tabSchema()) {
            "(function(){try{var c=document.createElement('canvas');var gl=c.getContext('webgl')||c.getContext('experimental-webgl');if(!gl)return JSON.stringify({supported:false});var ext=gl.getExtension('WEBGL_debug_renderer_info');return JSON.stringify({supported:true,vendor:ext?gl.getParameter(ext.UNMASKED_VENDOR_WEBGL):gl.getParameter(gl.VENDOR),renderer:ext?gl.getParameter(ext.UNMASKED_RENDERER_WEBGL):gl.getParameter(gl.RENDERER),maxTexture:gl.getParameter(gl.MAX_TEXTURE_SIZE)});}catch(e){return JSON.stringify({supported:false,error:e.message});}})()"
        }
        domTool(host, "perf_canvas_count", "Count <canvas> elements and their dimensions.", tabSchema()) {
            "JSON.stringify(Array.from(document.querySelectorAll('canvas')).map(function(c,i){return {i:i,w:c.width,h:c.height};}))"
        }
        domTool(host, "perf_video_codecs", "Probe browser HTML5 video codec support (H.264, VP9, AV1, HEVC).", tabSchema()) {
            "(function(){var v=document.createElement('video');return JSON.stringify({mp4_h264:v.canPlayType('video/mp4; codecs=\"avc1.42E01E\"'),webm_vp9:v.canPlayType('video/webm; codecs=\"vp9\"'),mp4_av1:v.canPlayType('video/mp4; codecs=\"av01.0.05M.08\"'),hls:v.canPlayType('application/vnd.apple.mpegurl')});})()"
        }
        domTool(host, "perf_audio_codecs", "Probe browser HTML5 audio codec support (MP3, AAC, Opus, FLAC, OGG).", tabSchema()) {
            "(function(){var a=document.createElement('audio');return JSON.stringify({mp3:a.canPlayType('audio/mpeg'),aac:a.canPlayType('audio/mp4; codecs=\"mp4a.40.2\"'),opus:a.canPlayType('audio/ogg; codecs=\"opus\"'),flac:a.canPlayType('audio/flac'),wav:a.canPlayType('audio/wav')});})()"
        }
        domTool(host, "perf_media_volume", "Set volume (0.0 to 1.0) on all video/audio elements.", tabSchema("volume" to mcpProp("number", "Volume 0.0-1.0"), required = listOf("volume"))) { a ->
            val vol = a.optDouble("volume", 1.0).coerceIn(0.0, 1.0)
            "(function(){var els=document.querySelectorAll('video,audio');els.forEach(function(m){m.volume=$vol;});return JSON.stringify({ok:true,affected:els.length,volume:$vol});})()"
        }
        domTool(host, "perf_media_controls_show", "Force native controls visible on all video/audio elements.", tabSchema("show" to mcpProp("boolean", "Show controls"))) { a ->
            val show = a.optBoolean("show", true)
            "(function(){var els=document.querySelectorAll('video,audio');els.forEach(function(m){m.controls=$show;});return JSON.stringify({ok:true,affected:els.length});})()"
        }
        domTool(host, "perf_media_loop_toggle", "Set loop property on all video/audio elements.", tabSchema("loop" to mcpProp("boolean", "Loop flag"))) { a ->
            val lp = a.optBoolean("loop", true)
            "(function(){var els=document.querySelectorAll('video,audio');els.forEach(function(m){m.loop=$lp;});return JSON.stringify({ok:true,affected:els.length});})()"
        }
        domTool(host, "perf_media_session_meta", "Read navigator.mediaSession metadata if set.", tabSchema()) {
            "(function(){var m=navigator.mediaSession&&navigator.mediaSession.metadata;if(!m)return JSON.stringify({present:false});return JSON.stringify({present:true,title:m.title,artist:m.artist,album:m.album});})()"
        }
        domTool(host, "perf_pause_animations", "Pause or resume all CSS animations and transitions on the page.", tabSchema("paused" to mcpProp("boolean", "true to pause"))) { a ->
            if (a.optBoolean("paused", true)) {
                "(function(){if(!document.getElementById('__cb_noanim')){var s=document.createElement('style');s.id='__cb_noanim';s.textContent='*,*::before,*::after{animation-play-state:paused!important;transition:none!important;}';document.head.appendChild(s);}return JSON.stringify({ok:true,paused:true});})()"
            } else {
                "(function(){var s=document.getElementById('__cb_noanim');if(s)s.remove();return JSON.stringify({ok:true,paused:false});})()"
            }
        }
        domTool(host, "perf_connection_info", "Read Network Information API (effectiveType, downlink, rtt, saveData).", tabSchema()) {
            "navigator.connection ? JSON.stringify({effectiveType:navigator.connection.effectiveType,downlink:navigator.connection.downlink,rtt:navigator.connection.rtt,saveData:navigator.connection.saveData}) : JSON.stringify({supported:false})"
        }
        domTool(host, "perf_hardware_info", "Read navigator hardwareConcurrency, deviceMemory, platform, and touch points.", tabSchema()) {
            "JSON.stringify({cores:navigator.hardwareConcurrency||null,memoryGb:navigator.deviceMemory||null,platform:navigator.platform||'',maxTouchPoints:navigator.maxTouchPoints||0,vendor:navigator.vendor||'',language:navigator.language})"
        }
        domTool(host, "perf_time_origin", "Return performance.timeOrigin and performance.now().", tabSchema()) {
            "JSON.stringify({timeOrigin:Math.round(performance.timeOrigin),nowMs:Math.round(performance.now())})"
        }
        domTool(host, "perf_resource_count", "Return total PerformanceResourceTiming entries recorded.", tabSchema()) {
            "JSON.stringify({count:performance.getEntriesByType('resource').length})"
        }
        domTool(host, "perf_clear_resource_timings", "Clear PerformanceResourceTiming buffer.", tabSchema()) {
            "performance.clearResourceTimings(); JSON.stringify({ok:true})"
        }
        domTool(host, "perf_long_frame_check", "Check Web Performance API support (LCP, CLS, longtask, event).", tabSchema()) {
            "JSON.stringify({supportedEntryTypes:typeof PerformanceObserver!=='undefined'?(PerformanceObserver.supportedEntryTypes||[]):[]})"
        }
        domTool(host, "perf_css_color_palette", "Extract top unique foreground and background colors used on the page.", tabSchema()) {
            "(function(){var fg={},bg={};var els=document.querySelectorAll('body,header,nav,main,footer,a,button,h1,h2,p');for(var i=0;i<Math.min(els.length,200);i++){var cs=getComputedStyle(els[i]);fg[cs.color]=(fg[cs.color]||0)+1;if(cs.backgroundColor!=='rgba(0, 0, 0, 0)')bg[cs.backgroundColor]=(bg[cs.backgroundColor]||0)+1;}return JSON.stringify({topFg:Object.entries(fg).sort(function(a,b){return b[1]-a[1];}).slice(0,10),topBg:Object.entries(bg).sort(function(a,b){return b[1]-a[1];}).slice(0,10)});})()"
        }
    }.build()
}
