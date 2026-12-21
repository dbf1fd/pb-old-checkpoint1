package com.yorur.pbstealthgecko;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Decrypts the packed extension payload kept in assets/pbgecko_ext/bg.dat. */
final class AssetVault {
    private static final String ASSET = "pbgecko_ext/bg.dat";
    // Keep in sync with scripts/pack-ext.mjs.
    private static final String CERT = "c35128116f2cfb553c5006c507ffd1ac010194e2df01b1dd4694017bfa8062eb";
    private static final String SALT = "yorur-pbgecko-vault-2026";
    private static final String AAD = "pbgecko:bg:v1";
    private static final byte[] MAGIC = "PBVAULT1".getBytes(StandardCharsets.US_ASCII);
    private static final int IV_LEN = 12;
    private static final int TAG_LEN = 16;
    private static volatile String cachedBackground;

    private AssetVault() {}

    static String backgroundSource(Context ctx) throws Exception {
        String source = cachedBackground;
        if (source != null) return source;
        synchronized (AssetVault.class) {
            if (cachedBackground != null) return cachedBackground;
            byte[] file;
            try (InputStream in = ctx.getAssets().open(ASSET)) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                file = out.toByteArray();
            }
            if (file.length < MAGIC.length + IV_LEN + TAG_LEN) throw new IllegalStateException("vault too small");
            for (int i = 0; i < MAGIC.length; i++) {
                if (file[i] != MAGIC[i]) throw new IllegalStateException("vault magic");
            }
            byte[] key = MessageDigest.getInstance("SHA-256")
                    .digest((CERT + ":" + SALT).getBytes(StandardCharsets.UTF_8));
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_LEN * 8, file, MAGIC.length, IV_LEN));
            cipher.updateAAD(AAD.getBytes(StandardCharsets.UTF_8));
            byte[] plain = cipher.doFinal(file, MAGIC.length + IV_LEN,
                    file.length - MAGIC.length - IV_LEN);
            if (plain.length == 0) throw new IllegalStateException("vault empty");
            cachedBackground = new String(plain, StandardCharsets.UTF_8);
            return cachedBackground;
        }
    }
}
