package a;

import java.math.BigInteger;
import java.security.MessageDigest;

/* renamed from: a.h, reason: case insensitive filesystem */
/* loaded from: classes.dex */
public abstract class AbstractC0007h {

    /* renamed from: a, reason: collision with root package name */
    public static final BigInteger f15a;
    public static final BigInteger b;
    public static final BigInteger c;
    public static final BigInteger d;
    public static final BigInteger e;
    public static final BigInteger f;
    public static final BigInteger[] g;
    public static final BigInteger[] h;

    static {
        BigInteger bigInteger = BigInteger.ONE;
        BigInteger subtract = bigInteger.shiftLeft(255).subtract(BigInteger.valueOf(19L));
        f15a = subtract;
        b = bigInteger.shiftLeft(252).add(new BigInteger("27742317777372353535851937790883648493"));
        BigInteger mod = BigInteger.valueOf(-121665L).multiply(BigInteger.valueOf(121666L).modInverse(subtract)).mod(subtract);
        c = mod;
        d = mod.shiftLeft(1).mod(subtract);
        e = BigInteger.valueOf(2L).modPow(subtract.subtract(bigInteger).shiftRight(2), subtract);
        f = subtract.subtract(BigInteger.valueOf(5L)).shiftRight(3);
        BigInteger bigInteger2 = new BigInteger("15112221349535400772501151409588531511454012693041857206046113283949847762202");
        BigInteger bigInteger3 = new BigInteger("46316835694926478169428394003475163141307993866256225615783033603165251855960");
        g = new BigInteger[]{bigInteger2, bigInteger3, bigInteger, bigInteger2.multiply(bigInteger3).mod(subtract)};
        BigInteger bigInteger4 = BigInteger.ZERO;
        h = new BigInteger[]{bigInteger4, bigInteger, bigInteger, bigInteger4};
    }

    public static BigInteger[] a(byte[] bArr) {
        int i = (bArr[31] & 128) >>> 7;
        byte[] bArr2 = (byte[]) bArr.clone();
        bArr2[31] = (byte) (bArr2[31] & Byte.MAX_VALUE);
        BigInteger b2 = b(bArr2);
        BigInteger bigInteger = f15a;
        if (b2.compareTo(bigInteger) >= 0) {
            return null;
        }
        BigInteger mod = b2.multiply(b2).mod(bigInteger);
        BigInteger bigInteger2 = BigInteger.ONE;
        BigInteger mod2 = mod.subtract(bigInteger2).mod(bigInteger);
        BigInteger mod3 = c.multiply(mod).add(bigInteger2).mod(bigInteger);
        BigInteger mod4 = mod3.pow(3).mod(bigInteger);
        BigInteger mod5 = mod2.multiply(mod4).multiply(mod2.multiply(mod4.multiply(mod4).multiply(mod3).mod(bigInteger)).mod(bigInteger).modPow(f, bigInteger)).mod(bigInteger);
        BigInteger mod6 = mod3.multiply(mod5).multiply(mod5).mod(bigInteger);
        if (!mod6.equals(mod2)) {
            if (!mod6.equals(bigInteger.subtract(mod2).mod(bigInteger))) {
                return null;
            }
            mod5 = mod5.multiply(e).mod(bigInteger);
        }
        if (mod5.signum() == 0 && i == 1) {
            return null;
        }
        if (mod5.testBit(0) != (i == 1)) {
            mod5 = bigInteger.subtract(mod5);
        }
        return new BigInteger[]{mod5, b2, bigInteger2, mod5.multiply(b2).mod(bigInteger)};
    }

    public static BigInteger b(byte[] bArr) {
        byte[] bArr2 = new byte[bArr.length];
        for (int i = 0; i < bArr.length; i++) {
            bArr2[i] = bArr[(bArr.length - 1) - i];
        }
        return new BigInteger(1, bArr2);
    }

    public static BigInteger[] c(BigInteger[] bigIntegerArr, BigInteger[] bigIntegerArr2) {
        BigInteger multiply = bigIntegerArr[1].subtract(bigIntegerArr[0]).multiply(bigIntegerArr2[1].subtract(bigIntegerArr2[0]));
        BigInteger bigInteger = f15a;
        BigInteger mod = multiply.mod(bigInteger);
        BigInteger mod2 = bigIntegerArr[1].add(bigIntegerArr[0]).multiply(bigIntegerArr2[1].add(bigIntegerArr2[0])).mod(bigInteger);
        BigInteger mod3 = d.multiply(bigIntegerArr[3]).multiply(bigIntegerArr2[3]).mod(bigInteger);
        BigInteger mod4 = bigIntegerArr[2].multiply(bigIntegerArr2[2]).shiftLeft(1).mod(bigInteger);
        BigInteger mod5 = mod2.subtract(mod).mod(bigInteger);
        BigInteger mod6 = mod4.subtract(mod3).mod(bigInteger);
        BigInteger mod7 = mod4.add(mod3).mod(bigInteger);
        BigInteger mod8 = mod2.add(mod).mod(bigInteger);
        return new BigInteger[]{mod5.multiply(mod6).mod(bigInteger), mod7.multiply(mod8).mod(bigInteger), mod6.multiply(mod7).mod(bigInteger), mod5.multiply(mod8).mod(bigInteger)};
    }

    public static BigInteger[] d(BigInteger[] bigIntegerArr, BigInteger bigInteger) {
        int bitLength = bigInteger.bitLength();
        BigInteger[] bigIntegerArr2 = h;
        for (int i = 0; i < bitLength; i++) {
            if (bigInteger.testBit(i)) {
                bigIntegerArr2 = c(bigIntegerArr2, bigIntegerArr);
            }
            bigIntegerArr = c(bigIntegerArr, bigIntegerArr);
        }
        return bigIntegerArr2;
    }

    public static boolean e(byte[] bArr, byte[] bArr2, byte[] bArr3) {
        if (bArr.length != 64 || bArr2.length != 32 || bArr3 == null) {
            return false;
        }
        try {
            byte[] bArr4 = new byte[32];
            byte[] bArr5 = new byte[32];
            System.arraycopy(bArr, 0, bArr4, 0, 32);
            System.arraycopy(bArr, 32, bArr5, 0, 32);
            BigInteger b2 = b(bArr5);
            if (b2.signum() < 0) {
                return false;
            }
            BigInteger bigInteger = b;
            if (b2.compareTo(bigInteger) >= 0) {
                return false;
            }
            BigInteger[] a2 = a(bArr2);
            BigInteger[] a3 = a(bArr4);
            if (a2 != null && a3 != null) {
                MessageDigest messageDigest = MessageDigest.getInstance("SHA-512");
                messageDigest.update(bArr4);
                messageDigest.update(bArr2);
                messageDigest.update(bArr3);
                BigInteger mod = b(messageDigest.digest()).mod(bigInteger);
                BigInteger[] d2 = d(g, b2);
                BigInteger[] c2 = c(a3, d(a2, mod));
                BigInteger multiply = d2[0].multiply(c2[2]);
                BigInteger bigInteger2 = f15a;
                BigInteger mod2 = multiply.mod(bigInteger2);
                BigInteger mod3 = c2[0].multiply(d2[2]).mod(bigInteger2);
                BigInteger mod4 = d2[1].multiply(c2[2]).mod(bigInteger2);
                BigInteger mod5 = c2[1].multiply(d2[2]).mod(bigInteger2);
                if (mod2.equals(mod3)) {
                    return mod4.equals(mod5);
                }
                return false;
            }
            return false;
        } catch (Exception unused) {
            return false;
        }
    }
}
