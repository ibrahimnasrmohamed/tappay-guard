package com.ibrahim.tappayguard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

public class AutoRestoreReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!PayModeController.isPayModeActive(context)) {
            return;
        }
        PayModeController.appendLog(context, Lang.t(context,
                "انتهى مؤقّت الرجوع التلقائي — جاري استرجاع الإعدادات",
                "Auto-restore timer ended — restoring settings"));
        PayModeController.ToggleResult res = PayModeController.exitPayMode(context);
        try {
            Toast.makeText(context.getApplicationContext(),
                    Lang.t(context, "انتهى المؤقّت — ", "Timer finished — ") + res.message, Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) {
        }
    }
}
