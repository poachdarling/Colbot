package com.example.engine.mcp

import com.example.engine.McpHostBridge

object CobaltMcpDomPack {
    fun build(host: McpHostBridge): List<McpPackTool> = McpPackBuilder("dom_pro").apply {
        val sel = "selector" to mcpProp("string", "CSS selector")
        val txt = "text" to mcpProp("string", "Visible text substring")

        domTool(host, "dom_get_outer_html", "Return outerHTML of the first matching element.", tabSchema(sel, "maxChars" to mcpProp("integer", "Max chars"), required = listOf("selector"))) { a ->
            "var e=document.querySelector(${jsQ(a.optString("selector"))}); e ? e.outerHTML.slice(0,${a.optInt("maxChars", 12000)}) : JSON.stringify({error:'not_found'});"
        }
        domTool(host, "dom_get_inner_text", "Return innerText of the first matching element.", tabSchema(sel, "maxChars" to mcpProp("integer", "Max chars"), required = listOf("selector"))) { a ->
            "var e=document.querySelector(${jsQ(a.optString("selector"))}); e ? (e.innerText||'').slice(0,${a.optInt("maxChars", 12000)}) : '';"
        }
        domTool(host, "dom_get_rect", "Return bounding client rect and center coordinates of a selector.", tabSchema(sel, required = listOf("selector"))) { a ->
            "(function(){var e=document.querySelector(${jsQ(a.optString("selector"))});if(!e)return JSON.stringify({ok:false});var r=e.getBoundingClientRect();return JSON.stringify({ok:true,x:Math.round(r.left),y:Math.round(r.top),w:Math.round(r.width),h:Math.round(r.height),cx:Math.round(r.left+r.width/2),cy:Math.round(r.top+r.height/2),top:Math.round(r.top),bottom:Math.round(r.bottom)});})()"
        }
        domTool(host, "dom_get_attributes", "List all HTML attributes on the first matching element.", tabSchema(sel, required = listOf("selector"))) { a ->
            "(function(){var e=document.querySelector(${jsQ(a.optString("selector"))});if(!e)return JSON.stringify({ok:false});var o={};Array.from(e.attributes).forEach(function(at){o[at.name]=at.value;});return JSON.stringify({ok:true,tag:e.tagName.toLowerCase(),attrs:o});})()"
        }
        domTool(host, "dom_set_attribute", "Set an attribute on elements matching a CSS selector.", tabSchema(sel, "attr" to mcpProp("string", "Attribute name"), "value" to mcpProp("string", "Attribute value"), required = listOf("selector", "attr"))) { a ->
            "(function(){var els=document.querySelectorAll(${jsQ(a.optString("selector"))});els.forEach(function(e){e.setAttribute(${jsQ(a.optString("attr"))},${jsQ(a.optString("value"))});});return JSON.stringify({ok:true,count:els.length});})()"
        }
        domTool(host, "dom_remove_attribute", "Remove an attribute from matching elements.", tabSchema(sel, "attr" to mcpProp("string", "Attribute name"), required = listOf("selector", "attr"))) { a ->
            "(function(){var els=document.querySelectorAll(${jsQ(a.optString("selector"))});els.forEach(function(e){e.removeAttribute(${jsQ(a.optString("attr"))});});return JSON.stringify({ok:true,count:els.length});})()"
        }
        domTool(host, "dom_get_dataset", "Read all data-* attributes on a matching element.", tabSchema(sel, required = listOf("selector"))) { a ->
            "(function(){var e=document.querySelector(${jsQ(a.optString("selector"))});return e?JSON.stringify(Object.assign({},e.dataset)):JSON.stringify({error:'not_found'});})()"
        }
        domTool(host, "dom_set_text", "Replace textContent of elements matching selector.", tabSchema(sel, txt, required = listOf("selector", "text"))) { a ->
            "(function(){var els=document.querySelectorAll(${jsQ(a.optString("selector"))});els.forEach(function(e){e.textContent=${jsQ(a.optString("text"))};});return JSON.stringify({ok:true,updated:els.length});})()"
        }
        domTool(host, "dom_set_style", "Set an inline CSS property on matching elements.", tabSchema(sel, "property" to mcpProp("string", "CSS property"), "value" to mcpProp("string", "CSS value"), required = listOf("selector", "property", "value"))) { a ->
            "(function(){var els=document.querySelectorAll(${jsQ(a.optString("selector"))});els.forEach(function(e){e.style.setProperty(${jsQ(a.optString("property"))},${jsQ(a.optString("value"))});});return JSON.stringify({ok:true,updated:els.length});})()"
        }
        domTool(host, "dom_add_class", "Add a CSS class to elements matching selector.", tabSchema(sel, "className" to mcpProp("string", "Class name"), required = listOf("selector", "className"))) { a ->
            "(function(){var els=document.querySelectorAll(${jsQ(a.optString("selector"))});els.forEach(function(e){e.classList.add(${jsQ(a.optString("className"))});});return JSON.stringify({ok:true,updated:els.length});})()"
        }
        domTool(host, "dom_remove_class", "Remove a CSS class from elements matching selector.", tabSchema(sel, "className" to mcpProp("string", "Class name"), required = listOf("selector", "className"))) { a ->
            "(function(){var els=document.querySelectorAll(${jsQ(a.optString("selector"))});els.forEach(function(e){e.classList.remove(${jsQ(a.optString("className"))});});return JSON.stringify({ok:true,updated:els.length});})()"
        }
        domTool(host, "dom_toggle_class", "Toggle a CSS class on elements matching selector.", tabSchema(sel, "className" to mcpProp("string", "Class name"), required = listOf("selector", "className"))) { a ->
            "(function(){var els=document.querySelectorAll(${jsQ(a.optString("selector"))});els.forEach(function(e){e.classList.toggle(${jsQ(a.optString("className"))});});return JSON.stringify({ok:true,updated:els.length});})()"
        }
        domTool(host, "dom_hide_elements", "Hide matching elements using display:none.", tabSchema(sel, required = listOf("selector"))) { a ->
            "(function(){var els=document.querySelectorAll(${jsQ(a.optString("selector"))});els.forEach(function(e){e.style.display='none';});return JSON.stringify({ok:true,hidden:els.length});})()"
        }
        domTool(host, "dom_remove_elements", "Remove matching elements from the live DOM.", tabSchema(sel, required = listOf("selector"))) { a ->
            "(function(){var els=document.querySelectorAll(${jsQ(a.optString("selector"))});var n=els.length;els.forEach(function(e){e.remove();});return JSON.stringify({ok:true,removed:n});})()"
        }
        domTool(host, "dom_insert_html", "Insert HTML relative to a matching element (beforebegin/afterbegin/beforeend/afterend).", tabSchema(sel, "position" to mcpProp("string", "insertAdjacentHTML position"), "html" to mcpProp("string", "HTML string"), required = listOf("selector", "html"))) { a ->
            "(function(){var e=document.querySelector(${jsQ(a.optString("selector"))});if(!e)return JSON.stringify({ok:false});e.insertAdjacentHTML(${jsQ(a.optString("position", "beforeend"))},${jsQ(a.optString("html"))});return JSON.stringify({ok:true});})()"
        }
        domTool(host, "dom_clone_element", "Clone an element and insert it right after the original.", tabSchema(sel, required = listOf("selector"))) { a ->
            "(function(){var e=document.querySelector(${jsQ(a.optString("selector"))});if(!e||!e.parentNode)return JSON.stringify({ok:false});e.parentNode.insertBefore(e.cloneNode(true),e.nextSibling);return JSON.stringify({ok:true});})()"
        }
        domTool(host, "dom_count_elements", "Count elements matching a CSS selector.", tabSchema(sel, required = listOf("selector"))) { a ->
            "JSON.stringify({selector:${jsQ(a.optString("selector"))},count:document.querySelectorAll(${jsQ(a.optString("selector"))}).length})"
        }
        domTool(host, "dom_is_visible", "Check whether the first matching element is visibly rendered.", tabSchema(sel, required = listOf("selector"))) { a ->
            "(function(){var e=document.querySelector(${jsQ(a.optString("selector"))});if(!e)return JSON.stringify({exists:false,visible:false});var r=e.getBoundingClientRect();var cs=getComputedStyle(e);var vis=r.width>0&&r.height>0&&cs.visibility!=='hidden'&&cs.display!=='none'&&parseFloat(cs.opacity)>0;return JSON.stringify({exists:true,visible:vis,rect:{w:Math.round(r.width),h:Math.round(r.height)}});})()"
        }
        domTool(host, "dom_get_xpath", "Build a unique XPath expression for the first element matching selector.", tabSchema(sel, required = listOf("selector"))) { a ->
            "(function(){var e=document.querySelector(${jsQ(a.optString("selector"))});if(!e)return JSON.stringify({ok:false});var parts=[];while(e&&e.nodeType===1){var i=1,s=e.previousElementSibling;while(s){if(s.tagName===e.tagName)i++;s=s.previousElementSibling;}parts.unshift(e.tagName.toLowerCase()+'['+i+']');e=e.parentElement;}return JSON.stringify({ok:true,xpath:'/'+parts.join('/')});})()"
        }
        domTool(host, "dom_query_xpath", "Evaluate an XPath expression and return matched element summaries.", tabSchema("xpath" to mcpProp("string", "XPath query"), "limit" to mcpProp("integer", "Max results"), required = listOf("xpath"))) { a ->
            "(function(){var r=document.evaluate(${jsQ(a.optString("xpath"))},document,null,XPathResult.ORDERED_NODE_SNAPSHOT_TYPE,null);var out=[];for(var i=0;i<Math.min(r.snapshotLength,${a.optInt("limit", 25)});i++){var n=r.snapshotItem(i);out.push({tag:(n.tagName||n.nodeName||'').toLowerCase(),text:(n.textContent||'').trim().slice(0,120)});}return JSON.stringify({total:r.snapshotLength,items:out});})()"
        }
        domTool(host, "dom_get_parent_chain", "Return the ancestor chain (tag, id, class) of a matching element.", tabSchema(sel, required = listOf("selector"))) { a ->
            "(function(){var e=document.querySelector(${jsQ(a.optString("selector"))});var c=[];while(e&&c.length<20){c.push({tag:e.tagName.toLowerCase(),id:e.id||'',cls:typeof e.className==='string'?e.className.slice(0,80):''});e=e.parentElement;}return JSON.stringify({chain:c});})()"
        }
        domTool(host, "dom_get_children", "List direct child elements of the first matching element.", tabSchema(sel, required = listOf("selector"))) { a ->
            "(function(){var e=document.querySelector(${jsQ(a.optString("selector"))});if(!e)return JSON.stringify({children:[]});var out=Array.from(e.children).slice(0,60).map(function(c,i){return {i:i,tag:c.tagName.toLowerCase(),id:c.id||'',text:(c.innerText||'').trim().slice(0,80)};});return JSON.stringify({count:e.children.length,children:out});})()"
        }
        domTool(host, "dom_list_iframes", "List all <iframe> elements with src, sandbox, title, and dimensions.", tabSchema()) {
            "JSON.stringify(Array.from(document.querySelectorAll('iframe')).map(function(f,i){var r=f.getBoundingClientRect();return {index:i,src:f.src||'',name:f.name||'',title:f.title||'',sandbox:f.getAttribute('sandbox')||'',w:Math.round(r.width),h:Math.round(r.height)};}))"
        }
        domTool(host, "dom_list_shadow_hosts", "List elements that expose an open Shadow DOM root.", tabSchema()) {
            "(function(){var hosts=[];document.querySelectorAll('*').forEach(function(e){if(e.shadowRoot)hosts.push({tag:e.tagName.toLowerCase(),id:e.id||'',childCount:e.shadowRoot.children.length});});return JSON.stringify({count:hosts.length,hosts:hosts.slice(0,50)});})()"
        }
        domTool(host, "dom_click_by_text", "Click the first visible button/link/element containing the given text.", tabSchema(txt, required = listOf("text"))) { a ->
            "(function(){var q=${jsQ(a.optString("text"))}.toLowerCase();var els=Array.from(document.querySelectorAll('button,a,[role=button],input[type=submit],summary,label,li,div,span'));var t=els.find(function(e){var s=(e.innerText||e.value||'').trim().toLowerCase();return s.indexOf(q)!==-1&&e.getBoundingClientRect().width>0;});if(!t)return JSON.stringify({ok:false,error:'text_not_found'});t.scrollIntoView({block:'center'});t.click();return JSON.stringify({ok:true,tag:t.tagName.toLowerCase(),text:(t.innerText||'').trim().slice(0,80)});})()"
        }
        domTool(host, "dom_scroll_to_text", "Scroll the first element containing text into the viewport center.", tabSchema(txt, required = listOf("text"))) { a ->
            "(function(){var q=${jsQ(a.optString("text"))}.toLowerCase();var els=Array.from(document.querySelectorAll('h1,h2,h3,h4,p,a,button,li,td,div,span'));var t=els.find(function(e){return (e.innerText||'').toLowerCase().indexOf(q)!==-1&&e.children.length<=3;});if(!t)return JSON.stringify({ok:false});t.scrollIntoView({behavior:'smooth',block:'center'});return JSON.stringify({ok:true,tag:t.tagName.toLowerCase()});})()"
        }
        domTool(host, "dom_right_click", "Dispatch a contextmenu event on a CSS selector.", tabSchema(sel, required = listOf("selector"))) { a ->
            "(function(){var e=document.querySelector(${jsQ(a.optString("selector"))});if(!e)return JSON.stringify({ok:false});var r=e.getBoundingClientRect();e.dispatchEvent(new MouseEvent('contextmenu',{bubbles:true,cancelable:true,clientX:r.left+r.width/2,clientY:r.top+r.height/2,button:2}));return JSON.stringify({ok:true});})()"
        }
        domTool(host, "dom_touch_tap", "Dispatch touchstart, touchend, and click events on a CSS selector.", tabSchema(sel, required = listOf("selector"))) { a ->
            "(function(){var e=document.querySelector(${jsQ(a.optString("selector"))});if(!e)return JSON.stringify({ok:false});e.scrollIntoView({block:'center'});['pointerdown','mousedown','pointerup','mouseup','click'].forEach(function(n){e.dispatchEvent(new Event(n,{bubbles:true,cancelable:true}));});return JSON.stringify({ok:true});})()"
        }
        domTool(host, "dom_drag_drop", "Dispatch HTML5 drag-and-drop events from source selector to target selector.", tabSchema("source" to mcpProp("string", "Source selector"), "target" to mcpProp("string", "Target selector"), required = listOf("source", "target"))) { a ->
            "(function(){var s=document.querySelector(${jsQ(a.optString("source"))}),t=document.querySelector(${jsQ(a.optString("target"))});if(!s||!t)return JSON.stringify({ok:false});var dt=new DataTransfer();s.dispatchEvent(new DragEvent('dragstart',{bubbles:true,dataTransfer:dt}));t.dispatchEvent(new DragEvent('dragover',{bubbles:true,cancelable:true,dataTransfer:dt}));t.dispatchEvent(new DragEvent('drop',{bubbles:true,cancelable:true,dataTransfer:dt}));s.dispatchEvent(new DragEvent('dragend',{bubbles:true,dataTransfer:dt}));return JSON.stringify({ok:true});})()"
        }
        domTool(host, "dom_dispatch_event", "Dispatch a named DOM Event/CustomEvent on a matching element.", tabSchema(sel, "event" to mcpProp("string", "Event name"), "bubbles" to mcpProp("boolean", "Bubbles flag"), required = listOf("selector", "event"))) { a ->
            "(function(){var e=document.querySelector(${jsQ(a.optString("selector"))});if(!e)return JSON.stringify({ok:false});e.dispatchEvent(new Event(${jsQ(a.optString("event"))},{bubbles:${a.optBoolean("bubbles", true)},cancelable:true}));return JSON.stringify({ok:true});})()"
        }
        domTool(host, "dom_check_checkbox", "Check or uncheck a checkbox/radio input.", tabSchema(sel, "checked" to mcpProp("boolean", "Checked state"), required = listOf("selector", "checked"))) { a ->
            "(function(){var e=document.querySelector(${jsQ(a.optString("selector"))});if(!e)return JSON.stringify({ok:false});e.checked=${a.optBoolean("checked", true)};e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}));return JSON.stringify({ok:true,checked:e.checked});})()"
        }
        domTool(host, "dom_submit_form", "Submit the first form matching selector (or first page form).", tabSchema(sel)) { a ->
            val q = a.optString("selector").ifBlank { "form" }
            "(function(){var f=document.querySelector(${jsQ(q)});if(!f)return JSON.stringify({ok:false});if(f.requestSubmit)f.requestSubmit();else f.submit();return JSON.stringify({ok:true});})()"
        }
        domTool(host, "dom_reset_form", "Reset a form matching selector.", tabSchema(sel)) { a ->
            val q = a.optString("selector").ifBlank { "form" }
            "(function(){var f=document.querySelector(${jsQ(q)});if(!f||!f.reset)return JSON.stringify({ok:false});f.reset();return JSON.stringify({ok:true});})()"
        }
        domTool(host, "dom_active_element", "Inspect the currently focused document.activeElement.", tabSchema()) {
            "(function(){var e=document.activeElement;if(!e)return JSON.stringify({});return JSON.stringify({tag:e.tagName.toLowerCase(),id:e.id||'',name:e.name||'',type:e.type||'',value:(e.value||'').slice(0,80)});})()"
        }
        domTool(host, "dom_blur_active", "Blur the currently focused element.", tabSchema()) {
            "(function(){var e=document.activeElement;if(e&&e.blur)e.blur();return JSON.stringify({ok:true});})()"
        }
        domTool(host, "dom_get_headings_outline", "Return a structured outline of all H1-H6 headings.", tabSchema()) {
            "JSON.stringify(Array.from(document.querySelectorAll('h1,h2,h3,h4,h5,h6')).slice(0,120).map(function(h){return {level:parseInt(h.tagName.slice(1)),text:(h.innerText||'').trim().slice(0,120),id:h.id||''};}))"
        }
        domTool(host, "dom_word_count", "Compute visible word count, character count, and estimated reading time.", tabSchema()) {
            "(function(){var t=(document.body&&document.body.innerText||'').trim();var w=t?t.split(/\\s+/).length:0;return JSON.stringify({words:w,chars:t.length,readingMinutes:Math.max(1,Math.ceil(w/220))});})()"
        }
        domTool(host, "dom_document_state", "Inspect document.readyState, charset, doctype, lang, dir, referrer, and URL.", tabSchema()) {
            "JSON.stringify({readyState:document.readyState,title:document.title,url:location.href,referrer:document.referrer,charset:document.characterSet,lang:document.documentElement.lang||'',dir:document.documentElement.dir||'ltr',doctype:document.doctype?document.doctype.name:''})"
        }
        domTool(host, "dom_list_svgs", "List inline <svg> elements with viewBox, dimensions, and path count.", tabSchema()) {
            "JSON.stringify(Array.from(document.querySelectorAll('svg')).slice(0,60).map(function(s,i){var r=s.getBoundingClientRect();return {i:i,w:Math.round(r.width),h:Math.round(r.height),viewBox:s.getAttribute('viewBox')||'',paths:s.querySelectorAll('path,circle,rect,polygon').length};}))"
        }
        domTool(host, "dom_get_text_nodes", "Return trimmed visible text snippets from the page body.", tabSchema("limit" to mcpProp("integer", "Max snippets"))) { a ->
            "(function(){var w=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT);var out=[];var n;while((n=w.nextNode())&&out.length<${a.optInt("limit", 80)}){var s=(n.nodeValue||'').trim();if(s.length>1)out.push(s.slice(0,140));}return JSON.stringify({count:out.length,texts:out});})()"
        }
    }.build()
}
