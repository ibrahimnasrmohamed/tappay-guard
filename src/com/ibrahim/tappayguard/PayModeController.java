package com.ibrahim.tappayguard;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.nfc.NfcAdapter;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.service.quicksettings.TileService;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class PayModeController {
    public static final String PREFS_NAME = "tappay_guard_prefs";
    public static final String KEY_PAY_MODE_ACTIVE = "pay_mode_active";

    public static final String KEY_OPT_DEV = "opt_dev";
    public static final String KEY_OPT_ADB = "opt_adb";
    public static final String KEY_OPT_ADB_WIFI = "opt_adb_wifi";
    public static final String KEY_OPT_ACC = "opt_acc";
    public static final String KEY_OPT_AUTO_LAUNCH = "opt_auto_launch";
    public static final String KEY_TARGET_PKG = "target_pkg";
    public static final String KEY_TARGET_LABEL = "target_label";

    public static final String KEY_TIMER_MINUTES = "timer_minutes";
    public static final String KEY_RESTORE_AT_MS = "restore_at_ms";
    public static final String KEY_BANK_APPS = "bank_apps_v2";
    public static final String KEY_BANK_APPS_SEEDED = "bank_apps_seeded_v2";

    public static final String KEY_SAVED_DEV = "saved_dev";
    public static final String KEY_SAVED_ADB = "saved_adb";
    public static final String KEY_SAVED_ADB_WIFI = "saved_adb_wifi";
    public static final String KEY_SAVED_ACC_ENABLED = "saved_acc_enabled";
    public static final String KEY_SAVED_ACC_SERVICES = "saved_acc_services";
    public static final String KEY_EVENT_LOG = "event_log";

    public static final String SETTING_ADB_WIFI = "adb_wifi_enabled";

    public static final String ACTION_TOGGLE = "com.ibrahim.tappayguard.ACTION_TOGGLE";
    public static final String ACTION_RESTORE = "com.ibrahim.tappayguard.ACTION_RESTORE";
    public static final String ACTION_REFRESH = "com.ibrahim.tappayguard.ACTION_REFRESH";
    public static final String ACTION_AUTO_RESTORE_ALARM = "com.ibrahim.tappayguard.ACTION_AUTO_RESTORE_ALARM";

    private static final String CHANNEL_ID = "tappay_mode_channel";
    private static final int NOTIF_ID = 4401;
    private static final int ALARM_REQ_CODE = 4409;
    private static final int MAX_LOG_LINES = 30;

    public static class ToggleResult {
        public final boolean ok;
        public final boolean payModeNow;
        public final String message;
        public final boolean hasRemaining;

        public ToggleResult(boolean ok, boolean payModeNow, String message, boolean hasRemaining) {
            this.ok = ok;
            this.payModeNow = payModeNow;
            this.message = message;
            this.hasRemaining = hasRemaining;
        }
    }

    public static class BankApp {
        public final String pkg;
        public final String label;

        public BankApp(String pkg, String label) {
            this.pkg = pkg;
            this.label = label;
        }
    }

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean hasWritePermission(Context ctx) {
        return ctx.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean isPayModeActive(Context ctx) {
        return prefs(ctx).getBoolean(KEY_PAY_MODE_ACTIVE, false);
    }

    public static int getTimerMinutes(Context ctx) {
        return prefs(ctx).getInt(KEY_TIMER_MINUTES, 5);
    }

    public static void setTimerMinutes(Context ctx, int minutes) {
        prefs(ctx).edit().putInt(KEY_TIMER_MINUTES, minutes).apply();
        if (isPayModeActive(ctx)) {
            if (minutes > 0) {
                scheduleAutoRestoreTimer(ctx, minutes);
            } else {
                cancelAutoRestoreTimer(ctx);
            }
            showPayModeNotification(ctx);
        }
    }

    public static long getRestoreAtMs(Context ctx) {
        return prefs(ctx).getLong(KEY_RESTORE_AT_MS, 0L);
    }

    public static boolean isNfcSupported(Context ctx) {
        try {
            return NfcAdapter.getDefaultAdapter(ctx) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isNfcEnabled(Context ctx) {
        try {
            NfcAdapter adapter = NfcAdapter.getDefaultAdapter(ctx);
            return adapter != null && adapter.isEnabled();
        } catch (Throwable t) {
            return false;
        }
    }

    public static void openNfcSettings(Context ctx) {
        try {
            Intent i = new Intent(Settings.ACTION_NFC_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable ignored) {
            try {
                Intent fallback = new Intent(Settings.ACTION_WIRELESS_SETTINGS);
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(fallback);
            } catch (Throwable ignored2) {
            }
        }
    }

    public static boolean isDevOptionsOn(Context ctx) {
        return getGlobalInt(ctx, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1;
    }

    public static boolean isAdbOn(Context ctx) {
        return getGlobalInt(ctx, Settings.Global.ADB_ENABLED, 0) == 1;
    }

    public static boolean isAdbWifiOn(Context ctx) {
        return getGlobalInt(ctx, SETTING_ADB_WIFI, 0) == 1;
    }

    public static String getEnabledAccessibilityRaw(Context ctx) {
        try {
            String s = Settings.Secure.getString(
                    ctx.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            );
            if (s == null || "null".equalsIgnoreCase(s.trim())) {
                return "";
            }
            return s.trim();
        } catch (Throwable t) {
            return "";
        }
    }

    public static boolean isAccessibilityMasterOn(Context ctx) {
        try {
            return Settings.Secure.getInt(
                    ctx.getContentResolver(),
                    Settings.Secure.ACCESSIBILITY_ENABLED,
                    0
            ) == 1;
        } catch (Throwable t) {
            return false;
        }
    }

    public static int countServices(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return 0;
        }
        int count = 0;
        for (String part : raw.split(":")) {
            if (!part.trim().isEmpty()) {
                count++;
            }
        }
        return count;
    }

    public static String summarizeServices(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return "لا يوجد";
        }
        List<String> names = new ArrayList<>();
        for (String part : raw.split(":")) {
            String t = part.trim();
            if (t.isEmpty()) continue;
            String low = t.toLowerCase(Locale.ROOT);
            if (low.contains("catalinagroup")) {
                names.add("Cube Helper");
            } else if (low.contains("shizuku")) {
                names.add("Shizuku-Next");
            } else if (low.contains("talkback")) {
                names.add("TalkBack");
            } else {
                int slash = t.indexOf('/');
                String pkg = slash > 0 ? t.substring(0, slash) : t;
                int dot = pkg.lastIndexOf('.');
                names.add(dot >= 0 ? pkg.substring(dot + 1) : pkg);
            }
        }
        return names.isEmpty() ? "لا يوجد" : String.join("، ", names);
    }

    public static int getGlobalInt(Context ctx, String key, int def) {
        try {
            return Settings.Global.getInt(ctx.getContentResolver(), key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    public static List<String> getDriftedOnItems(Context ctx) {
        SharedPreferences sp = prefs(ctx);
        List<String> on = new ArrayList<>();
        if (sp.getBoolean(KEY_OPT_DEV, true) && isDevOptionsOn(ctx)) {
            on.add("وضع المطور");
        }
        if (sp.getBoolean(KEY_OPT_ADB, true) && isAdbOn(ctx)) {
            on.add("USB ADB");
        }
        if (sp.getBoolean(KEY_OPT_ADB_WIFI, true) && isAdbWifiOn(ctx)) {
            on.add("التصحيح اللاسلكي");
        }
        if (sp.getBoolean(KEY_OPT_ACC, true)) {
            String raw = getEnabledAccessibilityRaw(ctx);
            if (isAccessibilityMasterOn(ctx) || !raw.isEmpty()) {
                on.add("إمكانية الوصول (" + summarizeServices(raw) + ")");
            }
        }
        return on;
    }

    public static ToggleResult toggle(Context ctx) {
        if (isPayModeActive(ctx)) {
            return exitPayMode(ctx);
        } else {
            return enterPayMode(ctx, false);
        }
    }

    public static ToggleResult enterPayMode(Context ctx) {
        return enterPayMode(ctx, false);
    }

    public static ToggleResult enterPayMode(Context ctx, boolean enforceOnly) {
        if (!hasWritePermission(ctx)) {
            appendLog(ctx, "فشل القفل: صلاحية WRITE_SECURE_SETTINGS غير مفعّلة");
            return new ToggleResult(false, false, "لازم تفعّل الصلاحية الأول", true);
        }

        SharedPreferences sp = prefs(ctx);
        ContentResolver cr = ctx.getContentResolver();

        boolean optDev = sp.getBoolean(KEY_OPT_DEV, true);
        boolean optAdb = sp.getBoolean(KEY_OPT_ADB, true);
        boolean optAdbWifi = sp.getBoolean(KEY_OPT_ADB_WIFI, true);
        boolean optAcc = sp.getBoolean(KEY_OPT_ACC, true);

        boolean curDev = isDevOptionsOn(ctx);
        boolean curAdb = isAdbOn(ctx);
        boolean curAdbWifi = isAdbWifiOn(ctx);
        boolean curAccEnabled = isAccessibilityMasterOn(ctx);
        String curAccServices = getEnabledAccessibilityRaw(ctx);

        String beforeSummary = String.format(Locale.ROOT,
                "dev=%d adb=%d wifi=%d acc=%d(%d)",
                curDev ? 1 : 0, curAdb ? 1 : 0, curAdbWifi ? 1 : 0,
                curAccEnabled ? 1 : 0, countServices(curAccServices));

        if (!enforceOnly && !sp.getBoolean(KEY_PAY_MODE_ACTIVE, false)) {
            sp.edit()
                    .putBoolean(KEY_SAVED_DEV, optDev && curDev)
                    .putBoolean(KEY_SAVED_ADB, optAdb && curAdb)
                    .putBoolean(KEY_SAVED_ADB_WIFI, optAdbWifi && curAdbWifi)
                    .putBoolean(KEY_SAVED_ACC_ENABLED, optAcc && curAccEnabled)
                    .putString(KEY_SAVED_ACC_SERVICES, optAcc ? curAccServices : "")
                    .apply();
        } else if (enforceOnly && optAcc && !curAccServices.isEmpty()) {
            String existingSaved = sp.getString(KEY_SAVED_ACC_SERVICES, "");
            sp.edit()
                    .putString(KEY_SAVED_ACC_SERVICES, mergeServices(existingSaved, curAccServices))
                    .putBoolean(KEY_SAVED_ACC_ENABLED, sp.getBoolean(KEY_SAVED_ACC_ENABLED, false) || curAccEnabled)
                    .apply();
        }

        int attempts = 0;
        boolean stillDev = false, stillAdb = false, stillWifi = false, stillAcc = false;
        String finalAccRaw = "";
        while (attempts < 3) {
            attempts++;

            if (optAdbWifi && isAdbWifiOn(ctx)) {
                putGlobalIntSafe(cr, SETTING_ADB_WIFI, 0);
            }
            if (optAdb && isAdbOn(ctx)) {
                putGlobalIntSafe(cr, Settings.Global.ADB_ENABLED, 0);
            }
            if (optDev && isDevOptionsOn(ctx)) {
                putGlobalIntSafe(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0);
            }
            if (optAcc) {
                putSecureIntSafe(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 0);
                putSecureStringSafe(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "");
                if (attempts >= 2 && !getEnabledAccessibilityRaw(ctx).isEmpty()) {
                    putSecureStringSafe(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, null);
                    putSecureIntSafe(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 0);
                }
            }

            sleepQuietly(attempts == 1 ? 100 : 180);

            stillWifi = optAdbWifi && isAdbWifiOn(ctx);
            stillAdb = optAdb && isAdbOn(ctx);
            stillDev = optDev && isDevOptionsOn(ctx);
            finalAccRaw = getEnabledAccessibilityRaw(ctx);
            stillAcc = optAcc && (isAccessibilityMasterOn(ctx) || !finalAccRaw.isEmpty());

            if (!stillWifi && !stillAdb && !stillDev && !stillAcc) {
                break;
            }
        }

        List<String> failed = new ArrayList<>();
        if (stillDev) failed.add(Lang.t(ctx, "وضع المطور", "Developer Options"));
        if (stillAdb) failed.add(Lang.t(ctx, "تصحيح USB", "USB Debugging"));
        if (stillWifi) failed.add(Lang.t(ctx, "التصحيح اللاسلكي", "Wireless Debugging"));
        if (stillAcc) failed.add(Lang.t(ctx, "إمكانية الوصول", "Accessibility") + " (" + summarizeServices(finalAccRaw) + ")");

        sp.edit().putBoolean(KEY_PAY_MODE_ACTIVE, true).apply();

        // Schedule Auto-Restore Timer if configured
        int mins = getTimerMinutes(ctx);
        if (mins > 0) {
            scheduleAutoRestoreTimer(ctx, mins);
        } else {
            cancelAutoRestoreTimer(ctx);
        }

        vibrate(ctx, true);
        showPayModeNotification(ctx);
        refreshAllSurfaces(ctx);

        String afterSummary = String.format(Locale.ROOT,
                "dev=%d adb=%d wifi=%d acc=%d(%d)",
                isDevOptionsOn(ctx) ? 1 : 0, isAdbOn(ctx) ? 1 : 0, isAdbWifiOn(ctx) ? 1 : 0,
                isAccessibilityMasterOn(ctx) ? 1 : 0, countServices(finalAccRaw));

        String nfcNote = (isNfcSupported(ctx) && !isNfcEnabled(ctx))
                ? Lang.t(ctx, " (تنبيه: NFC مقفول!)", " (Note: NFC is OFF!)") : "";
        String timerNote = mins > 0
                ? Lang.t(ctx, " • رجوع بعد " + mins + " د", " • Auto-restore in " + mins + "m") : "";
        String actionTag = enforceOnly ? Lang.t(ctx, "إعادة قفل", "Re-lock") : Lang.t(ctx, "قفل", "Lock");

        if (failed.isEmpty()) {
            appendLog(ctx, actionTag + " ✓ (" + attempts + "x) | " + beforeSummary + " -> " + afterSummary + timerNote);
            return new ToggleResult(true, true,
                    Lang.t(ctx, "وضع الدفع شغال ✓", "Pay Mode active ✓") + timerNote + nfcNote, false);
        } else {
            String joined = String.join(", ", failed);
            appendLog(ctx, actionTag + " ⚠ (" + attempts + "x) " + joined + " | " + beforeSummary + " -> " + afterSummary);
            return new ToggleResult(true, true,
                    Lang.t(ctx, "تنبيه: لسه شغال: ", "Warning — still ON: ") + joined, true);
        }
    }

    public static ToggleResult exitPayMode(Context ctx) {
        if (!hasWritePermission(ctx)) {
            appendLog(ctx, "فشل الاسترجاع: صلاحية WRITE_SECURE_SETTINGS غير مفعّلة");
            return new ToggleResult(false, true, "لازم تفعّل الصلاحية الأول", true);
        }

        cancelAutoRestoreTimer(ctx);

        SharedPreferences sp = prefs(ctx);
        ContentResolver cr = ctx.getContentResolver();

        boolean savedDev = sp.getBoolean(KEY_SAVED_DEV, false);
        boolean savedAdb = sp.getBoolean(KEY_SAVED_ADB, false);
        boolean savedAdbWifi = sp.getBoolean(KEY_SAVED_ADB_WIFI, false);
        boolean savedAccEnabled = sp.getBoolean(KEY_SAVED_ACC_ENABLED, false);
        String savedAccServices = sp.getString(KEY_SAVED_ACC_SERVICES, "");
        if (savedAccServices == null) {
            savedAccServices = "";
        }

        if (savedDev) {
            putGlobalIntSafe(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 1);
        }
        if (savedAdb) {
            putGlobalIntSafe(cr, Settings.Global.ADB_ENABLED, 1);
        }
        if (savedAdbWifi) {
            putGlobalIntSafe(cr, SETTING_ADB_WIFI, 1);
        }

        String targetServices = "";
        if (savedAccEnabled || !savedAccServices.trim().isEmpty()) {
            targetServices = mergeServices(getEnabledAccessibilityRaw(ctx), savedAccServices);
            if (!targetServices.isEmpty()) {
                putSecureStringSafe(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, targetServices);
            }
            putSecureIntSafe(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 0);
            sleepQuietly(100);
            putSecureIntSafe(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1);
        }

        sleepQuietly(150);

        List<String> failed = new ArrayList<>();
        if (savedDev && !isDevOptionsOn(ctx)) {
            putGlobalIntSafe(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 1);
            if (!isDevOptionsOn(ctx)) failed.add("وضع المطور");
        }
        if (savedAdb && !isAdbOn(ctx)) {
            putGlobalIntSafe(cr, Settings.Global.ADB_ENABLED, 1);
            if (!isAdbOn(ctx)) failed.add("تصحيح USB");
        }
        if (savedAdbWifi && !isAdbWifiOn(ctx)) {
            failed.add("التصحيح اللاسلكي");
        }
        if (savedAccEnabled || !targetServices.isEmpty()) {
            String curAfter = getEnabledAccessibilityRaw(ctx);
            boolean masterAfter = isAccessibilityMasterOn(ctx);
            if (!masterAfter || (!targetServices.isEmpty() && curAfter.isEmpty())) {
                if (!targetServices.isEmpty()) {
                    putSecureStringSafe(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, targetServices);
                }
                putSecureIntSafe(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1);
                sleepQuietly(120);
            }
            if (!isAccessibilityMasterOn(ctx) || (!targetServices.isEmpty() && getEnabledAccessibilityRaw(ctx).isEmpty())) {
                failed.add("إمكانية الوصول");
            }
        }

        sp.edit().putBoolean(KEY_PAY_MODE_ACTIVE, false).apply();
        vibrate(ctx, false);
        cancelPayModeNotification(ctx);
        refreshAllSurfaces(ctx);

        String restoredAcc = getEnabledAccessibilityRaw(ctx);
        if (failed.isEmpty()) {
            appendLog(ctx, Lang.t(ctx, "رجوع ✓ | خدمات: ", "Restored ✓ | services: ") + summarizeServices(restoredAcc));
            return new ToggleResult(true, false,
                    Lang.t(ctx, "تم استرجاع كل الإعدادات زي ما كانت ✓", "All settings restored ✓"), false);
        } else {
            String joined = String.join(", ", failed);
            appendLog(ctx, Lang.t(ctx, "رجوع ⚠ تعذّر فتح: ", "Restored ⚠ failed: ") + joined);
            return new ToggleResult(true, false,
                    Lang.t(ctx, "تم الرجوع (تعذّر فتح: ", "Restored (couldn't re-enable: ") + joined + ")", true);
        }
    }

    public static void scheduleAutoRestoreTimer(Context ctx, int minutes) {
        if (minutes <= 0) {
            cancelAutoRestoreTimer(ctx);
            return;
        }
        long triggerAt = System.currentTimeMillis() + (minutes * 60_000L);
        prefs(ctx).edit().putLong(KEY_RESTORE_AT_MS, triggerAt).apply();
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            PendingIntent pi = buildAlarmPendingIntent(ctx);
            am.cancel(pi);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void cancelAutoRestoreTimer(Context ctx) {
        prefs(ctx).edit().remove(KEY_RESTORE_AT_MS).apply();
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am != null) {
                am.cancel(buildAlarmPendingIntent(ctx));
            }
        } catch (Throwable ignored) {
        }
    }

    public static void handleBootRecovery(Context ctx) {
        if (!isPayModeActive(ctx)) return;
        long restoreAt = getRestoreAtMs(ctx);
        if (restoreAt > 0L) {
            long remainingMs = restoreAt - System.currentTimeMillis();
            if (remainingMs <= 0L) {
                exitPayMode(ctx);
                return;
            }
            int remainingMin = (int) Math.max(1, (remainingMs + 59_999L) / 60_000L);
            scheduleAutoRestoreTimer(ctx, remainingMin);
        }
        showPayModeNotification(ctx);
    }

    private static PendingIntent buildAlarmPendingIntent(Context ctx) {
        Intent i = new Intent(ctx, AutoRestoreReceiver.class);
        i.setAction(ACTION_AUTO_RESTORE_ALARM);
        return PendingIntent.getBroadcast(
                ctx,
                ALARM_REQ_CODE,
                i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    // ---- Multi-bank quick launcher storage ----

    public static List<BankApp> getBankApps(Context ctx) {
        SharedPreferences sp = prefs(ctx);
        if (!sp.getBoolean(KEY_BANK_APPS_SEEDED, false)) {
            seedDetectedBankApps(ctx);
        }
        String raw = sp.getString(KEY_BANK_APPS, "");
        List<BankApp> list = new ArrayList<>();
        if (raw != null && !raw.trim().isEmpty()) {
            PackageManager pm = ctx.getPackageManager();
            for (String line : raw.split("\n")) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) continue;
                int sep = trimmed.indexOf('|');
                String pkg = sep > 0 ? trimmed.substring(0, sep) : trimmed;
                String label = sep > 0 ? trimmed.substring(sep + 1) : pkg;
                if (pm.getLaunchIntentForPackage(pkg) != null) {
                    list.add(new BankApp(pkg, label));
                }
            }
        }
        return list;
    }

    public static void saveBankApps(Context ctx, List<BankApp> apps) {
        StringBuilder sb = new StringBuilder();
        for (BankApp a : apps) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(a.pkg).append('|').append(a.label.replace("\n", " ").replace("|", " "));
        }
        prefs(ctx).edit()
                .putString(KEY_BANK_APPS, sb.toString())
                .putBoolean(KEY_BANK_APPS_SEEDED, true)
                .apply();
    }

    private static void seedDetectedBankApps(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        Intent query = new Intent(Intent.ACTION_MAIN, null);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = pm.queryIntentActivities(query, 0);
        Map<String, String> found = new LinkedHashMap<>();

        // Check previously selected single target app first
        String prevPkg = prefs(ctx).getString(KEY_TARGET_PKG, "");
        String prevLabel = prefs(ctx).getString(KEY_TARGET_LABEL, "");
        if (prevPkg != null && !prevPkg.isEmpty() && pm.getLaunchIntentForPackage(prevPkg) != null) {
            found.put(prevPkg, (prevLabel == null || prevLabel.isEmpty()) ? prevPkg : prevLabel);
        }

        for (ResolveInfo ri : resolved) {
            String pkg = ri.activityInfo.packageName;
            if (ctx.getPackageName().equals(pkg) || found.containsKey(pkg)) continue;
            CharSequence cs = ri.loadLabel(pm);
            String label = cs != null ? cs.toString() : pkg;
            String low = (label + " " + pkg).toLowerCase(Locale.ROOT);
            if (pkg.equals("eg.com.nbe.ebc.hce.prod")
                    || pkg.equals("com.egyptianbanks.instapay")
                    || low.contains("tappay")
                    || low.contains("tap pay")
                    || low.contains("instapay")
                    || low.contains("nbe mobile")
                    || low.contains("nbe.ebc")
                    || low.contains("alahly")
                    || low.contains("banquemisr")
                    || low.contains("cib egypt")) {
                found.put(pkg, label);
            }
        }

        List<BankApp> seeded = new ArrayList<>();
        for (Map.Entry<String, String> e : found.entrySet()) {
            seeded.add(new BankApp(e.getKey(), e.getValue()));
        }
        saveBankApps(ctx, seeded);
    }

    public static boolean launchPackage(Context ctx, String pkg) {
        if (pkg == null || pkg.trim().isEmpty()) return false;
        try {
            Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(launch);
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static boolean launchTargetAppIfConfigured(Context ctx) {
        SharedPreferences sp = prefs(ctx);
        if (!sp.getBoolean(KEY_OPT_AUTO_LAUNCH, false)) {
            return false;
        }
        String pkg = sp.getString(KEY_TARGET_PKG, "");
        if (pkg == null || pkg.trim().isEmpty()) {
            List<BankApp> banks = getBankApps(ctx);
            if (!banks.isEmpty()) {
                pkg = banks.get(0).pkg;
            }
        }
        return launchPackage(ctx, pkg);
    }

    private static String mergeServices(String current, String saved) {
        List<String> list = new ArrayList<>();
        if (current != null && !current.trim().isEmpty()) {
            for (String p : current.split(":")) {
                String t = p.trim();
                if (!t.isEmpty() && !list.contains(t)) {
                    list.add(t);
                }
            }
        }
        if (saved != null && !saved.trim().isEmpty()) {
            for (String p : saved.split(":")) {
                String t = p.trim();
                if (!t.isEmpty() && !list.contains(t)) {
                    list.add(t);
                }
            }
        }
        return String.join(":", list);
    }

    public static void appendLog(Context ctx, String entry) {
        try {
            String time = new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date());
            String line = "[" + time + "] " + entry;
            SharedPreferences sp = prefs(ctx);
            String existing = sp.getString(KEY_EVENT_LOG, "");
            List<String> lines = new ArrayList<>();
            lines.add(line);
            if (existing != null && !existing.isEmpty()) {
                for (String old : existing.split("\n")) {
                    if (!old.trim().isEmpty() && lines.size() < MAX_LOG_LINES) {
                        lines.add(old);
                    }
                }
            }
            sp.edit().putString(KEY_EVENT_LOG, String.join("\n", lines)).apply();
        } catch (Throwable ignored) {
        }
    }

    public static String getLogText(Context ctx) {
        String raw = prefs(ctx).getString(KEY_EVENT_LOG, "");
        if (raw == null || raw.trim().isEmpty()) {
            return Lang.t(ctx,
                    "مفيش عمليات متسجلة لسه — كل قفل أو رجوع هيظهر هنا بحالته الفعلية قبل وبعد.",
                    "No operations logged yet — every lock/restore will be recorded here with before/after readback.");
        }
        return raw;
    }

    public static void clearLog(Context ctx) {
        prefs(ctx).edit().remove(KEY_EVENT_LOG).apply();
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }

    private static boolean putGlobalIntSafe(ContentResolver cr, String key, int value) {
        try {
            return Settings.Global.putInt(cr, key, value);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean putSecureIntSafe(ContentResolver cr, String key, int value) {
        try {
            return Settings.Secure.putInt(cr, key, value);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean putSecureStringSafe(ContentResolver cr, String key, String value) {
        try {
            return Settings.Secure.putString(cr, key, value);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void refreshAllSurfaces(Context ctx) {
        PayModeWidgetProvider.updateAllWidgets(ctx);
        try {
            TileService.requestListeningState(ctx, new ComponentName(ctx, PayModeTileService.class));
        } catch (Throwable ignored) {
        }
    }

    public static void showPayModeNotification(Context ctx) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID,
                        "تذكير وضع الدفع",
                        NotificationManager.IMPORTANCE_LOW
                );
                ch.setDescription("يظهر طول ما وضع الدفع شغال عشان ترجّع الإعدادات بضغطة واحدة");
                ch.setShowBadge(false);
                nm.createNotificationChannel(ch);
            }

            Intent restoreIntent = new Intent(ctx, ToggleTrampolineActivity.class);
            restoreIntent.setAction(ACTION_RESTORE);
            restoreIntent.addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_NO_ANIMATION
            );
            PendingIntent restorePi = PendingIntent.getActivity(
                    ctx,
                    2001,
                    restoreIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            Intent openIntent = new Intent(ctx, MainActivity.class);
            openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent openPi = PendingIntent.getActivity(
                    ctx,
                    2002,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            long restoreAt = getRestoreAtMs(ctx);
            String body;
            if (restoreAt > System.currentTimeMillis()) {
                String hhmm = new SimpleDateFormat("hh:mm a", Locale.ROOT).format(new Date(restoreAt));
                body = Lang.t(ctx,
                        "رجوع تلقائي الساعة " + hhmm + " — أو دوس هنا للرجوع فوراً",
                        "Auto-restore at " + hhmm + " — or tap here to restore now");
            } else {
                body = Lang.t(ctx,
                        "لما تخلص دفع دوس هنا عشان ترجّع كل الإعدادات",
                        "Tap here to restore all settings when done paying");
            }

            Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? new Notification.Builder(ctx, CHANNEL_ID)
                    : new Notification.Builder(ctx);

            b.setSmallIcon(R.drawable.ic_tile_pay)
                    .setContentTitle(Lang.t(ctx, "وضع الدفع شغال — جاهز للدفع", "Pay Mode Active — Ready to Pay"))
                    .setContentText(body)
                    .setOngoing(true)
                    .setContentIntent(restorePi)
                    .addAction(new Notification.Action.Builder(
                            null,
                            Lang.t(ctx, "رجّع الإعدادات الآن", "Restore Now"),
                            restorePi
                    ).build())
                    .addAction(new Notification.Action.Builder(
                            null,
                            Lang.t(ctx, "فتح التطبيق", "Open App"),
                            openPi
                    ).build());

            nm.notify(NOTIF_ID, b.build());
        } catch (Throwable ignored) {
        }
    }

    public static void cancelPayModeNotification(Context ctx) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.cancel(NOTIF_ID);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void vibrate(Context ctx, boolean enteringPayMode) {
        try {
            Vibrator v = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    if (enteringPayMode) {
                        v.vibrate(VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE));
                    } else {
                        v.vibrate(VibrationEffect.createWaveform(new long[]{0, 35, 50, 45}, -1));
                    }
                } else {
                    v.vibrate(45);
                }
            }
        } catch (Throwable ignored) {
        }
    }
}
