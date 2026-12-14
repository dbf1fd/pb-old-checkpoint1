package com.yurur.pbstealth

import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.Process
import android.util.Base64
import android.util.Log
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicInteger

/* Minimal CDP client over webview_devtools_remote (same-process WebView).
   Hand-rolled WebSocket framing like PB Mobile's D — no libraries needed. */
class Cdp {
    companion object { const val TAG = "PBS_CDP" }

    private var sock: LocalSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null
    private val ids = AtomicInteger(1)
    var connected = false; private set
    /* the player map never becomes a page global: we keep its CDP objectId and
       run the reader as callFunctionOn(objectId=map) — `this` = the map, exactly
       like PB Mobile's reader. Page-side trace: none. */
    var pmapId: String? = null; private set

    private fun socketName() = "webview_devtools_remote_${Process.myPid()}"

    /* discover the target page's ws URL via /json */
    fun connect(): Boolean {
        /* Chromium's devtools server accepts with backlog ~1; a queued attempt
           returns EAGAIN to the next caller, so hammer it briefly instead of
           failing the whole attempt */
        repeat(40) { attempt ->
            var s: LocalSocket? = null
            try {
                s = LocalSocket()
                s.connect(LocalSocketAddress(socketName(), LocalSocketAddress.Namespace.ABSTRACT))
                s.soTimeout = 1000   /* ms! a 4 ms timeout reads /json as "Try again" */
                sock = s; input = s.inputStream; output = s.outputStream
                /* short-lived HTTP over the same socket: list targets, pick the page */
                val req = "GET /json HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n"
                output!!.write(req.toByteArray(Charsets.US_ASCII)); output!!.flush()
                val buf = StringBuilder()
                input?.let { inp ->
                    /* the socket surfaces mid-read EAGAINs; keep pulling until the
                       body contains the field we need (or ~2s passes) */
                    repeat(20) {
                        try { while (true) { val c = inp.read(); if (c < 0) return@repeat; buf.append(c.toChar()) } }
                        catch (eRead: java.io.IOException) { /* end of current burst */ }
                        if (buf.contains("webSocketDebuggerUrl")) return@let
                        try { Thread.sleep(100) } catch (eS: InterruptedException) { return@let }
                    }
                }
                val body = buf.toString()
                /* pick the target whose url is the game site (pretty-printed /json) */
                var wsUrl: String? = null
                var idx = body.indexOf("webSocketDebuggerUrl")
                while (idx >= 0) {
                    val ctx = body.substring(maxOf(0, idx - 400), idx)
                    val colon = body.indexOf(':', idx)
                    val q1 = body.indexOf('"', colon)
                    val q2 = body.indexOf('"', q1 + 1)
                    if ("shootingpoint" in ctx && colon > idx && q1 > colon && q2 > q1) {
                        wsUrl = body.substring(q1 + 1, q2); break
                    }
                    idx = body.indexOf("webSocketDebuggerUrl", idx + 1)
                }
                if (wsUrl == null && body.contains("webSocketDebuggerUrl")) {
                    /* fallback: first page target */
                    val colon = body.indexOf(':', body.indexOf("webSocketDebuggerUrl"))
                    val q1 = body.indexOf('"', colon); val q2 = body.indexOf('"', q1 + 1)
                    if (q1 > colon && q2 > q1) wsUrl = body.substring(q1 + 1, q2)
                }
                if (wsUrl == null) { Log.e(TAG, "no target: ${body.take(200)}"); return false }
                return handshake(wsUrl)
            } catch (e: Exception) {
                try { s?.close() } catch (e2: Exception) {}   /* leaked pending sockets fill the backlog -> EAGAIN forever */
                if (attempt % 10 == 0) Log.e(TAG, "connect retry $attempt: ${e.message}")
                try { Thread.sleep(40) } catch (e2: InterruptedException) { return false }
            }
        }
        return false
    }

    private fun handshake(url: String): Boolean {
        return try {
            val path = url.substringAfter("localhost", url)
            val key = ByteArray(16).also { SecureRandom().nextBytes(it) }
            output!!.write(("GET $path HTTP/1.1\r\nHost: localhost\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: " +
                Base64.encodeToString(key, Base64.NO_WRAP) + "\r\nSec-WebSocket-Version: 13\r\n\r\n").toByteArray(Charsets.US_ASCII))
            output!!.flush()
            val head = StringBuilder()
            while (!head.endsWith("\r\n\r\n")) { val c = hRead(); if (c < 0) return false; head.append(c.toChar()) }
            val ok = head.contains("101")
            connected = ok
            if (ok) { sock!!.soTimeout = 100 }
            Log.i(TAG, "handshake: ${head.toString().substringBefore("\r\n")} ok=$ok")
            ok
        } catch (e: Exception) { Log.e(TAG, "handshake: ${e.message}"); false }
    }

    private fun hRead(): Int {
        val end = System.currentTimeMillis() + 3000
        while (System.currentTimeMillis() < end) {
            try { return input!!.read() } catch (e: Exception) { /* SO_TIMEOUT loop */ }
        }
        return -1
    }

    fun send(method: String, params: String): Int {
        return try {
            val id = ids.getAndIncrement()
            val msg = JSONObject().put("id", id).put("method", method).put("params", JSONObject(params))
            wsWrite(msg.toString()); id
        } catch (e: Exception) { -1 }
    }

    fun eval(expr: String, timeoutMs: Int = 600): String {
        val id = send("Runtime.evaluate", JSONObject().put("expression", expr).put("returnByValue", true).put("silent", true).toString())
        if (id < 0) return ""
        val r = awaitResult(id, timeoutMs)?.optJSONObject("result")?.optJSONObject("result") ?: return ""
        if (r.optString("subtype") == "error") return "JSERR " + r.optString("description", "")
        return r.optString("value", "")
    }

    /* wait for the response frame whose id matches; null on timeout */
    private fun awaitResult(id: Int, timeoutMs: Int): JSONObject? {
        val end = System.currentTimeMillis() + timeoutMs
        var pending = StringBuilder()
        while (System.currentTimeMillis() < end) {
            val frame = wsReadFrame(pending)
            if (frame == null) { pending = StringBuilder(); continue }
            val obj = try { JSONObject(frame) } catch (e: Exception) { continue }
            if (obj.optInt("id") == id) return obj
        }
        return null
    }

    /* ---- websocket framing (client -> no mask required? must mask; server -> unmasked) ---- */
    private fun wsWrite(text: String) {
        val payload = text.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        out.write(0x81)
        when {
            payload.size < 126 -> out.write(payload.size or 0x80)
            payload.size < 65536 -> { out.write(126 or 0x80); out.write(payload.size shr 8); out.write(payload.size and 0xFF) }
            else -> { out.write(127 or 0x80); for (sh in 56 downTo 0 step 8) out.write((payload.size.toLong() shr sh).toInt() and 0xFF) }
        }
        val mask = ByteArray(4).also { SecureRandom().nextBytes(it) }
        out.write(mask)
        for (i in payload.indices) out.write(payload[i].toInt() xor mask[i and 3].toInt())
        output!!.write(out.toByteArray()); output!!.flush()
    }

    /* Read one text frame. pending: leftover bytes from a previous partial frame. */
    private fun wsReadFrame(pending: StringBuilder): String? {
        val inp = input ?: return null
        /* ensure at least 2 header bytes */
        while (pending.length < 2) { val c = tryInp(inp, pending) ?: return null }
        val h1 = pending[0].code; val h2 = pending[1].code
        if ((h2 and 0x80) != 0) { close(); return null } // masked server frame = wrong
        val opcode = h1 and 0x0F
        var len = (h2 and 0x7F).toLong(); var hdr = 2
        if (len == 126L) { while (pending.length < 4) { tryInp(inp, pending) ?: return null }; len = (((pending[2].code and 0xFF) shl 8) or (pending[3].code and 0xFF)).toLong(); hdr = 4 }
        else if (len == 127L) { while (pending.length < 10) { tryInp(inp, pending) ?: return null }; len = 0L; for (i in 4..9) len = (len shl 8) or (pending[i].code and 0xFF).toLong(); hdr = 10 }
        while (pending.length < hdr + len) { tryInp(inp, pending) ?: return null }
        val payload = pending.substring(hdr, hdr + len.toInt())
        pending.delete(0, hdr + len.toInt())
        return when (opcode) {
            1 -> payload
            8 -> { close(); null }                       // close
            9 -> { wsWrite(payload); null }              // ping -> pong (masked write)
            else -> null
        }
    }

    private fun tryInp(inp: InputStream, pending: StringBuilder): Boolean? {
        return try {
            val c = inp.read()
            if (c < 0) null else { pending.append(c.toChar()); true }
        } catch (e: Exception) { null }
    }

    fun close() {
        try { sock?.close() } catch (e: Exception) {}
        sock = null; input = null; output = null; connected = false
    }

    /* One-shot Runtime.queryObjects sweep, PB Mobile's selector verbatim: size
       filter, ONE value per map, `in` (has-trap) shape checks instead of property
       gets. The guard's bait maps are Proxy values — our old selector did 4 GETs
       per value x 6 values per map and tripped every honeypot; `in` never reads.
       shortcut: no symbol-based discovery, upgrade if sweep ever misses the map */
    fun discoverPmap(): Boolean {
        val protoId = evalRaw("Map.prototype") ?: return false
        val qr = send("Runtime.queryObjects", JSONObject().put("prototypeObjectId", protoId).toString())
        if (qr < 0) return false
        val oid = awaitResult(qr, 8000)?.optJSONObject("result")?.optJSONObject("objects")?.optString("objectId")
            ?: return false
        if (oid.isEmpty()) return false
        val scan = send("Runtime.callFunctionOn", JSONObject()
            .put("objectId", oid)
            /* returns the map itself, not a string: no returnByValue, we want its objectId */
            .put("functionDeclaration", "function(){ const pmaps=[],smaps=[];for(const m of this){if(!m||m.size<1||m.size>64)continue;const v=m.values().next().value;if(!v||typeof v!=='object')continue;if('visual' in v&&'team' in v&&'hp' in v&&'alive' in v)pmaps.push(m);else if('local' in v&&'team' in v&&'kills' in v)smaps.push(m);}let cs=null;if(smaps.length){for(let i=smaps.length-1;i>=0;i--){for(const sv of smaps[i].values()){if(sv&&sv.local===true&&(sv.team===0||sv.team===1)){cs=smaps[i];break;}}if(cs)break;}if(!cs)cs=smaps[smaps.length-1];}try{globalThis[Symbol.for('pb.pmap.smap')]=cs;}catch(e){}if(!pmaps.length)return null;for(let i=pmaps.length-1;i>=0;i--){const v=pmaps[i].values().next().value;if(v&&v.visual&&v.visual.root&&v.visual.root.parent)return pmaps[i];}return pmaps[pmaps.length-1];}")
            .put("returnByValue", false).toString())
        if (scan < 0) return false
        val found = awaitResult(scan, 8000)?.optJSONObject("result")?.optJSONObject("result")?.optString("objectId")
        pmapId = found?.takeIf { it.isNotEmpty() }
        Log.i(TAG, "pmap: " + (pmapId?.let { "objectId held" } ?: "not found"))
        return pmapId != null
    }

    /* run the frame reader with the map as `this` — the only per-frame CDP call */
    fun evalReader(fn: String, timeoutMs: Int = 600): String {
        val oid = pmapId ?: return ""
        val id = send("Runtime.callFunctionOn", JSONObject()
            .put("objectId", oid)
            .put("functionDeclaration", fn)
            .put("returnByValue", true).toString())
        if (id < 0) return ""
        val obj = awaitResult(id, timeoutMs) ?: return ""
        val r = obj.optJSONObject("result")?.optJSONObject("result") ?: return ""
        if (r.optString("subtype") == "error") return "JSERR " + r.optString("description", "")
        return r.optString("value", "")
    }

    /* evaluate without returnByValue — returns the result object's objectId */
    private fun evalRaw(expr: String): String? {
        val id = send("Runtime.evaluate", JSONObject().put("expression", expr).put("returnByValue", false).toString())
        if (id < 0) return null
        return awaitResult(id, 5000)?.optJSONObject("result")?.optJSONObject("result")?.optString("objectId")
    }

}
