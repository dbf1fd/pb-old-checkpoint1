package com.yorur.pbstealthgecko;

import java.math.BigInteger;
import java.security.MessageDigest;
import java.util.Arrays;

/** Minimal RFC 8032 Ed25519 verifier (pure Java, works on older Android API levels). */
final class Ed25519 {
    private static final BigInteger P = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19));
    private static final BigInteger TWO = BigInteger.valueOf(2);
    private static final BigInteger L = BigInteger.ONE.shiftLeft(252)
            .add(new BigInteger("27742317777372353535851937790883648493"));
    private static final BigInteger D = BigInteger.valueOf(-121665)
            .multiply(BigInteger.valueOf(121666).modInverse(P)).mod(P);
    private static final BigInteger I = TWO.modPow(P.subtract(BigInteger.ONE).shiftRight(2), P);
    private static final BigInteger BX = new BigInteger("15112221349535400772501151409588531511454012693041857206046113283949847762202");
    private static final BigInteger BY = new BigInteger("46316835694926478169428394003475163141307993866256225615783033603165251855960");
    private static final Point B = new Point(BX, BY, BigInteger.ONE, BX.multiply(BY).mod(P));
    private static final Point ID = new Point(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO);

    private Ed25519() {}

    private static final class Point {
        final BigInteger x, y, z, t;
        Point(BigInteger x, BigInteger y, BigInteger z, BigInteger t) {
            this.x = x; this.y = y; this.z = z; this.t = t;
        }
    }

    private static Point add(Point p, Point q) {
        BigInteger a = p.y.subtract(p.x).multiply(q.y.subtract(q.x)).mod(P);
        BigInteger b = p.y.add(p.x).multiply(q.y.add(q.x)).mod(P);
        BigInteger c = TWO.multiply(D).multiply(p.t).multiply(q.t).mod(P);
        BigInteger d = TWO.multiply(p.z).multiply(q.z).mod(P);
        BigInteger e = b.subtract(a).mod(P);
        BigInteger f = d.subtract(c).mod(P);
        BigInteger g = d.add(c).mod(P);
        BigInteger h = b.add(a).mod(P);
        return new Point(e.multiply(f).mod(P), g.multiply(h).mod(P), f.multiply(g).mod(P), e.multiply(h).mod(P));
    }

    private static Point mul(Point p, BigInteger s) {
        Point r = ID;
        for (int i = s.bitLength() - 1; i >= 0; i--) {
            r = add(r, r);
            if (s.testBit(i)) r = add(r, p);
        }
        return r;
    }

    private static boolean same(Point a, Point b) {
        return a.x.multiply(b.z).subtract(b.x.multiply(a.z)).mod(P).signum() == 0
                && a.y.multiply(b.z).subtract(b.y.multiply(a.z)).mod(P).signum() == 0;
    }

    private static Point decode(byte[] enc) {
        if (enc == null || enc.length != 32) return null;
        byte[] yb = enc.clone();
        boolean sign = (yb[31] & 0x80) != 0;
        yb[31] &= 0x7f;
        BigInteger y = new BigInteger(1, reverse(yb));
        if (y.compareTo(P) >= 0) return null;
        BigInteger y2 = y.multiply(y).mod(P);
        BigInteger num = y2.subtract(BigInteger.ONE).mod(P);
        BigInteger den = D.multiply(y2).add(BigInteger.ONE).mod(P);
        BigInteger x2 = num.multiply(den.modInverse(P)).mod(P);
        BigInteger x = x2.modPow(P.add(BigInteger.valueOf(3)).shiftRight(3), P);
        if (!x.multiply(x).mod(P).equals(x2)) x = x.multiply(I).mod(P);
        if (!x.multiply(x).mod(P).equals(x2)) return null;
        if (x.testBit(0) != sign) {
            if (x.signum() == 0) return null;
            x = P.subtract(x);
        }
        return new Point(x, y, BigInteger.ONE, x.multiply(y).mod(P));
    }

    static boolean verify(byte[] pub, byte[] msg, byte[] sig) {
        try {
            if (pub == null || pub.length != 32 || sig == null || sig.length != 64) return false;
            Point a = decode(pub);
            if (a == null) return false;
            byte[] rb = Arrays.copyOfRange(sig, 0, 32);
            byte[] sb = Arrays.copyOfRange(sig, 32, 64);
            Point r = decode(rb);
            if (r == null) return false;
            BigInteger s = new BigInteger(1, reverse(sb));
            if (s.compareTo(L) >= 0) return false;
            MessageDigest md = MessageDigest.getInstance("SHA-512");
            md.update(rb);
            md.update(pub);
            md.update(msg);
            BigInteger k = new BigInteger(1, reverse(md.digest())).mod(L);
            Point left = mul(B, s);
            Point right = add(r, mul(a, k));
            return same(left, right);
        } catch (Throwable e) {
            return false;
        }
    }

    private static byte[] reverse(byte[] b) {
        byte[] out = new byte[b.length];
        for (int i = 0; i < b.length; i++) out[i] = b[b.length - 1 - i];
        return out;
    }
}
