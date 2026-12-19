package com.example.engine.mcp

import com.example.engine.McpHostBridge

object CobaltMcpScrapeExtractPack {
    fun build(host: McpHostBridge): List<McpPackTool> = McpPackBuilder("scrape_extract").apply {
        domTool(host, "scrape_extract_emails", "Extract unique email addresses found in page text and mailto links.") {
            "(function(){const s=new Set();const txt=document.body?document.body.innerText:'';(txt.match(/[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}/g)||[]).forEach(e=>s.add(e.toLowerCase()));document.querySelectorAll('a[href^=\"mailto:\"]').forEach(a=>{const m=(a.getAttribute('href')||'').slice(7).split('?')[0].trim();if(m)s.add(m.toLowerCase());});return JSON.stringify({count:s.size,emails:Array.from(s).slice(0,100)});})()"
        }
        domTool(host, "scrape_extract_phones", "Extract phone numbers from tel: links and visible page text.") {
            "(function(){const s=new Set();document.querySelectorAll('a[href^=\"tel:\"]').forEach(a=>s.add((a.getAttribute('href')||'').slice(4).trim()));const txt=document.body?document.body.innerText:'';(txt.match(/(?:\\+?\\d{1,3}[\\s.-]?)?\\(?\\d{3}\\)?[\\s.-]\\d{3}[\\s.-]\\d{4}/g)||[]).forEach(p=>s.add(p.trim()));return JSON.stringify({count:s.size,phones:Array.from(s).slice(0,60)});})()"
        }
        domTool(host, "scrape_extract_prices", "Extract currency amounts and prices from visible page text.") {
            "(function(){const txt=document.body?document.body.innerText:'';const m=txt.match(/(?:USD|EUR|GBP|NGN|JPY|CAD|AUD|\\$|€|£|₦|¥)\\s?\\d{1,3}(?:,\\d{3})*(?:\\.\\d{2})?|\\d{1,3}(?:,\\d{3})*(?:\\.\\d{2})?\\s?(?:USD|EUR|GBP|NGN)/g)||[];const u=Array.from(new Set(m.map(x=>x.trim()))).slice(0,100);return JSON.stringify({count:u.length,prices:u});})()"
        }
        domTool(host, "scrape_extract_dates", "Extract ISO and common textual dates from the page.") {
            "(function(){const txt=document.body?document.body.innerText:'';const m=txt.match(/\\b\\d{4}-\\d{2}-\\d{2}\\b|\\b(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\\s+\\d{1,2},?\\s+\\d{4}\\b/gi)||[];const u=Array.from(new Set(m)).slice(0,80);return JSON.stringify({count:u.length,dates:u});})()"
        }
        domTool(host, "scrape_extract_hashtags", "Extract unique #hashtags from visible page text.") {
            "(function(){const txt=document.body?document.body.innerText:'';const m=txt.match(/#[a-zA-Z0-9_]{2,40}/g)||[];const u=Array.from(new Set(m)).slice(0,100);return JSON.stringify({count:u.length,hashtags:u});})()"
        }
        domTool(host, "scrape_extract_mentions", "Extract unique @mentions from visible page text.") {
            "(function(){const txt=document.body?document.body.innerText:'';const m=txt.match(/(?:^|\\s)@[a-zA-Z0-9_]{2,30}/g)||[];const u=Array.from(new Set(m.map(x=>x.trim()))).slice(0,100);return JSON.stringify({count:u.length,mentions:u});})()"
        }
        domTool(host, "scrape_extract_github_repos", "Extract GitHub owner/repo links referenced on the page.") {
            "(function(){const s=new Set();document.querySelectorAll('a[href*=\"github.com/\"]').forEach(a=>{try{const u=new URL(a.href);const p=u.pathname.split('/').filter(Boolean);if(p.length>=2&&!['features','topics','orgs','explore','pricing','about','login','signup'].includes(p[0]))s.add(p[0]+'/'+p[1]);}catch(e){}});return JSON.stringify({count:s.size,repos:Array.from(s).slice(0,100)});})()"
        }
        domTool(host, "scrape_extract_youtube_ids", "Extract YouTube video IDs from links and embedded iframes.") {
            "(function(){const s=new Set();const re=/(?:youtu\\.be\\/|youtube\\.com\\/(?:watch\\?v=|embed\\/|shorts\\/))([a-zA-Z0-9_-]{11})/;document.querySelectorAll('a[href],iframe[src]').forEach(el=>{const v=el.getAttribute('href')||el.getAttribute('src')||'';const m=v.match(re);if(m)s.add(m[1]);});return JSON.stringify({count:s.size,videoIds:Array.from(s).slice(0,60)});})()"
        }
        domTool(host, "scrape_extract_documents", "Extract downloadable document links (.pdf, .docx, .xlsx, .csv, .zip, .epub).") {
            "(function(){const out=[];const re=/\\.(pdf|docx?|xlsx?|pptx?|csv|tsv|zip|tar\\.gz|epub|json|xml)(\\?|$)/i;document.querySelectorAll('a[href]').forEach(a=>{if(re.test(a.href))out.push({text:(a.innerText||'').trim().slice(0,80),url:a.href});});return JSON.stringify({count:out.length,documents:out.slice(0,100)});})()"
        }
        domTool(host, "scrape_extract_code_blocks", "Extract <pre>/<code> snippets and detected language classes.") {
            "(function(){const out=[];document.querySelectorAll('pre').forEach((p,i)=>{if(i>=30)return;const c=p.querySelector('code');const cls=(c?.className||p.className||'');const lm=cls.match(/(?:language|lang)-([a-z0-9_+-]+)/i);out.push({lang:lm?lm[1]:'',length:(p.innerText||'').length,code:(p.innerText||'').slice(0,1200)});});return JSON.stringify({count:out.length,blocks:out});})()"
        }
        domTool(host, "scrape_extract_json_scripts", "List script tags with JSON/LD+JSON content and preview sizes.") {
            "(function(){const out=[];document.querySelectorAll('script[type*=\"json\"],script[type=\"application/ld+json\"]').forEach((s,i)=>{if(i>=30)return;out.push({id:s.id||'',type:s.type,size:(s.textContent||'').length,preview:(s.textContent||'').trim().slice(0,250)});});return JSON.stringify({count:out.length,scripts:out});})()"
        }
        domTool(host, "scrape_extract_next_data", "Extract Next.js __NEXT_DATA__ hydration JSON payload if present.") {
            "(function(){const el=document.getElementById('__NEXT_DATA__');if(!el)return JSON.stringify({present:false});try{const d=JSON.parse(el.textContent||'{}');return JSON.stringify({present:true,buildId:d.buildId,page:d.page,keys:Object.keys(d.props?.pageProps||{}).slice(0,40),rawPreview:(el.textContent||'').slice(0,3000)});}catch(e){return JSON.stringify({present:true,error:e.message});}})()"
        }
        domTool(host, "scrape_extract_nuxt_data", "Extract Nuxt.js __NUXT__ state keys if present.") {
            "(function(){const d=window.__NUXT__;if(!d)return JSON.stringify({present:false});return JSON.stringify({present:true,keys:Object.keys(d).slice(0,40),preview:JSON.stringify(d).slice(0,2500)});})()"
        }
        domTool(host, "scrape_extract_initial_state", "Check common SPA global state objects (__INITIAL_STATE__, __PRELOADED_STATE__, __APOLLO_STATE__).") {
            "(function(){const found={};['__INITIAL_STATE__','__PRELOADED_STATE__','__APOLLO_STATE__','__STORE__','__APP_STATE__'].forEach(k=>{if(window[k])found[k]=Object.keys(window[k]).slice(0,25);});return JSON.stringify({count:Object.keys(found).length,states:found});})()"
        }
        domTool(host, "scrape_extract_datalayer", "Extract Google Tag Manager dataLayer events if present.") {
            "(function(){const dl=window.dataLayer;if(!Array.isArray(dl))return JSON.stringify({present:false});return JSON.stringify({present:true,length:dl.length,recent:dl.slice(-20)});})()"
        }
        domTool(host, "scrape_extract_breadcrumbs", "Extract breadcrumb navigation items from ARIA/nav/schema markup.") {
            "(function(){const items=[];const sel=document.querySelector('[aria-label*=\"breadcrumb\" i],.breadcrumb,.breadcrumbs,[itemtype*=\"BreadcrumbList\"]');if(sel){sel.querySelectorAll('a,span,li').forEach(el=>{const t=(el.innerText||'').trim();if(t&&t.length<80&&!items.includes(t))items.push(t);});}return JSON.stringify({found:!!sel,items:items.slice(0,20)});})()"
        }
        domTool(host, "scrape_extract_nav_items", "Extract top-level navigation menu links from <header>/<nav>.") {
            "(function(){const out=[];document.querySelectorAll('header nav a,nav a').forEach(a=>{const t=(a.innerText||'').trim();if(t&&out.length<50)out.push({text:t.slice(0,60),href:a.href});});return JSON.stringify({count:out.length,items:out});})()"
        }
        domTool(host, "scrape_extract_footer_links", "Extract links grouped inside the page <footer>.") {
            "(function(){const out=[];document.querySelectorAll('footer a[href]').forEach(a=>{const t=(a.innerText||'').trim();if(out.length<80)out.push({text:t.slice(0,60),href:a.href});});return JSON.stringify({count:out.length,links:out});})()"
        }
        domTool(host, "scrape_extract_pagination", "Detect next/previous pagination links and numbered page controls.") {
            "(function(){const next=document.querySelector('a[rel=\"next\"],link[rel=\"next\"]')?.href||null;const prev=document.querySelector('a[rel=\"prev\"],link[rel=\"prev\"]')?.href||null;const nums=[];document.querySelectorAll('a[href*=\"page=\"],[aria-label*=\"page\" i]').forEach(a=>{const t=(a.innerText||'').trim();if(t&&nums.length<20)nums.push({text:t,href:a.href||''});});return JSON.stringify({next,prev,pages:nums});})()"
        }
        domTool(host, "scrape_extract_search_inputs", "Locate search input boxes and their form endpoints.") {
            "(function(){const out=[];document.querySelectorAll('input[type=\"search\"],input[name*=\"search\" i],input[name=\"q\"],input[placeholder*=\"search\" i]').forEach(i=>{out.push({name:i.name,id:i.id,placeholder:i.placeholder,action:i.form?.action||''});});return JSON.stringify({count:out.length,inputs:out.slice(0,20)});})()"
        }
        domTool(host, "scrape_extract_login_forms", "Detect login/auth forms containing password or email fields.") {
            "(function(){const out=[];document.querySelectorAll('form').forEach(f=>{const hasPw=!!f.querySelector('input[type=\"password\"]');if(hasPw)out.push({action:f.action,method:f.method,inputs:Array.from(f.querySelectorAll('input')).map(i=>({name:i.name,type:i.type}))});});return JSON.stringify({count:out.length,forms:out});})()"
        }
        domTool(host, "scrape_extract_contact_links", "Extract mailto:, tel:, sms:, and WhatsApp contact links.") {
            "(function(){const out=[];document.querySelectorAll('a[href^=\"mailto:\"],a[href^=\"tel:\"],a[href^=\"sms:\"],a[href*=\"wa.me/\"]').forEach(a=>{out.push({text:(a.innerText||'').trim().slice(0,60),href:a.getAttribute('href')});});return JSON.stringify({count:out.length,links:out.slice(0,50)});})()"
        }
        domTool(host, "scrape_extract_social_links", "Extract social profile links (X/Twitter, LinkedIn, Instagram, GitHub, YouTube, TikTok, Discord).") {
            "(function(){const doms=['twitter.com','x.com','linkedin.com','instagram.com','facebook.com','github.com','youtube.com','tiktok.com','discord.gg','discord.com','reddit.com','mastodon.social'];const out=[];const seen=new Set();document.querySelectorAll('a[href]').forEach(a=>{const h=a.href;const d=doms.find(x=>h.includes(x));if(d&&!seen.has(h)){seen.add(h);out.push({platform:d,url:h});}});return JSON.stringify({count:out.length,socials:out.slice(0,40)});})()"
        }
        domTool(host, "scrape_detect_cookie_banner", "Detect cookie consent banners and visible accept/reject buttons.") {
            "(function(){const els=Array.from(document.querySelectorAll('[id*=\"cookie\" i],[class*=\"cookie\" i],[id*=\"consent\" i],[class*=\"consent\" i],[aria-label*=\"cookie\" i]')).filter(el=>{const r=el.getBoundingClientRect();return r.width>100&&r.height>30;});const btns=els.flatMap(e=>Array.from(e.querySelectorAll('button,a[role=\"button\"]'))).map(b=>(b.innerText||'').trim()).filter(Boolean).slice(0,10);return JSON.stringify({detected:els.length>0,containers:els.length,buttons:btns});})()"
        }
        domTool(host, "scrape_detect_paywall_modal", "Detect overlay modals, dialogs, or potential paywall curtains.") {
            "(function(){const overlays=Array.from(document.querySelectorAll('[role=\"dialog\"],[aria-modal=\"true\"],.modal,.paywall,[class*=\"paywall\" i]')).filter(el=>{const r=el.getBoundingClientRect();return r.width>150&&r.height>80&&getComputedStyle(el).display!=='none';});return JSON.stringify({detected:overlays.length>0,count:overlays.length,items:overlays.slice(0,10).map(e=>({tag:e.tagName,id:e.id,cls:(e.className||'').toString().slice(0,60),text:(e.innerText||'').trim().slice(0,120)}))});})()"
        }
        domTool(host, "scrape_measure_sticky_headers", "Measure fixed/sticky header and footer elements obstructing viewport height.") {
            "(function(){const out=[];document.querySelectorAll('*').forEach(el=>{const cs=getComputedStyle(el);if(cs.position==='fixed'||cs.position==='sticky'){const r=el.getBoundingClientRect();if(r.width>window.innerWidth*0.6&&r.height>20&&r.height<window.innerHeight*0.5)out.push({tag:el.tagName,position:cs.position,top:Math.round(r.top),height:Math.round(r.height),zIndex:cs.zIndex});}});return JSON.stringify({count:out.length,elements:out.slice(0,20)});})()"
        }
        domTool(host, "scrape_extract_article_meta", "Extract article title, author, publish date, reading time estimate, and main text preview.") {
            "(function(){const art=document.querySelector('article,main,[role=\"main\"]')||document.body;const txt=(art.innerText||'').trim();const words=txt.split(/\\s+/).filter(Boolean).length;const by=document.querySelector('meta[name=\"author\"]')?.content||document.querySelector('[rel=\"author\"],.author')?.innerText?.trim()||'';const pub=document.querySelector('meta[property=\"article:published_time\"]')?.content||document.querySelector('time')?.getAttribute('datetime')||'';return JSON.stringify({title:document.title,author:by,published:pub,words,estReadMin:Math.max(1,Math.ceil(words/220)),preview:txt.slice(0,1500)});})()"
        }
        domTool(host, "scrape_extract_faq_pairs", "Extract FAQ question-and-answer pairs from JSON-LD FAQPage or <details>/<summary> elements.") {
            "(function(){const out=[];document.querySelectorAll('details').forEach(d=>{const q=d.querySelector('summary')?.innerText?.trim();const a=(d.innerText||'').replace(q||'','').trim();if(q)out.push({q,a:a.slice(0,400)});});document.querySelectorAll('script[type=\"application/ld+json\"]').forEach(s=>{try{const j=JSON.parse(s.textContent||'{}');const list=Array.isArray(j)?j:[j];list.forEach(item=>{if(item['@type']==='FAQPage'&&Array.isArray(item.mainEntity))item.mainEntity.forEach(e=>out.push({q:e.name||'',a:(e.acceptedAnswer?.text||'').slice(0,400)}));});}catch(e){}});return JSON.stringify({count:out.length,faqs:out.slice(0,40)});})()"
        }
        domTool(host, "scrape_extract_products_ld", "Extract Product and Offer structured data from JSON-LD.") {
            "(function(){const out=[];document.querySelectorAll('script[type=\"application/ld+json\"]').forEach(s=>{try{const j=JSON.parse(s.textContent||'{}');const arr=Array.isArray(j)?j:(j['@graph']||[j]);arr.forEach(x=>{if(x['@type']==='Product')out.push({name:x.name,sku:x.sku,brand:x.brand?.name||x.brand,offers:x.offers,rating:x.aggregateRating});});}catch(e){}});return JSON.stringify({count:out.length,products:out.slice(0,20)});})()"
        }
        domTool(host, "scrape_extract_reviews_ld", "Extract Review and AggregateRating entries from JSON-LD.") {
            "(function(){const out=[];document.querySelectorAll('script[type=\"application/ld+json\"]').forEach(s=>{try{const j=JSON.parse(s.textContent||'{}');const arr=Array.isArray(j)?j:(j['@graph']||[j]);arr.forEach(x=>{if(x['@type']==='Review'||x.aggregateRating)out.push({type:x['@type'],name:x.name,rating:x.reviewRating||x.aggregateRating});});}catch(e){}});return JSON.stringify({count:out.length,reviews:out.slice(0,25)});})()"
        }
        domTool(host, "scrape_table_to_csv", "Convert an HTML table (by index or CSS selector) into CSV text.", tabSchema("selector" to mcpProp("string", "CSS selector (default 'table')"), "index" to mcpProp("integer", "Table index (default 0)"))) { a ->
            val sel = a.optString("selector", "table").ifBlank { "table" }
            val idx = a.optInt("index", 0)
            "(function(){const t=document.querySelectorAll(${jsQ(sel)})[$idx];if(!t)return JSON.stringify({error:'Table not found'});const rows=Array.from(t.querySelectorAll('tr')).map(tr=>Array.from(tr.querySelectorAll('th,td')).map(td=>'\"'+(td.innerText||'').replace(/\"/g,'\"\"').replace(/\\s+/g,' ').trim()+'\"').join(','));return JSON.stringify({rows:rows.length,csv:rows.join('\\n').slice(0,12000)});})()"
        }
        domTool(host, "scrape_table_to_markdown", "Convert an HTML table into Markdown table syntax.", tabSchema("selector" to mcpProp("string", "CSS selector (default 'table')"), "index" to mcpProp("integer", "Table index (default 0)"))) { a ->
            val sel = a.optString("selector", "table").ifBlank { "table" }
            val idx = a.optInt("index", 0)
            "(function(){const t=document.querySelectorAll(${jsQ(sel)})[$idx];if(!t)return JSON.stringify({error:'Table not found'});const rows=Array.from(t.querySelectorAll('tr')).map(tr=>Array.from(tr.querySelectorAll('th,td')).map(td=>(td.innerText||'').replace(/\\|/g,'\\\\|').replace(/\\s+/g,' ').trim()));if(!rows.length)return JSON.stringify({markdown:''});const head='| '+rows[0].join(' | ')+' |';const sep='| '+rows[0].map(()=>'---').join(' | ')+' |';const body=rows.slice(1).map(r=>'| '+r.join(' | ')+' |');return JSON.stringify({rows:rows.length,markdown:[head,sep,...body].join('\\n').slice(0,12000)});})()"
        }
        domTool(host, "scrape_outbound_domains", "List unique external domains linked from the current page with link counts.") {
            "(function(){const counts={};document.querySelectorAll('a[href]').forEach(a=>{try{const u=new URL(a.href);if(u.origin!==location.origin&&u.protocol.startsWith('http'))counts[u.hostname]=(counts[u.hostname]||0)+1;}catch(e){}});const sorted=Object.entries(counts).sort((a,b)=>b[1]-a[1]).slice(0,60);return JSON.stringify({uniqueDomains:Object.keys(counts).length,domains:sorted.map(([domain,count])=>({domain,count}))});})()"
        }
        domTool(host, "scrape_anchor_id_map", "List all element IDs suitable as deep-link #fragment anchors.") {
            "(function(){const out=[];document.querySelectorAll('[id]').forEach(el=>{if(el.id&&out.length<120)out.push({id:el.id,tag:el.tagName,text:(el.innerText||'').trim().slice(0,60)});});return JSON.stringify({count:out.length,anchors:out});})()"
        }
        domTool(host, "scrape_list_images_by_size", "List page images sorted largest-first by rendered area.") {
            "(function(){const out=Array.from(document.querySelectorAll('img')).map(i=>{const r=i.getBoundingClientRect();return {src:i.currentSrc||i.src,alt:i.alt,natW:i.naturalWidth,natH:i.naturalHeight,renW:Math.round(r.width),renH:Math.round(r.height),area:Math.round(r.width*r.height)};}).sort((a,b)=>b.area-a.area).slice(0,40);return JSON.stringify({count:out.length,images:out});})()"
        }
        domTool(host, "scrape_toggle_print_css", "Enable or disable a clean print-friendly reading stylesheet on the page.", tabSchema("enabled" to mcpProp("boolean", "true to enable, false to remove"))) { a ->
            val on = a.optBoolean("enabled", true)
            if (on) {
                "(function(){let s=document.getElementById('__cobalt_print_css');if(!s){s=document.createElement('style');s.id='__cobalt_print_css';s.textContent='nav,aside,footer,header,.ad,[class*=\"banner\" i]{display:none!important;}body,main,article{max-width:740px!important;margin:0 auto!important;padding:16px!important;line-height:1.6!important;}';document.head.appendChild(s);}return JSON.stringify({enabled:true});})()"
            } else {
                "(function(){document.getElementById('__cobalt_print_css')?.remove();return JSON.stringify({enabled:false});})()"
            }
        }
    }.build()
}
