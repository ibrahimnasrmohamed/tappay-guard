package com.ibrahim.tappayguard;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

public class PayModeTileService extends TileService {

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        if (isLocked()) {
            unlockAndRun(this::performToggle);
        } else {
            performToggle();
        }
    }

    private void performToggle() {
        if (!PayModeController.hasWritePermission(this)) {
            Toast.makeText(this, "محتاج تفعيل صلاحية WRITE_SECURE_SETTINGS الأول", Toast.LENGTH_LONG).show();
            Intent openMain = new Intent(this, MainActivity.class);
            openMain.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            if (Build.VERSION.SDK_INT >= 34) {
                PendingIntent pi = PendingIntent.getActivity(
                        this,
                        3001,
                        openMain,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );
                startActivityAndCollapse(pi);
            } else {
                startActivityAndCollapse(openMain);
            }
            return;
        }

        PayModeController.ToggleResult res = PayModeController.toggle(this);
        updateTile();
        Toast.makeText(this, res.message, res.hasRemaining ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();

        if (res.ok && res.payModeNow && !res.hasRemaining
                && PayModeController.prefs(this).getBoolean(PayModeController.KEY_OPT_AUTO_LAUNCH, false)) {
            new Handler(Looper.getMainLooper()).postDelayed(() ->
                    PayModeController.launchTargetAppIfConfigured(getApplicationContext()), 250);
        }
    }

    private void updateTile() {
        Tile tile = getQsTile();
        if (tile == null) {
            return;
        }
        boolean payMode = PayModeController.isPayModeActive(this);
        tile.setState(payMode ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setLabel(payMode
                ? Lang.t(this, "جاهز للدفع ✓", "Pay Ready ✓")
                : Lang.t(this, "وضع الدفع", "Pay Mode"));
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            tile.setSubtitle(payMode
                    ? Lang.t(this, "دوس للرجوع", "Tap to restore")
                    : Lang.t(this, "اقفل الكل", "Disable all"));
        }
        tile.updateTile();
    }
}
