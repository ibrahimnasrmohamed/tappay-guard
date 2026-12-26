package com.ibrahim.tappayguard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.widget.Toast;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Foreground service that discovers Android 11+ Wireless Debugging mDNS ports
 * (_adb-tls-pairing._tcp & _adb-tls-connect._tcp), accepts the 6-digit pairing
 * code from an interactive notification (RemoteInput), pairs locally over 127.0.0.1,
 * and self-grants WRITE_SECURE_SETTINGS + WRITE_SETTINGS with ZERO PC and ZERO Shizuku.
 */
public class WirelessPairingService extends Service {

    public static final String ACTION_START = "com.ibrahim.tappayguard.WADB_START";
    public static final String ACTION_STOP = "com.ibrahim.tappayguard.WADB_STOP";
    public static final String ACTION_REPLY_CODE = "com.ibrahim.tappayguard.WADB_REPLY_CODE";
    public static final String ACTION_MANUAL_PAIR = "com.ibrahim.tappayguard.WADB_MANUAL_PAIR";
    public static final String ACTION_STATUS_BROADCAST = "com.ibrahim.tappayguard.WADB_STATUS";

    public static final String EXTRA_CODE = "code";
    public static final String EXTRA_PAIR_PORT = "pair_port";
    public static final String EXTRA_STATUS = "status";
    public static final String EXTRA_GRANTED = "granted";

    private static final String KEY_REMOTE_CODE = "wadb_pairing_code";
    private static final String CHANNEL_ID = "wadb_pairing_channel";
    private static final int NOTIF_ID = 4455;

    private static final String SERVICE_PAIRING = "_adb-tls-pairing._tcp.";
    private static final String SERVICE_CONNECT = "_adb-tls-connect._tcp.";

    public static volatile String latestPairingHost = "127.0.0.1";
    public static volatile int latestPairingPort = -1;
    public static volatile boolean isRunning = false;

    private NsdManager nsdManager;
    private NsdManager.DiscoveryListener pairingListener;
    private NsdManager.DiscoveryListener connectListener;

    private volatile String pairingHost = "127.0.0.1";
    private volatile int pairingPort = -1;
    private volatile String connectHost = "127.0.0.1";
    private volatile int connectPort = -1;
    private volatile boolean working = false;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        nsdManager = (NsdManager) getSystemService(Context.NSD_SERVICE);
        ensureChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START;

        if (ACTION_STOP.equals(action)) {
            stopDiscovery();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_START.equals(action)) {
            isRunning = true;
            startAsForeground(
                    Lang.t(this, "جاري البحث عن خدمة الإقران اللاسلكي...", "Searching for wireless pairing..."),
                    Lang.t(this, "افتح خيارات المطور ← التصحيح اللاسلكي ← إقران الجهاز برمز إقران",
                            "Open Developer Options → Wireless Debugging → Pair with pairing code"),
                    false);
            startDiscovery();
            return START_NOT_STICKY;
        }

        if (ACTION_REPLY_CODE.equals(action)) {
            Bundle results = RemoteInput.getResultsFromIntent(intent);
            String code = results != null ? String.valueOf(results.getCharSequence(KEY_REMOTE_CODE, "")).trim() : "";
            if (code.length() < 6) {
                updateNotification(
                        Lang.t(this, "الكود ناقص — أدخل الـ 6 أرقام كاملة", "Incomplete code — enter all 6 digits"),
                        Lang.t(this, "البورت المكتشف: ", "Detected port: ") + (pairingPort > 0 ? pairingPort : "—"), true);
                return START_NOT_STICKY;
            }
            if (pairingPort <= 0) {
                updateNotification(
                        Lang.t(this, "لسه ما لقطش بورت الإقران — افتح شاشة رمز الإقران الأول",
                                "Pairing port not found yet — open the pairing code dialog first"),
                        Lang.t(this, "اضغط «إقران الجهاز برمز إقران» في التصحيح اللاسلكي",
                                "Tap \"Pair device with pairing code\" in Wireless Debugging"), true);
                return START_NOT_STICKY;
            }
            runPairAndGrant(pairingHost, pairingPort, code);
            return START_NOT_STICKY;
        }

        if (ACTION_MANUAL_PAIR.equals(action)) {
            String code = intent.getStringExtra(EXTRA_CODE);
            int port = intent.getIntExtra(EXTRA_PAIR_PORT, -1);
            isRunning = true;
            startAsForeground("جاري الإقران والتفعيل...", "البورت " + port, false);
            startDiscovery();
            if (code != null && !code.trim().isEmpty() && port > 0) {
                runPairAndGrant(latestPairingHost, port, code.trim());
            }
            return START_NOT_STICKY;
        }

        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        isRunning = false;
        latestPairingPort = -1;
        stopDiscovery();
        executor.shutdownNow();
        super.onDestroy();
    }

    private void startDiscovery() {
        stopDiscovery();
        if (nsdManager == null) return;

        pairingListener = new NsdManager.DiscoveryListener() {
            @Override public void onStartDiscoveryFailed(String t, int e) {}
            @Override public void onStopDiscoveryFailed(String t, int e) {}
            @Override public void onDiscoveryStarted(String t) {}
            @Override public void onDiscoveryStopped(String t) {}

            @Override
            public void onServiceFound(NsdServiceInfo info) {
                try {
                    nsdManager.resolveService(info, new NsdManager.ResolveListener() {
                        @Override public void onResolveFailed(NsdServiceInfo si, int ec) {}
                        @Override
                        public void onServiceResolved(NsdServiceInfo si) {
                            int p = si.getPort();
                            if (p <= 0) return;
                            InetAddress host = si.getHost();
                            pairingHost = (host instanceof Inet4Address) ? host.getHostAddress() : "127.0.0.1";
                            pairingPort = p;
                            latestPairingHost = pairingHost;
                            latestPairingPort = p;
                            PayModeController.appendLog(WirelessPairingService.this,
                                    "مُفعِّل لاسلكي: تم رصد بورت الإقران " + pairingPort);
                            if (!working) {
                                updateNotification(
                                        Lang.t(WirelessPairingService.this,
                                                "تم رصد الإقران (بورت " + pairingPort + ") ✓",
                                                "Pairing detected (port " + pairingPort + ") ✓"),
                                        Lang.t(WirelessPairingService.this,
                                                "اضغط «أدخل الكود» واكتب الـ 6 أرقام اللي قدامك على الشاشة",
                                                "Tap \"Enter Code\" and type the 6 digits shown on screen"),
                                        true);
                                notifyStatus(Lang.t(WirelessPairingService.this,
                                        "تم رصد بورت الإقران: ", "Detected pairing port: ") + pairingPort, false);
                            }
                        }
                    });
                } catch (Throwable ignored) {}
            }

            @Override
            public void onServiceLost(NsdServiceInfo info) {
                // Keep last seen port briefly in case user is typing
            }
        };

        connectListener = new NsdManager.DiscoveryListener() {
            @Override public void onStartDiscoveryFailed(String t, int e) {}
            @Override public void onStopDiscoveryFailed(String t, int e) {}
            @Override public void onDiscoveryStarted(String t) {}
            @Override public void onDiscoveryStopped(String t) {}

            @Override
            public void onServiceFound(NsdServiceInfo info) {
                try {
                    nsdManager.resolveService(info, new NsdManager.ResolveListener() {
                        @Override public void onResolveFailed(NsdServiceInfo si, int ec) {}
                        @Override
                        public void onServiceResolved(NsdServiceInfo si) {
                            int p = si.getPort();
                            if (p <= 0) return;
                            InetAddress host = si.getHost();
                            connectHost = (host instanceof Inet4Address) ? host.getHostAddress() : "127.0.0.1";
                            connectPort = p;
                        }
                    });
                } catch (Throwable ignored) {}
            }

            @Override public void onServiceLost(NsdServiceInfo info) {}
        };

        try {
            nsdManager.discoverServices(SERVICE_PAIRING, NsdManager.PROTOCOL_DNS_SD, pairingListener);
        } catch (Throwable ignored) {}
        try {
            nsdManager.discoverServices(SERVICE_CONNECT, NsdManager.PROTOCOL_DNS_SD, connectListener);
        } catch (Throwable ignored) {}
    }

    private void stopDiscovery() {
        if (nsdManager == null) return;
        try {
            if (pairingListener != null) nsdManager.stopServiceDiscovery(pairingListener);
        } catch (Throwable ignored) {}
        try {
            if (connectListener != null) nsdManager.stopServiceDiscovery(connectListener);
        } catch (Throwable ignored) {}
        pairingListener = null;
        connectListener = null;
    }

    private void runPairAndGrant(String host, int pPort, String code) {
        if (working) return;
        working = true;
        updateNotification("جاري الإقران بكود " + code + "...", "ثواني وهيفعّل التطبيق لنفسه تلقائياً", false);
        notifyStatus("جاري الإقران على بورت " + pPort + "...", false);

        executor.execute(() -> {
            try {
                AdbCryptoHelper crypto = WirelessAdbClient.loadOrCreateCrypto(this);

                // 1) Pair with adbd (try detected IP, fallback to 127.0.0.1)
                try {
                    WirelessAdbClient.pair(host, pPort, code, crypto);
                } catch (Exception firstErr) {
                    if (!"127.0.0.1".equals(host)) {
                        WirelessAdbClient.pair("127.0.0.1", pPort, code, crypto);
                    } else {
                        throw firstErr;
                    }
                }
                PayModeController.appendLog(this, "مُفعِّل لاسلكي: تم الإقران بنجاح ✓");
                updateNotification("تم الإقران ✓ جاري تفعيل الصلاحيات...", "انتظر ثانيتين...", false);

                // 2) Wait up to 6s for wireless connect port (_adb-tls-connect._tcp)
                int waitLoops = 0;
                while (connectPort <= 0 && waitLoops < 30) {
                    Thread.sleep(200);
                    waitLoops++;
                }
                if (connectPort <= 0) {
                    throw new Exception("تم الإقران لكن لم أجد بورت الاتصال — تأكد إن التصحيح اللاسلكي شغال");
                }

                // 3) Connect via TLS and self-grant WRITE_SECURE_SETTINGS + WRITE_SETTINGS
                String pkg = getPackageName();
                String cmd = "pm grant " + pkg + " android.permission.WRITE_SECURE_SETTINGS; "
                        + "appops set " + pkg + " WRITE_SETTINGS allow; echo OK_GRANTED";
                String out;
                try {
                    out = WirelessAdbClient.runShellCommand(connectHost, connectPort, cmd, crypto);
                } catch (Exception e2) {
                    if (!"127.0.0.1".equals(connectHost)) {
                        out = WirelessAdbClient.runShellCommand("127.0.0.1", connectPort, cmd, crypto);
                    } else {
                        throw e2;
                    }
                }

                Thread.sleep(250);
                boolean granted = PayModeController.hasWritePermission(this);
                if (granted) {
                    PayModeController.appendLog(this, "تم التفعيل المباشر بدون Shizuku وبدون كمبيوتر ✓");
                    notifyStatus("تم التفعيل بنجاح بدون Shizuku وبدون كمبيوتر ✓", true);
                    showSuccessToastAndDone();
                } else {
                    throw new Exception("تنفذ الأمر (" + out.trim() + ") لكن الصلاحية لم تتفعل بعد");
                }
            } catch (Throwable t) {
                working = false;
                String msg = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
                PayModeController.appendLog(this, "فشل التفعيل اللاسلكي: " + msg);
                notifyStatus("خطأ: " + msg, false);
                updateNotification("تعذّر التفعيل — جرّب تاني", msg, pairingPort > 0);
                mainHandler.post(() -> Toast.makeText(getApplicationContext(),
                        "تعذّر التفعيل اللاسلكي: " + msg, Toast.LENGTH_LONG).show());
            }
        });
    }

    private void showSuccessToastAndDone() {
        mainHandler.post(() -> {
            Toast.makeText(getApplicationContext(),
                    "تم التفعيل بنجاح بدون Shizuku وبدون كمبيوتر ✓ تقدر تقفل التصحيح اللاسلكي دلوقتي!",
                    Toast.LENGTH_LONG).show();
            PayModeController.refreshAllSurfaces(this);
        });

        // Show brief completion notification, then stop foreground service
        stopDiscovery();
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            Intent openMain = new Intent(this, MainActivity.class);
            openMain.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent openPi = PendingIntent.getActivity(this, 4460, openMain,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification done = buildBuilder()
                    .setContentTitle("تم التفعيل بنجاح ✓")
                    .setContentText("التطبيق جاهز الآن بدون Shizuku وبدون كمبيوتر — افتح التطبيق")
                    .setAutoCancel(true)
                    .setContentIntent(openPi)
                    .build();
            stopForeground(false);
            nm.notify(NOTIF_ID, done);
        } else {
            stopForeground(true);
        }
        working = false;
        stopSelf();
    }

    private void notifyStatus(String text, boolean granted) {
        Intent i = new Intent(ACTION_STATUS_BROADCAST);
        i.setPackage(getPackageName());
        i.putExtra(EXTRA_STATUS, text);
        i.putExtra(EXTRA_GRANTED, granted);
        sendBroadcast(i);
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID,
                        "التفعيل اللاسلكي المباشر",
                        NotificationManager.IMPORTANCE_HIGH
                );
                ch.setDescription("يستقبل كود الإقران اللاسلكي لتفعيل التطبيق بدون كمبيوتر");
                nm.createNotificationChannel(ch);
            }
        }
    }

    private Notification.Builder buildBuilder() {
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return b.setSmallIcon(R.drawable.ic_tile_pay);
    }

    private Notification buildPairingNotification(String title, String body, boolean withCodeInput) {
        Notification.Builder b = buildBuilder()
                .setContentTitle(title)
                .setContentText(body)
                .setOngoing(true);

        if (withCodeInput) {
            RemoteInput ri = new RemoteInput.Builder(KEY_REMOTE_CODE)
                    .setLabel(Lang.t(this, "اكتب كود الإقران (6 أرقام)", "Enter 6-digit pairing code"))
                    .build();
            Intent replyIntent = new Intent(this, WirelessPairingService.class);
            replyIntent.setAction(ACTION_REPLY_CODE);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT
                    | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            PendingIntent replyPi = PendingIntent.getService(this, 4456, replyIntent, flags);
            Notification.Action replyAction = new Notification.Action.Builder(
                    null, Lang.t(this, "أدخل الكود (6 أرقام)", "Enter Code (6 digits)"), replyPi)
                    .addRemoteInput(ri)
                    .build();
            b.addAction(replyAction);
        }

        Intent stopIntent = new Intent(this, WirelessPairingService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 4457, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        b.addAction(new Notification.Action.Builder(null, Lang.t(this, "إلغاء", "Cancel"), stopPi).build());

        return b.build();
    }

    private void startAsForeground(String title, String body, boolean withCodeInput) {
        Notification n = buildPairingNotification(title, body, withCodeInput);
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    private void updateNotification(String title, String body, boolean withCodeInput) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.notify(NOTIF_ID, buildPairingNotification(title, body, withCodeInput));
        }
    }
}
