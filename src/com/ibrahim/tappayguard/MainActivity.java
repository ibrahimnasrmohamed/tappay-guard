package com.ibrahim.tappayguard;

import android.Manifest;
import android.annotation.SuppressLint;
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
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Tap Pay Guard v4.0 (Rust Edition) — Thin Android Host for the Native Rust UI Engine.
 * The entire interface and SPAKE25519 core run from compiled Rust (`libtappay_rust.so`),
 * while this activity bridges Android system APIs (Settings, NFC, Widgets, Notifications).
 */
public class MainActivity extends Activity implements ShizukuBridge.Listener {

    private static final String ADB_COMMAND =
            "adb shell pm grant com.ibrahim.tappayguard android.permission.WRITE_SECURE_SETTINGS";
    private static final String SHIZUKU_DOWNLOAD_URL = "https://shizuku.rikka.app/download/";
    private static final String CUBE_ACR_PLAY_URL =
            "https://play.google.com/store/apps/details?id=com.catalinagroup.callrecorder";
    private static final String CUBE_HELPER_APK_URL =
            "https://cubeacr.app/distrib/CubeACR_Helper_1.0.42.apk";
    private static final String CUBE_HELPER_PAGE_URL =
            "https://cubeacr.app/helper.html";
    private static final String PKG_CUBE_ACR = "com.catalinagroup.callrecorder";
    private static final String PKG_CUBE_HELPER = "com.catalinagroup.callrecorder.helper";
    private static final int REQ_NOTIF = 101;
    private static final int REQ_SHIZUKU = 202;
    private static final int REQ_SHIZUKU_BH = 203;

    private WebView webView;
    private boolean pageReady = false;
    private int topInsetDp = 28;
    private int bottomInsetDp = 16;

    private boolean pendingAutoGrant = false;
    private boolean pendingBatteryHealth = false;
    private boolean autoGrantRunning = false;
    private boolean batteryHealthRunning = false;
    private boolean manualShowPermCard = false;
    private String lastAutoTriedClipCode = "";

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable timerTicker = new Runnable() {
        @Override
        public void run() {
            if (pageReady && PayModeController.isPayModeActive(MainActivity.this)
                    && PayModeController.getRestoreAtMs(MainActivity.this) > 0L) {
                pushStateToRustUi();
                uiHandler.postDelayed(this, 1000);
            }
        }
    };

    private final BroadcastReceiver wirelessStatusReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            boolean granted = intent.getBooleanExtra(WirelessPairingService.EXTRA_GRANTED, false);
            if (granted) manualShowPermCard = false;
            pushStateToRustUi();
        }
    };

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        applyDarkSystemBars();
        ShizukuBridge.addListener(this);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#070B14"));
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);

        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(false);
        ws.setAllowFileAccess(false);
        ws.setAllowContentAccess(false);
        ws.setBuiltInZoomControls(false);
        ws.setDisplayZoomControls(false);

        webView.addJavascriptInterface(new HostJsBridge(), "TapPayHost");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri != null && "tappay.local".equals(uri.getHost())
                        && uri.getPath() != null && uri.getPath().startsWith("/res/")) {
                    String name = uri.getPath().substring("/res/".length());
                    if (name.endsWith(".png")) {
                        name = name.substring(0, name.length() - 4);
                    }
                    int resId = getResources().getIdentifier(name, "drawable", getPackageName());
                    if (resId != 0) {
                        try {
                            InputStream is = getResources().openRawResource(resId);
                            return new WebResourceResponse("image/png", null, is);
                        } catch (Throwable ignored) {
                        }
                    }
                }
                return super.shouldInterceptRequest(view, request);
            }
        });

        setContentView(webView);
        hookSystemInsets();

        // Render complete UI directly from compiled native Rust (`libtappay_rust.so`)
        String rustHtml = RustBridge.renderUiHtml();
        webView.loadDataWithBaseURL("https://tappay.local/", rustHtml, "text/html", "UTF-8", null);

        maybeRequestNotificationPermission();

        IntentFilter wf = new IntentFilter(WirelessPairingService.ACTION_STATUS_BROADCAST);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(wirelessStatusReceiver, wf, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(wirelessStatusReceiver, wf);
        }
    }

    private void applyDarkSystemBars() {
        try {
            Window w = getWindow();
            w.setStatusBarColor(Color.parseColor("#070B14"));
            w.setNavigationBarColor(Color.parseColor("#070B14"));
        } catch (Throwable ignored) {
        }
    }

    private void hookSystemInsets() {
        final float density = getResources().getDisplayMetrics().density;
        webView.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                topInsetDp = Math.round(bars.top / density);
                bottomInsetDp = Math.round(bars.bottom / density);
            } else {
                topInsetDp = Math.round(insets.getSystemWindowInsetTop() / density);
                bottomInsetDp = Math.round(insets.getSystemWindowInsetBottom() / density);
            }
            if (pageReady) {
                evalJs("setInsets(" + topInsetDp + "," + bottomInsetDp + ")");
            }
            return insets;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pageReady) pushStateToRustUi();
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
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (webView != null && pageReady) {
            webView.evaluateJavascript(
                    "(function(){var m=document.getElementById('modalBackdrop');if(m&&m.classList.contains('open')){closeModal();return '1';}return '0';})()",
                    val -> {
                        if (!"\"1\"".equals(val)) {
                            MainActivity.super.onBackPressed();
                        }
                    }
            );
        } else {
            super.onBackPressed();
        }
    }

    @Override
    public void onBinderStateChanged() {
        runOnUiThread(() -> {
            pushStateToRustUi();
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
                else toast(Lang.t(this, "تم رفض إذن Shizuku", "Shizuku permission denied"));
            });
        } else if (requestCode == REQ_SHIZUKU_BH) {
            runOnUiThread(() -> {
                pendingBatteryHealth = false;
                if (granted) executeBatteryHealthNow();
                else toast(Lang.t(this, "تم رفض إذن Shizuku", "Shizuku permission denied"));
            });
        }
    }

    private void evalJs(String js) {
        if (webView == null) return;
        runOnUiThread(() -> {
            try {
                webView.evaluateJavascript(js, null);
            } catch (Throwable ignored) {
            }
        });
    }

    private void pushStateToRustUi() {
        if (!pageReady) return;
        try {
            final boolean en = Lang.isEn(this);
            SharedPreferences sp = PayModeController.prefs(this);
            boolean payMode = PayModeController.isPayModeActive(this);

            JSONObject obj = new JSONObject();
            obj.put("en", en);
            obj.put("hasPerm", PayModeController.hasWritePermission(this));
            obj.put("manualShowPerm", manualShowPermCard);
            obj.put("nfcSupported", PayModeController.isNfcSupported(this));
            obj.put("nfcEnabled", PayModeController.isNfcEnabled(this));
            obj.put("payMode", payMode);
            obj.put("timerMinutes", PayModeController.getTimerMinutes(this));
            obj.put("detectedPort", WirelessPairingService.latestPairingPort > 0
                    ? WirelessPairingService.latestPairingPort : 0);

            JSONArray driftedArr = new JSONArray();
            if (payMode) {
                for (String item : PayModeController.getDriftedOnItems(this)) {
                    driftedArr.put(item);
                }
            }
            obj.put("drifted", driftedArr);

            String timerLive = "";
            if (payMode) {
                long restoreAt = PayModeController.getRestoreAtMs(this);
                if (restoreAt > 0L) {
                    long rem = restoreAt - System.currentTimeMillis();
                    String hhmm = new SimpleDateFormat("hh:mm a", Locale.ROOT).format(new Date(restoreAt));
                    timerLive = RustBridge.formatCountdown(rem, hhmm, en);
                }
            }
            obj.put("timerLiveText", timerLive);

            JSONArray banksArr = new JSONArray();
            List<PayModeController.BankApp> banks = PayModeController.getBankApps(this);
            if (!banks.isEmpty()) {
                sp.edit()
                        .putString(PayModeController.KEY_TARGET_PKG, banks.get(0).pkg)
                        .putString(PayModeController.KEY_TARGET_LABEL, banks.get(0).label)
                        .apply();
            }
            for (PayModeController.BankApp b : banks) {
                JSONObject bo = new JSONObject();
                bo.put("pkg", b.pkg);
                bo.put("label", b.label);
                banksArr.put(bo);
            }
            obj.put("banks", banksArr);

            obj.put("optDev", sp.getBoolean(PayModeController.KEY_OPT_DEV, true));
            obj.put("optAdb", sp.getBoolean(PayModeController.KEY_OPT_ADB, true));
            obj.put("optAdbWifi", sp.getBoolean(PayModeController.KEY_OPT_ADB_WIFI, true));
            obj.put("optAcc", sp.getBoolean(PayModeController.KEY_OPT_ACC, true));
            obj.put("optAutoLaunch", sp.getBoolean(PayModeController.KEY_OPT_AUTO_LAUNCH, false));

            obj.put("devOn", PayModeController.isDevOptionsOn(this));
            obj.put("adbOn", PayModeController.isAdbOn(this));
            obj.put("adbWifiOn", PayModeController.isAdbWifiOn(this));

            String rawAcc = PayModeController.getEnabledAccessibilityRaw(this);
            int accCount = RustBridge.countServices(rawAcc);
            boolean accOn = PayModeController.isAccessibilityMasterOn(this) || accCount > 0;
            obj.put("accOn", accOn);
            obj.put("accCount", accCount);

            String savedHint = "";
            if (payMode) {
                List<String> saved = new ArrayList<>();
                if (sp.getBoolean(PayModeController.KEY_SAVED_DEV, false)) saved.add(en ? "Dev Options" : "وضع المطور");
                if (sp.getBoolean(PayModeController.KEY_SAVED_ADB, false)) saved.add("USB ADB");
                if (sp.getBoolean(PayModeController.KEY_SAVED_ADB_WIFI, false)) saved.add("Wireless ADB");
                String savedAccRaw = sp.getString(PayModeController.KEY_SAVED_ACC_SERVICES, "");
                int savedAcc = RustBridge.countServices(savedAccRaw);
                if (savedAcc > 0) saved.add(RustBridge.summarizeServices(savedAccRaw, en));
                else if (sp.getBoolean(PayModeController.KEY_SAVED_ACC_ENABLED, false))
                    saved.add(en ? "Accessibility" : "إمكانية الوصول");
                savedHint = saved.isEmpty()
                        ? (en ? "Saved to restore: none" : "محفوظ للاسترجاع: لا توجد إعدادات كانت شغالة قبل القفل.")
                        : ((en ? "Saved to restore: " : "محفوظ للاسترجاع: ") + String.join(" • ", saved));
            } else if (accCount > 0) {
                savedHint = (en ? "Active services: " : "الخدمات الشغالة حالياً: ")
                        + RustBridge.summarizeServices(rawAcc, en);
            }
            obj.put("savedHint", savedHint);
            obj.put("cubeAcrInstalled", isPackageInstalled(PKG_CUBE_ACR));
            obj.put("cubeHelperInstalled", isPackageInstalled(PKG_CUBE_HELPER));

            evalJs("applyState(" + obj.toString() + ")");
        } catch (Throwable ignored) {
        }
    }

    private class HostJsBridge {
        @JavascriptInterface
        public void dispatch(String action, String payload) {
            runOnUiThread(() -> handleJsAction(action, payload == null ? "" : payload));
        }
    }

    private void handleJsAction(String action, String payload) {
        switch (action) {
            case "ready":
                pageReady = true;
                evalJs("setInsets(" + topInsetDp + "," + bottomInsetDp + ")");
                pushStateToRustUi();
                uiHandler.removeCallbacks(timerTicker);
                uiHandler.post(timerTicker);
                break;

            case "toggleLang":
                Lang.toggleLanguage(this);
                pushStateToRustUi();
                break;

            case "topActivate":
                if (!PayModeController.hasWritePermission(this)) {
                    startWirelessSelfActivation();
                } else {
                    manualShowPermCard = !manualShowPermCard;
                    pushStateToRustUi();
                }
                break;

            case "startWireless":
                startWirelessSelfActivation();
                break;

            case "shizukuGrant":
                onShizukuGrantClicked();
                break;

            case "copyAdb":
                copyText("ADB Command", ADB_COMMAND, Lang.t(this, "اتنسخ أمر ADB", "ADB command copied"));
                break;

            case "openNfc":
                PayModeController.openNfcSettings(this);
                break;

            case "openDevSettings":
                openDeveloperSettings();
                break;

            case "togglePayMode":
                onToggleClicked();
                break;

            case "enforceLock": {
                PayModeController.ToggleResult res = PayModeController.enterPayMode(this, true);
                Toast.makeText(this, res.message, res.hasRemaining ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
                pushStateToRustUi();
                break;
            }

            case "launchBank":
                launchBankPackage(payload);
                break;

            case "setTimer":
                try {
                    int mins = Integer.parseInt(payload.trim());
                    PayModeController.setTimerMinutes(this, mins);
                    pushStateToRustUi();
                    toast(mins == 0
                            ? Lang.t(this, "تم إيقاف مؤقّت الرجوع التلقائي", "Auto-restore timer disabled")
                            : Lang.t(this, "مؤقّت الرجوع التلقائي: " + mins + " دقايق", "Auto-restore timer: " + mins + " min"));
                } catch (Throwable ignored) {}
                break;

            case "setOpt": {
                int sep = payload.indexOf(':');
                if (sep > 0) {
                    String k = payload.substring(0, sep);
                    boolean v = "1".equals(payload.substring(sep + 1));
                    PayModeController.prefs(this).edit().putBoolean(k, v).apply();
                }
                break;
            }

            case "pinWidget":
                requestPinWidget();
                break;

            case "requestBatteryModal":
                sendBatteryModalData();
                break;

            case "enableBatteryHealth":
                onEnableBatteryHealthClicked();
                break;

            case "openBatterySettings":
                BatteryHealthHelper.openBatterySettings(this);
                break;

            case "openCubeAcr":
                if (!PayModeController.launchPackage(this, PKG_CUBE_ACR)) {
                    openUrl(CUBE_ACR_PLAY_URL);
                }
                break;

            case "downloadCubeAcr":
                openUrl(CUBE_ACR_PLAY_URL);
                break;

            case "downloadCubeHelper":
                openUrl(CUBE_HELPER_APK_URL);
                break;

            case "openCubeHelperPage":
                openUrl(CUBE_HELPER_PAGE_URL);
                break;

            case "openAccSettings":
                try {
                    Intent acc = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
                    acc.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(acc);
                } catch (Throwable ignored) {}
                break;

            case "requestLogModal":
                evalJs("showLogModalData(" + JSONObject.quote(PayModeController.getLogText(this)) + ")");
                break;

            case "copyLog":
                copyText("TapPay Log", PayModeController.getLogText(this),
                        Lang.t(this, "اتنسخ السجل", "Log copied"));
                break;

            case "clearLog":
                PayModeController.clearLog(this);
                evalJs("showLogModalData(" + JSONObject.quote(PayModeController.getLogText(this)) + ")");
                toast(Lang.t(this, "تم مسح السجل", "Log cleared"));
                break;

            case "manualPair": {
                int sep = payload.indexOf(':');
                if (sep > 0) {
                    try {
                        int port = Integer.parseInt(payload.substring(0, sep).trim());
                        String code = payload.substring(sep + 1).trim();
                        triggerManualPair(port, code);
                        toast(Lang.t(this,
                                "جاري الإقران والتفعيل على بورت " + port + "...",
                                "Pairing & activating on port " + port + "..."));
                    } catch (Throwable ignored) {}
                }
                break;
            }

            case "requestBankPicker":
                sendBankPickerData();
                break;

            case "saveBanks": {
                List<PayModeController.BankApp> selected = new ArrayList<>();
                if (!payload.trim().isEmpty()) {
                    for (String line : payload.split("\n")) {
                        int sep = line.indexOf('|');
                        if (sep > 0) {
                            selected.add(new PayModeController.BankApp(
                                    line.substring(0, sep).trim(),
                                    line.substring(sep + 1).trim()));
                        }
                    }
                }
                PayModeController.saveBankApps(this, selected);
                pushStateToRustUi();
                toast(Lang.t(this, "تم حفظ التطبيقات البنكية ✓", "Banking apps saved ✓"));
                break;
            }

            case "toast":
                toast(payload);
                break;
        }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private void sendBatteryModalData() {
        try {
            JSONObject d = new JSONObject();
            d.put("summary", BatteryHealthHelper.getLiveBatterySummary(this));
            evalJs("showBatteryModalData(" + d.toString() + ")");
        } catch (Throwable ignored) {}
    }

    private void onEnableBatteryHealthClicked() {
        if (!PayModeController.hasWritePermission(this)) {
            startWirelessSelfActivation();
            return;
        }
        if (ShizukuBridge.isConnected() && !ShizukuBridge.hasPermission()) {
            pendingBatteryHealth = true;
            ShizukuBridge.requestPermission(REQ_SHIZUKU_BH);
            return;
        }
        executeBatteryHealthNow();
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
                Toast.makeText(this, res.summary, Toast.LENGTH_LONG).show();
                sendBatteryModalData();
            });
        }).start();
    }

    private void sendBankPickerData() {
        new Thread(() -> {
            try {
                PackageManager pm = getPackageManager();
                Intent q = new Intent(Intent.ACTION_MAIN, null);
                q.addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> resolved = pm.queryIntentActivities(q, 0);

                Set<String> existing = new HashSet<>();
                for (PayModeController.BankApp b : PayModeController.getBankApps(this)) {
                    existing.add(b.pkg);
                }

                List<PayModeController.BankApp> all = new ArrayList<>();
                Set<String> seen = new HashSet<>();
                for (ResolveInfo ri : resolved) {
                    String pkg = ri.activityInfo.packageName;
                    if (getPackageName().equals(pkg) || !seen.add(pkg)) continue;
                    CharSequence cs = ri.loadLabel(pm);
                    all.add(new PayModeController.BankApp(pkg, cs != null ? cs.toString() : pkg));
                }
                Collections.sort(all, (a, b) -> {
                    boolean aSel = existing.contains(a.pkg);
                    boolean bSel = existing.contains(b.pkg);
                    if (aSel != bSel) return aSel ? -1 : 1;
                    return a.label.compareToIgnoreCase(b.label);
                });

                JSONArray arr = new JSONArray();
                for (PayModeController.BankApp a : all) {
                    JSONObject o = new JSONObject();
                    o.put("pkg", a.pkg);
                    o.put("label", a.label);
                    o.put("checked", existing.contains(a.pkg));
                    arr.put(o);
                }
                evalJs("showBankPickerData(" + arr.toString() + ")");
            } catch (Throwable ignored) {}
        }).start();
    }

    private void onToggleClicked() {
        if (!PayModeController.hasWritePermission(this)) {
            startWirelessSelfActivation();
            return;
        }
        PayModeController.ToggleResult res = PayModeController.toggle(this);
        Toast.makeText(this, res.message, res.hasRemaining ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
        pushStateToRustUi();
        uiHandler.removeCallbacks(timerTicker);
        uiHandler.post(timerTicker);

        if (res.ok && res.payModeNow && !res.hasRemaining
                && PayModeController.prefs(this).getBoolean(PayModeController.KEY_OPT_AUTO_LAUNCH, false)) {
            uiHandler.postDelayed(() ->
                    PayModeController.launchTargetAppIfConfigured(getApplicationContext()), 250);
        }
    }

    private void launchBankPackage(String pkg) {
        if (!PayModeController.hasWritePermission(this)) {
            startWirelessSelfActivation();
            return;
        }
        if (!PayModeController.isPayModeActive(this)) {
            PayModeController.ToggleResult res = PayModeController.enterPayMode(this, false);
            Toast.makeText(this, res.message, res.hasRemaining ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
            pushStateToRustUi();
            if (!res.ok || res.hasRemaining) return;
            uiHandler.postDelayed(() -> PayModeController.launchPackage(getApplicationContext(), pkg), 250);
        } else {
            List<String> drifted = PayModeController.getDriftedOnItems(this);
            if (!drifted.isEmpty()) {
                PayModeController.ToggleResult res = PayModeController.enterPayMode(this, true);
                pushStateToRustUi();
                if (res.hasRemaining) {
                    Toast.makeText(this, res.message, Toast.LENGTH_LONG).show();
                    return;
                }
            }
            PayModeController.launchPackage(getApplicationContext(), pkg);
        }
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
        evalJs("openWirelessWizardModal()");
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
            evalJs("openManualPairModal('', " + JSONObject.quote(code) + ")");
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
            toast(Lang.t(this, "الصلاحية مفعّلة بالفعل ✓", "Permission already granted ✓"));
            pushStateToRustUi();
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
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(SHIZUKU_DOWNLOAD_URL));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Throwable ignored) {}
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
                if (PayModeController.hasWritePermission(this)) {
                    manualShowPermCard = false;
                    PayModeController.appendLog(this, "WRITE_SECURE_SETTINGS granted via Shizuku ✓");
                    toast(Lang.t(this, "تم التفعيل بنجاح ✓", "Activated successfully ✓"));
                } else {
                    Toast.makeText(this, Lang.t(this, "تعذّر التفعيل: ", "Activation failed: ")
                            + (finalErr != null ? finalErr : ""), Toast.LENGTH_LONG).show();
                }
                pushStateToRustUi();
            });
        }).start();
    }

    private void maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
            }
        }
    }

    private boolean isPackageInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void openUrl(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            toast(url);
        }
    }

    private void copyText(String label, String text, String toastMsg) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            toast(toastMsg);
        }
    }

    private void requestPinWidget() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AppWidgetManager awm = AppWidgetManager.getInstance(this);
            ComponentName provider = new ComponentName(this, PayModeWidgetProvider.class);
            if (awm != null && awm.isRequestPinAppWidgetSupported()) {
                awm.requestPinAppWidget(provider, null, null);
                return;
            }
        }
        Toast.makeText(this, Lang.t(this,
                "اضغط مطولاً على الشاشة الرئيسية ← الويدجت ← وضع الدفع",
                "Long-press Home Screen → Widgets → Pay Mode Toggle"), Toast.LENGTH_LONG).show();
    }
}
