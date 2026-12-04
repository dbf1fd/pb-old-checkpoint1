#pragma once
#include <string>

namespace pbs {

// Stable per-install id (HKLM\SOFTWARE\Microsoft\Cryptography\MachineGuid).
std::string MachineId();

// license.dat = base64(HMAC-SHA256(key, MachineId)).
bool VerifyLicense(const std::string& path, std::string* err);
bool MintLicense(const std::string& path, std::string* err);

} // namespace pbs
