package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Base64
import android.view.View
import android.webkit.WebView
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

data class ScreenshotCaptureResult(
    val ok: Boolean,
    val base64: String = "",
    val mimeType: String = "image/jpeg",
    val width: Int = 0,
    val height: Int = 0,
    val byteCount: Int = 0,
    val url: String = "",
    val title: String = "",
    val annotatedMarksJson: String? = null,
    val error: String? = null
)

/**
 * Vision screenshot engine + rich DevTools DOM/A11y/Media/Form/CSS JS inspectors.
 */
object CobaltWebInspector {

    suspend fun evalJs(webView: WebView?, code: String, timeoutMs: Long = 6000L): String {
        if (webView == null) return "{\"error\":\"WebView is not active for this tab\"}"
        val deferred = CompletableDeferred<String>()
        withContext(Dispatchers.Main) {
            webView.evaluateJavascript(code) { res ->
                deferred.complete(res ?: "null")
            }
        }
        return withTimeoutOrNull(timeoutMs) { deferred.await() }
            ?: "{\"error\":\"JS evaluation timed out after ${timeoutMs}ms\"}"
    }

    fun unquote(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed == "null" || trimmed == "undefined") return ""
        return runCatching { JSONArray("[$trimmed]").getString(0) }.getOrDefault(trimmed)
    }

    suspend fun captureScreenshot(
        webView: WebView?,
        url: String,
        title: String,
        selector: String? = null,
        fullPage: Boolean = false,
        maxWidth: Int = 800,
        quality: Int = 82,
        format: String = "jpeg",
        annotateInteractive: Boolean = false
    ): ScreenshotCaptureResult {
        if (webView == null) {
            return ScreenshotCaptureResult(
                ok = false,
                url = url,
                title = title,
                error = "Tab WebView is not active (try navigating to an HTTP URL or waking the tab first)"
            )
        }

        var marksJson: String? = null
        if (annotateInteractive) {
            marksJson = unquote(evalJs(webView, SOM_ANNOTATE_JS))
        }

        return try {
            var cropRect: IntArray? = null
            if (!selector.isNullOrBlank()) {
                val rawRect = unquote(evalJs(webView, selectorBoundsJs(selector)))
                val rectObj = runCatching { JSONObject(rawRect) }.getOrNull()
                if (rectObj != null && rectObj.optBoolean("ok", false)) {
                    cropRect = intArrayOf(
                        rectObj.optInt("left"),
                        rectObj.optInt("top"),
                        rectObj.optInt("width"),
                        rectObj.optInt("height")
                    )
                }
            }

            withContext(Dispatchers.Main) {
                var w = webView.width
                var h = webView.height
                if (w <= 0 || h <= 0) {
                    w = 1080
                    h = 1920
                    webView.measure(
                        View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
                    )
                    webView.layout(0, 0, w, h)
                }

                @Suppress("DEPRECATION")
                val scale = webView.scale.coerceAtLeast(1f)
                val targetHeight = if (fullPage && selector.isNullOrBlank()) {
                    val contentPx = (webView.contentHeight * scale).roundToInt().coerceAtLeast(h)
                    contentPx.coerceAtMost(h * 3)
                } else {
                    h
                }

                val rawBitmap = Bitmap.createBitmap(w, targetHeight, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(rawBitmap)
                canvas.save()
                if (!fullPage || targetHeight == h) {
                    canvas.translate(-webView.scrollX.toFloat(), -webView.scrollY.toFloat())
                }
                webView.draw(canvas)
                canvas.restore()

                val croppedBitmap = if (cropRect != null) {
                    val cLeft = (cropRect[0] * scale).roundToInt().coerceIn(0, rawBitmap.width - 1)
                    val cTop = (cropRect[1] * scale).roundToInt().coerceIn(0, rawBitmap.height - 1)
                    val cW = (cropRect[2] * scale).roundToInt().coerceIn(1, rawBitmap.width - cLeft)
                    val cH = (cropRect[3] * scale).roundToInt().coerceIn(1, rawBitmap.height - cTop)
                    val sub = Bitmap.createBitmap(rawBitmap, cLeft, cTop, cW, cH)
                    if (sub !== rawBitmap) rawBitmap.recycle()
                    sub
                } else {
                    rawBitmap
                }

                val safeMaxWidth = maxWidth.coerceIn(200, 1440)
                val finalBitmap = if (croppedBitmap.width > safeMaxWidth) {
                    val ratio = safeMaxWidth.toFloat() / croppedBitmap.width.toFloat()
                    val scaledH = (croppedBitmap.height * ratio).roundToInt().coerceAtLeast(1)
                    val scaled = Bitmap.createScaledBitmap(croppedBitmap, safeMaxWidth, scaledH, true)
                    if (scaled !== croppedBitmap) croppedBitmap.recycle()
                    scaled
                } else {
                    croppedBitmap
                }

                val outStream = ByteArrayOutputStream()
                val usePng = format.equals("png", ignoreCase = true)
                val compressFmt = if (usePng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                val mime = if (usePng) "image/png" else "image/jpeg"
                val q = quality.coerceIn(25, 100)
                finalBitmap.compress(compressFmt, q, outStream)
                val outW = finalBitmap.width
                val outH = finalBitmap.height
                finalBitmap.recycle()

                val bytes = outStream.toByteArray()
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                ScreenshotCaptureResult(
                    ok = true,
                    base64 = b64,
                    mimeType = mime,
                    width = outW,
                    height = outH,
                    byteCount = bytes.size,
                    url = url,
                    title = title,
                    annotatedMarksJson = marksJson
                )
            }
        } catch (err: Exception) {
            ScreenshotCaptureResult(
                ok = false,
                url = url,
                title = title,
                error = err.message ?: "Screenshot failed"
            )
        } finally {
            if (annotateInteractive) {
                runCatching { evalJs(webView, SOM_CLEANUP_JS) }
            }
        }
    }

    private fun selectorBoundsJs(selector: String): String {
        val q = JSONObject.quote(selector)
        return """
            (function(){
              var el = document.querySelector($q);
              if (!el) return JSON.stringify({ok:false});
              el.scrollIntoView({block:'center', inline:'center'});
              var r = el.getBoundingClientRect();
              return JSON.stringify({
                ok: r.width > 0 && r.height > 0,
                left: Math.round(r.left),
                top: Math.round(r.top),
                width: Math.round(r.width),
                height: Math.round(r.height)
              });
            })();
        """.trimIndent()
    }

    private const val SOM_ANNOTATE_JS = """
        (function(){
          try {
            document.querySelectorAll('.__cobalt-som-badge, .__cobalt-som-box').forEach(function(n){ n.remove(); });
            var els = Array.from(document.querySelectorAll('a[href], button, input, select, textarea, [role="button"], [onclick], summary'));
            var palette = ['#00E5FF', '#FF5252', '#FFD740', '#69F0AE', '#E040FB'];
            var marks = [];
            var id = 1;
            var vw = window.innerWidth, vh = window.innerHeight;
            for (var i = 0; i < els.length && marks.length < 48; i++) {
              var el = els[i];
              var r = el.getBoundingClientRect();
              if (r.width < 6 || r.height < 6 || r.bottom < 0 || r.top > vh || r.right < 0 || r.left > vw) continue;
              var style = window.getComputedStyle(el);
              if (style.visibility === 'hidden' || style.display === 'none' || style.opacity === '0') continue;
              var color = palette[(id - 1) % palette.length];
              el.setAttribute('data-cobalt-som', String(id));
              var box = document.createElement('div');
              box.className = '__cobalt-som-box';
              box.style.cssText = 'position:fixed;pointer-events:none;z-index:2147483645;left:'+Math.round(r.left)+'px;top:'+Math.round(r.top)+'px;width:'+Math.round(r.width)+'px;height:'+Math.round(r.height)+'px;border:2px solid '+color+';border-radius:3px;';
              var badge = document.createElement('div');
              badge.className = '__cobalt-som-badge';
              badge.textContent = String(id);
              badge.style.cssText = 'position:fixed;pointer-events:none;z-index:2147483646;left:'+Math.max(0, Math.round(r.left))+'px;top:'+Math.max(0, Math.round(r.top - 14))+'px;background:'+color+';color:#06101F;font:700 11px/1.2 monospace;padding:1px 4px;border-radius:3px;box-shadow:0 1px 3px rgba(0,0,0,0.6);';
              document.body.appendChild(box);
              document.body.appendChild(badge);
              var label = (el.innerText || el.getAttribute('aria-label') || el.placeholder || el.value || el.title || '').trim().slice(0, 80);
              marks.push({
                markId: id,
                tag: el.tagName.toLowerCase(),
                type: el.type || '',
                role: el.getAttribute('role') || '',
                label: label,
                href: el.getAttribute('href') || '',
                selector: '[data-cobalt-som="'+id+'"]',
                center: { x: Math.round(r.left + r.width/2), y: Math.round(r.top + r.height/2) },
                rect: { x: Math.round(r.left), y: Math.round(r.top), w: Math.round(r.width), h: Math.round(r.height) }
              });
              id++;
            }
            return JSON.stringify({ count: marks.length, marks: marks });
          } catch(e) { return JSON.stringify({error: String(e)}); }
        })();
    """

    private const val SOM_CLEANUP_JS = """
        (function(){
          document.querySelectorAll('.__cobalt-som-badge, .__cobalt-som-box').forEach(function(n){ n.remove(); });
        })();
    """

    suspend fun clickByMarkOrTarget(webView: WebView?, markId: Int?, doubleClick: Boolean): String {
        val sel = if (markId != null) "[data-cobalt-som=\"$markId\"]" else null
        if (sel == null) return "{\"ok\":false,\"error\":\"Missing markId\"}"
        val q = JSONObject.quote(sel)
        val dbl = if (doubleClick) "true" else "false"
        val js = """
            (function(){
              var el = document.querySelector($q);
              if (!el) return JSON.stringify({ok:false, error:'Mark ID not found on page; capture an annotated screenshot first.'});
              el.scrollIntoView({block:'center', inline:'center'});
              el.focus && el.focus();
              el.click();
              if ($dbl) el.dispatchEvent(new MouseEvent('dblclick', {bubbles:true, cancelable:true}));
              return JSON.stringify({ok:true, tag: el.tagName.toLowerCase(), text: (el.innerText||'').trim().slice(0,100)});
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    suspend fun hoverElement(webView: WebView?, selector: String): String {
        val q = JSONObject.quote(selector)
        val js = """
            (function(){
              var el = document.querySelector($q);
              if (!el) return JSON.stringify({ok:false, error:'Element not found'});
              el.scrollIntoView({block:'center', inline:'center'});
              ['pointerover','mouseover','mouseenter','mousemove'].forEach(function(t){
                el.dispatchEvent(new MouseEvent(t, {bubbles:true, cancelable:true, view:window}));
              });
              return JSON.stringify({ok:true, tag: el.tagName.toLowerCase()});
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    suspend fun selectOption(webView: WebView?, selector: String, value: String?, label: String?, index: Int?): String {
        val selQ = JSONObject.quote(selector)
        val valQ = JSONObject.quote(value.orEmpty())
        val lblQ = JSONObject.quote(label.orEmpty())
        val idxVal = index ?: -1
        val js = """
            (function(){
              var el = document.querySelector($selQ);
              if (!el || el.tagName !== 'SELECT') return JSON.stringify({ok:false, error:'<select> element not found'});
              var chosen = null;
              if ($idxVal >= 0 && $idxVal < el.options.length) {
                el.selectedIndex = $idxVal;
                chosen = el.options[$idxVal];
              } else {
                for (var i = 0; i < el.options.length; i++) {
                  var o = el.options[i];
                  if (($valQ && o.value === $valQ) || ($lblQ && o.text.trim() === $lblQ)) {
                    el.selectedIndex = i;
                    chosen = o;
                    break;
                  }
                }
              }
              if (!chosen) return JSON.stringify({ok:false, error:'Matching option not found'});
              el.dispatchEvent(new Event('input', {bubbles:true}));
              el.dispatchEvent(new Event('change', {bubbles:true}));
              return JSON.stringify({ok:true, value: chosen.value, text: chosen.text});
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    suspend fun pressKey(webView: WebView?, key: String, selector: String?): String {
        val keyQ = JSONObject.quote(key)
        val selQ = JSONObject.quote(selector.orEmpty())
        val js = """
            (function(){
              var target = ($selQ && document.querySelector($selQ)) || document.activeElement || document.body;
              var opts = { key: $keyQ, code: $keyQ, bubbles: true, cancelable: true };
              target.dispatchEvent(new KeyboardEvent('keydown', opts));
              target.dispatchEvent(new KeyboardEvent('keypress', opts));
              target.dispatchEvent(new KeyboardEvent('keyup', opts));
              if ($keyQ === 'Enter' && target.form) {
                target.form.dispatchEvent(new Event('submit', {bubbles:true, cancelable:true}));
              }
              return JSON.stringify({ok:true, key: $keyQ, targetTag: target.tagName ? target.tagName.toLowerCase() : 'document'});
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    suspend fun focusOrBlur(webView: WebView?, selector: String, focus: Boolean): String {
        val q = JSONObject.quote(selector)
        val doFocus = if (focus) "true" else "false"
        val js = """
            (function(){
              var el = document.querySelector($q);
              if (!el) return JSON.stringify({ok:false, error:'Element not found'});
              if ($doFocus) { el.scrollIntoView({block:'center'}); el.focus(); } else { el.blur(); }
              return JSON.stringify({ok:true, focused: document.activeElement === el});
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    suspend fun getViewportInfo(webView: WebView?): String {
        val js = """
            (function(){
              return JSON.stringify({
                innerWidth: window.innerWidth,
                innerHeight: window.innerHeight,
                scrollWidth: document.documentElement.scrollWidth,
                scrollHeight: document.documentElement.scrollHeight,
                scrollX: Math.round(window.scrollX),
                scrollY: Math.round(window.scrollY),
                devicePixelRatio: window.devicePixelRatio,
                orientation: (screen.orientation && screen.orientation.type) || 'unknown',
                visibilityState: document.visibilityState,
                hasFocus: document.hasFocus()
              });
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    suspend fun getAccessibilityTree(webView: WebView?, maxNodes: Int = 80): String {
        val lim = maxNodes.coerceIn(10, 250)
        val js = """
            (function(){
              var q = 'h1,h2,h3,h4,nav,main,header,footer,aside,form,button,a[href],input,select,textarea,[role]';
              var els = Array.from(document.querySelectorAll(q));
              var tree = [];
              for (var i = 0; i < els.length && tree.length < $lim; i++) {
                var el = els[i];
                var st = window.getComputedStyle(el);
                if (st.display === 'none' || st.visibility === 'hidden') continue;
                var role = el.getAttribute('role') || el.tagName.toLowerCase();
                var name = (el.getAttribute('aria-label') || el.innerText || el.placeholder || el.alt || el.value || '').trim().slice(0, 100);
                if (!name && role !== 'input' && role !== 'form') continue;
                var node = { role: role, name: name };
                if (el.id) node.id = el.id;
                if (el.type) node.type = el.type;
                if (el.disabled) node.disabled = true;
                if (el.checked) node.checked = true;
                if (el.getAttribute('aria-expanded') !== null) node.expanded = el.getAttribute('aria-expanded');
                if (el.tagName === 'A' && el.href) node.href = el.href;
                tree.push(node);
              }
              return JSON.stringify({ title: document.title, url: location.href, nodeCount: tree.length, nodes: tree });
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    suspend fun getForms(webView: WebView?): String {
        val js = """
            (function(){
              var forms = Array.from(document.forms).map(function(f, idx){
                var fields = Array.from(f.elements).slice(0, 40).map(function(el){
                  var obj = {
                    tag: el.tagName.toLowerCase(),
                    type: el.type || '',
                    name: el.name || '',
                    id: el.id || '',
                    placeholder: el.placeholder || '',
                    required: !!el.required,
                    value: (el.type === 'password') ? ('*'.repeat((el.value||'').length)) : String(el.value || '').slice(0, 120)
                  };
                  if (el.tagName === 'SELECT') {
                    obj.options = Array.from(el.options).slice(0, 20).map(function(o){ return {text:o.text, value:o.value, selected:o.selected}; });
                  }
                  return obj;
                });
                return { index: idx, id: f.id || '', action: f.action || '', method: f.method || 'GET', fields: fields };
              });
              return JSON.stringify({ formCount: forms.length, forms: forms });
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    suspend fun fillForm(webView: WebView?, fieldsObj: JSONObject, submitSelector: String?): String {
        val fieldsLiteral = fieldsObj.toString()
        val subQ = JSONObject.quote(submitSelector.orEmpty())
        val js = """
            (function(){
              var map = $fieldsLiteral;
              var results = [];
              Object.keys(map).forEach(function(sel){
                var el = document.querySelector(sel) || document.querySelector('[name="'+sel+'"]');
                if (!el) { results.push({selector:sel, ok:false, error:'not found'}); return; }
                var val = String(map[sel]);
                if (el.type === 'checkbox' || el.type === 'radio') {
                  el.checked = (val === 'true' || val === '1' || val === 'on');
                } else {
                  var proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : (el.tagName === 'SELECT' ? HTMLSelectElement.prototype : HTMLInputElement.prototype);
                  var desc = Object.getOwnPropertyDescriptor(proto, 'value');
                  if (desc && desc.set) desc.set.call(el, val); else el.value = val;
                }
                el.dispatchEvent(new Event('input', {bubbles:true}));
                el.dispatchEvent(new Event('change', {bubbles:true}));
                results.push({selector:sel, ok:true});
              });
              var submitted = false;
              if ($subQ) {
                var btn = document.querySelector($subQ);
                if (btn) { btn.click(); submitted = true; }
              }
              return JSON.stringify({ filled: results, submitted: submitted });
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    suspend fun extractTables(webView: WebView?, maxTables: Int = 10): String {
        val lim = maxTables.coerceIn(1, 25)
        val js = """
            (function(){
              var tables = Array.from(document.querySelectorAll('table')).slice(0, $lim).map(function(t, idx){
                var rows = Array.from(t.querySelectorAll('tr')).slice(0, 60).map(function(tr){
                  return Array.from(tr.querySelectorAll('th,td')).map(function(c){ return (c.innerText||'').trim(); });
                });
                return { index: idx, rowCount: rows.length, rows: rows };
              });
              return JSON.stringify({ tableCount: tables.length, tables: tables });
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    suspend fun extractImages(webView: WebView?, onlyBroken: Boolean = false, limit: Int = 60): String {
        val brok = if (onlyBroken) "true" else "false"
        val lim = limit.coerceIn(1, 150)
        val js = """
            (function(){
              var imgs = Array.from(document.images).map(function(img, i){
                var broken = img.complete && img.naturalWidth === 0;
                return {
                  index: i,
                  src: img.currentSrc || img.src || '',
                  alt: img.alt || '',
                  naturalWidth: img.naturalWidth,
                  naturalHeight: img.naturalHeight,
                  renderedWidth: Math.round(img.getBoundingClientRect().width),
                  renderedHeight: Math.round(img.getBoundingClientRect().height),
                  broken: broken
                };
              }).filter(function(x){ return !$brok || x.broken; }).slice(0, $lim);
              return JSON.stringify({ count: imgs.length, images: imgs });
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    suspend fun extractMedia(webView: WebView?): String {
        val js = """
            (function(){
              var media = Array.from(document.querySelectorAll('video,audio')).map(function(m, i){
                return {
                  index: i,
                  tag: m.tagName.toLowerCase(),
                  src: m.currentSrc || m.src || '',
                  paused: m.paused,
                  muted: m.muted,
                  volume: m.volume,
                  playbackRate: m.playbackRate,
                  currentTime: Math.round(m.currentTime || 0),
                  duration: isFinite(m.duration) ? Math.round(m.duration) : null
                };
              });
              return JSON.stringify({ count: media.length, media: media });
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    suspend fun controlMedia(webView: WebView?, action: String, selector: String?, seekSeconds: Double?, rate: Double?): String {
        val actQ = JSONObject.quote(action.lowercase())
        val selQ = JSONObject.quote(selector ?: "video,audio")
        val seekVal = seekSeconds?.toString() ?: "null"
        val rateVal = rate?.toString() ?: "null"
        val js = """
            (function(){
              var list = Array.from(document.querySelectorAll($selQ));
              if (!list.length) return JSON.stringify({ok:false, error:'No audio/video element found'});
              var affected = 0;
              list.forEach(function(m){
                if ($actQ === 'play') m.play && m.play();
                else if ($actQ === 'pause') m.pause && m.pause();
                else if ($actQ === 'mute') m.muted = true;
                else if ($actQ === 'unmute') m.muted = false;
                else if ($actQ === 'seek' && $seekVal !== null) m.currentTime = $seekVal;
                else if ($actQ === 'speed' && $rateVal !== null) m.playbackRate = $rateVal;
                affected++;
              });
              return JSON.stringify({ok:true, action:$actQ, affected:affected});
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    suspend fun getArticleMarkdown(webView: WebView?, maxChars: Int = 18000): String {
        val lim = maxChars.coerceIn(500, 60000)
        val js = """
            (function(){
              var root = document.querySelector('article, main, [role="main"]') || document.body;
              if (!root) return '';
              var out = ['# ' + (document.title || location.hostname), 'Source: ' + location.href, ''];
              var nodes = root.querySelectorAll('h1,h2,h3,h4,p,li,pre,blockquote');
              nodes.forEach(function(el){
                var txt = (el.innerText || '').trim();
                if (!txt) return;
                var t = el.tagName;
                if (t === 'H1') out.push('# ' + txt);
                else if (t === 'H2') out.push('## ' + txt);
                else if (t === 'H3' || t === 'H4') out.push('### ' + txt);
                else if (t === 'LI') out.push('- ' + txt);
                else if (t === 'BLOCKQUOTE') out.push('> ' + txt);
                else if (t === 'PRE') out.push('```\n' + txt + '\n```');
                else out.push(txt);
                out.push('');
              });
              return out.join('\n').slice(0, $lim);
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    suspend fun getSelectionText(webView: WebView?): String {
        val js = "window.getSelection ? String(window.getSelection()) : ''"
        return unquote(evalJs(webView, js))
    }

    suspend fun getComputedStyles(webView: WebView?, selector: String, props: List<String>?): String {
        val q = JSONObject.quote(selector)
        val propsArr = if (props.isNullOrEmpty()) {
            "['display','position','color','backgroundColor','fontFamily','fontSize','fontWeight','margin','padding','width','height','zIndex','opacity','overflow']"
        } else {
            JSONArray(props).toString()
        }
        val js = """
            (function(){
              var el = document.querySelector($q);
              if (!el) return JSON.stringify({ok:false, error:'Element not found'});
              var cs = window.getComputedStyle(el);
              var wanted = $propsArr;
              var styles = {};
              wanted.forEach(function(p){ styles[p] = cs[p] || cs.getPropertyValue(p); });
              var r = el.getBoundingClientRect();
              return JSON.stringify({
                ok: true,
                tag: el.tagName.toLowerCase(),
                rect: { x: Math.round(r.left), y: Math.round(r.top), w: Math.round(r.width), h: Math.round(r.height) },
                styles: styles
              });
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    suspend fun highlightElements(webView: WebView?, selector: String, color: String = "#00E5FF"): String {
        val q = JSONObject.quote(selector)
        val colQ = JSONObject.quote(color)
        val js = """
            (function(){
              var els = Array.from(document.querySelectorAll($q));
              els.forEach(function(el){
                el.setAttribute('data-cobalt-hl', '1');
                el.style.outline = '2px solid ' + $colQ;
                el.style.backgroundColor = 'rgba(0,229,255,0.08)';
              });
              return JSON.stringify({ok:true, highlighted: els.length});
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    suspend fun clearOverlays(webView: WebView?): String {
        val js = """
            (function(){
              document.querySelectorAll('.__cobalt-som-badge, .__cobalt-som-box, #__cobalt-wireframe, #__cobalt-zapper-bar').forEach(function(n){ n.remove(); });
              document.querySelectorAll('[data-cobalt-hl]').forEach(function(el){
                el.style.outline = '';
                el.style.backgroundColor = '';
                el.removeAttribute('data-cobalt-hl');
              });
              return JSON.stringify({ok:true});
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    suspend fun removeInjectedCss(webView: WebView?): String {
        val js = """
            (function(){
              var els = document.querySelectorAll('style[data-cobalt-injected]');
              var n = els.length;
              els.forEach(function(e){ e.remove(); });
              return JSON.stringify({ok:true, removedCount:n});
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    suspend fun findTextSnippets(webView: WebView?, query: String, maxMatches: Int = 20): String {
        val q = JSONObject.quote(query)
        val lim = maxMatches.coerceIn(1, 50)
        val js = """
            (function(){
              var q = $q.toLowerCase();
              var txt = document.body ? (document.body.innerText || '') : '';
              var lower = txt.toLowerCase();
              var snippets = [];
              var idx = 0;
              var total = 0;
              while ((idx = lower.indexOf(q, idx)) !== -1) {
                total++;
                if (snippets.length < $lim) {
                  var start = Math.max(0, idx - 40);
                  var end = Math.min(txt.length, idx + q.length + 60);
                  snippets.push(txt.slice(start, end).replace(/\s+/g, ' '));
                }
                idx += Math.max(1, q.length);
              }
              return JSON.stringify({ query: $q, totalMatches: total, snippets: snippets });
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }

    /**
     * Detects interactive human-verification widgets (Cloudflare Turnstile, Managed Challenge,
     * Google reCAPTCHA, hCaptcha, Arkose/FunCaptcha) and reports iframe & token status so the UI
     * or an MCP agent can hand verification off to the human user cleanly.
     */
    suspend fun detectChallenge(webView: WebView?): String {
        val js = """
            (function(){
              var title = (document.title || '').toLowerCase();
              var url = location.href || '';
              var bodyText = ((document.body && document.body.innerText) || '').toLowerCase();
              var iframes = Array.from(document.querySelectorAll('iframe')).map(function(f){ return f.src || ''; });
              var providers = [];
              var widgetContainers = 0;
              var matchingIframes = [];
              var tokenFields = [];

              var cfWidget = document.querySelectorAll('.cf-turnstile, [data-sitekey][class*="turnstile"], input[name="cf-turnstile-response"]').length;
              var cfIframe = iframes.filter(function(s){ return s.indexOf('challenges.cloudflare.com') !== -1 || s.indexOf('turnstile') !== -1; });
              var cfInterstitial = !!document.querySelector('#challenge-running, #challenge-form, #cf-challenge-running, [action*="/cdn-cgi/challenge-platform"]') ||
                title.indexOf('just a moment') !== -1 || bodyText.indexOf('verify you are human') !== -1 || bodyText.indexOf('checking your browser') !== -1;
              if (cfWidget > 0 || cfIframe.length > 0 || cfInterstitial) {
                providers.push(cfInterstitial ? 'cloudflare_interstitial' : 'cloudflare_turnstile');
                widgetContainers += cfWidget;
                matchingIframes = matchingIframes.concat(cfIframe);
              }
              document.querySelectorAll('input[name="cf-turnstile-response"]').forEach(function(el){
                tokenFields.push({ provider: 'cloudflare_turnstile', present: !!(el.value && el.value.trim()), length: (el.value || '').length });
              });

              var rcWidget = document.querySelectorAll('.g-recaptcha, textarea[name="g-recaptcha-response"], [data-sitekey].g-recaptcha').length;
              var rcIframe = iframes.filter(function(s){ return s.indexOf('google.com/recaptcha') !== -1 || s.indexOf('recaptcha.net') !== -1; });
              if (rcWidget > 0 || rcIframe.length > 0) {
                providers.push('recaptcha');
                widgetContainers += rcWidget;
                matchingIframes = matchingIframes.concat(rcIframe);
              }
              document.querySelectorAll('textarea[name="g-recaptcha-response"], input[name="g-recaptcha-response"]').forEach(function(el){
                tokenFields.push({ provider: 'recaptcha', present: !!(el.value && el.value.trim()), length: (el.value || '').length });
              });

              var hcWidget = document.querySelectorAll('.h-captcha, textarea[name="h-captcha-response"]').length;
              var hcIframe = iframes.filter(function(s){ return s.indexOf('hcaptcha.com') !== -1; });
              if (hcWidget > 0 || hcIframe.length > 0) {
                providers.push('hcaptcha');
                widgetContainers += hcWidget;
                matchingIframes = matchingIframes.concat(hcIframe);
              }
              document.querySelectorAll('textarea[name="h-captcha-response"], input[name="h-captcha-response"]').forEach(function(el){
                tokenFields.push({ provider: 'hcaptcha', present: !!(el.value && el.value.trim()), length: (el.value || '').length });
              });

              var arkIframe = iframes.filter(function(s){ return s.indexOf('arkoselabs') !== -1 || s.indexOf('funcaptcha') !== -1; });
              if (arkIframe.length > 0) {
                providers.push('arkose');
                matchingIframes = matchingIframes.concat(arkIframe);
              }

              var detected = providers.length > 0;
              var tokenPresent = tokenFields.some(function(t){ return t.present; });
              var hasIframe = matchingIframes.length > 0;
              var turnstileGlobalKeys = (window.turnstile && typeof window.turnstile === 'object') ? Object.keys(window.turnstile).length : -1;

              var status = 'none';
              var guidance = 'No interactive verification widget detected.';
              if (detected) {
                if (tokenPresent) {
                  status = 'solved';
                  guidance = 'Verification token is populated. Ready to continue form submission.';
                } else if (!hasIframe && widgetContainers > 0) {
                  status = 'iframe_blocked';
                  guidance = 'Challenge container rendered without an iframe. Call browser_request_human_verification (enables clean Compatibility Mode with GPU + 3P cookies) or browser_open_external_browser for standalone human verification.';
                } else {
                  status = 'challenge_pending';
                  guidance = 'Interactive verification requires a human user. Call browser_request_human_verification to bring the tab to focus and notify the user.';
                }
              }

              return JSON.stringify({
                detected: detected,
                status: status,
                providers: providers,
                widgetContainers: widgetContainers,
                hasIframe: hasIframe,
                iframeUrls: matchingIframes.slice(0, 6),
                tokenPresent: tokenPresent,
                tokenFields: tokenFields,
                turnstileApiKeys: turnstileGlobalKeys,
                url: url,
                title: document.title || '',
                guidance: guidance
              });
            })();
        """.trimIndent()
        return unquote(evalJs(webView, js))
    }
}
