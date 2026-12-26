package com.ibrahim.tappayguard;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedKeyManager;
import javax.net.ssl.X509TrustManager;

/**
 * Pure-Java ADB Wireless Crypto:
 * - RSA-2048 KeyPair generation & persistence
 * - Zero-dependency DER-encoded X.509v3 self-signed certificate
 * - Android binary RSAPublicKey (524-byte Base64) format for ADB PeerInfo
 * - TLS 1.3 SSLContext with client cert
 * - HKDF-SHA256 + AES-128-GCM matching AOSP adb/pairing_auth/aes_128_gcm.cpp
 */
public class AdbCryptoHelper {

    private static final byte[] HKDF_INFO = "adb pairing_auth aes-128-gcm key".getBytes(StandardCharsets.US_ASCII);
    private static final int GCM_NONCE_LEN = 12;
    private static final int GCM_TAG_BITS = 128;

    public final KeyPair keyPair;
    public final X509Certificate certificate;

    public AdbCryptoHelper(KeyPair keyPair) throws Exception {
        this.keyPair = keyPair;
        this.certificate = generateSelfSignedCert(keyPair);
    }

    public static KeyPair generateKeyPair() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048, new SecureRandom());
        return kpg.generateKeyPair();
    }

    public static KeyPair decodeKeyPair(String privB64, String pubB64) throws Exception {
        KeyFactory kf = KeyFactory.getInstance("RSA");
        PrivateKey priv = kf.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(privB64)));
        PublicKey pub = kf.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(pubB64)));
        return new KeyPair(pub, priv);
    }

    public String encodePrivateBase64() {
        return Base64.getEncoder().encodeToString(keyPair.getPrivate().getEncoded());
    }

    public String encodePublicBase64() {
        return Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
    }

    /**
     * Builds Android's standard ADB public key string: "<base64(524-byte RSAPublicKey)> tappayguard@android\0"
     */
    public byte[] buildAndroidAdbPubKey() {
        RSAPublicKey rsa = (RSAPublicKey) keyPair.getPublic();
        BigInteger n = rsa.getModulus();
        BigInteger r32 = BigInteger.ONE.shiftLeft(32);
        BigInteger r = BigInteger.ONE.shiftLeft(2048);
        BigInteger rr = r.multiply(r).mod(n);
        BigInteger n0inv = n.mod(r32).modInverse(r32).negate().mod(r32);

        ByteBuffer bb = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(64); // ANDROID_PUBKEY_MODULUS_SIZE_WORDS (2048 / 32)
        bb.putInt(n0inv.intValue());

        BigInteger rem = n;
        for (int i = 0; i < 64; i++) {
            bb.putInt(rem.and(BigInteger.valueOf(0xFFFFFFFFL)).intValue());
            rem = rem.shiftRight(32);
        }
        rem = rr;
        for (int i = 0; i < 64; i++) {
            bb.putInt(rem.and(BigInteger.valueOf(0xFFFFFFFFL)).intValue());
            rem = rem.shiftRight(32);
        }
        bb.putInt(rsa.getPublicExponent().intValue());

        String b64 = Base64.getEncoder().encodeToString(bb.array());
        String full = b64 + " tappayguard@android\0";
        return full.getBytes(StandardCharsets.US_ASCII);
    }

    public SSLContext createTlsContext() throws Exception {
        SSLContext ctx = SSLContext.getInstance("TLSv1.3");
        X509ExtendedKeyManager km = new X509ExtendedKeyManager() {
            @Override public String[] getClientAliases(String keyType, Principal[] issuers) { return new String[]{"adb"}; }
            @Override public String chooseClientAlias(String[] keyType, Principal[] issuers, Socket socket) { return "adb"; }
            @Override public String[] getServerAliases(String keyType, Principal[] issuers) { return null; }
            @Override public String chooseServerAlias(String keyType, Principal[] issuers, Socket socket) { return null; }
            @Override public X509Certificate[] getCertificateChain(String alias) { return new X509Certificate[]{certificate}; }
            @Override public PrivateKey getPrivateKey(String alias) { return keyPair.getPrivate(); }
        };
        X509TrustManager tm = new X509TrustManager() {
            @Override public void checkClientTrusted(X509Certificate[] chain, String authType) {}
            @Override public void checkServerTrusted(X509Certificate[] chain, String authType) {}
            @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        };
        ctx.init(new KeyManager[]{km}, new TrustManager[]{tm}, new SecureRandom());
        return ctx;
    }

    // ---- AOSP pairing_auth AES-128-GCM with HKDF-SHA256 ----

    public static class PairingCipher {
        private final SecretKeySpec keySpec;
        private long encSeq = 0L;
        private long decSeq = 0L;

        public PairingCipher(byte[] spakeKeyMaterial) throws Exception {
            byte[] aesKey = hkdfSha256(spakeKeyMaterial, new byte[0], HKDF_INFO, 16);
            this.keySpec = new SecretKeySpec(aesKey, "AES");
        }

        public byte[] encrypt(byte[] plaintext) throws Exception {
            byte[] nonce = makeNonce(encSeq++);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, keySpec, new GCMParameterSpec(GCM_TAG_BITS, nonce));
            return c.doFinal(plaintext);
        }

        public byte[] decrypt(byte[] ciphertext) throws Exception {
            byte[] nonce = makeNonce(decSeq++);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, keySpec, new GCMParameterSpec(GCM_TAG_BITS, nonce));
            return c.doFinal(ciphertext);
        }

        private static byte[] makeNonce(long seq) {
            byte[] nonce = new byte[GCM_NONCE_LEN];
            ByteBuffer.wrap(nonce).order(ByteOrder.LITTLE_ENDIAN).putLong(0, seq);
            return nonce;
        }
    }

    public static byte[] hkdfSha256(byte[] ikm, byte[] salt, byte[] info, int outLen) throws Exception {
        byte[] actualSalt = (salt == null || salt.length == 0) ? new byte[32] : salt;
        Mac extract = Mac.getInstance("HmacSHA256");
        extract.init(new SecretKeySpec(actualSalt, "HmacSHA256"));
        byte[] prk = extract.doFinal(ikm);

        Mac expand = Mac.getInstance("HmacSHA256");
        expand.init(new SecretKeySpec(prk, "HmacSHA256"));
        ByteArrayOutputStream okm = new ByteArrayOutputStream();
        byte[] prev = new byte[0];
        byte counter = 1;
        while (okm.size() < outLen) {
            expand.reset();
            expand.update(prev);
            if (info != null) expand.update(info);
            expand.update(counter++);
            prev = expand.doFinal();
            okm.write(prev, 0, Math.min(prev.length, outLen - okm.size()));
        }
        return okm.toByteArray();
    }

    // ---- Pure-Java DER X.509v3 Self-Signed Certificate Builder ----

    public static X509Certificate generateSelfSignedCert(KeyPair kp) throws Exception {
        // OID sha256WithRSAEncryption: 1.2.840.113549.1.1.11
        byte[] algId = derSeq(concat(
                derOid(new byte[]{0x2A, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xF7, 0x0D, 0x01, 0x01, 0x0B}),
                new byte[]{0x05, 0x00}
        ));
        // Subject / Issuer: CN=TapPayGuard
        byte[] name = derSeq(derSet(derSeq(concat(
                derOid(new byte[]{0x55, 0x04, 0x03}),
                derUtf8("TapPayGuard")
        ))));
        // Validity: 20200101000000Z to 20491231235959Z (UTCTime)
        byte[] validity = derSeq(concat(
                derUtcTime("200101000000Z"),
                derUtcTime("491231235959Z")
        ));
        // Version [0] EXPLICIT INTEGER 2 (v3)
        byte[] version = derTag((byte) 0xA0, derInt(BigInteger.valueOf(2)));
        byte[] serial = derInt(BigInteger.valueOf(1));
        byte[] spki = kp.getPublic().getEncoded();

        byte[] tbsCert = derSeq(concat(version, serial, algId, name, validity, name, spki));

        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(kp.getPrivate());
        sig.update(tbsCert);
        byte[] sigBytes = sig.sign();

        byte[] certDer = derSeq(concat(tbsCert, algId, derBitString(sigBytes)));
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        return (X509Certificate) cf.generateCertificate(new ByteArrayInputStream(certDer));
    }

    private static byte[] derTag(byte tag, byte[] content) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(tag);
        int len = content.length;
        if (len < 128) {
            out.write(len);
        } else if (len < 256) {
            out.write(0x81);
            out.write(len);
        } else {
            out.write(0x82);
            out.write((len >> 8) & 0xFF);
            out.write(len & 0xFF);
        }
        out.write(content, 0, content.length);
        return out.toByteArray();
    }

    private static byte[] derSeq(byte[] content) { return derTag((byte) 0x30, content); }
    private static byte[] derSet(byte[] content) { return derTag((byte) 0x31, content); }
    private static byte[] derOid(byte[] oidBytes) { return derTag((byte) 0x06, oidBytes); }
    private static byte[] derUtf8(String s) { return derTag((byte) 0x0C, s.getBytes(StandardCharsets.UTF_8)); }
    private static byte[] derUtcTime(String s) { return derTag((byte) 0x17, s.getBytes(StandardCharsets.US_ASCII)); }
    private static byte[] derInt(BigInteger bi) { return derTag((byte) 0x02, bi.toByteArray()); }

    private static byte[] derBitString(byte[] data) {
        byte[] padded = new byte[data.length + 1];
        padded[0] = 0;
        System.arraycopy(data, 0, padded, 1, data.length);
        return derTag((byte) 0x03, padded);
    }

    private static byte[] concat(byte[]... parts) {
        int total = 0;
        for (byte[] p : parts) total += p.length;
        byte[] out = new byte[total];
        int pos = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, out, pos, p.length);
            pos += p.length;
        }
        return out;
    }
}
