#include "ws.hpp"

#include <windows.h>
#include <winhttp.h>

#include <vector>

namespace pbs {
namespace {
std::wstring widen(std::string_view s) {
    if (s.empty()) return {};
    int n = MultiByteToWideChar(CP_UTF8, 0, s.data(), int(s.size()), nullptr, 0);
    std::wstring w(n, L'\0');
    MultiByteToWideChar(CP_UTF8, 0, s.data(), int(s.size()), w.data(), n);
    return w;
}
void set_error(std::string* err, const char* what, DWORD code = GetLastError()) {
    if (!err) return;
    *err = std::string(what) + " (winhttp " + std::to_string(code) + ")";
}
} // namespace

WsClient::~WsClient() { Close(); }

void WsClient::Close() {
    if (_socket) {
        WinHttpWebSocketClose(_socket, WINHTTP_WEB_SOCKET_SUCCESS_CLOSE_STATUS, nullptr, 0);
        WinHttpCloseHandle(_socket);
        _socket = nullptr;
    }
    if (_connect) { WinHttpCloseHandle(_connect); _connect = nullptr; }
    if (_session) { WinHttpCloseHandle(_session); _session = nullptr; }
}

bool WsClient::Connect(std::string host, uint16_t port, std::string path, std::string* err) {
    _session = WinHttpOpen(L"PBStealth/2.0", WINHTTP_ACCESS_TYPE_NO_PROXY,
                           WINHTTP_NO_PROXY_NAME, WINHTTP_NO_PROXY_BYPASS, 0);
    if (!_session) { set_error(err, "WinHttpOpen"); return false; }
    WinHttpSetTimeouts(_session, 2000, 2000, 3000, 5000);

    _connect = WinHttpConnect(_session, widen(host).c_str(), port, 0);
    if (!_connect) { set_error(err, "WinHttpConnect"); return false; }

    HINTERNET req = WinHttpOpenRequest(_connect, L"GET", widen(path).c_str(), nullptr,
                                       WINHTTP_NO_REFERER, WINHTTP_DEFAULT_ACCEPT_TYPES, 0);
    if (!req) { set_error(err, "WinHttpOpenRequest"); return false; }

    // Ask WinHTTP to upgrade this request into a WebSocket.
    if (!WinHttpSetOption(req, WINHTTP_OPTION_UPGRADE_TO_WEB_SOCKET, nullptr, 0)) {
        set_error(err, "WinHttpSetOption(upgrade)");
        WinHttpCloseHandle(req);
        return false;
    }
    if (!WinHttpSendRequest(req, WINHTTP_NO_ADDITIONAL_HEADERS, 0, nullptr, 0, 0, 0) ||
        !WinHttpReceiveResponse(req, nullptr)) {
        set_error(err, "handshake");
        WinHttpCloseHandle(req);
        return false;
    }
    _socket = WinHttpWebSocketCompleteUpgrade(req, 0);
    WinHttpCloseHandle(req);
    if (!_socket) { set_error(err, "CompleteUpgrade"); return false; }
    return true;
}

bool WsClient::Send(std::string_view text) {
    if (!_socket || _bad) return false;
    DWORD rc = WinHttpWebSocketSend(_socket, WINHTTP_WEB_SOCKET_UTF8_MESSAGE_BUFFER_TYPE,
                                    (PVOID)text.data(), DWORD(text.size()));
    if (rc != ERROR_SUCCESS) _bad = true;
    return rc == ERROR_SUCCESS;
}

bool WsClient::Receive(std::string& out, std::string* err) {
    if (!_socket) return false;
    std::vector<char> buf(64 * 1024);
    out.clear();
    for (;;) {
        DWORD read = 0;
        WINHTTP_WEB_SOCKET_BUFFER_TYPE type{};
        DWORD rc = WinHttpWebSocketReceive(_socket, buf.data(), DWORD(buf.size()), &read, &type);
        if (rc != ERROR_SUCCESS) {
            set_error(err, "WinHttpWebSocketReceive", rc);
            _bad = true;
            return false;
        }
        switch (type) {
            case WINHTTP_WEB_SOCKET_UTF8_FRAGMENT_BUFFER_TYPE:
            case WINHTTP_WEB_SOCKET_BINARY_FRAGMENT_BUFFER_TYPE:
                out.append(buf.data(), read);
                break;
            case WINHTTP_WEB_SOCKET_UTF8_MESSAGE_BUFFER_TYPE:
            case WINHTTP_WEB_SOCKET_BINARY_MESSAGE_BUFFER_TYPE:
                out.append(buf.data(), read);
                return true;
            case WINHTTP_WEB_SOCKET_CLOSE_BUFFER_TYPE:
                if (err) *err = "socket closed";
                _bad = true;
                return false;
            default:
                if (err) *err = "unexpected websocket buffer type";
                _bad = true;
                return false;
        }
    }
}

bool HttpGet(std::string host, uint16_t port, std::string path, std::string& body, std::string* err) {
    body.clear();
    HINTERNET session = WinHttpOpen(L"PBStealth/2.0", WINHTTP_ACCESS_TYPE_NO_PROXY,
                                    WINHTTP_NO_PROXY_NAME, WINHTTP_NO_PROXY_BYPASS, 0);
    if (!session) { set_error(err, "WinHttpOpen"); return false; }
    WinHttpSetTimeouts(session, 1500, 1500, 1500, 2500);
    HINTERNET conn = WinHttpConnect(session, widen(host).c_str(), port, 0);
    HINTERNET req = conn ? WinHttpOpenRequest(conn, L"GET", widen(path).c_str(), nullptr,
                                              WINHTTP_NO_REFERER, WINHTTP_DEFAULT_ACCEPT_TYPES, 0)
                         : nullptr;
    bool ok = req && WinHttpSendRequest(req, WINHTTP_NO_ADDITIONAL_HEADERS, 0, nullptr, 0, 0, 0) &&
              WinHttpReceiveResponse(req, nullptr);
    if (!ok) set_error(err, "http request");
    if (ok) {
        DWORD avail = 0;
        do {
            if (!WinHttpQueryDataAvailable(req, &avail)) break;
            if (!avail) break;
            std::string chunk(avail, '\0');
            DWORD read = 0;
            if (!WinHttpReadData(req, chunk.data(), avail, &read)) break;
            chunk.resize(read);
            body += chunk;
        } while (avail > 0);
    }
    if (req) WinHttpCloseHandle(req);
    if (conn) WinHttpCloseHandle(conn);
    WinHttpCloseHandle(session);
    return ok;
}

} // namespace pbs
