#pragma once
#include <cstdint>
#include <string>
#include <string_view>

namespace pbs {

// WebSocket over WinHTTP (Win8+). One blocking reader thread; Send is serialized.
class WsClient {
public:
    WsClient() = default;
    ~WsClient();
    WsClient(const WsClient&) = delete;
    WsClient& operator=(const WsClient&) = delete;

    bool Connect(std::string host, uint16_t port, std::string path, std::string* err);
    bool Send(std::string_view text);
    // Blocks until one full text message arrives or the socket dies.
    bool Receive(std::string& out, std::string* err);
    void Close();

private:
    void* _session = nullptr;
    void* _connect = nullptr;
    void* _socket = nullptr;
    bool _bad = false;
};

// One-shot plain HTTP GET, used for /json/list.
bool HttpGet(std::string host, uint16_t port, std::string path, std::string& body, std::string* err);

} // namespace pbs
