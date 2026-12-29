package com.ibrahim.tappayguard;

import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.provider.Settings;
import java.util.Locale;

/**
 * Unlocks hidden Honor / MagicOS Battery Health & Advanced Charging features
 * using WRITE_SECURE_SETTINGS (for Global/Secure keys) and direct/Shizuku shell
 * fallback (for private OEM System keys).
 */
public class BatteryHealthHelper {

    public static class ApplyResult {
        public final int appliedCount;
        public final int totalCount;
        public final boolean usedShizuku;
        public final boolean needShizukuForSystem;
        public final String summary;

        public ApplyResult(int appliedCount, int totalCount, boolean usedShizuku,
                           boolean needShizukuForSystem, String summary) {
            this.appliedCount = appliedCount;
            this.totalCount = totalCount;
            this.usedShizuku = usedShizuku;
            this.needShizukuForSystem = needShizukuForSystem;
            this.summary = summary;
        }
    }

    public static int getCurrentHealthValue(Context ctx) {
        int g = getIntGlobal(ctx, "StatusOfBatteryHealth", -1);
        if (g >= 1 && g <= 100) return g;
        int s = getIntSystem(ctx, "StatusOfBatteryHealth", -1);
        if (s >= 1 && s <= 100) return s;
        return -1;
    }

    public static boolean isFeatureActive(Context ctx) {
        int featG = getIntGlobal(ctx, "battery_information_feature", 0);
        int featS = getIntSystem(ctx, "battery_information_feature", 0);
        int featSec = getIntSecure(ctx, "battery_information_feature", 0);
        return (featG == 1 || featS == 1 || featSec == 1) && getCurrentHealthValue(ctx) > 0;
    }

    public static int getDesignCapacityMah(Context ctx) {
        try {
            Class<?> ppClass = Class.forName("com.android.internal.os.PowerProfile");
            Object pp = ppClass.getConstructor(Context.class).newInstance(ctx);
            try {
                Object val = ppClass.getMethod("getBatteryCapacity").invoke(pp);
                if (val instanceof Number) {
                    int mah = (int) Math.round(((Number) val).doubleValue());
                    if (mah >= 1000) return mah;
                }
            } catch (Throwable ignored) {
            }
            Object val = ppClass.getMethod("getAveragePower", String.class).invoke(pp, "battery.capacity");
            if (val instanceof Number) {
                int mah = (int) Math.round(((Number) val).doubleValue());
                if (mah >= 1000) return mah;
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    public static long getChargeCounterRaw(Context ctx) {
        try {
            BatteryManager bm = (BatteryManager) ctx.getSystemService(Context.BATTERY_SERVICE);
            if (bm != null) {
                long cc = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
                if (cc > 0 && cc != Long.MIN_VALUE) return cc;
                int cci = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
                if (cci > 0 && cci != Integer.MIN_VALUE) return cci;
            }
        } catch (Throwable ignored) {
        }
        return 0L;
    }

    public static int getBatteryLevelPct(Context ctx) {
        try {
            IntentFilter ifilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            Intent st = ctx.registerReceiver(null, ifilter);
            if (st != null) {
                int rawLevel = st.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = st.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                if (rawLevel >= 0 && scale > 0) {
                    return (rawLevel * 100) / scale;
                }
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    public static String getLiveBatterySummary(Context ctx) {
        IntentFilter ifilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent st = ctx.registerReceiver(null, ifilter);
        int level = -1;
        float tempC = 0f;
        int voltageMv = 0;
        if (st != null) {
            int rawLevel = st.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = st.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            if (rawLevel >= 0 && scale > 0) {
                level = (rawLevel * 100) / scale;
            }
            tempC = st.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
            voltageMv = st.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
        }

        int healthVal = getCurrentHealthValue(ctx);
        long ccRaw = getChargeCounterRaw(ctx);
        int designMah = getDesignCapacityMah(ctx);
        int estPct = RustBridge.estimateBatteryHealthPct(ccRaw, level, designMah, healthVal);
        int estFullMah = 0;
        if (ccRaw > 0 && level >= 15) {
            double cMah = ccRaw > 100_000L ? (ccRaw / 1000.0) : (double) ccRaw;
            estFullMah = (int) Math.round((cMah * 100.0) / level);
        }
        int featG = getIntGlobal(ctx, "battery_information_feature", 0);
        int featS = getIntSystem(ctx, "battery_information_feature", 0);
        int socCtrl = getIntSystem(ctx, "battery_soc_control_feature", 0);
        int safeRech = getIntSystem(ctx, "battery_safe_recharge_feature", 0);

        boolean en = Lang.isEn(ctx);
        StringBuilder sb = new StringBuilder();
        if (en) {
            sb.append(String.format(Locale.ROOT,
                    "Level: %s • Temp: %.1f°C • Voltage: %d mV\n",
                    level >= 0 ? (level + "%") : "—", tempC, voltageMv));
            if (estFullMah > 0 && designMah > 0) {
                sb.append(String.format(Locale.ROOT,
                        "Estimated Real Capacity: ~%d / %d mAh (≈ %d%%)\n",
                        estFullMah, designMah, estPct));
            }
            sb.append("Saved Health Setting (StatusOfBatteryHealth): ")
                    .append(healthVal > 0 ? (healthVal + "% ✓") : "Not enabled")
                    .append("\n");
            sb.append("Battery Info Feature: ").append((featG == 1 || featS == 1) ? "Enabled ✓" : "Off").append("\n");
            sb.append("Smart Charging & Protection: ").append((socCtrl == 1 && safeRech == 1) ? "Enabled ✓" : "Partial/Off");
        } else {
            sb.append(String.format(Locale.ROOT,
                    "الشحن الحالي: %s • الحرارة: %.1f°C • الفولت: %d mV\n",
                    level >= 0 ? (level + "%") : "—", tempC, voltageMv));
            if (estFullMah > 0 && designMah > 0) {
                sb.append(String.format(Locale.ROOT,
                        "السعة الفعلية المقدّرة: ~%d من %d mAh (≈ %d%%)\n",
                        estFullMah, designMah, estPct));
            }
            sb.append("صحة البطارية المسجّلة (StatusOfBatteryHealth): ")
                    .append(healthVal > 0 ? (healthVal + "% ✓") : "غير مفعّلة")
                    .append("\n");
            sb.append("ميزة معلومات البطارية: ").append((featG == 1 || featS == 1) ? "مفعّلة ✓" : "مقفولة").append("\n");
            sb.append("الشحن الذكي وحماية البطارية: ").append((socCtrl == 1 && safeRech == 1) ? "مفعّلة ✓" : "جزئي/مقفولة");
        }
        return sb.toString();
    }

    /**
     * Applies all Battery Health & Advanced Charging settings.
     * Uses Rust hardware estimator (Charge Counter / level / PowerProfile design mAh)
     * so each device gets its real estimated health percentage instead of a hardcoded 100%.
     */
    public static ApplyResult enableBatteryHealth(Context ctx) {
        ContentResolver cr = ctx.getContentResolver();
        int existingHealth = getCurrentHealthValue(ctx);
        long ccRaw = getChargeCounterRaw(ctx);
        int level = getBatteryLevelPct(ctx);
        int designMah = getDesignCapacityMah(ctx);
        int targetHealth = RustBridge.estimateBatteryHealthPct(ccRaw, level, designMah, existingHealth);

        int total = 13;
        int ok = 0;
        boolean sysBlocked = false;
        boolean usedShizuku = false;

        String[][] sysPairs = new String[][]{
                {"StatusOfBatteryHealth", String.valueOf(targetHealth)},
                {"UserBatteryLimitState", "0"},
                {"UserBatteryMicroState", "0"},
                {"battery_information_feature", "1"},
                {"battery_safe_recharge_feature", "1"},
                {"battery_soc_control_feature", "1"},
                {"charge_turbo_switch", "1"},
                {"charge_temperature_control_enable", "1"}
        };

        // Fast path: if Shizuku is connected & authorized, run all 13 commands as shell directly
        if (ShizukuBridge.isConnected() && ShizukuBridge.hasPermission()) {
            StringBuilder cmd = new StringBuilder();
            cmd.append("settings put global StatusOfBatteryHealth ").append(targetHealth).append("; ");
            cmd.append("settings put global battery_information_feature 1; ");
            cmd.append("settings put secure battery_information_feature 1; ");
            cmd.append("settings put secure charge_separation_all_scenarios_switch 1; ");
            cmd.append("settings put secure charge_turbo_switch 1; ");
            for (String[] pair : sysPairs) {
                cmd.append("settings put system ").append(pair[0]).append(" ").append(pair[1]).append("; ");
            }
            try {
                int exit = ShizukuBridge.execShell(cmd.toString());
                if (exit == 0) {
                    usedShizuku = true;
                    ok = total;
                }
            } catch (Throwable ignored) {
            }
        }

        if (!usedShizuku) {
            // 1) Global & Secure keys (work directly with WRITE_SECURE_SETTINGS)
            if (putGlobalInt(cr, "StatusOfBatteryHealth", targetHealth)) ok++;
            if (putGlobalInt(cr, "battery_information_feature", 1)) ok++;
            if (putSecureInt(cr, "battery_information_feature", 1)) ok++;
            if (putSecureInt(cr, "charge_separation_all_scenarios_switch", 1)) ok++;
            if (putSecureInt(cr, "charge_turbo_switch", 1)) ok++;

            // 2) System keys (OEM private keys — try direct; mark blocked if restricted)
            int sysOkDirect = 0;
            for (String[] pair : sysPairs) {
                if (putSystemInt(cr, pair[0], Integer.parseInt(pair[1]))) {
                    sysOkDirect++;
                } else {
                    sysBlocked = true;
                }
            }
            ok += sysOkDirect;
        }

        boolean needShizuku = sysBlocked && !usedShizuku;
        String msg;
        if (ok >= total) {
            msg = Lang.t(ctx,
                    "تم تفعيل صحة البطارية والشحن المتقدم بالكامل ✓ (" + targetHealth + "%)",
                    "Battery Health & Smart Charging enabled ✓ (" + targetHealth + "%)");
        } else if (ok >= 5 && needShizuku) {
            msg = Lang.t(ctx,
                    "تم تفعيل المفاتيح الأساسية (" + ok + "/" + total + ") — لو مفاتيح System ما ظهرتش، أعد التفعيل اللاسلكي.",
                    "Core keys enabled (" + ok + "/" + total + ") — run wireless activation for OEM System keys.");
        } else {
            msg = Lang.t(ctx,
                    "تم تفعيل " + ok + " من " + total + " إعدادات.",
                    "Enabled " + ok + " of " + total + " settings.");
        }
        PayModeController.appendLog(ctx, Lang.t(ctx, "صحة البطارية: ", "Battery Health: ") + ok + "/" + total
                + " • " + targetHealth + "%");
        return new ApplyResult(ok, total, usedShizuku, needShizuku, msg);
    }

    public static void openBatterySettings(Context ctx) {
        // Try Honor SystemManager Battery screen first
        try {
            Intent honor = new Intent();
            honor.setComponent(new ComponentName(
                    "com.hihonor.systemmanager",
                    "com.hihonor.systemmanager.power.ui.HwPowerManagerActivity"
            ));
            honor.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(honor);
            return;
        } catch (Throwable ignored) {
        }
        // Fallback to standard Android Battery Usage screen
        try {
            Intent std = new Intent(Intent.ACTION_POWER_USAGE_SUMMARY);
            std.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(std);
        } catch (Throwable ignored) {
        }
    }

    private static int getIntGlobal(Context ctx, String key, int def) {
        try {
            return Settings.Global.getInt(ctx.getContentResolver(), key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    private static int getIntSystem(Context ctx, String key, int def) {
        try {
            return Settings.System.getInt(ctx.getContentResolver(), key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    private static int getIntSecure(Context ctx, String key, int def) {
        try {
            return Settings.Secure.getInt(ctx.getContentResolver(), key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    private static boolean putGlobalInt(ContentResolver cr, String key, int val) {
        try {
            return Settings.Global.putInt(cr, key, val);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean putSecureInt(ContentResolver cr, String key, int val) {
        try {
            return Settings.Secure.putInt(cr, key, val);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean putSystemInt(ContentResolver cr, String key, int val) {
        try {
            return Settings.System.putInt(cr, key, val);
        } catch (Throwable t) {
            return false;
        }
    }
}
