package com.ibrahim.tappayguard;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Locale;

/**
 * Lightweight bilingual helper (Arabic / English) supporting both automatic system locale
 * detection and instant 1-tap in-app language switching across Activities, Widgets, Tiles & Services.
 */
public class Lang {
    private static final String KEY_LANG = "app_lang_override"; // "", "ar", "en"

    public static boolean isEn(Context ctx) {
        try {
            SharedPreferences sp = PayModeController.prefs(ctx);
            String override = sp.getString(KEY_LANG, "");
            if ("en".equals(override)) return true;
            if ("ar".equals(override)) return false;
        } catch (Throwable ignored) {
        }
        String sys = Locale.getDefault().getLanguage();
        return sys != null && !sys.toLowerCase(Locale.ROOT).startsWith("ar");
    }

    public static void toggleLanguage(Context ctx) {
        boolean nowEn = !isEn(ctx);
        PayModeController.prefs(ctx).edit().putString(KEY_LANG, nowEn ? "en" : "ar").apply();
        PayModeController.refreshAllSurfaces(ctx);
    }

    public static String t(Context ctx, String ar, String en) {
        return isEn(ctx) ? en : ar;
    }
}
