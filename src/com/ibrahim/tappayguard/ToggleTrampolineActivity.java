package com.ibrahim.tappayguard;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

/**
 * Zero-flicker translucent activity for 100% reliable one-tap toggles
 * from Home Screen widgets and notification actions on Honor MagicOS.
 */
public class ToggleTrampolineActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        overridePendingTransition(0, 0);

        String action = getIntent() != null ? getIntent().getAction() : PayModeController.ACTION_TOGGLE;
        PayModeController.ToggleResult res;

        if (!PayModeController.hasWritePermission(this)) {
            Toast.makeText(this, Lang.t(this,
                    "محتاج تفعيل صلاحية التطبيق الأول",
                    "Please activate app permissions first"), Toast.LENGTH_LONG).show();
            Intent openMain = new Intent(this, MainActivity.class);
            openMain.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(openMain);
            finish();
            overridePendingTransition(0, 0);
            return;
        }

        if (PayModeController.ACTION_RESTORE.equals(action)) {
            res = PayModeController.exitPayMode(this);
        } else {
            res = PayModeController.toggle(this);
        }

        Toast.makeText(this, res.message, res.hasRemaining ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();

        if (res.ok && res.payModeNow && !res.hasRemaining
                && PayModeController.prefs(this).getBoolean(PayModeController.KEY_OPT_AUTO_LAUNCH, false)) {
            // Brief settle delay so Android finishes tearing down Dev Options / Accessibility before Tap Pay starts checking
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                PayModeController.launchTargetAppIfConfigured(getApplicationContext());
                finish();
                overridePendingTransition(0, 0);
            }, 250);
        } else {
            finish();
            overridePendingTransition(0, 0);
        }
    }
}
