use ed25519_dalek::{Signature, Verifier, VerifyingKey};

fn verify_raw(pubkey: &[u8; 32], msg: &[u8], sig: &[u8]) -> bool {
    if sig.len() != 64 { return false; }
    let vk = match VerifyingKey::from_bytes(pubkey) { Ok(v) => v, Err(_) => return false };
    let sig = match Signature::from_slice(sig) { Ok(s) => s, Err(_) => return false };
    vk.verify(msg, &sig).is_ok()
}

#[no_mangle]
pub unsafe extern "C" fn pb_verify_ed25519(
    pubkey: *const u8,
    pubkey_len: usize,
    msg: *const u8,
    msg_len: usize,
    sig: *const u8,
    sig_len: usize,
) -> i32 {
    if pubkey.is_null() || msg.is_null() || sig.is_null() { return 0; }
    if pubkey_len != 32 || sig_len != 64 { return 0; }
    let mut pk = [0u8; 32];
    pk.copy_from_slice(std::slice::from_raw_parts(pubkey, 32));
    let msg_slice = std::slice::from_raw_parts(msg, msg_len);
    let sig_slice = std::slice::from_raw_parts(sig, 64);
    if verify_raw(&pk, msg_slice, sig_slice) { 1 } else { 0 }
}

#[cfg(target_os = "android")]
mod android {
    use super::verify_raw;
    use jni::objects::{JByteArray, JClass};
    use jni::sys::jboolean;
    use jni::JNIEnv;
    use sha2::{Digest, Sha256};
    use std::fs;
    use std::path::Path;

    const LICENSE_PUB: [u8; 32] = [0x6c, 0xc5, 0x52, 0xb8, 0x24, 0xf9, 0x53, 0x53, 0x21, 0x85, 0xb4, 0xfe, 0xc0, 0xb7, 0xcd, 0x85, 0x30, 0xe3, 0x5e, 0xa7, 0xdc, 0x2f, 0xf7, 0x6b, 0xe8, 0x47, 0x44, 0x5f, 0x2d, 0x24, 0xca, 0xa7];
    const CERT_SHA: [u8; 32] = [0xf1, 0xa6, 0x50, 0x87, 0xf6, 0x8c, 0xa0, 0x3e, 0xf3, 0x76, 0xa3, 0x36, 0xfc, 0xa9, 0xaf, 0xb5, 0x96, 0x02, 0xca, 0xd5, 0x7b, 0xc3, 0xb0, 0xb4, 0x8a, 0x5d, 0xf4, 0x5b, 0x58, 0xfc, 0x8b, 0x12];

    fn array(env: &JNIEnv, arr: JByteArray) -> Option<Vec<u8>> {
        env.convert_byte_array(arr).ok()
    }

    #[no_mangle]
    pub extern "system" fn Java_com_yurur_pbstealth_NativeCore_verifyLicenseToken(
        env: JNIEnv,
        _class: JClass,
        payload: JByteArray,
        sig: JByteArray,
    ) -> jboolean {
        let p = match array(&env, payload) { Some(v) => v, None => return 0 };
        let s = match array(&env, sig) { Some(v) => v, None => return 0 };
        if verify_raw(&LICENSE_PUB, &p, &s) { 1 } else { 0 }
    }

    #[no_mangle]
    pub extern "system" fn Java_com_yurur_pbstealth_NativeCore_checkIntegrity(
        env: JNIEnv,
        _class: JClass,
        cert_der: JByteArray,
    ) -> jboolean {
        let cert = match array(&env, cert_der) { Some(v) => v, None => return 0 };
        let digest = Sha256::digest(&cert);
        if digest.as_slice() != CERT_SHA { return 0; }
        // debugger attached (TracerPid)
        if let Ok(status) = fs::read_to_string("/proc/self/status") {
            for line in status.lines() {
                if let Some(v) = line.strip_prefix("TracerPid:") {
                    if v.trim().parse::<i32>().unwrap_or(0) > 0 { return 0; }
                }
            }
        }
        // hooking libraries in process maps
        if let Ok(maps) = fs::read_to_string("/proc/self/maps") {
            let low = maps.to_lowercase();
            for needle in ["frida","gum-js-loop","libgadget","linjector","magisk","zygisk","riru","lsposed","substrate","xposed","edxposed","kernelsu","shadowhook","dobby"] {
                if low.contains(needle) { return 0; }
            }
        }
        // frida threads
        if let Ok(rd) = fs::read_dir("/proc/self/task") {
            for ent in rd.flatten() {
                if let Ok(comm) = fs::read_to_string(ent.path().join("comm")) {
                    let n = comm.trim().to_lowercase();
                    if n.contains("frida") || n.contains("gum-js-loop") || n.contains("pool-frida") { return 0; }
                }
            }
        }
        // frida default ports 27042/27043 listening
        for f in ["/proc/net/tcp", "/proc/net/tcp6"] {
            if let Ok(t) = fs::read_to_string(f) {
                for line in t.lines().skip(1) {
                    let cols: Vec<&str> = line.split_whitespace().collect();
                    if cols.len() < 4 { continue; }
                    if cols[3] != "0A" { continue; }
                    let port = cols[1].rsplit(':').next().unwrap_or("").to_uppercase();
                    if port == "69BA" || port == "69BB" { return 0; }
                }
            }
        }
        // root / hook paths
        for p in [
            "/system/bin/su","/system/xbin/su","/sbin/su","/su/bin/su",
            "/data/adb/magisk","/sbin/.magisk","/data/adb/modules","/data/adb/ksu",
            "/data/adb/ap","/data/adb/zygisk","/data/local/tmp/frida-server",
            "/data/local/tmp/re.frida.server","/system/app/Superuser.apk","/system/xbin/daemonsu",
        ] {
            if Path::new(p).exists() { return 0; }
        }
        if Path::new("/dev/qemu_pipe").exists() || Path::new("/dev/socket/qemud").exists() { return 0; }
        1
    }
}
