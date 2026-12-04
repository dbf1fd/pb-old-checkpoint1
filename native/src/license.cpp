#include "license.hpp"

#include <windows.h>
#include <bcrypt.h>
#include <wincrypt.h>

#include <cstdio>
#include <cstring>
#include <vector>

#pragma comment(lib, "bcrypt.lib")
#pragma comment(lib, "crypt32.lib")

namespace pbs {
namespace {

// Rotate before shipping. Same key must be used by the minting side.
const unsigned char kKey[] = {
    0x9e, 0x2b, 0x51, 0x77, 0x0c, 0x6a, 0xd4, 0x18, 0x33, 0x87, 0xaf, 0x05, 0x6d, 0xc1, 0x48, 0xb2,
    0x74, 0x19, 0xe5, 0x80, 0x2f, 0x9a, 0xcd, 0x63, 0x11, 0xbe, 0xf7, 0x3a, 0x58, 0x02, 0x9d, 0xe6,
};

std::string ToHex(const unsigned char* data, size_t n) {
    static const char* digits = "0123456789abcdef";
    std::string out;
    out.reserve(n * 2);
    for (size_t i = 0; i < n; i++) {
        out += digits[data[i] >> 4];
        out += digits[data[i] & 0xF];
    }
    return out;
}

bool HmacSha256(const std::string& data, std::vector<unsigned char>& mac, std::string* err) {
    BCRYPT_ALG_HANDLE alg = nullptr;
    NTSTATUS st = BCryptOpenAlgorithmProvider(&alg, BCRYPT_SHA256_ALGORITHM, nullptr,
                                              BCRYPT_ALG_HANDLE_HMAC_FLAG);
    if (st < 0) { if (err) *err = "BCryptOpenAlgorithmProvider failed"; return false; }

    BCRYPT_HASH_HANDLE hash = nullptr;
    st = BCryptCreateHash(alg, &hash, nullptr, 0, const_cast<PUCHAR>(kKey), sizeof kKey, 0);
    if (st < 0) { BCryptCloseAlgorithmProvider(alg, 0); if (err) *err = "BCryptCreateHash failed"; return false; }

    st = BCryptHashData(hash, reinterpret_cast<PUCHAR>(const_cast<char*>(data.data())),
                        ULONG(data.size()), 0);
    mac.assign(32, 0);
    if (st >= 0) st = BCryptFinishHash(hash, mac.data(), ULONG(mac.size()), 0);
    BCryptDestroyHash(hash);
    BCryptCloseAlgorithmProvider(alg, 0);
    if (st < 0) { if (err) *err = "hash failed"; return false; }
    return true;
}

bool ReadFileBytes(const std::string& path, std::string& out) {
    FILE* f = nullptr;
    if (fopen_s(&f, path.c_str(), "rb") != 0 || !f) return false;
    fseek(f, 0, SEEK_END);
    long n = ftell(f);
    fseek(f, 0, SEEK_SET);
    if (n < 0) { fclose(f); return false; }
    out.resize(size_t(n));
    size_t got = n ? fread(out.data(), 1, size_t(n), f) : 0;
    fclose(f);
    out.resize(got);
    return true;
}

bool DecodeBase64(const std::string& in, std::string& out) {
    DWORD n = DWORD(in.size());
    if (!CryptStringToBinaryA(in.c_str(), n, CRYPT_STRING_BASE64, nullptr, &n, nullptr, nullptr))
        return false;
    out.resize(n);
    return CryptStringToBinaryA(in.c_str(), DWORD(in.size()), CRYPT_STRING_BASE64,
                                reinterpret_cast<BYTE*>(out.data()), &n, nullptr, nullptr) != FALSE;
}

std::string Trim(std::string s) {
    while (!s.empty() && (s.back() == '\r' || s.back() == '\n' || s.back() == ' ' || s.back() == '\t'))
        s.pop_back();
    size_t i = 0;
    while (i < s.size() && (s[i] == ' ' || s[i] == '\t')) i++;
    return s.substr(i);
}

} // namespace

std::string MachineId() {
    char buf[128]{};
    DWORD size = sizeof buf;
    if (RegGetValueA(HKEY_LOCAL_MACHINE, "SOFTWARE\\Microsoft\\Cryptography", "MachineGuid",
                     RRF_RT_REG_SZ, nullptr, buf, &size) == ERROR_SUCCESS && buf[0]) {
        return std::string(buf);
    }
    return "unknown-machine";
}

bool VerifyLicense(const std::string& path, std::string* err) {
    std::string raw;
    if (!ReadFileBytes(path, raw)) { if (err) *err = "license.dat not found"; return false; }

    std::string sig;
    if (!DecodeBase64(Trim(raw), sig) || sig.size() != 32) {
        if (err) *err = "license.dat is not a 32-byte base64 signature";
        return false;
    }

    std::vector<unsigned char> mac;
    if (!HmacSha256(MachineId(), mac, err)) return false;
    if (mac.size() != sig.size()) { if (err) *err = "signature size mismatch"; return false; }
    if (memcmp(mac.data(), sig.data(), mac.size()) != 0) {
        if (err) *err = "license does not match this machine (" + MachineId() + ")";
        return false;
    }
    return true;
}

bool MintLicense(const std::string& path, std::string* err) {
    std::vector<unsigned char> mac;
    if (!HmacSha256(MachineId(), mac, err)) return false;

    DWORD n = 0;
    CryptBinaryToStringA(mac.data(), DWORD(mac.size()), CRYPT_STRING_BASE64 | CRYPT_STRING_NOCRLF,
                         nullptr, &n);
    std::string b64(n, '\0');
    if (!CryptBinaryToStringA(mac.data(), DWORD(mac.size()),
                              CRYPT_STRING_BASE64 | CRYPT_STRING_NOCRLF, b64.data(), &n)) {
        if (err) *err = "base64 encode failed";
        return false;
    }
    b64.resize(strlen(b64.c_str()));

    FILE* f = nullptr;
    if (fopen_s(&f, path.c_str(), "wb") != 0 || !f) { if (err) *err = "cannot write license.dat"; return false; }
    fwrite(b64.data(), 1, b64.size(), f);
    fclose(f);
    return true;
}

} // namespace pbs
