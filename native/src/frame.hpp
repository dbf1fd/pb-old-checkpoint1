#pragma once
#include <mutex>
#include <string>
#include <vector>

#include "json.hpp"

namespace pbs {

struct Player {
    std::string name;
    int team = -999;
    int hp = -1, maxHp = -1;
    bool alive = true, enemy = false;
    double fx = 0, fy = 0, hx = 0, hy = 0;
    double wx = 0, wy = 0, wz = 0;
    double dist = 0;
};

struct Aim {
    bool has = false;
    std::string id;
    double dx = 0, dy = 0;   // screen px the crosshair must move this frame
    double ex = 0, ey = 0;   // target head, game CSS px
};

struct Frame {
    bool ok = false;
    std::string why = "waiting";
    double ts = 0;
    int w = 0, h = 0;
    double dpr = 1;
    bool meAlive = false;
    int meTeam = -999;
    int meHp = -1;
    std::vector<Player> players;
    Aim aim;
};

inline bool ParseFrame(const mj::Value& v, Frame& f) {
    f = Frame{};
    if (v.kind != mj::Value::Obj) return false;
    f.ok = v.get("ok") && v.get("ok")->kind == mj::Value::Bool && v.get("ok")->b;
    if (auto* why = v.get("why"); why && why->kind == mj::Value::Str) f.why = why->str;
    f.ts = v.n("ts");
    f.w = int(v.n("w"));
    f.h = int(v.n("h"));
    f.dpr = v.n("dpr", 1);

    if (auto* me = v.get("me"); me && me->kind == mj::Value::Obj) {
        f.meAlive = !(me->get("alive") && me->get("alive")->kind == mj::Value::Bool && !me->get("alive")->b);
        if (auto* t = me->get("team"); t && t->kind == mj::Value::Num) f.meTeam = int(t->num);
        if (auto* hp = me->get("hp"); hp && hp->kind == mj::Value::Num) f.meHp = int(hp->num);
    }

    if (auto* ps = v.get("players"); ps && ps->kind == mj::Value::Arr) {
        f.players.reserve(ps->arr.size());
        for (auto& pv : ps->arr) {
            if (pv.kind != mj::Value::Obj) continue;
            Player p;
            if (auto* n = pv.get("n"); n && n->kind == mj::Value::Str) p.name = n->str;
            if (auto* t = pv.get("t"); t && t->kind == mj::Value::Num) p.team = int(t->num);
            if (auto* hp = pv.get("hp"); hp && hp->kind == mj::Value::Num) p.hp = int(hp->num);
            if (auto* mx = pv.get("mx"); mx && mx->kind == mj::Value::Num) p.maxHp = int(mx->num);
            if (auto* al = pv.get("al"); al && al->kind == mj::Value::Bool) p.alive = al->b;
            if (auto* en = pv.get("en"); en && en->kind == mj::Value::Bool) p.enemy = en->b;
            auto num = [&](const char* k, double& out) {
                if (auto* q = pv.get(k); q && q->kind == mj::Value::Num) out = q->num;
            };
            num("fx", p.fx); num("fy", p.fy); num("hx", p.hx); num("hy", p.hy);
            num("wx", p.wx); num("wy", p.wy); num("wz", p.wz); num("d", p.dist);
            f.players.push_back(std::move(p));
        }
    }

    if (auto* a = v.get("aim"); a && a->kind == mj::Value::Obj) {
        f.aim.has = a->get("has") && a->get("has")->kind == mj::Value::Bool && a->get("has")->b;
        if (auto* id = a->get("id"); id && id->kind == mj::Value::Str) f.aim.id = id->str;
        f.aim.dx = a->n("dx");
        f.aim.dy = a->n("dy");
        f.aim.ex = a->n("ex");
        f.aim.ey = a->n("ey");
    }
    return true;
}

// Latest frame shared between the CDP reader and the overlay/aim loop.
class FrameStore {
public:
    void Set(const Frame& f) {
        std::lock_guard<std::mutex> lk(_m);
        _f = f;
        _seq++;
    }
    bool Get(Frame& out, uint64_t* seq = nullptr) {
        std::lock_guard<std::mutex> lk(_m);
        if (_seq == 0) return false;
        out = _f;
        if (seq) *seq = _seq;
        return true;
    }
    uint64_t Seq() { std::lock_guard<std::mutex> lk(_m); return _seq; }

private:
    std::mutex _m;
    Frame _f;
    uint64_t _seq = 0;
};

} // namespace pbs
