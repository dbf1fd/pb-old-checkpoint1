#include "cdp.hpp"

#include <atomic>
#include <chrono>
#include <condition_variable>
#include <map>
#include <memory>
#include <mutex>
#include <thread>

#include "json.hpp"

namespace pbs {

struct Cdp::Impl {
    WsClient ws;
    std::thread reader;
    std::atomic<bool> stop{false};
    std::atomic<int> nextId{1};

    struct Pending {
        std::mutex m;
        std::condition_variable cv;
        bool done = false;
        mj::Value msg;
    };
    std::mutex pendingMutex;
    std::map<int, std::shared_ptr<Pending>> pending;
    std::mutex sendMutex;
};

Cdp::~Cdp() { Close(); }

bool Cdp::Connect(std::string host, uint16_t port, std::string path, std::string* err) {
    Close();
    _impl = new Impl();
    if (!_impl->ws.Connect(host, port, path, err)) return false;

    _impl->reader = std::thread([this] {
        Impl* im = _impl;
        while (!im->stop) {
            std::string text, rxErr;
            if (!im->ws.Receive(text, &rxErr)) {
                if (!im->stop) {
                    std::lock_guard<std::mutex> lk(im->pendingMutex);
                    for (auto& [id, p] : im->pending) {
                        std::lock_guard<std::mutex> pl(p->m);
                        p->done = true;
                        p->cv.notify_all();
                    }
                    im->pending.clear();
                }
                return;
            }

            mj::Value msg;
            if (!mj::parse(text, msg)) continue;

            if (auto* idv = msg.get("id"); idv && idv->kind == mj::Value::Num) {
                int id = int(idv->num);
                std::shared_ptr<Impl::Pending> p;
                {
                    std::lock_guard<std::mutex> lk(im->pendingMutex);
                    auto it = im->pending.find(id);
                    if (it != im->pending.end()) { p = it->second; im->pending.erase(it); }
                }
                if (p) {
                    std::lock_guard<std::mutex> pl(p->m);
                    p->msg = std::move(msg);
                    p->done = true;
                    p->cv.notify_all();
                }
                continue;
            }
            if (auto* method = msg.get("method"); method && method->kind == mj::Value::Str) {
                CdpEvent ev{method->str, {}};
                if (auto* params = msg.get("params")) ev.params = *params;
                if (_onEvent) _onEvent(ev);
            }
        }
    });
    return true;
}

void Cdp::Close() {
    if (!_impl) return;
    _impl->stop = true;
    _impl->ws.Close();
    if (_impl->reader.joinable()) _impl->reader.join();
    delete _impl;
    _impl = nullptr;
}

bool Cdp::Call(const std::string& method, const std::string& params_json, mj::Value& result,
               std::string* err, int timeout_ms) {
    if (!_impl) { if (err) *err = "cdp not connected"; return false; }

    int id = _impl->nextId++;
    auto p = std::make_shared<Impl::Pending>();
    {
        std::lock_guard<std::mutex> lk(_impl->pendingMutex);
        _impl->pending[id] = p;
    }

    std::string payload = "{\"id\":" + std::to_string(id) + ",\"method\":\"" + mj::escape(method) +
                          "\",\"params\":" + (params_json.empty() ? "{}" : params_json) + "}";
    {
        std::lock_guard<std::mutex> lk(_impl->sendMutex);
        if (!_impl->ws.Send(payload)) {
            std::lock_guard<std::mutex> pl(_impl->pendingMutex);
            _impl->pending.erase(id);
            if (err) *err = "send failed";
            return false;
        }
    }

    std::unique_lock<std::mutex> pl(p->m);
    if (!p->cv.wait_for(pl, std::chrono::milliseconds(timeout_ms), [&] { return p->done; })) {
        std::lock_guard<std::mutex> lk(_impl->pendingMutex);
        _impl->pending.erase(id);
        if (err) *err = "timeout: " + method;
        return false;
    }
    if (p->msg.kind == mj::Value::Null) { if (err) *err = "socket closed during " + method; return false; }

    if (auto* e = p->msg.get("error")) {
        if (err) *err = "cdp error: " + (e->get("message") ? e->get("message")->str : std::string("?"));
        return false;
    }
    if (auto* r = p->msg.get("result")) result = *r;
    else result = mj::Value{};
    return true;
}

bool Cdp::Eval(const std::string& expression, std::string& out, std::string* err, int timeout_ms) {
    std::string params = "{\"expression\":\"" + mj::escape(expression) +
                         "\",\"returnByValue\":true,\"awaitPromise\":true,\"silent\":true}";
    mj::Value result;
    if (!Call("Runtime.evaluate", params, result, err, timeout_ms)) return false;
    if (auto* ex = result.get("exceptionDetails")) {
        if (err) {
            auto* t = ex->get("text");
            *err = "js exception: " + (t && t->kind == mj::Value::Str ? t->str : std::string("?"));
        }
        return false;
    }
    auto* res = result.get("result");
    if (!res) { out.clear(); return true; }
    if (auto* v = res->get("value")) {
        out = v->kind == mj::Value::Str ? v->str : "null";
        return true;
    }
    out.clear();
    return true;
}

} // namespace pbs
