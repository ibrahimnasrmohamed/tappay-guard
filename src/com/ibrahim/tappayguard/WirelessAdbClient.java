package com.ibrahim.tappayguard;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ssl.SSLSockets;
import android.os.Build;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.util.Arrays;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;

/**
 * Pure-Java Android 11+ Wireless ADB Pairing + TLS Shell Client.
 * Enables self-granting WRITE_SECURE_SETTINGS + WRITE_SETTINGS on-device with ZERO PC & ZERO Shizuku.
 */
public class WirelessAdbClient {

    private static final String PREF_PRIV = "wadb_rsa_priv";
    private static final String PREF_PUB = "wadb_rsa_pub";

    // Pairing protocol constants (AOSP packages/modules/adb/pairing_connection)
    private static final byte PAIRING_VERSION = 1;
    private static final byte TYPE_SPAKE2_MSG = 0;
    private static final byte TYPE_PEER_INFO = 1;
    private static final int MAX_PEER_INFO_SIZE = 8192;
    private static final byte PEER_INFO_RSA_PUB_KEY = 0;
    private static final byte[] CLIENT_NAME = "adb pair client\0".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] SERVER_NAME = "adb pair server\0".getBytes(StandardCharsets.US_ASCII);

    // ADB transport protocol constants
    private static final int A_CNXN = 0x4e584e43;
    private static final int A_STLS = 0x534c5453;
    private static final int A_OPEN = 0x4e45504f;
    private static final int A_OKAY = 0x59414b4f;
    private static final int A_WRTE = 0x45545257;
    private static final int A_CLSE = 0x45534c43;
    private static final int A_VERSION = 0x01000001;
    private static final int A_MAXDATA = 0x00100000;
    private static final int A_STLS_VERSION = 0x01000000;

    public static AdbCryptoHelper loadOrCreateCrypto(Context ctx) throws Exception {
        SharedPreferences sp = PayModeController.prefs(ctx);
        String priv = sp.getString(PREF_PRIV, null);
        String pub = sp.getString(PREF_PUB, null);
        KeyPair kp;
        if (priv != null && pub != null) {
            try {
                kp = AdbCryptoHelper.decodeKeyPair(priv, pub);
                return new AdbCryptoHelper(kp);
            } catch (Throwable ignored) {
            }
        }
        kp = AdbCryptoHelper.generateKeyPair();
        AdbCryptoHelper helper = new AdbCryptoHelper(kp);
        sp.edit()
                .putString(PREF_PRIV, helper.encodePrivateBase64())
                .putString(PREF_PUB, helper.encodePublicBase64())
                .apply();
        return helper;
    }

    /**
     * Pairs this app's RSA public key with Android's wireless debugging daemon (adbd).
     */
    public static void pair(String host, int port, String pairingCode, AdbCryptoHelper crypto) throws Exception {
        if (Build.VERSION.SDK_INT < 30) {
            throw new UnsupportedOperationException("التصحيح اللاسلكي متاح من أندرويد 11 فيما فوق");
        }
        SSLContext sslCtx = crypto.createTlsContext();
        try (Socket raw = new Socket()) {
            raw.connect(new InetSocketAddress(host, port), 6000);
            raw.setSoTimeout(8000);
            try (SSLSocket ssl = (SSLSocket) sslCtx.getSocketFactory().createSocket(raw, host, port, true)) {
                ssl.setEnabledProtocols(new String[]{"TLSv1.3"});
                ssl.startHandshake();

                // Export 64 bytes of keying material with AOSP label "adb-label\0"
                byte[] exported = SSLSockets.exportKeyingMaterial(ssl, "adb-label\u0000", null, 64);
                if (exported == null || exported.length != 64) {
                    throw new IOException("فشل استخراج مفتاح TLS (exportKeyingMaterial)");
                }

                byte[] codeBytes = pairingCode.trim().getBytes(StandardCharsets.UTF_8);
                byte[] password = new byte[codeBytes.length + exported.length];
                System.arraycopy(codeBytes, 0, password, 0, codeBytes.length);
                System.arraycopy(exported, 0, password, codeBytes.length, exported.length);

                Spake25519 spake = new Spake25519(Spake25519.ROLE_ALICE, CLIENT_NAME, SERVER_NAME);
                byte[] ourMsg = spake.generateMsg(password);

                OutputStream out = ssl.getOutputStream();
                DataInputStream in = new DataInputStream(ssl.getInputStream());

                // 1) Exchange SPAKE2_MSG
                writePairingPacket(out, TYPE_SPAKE2_MSG, ourMsg);
                byte[] theirMsg = readPairingPacket(in, TYPE_SPAKE2_MSG);

                byte[] sharedKey = spake.processMsg(theirMsg);
                AdbCryptoHelper.PairingCipher cipher = new AdbCryptoHelper.PairingCipher(sharedKey);

                // 2) Build & encrypt 8192-byte PeerInfo containing Android ADB RSA Public Key
                byte[] peerInfo = new byte[MAX_PEER_INFO_SIZE];
                peerInfo[0] = PEER_INFO_RSA_PUB_KEY;
                byte[] pubKey = crypto.buildAndroidAdbPubKey();
                System.arraycopy(pubKey, 0, peerInfo, 1, Math.min(pubKey.length, MAX_PEER_INFO_SIZE - 1));

                byte[] encPeerInfo = cipher.encrypt(peerInfo);
                writePairingPacket(out, TYPE_PEER_INFO, encPeerInfo);

                // 3) Read & decrypt device PeerInfo to confirm pairing accepted
                byte[] theirEncPeerInfo = readPairingPacket(in, TYPE_PEER_INFO);
                byte[] theirPeerInfo = cipher.decrypt(theirEncPeerInfo);
                if (theirPeerInfo == null || theirPeerInfo.length == 0) {
                    throw new IOException("فشل التحقق من كود الإقران — تأكد إن الكود صح");
                }
            }
        }
    }

    /**
     * Connects to adbd's TLS wireless connect port and executes a shell command.
     */
    public static String runShellCommand(String host, int port, String shellCmd, AdbCryptoHelper crypto) throws Exception {
        SSLContext sslCtx = crypto.createTlsContext();
        try (Socket raw = new Socket()) {
            raw.connect(new InetSocketAddress(host, port), 6000);
            raw.setSoTimeout(8000);

            OutputStream rawOut = raw.getOutputStream();
            DataInputStream rawIn = new DataInputStream(raw.getInputStream());

            // 1) Send plain CNXN
            sendAdbMsg(rawOut, A_CNXN, A_VERSION, A_MAXDATA, "host::\0".getBytes(StandardCharsets.US_ASCII));

            // 2) Wait for STLS from adbd
            AdbMsg resp = readAdbMsg(rawIn);
            if (resp.command != A_STLS) {
                throw new IOException("الجهاز طلب مصادقة إضافية أو لم يدعم STLS (cmd=0x"
                        + Integer.toHexString(resp.command) + ")");
            }

            // 3) Reply with STLS and upgrade socket to TLS 1.3 with our paired client cert
            sendAdbMsg(rawOut, A_STLS, A_STLS_VERSION, 0, new byte[0]);
            try (SSLSocket ssl = (SSLSocket) sslCtx.getSocketFactory().createSocket(raw, host, port, true)) {
                ssl.setEnabledProtocols(new String[]{"TLSv1.3"});
                ssl.startHandshake();

                OutputStream out = ssl.getOutputStream();
                DataInputStream in = new DataInputStream(ssl.getInputStream());

                // 4) Read CNXN from adbd over TLS
                AdbMsg cnxn = readAdbMsg(in);
                if (cnxn.command != A_CNXN) {
                    throw new IOException("لم يتم قبول الشهادة — جرّب الإقران من جديد (cmd=0x"
                            + Integer.toHexString(cnxn.command) + ")");
                }

                // 5) Open shell stream: "shell:<cmd>\0"
                int localId = 1;
                byte[] openPayload = ("shell:" + shellCmd + "\0").getBytes(StandardCharsets.UTF_8);
                sendAdbMsg(out, A_OPEN, localId, 0, openPayload);

                ByteArrayOutputStream result = new ByteArrayOutputStream();
                int remoteId = 0;
                long deadline = System.currentTimeMillis() + 8000L;
                while (System.currentTimeMillis() < deadline) {
                    AdbMsg m = readAdbMsg(in);
                    if (m.command == A_OKAY && m.arg1 == localId) {
                        remoteId = m.arg0;
                    } else if (m.command == A_WRTE && m.arg1 == localId) {
                        if (remoteId == 0) remoteId = m.arg0;
                        if (m.data.length > 0) {
                            result.write(m.data);
                        }
                        sendAdbMsg(out, A_OKAY, localId, remoteId, new byte[0]);
                    } else if (m.command == A_CLSE && m.arg1 == localId) {
                        sendAdbMsg(out, A_CLSE, localId, m.arg0, new byte[0]);
                        break;
                    }
                }
                return result.toString("UTF-8");
            }
        }
    }

    private static void writePairingPacket(OutputStream out, byte type, byte[] payload) throws IOException {
        ByteBuffer header = ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN);
        header.put(PAIRING_VERSION);
        header.put(type);
        header.putInt(payload.length);
        out.write(header.array());
        out.write(payload);
        out.flush();
    }

    private static byte[] readPairingPacket(DataInputStream in, byte expectedType) throws IOException {
        byte[] hdr = new byte[6];
        in.readFully(hdr);
        byte version = hdr[0];
        byte type = hdr[1];
        int len = ByteBuffer.wrap(hdr, 2, 4).order(ByteOrder.BIG_ENDIAN).getInt();
        if (version != PAIRING_VERSION) {
            throw new IOException("إصدار بروتوكول غير متوافق: " + version);
        }
        if (type != expectedType) {
            throw new IOException("نوع حزمة غير متوقع: " + type);
        }
        if (len <= 0 || len > MAX_PEER_INFO_SIZE * 2) {
            throw new IOException("حجم حزمة غير صالح: " + len);
        }
        byte[] payload = new byte[len];
        in.readFully(payload);
        return payload;
    }

    private static class AdbMsg {
        final int command;
        final int arg0;
        final int arg1;
        final byte[] data;

        AdbMsg(int command, int arg0, int arg1, byte[] data) {
            this.command = command;
            this.arg0 = arg0;
            this.arg1 = arg1;
            this.data = data;
        }
    }

    private static void sendAdbMsg(OutputStream out, int cmd, int arg0, int arg1, byte[] data) throws IOException {
        int crc = 0;
        for (byte b : data) {
            crc += (b & 0xFF);
        }
        ByteBuffer hdr = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        hdr.putInt(cmd);
        hdr.putInt(arg0);
        hdr.putInt(arg1);
        hdr.putInt(data.length);
        hdr.putInt(crc);
        hdr.putInt(cmd ^ 0xFFFFFFFF);
        out.write(hdr.array());
        if (data.length > 0) {
            out.write(data);
        }
        out.flush();
    }

    private static AdbMsg readAdbMsg(DataInputStream in) throws IOException {
        byte[] hdr = new byte[24];
        in.readFully(hdr);
        ByteBuffer bb = ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN);
        int cmd = bb.getInt();
        int arg0 = bb.getInt();
        int arg1 = bb.getInt();
        int len = bb.getInt();
        bb.getInt(); // crc
        int magic = bb.getInt();
        if ((cmd ^ 0xFFFFFFFF) != magic) {
            throw new IOException("ADB magic mismatch");
        }
        byte[] data = new byte[Math.max(0, len)];
        if (len > 0) {
            in.readFully(data);
        }
        return new AdbMsg(cmd, arg0, arg1, data);
    }
}
