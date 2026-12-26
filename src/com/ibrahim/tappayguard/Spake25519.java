package com.ibrahim.tappayguard;

import java.security.SecureRandom;

/**
 * BoringSSL-compatible SPAKE2 over Ed25519 backed directly by compiled native Rust (`libtappay_rust.so`).
 */
public class Spake25519 {

    public static final boolean ROLE_ALICE = true;  // ADB client
    public static final boolean ROLE_BOB = false;   // ADB server

    private final long sessionId;

    public Spake25519(boolean isAlice, byte[] myName, byte[] theirName) {
        this.sessionId = RustBridge.spakeCreate(isAlice, myName, theirName);
    }

    public byte[] generateMsg(byte[] password) throws Exception {
        byte[] rand64 = new byte[64];
        new SecureRandom().nextBytes(rand64);
        byte[] msg = RustBridge.spakeGenerateMsg(sessionId, password, rand64);
        if (msg == null || msg.length != 32) {
            throw new IllegalStateException("Rust SPAKE25519 generateMsg failed");
        }
        return msg;
    }

    public byte[] processMsg(byte[] theirMsg) throws Exception {
        if (theirMsg == null || theirMsg.length != 32) {
            throw new IllegalArgumentException("Invalid SPAKE2 message length");
        }
        byte[] shared = RustBridge.spakeProcessMsg(sessionId, theirMsg);
        if (shared == null || shared.length != 64) {
            throw new IllegalArgumentException("Rust SPAKE25519 peer point verification failed");
        }
        return shared;
    }

    static boolean selfVerifyConstants() {
        return RustBridge.spakeSelfVerify();
    }
}
