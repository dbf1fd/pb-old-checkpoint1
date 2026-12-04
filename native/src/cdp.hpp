#pragma once
#include <cstdint>
#include <functional>
#include <string>

#include "json.hpp"
#include "ws.hpp"

namespace pbs {

struct CdpEvent {
    std::string method;
    mj::Value params;
};

class Cdp {
public:
    ~Cdp();
    bool Connect(std::string host, uint16_t port, std::string path, std::string* err);
    void Close();

    // params_json: object literal, e.g. {"expression":"1+1"}. Empty means {}.
    bool Call(const std::string& method, const std::string& params_json, mj::Value& result,
              std::string* err, int timeout_ms = 5000);
    bool Eval(const std::string& expression, std::string& out, std::string* err,
              int timeout_ms = 3000);

    void OnEvent(std::function<void(const CdpEvent&)> cb) { _onEvent = std::move(cb); }

private:
    struct Impl;
    Impl* _impl = nullptr;
    std::function<void(const CdpEvent&)> _onEvent;
};

} // namespace pbs
