package com.yorur.rogmacro;

import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Handles the 6-digit Wireless Debugging pairing code entered directly from the notification
 * while the user is looking at Settings -> Wireless Debugging -> Pair device with pairing code.
 */
public class WirelessPairReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !WirelessAdbActivator.ACTION_SUBMIT_PAIR.equals(intent.getAction())) return;
        Bundle remote = RemoteInput.getResultsFromIntent(intent);
        if (remote == null) return;
        CharSequence cs = remote.getCharSequence(WirelessAdbActivator.KEY_PAIR_CODE);
        String code = cs == null ? "" : cs.toString().trim();
        String host = intent.getStringExtra(WirelessAdbActivator.EXTRA_HOST);
        int port = intent.getIntExtra(WirelessAdbActivator.EXTRA_PORT, -1);

        Toast.makeText(context, "กำลังจับคู่ Wireless Debugging...", Toast.LENGTH_SHORT).show();
        WirelessAdbActivator.pairAndStartBridge(context, host, port, code, null);
    }
}
