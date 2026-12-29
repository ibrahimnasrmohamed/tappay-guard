package com.ibrahim.tappayguard;

import java.nio.charset.StandardCharsets;

/**
 * JNI bridge to Tap Pay Guard's native Rust library (`libtappay_rust.so`).
 * All UTF-8 strings cross JNI as raw byte[] to avoid Modified UTF-8 issues with 4-byte emojis.
 */
public final class RustBridge {

    private static volatile boolean loaded = false;

    static {
        try {
            System.loadLibrary("tappay_rust");
            loaded = true;
        } catch (Throwable t) {
            loaded = false;
        }
    }

    public static boolean isLoaded() {
        return loaded;
    }

    private static byte[] utf8(String s) {
        return (s == null ? "" : s).getBytes(StandardCharsets.UTF_8);
    }

    private static String fromUtf8(byte[] b) {
        return b == null ? "" : new String(b, StandardCharsets.UTF_8);
    }

    // ---- Native JNI declarations ----
    private static native byte[] nativeGetEngineBanner();
    private static native byte[] nativeRenderUiHtml();
    private static native int nativeCountServices(byte[] rawUtf8);
    private static native byte[] nativeMergeServices(byte[] currentUtf8, byte[] savedUtf8);
    private static native byte[] nativeSummarizeServices(byte[] rawUtf8, boolean isEn);
    private static native byte[] nativeFormatCountdown(long remainingMs, byte[] hhmmUtf8, boolean isEn);
    private static native int nativeComputeBatteryTarget(int existingHealth);
    private static native int nativeEstimateBatteryHealthPct(
            long chargeCounter, int levelPct, int designMah, int existingHealth);
    private static native boolean nativeSpakeSelfVerify();
    private static native long nativeSpakeCreate(boolean isAlice, byte[] myName, byte[] theirName);
    private static native byte[] nativeSpakeGenerateMsg(long sessionId, byte[] password, byte[] rand64);
    private static native byte[] nativeSpakeProcessMsg(long sessionId, byte[] theirMsg);

    // ---- Safe Java wrappers ----

    public static String getEngineBanner() {
        if (!loaded) return "Rust Core (not loaded)";
        return fromUtf8(nativeGetEngineBanner());
    }

    public static String renderUiHtml() {
        if (!loaded) {
            return "<html><body style='background:#070B14;color:#F8FAFC;font-family:sans-serif;padding:24px;'>"
                    + "<h2>Tap Pay Guard</h2><p>Native Rust library failed to load.</p></body></html>";
        }
        return fromUtf8(nativeRenderUiHtml());
    }

    public static int countServices(String raw) {
        if (!loaded) {
            if (raw == null || raw.trim().isEmpty()) return 0;
            int c = 0;
            for (String p : raw.split(":")) if (!p.trim().isEmpty()) c++;
            return c;
        }
        return nativeCountServices(utf8(raw));
    }

    public static String mergeServices(String current, String saved) {
        if (!loaded) {
            return (current == null ? "" : current);
        }
        return fromUtf8(nativeMergeServices(utf8(current), utf8(saved)));
    }

    public static String summarizeServices(String raw, boolean isEn) {
        if (!loaded) return (raw == null || raw.isEmpty()) ? (isEn ? "None" : "لا يوجد") : raw;
        return fromUtf8(nativeSummarizeServices(utf8(raw), isEn));
    }

    public static String formatCountdown(long remainingMs, String hhmm, boolean isEn) {
        if (!loaded) return hhmm;
        return fromUtf8(nativeFormatCountdown(remainingMs, utf8(hhmm), isEn));
    }

    public static int computeBatteryTarget(int existingHealth) {
        if (!loaded) return (existingHealth >= 1 && existingHealth <= 100) ? existingHealth : 100;
        return nativeComputeBatteryTarget(existingHealth);
    }

    public static int estimateBatteryHealthPct(
            long chargeCounter, int levelPct, int designMah, int existingHealth) {
        if (!loaded) return computeBatteryTarget(existingHealth);
        return nativeEstimateBatteryHealthPct(chargeCounter, levelPct, designMah, existingHealth);
    }

    public static boolean spakeSelfVerify() {
        return loaded && nativeSpakeSelfVerify();
    }

    public static long spakeCreate(boolean isAlice, byte[] myName, byte[] theirName) {
        if (!loaded) throw new IllegalStateException("Rust library not loaded");
        return nativeSpakeCreate(isAlice, myName, theirName);
    }

    public static byte[] spakeGenerateMsg(long sessionId, byte[] password, byte[] rand64) {
        if (!loaded) throw new IllegalStateException("Rust library not loaded");
        return nativeSpakeGenerateMsg(sessionId, password, rand64);
    }

    public static byte[] spakeProcessMsg(long sessionId, byte[] theirMsg) {
        if (!loaded) throw new IllegalStateException("Rust library not loaded");
        return nativeSpakeProcessMsg(sessionId, theirMsg);
    }
}
