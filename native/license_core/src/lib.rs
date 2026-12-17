use ed25519_dalek::{Signature, Verifier, VerifyingKey};

#[no_mangle]
pub unsafe extern "C" fn pb_verify_ed25519(
    pubkey: *const u8,
    pubkey_len: usize,
    msg: *const u8,
    msg_len: usize,
    sig: *const u8,
    sig_len: usize,
) -> i32 {
    if pubkey.is_null() || msg.is_null() || sig.is_null() {
        return 0;
    }
    if pubkey_len != ed25519_dalek::PUBLIC_KEY_LENGTH || sig_len != ed25519_dalek::SIGNATURE_LENGTH {
        return 0;
    }
    let pk_slice = std::slice::from_raw_parts(pubkey, 32);
    let mut pk = [0u8; 32];
    pk.copy_from_slice(pk_slice);
    let vk = match VerifyingKey::from_bytes(&pk) {
        Ok(v) => v,
        Err(_) => return 0,
    };
    let msg_slice = std::slice::from_raw_parts(msg, msg_len);
    let sig_slice = std::slice::from_raw_parts(sig, 64);
    let sig = match Signature::from_slice(sig_slice) {
        Ok(s) => s,
        Err(_) => return 0,
    };
    if vk.verify(msg_slice, &sig).is_ok() { 1 } else { 0 }
}
