package com.yorur.pbstealthlite;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONObject;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.WebExtension;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/* App <-> payload channel.

   Verified against org.mozilla.geckoview:geckoview:162.0.20261214154921 (javap on the AAR):
     public interface WebExtension$MessageDelegate {
         GeckoResult<Object> onMessage(String, Object, MessageSender);   // default
         void onConnect(WebExtension$Port);                              // default
     }
     public class WebExtension$Port {
         public void postMessage(org.json.JSONObject);   // JSONObject only, no Map/String
         public void setDelegate(WebExtension$PortDelegate);
         public void disconnect();
         public final String name; public final MessageSender sender;
     }
     public interface WebExtension$PortDelegate {
         void onPortMessage(Object, WebExtension$Port);  // default
         void onDisconnect(WebExtension$Port);           // default
     }
   The extension binds to us through browser.runtime.connectNative(NATIVE_APP) plus
   WebExtension.setMessageDelegate(delegate, NATIVE_APP) at install time, so the manifest
   needs "nativeMessaging" + "geckoViewAddins"/"geckoViewAddons".

   Inbound JSON from the payload (report()/reportStatus() in background.js):
     {"type":"status","code":"guard_patched|guard_unverified|guard_pattern_missing|
                              webrequest_unavailable|filter_unavailable|filter_error|
                              probe_error|probe_unavailable|page_ready|ac_error", ...}
     {"type":"ac_state","mode":"observe|shield","conns":n,"drops":n,"wrapped":n,
                        "kinds":{...},"beatOp":9007,...}
     {"type":"ctrl","onceDone":bool,"nrOnceDone":bool,...}
     {"type":"guard","msg":"slotCore-<hash>.js"}          (iOS prelude path, harmless here)
     {"type":"frame"|"aim"}                               (pro payload only; ignored here)
   Outbound, consumed by applyGuardPolicy()/applyCtrlConfig() in background.js:
     {"type":"guard_policy","file":...,"sha256":...,"guard_gate":...,"shield_mode":...,"shield_ops":{...}}
     {"type":"ctrl_config", hold/tap state + nrMs1/2/3 + fireGun...}
     {"type":"fps_config","unlock":bool}
     {"type":"browsing_data_clear","hostnames":["shootingpoint.xyz"]}   (SiteData request)

   Messages produced before the port opens are queued (max 32) and flushed on connect. */
public final class Bridge implements WebExtension.MessageDelegate {
    private static final String TAG = "PBS_BRIDGE";

    /** Must equal NATIVE_APP in payload-macro/src-readable/background.js. */
    public static final String NATIVE_APP = "pbgecko";

    public interface Listener {
        void onBridgeMessage(String type, JSONObject message);
        void onBridgeConnected();
        void onBridgeDisconnected();
    }

    public interface BootProvider { String buildBootCode() throws Exception; }
    private volatile BootProvider bootProvider;
    private volatile WebExtension.Port port;
    private volatile WebExtension.Port loaderPort;
    private final List<Listener> listeners = new ArrayList<>();
    private final ArrayDeque<JSONObject> pending = new ArrayDeque<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private long lastStatusLog;

    public void addListener(Listener l) {
        synchronized (listeners) {
            if (l != null && !listeners.contains(l)) listeners.add(l);
        }
    }

    public boolean isConnected() {
        return port != null;
    }

    public void setBootProvider(BootProvider p) {
        bootProvider = p;
    }

    /** Fire and forget; buffered while the extension has not opened its port yet. */
    public void send(JSONObject message) {
        if (message == null) return;
        final WebExtension.Port p = port;
        if (p == null) {
            synchronized (pending) {
                pending.addLast(message);
                while (pending.size() > 32) pending.pollFirst();
            }
            return;
        }
        try {
            p.postMessage(message);
        } catch (Throwable t) {
            Log.w(TAG, "postMessage failed: " + t.getClass().getSimpleName());
        }
    }

    /* -------------------------------------------------- MessageDelegate (162 API) */

    @Override
    public void onConnect(final WebExtension.Port connectedPort) {
        Log.i(TAG, "port connected name=" + safeName(connectedPort));
        try {
            connectedPort.setDelegate(new WebExtension.PortDelegate() {
                @Override public void onPortMessage(final Object message, final WebExtension.Port from) {
                    handlePortMessage(from, message);
                }
                @Override public void onDisconnect(final WebExtension.Port gone) {
                    if (port == gone) {
                        port = null;
                        Log.i(TAG, "payload port disconnected");
                        main.post(() -> notifyDisconnected());
                    }
                    if (loaderPort == gone) loaderPort = null;
                }
            });
        } catch (Throwable t) {
            Log.w(TAG, "setDelegate failed: " + t.getClass().getSimpleName());
        }
        // Loader sends pb_boot/pb_hello immediately; if no boot message arrives shortly, treat as payload port.
        main.postDelayed(() -> {
            if (loaderPort != connectedPort && port == null) promotePayload(connectedPort);
        }, 500);
    }

    private void promotePayload(WebExtension.Port p) {
        if (p == null || loaderPort == p || port == p) return;
        port = p;
        synchronized (pending) {
            for (JSONObject m : pending) {
                try { p.postMessage(m); } catch (Throwable ignored) {}
            }
            pending.clear();
        }
        main.post(this::notifyConnected);
    }

    private void handlePortMessage(WebExtension.Port from, Object message) {
        JSONObject o = toJson(message);
        if (o == null) return;
        String type = o.optString("type", "");
        if ("pb_boot".equals(type)) {
            loaderPort = from;
            if (port == from) port = null;
            try {
                String code = bootProvider != null ? bootProvider.buildBootCode() : "";
                JSONObject reply = new JSONObject();
                reply.put("type", "pb_boot");
                if (code == null || code.isEmpty()) reply.put("error", "payload_not_loaded");
                else reply.put("code", code);
                from.postMessage(reply);
            } catch (Throwable t) {
                Log.w(TAG, "pb_boot failed: " + t.getClass().getSimpleName());
                try { from.disconnect(); } catch (Throwable ignored) {}
            }
            return;
        }
        if ("pb_hello".equals(type)) {
            loaderPort = from;
            if (port == from) port = null;
            try {
                JSONObject reply = new JSONObject();
                reply.put("type", "pb_hello_ack");
                from.postMessage(reply);
            } catch (Throwable ignored) {}
            return;
        }
        if (loaderPort == from) return;
        if (port == null) promotePayload(from);
        if (port == from) dispatchObject(o);
    }

    private JSONObject toJson(Object message) {
        try {
            if (message instanceof JSONObject) return (JSONObject) message;
            if (message instanceof String) return new JSONObject((String) message);
            if (message instanceof java.util.Map) return new JSONObject((java.util.Map<?, ?>) message);
        } catch (Throwable t) {
            Log.w(TAG, "bad bridge message: " + t.getClass().getSimpleName());
        }
        return null;
    }

    /** runtime.sendMessage traffic from the extension (content.js handshake lands here too). */
    @Override
    public GeckoResult<Object> onMessage(final String extensionId, final Object message,
                                         final WebExtension.MessageSender sender) {
        JSONObject o = toJson(message);
        if (o != null) dispatchObject(o);
        return null;
    }

    private String safeName(WebExtension.Port p) {
        try { return p == null || p.name == null ? "?" : p.name; } catch (Throwable t) { return "?"; }
    }

    private void notifyConnected() {
        synchronized (listeners) {
            for (Listener l : new ArrayList<>(listeners)) {
                try { l.onBridgeConnected(); } catch (Throwable ignored) {}
            }
        }
    }

    private void notifyDisconnected() {
        synchronized (listeners) {
            for (Listener l : new ArrayList<>(listeners)) {
                try { l.onBridgeDisconnected(); } catch (Throwable ignored) {}
            }
        }
    }

    private void dispatchObject(JSONObject o) {
        if (o == null) return;
        final String type = o.optString("type", "");
        if (type.isEmpty()) return;
        if ("status".equals(type) || "diag".equals(type)) {
            long now = System.currentTimeMillis();
            if (now - lastStatusLog > 400) {
                lastStatusLog = now;
                Log.i(TAG, type + " " + o.optString("code", o.optString("msg", "")).trim());
            }
        }
        final JSONObject msg = o;
        main.post(() -> {
            synchronized (listeners) {
                for (Listener l : new ArrayList<>(listeners)) {
                    try { l.onBridgeMessage(type, msg); } catch (Throwable ignored) {}
                }
            }
        });
    }

    /** Debug helper: enumerate the keys the payload actually receives (never logs values). */
    public static String keys(JSONObject o) {
        if (o == null) return "-";
        StringBuilder sb = new StringBuilder();
        Iterator<String> it = o.keys();
        while (it.hasNext() && sb.length() < 200) { sb.append(it.next()).append(','); }
        return sb.toString();
    }
}