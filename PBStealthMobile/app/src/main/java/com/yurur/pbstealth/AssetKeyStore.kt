package com.yurur.pbstealth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/* Wraps the server-issued per-build asset key with a hardware-backed
   AndroidKeyStore AES-GCM key. A copied APK/prefs on another device cannot
   unwrap it; the device must activate again. */
object AssetKeyStore {
    private const val ALIAS = "pbstealth_asset_kek_v1"
    private const val PREFS = "pbs"
    private const val KEY = "asset_key_wrapped_v1"

    private fun ks(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun getOrCreate(): SecretKey {
        val store = ks()
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return gen.generateKey()
    }

    fun store(ctx: Context, raw: ByteArray): Boolean {
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, getOrCreate())
            val iv = c.iv
            val ct = c.doFinal(raw)
            val out = ByteArray(1 + iv.size + ct.size)
            out[0] = iv.size.toByte()
            System.arraycopy(iv, 0, out, 1, iv.size)
            System.arraycopy(ct, 0, out, 1 + iv.size, ct.size)
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY, Base64.encodeToString(out, Base64.NO_WRAP)).commit()
        } catch (_: Throwable) { false }
    }

    fun load(ctx: Context): ByteArray? {
        return try {
            val s = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return null
            val b = Base64.decode(s, Base64.DEFAULT)
            val ivLen = b[0].toInt() and 0xff
            if (ivLen <= 0 || b.size <= 1 + ivLen) return null
            val iv = b.copyOfRange(1, 1 + ivLen)
            val ct = b.copyOfRange(1 + ivLen, b.size)
            val key = ks().getKey(ALIAS, null) as? SecretKey ?: return null
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            c.doFinal(ct)
        } catch (_: Throwable) { null }
    }
}
