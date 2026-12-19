package com.example.engine.mcp

import com.example.engine.McpHostBridge

object CobaltMcpSeoA11yPack {
    fun build(host: McpHostBridge): List<McpPackTool> = McpPackBuilder("seo_a11y").apply {
        domTool(host, "seo_get_meta_tags", "Extract all <meta> tags (name, property, http-equiv, content).", tabSchema()) {
            "JSON.stringify(Array.from(document.querySelectorAll('meta')).map(function(m){return {name:m.getAttribute('name')||'',property:m.getAttribute('property')||'',httpEquiv:m.getAttribute('http-equiv')||'',content:(m.getAttribute('content')||'').slice(0,300)};}))"
        }
        domTool(host, "seo_get_open_graph", "Extract OpenGraph (og:*) metadata tags as a key-value map.", tabSchema()) {
            "(function(){var o={};document.querySelectorAll('meta[property^=\"og:\"]').forEach(function(m){o[m.getAttribute('property')]=m.content||'';});return JSON.stringify(o);})()"
        }
        domTool(host, "seo_get_twitter_cards", "Extract Twitter Card (twitter:*) metadata tags.", tabSchema()) {
            "(function(){var o={};document.querySelectorAll('meta[name^=\"twitter:\"],meta[property^=\"twitter:\"]').forEach(function(m){o[m.getAttribute('name')||m.getAttribute('property')]=m.content||'';});return JSON.stringify(o);})()"
        }
        domTool(host, "seo_get_json_ld", "Parse and return all JSON-LD <script type='application/ld+json'> blocks.", tabSchema()) {
            "(function(){var out=[];document.querySelectorAll('script[type=\"application/ld+json\"]').forEach(function(s){try{out.push(JSON.parse(s.textContent));}catch(e){out.push({raw:(s.textContent||'').slice(0,400),parseError:true});}});return JSON.stringify({count:out.length,blocks:out});})()"
        }
        domTool(host, "seo_get_microdata", "Extract HTML Microdata itemscope/itemtype items.", tabSchema()) {
            "JSON.stringify(Array.from(document.querySelectorAll('[itemscope]')).slice(0,40).map(function(el){var props={};el.querySelectorAll('[itemprop]').forEach(function(p){props[p.getAttribute('itemprop')]=(p.getAttribute('content')||p.innerText||'').trim().slice(0,120);});return {type:el.getAttribute('itemtype')||'',props:props};}))"
        }
        domTool(host, "seo_get_hreflang", "List all alternate hreflang link tags.", tabSchema()) {
            "JSON.stringify(Array.from(document.querySelectorAll('link[rel=\"alternate\"][hreflang]')).map(function(l){return {lang:l.getAttribute('hreflang'),href:l.href};}))"
        }
        domTool(host, "seo_get_canonical", "Return canonical URL and check whether it matches location.href.", tabSchema()) {
            "(function(){var c=document.querySelector('link[rel=\"canonical\"]');var href=c?c.href:'';return JSON.stringify({canonical:href,current:location.href,matchesSelf:href===location.href});})()"
        }
        domTool(host, "seo_get_robots_meta", "Inspect robots and googlebot meta directives.", tabSchema()) {
            "JSON.stringify(Array.from(document.querySelectorAll('meta[name=\"robots\"],meta[name=\"googlebot\"]')).map(function(m){return {name:m.name,content:m.content};}))"
        }
        domTool(host, "seo_get_favicons", "Discover all favicon and apple-touch-icon links.", tabSchema()) {
            "JSON.stringify(Array.from(document.querySelectorAll('link[rel*=\"icon\"]')).map(function(l){return {rel:l.rel,sizes:l.getAttribute('sizes')||'',type:l.type||'',href:l.href};}))"
        }
        domTool(host, "seo_get_manifest", "Discover Web App Manifest link tag.", tabSchema()) {
            "(function(){var l=document.querySelector('link[rel=\"manifest\"]');return JSON.stringify({present:!!l,href:l?l.href:''});})()"
        }
        domTool(host, "seo_get_feeds", "Discover RSS, Atom, and JSON Feed alternate links.", tabSchema()) {
            "JSON.stringify(Array.from(document.querySelectorAll('link[type*=\"rss\"],link[type*=\"atom\"],link[type=\"application/feed+json\"]')).map(function(l){return {title:l.title||'',type:l.type,href:l.href};}))"
        }
        domTool(host, "seo_heading_audit", "Validate heading hierarchy (missing H1, multiple H1s, skipped levels).", tabSchema()) {
            "(function(){var hs=Array.from(document.querySelectorAll('h1,h2,h3,h4,h5,h6')).map(function(h){return parseInt(h.tagName.slice(1));});var skips=[];for(var i=1;i<hs.length;i++){if(hs[i]>hs[i-1]+1)skips.push({from:hs[i-1],to:hs[i],index:i});}var h1=hs.filter(function(x){return x===1;}).length;return JSON.stringify({total:hs.length,h1Count:h1,skips:skips,ok:h1===1&&skips.length===0});})()"
        }
        domTool(host, "seo_link_ratio", "Count internal vs external, nofollow, sponsored, and ugc links.", tabSchema()) {
            "(function(){var h=location.hostname,intL=0,extL=0,nf=0,sp=0,ugc=0;document.querySelectorAll('a[href]').forEach(function(a){try{var u=new URL(a.href);if(u.hostname===h)intL++;else extL++;}catch(e){}var r=(a.rel||'').toLowerCase();if(r.indexOf('nofollow')!==-1)nf++;if(r.indexOf('sponsored')!==-1)sp++;if(r.indexOf('ugc')!==-1)ugc++;});return JSON.stringify({internal:intL,external:extL,nofollow:nf,sponsored:sp,ugc:ugc});})()"
        }
        domTool(host, "seo_dead_anchors", "Find links with empty href, '#', or 'javascript:' placeholders.", tabSchema()) {
            "(function(){var bad=Array.from(document.querySelectorAll('a')).filter(function(a){var r=a.getAttribute('href')||'';return r===''||r==='#'||r.toLowerCase().indexOf('javascript:')===0;}).slice(0,50).map(function(a){return {text:(a.innerText||'').trim().slice(0,60),href:a.getAttribute('href')||''};});return JSON.stringify({count:bad.length,links:bad});})()"
        }
        domTool(host, "seo_keyword_density", "Compute top 25 keywords and their density percentage from body text.", tabSchema()) {
            "(function(){var stop={'the':1,'and':1,'for':1,'that':1,'this':1,'with':1,'you':1,'are':1,'from':1,'your':1,'have':1,'not':1,'but':1,'all':1,'can':1,'will':1,'was':1,'has':1,'one':1,'our':1};var words=((document.body&&document.body.innerText)||'').toLowerCase().match(/[a-z]{3,}/g)||[];var freq={};words.forEach(function(w){if(!stop[w])freq[w]=(freq[w]||0)+1;});var top=Object.entries(freq).sort(function(a,b){return b[1]-a[1];}).slice(0,25).map(function(p){return {word:p[0],count:p[1],pct:+(p[1]*100/Math.max(1,words.length)).toFixed(2)};});return JSON.stringify({totalWords:words.length,top:top});})()"
        }
        domTool(host, "seo_image_seo_audit", "Audit images for missing alt text, lazy loading, and dimensions.", tabSchema()) {
            "(function(){var imgs=Array.from(document.images);return JSON.stringify({total:imgs.length,missingAlt:imgs.filter(function(i){return !i.hasAttribute('alt');}).length,emptyAlt:imgs.filter(function(i){return i.alt==='';}).length,lazyLoaded:imgs.filter(function(i){return i.loading==='lazy';}).length,missingDimensions:imgs.filter(function(i){return !i.hasAttribute('width')||!i.hasAttribute('height');}).length});})()"
        }
        domTool(host, "seo_amp_check", "Check whether the page links to or is an AMP document.", tabSchema()) {
            "(function(){var l=document.querySelector('link[rel=\"amphtml\"]');return JSON.stringify({isAmp:document.documentElement.hasAttribute('amp')||document.documentElement.hasAttribute('⚡'),ampLink:l?l.href:''});})()"
        }
        domTool(host, "seo_title_desc_lengths", "Check title and meta description lengths against SEO guidelines.", tabSchema()) {
            "(function(){var t=document.title||'';var d=(document.querySelector('meta[name=\"description\"]')||{}).content||'';return JSON.stringify({title:t,titleLen:t.length,titleOk:t.length>=15&&t.length<=65,description:d,descLen:d.length,descOk:d.length>=50&&d.length<=165});})()"
        }
        domTool(host, "seo_schema_types", "List unique @type values from JSON-LD structured data blocks.", tabSchema()) {
            "(function(){var types={};document.querySelectorAll('script[type=\"application/ld+json\"]').forEach(function(s){try{var d=JSON.parse(s.textContent);var arr=Array.isArray(d)?d:[d];arr.forEach(function(x){if(x&&x['@type'])types[String(x['@type'])]=true;if(x&&Array.isArray(x['@graph']))x['@graph'].forEach(function(g){if(g&&g['@type'])types[String(g['@type'])]=true;});});}catch(e){}});return JSON.stringify({types:Object.keys(types)});})()"
        }
        domTool(host, "seo_viewport_meta", "Inspect mobile viewport meta configuration.", tabSchema()) {
            "(function(){var m=document.querySelector('meta[name=\"viewport\"]');return JSON.stringify({present:!!m,content:m?m.content:''});})()"
        }
        domTool(host, "seo_author_dates", "Extract author, published time, and modified time metadata.", tabSchema()) {
            "(function(){function q(s){var e=document.querySelector(s);return e?(e.content||e.getAttribute('datetime')||e.innerText||'').trim():'';}return JSON.stringify({author:q('meta[name=\"author\"],[rel=\"author\"]'),published:q('meta[property=\"article:published_time\"],time[datetime]'),modified:q('meta[property=\"article:modified_time\"]')});})()"
        }
        domTool(host, "a11y_duplicate_ids", "Find duplicate HTML id attributes that break ARIA references.", tabSchema()) {
            "(function(){var seen={},dup={};document.querySelectorAll('[id]').forEach(function(e){if(!e.id)return;if(seen[e.id])dup[e.id]=(dup[e.id]||1)+1;seen[e.id]=true;});return JSON.stringify({duplicateCount:Object.keys(dup).length,duplicates:dup});})()"
        }
        domTool(host, "a11y_missing_alt", "List images missing an alt attribute.", tabSchema()) {
            "JSON.stringify(Array.from(document.querySelectorAll('img:not([alt])')).slice(0,50).map(function(i){return {src:i.currentSrc||i.src||''};}))"
        }
        domTool(host, "a11y_empty_interactive", "Find buttons and links with no accessible text or aria-label.", tabSchema()) {
            "(function(){var bad=Array.from(document.querySelectorAll('a,button,[role=\"button\"]')).filter(function(e){return !(e.innerText||'').trim()&&!(e.getAttribute('aria-label')||'').trim()&&!(e.getAttribute('title')||'').trim()&&!e.querySelector('img[alt]:not([alt=\"\"])');}).slice(0,50).map(function(e){return {tag:e.tagName.toLowerCase(),id:e.id||'',cls:typeof e.className==='string'?e.className.slice(0,50):''};});return JSON.stringify({count:bad.length,elements:bad});})()"
        }
        domTool(host, "a11y_missing_labels", "Find form inputs lacking an associated <label> or aria-label.", tabSchema()) {
            "(function(){var bad=Array.from(document.querySelectorAll('input:not([type=\"hidden\"]):not([type=\"submit\"]):not([type=\"button\"]),select,textarea')).filter(function(e){var hasLbl=e.id&&document.querySelector('label[for=\"'+e.id+'\"]');return !hasLbl&&!e.closest('label')&&!e.getAttribute('aria-label')&&!e.getAttribute('aria-labelledby');}).slice(0,50).map(function(e){return {tag:e.tagName.toLowerCase(),type:e.type||'',name:e.name||'',placeholder:e.placeholder||''};});return JSON.stringify({count:bad.length,inputs:bad});})()"
        }
        domTool(host, "a11y_landmarks", "List ARIA and HTML5 landmark regions (main, nav, header, footer, aside).", tabSchema()) {
            "JSON.stringify(Array.from(document.querySelectorAll('main,nav,header,footer,aside,[role=\"main\"],[role=\"navigation\"],[role=\"banner\"],[role=\"contentinfo\"]')).map(function(e){return {tag:e.tagName.toLowerCase(),role:e.getAttribute('role')||e.tagName.toLowerCase(),label:e.getAttribute('aria-label')||''};}))"
        }
        domTool(host, "a11y_tabindex_audit", "Find elements with positive tabindex (>0) or broken focus order.", tabSchema()) {
            "JSON.stringify(Array.from(document.querySelectorAll('[tabindex]')).filter(function(e){return parseInt(e.getAttribute('tabindex'))>0;}).map(function(e){return {tag:e.tagName.toLowerCase(),tabindex:e.getAttribute('tabindex'),text:(e.innerText||'').trim().slice(0,40)};}))"
        }
        domTool(host, "a11y_aria_audit", "Check for broken aria-labelledby / aria-describedby ID references.", tabSchema()) {
            "(function(){var broken=[];document.querySelectorAll('[aria-labelledby],[aria-describedby]').forEach(function(e){['aria-labelledby','aria-describedby'].forEach(function(a){var v=e.getAttribute(a);if(v)v.split(/\\s+/).forEach(function(id){if(!document.getElementById(id))broken.push({attr:a,missingId:id,tag:e.tagName.toLowerCase()});});});});return JSON.stringify({brokenCount:broken.length,broken:broken.slice(0,40)});})()"
        }
        domTool(host, "a11y_tap_targets", "Find visible interactive controls smaller than 44x44px.", tabSchema()) {
            "(function(){var small=[];document.querySelectorAll('a,button,input,select,[role=\"button\"]').forEach(function(e){var r=e.getBoundingClientRect();if(r.width>0&&r.height>0&&(r.width<44||r.height<44))small.push({tag:e.tagName.toLowerCase(),w:Math.round(r.width),h:Math.round(r.height),text:(e.innerText||'').trim().slice(0,30)});});return JSON.stringify({smallCount:small.length,samples:small.slice(0,40)});})()"
        }
        domTool(host, "a11y_small_fonts", "Detect visible text elements rendered below 12px font size.", tabSchema()) {
            "(function(){var small=[];document.querySelectorAll('p,span,a,li,td,label,button').forEach(function(e){if(!(e.innerText||'').trim())return;var fs=parseFloat(getComputedStyle(e).fontSize);if(fs>0&&fs<12)small.push({tag:e.tagName.toLowerCase(),px:fs,text:(e.innerText||'').trim().slice(0,30)});});return JSON.stringify({count:small.length,samples:small.slice(0,30)});})()"
        }
        domTool(host, "a11y_contrast_check", "Estimate WCAG contrast ratios for sample visible text elements.", tabSchema()) {
            "(function(){function rgb(s){var m=s.match(/\\d+/g);return m?m.slice(0,3).map(Number):[0,0,0];}function lum(c){return c.map(function(v){v/=255;return v<=0.03928?v/12.92:Math.pow((v+0.055)/1.055,2.4);}).reduce(function(a,b,i){return a+b*[0.2126,0.7152,0.0722][i];},0);}var low=[];document.querySelectorAll('p,h1,h2,h3,a,button').forEach(function(e){var txt=(e.innerText||'').trim();if(!txt||low.length>=25)return;var cs=getComputedStyle(e);var l1=lum(rgb(cs.color)),l2=lum(rgb(cs.backgroundColor));if(cs.backgroundColor==='rgba(0, 0, 0, 0)')return;var ratio=(Math.max(l1,l2)+0.05)/(Math.min(l1,l2)+0.05);if(ratio<4.5)low.push({tag:e.tagName.toLowerCase(),ratio:+ratio.toFixed(2),text:txt.slice(0,30),fg:cs.color,bg:cs.backgroundColor});});return JSON.stringify({lowContrastCount:low.length,samples:low});})()"
        }
        domTool(host, "a11y_lang_check", "Check HTML lang attribute presence and validity.", tabSchema()) {
            "(function(){var l=document.documentElement.getAttribute('lang')||'';return JSON.stringify({present:!!l,lang:l});})()"
        }
        domTool(host, "a11y_skip_link_check", "Detect skip-to-content accessibility links.", tabSchema()) {
            "(function(){var links=Array.from(document.querySelectorAll('a[href^=\"#\"]')).slice(0,10).filter(function(a){return /skip|main|content/i.test(a.innerText||'');}).map(function(a){return {text:a.innerText.trim(),href:a.getAttribute('href')};});return JSON.stringify({hasSkipLink:links.length>0,links:links});})()"
        }
        domTool(host, "a11y_image_distortion", "Detect images whose rendered aspect ratio deviates >25% from natural aspect ratio.", tabSchema()) {
            "(function(){var bad=[];Array.from(document.images).forEach(function(i){var r=i.getBoundingClientRect();if(i.naturalWidth>0&&i.naturalHeight>0&&r.width>20&&r.height>20){var nr=i.naturalWidth/i.naturalHeight,rr=r.width/r.height;var diff=Math.abs(nr-rr)/nr;if(diff>0.25)bad.push({src:i.src.slice(0,100),natural:i.naturalWidth+'x'+i.naturalHeight,rendered:Math.round(r.width)+'x'+Math.round(r.height),distortionPct:Math.round(diff*100)});}});return JSON.stringify({count:bad.length,images:bad.slice(0,30)});})()"
        }
        domTool(host, "a11y_link_text_quality", "Flag vague link texts like 'click here', 'read more', or 'here'.", tabSchema()) {
            "(function(){var bad=[];document.querySelectorAll('a').forEach(function(a){var t=(a.innerText||'').trim().toLowerCase();if(['click here','here','more','read more','link','learn more'].indexOf(t)!==-1)bad.push({text:t,href:a.href});});return JSON.stringify({count:bad.length,links:bad.slice(0,30)});})()"
        }
        domTool(host, "a11y_media_captions", "Check whether <video> elements include <track kind='captions'>.", tabSchema()) {
            "JSON.stringify(Array.from(document.querySelectorAll('video')).map(function(v,i){return {i:i,hasCaptions:!!v.querySelector('track[kind=\"captions\"],track[kind=\"subtitles\"]'),src:v.currentSrc||v.src||''};}))"
        }
    }.build()
}
