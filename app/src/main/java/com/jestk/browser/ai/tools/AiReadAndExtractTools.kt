package com.jestk.browser.ai.tools

import com.jestk.browser.ai.AiBrowserBridge
import com.jestk.browser.ai.ToolExecutionException
import org.json.JSONArray
import org.json.JSONObject

/** Tools 9..16: Screen inspection, viewport/full-page reading, extraction, PDF/canvas, and diff. */
internal object AiReadAndExtractTools {

    private const val FULL_PAGE_MAX_CHARS = 20_000

    suspend fun inspectScreen(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val tabId = args.optString("tabId").ifBlank { null }
        val tab = AiToolHelpers.guardTab(tabId)
        val wv = AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) {
            val geckoRaw = com.jestk.browser.ai.AiGeckoBridgeHost.sendDomAction(
                tabId = tab.id,
                action = "page_summary",
                payload = JSONObject().put("maxTextLength", 4000),
            ).getOrElse { err ->
                throw ToolExecutionException("gecko_bridge_unavailable", "GeckoView bridge unavailable: ${err.message}")
            }
            val obj = runCatching { JSONObject(geckoRaw) }.getOrElse { JSONObject().put("raw", geckoRaw) }
            obj.put("engine", "geckoview")
            val speed = AiToolHelpers.speedTagJson()
            speed.keys().forEach { k -> obj.put(k, speed.get(k)) }
            return obj
        }
        AiToolHelpers.guardSensitiveAndChallenge(wv, tab.id)
        val script = """
            (function(){
              var vw=window.innerWidth||1, vh=window.innerHeight||1;
              var out=[];
              var els=document.querySelectorAll('a,button,input,select,textarea,[role=button],[role=link],[onclick]');
              for(var i=0;i<els.length&&out.length<150;i++){
                var el=els[i], s=getComputedStyle(el), r=el.getBoundingClientRect();
                if(s.display==='none'||s.visibility==='hidden'||s.opacity==='0'||r.width===0||r.height===0)continue;
                if(r.bottom<0||r.top>vh||r.right<0||r.left>vw)continue;
                var escId=function(v){return (window.CSS&&CSS.escape)?CSS.escape(v):String(v).replace(/[^a-zA-Z0-9_-]/g,'\\$&');};
                var sel=el.id?'#'+escId(el.id):(el.name?el.tagName.toLowerCase()+'[name="'+el.name+'"]':el.tagName.toLowerCase()+':nth-of-type('+(Array.prototype.indexOf.call(el.parentNode?el.parentNode.children:[el],el)+1)+')');
                var type=(el.type||'').toLowerCase();
                var label=(el.innerText||el.value||el.placeholder||el.getAttribute('aria-label')||'').trim().slice(0,80);
                var manual=(type==='password'||type==='file');
                out.push({tag:el.tagName.toLowerCase(),type:type,selector:sel,label:label,manualOnly:manual,rect:{x:Math.round(r.left),y:Math.round(r.top),w:Math.round(r.width),h:Math.round(r.height)}});
              }
              return JSON.stringify({url:location.href,title:document.title,viewport:{w:vw,h:vh},elements:out});
            })();
        """.trimIndent()
        val raw = AiToolHelpers.evalJs(wv, script)
        val obj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("raw", raw) }
        obj.put("engine", "webview")
        val speed = AiToolHelpers.speedTagJson()
        speed.keys().forEach { k -> obj.put(k, speed.get(k)) }
        return obj
    }

    suspend fun readViewport(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val tabId = args.optString("tabId").ifBlank { null }
        val tab = AiToolHelpers.guardTab(tabId)
        val wv = AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) {
            val geckoRaw = com.jestk.browser.ai.AiGeckoBridgeHost.sendDomAction(
                tabId = tab.id,
                action = "page_summary",
                payload = JSONObject().put("maxTextLength", 8000),
            ).getOrElse { err ->
                throw ToolExecutionException("gecko_bridge_unavailable", "GeckoView bridge unavailable: ${err.message}")
            }
            return runCatching { JSONObject(geckoRaw).put("engine", "geckoview") }
                .getOrElse { JSONObject().put("text", geckoRaw).put("engine", "geckoview") }
        }
        AiToolHelpers.guardSensitiveAndChallenge(wv, tab.id)
        val script = """
            (function(){
              var vh=window.innerHeight||1, vw=window.innerWidth||1;
              var texts=[], links=[];
              var walker=document.createTreeWalker(document.body||document.documentElement,NodeFilter.SHOW_TEXT,null);
              var n; while((n=walker.nextNode())&&texts.length<200){
                var t=(n.nodeValue||'').trim(); if(!t||!n.parentElement)continue;
                var r=n.parentElement.getBoundingClientRect();
                if(r.width>0&&r.height>0&&r.bottom>0&&r.top<vh) texts.push(t);
              }
              var as=document.querySelectorAll('a[href]');
              for(var i=0;i<as.length&&links.length<80;i++){
                var r=as[i].getBoundingClientRect();
                if(r.width>0&&r.height>0&&r.bottom>0&&r.top<vh&&r.right>0&&r.left<vw){
                  links.push({text:(as[i].innerText||'').trim().slice(0,80),href:as[i].href});
                }
              }
              return JSON.stringify({url:location.href,title:document.title,text:texts.join(' ').slice(0,8000),links:links});
            })();
        """.trimIndent()
        val raw = AiToolHelpers.evalJs(wv, script)
        return runCatching { JSONObject(raw).put("engine", "webview") }
            .getOrElse { JSONObject().put("text", raw).put("engine", "webview") }
    }

    suspend fun readFullPage(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val tabId = args.optString("tabId").ifBlank { null }
        val tab = AiToolHelpers.guardTab(tabId)
        val wv = AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) {
            val geckoRaw = com.jestk.browser.ai.AiGeckoBridgeHost.sendDomAction(
                tabId = tab.id,
                action = "page_summary",
                payload = JSONObject().put("maxTextLength", FULL_PAGE_MAX_CHARS),
            ).getOrElse { err ->
                throw ToolExecutionException("gecko_bridge_unavailable", "GeckoView bridge unavailable: ${err.message}")
            }
            val obj = runCatching { JSONObject(geckoRaw) }.getOrElse { JSONObject().put("text", geckoRaw.take(FULL_PAGE_MAX_CHARS)) }
            AiToolHelpers.saveSnapshot(tab.id, obj.optString("text"))
            return obj.put("engine", "geckoview")
        }
        AiToolHelpers.guardSensitiveAndChallenge(wv, tab.id)
        val script = """
            (function(){
              var full=(document.body&&document.body.innerText)||'';
              var max=$FULL_PAGE_MAX_CHARS;
              return JSON.stringify({url:location.href,title:document.title,length:full.length,truncated:full.length>max,text:full.slice(0,max)});
            })();
        """.trimIndent()
        val raw = AiToolHelpers.evalJs(wv, script)
        val obj = runCatching { JSONObject(raw) }.getOrElse { JSONObject().put("text", raw.take(FULL_PAGE_MAX_CHARS)) }
        AiToolHelpers.saveSnapshot(tab.id, obj.optString("text"))
        return obj.put("engine", "webview")
    }

    suspend fun extractTable(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val tabId = args.optString("tabId").ifBlank { null }
        val selectorRaw = args.optString("selector", "table").ifBlank { "table" }
        val selector = AiToolHelpers.escapeJs(selectorRaw)
        val index = args.optInt("tableIndex", args.optInt("index", 0)).coerceAtLeast(0)
        val maxRows = args.optInt("maxRows", 200).coerceIn(1, 200)
        val tab = AiToolHelpers.guardTab(tabId)
        val wv = AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) {
            val payload = JSONObject()
                .put("selector", selectorRaw)
                .put("index", index)
                .put("maxRows", maxRows)
            val geckoRaw = com.jestk.browser.ai.AiGeckoBridgeHost.sendDomAction(
                tabId = tab.id,
                action = "extract_table",
                payload = payload,
            ).getOrElse { err ->
                throw ToolExecutionException(
                    if (err.message?.contains("selector_not_found") == true) "selector_not_found" else "gecko_bridge_unavailable",
                    "GeckoView table extraction failed: ${err.message}",
                )
            }
            val obj = runCatching { JSONObject(geckoRaw) }.getOrElse { JSONObject() }
            return obj.put("engine", "geckoview")
        }
        AiToolHelpers.guardSensitiveAndChallenge(wv, tab.id)
        val script = """
            (function(){
              var tables=document.querySelectorAll('$selector');
              var t=tables[$index];
              if(!t) return JSON.stringify({error:'selector_not_found',tablesFound:tables.length});
              var headers=[]; var ths=t.querySelectorAll('thead th, tr:first-child th');
              for(var i=0;i<ths.length;i++) headers.push((ths[i].innerText||'').trim());
              var rows=[]; var trs=t.querySelectorAll('tbody tr, tr');
              for(var r=0;r<trs.length&&rows.length<200;r++){
                var tds=trs[r].querySelectorAll('td');
                if(!tds.length)continue;
                var row=[]; for(var c=0;c<tds.length;c++) row.push((tds[c].innerText||'').trim());
                rows.push(row);
              }
              return JSON.stringify({headers:headers,rows:rows,rowCount:rows.length});
            })();
        """.trimIndent()
        val obj = runCatching { JSONObject(AiToolHelpers.evalJs(wv, script)) }.getOrElse { JSONObject() }
        if (obj.optString("error") == "selector_not_found") {
            throw ToolExecutionException("selector_not_found", "Table not found for selector: $selector")
        }
        return obj
    }

    suspend fun extractCards(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val tabId = args.optString("tabId").ifBlank { null }
        val customSelector = args.optString("selector").trim()
        val queryHint = args.optString("queryHint").trim()
        val maxCards = args.optInt("maxCards", 40).coerceIn(1, 60)
        val tab = AiToolHelpers.guardTab(tabId)
        val wv = AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) {
            val payload = JSONObject().put("maxCards", maxCards)
            if (customSelector.isNotEmpty()) payload.put("selector", customSelector)
            if (queryHint.isNotEmpty()) payload.put("queryHint", queryHint)
            val geckoRaw = com.jestk.browser.ai.AiGeckoBridgeHost.sendDomAction(
                tabId = tab.id,
                action = "extract_cards",
                payload = payload,
            ).getOrElse { err ->
                throw ToolExecutionException("gecko_bridge_unavailable", "GeckoView card extraction failed: ${err.message}")
            }
            return runCatching { JSONObject(geckoRaw).put("engine", "geckoview") }
                .getOrElse { JSONObject().put("cards", JSONArray()).put("count", 0).put("engine", "geckoview") }
        }
        val selector = AiToolHelpers.escapeJs(
            customSelector.ifBlank { "article,[class*='card'],div[class*='item'],li" },
        )
        val escHint = AiToolHelpers.escapeJs(queryHint.lowercase())
        AiToolHelpers.guardSensitiveAndChallenge(wv, tab.id)
        val script = """
            (function(){
              var seen={};
              var cards=[];
              var hint='$escHint';
              var cap=$maxCards;
              function pushCard(el){
                if(!el||cards.length>=cap)return;
                var txt=(el.innerText||'').trim();
                if(txt.length<10)return;
                if(hint&&txt.toLowerCase().indexOf(hint)===-1)return;
                var key=txt.slice(0,80);
                if(seen[key])return;
                seen[key]=true;
                var a=el.querySelector('a[href]'), img=el.querySelector('img[src]'), hd=el.querySelector('h1,h2,h3,h4');
                var firstLine=(txt.split('\n')[0]||'');
                var title=((hd&&hd.innerText)||firstLine).trim().slice(0,120);
                cards.push({title:title,text:txt.slice(0,300),link:a?a.href:null,image:img?img.src:null});
              }
              var els=document.querySelectorAll('$selector');
              for(var i=0;i<els.length&&cards.length<cap;i++){ pushCard(els[i]); }
              if(cards.length===0){
                var parents=document.querySelectorAll('main,section,div,ul,ol');
                for(var p=0;p<parents.length&&cards.length<cap;p++){
                  var children=parents[p].children;
                  if(!children||children.length<3)continue;
                  var buckets={};
                  for(var c=0;c<children.length;c++){
                    var ch=children[c];
                    var sig=ch.tagName+'|'+(typeof ch.className==='string'?ch.className.trim().split(/\s+/).slice(0,2).join('.'):'');
                    if(!buckets[sig])buckets[sig]=[];
                    buckets[sig].push(ch);
                  }
                  for(var k in buckets){
                    if(Object.prototype.hasOwnProperty.call(buckets,k)&&buckets[k].length>=3){
                      for(var b=0;b<buckets[k].length&&cards.length<cap;b++){ pushCard(buckets[k][b]); }
                    }
                  }
                }
              }
              return JSON.stringify({cards:cards,count:cards.length});
            })();
        """.trimIndent()
        return runCatching { JSONObject(AiToolHelpers.evalJs(wv, script)).put("engine", "webview") }
            .getOrElse { JSONObject().put("cards", JSONArray()).put("count", 0).put("engine", "webview") }
    }

    suspend fun extractLinksAndMedia(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val tabId = args.optString("tabId").ifBlank { null }
        val filterText = args.optString("filterText").trim()
        val maxItems = args.optInt("maxItems", 100).coerceIn(1, 150)
        val tab = AiToolHelpers.guardTab(tabId)
        val wv = AiBrowserBridge.webViewFor(tab.id)
        if (wv == null) {
            val payload = JSONObject().put("maxItems", maxItems)
            if (filterText.isNotEmpty()) payload.put("filterText", filterText)
            val geckoRaw = com.jestk.browser.ai.AiGeckoBridgeHost.sendDomAction(
                tabId = tab.id,
                action = "extract_links_and_media",
                payload = payload,
            ).getOrElse { err ->
                throw ToolExecutionException("gecko_bridge_unavailable", "GeckoView links extraction failed: ${err.message}")
            }
            return runCatching { JSONObject(geckoRaw).put("engine", "geckoview") }
                .getOrElse { JSONObject().put("engine", "geckoview") }
        }
        AiToolHelpers.guardSensitiveAndChallenge(wv, tab.id)
        val escFilter = AiToolHelpers.escapeJs(filterText.lowercase())
        val script = """
            (function(){
              var links=[], images=[], media=[], f='$escFilter', cap=$maxItems;
              var as=document.querySelectorAll('a[href]');
              for(var i=0;i<as.length&&links.length<cap;i++){ var a=as[i], t=(a.innerText||'').trim().slice(0,80); if(f&&t.toLowerCase().indexOf(f)===-1&&(a.href||'').toLowerCase().indexOf(f)===-1)continue; links.push({text:t,href:a.href}); }
              var imgs=document.querySelectorAll('img[src]');
              for(var j=0;j<imgs.length&&images.length<cap;j++){ var im=imgs[j], alt=im.alt||''; if(f&&alt.toLowerCase().indexOf(f)===-1&&(im.src||'').toLowerCase().indexOf(f)===-1)continue; images.push({src:im.src,alt:alt,quality:(im.naturalWidth||0)+'x'+(im.naturalHeight||0)}); }
              var ms=document.querySelectorAll('video,audio');
              for(var k=0;k<ms.length&&media.length<40;k++){ var m=ms[k]; media.push({tag:m.tagName.toLowerCase(),src:m.currentSrc||m.src||'',quality:(m.videoWidth?m.videoWidth+'x'+m.videoHeight:'audio'),duration:isFinite(m.duration)?Math.round(m.duration):null}); }
              return JSON.stringify({links:links,images:images,media:media});
            })();
        """.trimIndent()
        return runCatching { JSONObject(AiToolHelpers.evalJs(wv, script)).put("engine", "webview") }.getOrElse { JSONObject().put("engine", "webview") }
    }

    suspend fun readPdfOrCanvas(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val tabId = args.optString("tabId").ifBlank { null }
        val maxChars = args.optInt("maxChars", 15_000).coerceIn(200, 15_000)
        val tab = AiToolHelpers.guardTab(tabId)
        val wv = AiBrowserBridge.webViewFor(tab.id)
        val obj = if (wv == null) {
            val geckoRaw = com.jestk.browser.ai.AiGeckoBridgeHost.sendDomAction(
                tabId = tab.id,
                action = "read_pdf_or_canvas",
                payload = JSONObject().put("maxChars", maxChars),
            ).getOrElse { err ->
                throw ToolExecutionException(AiGeckoToolDispatch.classifyError(err, "gecko_bridge_unavailable"), "GeckoView PDF/canvas read failed: ${err.message}")
            }
            runCatching { JSONObject(geckoRaw).put("engine", "geckoview") }.getOrElse { JSONObject() }
        } else {
            AiToolHelpers.guardSensitiveAndChallenge(wv, tab.id)
            val script = """
                (function(){
                  var isPdf=(document.contentType==='application/pdf')||/\.pdf(\?|$)/i.test(location.href);
                  var canvases=document.querySelectorAll('canvas').length;
                  var textLayer=document.querySelector('.textLayer, .pdfViewer');
                  if(textLayer&&textLayer.innerText){ return JSON.stringify({supported:true,kind:'pdf_text_layer',text:textLayer.innerText.slice(0,$maxChars)}); }
                  if(isPdf||canvases>0){ return JSON.stringify({supported:false,kind:isPdf?'pdf':'canvas',canvases:canvases}); }
                  return JSON.stringify({supported:false,kind:'none',canvases:0});
                })();
            """.trimIndent()
            runCatching { JSONObject(AiToolHelpers.evalJs(wv, script)).put("engine", "webview") }.getOrElse { JSONObject() }
        }
        if (!obj.optBoolean("supported", false)) {
            val kind = obj.optString("kind")
            val code = if (kind == "pdf") "pdf_not_supported" else "not_supported"
            val msg = if (kind == "pdf") {
                "PDF has no readable text layer; open it in a PDF viewer"
            } else {
                "No readable PDF text layer or canvas text available ($kind)"
            }
            throw ToolExecutionException(code, msg)
        }
        return obj
    }

    suspend fun getPageDiff(@Suppress("UNUSED_PARAMETER") rawId: Any?, args: JSONObject): JSONObject {
        val tabId = args.optString("tabId").ifBlank { AiBrowserBridge.activeTab()?.id.orEmpty() }
        if (tabId.isBlank()) throw ToolExecutionException("tab_missing", "No active tab")
        val tab = AiToolHelpers.guardTab(tabId)
        val wv = AiBrowserBridge.webViewFor(tab.id)
        val engine: String
        val currentText = if (wv != null) {
            engine = "webview"
            AiToolHelpers.guardSensitiveAndChallenge(wv, tab.id)
            AiToolHelpers.evalJs(wv, "(function(){return (document.body&&document.body.innerText||'').slice(0,20000);})();")
        } else {
            engine = "geckoview"
            val geckoRaw = com.jestk.browser.ai.AiGeckoBridgeHost.sendDomAction(
                tabId = tab.id,
                action = "page_summary",
                payload = JSONObject().put("maxTextLength", FULL_PAGE_MAX_CHARS),
            ).getOrElse { err ->
                throw ToolExecutionException("gecko_bridge_unavailable", "GeckoView bridge unavailable: ${err.message}")
            }
            runCatching { JSONObject(geckoRaw).optString("text") }.getOrElse { geckoRaw }.take(FULL_PAGE_MAX_CHARS)
        }
        val prev = AiToolHelpers.saveSnapshot(tab.id, currentText)
        if (prev == null) {
            return JSONObject().put("hasPrevious", false).put("addedLines", JSONArray()).put("removedLines", JSONArray()).put("engine", engine)
        }
        val prevLines = prev.lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val currLines = currentText.lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val added = JSONArray().apply { (currLines - prevLines).take(100).forEach(::put) }
        val removed = JSONArray().apply { (prevLines - currLines).take(100).forEach(::put) }
        return JSONObject().put("hasPrevious", true).put("addedLines", added).put("removedLines", removed).put("engine", engine)
    }
}
