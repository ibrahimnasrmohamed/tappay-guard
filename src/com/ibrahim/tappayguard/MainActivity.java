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

    private LinearLayout rootContainer;
    private TextView tvAppTitle;
    private TextView tvAppSubtitle;
    private Button btnTopLang;
    private Button btnTopActivate;
    private Button btnTopBattery;
    private Button btnTopGuide;
    private Button btnTopLog;

    private LinearLayout cardPermission;
    private TextView tvPermTitle;
    private TextView tvPermDesc;
    private Button btnWirelessActivate;
    private Button btnShizukuGrant;
    private Button btnManualPair;
    private Button btnToggleAdb;
    private Button btnCopyAdb;
    private LinearLayout layoutAdbFallback;

    private TextView tvModeBadge;
    private TextView tvNfcBadge;
    private TextView tvModeDesc;
    private TextView tvTimerLive;
    private Button btnMainToggle;
    private Button btnEnforceLock;

    private TextView tvBanksTitle;
    private TextView tvBanksSub;
    private TextView tvManageBanks;
    private LinearLayout containerBankApps;
    private CheckBox cbAutoLaunch;

    private TextView tvTimerTitle;
    private TextView tvTimerSub;
    private Button btnTimer0;
    private Button btnTimer3;
    private Button btnTimer5;
    private Button btnTimer15;

    private TextView tvOptionsTitle;
    private CheckBox cbDev;
    private CheckBox cbAdb;
    private CheckBox cbAdbWifi;
    private CheckBox cbAcc;

    private TextView tvStatusDev;
    private TextView tvStatusAdb;
    private TextView tvStatusAdbWifi;
    private TextView tvStatusAcc;
    private TextView tvSavedHint;
    private Button btnPinWidget;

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
            if (granted) manualShowPermCard = false;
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

        rootContainer = findViewById(R.id.root_container);
        tvAppTitle = findViewById(R.id.tv_app_title);
        tvAppSubtitle = findViewById(R.id.tv_app_subtitle);
        btnTopLang = findViewById(R.id.btn_top_lang);
        btnTopActivate = findViewById(R.id.btn_top_activate);
        btnTopBattery = findViewById(R.id.btn_top_battery);
        btnTopGuide = findViewById(R.id.btn_top_guide);
        btnTopLog = findViewById(R.id.btn_top_log);

        cardPermission = findViewById(R.id.card_permission);
        tvPermTitle = findViewById(R.id.tv_perm_title);
        tvPermDesc = findViewById(R.id.tv_perm_desc);
        btnWirelessActivate = findViewById(R.id.btn_wireless_activate);
        btnShizukuGrant = findViewById(R.id.btn_shizuku_grant);
        btnManualPair = findViewById(R.id.btn_manual_pair);
        btnToggleAdb = findViewById(R.id.btn_toggle_adb_fallback);
        layoutAdbFallback = findViewById(R.id.layout_adb_fallback);
        btnCopyAdb = findViewById(R.id.btn_copy_adb);

        tvModeBadge = findViewById(R.id.tv_mode_badge);
        tvNfcBadge = findViewById(R.id.tv_nfc_badge);
        tvModeDesc = findViewById(R.id.tv_mode_desc);
        tvTimerLive = findViewById(R.id.tv_timer_live);
        btnMainToggle = findViewById(R.id.btn_main_toggle);
        btnEnforceLock = findViewById(R.id.btn_enforce_lock);

        tvBanksTitle = findViewById(R.id.tv_banks_title);
        tvBanksSub = findViewById(R.id.tv_banks_sub);
        tvManageBanks = findViewById(R.id.tv_manage_banks);
        containerBankApps = findViewById(R.id.container_bank_apps);
        cbAutoLaunch = findViewById(R.id.cb_auto_launch);

        tvTimerTitle = findViewById(R.id.tv_timer_title);
        tvTimerSub = findViewById(R.id.tv_timer_sub);
        btnTimer0 = findViewById(R.id.btn_timer_0);
        btnTimer3 = findViewById(R.id.btn_timer_3);
        btnTimer5 = findViewById(R.id.btn_timer_5);
        btnTimer15 = findViewById(R.id.btn_timer_15);

        tvOptionsTitle = findViewById(R.id.tv_options_title);
        cbDev = findViewById(R.id.cb_dev);
        cbAdb = findViewById(R.id.cb_adb);
        cbAdbWifi = findViewById(R.id.cb_adb_wifi);
        cbAcc = findViewById(R.id.cb_acc);

        tvStatusDev = findViewById(R.id.tv_status_dev);
        tvStatusAdb = findViewById(R.id.tv_status_adb);
        tvStatusAdbWifi = findViewById(R.id.tv_status_adb_wifi);
        tvStatusAcc = findViewById(R.id.tv_status_acc);
        tvSavedHint = findViewById(R.id.tv_saved_hint);
        btnPinWidget = findViewById(R.id.btn_pin_widget);

        btnTopLang.setOnClickListener(v -> {
            Lang.toggleLanguage(this);
            refreshUi();
        });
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

        btnWirelessActivate.setOnClickListener(v -> startWirelessSelfActivation());
        btnShizukuGrant.setOnClickListener(v -> onShizukuGrantClicked());
        btnManualPair.setOnClickListener(v -> showManualPairDialog());
        btnCopyAdb.setOnClickListener(v -> copyText("ADB Command", ADB_COMMAND,
                Lang.t(this, "اتنسخ أمر ADB", "ADB command copied")));
        btnToggleAdb.setOnClickListener(v -> {
            boolean show = layoutAdbFallback.getVisibility() != View.VISIBLE;
            layoutAdbFallback.setVisibility(show ? View.VISIBLE : View.GONE);
            refreshUi();
        });

        tvNfcBadge.setOnClickListener(v -> PayModeController.openNfcSettings(this));

        btnMainToggle.setOnClickListener(v -> onToggleClicked());
        btnEnforceLock.setOnClickListener(v -> {
            PayModeController.ToggleResult res = PayModeController.enterPayMode(this, true);
            Toast.makeText(this, res.message, res.hasRemaining ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
            refreshUi();
        });

        tvManageBanks.setOnClickListener(v -> showMultiBankPicker());

        btnTimer0.setOnClickListener(v -> selectTimer(0));
        btnTimer3.setOnClickListener(v -> selectTimer(3));
        btnTimer5.setOnClickListener(v -> selectTimer(5));
        btnTimer15.setOnClickListener(v -> selectTimer(15));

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
                if (granted) grantSelfViaShizuku();
                else Toast.makeText(this, Lang.t(this, "تم رفض إذن Shizuku", "Shizuku permission denied"), Toast.LENGTH_SHORT).show();
            });
        } else if (requestCode == REQ_SHIZUKU_BH) {
            runOnUiThread(() -> {
                pendingBatteryHealth = false;
                if (granted) executeBatteryHealthNow();
                else Toast.makeText(this, Lang.t(this, "تم رفض إذن Shizuku", "Shizuku permission denied"), Toast.LENGTH_SHORT).show();
            });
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
            if (cleaned.matches("\\d{6}")) return cleaned;
        } catch (Throwable ignored) {}
        return "";
    }

    private void tryAutoPairFromClipboard() {
        String code = readSixDigitCodeFromClipboard();
        if (code.isEmpty() || code.equals(lastAutoTriedClipCode)) return;
        int port = WirelessPairingService.latestPairingPort;
        lastAutoTriedClipCode = code;
        if (port > 0) {
            Toast.makeText(this, Lang.t(this,
                    "لقطت الكود المنسوخ (" + code + ") — جاري الإقران والتفعيل تلقائياً...",
                    "Detected copied code (" + code + ") — pairing & activating..."), Toast.LENGTH_LONG).show();
            triggerManualPair(port, code);
        } else {
            Toast.makeText(this, Lang.t(this,
                    "لقطت الكود المنسوخ (" + code + ") — أدخل البورت أو استخدم الإشعار",
                    "Copied code (" + code + ") detected — enter port or use the notification"), Toast.LENGTH_LONG).show();
            showManualPairDialog();
        }
    }

    private void triggerManualPair(int port, String code) {
        try {
            Intent svc = new Intent(this, WirelessPairingService.class);
            svc.setAction(WirelessPairingService.ACTION_MANUAL_PAIR);
            svc.putExtra(WirelessPairingService.EXTRA_PAIR_PORT, port);
            svc.putExtra(WirelessPairingService.EXTRA_CODE, code);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc);
            else startService(svc);
        } catch (Throwable t) {
            Toast.makeText(this, "Error: " + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void selectTimer(int minutes) {
        PayModeController.setTimerMinutes(this, minutes);
        refreshUi();
        String txt = minutes == 0
                ? Lang.t(this, "تم إيقاف مؤقّت الرجوع التلقائي", "Auto-restore timer disabled")
                : Lang.t(this, "مؤقّت الرجوع التلقائي: " + minutes + " دقايق", "Auto-restore timer: " + minutes + " min");
        Toast.makeText(this, txt, Toast.LENGTH_SHORT).show();
    }

    private void startWirelessSelfActivation() {
        if (Build.VERSION.SDK_INT < 30) {
            Toast.makeText(this, Lang.t(this,
                    "التفعيل اللاسلكي متاح من أندرويد 11+ — استخدم أمر ADB للكمبيوتر",
                    "Wireless pairing requires Android 11+ — use the PC ADB command"), Toast.LENGTH_LONG).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
            Toast.makeText(this, Lang.t(this,
                    "وافق على الإشعارات الأول عشان يظهرلك مكان كتابة الـ 6 أرقام",
                    "Allow notifications first so the 6-digit code prompt can appear"), Toast.LENGTH_LONG).show();
            return;
        }
        try {
            Intent svc = new Intent(this, WirelessPairingService.class);
            svc.setAction(WirelessPairingService.ACTION_START);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(svc);
            else startService(svc);
        } catch (Throwable t) {
            Toast.makeText(this, "Error: " + t.getMessage(), Toast.LENGTH_LONG).show();
        }
        ModernDialog.showWirelessWizard(this, this::openDeveloperSettings, this::showManualPairDialog);
    }

    private void showManualPairDialog() {
        int detectedPort = WirelessPairingService.latestPairingPort;
        String clipCode = readSixDigitCodeFromClipboard();
        ModernDialog.showManualPairInput(this, detectedPort, clipCode, (port, code) -> {
            triggerManualPair(port, code);
            Toast.makeText(this, Lang.t(this,
                    "جاري الإقران والتفعيل على بورت " + port + "...",
                    "Pairing & activating on port " + port + "..."), Toast.LENGTH_SHORT).show();
        });
    }

    private void openDeveloperSettings() {
        try {
            Intent dev = new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
            dev.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(dev);
            return;
        } catch (Throwable ignored) {}
        try {
            Intent s = new Intent(Settings.ACTION_SETTINGS);
            s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(s);
        } catch (Throwable ignored) {}
    }

    private void onShizukuGrantClicked() {
        if (PayModeController.hasWritePermission(this)) {
            pendingAutoGrant = false;
            Toast.makeText(this, Lang.t(this, "الصلاحية مفعّلة بالفعل ✓", "Permission already granted ✓"), Toast.LENGTH_SHORT).show();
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
            Toast.makeText(this, Lang.t(this,
                    "هيفتح Shizuku دلوقتي — شغّله وارجع وهينفّذ الأمر تلقائي فوراً",
                    "Opening Shizuku — start it and return to auto-activate"), Toast.LENGTH_LONG).show();
            shizukuLaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(shizukuLaunch);
        } else {
            pendingAutoGrant = false;
            ModernDialog.showConfirmAction(
                    this,
                    Lang.t(this, "تطبيق Shizuku غير مثبّت", "Shizuku Not Installed"),
                    Lang.t(this, "تقدر تستخدم «التفعيل المباشر (التصحيح اللاسلكي)» بدون Shizuku خالص، أو تحمّل Shizuku لو حابب.",
                            "You can use Direct Wireless Activation without Shizuku at all, or download Shizuku if you prefer."),
                    Lang.t(this, "تحميل Shizuku", "Download Shizuku"),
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
            Toast.makeText(this, SHIZUKU_DOWNLOAD_URL, Toast.LENGTH_LONG).show();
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
                if (PayModeController.hasWritePermission(this)) {
                    manualShowPermCard = false;
                    PayModeController.appendLog(this, "WRITE_SECURE_SETTINGS granted via Shizuku ✓");
                    Toast.makeText(this, Lang.t(this,
                            "تم التفعيل بنجاح ✓ التطبيق جاهز بالكامل!",
                            "Activated successfully ✓ App is ready!"), Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, Lang.t(this, "تعذّر التفعيل: ", "Activation failed: ")
                            + (finalErr != null ? finalErr : ""), Toast.LENGTH_LONG).show();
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
            if (!res.ok || res.hasRemaining) return;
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
        final boolean en = Lang.isEn(this);
        rootContainer.setLayoutDirection(en ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);

        // Header & Top Bar
        tvAppTitle.setText(en ? "Tap Pay Guard" : "وضع الدفع السريع");
        tvAppSubtitle.setText(en ? "Banking & NFC Mode • v3.4" : "Tap Pay والتطبيقات البنكية • v3.4");
        btnTopLang.setText(en ? "عربي" : "EN");
        btnTopBattery.setText(en ? "Battery Health" : "صحة البطارية");
        btnTopGuide.setText(en ? "Guide" : "التعليمات");
        btnTopLog.setText(en ? "Log" : "السجل");

        // Static section texts
        btnWirelessActivate.setText(en ? "Direct Activation (Wireless Debugging)" : "تفعيل مباشر بدون Shizuku (التصحيح اللاسلكي)");
        btnShizukuGrant.setText(en ? "Via Shizuku" : "عبر Shizuku");
        btnManualPair.setText(en ? "Manual" : "إدخال يدوي");
        boolean adbShown = layoutAdbFallback.getVisibility() == View.VISIBLE;
        btnToggleAdb.setText(en ? (adbShown ? "PC ADB ▴" : "PC ADB ▾") : (adbShown ? "كمبيوتر ▴" : "كمبيوتر ▾"));
        btnCopyAdb.setText(en ? "Copy ADB Command" : "نسخ أمر ADB");

        tvBanksTitle.setText(en ? "Quick Banking Launcher" : "فتح سريع للتطبيقات البنكية");
        tvBanksSub.setText(en ? "Tap any bank app to disable settings & launch it immediately:"
                : "دوس على أي تطبيق بنكي — هيقفل كل الإعدادات ويفتحهولك مباشرة:");
        tvManageBanks.setText(en ? "+ Pick" : "+ اختيار");
        cbAutoLaunch.setText(en ? "Auto-open first app when toggled from Widget"
                : "افتح أول تطبيق تلقائياً لما أضغط من الويدجت");

        tvTimerTitle.setText(en ? "Auto-Restore Timer" : "مؤقّت الرجوع التلقائي");
        tvTimerSub.setText(en ? "Automatically restore settings if you forget after paying:"
                : "يرجّع وضع المطور وإمكانية الوصول تلقائياً لو نسيت:");
        btnTimer0.setText(en ? "Off" : "إيقاف");
        btnTimer3.setText(en ? "3 min" : "3 دقايق");
        btnTimer5.setText(en ? "5 min" : "5 دقايق");
        btnTimer15.setText(en ? "15 min" : "15 دقيقة");

        tvOptionsTitle.setText(en ? "Settings to Pause & Restore" : "إيه اللي يتقفل ويرجع؟");
        cbDev.setText(en ? "Developer Options" : "وضع المطور (Developer Options)");
        cbAdb.setText(en ? "USB Debugging" : "تصحيح أخطاء USB");
        cbAdbWifi.setText(en ? "Wireless Debugging (ADB Wi-Fi)" : "التصحيح اللاسلكي (Wireless ADB)");
        cbAcc.setText(en ? "All Accessibility Services" : "كل خدمات إمكانية الوصول");
        btnPinWidget.setText(en ? "Add 1×1 Pay Mode Widget to Home Screen"
                : "إضافة زرار «وضع الدفع» للشاشة الرئيسية (1×1)");

        SharedPreferences sp = PayModeController.prefs(this);
        boolean hasPerm = PayModeController.hasWritePermission(this);

        if (hasPerm) {
            btnTopActivate.setText(en ? "Active ✓" : "مفعّل ✓");
            btnTopActivate.setBackgroundResource(R.drawable.bg_pill_off);
            btnTopActivate.setTextColor(Color.parseColor("#D1FAE5"));
            tvPermTitle.setText(en ? "App Activated & Ready ✓" : "التطبيق مفعّل وجاهز ✓");
            tvPermTitle.setTextColor(Color.parseColor("#34D399"));
            tvPermDesc.setText(en
                    ? "WRITE_SECURE_SETTINGS & WRITE_SETTINGS are active. You no longer need Wireless Debugging, Shizuku, or a PC."
                    : "صلاحيتا WRITE_SECURE_SETTINGS وWRITE_SETTINGS مفعّلتان ومش هتحتاج التصحيح اللاسلكي ولا Shizuku ولا كمبيوتر تاني.");
            btnWirelessActivate.setVisibility(View.GONE);
            btnShizukuGrant.setVisibility(View.GONE);
        } else {
            btnTopActivate.setText(en ? "Setup ⚠" : "تفعيل ⚠");
            btnTopActivate.setBackgroundResource(R.drawable.bg_pill_warn);
            btnTopActivate.setTextColor(Color.parseColor("#FEF3C7"));
            tvPermTitle.setText(en ? "One-Time Activation (No PC, No Shizuku)" : "تفعيل مباشر بدون Shizuku وبدون كمبيوتر");
            tvPermTitle.setTextColor(Color.parseColor("#FBBF24"));
            tvPermDesc.setText(en
                    ? "First-time setup (Android 11+):\n1) Tap \"Direct Activation\" below.\n2) Open Wireless Debugging → Pair with code, enter the 6 digits in the notification.\n3) Done forever — works completely offline."
                    : "للمرة الأولى فقط (أندرويد 11+):\n1) دوس «تفعيل مباشر بدون Shizuku».\n2) افتح التصحيح اللاسلكي ← إقران بكود، واكتب الـ 6 أرقام في الإشعار.\n3) خلاص للأبد — مش هتحتاج Shizuku ولا كمبيوتر تاني.");
            btnWirelessActivate.setVisibility(View.VISIBLE);
            btnShizukuGrant.setVisibility(View.VISIBLE);
        }
        cardPermission.setVisibility((!hasPerm || manualShowPermCard) ? View.VISIBLE : View.GONE);

        if (!PayModeController.isNfcSupported(this)) {
            tvNfcBadge.setVisibility(View.GONE);
        } else {
            tvNfcBadge.setVisibility(View.VISIBLE);
            if (PayModeController.isNfcEnabled(this)) {
                tvNfcBadge.setText(en ? "NFC ON ✓" : "NFC شغال ✓");
                tvNfcBadge.setBackgroundResource(R.drawable.bg_pill_off);
                tvNfcBadge.setTextColor(Color.parseColor("#A7F3D0"));
            } else {
                tvNfcBadge.setText(en ? "NFC OFF • Enable" : "NFC مقفول • تشغيل");
                tvNfcBadge.setBackgroundResource(R.drawable.bg_pill_warn);
                tvNfcBadge.setTextColor(Color.parseColor("#FEF3C7"));
            }
        }

        boolean payMode = PayModeController.isPayModeActive(this);
        if (payMode) {
            List<String> drifted = PayModeController.getDriftedOnItems(this);
            if (!drifted.isEmpty()) {
                tvModeBadge.setText(en ? "Pay Mode — Drift Detected ⚠" : "وضع الدفع — فيه حاجة شغالة ⚠");
                tvModeBadge.setBackgroundResource(R.drawable.bg_pill_warn);
                tvModeBadge.setTextColor(Color.parseColor("#FEF3C7"));
                tvModeDesc.setText((en ? "Still ON: " : "لسه شغال: ") + String.join(" • ", drifted));
                btnEnforceLock.setVisibility(View.VISIBLE);
                btnEnforceLock.setText(en ? ("Disable Remaining (" + drifted.size() + ")") : ("اقفل الباقي الآن (" + drifted.size() + ")"));
            } else {
                tvModeBadge.setText(en ? "Pay Mode Active ✓" : "وضع الدفع شغال ✓");
                tvModeBadge.setBackgroundResource(R.drawable.bg_pill_off);
                tvModeBadge.setTextColor(Color.parseColor("#A7F3D0"));
                tvModeDesc.setText(en ? "All selected settings are paused & verified — ready to pay safely."
                        : "كل الإعدادات اتقفلت واتأكدت منها — جاهز للدفع بأمان.");
                btnEnforceLock.setVisibility(View.GONE);
            }
            btnMainToggle.setText(en ? "Done — Restore All Settings" : "خلّصت — رجّع كل الإعدادات");
            btnMainToggle.setBackgroundResource(R.drawable.bg_btn_restore);
        } else {
            tvModeBadge.setText(en ? "Normal Mode" : "الوضع العادي");
            tvModeBadge.setBackgroundResource(R.drawable.bg_pill_on);
            tvModeBadge.setTextColor(Color.parseColor("#BFDBFE"));
            tvModeDesc.setText(en ? "Tap the button or pick a banking app below to pause settings temporarily."
                    : "دوس على الزرار أو اختار أي تطبيق بنكي تحت لقفل الإعدادات مؤقتاً.");
            btnMainToggle.setText(en ? "Enable Pay Mode (Disable All)" : "فعّل وضع الدفع (اقفل الكل)");
            btnMainToggle.setBackgroundResource(R.drawable.bg_btn_pay);
            btnEnforceLock.setVisibility(View.GONE);
        }

        updateTimerLiveText();

        int mins = PayModeController.getTimerMinutes(this);
        styleTimerChip(btnTimer0, mins == 0);
        styleTimerChip(btnTimer3, mins == 3);
        styleTimerChip(btnTimer5, mins == 5);
        styleTimerChip(btnTimer15, mins == 15);

        renderBankButtons();

        bindingChecks = true;
        cbDev.setChecked(sp.getBoolean(PayModeController.KEY_OPT_DEV, true));
        cbAdb.setChecked(sp.getBoolean(PayModeController.KEY_OPT_ADB, true));
        cbAdbWifi.setChecked(sp.getBoolean(PayModeController.KEY_OPT_ADB_WIFI, true));
        cbAcc.setChecked(sp.getBoolean(PayModeController.KEY_OPT_ACC, true));
        cbAutoLaunch.setChecked(sp.getBoolean(PayModeController.KEY_OPT_AUTO_LAUNCH, false));
        bindingChecks = false;

        String onLbl = en ? "ON" : "شغال";
        String offLbl = en ? "OFF" : "مقفول";
        setPill(tvStatusDev, PayModeController.isDevOptionsOn(this), onLbl, offLbl);
        setPill(tvStatusAdb, PayModeController.isAdbOn(this), onLbl, offLbl);
        setPill(tvStatusAdbWifi, PayModeController.isAdbWifiOn(this), onLbl, offLbl);

        String rawAcc = PayModeController.getEnabledAccessibilityRaw(this);
        int accCount = PayModeController.countServices(rawAcc);
        boolean accOn = PayModeController.isAccessibilityMasterOn(this) || accCount > 0;
        setPill(tvStatusAcc, accOn, accCount > 0 ? (accCount + " " + onLbl) : onLbl, offLbl);

        if (payMode) {
            List<String> saved = new ArrayList<>();
            if (sp.getBoolean(PayModeController.KEY_SAVED_DEV, false)) saved.add(en ? "Dev Options" : "وضع المطور");
            if (sp.getBoolean(PayModeController.KEY_SAVED_ADB, false)) saved.add("USB ADB");
            if (sp.getBoolean(PayModeController.KEY_SAVED_ADB_WIFI, false)) saved.add("Wireless ADB");
            String savedAccRaw = sp.getString(PayModeController.KEY_SAVED_ACC_SERVICES, "");
            int savedAcc = PayModeController.countServices(savedAccRaw);
            if (savedAcc > 0) saved.add(PayModeController.summarizeServices(savedAccRaw));
            else if (sp.getBoolean(PayModeController.KEY_SAVED_ACC_ENABLED, false)) saved.add(en ? "Accessibility" : "إمكانية الوصول");
            tvSavedHint.setVisibility(View.VISIBLE);
            tvSavedHint.setText(saved.isEmpty()
                    ? (en ? "Saved to restore: none" : "محفوظ للاسترجاع: لا توجد إعدادات كانت شغالة قبل القفل.")
                    : ((en ? "Saved to restore: " : "محفوظ للاسترجاع: ") + String.join(" • ", saved)));
        } else if (accCount > 0) {
            tvSavedHint.setVisibility(View.VISIBLE);
            tvSavedHint.setText((en ? "Active services: " : "الخدمات الشغالة حالياً: ")
                    + PayModeController.summarizeServices(rawAcc));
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
            tvTimerLive.setText(Lang.t(this, "جاري الرجوع التلقائي الآن...", "Auto-restoring now..."));
            return;
        }
        long totalSec = (remMs + 999) / 1000;
        long m = totalSec / 60;
        long s = totalSec % 60;
        String hhmm = new SimpleDateFormat("hh:mm a", Locale.ROOT).format(new Date(restoreAt));
        tvTimerLive.setVisibility(View.VISIBLE);
        tvTimerLive.setText(Lang.isEn(this)
                ? String.format(Locale.ROOT, "Auto-restore in %02d:%02d (at %s)", m, s, hhmm)
                : String.format(Locale.ROOT, "مؤقّت الرجوع التلقائي: متبقي %02d:%02d (الساعة %s)", m, s, hhmm));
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
            empty.setText(Lang.t(this,
                    "مفيش تطبيقات بنكية مختارة — دوس «+ اختيار» عشان تضيف Tap Pay أو إنستاباي أو غيرهم.",
                    "No banking apps selected — tap \"+ Pick\" to add Tap Pay, InstaPay, or others."));
            empty.setTextColor(Color.parseColor("#94A3B8"));
            empty.setTextSize(12f);
            containerBankApps.addView(empty);
            return;
        }

        PayModeController.prefs(this).edit()
                .putString(PayModeController.KEY_TARGET_PKG, banks.get(0).pkg)
                .putString(PayModeController.KEY_TARGET_LABEL, banks.get(0).label)
                .apply();

        float density = getResources().getDisplayMetrics().density;
        int gap = Math.round(8 * density);
        int height = Math.round(44 * density);
        String prefix = Lang.t(this, "قفل وفتح ", "Lock & Open ");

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
            b.setText(prefix + app.label);
            b.setAllCaps(false);
            b.setStateListAnimator(null);
            b.setTextSize(12.5f);
            b.setTextColor(Color.parseColor("#E0F2FE"));
            b.setBackgroundResource(R.drawable.bg_pill_on);
            b.setSingleLine(true);
            b.setOnClickListener(v -> launchBankWithPayMode(app));

            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, height, 1f);
            if (i % 2 == 0 && i + 1 < banks.size()) blp.setMarginEnd(gap);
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
        } catch (Throwable ignored) {}
    }

    private void showBatteryHealthDialog() {
        ModernDialog.showBatteryHealth(this, this::runBatteryHealthEnable, () -> BatteryHealthHelper.openBatterySettings(this));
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
        Toast.makeText(this, Lang.t(this,
                "فعّل التطبيق أولاً بالتفعيل اللاسلكي المباشر (مرة واحدة بدون كمبيوتر)",
                "Activate the app first via Direct Wireless Activation (one-time, no PC)"), Toast.LENGTH_LONG).show();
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
                () -> copyText("TapPayGuard Log", PayModeController.getLogText(this),
                        Lang.t(this, "اتنسخ السجل", "Log copied")),
                () -> {
                    PayModeController.clearLog(this);
                    Toast.makeText(this, Lang.t(this, "اتمسح السجل", "Log cleared"), Toast.LENGTH_SHORT).show();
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
        Toast.makeText(this, Lang.t(this,
                "اضغط مطولاً على الشاشة الرئيسية ← الويدجت ← زرار وضع الدفع",
                "Long-press Home Screen → Widgets → Pay Mode Toggle"), Toast.LENGTH_LONG).show();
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
            if (currentPkgs.contains(pkg)) score = 4;
            else if (low.contains("tappay") || low.contains("tap pay") || low.contains("instapay")
                    || pkg.equals("eg.com.nbe.ebc.hce.prod") || pkg.equals("com.egyptianbanks.instapay")) score = 3;
            else if (low.contains("nbe") || low.contains("alahly") || low.contains("ahly")
                    || low.contains("الأهلي") || low.contains("الاهلي") || low.contains("banquemisr") || low.contains("cib")) score = 2;
            else if (low.contains("pay") || low.contains("bank") || low.contains("wallet")) score = 1;
            entries.add(new AppEntry(label, pkg, score));
        }

        Collections.sort(entries, (a, b) -> {
            if (a.score != b.score) return Integer.compare(b.score, a.score);
            return a.label.compareToIgnoreCase(b.label);
        });

        List<ModernDialog.PickerItem> pickerItems = new ArrayList<>();
        for (AppEntry e : entries) {
            pickerItems.add(new ModernDialog.PickerItem(e.label, e.pkg, e.score >= 2, currentPkgs.contains(e.pkg)));
        }

        ModernDialog.showBankPicker(this, pickerItems, selected -> {
            PayModeController.saveBankApps(this, selected);
            refreshUi();
            Toast.makeText(this, Lang.t(this,
                    "تم حفظ " + selected.size() + " تطبيقات بنكية ✓",
                    "Saved " + selected.size() + " banking apps ✓"), Toast.LENGTH_SHORT).show();
        });
    }
}
