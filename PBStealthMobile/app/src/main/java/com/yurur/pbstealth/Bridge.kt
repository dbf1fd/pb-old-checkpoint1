package com.yurur.pbstealth

import android.util.Log
import org.json.JSONObject
import org.mozilla.geckoview.WebExtension

/* App side of pb_bridge. content.js does browser.runtime.connect({name:"pb_bridge"});
   GeckoView delivers the Port via MessageDelegate.onConnect (registered with origin
   "pb_bridge" on BOTH the WebExtension and the session's WebExtensionController).
   Frames arrive via PortDelegate.onPortMessage; cfg/aim go back via port.postMessage. */
class Bridge(private val onFrame: (String) -> Unit, private val onDiag: (String) -> Unit) :
    WebExtension.MessageDelegate, WebExtension.PortDelegate {
    companion object { const val TAG = "PBS_BRIDGE" }
    @Volatile private var port: WebExtension.Port? = null

    override fun onConnect(p: WebExtension.Port) {
        Log.i(TAG, "bridge connected: ${p.name}")
        port = p; p.setDelegate(this)
    }

    override fun onPortMessage(message: Any, p: WebExtension.Port) {
        val o = message as? JSONObject ?: return
        when (o.optString("type")) {
            "frame" -> onFrame(o.optString("data"))
            "diag" -> { Log.i(TAG, "page: ${o.optString("msg")}"); onDiag(o.optString("msg")) }
            "safe_stop" -> { Log.e(TAG, "SAFE_STOP ${o.optString("msg")}"); onDiag("SAFE_STOP " + o.optString("msg")) }
        }
    }

    override fun onDisconnect(p: WebExtension.Port) { if (port === p) { Log.i(TAG, "bridge gone"); port = null } }

    fun sendCfg(cfg: JSONObject) {
        val p = port ?: return
        try {
            val m = JSONObject().put("type", "cfg")
            for (k in cfg.keys()) m.put(k, cfg.get(k))
            p.postMessage(m)
        } catch (e: Exception) { Log.e(TAG, "cfg: ${e.message}") }
    }
}
