package com.yurur.pbstealth

/* JNI bridge to native Rust core (arm64-v8a + x86_64).
   Ed25519 public key and release cert pin live inside the stripped .so. */
object NativeCore {
    init { System.loadLibrary("pbstealth_license_core") }
    external fun verifyLicenseToken(payload: ByteArray, sig: ByteArray): Boolean
    external fun checkIntegrity(certDer: ByteArray): Boolean
}
