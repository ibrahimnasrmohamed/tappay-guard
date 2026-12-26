package com.ibrahim.tappayguard;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

/**
 * Pure-Java implementation of BoringSSL's SPAKE2 over Ed25519 (spake25519.cc),
 * bit-compatible with Android 11+ adbd wireless debugging pairing.
 */
public class Spake25519 {

    // Field prime p = 2^255 - 19
    private static final BigInteger P = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19));
    // Subgroup order L = 2^252 + 27742317777372353535851937790883648493
    private static final BigInteger L = BigInteger.ONE.shiftLeft(252)
            .add(new BigInteger("27742317777372353535851937790883648493"));
    // Curve constant d = -121665 * inv(121666) mod p
    private static final BigInteger D = BigInteger.valueOf(-121665)
            .multiply(BigInteger.valueOf(121666).modInverse(P)).mod(P);
    // sqrt(-1) mod p = 2^((p-1)/4) mod p
    private static final BigInteger SQRT_M1 = BigInteger.valueOf(2)
            .modPow(P.subtract(BigInteger.ONE).shiftRight(2), P);

    // Base point B of Ed25519
    private static final Point B = new Point(
            new BigInteger("15112221349535400772501151409588531511454012693041857206046113283949847762202"),
            new BigInteger("46316835694926478169428394003475163141307993866256225615783033603165251855960")
    );

    // BoringSSL spake25519.cc exact M and N points
    private static final Point M = new Point(
            new BigInteger("31406539342727633121250288103050113562375374900226415211311216773867585644232"),
            new BigInteger("21177308356423958466833845032658859666296341766942662650232962324899758529114")
    );
    private static final Point N = new Point(
            new BigInteger("49918732221787544735331783592030787422991506689877079631459872391322455579424"),
            new BigInteger("54629554431565467720832445949441049581317094546788069926228343916274969994000")
    );

    private static final Point IDENTITY = new Point(BigInteger.ZERO, BigInteger.ONE);

    public static final boolean ROLE_ALICE = true;  // ADB client
    public static final boolean ROLE_BOB = false;   // ADB server (used in unit tests)

    private final boolean isAlice;
    private final byte[] myName;
    private final byte[] theirName;

    private BigInteger privateKey;
    private BigInteger passwordScalar;
    private byte[] passwordHash;
    private byte[] myMsg;

    public Spake25519(boolean isAlice, byte[] myName, byte[] theirName) {
        this.isAlice = isAlice;
        this.myName = myName.clone();
        this.theirName = theirName.clone();
    }

    public byte[] generateMsg(byte[] password) throws Exception {
        // 1) Ephemeral private key: random 64 bytes mod L, shifted left by 3 (cofactor 8)
        byte[] rand64 = new byte[64];
        new SecureRandom().nextBytes(rand64);
        BigInteger priv = fromLittleEndian(rand64).mod(L).shiftLeft(3);
        this.privateKey = priv;

        // 2) password_hash = SHA-512(password)
        MessageDigest sha = MessageDigest.getInstance("SHA-512");
        this.passwordHash = sha.digest(password);

        // 3) password_scalar = (LE(password_hash) mod L) + BoringSSL 3-bit cofactor hack
        BigInteger w = fromLittleEndian(this.passwordHash).mod(L);
        if (w.testBit(0)) w = w.add(L);
        if (w.testBit(1)) w = w.add(L.shiftLeft(1));
        if (w.testBit(2)) w = w.add(L.shiftLeft(2));
        this.passwordScalar = w;

        // 4) P* = priv * B + w * (M if Alice else N)
        Point p = scalarMult(B, this.privateKey);
        Point mask = scalarMult(isAlice ? M : N, this.passwordScalar);
        Point pStar = pointAdd(p, mask);

        this.myMsg = encodePoint(pStar);
        return this.myMsg.clone();
    }

    public byte[] processMsg(byte[] theirMsg) throws Exception {
        if (theirMsg == null || theirMsg.length != 32) {
            throw new IllegalArgumentException("Invalid SPAKE2 message length");
        }
        Point qStar = decodePoint(theirMsg);
        if (qStar == null) {
            throw new IllegalArgumentException("Peer SPAKE2 point is not on Ed25519");
        }

        // Q = Q* - w * (N if Alice else M)
        Point peersMask = scalarMult(isAlice ? N : M, this.passwordScalar);
        Point q = pointSub(qStar, peersMask);

        // K = priv * Q
        Point dhShared = scalarMult(q, this.privateKey);
        byte[] dhEncoded = encodePoint(dhShared);

        // BoringSSL SHA-512 transcript with 8-byte LE length prefixes
        MessageDigest sha = MessageDigest.getInstance("SHA-512");
        if (isAlice) {
            updateLenPrefixed(sha, myName);
            updateLenPrefixed(sha, theirName);
            updateLenPrefixed(sha, myMsg);
            updateLenPrefixed(sha, theirMsg);
        } else {
            updateLenPrefixed(sha, theirName);
            updateLenPrefixed(sha, myName);
            updateLenPrefixed(sha, theirMsg);
            updateLenPrefixed(sha, myMsg);
        }
        updateLenPrefixed(sha, dhEncoded);
        updateLenPrefixed(sha, passwordHash);

        return sha.digest(); // 64-byte shared key material
    }

    private static void updateLenPrefixed(MessageDigest sha, byte[] data) {
        ByteBuffer bb = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
        bb.putLong(data.length);
        sha.update(bb.array());
        sha.update(data);
    }

    private static BigInteger fromLittleEndian(byte[] le) {
        byte[] be = new byte[le.length + 1];
        for (int i = 0; i < le.length; i++) {
            be[be.length - 1 - i] = le[i];
        }
        return new BigInteger(be);
    }

    // ---- Twisted Edwards Ed25519 affine/extended point math ----

    static final class Point {
        final BigInteger x;
        final BigInteger y;

        Point(BigInteger x, BigInteger y) {
            this.x = x.mod(P);
            this.y = y.mod(P);
        }
    }

    static boolean isOnCurve(Point pt) {
        // -x^2 + y^2 == 1 + d*x^2*y^2 (mod p)
        BigInteger x2 = pt.x.multiply(pt.x).mod(P);
        BigInteger y2 = pt.y.multiply(pt.y).mod(P);
        BigInteger lhs = y2.subtract(x2).mod(P);
        BigInteger rhs = BigInteger.ONE.add(D.multiply(x2).mod(P).multiply(y2)).mod(P);
        return lhs.equals(rhs);
    }

    private static Point pointAdd(Point a, Point b) {
        // x3 = (x1*y2 + y1*x2) / (1 + d*x1*x2*y1*y2)
        // y3 = (y1*y2 + x1*x2) / (1 - d*x1*x2*y1*y2)
        BigInteger x1y2 = a.x.multiply(b.y).mod(P);
        BigInteger y1x2 = a.y.multiply(b.x).mod(P);
        BigInteger y1y2 = a.y.multiply(b.y).mod(P);
        BigInteger x1x2 = a.x.multiply(b.x).mod(P);
        BigInteger dxy = D.multiply(x1x2).mod(P).multiply(y1y2).mod(P);

        BigInteger x3 = x1y2.add(y1x2).mod(P)
                .multiply(BigInteger.ONE.add(dxy).mod(P).modInverse(P)).mod(P);
        BigInteger y3 = y1y2.add(x1x2).mod(P)
                .multiply(BigInteger.ONE.subtract(dxy).mod(P).modInverse(P)).mod(P);
        return new Point(x3, y3);
    }

    private static Point pointSub(Point a, Point b) {
        Point negB = new Point(P.subtract(b.x).mod(P), b.y);
        return pointAdd(a, negB);
    }

    private static Point scalarMult(Point base, BigInteger scalar) {
        // Projective extended coordinates (X, Y, Z, T) for fast, inversion-free scalar mult
        BigInteger[] acc = new BigInteger[]{BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO};
        BigInteger[] cur = new BigInteger[]{base.x, base.y, BigInteger.ONE, base.x.multiply(base.y).mod(P)};
        int bits = scalar.bitLength();
        for (int i = 0; i < bits; i++) {
            if (scalar.testBit(i)) {
                acc = extAdd(acc, cur);
            }
            cur = extAdd(cur, cur);
        }
        BigInteger zInv = acc[2].modInverse(P);
        return new Point(acc[0].multiply(zInv).mod(P), acc[1].multiply(zInv).mod(P));
    }

    private static BigInteger[] extAdd(BigInteger[] p1, BigInteger[] p2) {
        // Hisil et al. unified twisted Edwards extended addition (a = -1)
        BigInteger a = p1[1].subtract(p1[0]).multiply(p2[1].subtract(p2[0])).mod(P);
        BigInteger b = p1[1].add(p1[0]).multiply(p2[1].add(p2[0])).mod(P);
        BigInteger c = p1[3].multiply(BigInteger.valueOf(2)).multiply(D).mod(P).multiply(p2[3]).mod(P);
        BigInteger d = p1[2].multiply(BigInteger.valueOf(2)).multiply(p2[2]).mod(P);
        BigInteger e = b.subtract(a).mod(P);
        BigInteger f = d.subtract(c).mod(P);
        BigInteger g = d.add(c).mod(P);
        BigInteger h = b.add(a).mod(P);
        return new BigInteger[]{
                e.multiply(f).mod(P),
                g.multiply(h).mod(P),
                f.multiply(g).mod(P),
                e.multiply(h).mod(P)
        };
    }

    static byte[] encodePoint(Point pt) {
        byte[] out = new byte[32];
        byte[] yBe = pt.y.toByteArray();
        for (int i = 0; i < yBe.length; i++) {
            int dst = yBe.length - 1 - i;
            if (dst < 32) {
                out[dst] = yBe[i];
            }
        }
        if (pt.x.testBit(0)) {
            out[31] |= (byte) 0x80;
        }
        return out;
    }

    static Point decodePoint(byte[] enc) {
        if (enc.length != 32) return null;
        byte[] copy = Arrays.copyOf(enc, 32);
        boolean sign = (copy[31] & 0x80) != 0;
        copy[31] &= 0x7F;
        BigInteger y = fromLittleEndian(copy);
        if (y.compareTo(P) >= 0) return null;

        // x^2 = (y^2 - 1) / (d*y^2 + 1) mod p
        BigInteger y2 = y.multiply(y).mod(P);
        BigInteger u = y2.subtract(BigInteger.ONE).mod(P);
        BigInteger v = D.multiply(y2).add(BigInteger.ONE).mod(P);
        BigInteger x2 = u.multiply(v.modInverse(P)).mod(P);

        BigInteger x = x2.modPow(P.add(BigInteger.valueOf(3)).shiftRight(3), P);
        if (!x.multiply(x).mod(P).equals(x2)) {
            x = x.multiply(SQRT_M1).mod(P);
            if (!x.multiply(x).mod(P).equals(x2)) {
                return null;
            }
        }
        if (x.equals(BigInteger.ZERO) && sign) {
            return null;
        }
        if (x.testBit(0) != sign) {
            x = P.subtract(x).mod(P);
        }
        Point pt = new Point(x, y);
        return isOnCurve(pt) ? pt : null;
    }

    static boolean selfVerifyConstants() {
        return isOnCurve(B) && isOnCurve(M) && isOnCurve(N);
    }
}
