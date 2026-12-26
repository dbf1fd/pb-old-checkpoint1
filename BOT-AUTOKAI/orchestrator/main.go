// BOT-AUTOKAI orchestrator (Go, stdlib only).
// Single binary: REST + SSE + embedded UI + allocator + timers + JSON persistence.
package main

import (
	"embed"
	"encoding/json"
	"flag"
	"fmt"
	"io"
	"log"
	"net/http"
	"os"
	"path/filepath"
	"sort"
	"strings"
	"sync"
	"time"
)

//go:embed ui/*
var uiFS embed.FS

type Agent struct {
	ID       string    `json:"id"`
	Host     string    `json:"host"`
	Online   bool      `json:"online"`
	LastSeen time.Time `json:"lastSeen"`
}

type Bot struct {
	ID        string `json:"id"`
	Name      string `json:"name"`
	AgentID   string `json:"agentId"`
	Account   string `json:"account"`
	Status    string `json:"status"` // IDLE ASSIGNED LOGIN LOBBY JOIN READY IN_MATCH RESULT
	RoomCode  string `json:"roomCode,omitempty"`
	LockOrder string `json:"lockOrder,omitempty"`
	FPS       int    `json:"fps"`
	W         int    `json:"w"`
	H         int    `json:"h"`
	Shooter   bool   `json:"shooter,omitempty"`
}

type Order struct {
	ID           string    `json:"id"`
	Customer     string    `json:"customer"`
	Mode         string    `json:"mode"` // SELF | ASSISTED
	Status       string    `json:"status"`
	Bots         int       `json:"bots"`
	DurationMin  int       `json:"durationMin"`
	RoomNamePref string    `json:"roomNamePref,omitempty"`
	Account      string    `json:"account,omitempty"` // ASSISTED shooter account
	RoomCode     string    `json:"roomCode,omitempty"`
	Price        int       `json:"price"`
	CreatedAt    time.Time `json:"createdAt"`
	ActivatedAt  time.Time `json:"activatedAt,omitempty"`
	ExpiresAt    time.Time `json:"expiresAt,omitempty"`
}

type Room struct {
	Code        string    `json:"code"`
	OrderID     string    `json:"orderId"`
	HeadBotID   string    `json:"headBotId"`
	BotIDs      []string  `json:"botIds"`
	ShooterAcc  string    `json:"shooterAcc,omitempty"`
	Status      string    `json:"status"` // PROVISIONING ACTIVE RECONNECTING ENDING CLOSED
	GameRoomID  string    `json:"gameRoomId,omitempty"`
	GameRoomPw  string    `json:"gameRoomPw,omitempty"`
	Channel     string    `json:"channel,omitempty"`
	CreatedAt   time.Time `json:"createdAt"`
	ActivatedAt time.Time `json:"activatedAt,omitempty"`
	ExpiresAt   time.Time `json:"expiresAt,omitempty"`
}

type Command struct {
	ID   string         `json:"id"`
	Type string         `json:"type"`
	Data map[string]any `json:"data"`
}

type State struct {
	Seq      int                 `json:"seq"`
	Agents   map[string]*Agent   `json:"agents"`
	Bots     map[string]*Bot     `json:"bots"`
	Orders   map[string]*Order   `json:"orders"`
	Rooms    map[string]*Room    `json:"rooms"`
	Commands map[string][]Command `json:"commands"`
	NextOrd  int                 `json:"nextOrd"`
}

type Server struct {
	mu    sync.Mutex
	st    State
	subs  map[chan []byte]struct{}
	path  string
}

func newServer(path string) *Server {
	s := &Server{path: path, subs: map[chan []byte]struct{}{}}
	s.st = State{
		Seq:      204,
		Agents:   map[string]*Agent{},
		Bots:     map[string]*Bot{},
		Orders:   map[string]*Order{},
		Rooms:    map[string]*Room{},
		Commands: map[string][]Command{},
		NextOrd:  1041,
	}
	if b, err := os.ReadFile(path); err == nil {
		if err := json.Unmarshal(b, &s.st); err == nil {
			return s
		}
	}
	return s
}

func (s *Server) save() {
	b, _ := json.MarshalIndent(s.st, "", "  ")
	tmp := s.path + ".tmp"
	if err := os.WriteFile(tmp, b, 0644); err == nil {
		_ = os.Rename(tmp, s.path)
	}
}

func (s *Server) publish() {
	b, _ := json.Marshal(map[string]any{"t": "state", "seq": s.st.Seq})
	for ch := range s.subs {
		select {
		case ch <- b:
		default:
		}
	}
}

func (s *Server) touch() { s.st.Seq++; s.save(); s.publish() }

func (s *Server) cmds(agentID, typ string, data map[string]any) {
	s.st.Commands[agentID] = append(s.st.Commands[agentID], Command{
		ID: fmt.Sprintf("c%d", time.Now().UnixNano()), Type: typ, Data: data,
	})
}

func writeJSON(w http.ResponseWriter, code int, v any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(code)
	_ = json.NewEncoder(w).Encode(v)
}

func readJSON(r *http.Request, v any) error {
	defer r.Body.Close()
	b, err := io.ReadAll(io.LimitReader(r.Body, 1<<20))
	if err != nil {
		return err
	}
	return json.Unmarshal(b, v)
}

// ---------- allocator ----------

func (s *Server) allocator() {
	// mark agents offline
	now := time.Now()
	for _, a := range s.st.Agents {
		if a.Online && now.Sub(a.LastSeen) > 15*time.Second {
			a.Online = false
		}
	}
	// try queued/confirmed orders FIFO
	var ids []string
	for id, o := range s.st.Orders {
		if o.Status == "CONFIRMED" || o.Status == "QUEUED" {
			ids = append(ids, id)
		}
	}
	sort.Strings(ids)
	for _, id := range ids {
		o := s.st.Orders[id]
		var avail []*Bot
		for _, b := range s.st.Bots {
			if b.Status != "IDLE" || b.Shooter {
				continue
			}
			a := s.st.Agents[b.AgentID]
			if a == nil || !a.Online {
				continue
			}
			avail = append(avail, b)
		}
		need := o.Bots
		if len(avail) < need {
			o.Status = "QUEUED"
			continue
		}
		sort.Slice(avail, func(i, j int) bool {
			if avail[i].AgentID != avail[j].AgentID {
				return avail[i].AgentID < avail[j].AgentID
			}
			return avail[i].ID < avail[j].ID
		})
		pick := avail[:need]
		head := pick[0]
		s.st.Seq++
		code := fmt.Sprintf("#K-%d", s.st.Seq)
		if o.RoomNamePref != "" {
			code = o.RoomNamePref
		}
		rm := &Room{Code: code, OrderID: o.ID, HeadBotID: head.ID, Status: "PROVISIONING", CreatedAt: now,
			ShooterAcc: o.Account}
		for _, b := range pick {
			b.Status = "ASSIGNED"
			b.LockOrder = o.ID
			b.RoomCode = code
			b.Shooter = false
			rm.BotIDs = append(rm.BotIDs, b.ID)
		}
		o.Status = "PROVISIONING"
		o.RoomCode = code
		s.st.Rooms[code] = rm
		// dispatch: head creates room, members join/ready, shooter account (ASSISTED)
		s.cmds(head.AgentID, "room.create", map[string]any{
			"botId": head.ID, "orderId": o.ID, "roomName": code,
			"channel": "server001/EXPFARM", "slots": o.Bots,
		})
		for _, b := range pick[1:] {
			s.cmds(b.AgentID, "room.join", map[string]any{
				"botId": b.ID, "orderId": o.ID, "roomName": code, "as": "member",
			})
		}
		if o.Mode == "ASSISTED" && o.Account != "" {
			// the shooter is the customer's account running in a dedicated bot instance marked Shooter
			s.cmds(head.AgentID, "shooter.join", map[string]any{
				"account": o.Account, "orderId": o.ID, "roomName": code, "script": "farm-A",
			})
		}
	}
}

func (s *Server) tick() {
	s.mu.Lock()
	defer s.mu.Unlock()
	changed := false
	now := time.Now()
	s.allocator()
	for _, o := range s.st.Orders {
		switch o.Status {
		case "ACTIVE":
			if !o.ExpiresAt.IsZero() && now.After(o.ExpiresAt.Add(-5*time.Minute)) {
				o.Status = "EXPIRING"
				changed = true
			}
		case "EXPIRING":
			if !o.ExpiresAt.IsZero() && now.After(o.ExpiresAt) {
				o.Status = "ENDING"
				changed = true
				if rm := s.st.Rooms[o.RoomCode]; rm != nil {
					rm.Status = "ENDING"
					a := s.st.Agents[s.st.Bots[rm.HeadBotID].AgentID]
					id := ""
					if a != nil {
						id = a.ID
					}
					if id != "" {
						s.cmds(id, "room.end", map[string]any{"botId": rm.HeadBotID, "roomName": rm.Code, "cmd": "#E"})
					}
				}
			}
		case "ENDING":
			if rm := s.st.Rooms[o.RoomCode]; rm != nil {
				rm.Status = "CLOSED"
				for _, bid := range rm.BotIDs {
					if b := s.st.Bots[bid]; b != nil {
						b.Status = "IDLE"
						b.RoomCode = ""
						b.LockOrder = ""
					}
				}
			}
			o.Status = "CLOSED"
			changed = true
		}
	}
	if changed {
		s.touch()
	}
}

// ---------- HTTP ----------

func (s *Server) routes() *http.ServeMux {
	m := http.NewServeMux()

	m.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path == "/" {
			s.serveUI(w, "ui/uxui-customer.html")
			return
		}
		http.NotFound(w, r)
	})
	m.HandleFunc("/admin", func(w http.ResponseWriter, r *http.Request) { s.serveUI(w, "ui/uxui-admin.html") })
	m.HandleFunc("/flows", func(w http.ResponseWriter, r *http.Request) { s.serveUI(w, "ui/uxui-flows.html") })
	m.HandleFunc("/ui/", func(w http.ResponseWriter, r *http.Request) {
		p := strings.TrimPrefix(r.URL.Path, "/")
		b, err := uiFS.ReadFile(p)
		if err != nil {
			http.NotFound(w, r)
			return
		}
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		_, _ = w.Write(b)
	})

	m.HandleFunc("/api/state", func(w http.ResponseWriter, r *http.Request) {
		s.mu.Lock()
		defer s.mu.Unlock()
		writeJSON(w, 200, s.st)
	})

	m.HandleFunc("/api/events", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "text/event-stream")
		w.Header().Set("Cache-Control", "no-cache")
		w.Header().Set("Connection", "keep-alive")
		fl, ok := w.(http.Flusher)
		if !ok {
			http.Error(w, "no flush", 500)
			return
		}
		ch := make(chan []byte, 8)
		s.mu.Lock()
		s.subs[ch] = struct{}{}
		s.mu.Unlock()
		defer func() {
			s.mu.Lock()
			delete(s.subs, ch)
			s.mu.Unlock()
		}()
		fmt.Fprintf(w, "event: hello\ndata: {}\n\n")
		fl.Flush()
		for {
			select {
			case <-r.Context().Done():
				return
			case b := <-ch:
				fmt.Fprintf(w, "event: change\ndata: %s\n\n", b)
				fl.Flush()
			}
		}
	})

	// agents
	m.HandleFunc("/api/agents/register", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != "POST" {
			writeJSON(w, 405, map[string]string{"error": "POST only"})
			return
		}
		var in struct {
			ID   string `json:"id"`
			Host string `json:"host"`
		}
		if err := readJSON(r, &in); err != nil || in.ID == "" {
			writeJSON(w, 400, map[string]string{"error": "bad json"})
			return
		}
		s.mu.Lock()
		defer s.mu.Unlock()
		a := s.st.Agents[in.ID]
		if a == nil {
			a = &Agent{ID: in.ID}
			s.st.Agents[in.ID] = a
		}
		a.Host = in.Host
		a.Online = true
		a.LastSeen = time.Now()
		s.touch()
		writeJSON(w, 200, map[string]any{"ok": true, "agent": a})
	})

	m.HandleFunc("/api/agents/heartbeat", func(w http.ResponseWriter, r *http.Request) {
		var in struct {
			ID    string            `json:"id"`
			Bots  map[string]string `json:"bots"` // botId -> state
		}
		if err := readJSON(r, &in); err != nil || in.ID == "" {
			writeJSON(w, 400, map[string]string{"error": "bad json"})
			return
		}
		s.mu.Lock()
		defer s.mu.Unlock()
		a := s.st.Agents[in.ID]
		if a == nil {
			a = &Agent{ID: in.ID}
			s.st.Agents[in.ID] = a
		}
		a.Online = true
		a.LastSeen = time.Now()
		for bid, st := range in.Bots {
			if b := s.st.Bots[bid]; b != nil {
				b.Status = st
			}
		}
		writeJSON(w, 200, map[string]any{"ok": true})
	})

	m.HandleFunc("/api/agents/commands", func(w http.ResponseWriter, r *http.Request) {
		id := r.URL.Query().Get("id")
		s.mu.Lock()
		defer s.mu.Unlock()
		list := s.st.Commands[id]
		s.st.Commands[id] = nil
		if list == nil {
			list = []Command{}
		}
		writeJSON(w, 200, map[string]any{"commands": list})
	})

	m.HandleFunc("/api/agents/events", func(w http.ResponseWriter, r *http.Request) {
		var in struct {
			AgentID string `json:"agentId"`
			Type    string `json:"type"`
			BotID   string `json:"botId"`
			Room    string `json:"room"`
			GameRoomID string `json:"gameRoomId"`
			Password   string `json:"password"`
			Channel    string `json:"channel"`
			State      string `json:"state"`
		}
		if err := readJSON(r, &in); err != nil {
			writeJSON(w, 400, map[string]string{"error": "bad json"})
			return
		}
		s.mu.Lock()
		defer s.mu.Unlock()
		switch in.Type {
		case "room.created":
			if rm := s.st.Rooms[in.Room]; rm != nil {
				rm.GameRoomID, rm.GameRoomPw, rm.Channel = in.GameRoomID, in.Password, in.Channel
			}
		case "room.ready":
			if rm := s.st.Rooms[in.Room]; rm != nil {
				rm.Status = "ACTIVE"
				rm.ActivatedAt = time.Now()
				if o := s.st.Orders[rm.OrderID]; o != nil {
					o.Status = "ACTIVE"
					o.ActivatedAt = time.Now()
					o.ExpiresAt = time.Now().Add(time.Duration(o.DurationMin) * time.Minute)
					rm.ExpiresAt = o.ExpiresAt
				}
				for _, bid := range rm.BotIDs {
					if b := s.st.Bots[bid]; b != nil {
						b.Status = "IN_MATCH"
					}
				}
			}
		case "room.reconnecting":
			if rm := s.st.Rooms[in.Room]; rm != nil && rm.Status == "ACTIVE" {
				rm.Status = "RECONNECTING"
			}
		case "bot.state":
			if b := s.st.Bots[in.BotID]; b != nil && in.State != "" {
				b.Status = in.State
			}
		}
		s.touch()
		writeJSON(w, 200, map[string]any{"ok": true})
	})

	// bots / screens
	m.HandleFunc("/api/bots", func(w http.ResponseWriter, r *http.Request) {
		switch r.Method {
		case "GET":
			s.mu.Lock()
			defer s.mu.Unlock()
			list := make([]*Bot, 0, len(s.st.Bots))
			for _, b := range s.st.Bots {
				list = append(list, b)
			}
			sort.Slice(list, func(i, j int) bool { return list[i].Name < list[j].Name })
			writeJSON(w, 200, list)
		case "POST":
			var in Bot
			if err := readJSON(r, &in); err != nil || in.Name == "" || in.AgentID == "" {
				writeJSON(w, 400, map[string]string{"error": "need name, agentId"})
				return
			}
			s.mu.Lock()
			defer s.mu.Unlock()
			if in.ID == "" {
				in.ID = fmt.Sprintf("bot-%d", time.Now().UnixNano())
			}
			if in.Status == "" {
				in.Status = "IDLE"
			}
			if in.FPS == 0 {
				in.FPS = 60
			}
			if in.W == 0 || in.H == 0 {
				in.W, in.H = 854, 480
			}
			b := in
			s.st.Bots[b.ID] = &b
			s.touch()
			// tell agent to open this screen (WebView2 env + profile)
			s.cmds(b.AgentID, "screen.create", map[string]any{
				"botId": b.ID, "name": b.Name, "account": b.Account,
				"fps": b.FPS, "w": b.W, "h": b.H,
			})
			writeJSON(w, 201, b)
		default:
			writeJSON(w, 405, map[string]string{"error": "method"})
		}
	})

	// orders
	m.HandleFunc("/api/orders", func(w http.ResponseWriter, r *http.Request) {
		switch r.Method {
		case "GET":
			s.mu.Lock()
			defer s.mu.Unlock()
			list := make([]*Order, 0, len(s.st.Orders))
			for _, o := range s.st.Orders {
				list = append(list, o)
			}
			sort.Slice(list, func(i, j int) bool { return list[i].CreatedAt.Before(list[j].CreatedAt) })
			writeJSON(w, 200, list)
		case "POST":
			var in struct {
				Customer     string `json:"customer"`
				Mode         string `json:"mode"`
				Bots         int    `json:"bots"`
				DurationMin  int    `json:"durationMin"`
				RoomNamePref string `json:"roomNamePref"`
				Account      string `json:"account"`
			}
			if err := readJSON(r, &in); err != nil {
				writeJSON(w, 400, map[string]string{"error": "bad json"})
				return
			}
			if in.Bots == 0 {
				in.Bots = 8
			}
			if in.DurationMin == 0 {
				in.DurationMin = 60
			}
			if in.Mode == "" {
				in.Mode = "SELF"
			}
			price := 90
			if in.Bots == 3 {
				price = 50
			}
			if in.Mode == "ASSISTED" {
				price += 30
			}
			s.mu.Lock()
			defer s.mu.Unlock()
			s.st.NextOrd++
			o := &Order{
				ID: fmt.Sprintf("ORD-%d", s.st.NextOrd), Customer: in.Customer, Mode: in.Mode,
				Status: "CONFIRMED", Bots: in.Bots, DurationMin: in.DurationMin,
				RoomNamePref: in.RoomNamePref, Account: in.Account, Price: price, CreatedAt: time.Now(),
			}
			s.st.Orders[o.ID] = o
			s.allocator()
			s.touch()
			writeJSON(w, 201, o)
		default:
			writeJSON(w, 405, map[string]string{"error": "method"})
		}
	})

	m.HandleFunc("/api/orders/", func(w http.ResponseWriter, r *http.Request) {
		rest := strings.TrimPrefix(r.URL.Path, "/api/orders/")
		parts := strings.Split(rest, "/")
		id := parts[0]
		s.mu.Lock()
		defer s.mu.Unlock()
		o := s.st.Orders[id]
		if o == nil {
			writeJSON(w, 404, map[string]string{"error": "not found"})
			return
		}
		action := ""
		if len(parts) > 1 {
			action = parts[1]
		}
		switch action {
		case "extend":
			var in struct {
				Min int `json:"min"`
			}
			_ = readJSON(r, &in)
			if in.Min == 0 {
				in.Min = 30
			}
			if o.Status == "ACTIVE" || o.Status == "EXPIRING" {
				o.ExpiresAt = o.ExpiresAt.Add(time.Duration(in.Min) * time.Minute)
				o.Status = "ACTIVE"
				if rm := s.st.Rooms[o.RoomCode]; rm != nil {
					rm.ExpiresAt = o.ExpiresAt
					rm.Status = "ACTIVE"
				}
				s.touch()
			}
		case "cancel":
			if o.Status == "CONFIRMED" || o.Status == "QUEUED" {
				o.Status = "CANCELLED"
			} else if o.Status == "ACTIVE" || o.Status == "EXPIRING" {
				o.Status = "ENDING"
			}
			s.touch()
		case "":
		default:
			writeJSON(w, 404, map[string]string{"error": "unknown action"})
			return
		}
		writeJSON(w, 200, o)
	})

	return m
}

func (s *Server) serveUI(w http.ResponseWriter, path string) {
	b, err := uiFS.ReadFile(path)
	if err != nil {
		http.Error(w, "ui not found", 404)
		return
	}
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	_, _ = w.Write(b)
}

func main() {
	addr := flag.String("addr", "127.0.0.1:8787", "listen address")
	statePath := flag.String("state", "state.json", "state file path")
	flag.Parse()
	abs, _ := filepath.Abs(*statePath)
	s := newServer(abs)
	go func() {
		for range time.Tick(time.Second) {
			s.tick()
		}
	}()
	log.Printf("BOT-AUTOKAI orchestrator listening on http://%s (state: %s)", *addr, abs)
	if err := http.ListenAndServe(*addr, s.routes()); err != nil {
		log.Fatal(err)
	}
}
