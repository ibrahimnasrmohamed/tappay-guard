package com.ibrahim.tappayguard;

import android.Manifest;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity implements ShizukuBridge.Listener {

    private static final String ADB_COMMAND =
            "adb shell pm grant com.ibrahim.tappayguard android.permission.WRITE_SECURE_SETTINGS";
    private static final String SHIZUKU_DOWNLOAD_URL = "https://shizuku.rikka.app/download/";
    private static final int REQ_NOTIF = 101;
    private static final int REQ_SHIZUKU = 202;
    private static final int REQ_SHIZUKU_BH = 203;

    private Button btnTopActivate;
    private LinearLayout cardPermission;
    private TextView tvPermTitle;
    private TextView tvPermDesc;
    private Button btnWirelessActivate;
    private Button btnShizukuGrant;

    private TextView tvModeBadge;
    private TextView tvNfcBadge;
    private TextView tvModeDesc;
    private TextView tvTimerLive;
    private Button btnMainToggle;
    private Button btnEnforceLock;

    private LinearLayout containerBankApps;
    private CheckBox cbAutoLaunch;

    private Button btnTimer0;
    private Button btnTimer3;
    private Button btnTimer5;
    private Button btnTimer15;

    private CheckBox cbDev;
    private CheckBox cbAdb;
    private CheckBox cbAdbWifi;
    private CheckBox cbAcc;

    private TextView tvStatusDev;
    private TextView tvStatusAdb;
    private TextView tvStatusAdbWifi;
    private TextView tvStatusAcc;
    private TextView tvSavedHint;

    private boolean bindingChecks = false;
    private boolean pendingAutoGrant = false;
    private boolean pendingBatteryHealth = false;
    private boolean autoGrantRunning = false;
    private boolean batteryHealthRunning = false;
    private boolean manualShowPermCard = false;
    private String lastAutoTriedClipCode = "";

    private final BroadcastReceiver wirelessStatusReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            boolean granted = intent.getBooleanExtra(WirelessPairingService.EXTRA_GRANTED, false);
            if (granted) {
                manualShowPermCard = false;
            }
            refreshUi();
        }
    };

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable timerTicker = new Runnable() {
        @Override
        public void run() {
            updateTimerLiveText();
            if (PayModeController.isPayModeActive(MainActivity.this)
                    && PayModeController.getRestoreAtMs(MainActivity.this) > 0L) {
                uiHandler.postDelayed(this, 1000);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        applyDarkSystemBars();
        ShizukuBridge.addListener(this);

        btnTopActivate = findViewById(R.id.btn_top_activate);
        Button btnTopBattery = findViewById(R.id.btn_top_battery);
        Button btnTopGuide = findViewById(R.id.btn_top_guide);
        Button btnTopLog = findViewById(R.id.btn_top_log);

        cardPermission = findViewById(R.id.card_permission);
        tvPermTitle = findViewById(R.id.tv_perm_title);
        tvPermDesc = findViewById(R.id.tv_perm_desc);
        btnWirelessActivate = findViewById(R.id.btn_wireless_activate);
        btnShizukuGrant = findViewById(R.id.btn_shizuku_grant);
        Button btnManualPair = findViewById(R.id.btn_manual_pair);
        Button btnToggleAdb = findViewById(R.id.btn_toggle_adb_fallback);
        LinearLayout layoutAdbFallback = findViewById(R.id.layout_adb_fallback);
        Button btnCopyAdb = findViewById(R.id.btn_copy_adb);

        tvModeBadge = findViewById(R.id.tv_mode_badge);
        tvNfcBadge = findViewById(R.id.tv_nfc_badge);
        tvModeDesc = findViewById(R.id.tv_mode_desc);
        tvTimerLive = findViewById(R.id.tv_timer_live);
        btnMainToggle = findViewById(R.id.btn_main_toggle);
        btnEnforceLock = findViewById(R.id.btn_enforce_lock);

        containerBankApps = findViewById(R.id.container_bank_apps);
        TextView tvManageBanks = findViewById(R.id.tv_manage_banks);
        cbAutoLaunch = findViewById(R.id.cb_auto_launch);

        btnTimer0 = findViewById(R.id.btn_timer_0);
        btnTimer3 = findViewById(R.id.btn_timer_3);
        btnTimer5 = findViewById(R.id.btn_timer_5);
        btnTimer15 = findViewById(R.id.btn_timer_15);

        cbDev = findViewById(R.id.cb_dev);
        cbAdb = findViewById(R.id.cb_adb);
        cbAdbWifi = findViewById(R.id.cb_adb_wifi);
        cbAcc = findViewById(R.id.cb_acc);

        tvStatusDev = findViewById(R.id.tv_status_dev);
        tvStatusAdb = findViewById(R.id.tv_status_adb);
        tvStatusAdbWifi = findViewById(R.id.tv_status_adb_wifi);
        tvStatusAcc = findViewById(R.id.tv_status_acc);
        tvSavedHint = findViewById(R.id.tv_saved_hint);

        Button btnPinWidget = findViewById(R.id.btn_pin_widget);

        // Top bar actions
        btnTopActivate.setOnClickListener(v -> {
            if (!PayModeController.hasWritePermission(this)) {
                startWirelessSelfActivation();
            } else {
                manualShowPermCard = !manualShowPermCard;
                refreshUi();
            }
        });
        btnTopBattery.setOnClickListener(v -> showBatteryHealthDialog());
        btnTopGuide.setOnClickListener(v -> showGuideDialog());
        btnTopLog.setOnClickListener(v -> showLogDialog());

        // Setup card actions
        btnWirelessActivate.setOnClickListener(v -> startWirelessSelfActivation());
        btnShizukuGrant.setOnClickListener(v -> onShizukuGrantClicked());
        btnManualPair.setOnClickListener(v -> showManualPairDialog());
        btnCopyAdb.setOnClickListener(v -> copyText("ADB Command", ADB_COMMAND, "اتنسخ أمر ADB"));
        btnToggleAdb.setOnClickListener(v -> {
            boolean show = layoutAdbFallback.getVisibility() != View.VISIBLE;
            layoutAdbFallback.setVisibility(show ? View.VISIBLE : View.GONE);
            btnToggleAdb.setText(show ? "كمبيوتر ▴" : "كمبيوتر ▾");
        });

        // NFC badge opens NFC settings on tap
        tvNfcBadge.setOnClickListener(v -> PayModeController.openNfcSettings(this));

        // Main actions
        btnMainToggle.setOnClickListener(v -> onToggleClicked());
        btnEnforceLock.setOnClickListener(v -> {
            PayModeController.ToggleResult res = PayModeController.enterPayMode(this, true);
            Toast.makeText(this, res.message, res.hasRemaining ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
            refreshUi();
        });

        // Bank picker
        tvManageBanks.setOnClickListener(v -> showMultiBankPicker());

        // Timer buttons (0, 3, 5, 15 minutes)
        btnTimer0.setOnClickListener(v -> selectTimer(0));
        btnTimer3.setOnClickListener(v -> selectTimer(3));
        btnTimer5.setOnClickListener(v -> selectTimer(5));
        btnTimer15.setOnClickListener(v -> selectTimer(15));

        // Checkboxes
        cbDev.setOnCheckedChangeListener((b, checked) -> saveOpt(PayModeController.KEY_OPT_DEV, checked));
        cbAdb.setOnCheckedChangeListener((b, checked) -> saveOpt(PayModeController.KEY_OPT_ADB, checked));
        cbAdbWifi.setOnCheckedChangeListener((b, checked) -> saveOpt(PayModeController.KEY_OPT_ADB_WIFI, checked));
        cbAcc.setOnCheckedChangeListener((b, checked) -> saveOpt(PayModeController.KEY_OPT_ACC, checked));
        cbAutoLaunch.setOnCheckedChangeListener((b, checked) -> saveOpt(PayModeController.KEY_OPT_AUTO_LAUNCH, checked));

        btnPinWidget.setOnClickListener(v -> requestPinWidget());

        maybeRequestNotificationPermission();

        IntentFilter wf = new IntentFilter(WirelessPairingService.ACTION_STATUS_BROADCAST);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(wirelessStatusReceiver, wf, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(wirelessStatusReceiver, wf);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshUi();
        PayModeController.refreshAllSurfaces(this);
        uiHandler.removeCallbacks(timerTicker);
        uiHandler.post(timerTicker);
        if (pendingAutoGrant && !PayModeController.hasWritePermission(this) && ShizukuBridge.isConnected()) {
            continueAutoGrantViaShizuku();
        }
        if (pendingBatteryHealth && ShizukuBridge.isConnected()) {
            continueBatteryHealthViaShizuku();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && !PayModeController.hasWritePermission(this) && WirelessPairingService.isRunning) {
            tryAutoPairFromClipboard();
        }
    }

    private String readSixDigitCodeFromClipboard() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) return "";
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return "";
            CharSequence cs = clip.getItemAt(0).coerceToText(this);
            if (cs == null) return "";
            String cleaned = cs.toString().replaceAll("\\s+", "");
            if (cleaned.matches("\\d{6}")) {
                return cleaned;
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private void tryAutoPairFromClipboard() {
        String code = readSixDigitCodeFromClipboard();
        if (code.isEmpty() || code.equals(lastAutoTriedClipCode)) {
            return;
        }
        int port = WirelessPairingService.latestPairingPort;
        if (port > 0) {
            lastAutoTriedClipCode = code;
            Toast.makeText(this, "لقطت الكود المنسوخ (" + code + ") — جاري الإقران والتفعيل تلقائياً...", Toast.LENGTH_LONG).show();
            triggerManualPair(port, code);
        } else {
            lastAutoTriedClipCode = code;
            Toast.makeText(this, "لقطت الكود المنسوخ (" + code + ") — أدخل البورت أو استخدم التقسيم/الإشعار عشان البورت يفضل شغال", Toast.LENGTH_LONG).show();
            showManualPairDialog();
        }
    }

    private void triggerManualPair(int port, String code) {
        try {
            Intent svc = new Intent(this, WirelessPairingService.class);
            svc.setAction(WirelessPairingService.ACTION_MANUAL_PAIR);
            svc.putExtra(WirelessPairingService.EXTRA_PAIR_PORT, port);
            svc.putExtra(WirelessPairingService.EXTRA_CODE, code);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(svc);
            } else {
                startService(svc);
            }
        } catch (Throwable t) {
            Toast.makeText(this, "خطأ: " + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onPause() {
        uiHandler.removeCallbacks(timerTicker);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        ShizukuBridge.removeListener(this);
        try { unregisterReceiver(wirelessStatusReceiver); } catch (Throwable ignored) {}
        super.onDestroy();
    }

    @Override
    public void onBinderStateChanged() {
        runOnUiThread(() -> {
            refreshUi();
            if (pendingAutoGrant && !PayModeController.hasWritePermission(this) && ShizukuBridge.isConnected()) {
                continueAutoGrantViaShizuku();
            }
            if (pendingBatteryHealth && ShizukuBridge.isConnected()) {
                continueBatteryHealthViaShizuku();
            }
        });
    }

    @Override
    public void onPermissionResult(int requestCode, boolean granted) {
        if (requestCode == REQ_SHIZUKU) {
            runOnUiThread(() -> {
                pendingAutoGrant = false;
                if (granted) {
                    grantSelfViaShizuku();
                } else {
                    Toast.makeText(this, "تم رفض إذن Shizuku", Toast.LENGTH_SHORT).show();
                }
            });
        } else if (requestCode == REQ_SHIZUKU_BH) {
            runOnUiThread(() -> {
                pendingBatteryHealth = false;
                if (granted) {
                    executeBatteryHealthNow();
                } else {
                    Toast.makeText(this, "تم رفض إذن Shizuku", Toast.LENGTH_SHORT).show();
                }
            });
        }
    }

    private void selectTimer(int minutes) {
        PayModeController.setTimerMinutes(this, minutes);
        refreshUi();
        String txt = minutes == 0
                ? "تم إيقاف مؤقّت الرجوع التلقائي"
                : ("مؤقّت الرجوع التلقائي: " + minutes + " دقايق");
        Toast.makeText(this, txt, Toast.LENGTH_SHORT).show();
    }

    private void startWirelessSelfActivation() {
        if (Build.VERSION.SDK_INT < 30) {
            Toast.makeText(this, "التفعيل اللاسلكي متاح من أندرويد 11+ — استخدم أمر ADB للكمبيوتر", Toast.LENGTH_LONG).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
            Toast.makeText(this, "وافق على الإشعارات الأول عشان يظهرلك مكان كتابة الـ 6 أرقام", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            Intent svc = new Intent(this, WirelessPairingService.class);
            svc.setAction(WirelessPairingService.ACTION_START);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(svc);
            } else {
                startService(svc);
            }
        } catch (Throwable t) {
            Toast.makeText(this, "تعذّر تشغيل خدمة الإقران: " + t.getMessage(), Toast.LENGTH_LONG).show();
        }
        ModernDialog.showWirelessWizard(
                this,
                this::openDeveloperSettings,
                this::showManualPairDialog
        );
    }

    private void showManualPairDialog() {
        int detectedPort = WirelessPairingService.latestPairingPort;
        String clipCode = readSixDigitCodeFromClipboard();
        ModernDialog.showManualPairInput(this, detectedPort, clipCode, (port, code) -> {
            triggerManualPair(port, code);
            Toast.makeText(this, "جاري الإقران والتفعيل على بورت " + port + "...", Toast.LENGTH_SHORT).show();
        });
    }

    private void openDeveloperSettings() {
        try {
            Intent dev = new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
            dev.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(dev);
            return;
        } catch (Throwable ignored) {
        }
        try {
            Intent s = new Intent(Settings.ACTION_SETTINGS);
            s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(s);
        } catch (Throwable ignored) {
        }
    }

    private void onShizukuGrantClicked() {
        if (PayModeController.hasWritePermission(this)) {
            pendingAutoGrant = false;
            Toast.makeText(this, "الصلاحية مفعّلة بالفعل ✓", Toast.LENGTH_SHORT).show();
            refreshUi();
            return;
        }
        pendingAutoGrant = true;
        if (ShizukuBridge.isConnected()) {
            continueAutoGrantViaShizuku();
            return;
        }
        Intent shizukuLaunch = getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
        if (shizukuLaunch != null) {
            Toast.makeText(this, "هيفتح Shizuku دلوقتي — شغّله وارجع للتطبيق وهينفّذ الأمر تلقائي فوراً", Toast.LENGTH_LONG).show();
            shizukuLaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(shizukuLaunch);
        } else {
            pendingAutoGrant = false;
            ModernDialog.showConfirmAction(
                    this,
                    "تطبيق Shizuku غير مثبّت",
                    "عشان تفعّل التطبيق بدون كمبيوتر في ثانية، نزّل Shizuku وشغّله مرة واحدة بس، وبعدها تقدر تمسحه.\nتحب أفتحلك صفحة تحميل Shizuku دلوقتي؟",
                    "تحميل Shizuku",
                    this::openShizukuDownload
            );
        }
    }

    private void openShizukuDownload() {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(SHIZUKU_DOWNLOAD_URL));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(this, "الرابط: " + SHIZUKU_DOWNLOAD_URL, Toast.LENGTH_LONG).show();
        }
    }

    private void continueAutoGrantViaShizuku() {
        if (autoGrantRunning) return;
        if (ShizukuBridge.hasPermission()) {
            pendingAutoGrant = false;
            grantSelfViaShizuku();
        } else {
            ShizukuBridge.requestPermission(REQ_SHIZUKU);
        }
    }

    private void grantSelfViaShizuku() {
        if (autoGrantRunning) return;
        autoGrantRunning = true;
        btnShizukuGrant.setEnabled(false);
        btnShizukuGrant.setText("جاري تنفيذ الأمر عبر Shizuku...");
        new Thread(() -> {
            String err = null;
            try {
                ShizukuBridge.execShell(
                        "pm grant " + getPackageName() + " android.permission.WRITE_SECURE_SETTINGS; "
                        + "appops set " + getPackageName() + " WRITE_SETTINGS allow"
                );
            } catch (Throwable t) {
                err = t.getMessage();
            }
            final String finalErr = err;
            runOnUiThread(() -> {
                autoGrantRunning = false;
                pendingAutoGrant = false;
                btnShizukuGrant.setEnabled(true);
                btnShizukuGrant.setText("تفعيل تلقائي عبر Shizuku (بدون كمبيوتر)");
                if (PayModeController.hasWritePermission(this)) {
                    manualShowPermCard = false;
                    PayModeController.appendLog(this, "تم تفعيل WRITE_SECURE_SETTINGS تلقائياً عبر Shizuku ✓");
                    Toast.makeText(this, "تم التفعيل بنجاح ✓ التطبيق جاهز بالكامل!", Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, "تعذّر التفعيل: " + (finalErr != null ? finalErr : "تأكد إن Shizuku شغال"), Toast.LENGTH_LONG).show();
                }
                refreshUi();
            });
        }).start();
    }

    private void saveOpt(String key, boolean value) {
        if (bindingChecks) return;
        PayModeController.prefs(this).edit().putBoolean(key, value).apply();
    }

    private void maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
            }
        }
    }

    private void onToggleClicked() {
        if (!PayModeController.hasWritePermission(this)) {
            startWirelessSelfActivation();
            return;
        }
        PayModeController.ToggleResult res = PayModeController.toggle(this);
        Toast.makeText(this, res.message, res.hasRemaining ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
        refreshUi();

        if (res.ok && res.payModeNow && !res.hasRemaining
                && PayModeController.prefs(this).getBoolean(PayModeController.KEY_OPT_AUTO_LAUNCH, false)) {
            uiHandler.postDelayed(() ->
                    PayModeController.launchTargetAppIfConfigured(getApplicationContext()), 250);
        }
    }

    private void launchBankWithPayMode(PayModeController.BankApp bank) {
        if (!PayModeController.hasWritePermission(this)) {
            startWirelessSelfActivation();
            return;
        }
        if (!PayModeController.isPayModeActive(this)) {
            PayModeController.ToggleResult res = PayModeController.enterPayMode(this, false);
            Toast.makeText(this, res.message, res.hasRemaining ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
            refreshUi();
            if (!res.ok || res.hasRemaining) {
                return;
            }
            uiHandler.postDelayed(() -> PayModeController.launchPackage(getApplicationContext(), bank.pkg), 250);
        } else {
            List<String> drifted = PayModeController.getDriftedOnItems(this);
            if (!drifted.isEmpty()) {
                PayModeController.ToggleResult res = PayModeController.enterPayMode(this, true);
                refreshUi();
                if (res.hasRemaining) {
                    Toast.makeText(this, res.message, Toast.LENGTH_LONG).show();
                    return;
                }
            }
            PayModeController.launchPackage(getApplicationContext(), bank.pkg);
        }
    }

    private void refreshUi() {
        SharedPreferences sp = PayModeController.prefs(this);
        boolean hasPerm = PayModeController.hasWritePermission(this);

        // Top activation pill
        if (hasPerm) {
            btnTopActivate.setText("مفعّل ✓");
            btnTopActivate.setBackgroundResource(R.drawable.bg_pill_off);
            btnTopActivate.setTextColor(Color.parseColor("#D1FAE5"));
            tvPermTitle.setText("التطبيق مفعّل وجاهز ✓");
            tvPermTitle.setTextColor(Color.parseColor("#34D399"));
            tvPermDesc.setText("صلاحيتا WRITE_SECURE_SETTINGS وWRITE_SETTINGS مفعّلتان ومش هتحتاج التصحيح اللاسلكي ولا Shizuku ولا كمبيوتر تاني.");
            btnWirelessActivate.setVisibility(View.GONE);
            btnShizukuGrant.setVisibility(View.GONE);
        } else {
            btnTopActivate.setText("تفعيل ⚠");
            btnTopActivate.setBackgroundResource(R.drawable.bg_pill_warn);
            btnTopActivate.setTextColor(Color.parseColor("#FEF3C7"));
            tvPermTitle.setText("تفعيل مباشر بدون Shizuku وبدون كمبيوتر");
            tvPermTitle.setTextColor(Color.parseColor("#FBBF24"));
            tvPermDesc.setText("للمرة الأولى فقط (أندرويد 11+):\n1) دوس «تفعيل مباشر بدون Shizuku».\n2) افتح التصحيح اللاسلكي ← إقران بكود، واكتب الـ 6 أرقام في الإشعار.\n3) خلاص للأبد — مش هتحتاج Shizuku ولا كمبيوتر تاني.");
            btnWirelessActivate.setVisibility(View.VISIBLE);
            btnShizukuGrant.setVisibility(View.VISIBLE);
        }
        cardPermission.setVisibility((!hasPerm || manualShowPermCard) ? View.VISIBLE : View.GONE);

        // NFC badge (compact so it never collides with mode badge)
        if (!PayModeController.isNfcSupported(this)) {
            tvNfcBadge.setVisibility(View.GONE);
        } else {
            tvNfcBadge.setVisibility(View.VISIBLE);
            if (PayModeController.isNfcEnabled(this)) {
                tvNfcBadge.setText("NFC شغال ✓");
                tvNfcBadge.setBackgroundResource(R.drawable.bg_pill_off);
                tvNfcBadge.setTextColor(Color.parseColor("#A7F3D0"));
            } else {
                tvNfcBadge.setText("NFC مقفول • تشغيل");
                tvNfcBadge.setBackgroundResource(R.drawable.bg_pill_warn);
                tvNfcBadge.setTextColor(Color.parseColor("#FEF3C7"));
            }
        }

        // Mode card
        boolean payMode = PayModeController.isPayModeActive(this);
        if (payMode) {
            List<String> drifted = PayModeController.getDriftedOnItems(this);
            if (!drifted.isEmpty()) {
                tvModeBadge.setText("وضع الدفع — فيه حاجة شغالة ⚠");
                tvModeBadge.setBackgroundResource(R.drawable.bg_pill_warn);
                tvModeBadge.setTextColor(Color.parseColor("#FEF3C7"));
                tvModeDesc.setText("لسه شغال: " + String.join(" • ", drifted));
                btnEnforceLock.setVisibility(View.VISIBLE);
                btnEnforceLock.setText("اقفل الباقي الآن (" + drifted.size() + ")");
            } else {
                tvModeBadge.setText("وضع الدفع شغال ✓");
                tvModeBadge.setBackgroundResource(R.drawable.bg_pill_off);
                tvModeBadge.setTextColor(Color.parseColor("#A7F3D0"));
                tvModeDesc.setText("كل الإعدادات اتقفلت واتأكدت منها — جاهز للدفع بأمان.");
                btnEnforceLock.setVisibility(View.GONE);
            }
            btnMainToggle.setText("خلّصت — رجّع كل الإعدادات");
            btnMainToggle.setBackgroundResource(R.drawable.bg_btn_restore);
        } else {
            tvModeBadge.setText("الوضع العادي");
            tvModeBadge.setBackgroundResource(R.drawable.bg_pill_on);
            tvModeBadge.setTextColor(Color.parseColor("#BFDBFE"));
            tvModeDesc.setText("دوس على الزرار أو اختار أي تطبيق بنكي تحت لقفل الإعدادات مؤقتاً.");
            btnMainToggle.setText("فعّل وضع الدفع (اقفل الكل)");
            btnMainToggle.setBackgroundResource(R.drawable.bg_btn_pay);
            btnEnforceLock.setVisibility(View.GONE);
        }

        updateTimerLiveText();

        // Timer chips
        int mins = PayModeController.getTimerMinutes(this);
        styleTimerChip(btnTimer0, mins == 0);
        styleTimerChip(btnTimer3, mins == 3);
        styleTimerChip(btnTimer5, mins == 5);
        styleTimerChip(btnTimer15, mins == 15);

        // Bank quick buttons
        renderBankButtons();

        // Checkboxes
        bindingChecks = true;
        cbDev.setChecked(sp.getBoolean(PayModeController.KEY_OPT_DEV, true));
        cbAdb.setChecked(sp.getBoolean(PayModeController.KEY_OPT_ADB, true));
        cbAdbWifi.setChecked(sp.getBoolean(PayModeController.KEY_OPT_ADB_WIFI, true));
        cbAcc.setChecked(sp.getBoolean(PayModeController.KEY_OPT_ACC, true));
        cbAutoLaunch.setChecked(sp.getBoolean(PayModeController.KEY_OPT_AUTO_LAUNCH, false));
        bindingChecks = false;

        // Live setting pills
        setPill(tvStatusDev, PayModeController.isDevOptionsOn(this), "شغال", "مقفول");
        setPill(tvStatusAdb, PayModeController.isAdbOn(this), "شغال", "مقفول");
        setPill(tvStatusAdbWifi, PayModeController.isAdbWifiOn(this), "شغال", "مقفول");

        String rawAcc = PayModeController.getEnabledAccessibilityRaw(this);
        int accCount = PayModeController.countServices(rawAcc);
        boolean accOn = PayModeController.isAccessibilityMasterOn(this) || accCount > 0;
        setPill(tvStatusAcc, accOn, accCount > 0 ? (accCount + " شغال") : "شغال", "مقفول");

        if (payMode) {
            List<String> saved = new ArrayList<>();
            if (sp.getBoolean(PayModeController.KEY_SAVED_DEV, false)) saved.add("وضع المطور");
            if (sp.getBoolean(PayModeController.KEY_SAVED_ADB, false)) saved.add("USB ADB");
            if (sp.getBoolean(PayModeController.KEY_SAVED_ADB_WIFI, false)) saved.add("Wireless ADB");
            String savedAccRaw = sp.getString(PayModeController.KEY_SAVED_ACC_SERVICES, "");
            int savedAcc = PayModeController.countServices(savedAccRaw);
            if (savedAcc > 0) {
                saved.add(PayModeController.summarizeServices(savedAccRaw));
            } else if (sp.getBoolean(PayModeController.KEY_SAVED_ACC_ENABLED, false)) {
                saved.add("إمكانية الوصول");
            }
            tvSavedHint.setVisibility(View.VISIBLE);
            tvSavedHint.setText(saved.isEmpty()
                    ? "محفوظ للاسترجاع: لا توجد إعدادات كانت شغالة قبل القفل."
                    : "محفوظ للاسترجاع: " + String.join(" • ", saved));
        } else if (accCount > 0) {
            tvSavedHint.setVisibility(View.VISIBLE);
            tvSavedHint.setText("الخدمات الشغالة حالياً: " + PayModeController.summarizeServices(rawAcc));
        } else {
            tvSavedHint.setVisibility(View.GONE);
        }
    }

    private void updateTimerLiveText() {
        if (!PayModeController.isPayModeActive(this)) {
            tvTimerLive.setVisibility(View.GONE);
            return;
        }
        long restoreAt = PayModeController.getRestoreAtMs(this);
        if (restoreAt <= 0L) {
            tvTimerLive.setVisibility(View.GONE);
            return;
        }
        long remMs = restoreAt - System.currentTimeMillis();
        if (remMs <= 0L) {
            tvTimerLive.setVisibility(View.VISIBLE);
            tvTimerLive.setText("جاري الرجوع التلقائي الآن...");
            return;
        }
        long totalSec = (remMs + 999) / 1000;
        long m = totalSec / 60;
        long s = totalSec % 60;
        String hhmm = new SimpleDateFormat("hh:mm a", Locale.ROOT).format(new Date(restoreAt));
        tvTimerLive.setVisibility(View.VISIBLE);
        tvTimerLive.setText(String.format(Locale.ROOT,
                "مؤقّت الرجوع التلقائي: متبقي %02d:%02d (الساعة %s)", m, s, hhmm));
    }

    private void styleTimerChip(Button btn, boolean selected) {
        btn.setBackgroundResource(selected ? R.drawable.bg_chip_selected : R.drawable.bg_chip_idle);
        btn.setTextColor(Color.parseColor(selected ? "#FFFFFF" : "#CBD5E1"));
    }

    private void renderBankButtons() {
        containerBankApps.removeAllViews();
        List<PayModeController.BankApp> banks = PayModeController.getBankApps(this);
        if (banks.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("مفيش تطبيقات بنكية مختارة — دوس «+ اختيار» عشان تضيف Tap Pay أو إنستاباي أو غيرهم.");
            empty.setTextColor(Color.parseColor("#94A3B8"));
            empty.setTextSize(12f);
            containerBankApps.addView(empty);
            return;
        }

        // Sync first bank app as default target for widget auto-launch if not manually set
        SharedPreferences sp = PayModeController.prefs(this);
        sp.edit()
                .putString(PayModeController.KEY_TARGET_PKG, banks.get(0).pkg)
                .putString(PayModeController.KEY_TARGET_LABEL, banks.get(0).label)
                .apply();

        float density = getResources().getDisplayMetrics().density;
        int gap = Math.round(8 * density);
        int height = Math.round(44 * density);

        // Render 2 buttons per row cleanly
        LinearLayout row = null;
        for (int i = 0; i < banks.size(); i++) {
            final PayModeController.BankApp app = banks.get(i);
            if (i % 2 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                if (i > 0) rlp.topMargin = gap;
                containerBankApps.addView(row, rlp);
            }
            Button b = new Button(this);
            b.setText("قفل وفتح " + app.label);
            b.setAllCaps(false);
            b.setStateListAnimator(null);
            b.setTextSize(13f);
            b.setTextColor(Color.parseColor("#E0F2FE"));
            b.setBackgroundResource(R.drawable.bg_pill_on);
            b.setSingleLine(true);
            b.setOnClickListener(v -> launchBankWithPayMode(app));

            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, height, 1f);
            if (i % 2 == 0 && i + 1 < banks.size()) {
                blp.setMarginEnd(gap);
            }
            row.addView(b, blp);
        }
    }

    private void applyDarkSystemBars() {
        try {
            Window w = getWindow();
            if (w != null) {
                w.setStatusBarColor(Color.parseColor("#070B14"));
                w.setNavigationBarColor(Color.parseColor("#070B14"));
            }
            View root = findViewById(R.id.root_container);
            if (root != null && Build.VERSION.SDK_INT >= 30) {
                final int baseTop = root.getPaddingTop();
                final int baseBottom = root.getPaddingBottom();
                final int baseStart = root.getPaddingStart();
                final int baseEnd = root.getPaddingEnd();
                View scroll = findViewById(R.id.root_scroll);
                if (scroll != null) {
                    scroll.setFitsSystemWindows(false);
                    scroll.setOnApplyWindowInsetsListener((v, insets) -> {
                        android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                        root.setPaddingRelative(baseStart, baseTop + bars.top, baseEnd, baseBottom + bars.bottom);
                        return insets;
                    });
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void showBatteryHealthDialog() {
        ModernDialog.showBatteryHealth(
                this,
                this::runBatteryHealthEnable,
                () -> BatteryHealthHelper.openBatterySettings(this)
        );
    }

    private void runBatteryHealthEnable() {
        if (PayModeController.hasWritePermission(this)) {
            executeBatteryHealthNow();
            return;
        }
        if (ShizukuBridge.isConnected()) {
            pendingBatteryHealth = true;
            continueBatteryHealthViaShizuku();
            return;
        }
        Toast.makeText(this, "فعّل التطبيق أولاً بالـ تفعيل اللاسلكي المباشر (مرة واحدة بدون Shizuku)", Toast.LENGTH_LONG).show();
        startWirelessSelfActivation();
    }

    private void continueBatteryHealthViaShizuku() {
        if (batteryHealthRunning) return;
        if (ShizukuBridge.hasPermission()) {
            pendingBatteryHealth = false;
            executeBatteryHealthNow();
        } else {
            ShizukuBridge.requestPermission(REQ_SHIZUKU_BH);
        }
    }

    private void executeBatteryHealthNow() {
        if (batteryHealthRunning) return;
        batteryHealthRunning = true;
        new Thread(() -> {
            BatteryHealthHelper.ApplyResult res = BatteryHealthHelper.enableBatteryHealth(this);
            runOnUiThread(() -> {
                batteryHealthRunning = false;
                pendingBatteryHealth = false;
                Toast.makeText(this, res.summary, Toast.LENGTH_LONG).show();
                refreshUi();
            });
        }).start();
    }

    private void showGuideDialog() {
        ModernDialog.showGuide(this, this::openDeveloperSettings);
    }

    private void showLogDialog() {
        ModernDialog.showLog(
                this,
                PayModeController.getLogText(this),
                () -> copyText("TapPayGuard Log", PayModeController.getLogText(this), "اتنسخ السجل"),
                () -> {
                    PayModeController.clearLog(this);
                    Toast.makeText(this, "اتمسح السجل", Toast.LENGTH_SHORT).show();
                }
        );
    }

    private void setPill(TextView tv, boolean on, String onText, String offText) {
        tv.setText(on ? onText : offText);
        if (on) {
            tv.setBackgroundResource(R.drawable.bg_pill_on);
            tv.setTextColor(Color.parseColor("#BFDBFE"));
        } else {
            tv.setBackgroundResource(R.drawable.bg_pill_off);
            tv.setTextColor(Color.parseColor("#A7F3D0"));
        }
    }

    private void copyText(String label, String text, String toastMsg) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            Toast.makeText(this, toastMsg, Toast.LENGTH_SHORT).show();
        }
    }

    private void requestPinWidget() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AppWidgetManager mgr = AppWidgetManager.getInstance(this);
            ComponentName cn = new ComponentName(this, PayModeWidgetProvider.class);
            if (mgr.isRequestPinAppWidgetSupported()) {
                mgr.requestPinAppWidget(cn, null, null);
                return;
            }
        }
        Toast.makeText(this, "اضغط مطولاً على الشاشة الرئيسية ← الويدجت ← زرار وضع الدفع", Toast.LENGTH_LONG).show();
    }

    private static class AppEntry {
        final String label;
        final String pkg;
        final int score;

        AppEntry(String label, String pkg, int score) {
            this.label = label;
            this.pkg = pkg;
            this.score = score;
        }
    }

    private void showMultiBankPicker() {
        PackageManager pm = getPackageManager();
        Intent query = new Intent(Intent.ACTION_MAIN, null);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = pm.queryIntentActivities(query, 0);

        Set<String> currentPkgs = new HashSet<>();
        for (PayModeController.BankApp b : PayModeController.getBankApps(this)) {
            currentPkgs.add(b.pkg);
        }

        List<AppEntry> entries = new ArrayList<>();
        String myPkg = getPackageName();
        for (ResolveInfo ri : resolved) {
            String pkg = ri.activityInfo.packageName;
            if (myPkg.equals(pkg)) continue;
            CharSequence cs = ri.loadLabel(pm);
            String label = cs != null ? cs.toString() : pkg;
            String low = (label + " " + pkg).toLowerCase(Locale.ROOT);
            int score = 0;
            if (currentPkgs.contains(pkg)) {
                score = 4;
            } else if (low.contains("tappay") || low.contains("tap pay") || low.contains("instapay")
                    || pkg.equals("eg.com.nbe.ebc.hce.prod") || pkg.equals("com.egyptianbanks.instapay")) {
                score = 3;
            } else if (low.contains("nbe") || low.contains("alahly") || low.contains("ahly")
                    || low.contains("الأهلي") || low.contains("الاهلي") || low.contains("banquemisr") || low.contains("cib")) {
                score = 2;
            } else if (low.contains("pay") || low.contains("bank") || low.contains("wallet")) {
                score = 1;
            }
            entries.add(new AppEntry(label, pkg, score));
        }

        Collections.sort(entries, (a, b) -> {
            if (a.score != b.score) return Integer.compare(b.score, a.score);
            return a.label.compareToIgnoreCase(b.label);
        });

        List<ModernDialog.PickerItem> pickerItems = new ArrayList<>();
        for (AppEntry e : entries) {
            pickerItems.add(new ModernDialog.PickerItem(
                    e.label, e.pkg, e.score >= 2, currentPkgs.contains(e.pkg)));
        }

        ModernDialog.showBankPicker(this, pickerItems, selected -> {
            PayModeController.saveBankApps(this, selected);
            refreshUi();
            Toast.makeText(this, "تم حفظ " + selected.size() + " تطبيقات بنكية ✓", Toast.LENGTH_SHORT).show();
        });
    }
}
