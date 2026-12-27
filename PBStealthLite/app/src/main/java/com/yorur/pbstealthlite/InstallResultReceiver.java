package com.yorur.pbstealthlite;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.widget.Toast;

public final class InstallResultReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        try {
            int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            String msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent prompt = null;
                if (Build.VERSION.SDK_INT >= 33) prompt = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class);
                else prompt = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if (prompt != null) {
                    prompt.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(prompt);
                }
            } else if (status == PackageInstaller.STATUS_SUCCESS) {
                Toast.makeText(context, "ติดตั้งอัปเดตแล้ว", Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(context, "ติดตั้งไม่สำเร็จ: " + (msg == null ? ("code " + status) : msg), Toast.LENGTH_LONG).show();
            }
        } catch (Throwable ignored) {}
    }
}
