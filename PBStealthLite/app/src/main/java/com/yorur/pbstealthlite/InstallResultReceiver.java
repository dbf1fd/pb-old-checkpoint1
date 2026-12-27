package com.yorur.pbstealthlite;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

public final class InstallResultReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        try {
            int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            String msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            if (status == PackageInstaller.STATUS_SUCCESS) {
                Toast.makeText(context, "ติดตั้งอัปเดตแล้ว", Toast.LENGTH_LONG).show();
            } else if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Toast.makeText(context, "ติดตั้งไม่สำเร็จ: " + (msg == null ? ("code " + status) : msg), Toast.LENGTH_LONG).show();
            }
        } catch (Throwable ignored) {}
    }
}
