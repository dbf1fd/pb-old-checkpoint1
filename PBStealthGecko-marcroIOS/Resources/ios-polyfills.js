/* iOS WebKit compatibility polyfills injected at document-start (main frame) before game
   scripts. Targets APIs the game bundle uses that are missing on older iOS/WKWebView:
   - DecompressionStream  (Safari 16.4+) — boot packs asset lists as zlib ("deflate")
   - structuredClone      (Safari 15.4+)
   - Array/String .at()   (Safari 15.4+)
   - Object.hasOwn        (Safari 15.4+)
   - findLast/findLastIndex, Promise.any, crypto.randomUUID, replaceAll
   Each block is no-op when the native API exists. */
(function () {
  "use strict";
  var g = typeof window !== "undefined" ? window : this;

  if (typeof g.DecompressionStream === "undefined") {
    // ---- pure-JS raw DEFLATE (RFC 1951) decoder ----
    var LBASE = [3,4,5,6,7,8,9,10,11,13,15,17,19,23,27,31,35,43,51,59,67,83,99,115,131,163,195,227,258];
    var LEXT  = [0,0,0,0,0,0,0,0,1,1,1,1,2,2,2,2,3,3,3,3,4,4,4,4,5,5,5,5,0];
    var DBASE = [1,2,3,4,5,7,9,13,17,25,33,49,65,97,129,193,257,385,513,769,1025,1537,2049,3073,4097,6145,8193,12289,16385,24577];
    var DEXT  = [0,0,0,0,1,1,2,2,3,3,4,4,5,5,6,6,7,7,8,8,9,9,10,10,11,11,12,12,13,13];
    var CLORDER = [16,17,18,0,8,7,9,6,10,5,11,4,12,3,13,2,14,1,15];

    function Huff(n) { this.count = new Int32Array(16); this.sym = new Int32Array(n); }
    function buildHuff(lengths, n) {
      var h = new Huff(n), offs = new Int32Array(16), i, len, sum = 0;
      for (i = 0; i < n; i++) h.count[lengths[i]]++;
      h.count[0] = 0;
      for (i = 1; i < 16; i++) { offs[i] = offs[i - 1] + h.count[i - 1]; }
      for (i = 0; i < n; i++) { len = lengths[i]; if (len) h.sym[offs[len]++] = i; }
      // validate: over-subscribed / incomplete
      for (len = 1, sum = 0; len < 16; len++) { sum += h.count[len]; if (sum > (1 << len)) throw new Error("inflate: bad huffman lengths"); }
      return h;
    }

    function inflateRaw(input) {
      var pos = 0, bitbuf = 0, bitcnt = 0;
      var out = new Uint8Array(Math.max(64, input.length * 3)), outLen = 0;
      function ensure(n) {
        if (outLen + n <= out.length) return;
        var ns = out.length * 2;
        while (ns < outLen + n) ns *= 2;
        var no = new Uint8Array(ns); no.set(out.subarray(0, outLen)); out = no;
      }
      function bits(n) {
        while (bitcnt < n) {
          if (pos >= input.length) throw new Error("inflate: unexpected end of data");
          bitbuf |= input[pos++] << bitcnt;
          bitcnt += 8;
        }
        var v = bitbuf & ((1 << n) - 1);
        bitbuf >>>= n; bitcnt -= n;
        return v;
      }
      function decode(h) {
        var code = 0, first = 0, index = 0, len;
        for (len = 1; len < 16; len++) {
          code |= bits(1);
          var count = h.count[len];
          if (code - count < first) return h.sym[index + (code - first)];
          index += count; first += count; first <<= 1; code <<= 1;
        }
        throw new Error("inflate: bad huffman code");
      }
      var fixedLit = null, fixedDist = null;
      function fixed() {
        if (fixedLit) return;
        var ll = new Uint8Array(288), i;
        for (i = 0; i < 144; i++) ll[i] = 8;
        for (; i < 256; i++) ll[i] = 9;
        for (; i < 280; i++) ll[i] = 7;
        for (; i < 288; i++) ll[i] = 8;
        fixedLit = buildHuff(ll, 288);
        var dd = new Uint8Array(32);
        for (i = 0; i < 32; i++) dd[i] = 5;
        fixedDist = buildHuff(dd, 32);
      }
      var last;
      do {
        last = bits(1);
        var type = bits(2);
        if (type === 0) {
          // stored
          bitbuf = 0; bitcnt = 0;
          if (pos + 4 > input.length) throw new Error("inflate: stored header truncated");
          var slen = input[pos] | (input[pos + 1] << 8);
          var nlen = input[pos + 2] | (input[pos + 3] << 8);
          pos += 4;
          if ((slen ^ 0xffff) !== nlen) throw new Error("inflate: stored length mismatch");
          if (pos + slen > input.length) throw new Error("inflate: stored data truncated");
          ensure(slen);
          out.set(input.subarray(pos, pos + slen), outLen);
          outLen += slen; pos += slen;
        } else if (type === 1 || type === 2) {
          var litH, distH;
          if (type === 1) { fixed(); litH = fixedLit; distH = fixedDist; }
          else {
            var nlen = bits(5) + 257, ndist = bits(5) + 1, ncode = bits(4) + 4;
            var cl = new Uint8Array(19), i;
            for (i = 0; i < ncode; i++) cl[CLORDER[i]] = bits(3);
            var clH = buildHuff(cl, 19);
            var lengths = new Uint8Array(nlen + ndist), idx = 0;
            while (idx < lengths.length) {
              var sym = decode(clH);
              if (sym < 16) { lengths[idx++] = sym; }
              else {
                var rep, val = 0;
                if (sym === 16) { if (idx === 0) throw new Error("inflate: repeat with no previous"); val = lengths[idx - 1]; rep = bits(2) + 3; }
                else if (sym === 17) { rep = bits(3) + 3; }
                else { rep = bits(7) + 11; }
                if (idx + rep > lengths.length) throw new Error("inflate: code lengths overflow");
                while (rep--) lengths[idx++] = val;
              }
            }
            if (lengths[256] === 0) throw new Error("inflate: missing end-of-block code");
            var litLens = lengths.subarray(0, nlen);
            var distLens = lengths.subarray(nlen);
            litH = buildHuff(litLens, nlen);
            distH = buildHuff(distLens, ndist);
          }
          for (;;) {
            var s = decode(litH);
            if (s < 256) { ensure(1); out[outLen++] = s; }
            else if (s === 256) break;
            else {
              s -= 257;
              if (s >= 29) throw new Error("inflate: bad length symbol");
              var length = LBASE[s] + bits(LEXT[s]);
              var ds = decode(distH);
              if (ds >= 30) throw new Error("inflate: bad distance symbol");
              var dist = DBASE[ds] + bits(DEXT[ds]);
              if (dist > outLen) throw new Error("inflate: distance too far");
              ensure(length);
              for (var k = 0; k < length; k++) {
                out[outLen] = out[outLen - dist];
                outLen++;
              }
            }
          }
        } else {
          throw new Error("inflate: bad block type");
        }
      } while (!last);
      return out.subarray(0, outLen);
    }

    function toBytes(arr) {
      if (arr instanceof Uint8Array) return arr;
      if (arr && arr.buffer) return new Uint8Array(arr.buffer, arr.byteOffset || 0, arr.byteLength);
      return new Uint8Array(arr);
    }
    function concat(parts) {
      var total = 0, i;
      for (i = 0; i < parts.length; i++) total += parts[i].length;
      var out = new Uint8Array(total), o = 0;
      for (i = 0; i < parts.length; i++) { out.set(parts[i], o); o += parts[i].length; }
      return out;
    }
    function inflateByFormat(format, bytes) {
      if (format === "deflate-raw") return inflateRaw(bytes);
      if (format === "gzip") {
        if (bytes.length < 18 || bytes[0] !== 0x1f || bytes[1] !== 0x8b) throw new Error("inflate: bad gzip header");
        return inflateRaw(bytes.subarray(10, bytes.length - 8));
      }
      // "deflate": zlib header (2 bytes) + deflate + adler32 (4 bytes)
      if (bytes.length < 6) throw new Error("inflate: zlib stream too short");
      var cmf = bytes[0], flg = bytes[1];
      if ((cmf & 0x0f) !== 8) throw new Error("inflate: unsupported zlib method");
      var hdr = 2;
      if (flg & 0x20) hdr += 4; // FDICT
      return inflateRaw(bytes.subarray(hdr, bytes.length - 4));
    }

    class DecompressionStreamPoly {
      constructor(format) {
        var self = this;
        self.format = format || "deflate";
        self._parts = [];
        self._closed = false;
        self._flushed = false;
        self._err = null;
        self._controller = null;
        self.readable = new ReadableStream({
          start: function (c) { self._controller = c; },
          pull: function () { self._pump(); }
        });
        self.writable = new WritableStream({
          write: function (chunk) { self._parts.push(toBytes(chunk)); },
          close: function () { self._closed = true; self._pump(); },
          abort: function (e) { self._err = e || new Error("aborted"); self._pump(); }
        });
      }
      _pump() {
        if (this._flushed || !this._controller) return;
        if (this._err) { this._flushed = true; try { this._controller.error(this._err); } catch (e) {} return; }
        if (!this._closed) return;
        this._flushed = true;
        try {
          var out = inflateByFormat(this.format, concat(this._parts));
          this._controller.enqueue(out);
          this._controller.close();
        } catch (e) {
          try { this._controller.error(e); } catch (e2) {}
        }
      }
    }
    g.DecompressionStream = DecompressionStreamPoly;
  }

  if (typeof g.structuredClone !== "function") {
    g.structuredClone = function (value) {
      var seen = typeof WeakMap === "function" ? new WeakMap() : null;
      function clone(v) {
        if (v === null || typeof v !== "object") {
          if (typeof v === "function" || typeof v === "symbol") throw new TypeError("structuredClone: cannot clone " + typeof v);
          return v;
        }
        if (seen && seen.has(v)) return seen.get(v);
        var out, i, k, keys;
        if (v instanceof Date) out = new Date(v.getTime());
        else if (v instanceof RegExp) out = new RegExp(v.source, v.flags);
        else if (typeof ArrayBuffer !== "undefined" && v instanceof ArrayBuffer) out = v.slice(0);
        else if (typeof ArrayBuffer !== "undefined" && ArrayBuffer.isView && ArrayBuffer.isView(v)) {
          out = new v.constructor(v.buffer.slice(v.byteOffset, v.byteOffset + v.byteLength));
        } else if (typeof Map !== "undefined" && v instanceof Map) {
          out = new Map();
          if (seen) seen.set(v, out);
          v.forEach(function (val, key) { out.set(clone(key), clone(val)); });
          return out;
        } else if (typeof Set !== "undefined" && v instanceof Set) {
          out = new Set();
          if (seen) seen.set(v, out);
          v.forEach(function (val) { out.add(clone(val)); });
          return out;
        } else if (Array.isArray(v)) {
          out = new Array(v.length);
          if (seen) seen.set(v, out);
          for (i = 0; i < v.length; i++) if (i in v) out[i] = clone(v[i]);
          return out;
        } else if (typeof Error !== "undefined" && v instanceof Error) {
          out = new Error(v.message);
          out.name = v.name;
          if ("stack" in v) out.stack = v.stack;
        } else {
          out = Object.create(Object.getPrototypeOf(v) === null ? null : Object.prototype);
          if (seen) seen.set(v, out);
          keys = Object.keys(v);
          for (i = 0; i < keys.length; i++) { k = keys[i]; out[k] = clone(v[k]); }
          return out;
        }
        if (seen) seen.set(v, out);
        return out;
      }
      return clone(value);
    };
  }

  function atImpl(n) {
    n = Math.trunc(n) || 0;
    if (n < 0) n += this.length;
    if (n < 0 || n >= this.length) return undefined;
    return this[n];
  }
  if (typeof Array.prototype.at !== "function") {
    try { Object.defineProperty(Array.prototype, "at", { value: atImpl, writable: true, configurable: true }); } catch (e) {}
  }
  if (typeof String.prototype.at !== "function") {
    try {
      Object.defineProperty(String.prototype, "at", {
        value: function (n) { n = Math.trunc(n) || 0; if (n < 0) n += this.length; if (n < 0 || n >= this.length) return undefined; return this.charAt(n); },
        writable: true, configurable: true
      });
    } catch (e) {}
  }
  if (typeof Object.hasOwn !== "function") {
    try { Object.defineProperty(Object, "hasOwn", { value: function (o, k) { return Object.prototype.hasOwnProperty.call(Object(o), k); }, writable: true, configurable: true }); } catch (e) {}
  }
  if (typeof Array.prototype.findLast !== "function") {
    try {
      Object.defineProperty(Array.prototype, "findLast", {
        value: function (fn, thisArg) { for (var i = this.length - 1; i >= 0; i--) if (fn.call(thisArg, this[i], i, this)) return this[i]; return undefined; },
        writable: true, configurable: true
      });
    } catch (e) {}
  }
  if (typeof Array.prototype.findLastIndex !== "function") {
    try {
      Object.defineProperty(Array.prototype, "findLastIndex", {
        value: function (fn, thisArg) { for (var i = this.length - 1; i >= 0; i--) if (fn.call(thisArg, this[i], i, this)) return i; return -1; },
        writable: true, configurable: true
      });
    } catch (e) {}
  }
  if (typeof String.prototype.replaceAll !== "function") {
    try {
      Object.defineProperty(String.prototype, "replaceAll", {
        value: function (search, repl) {
          if (search instanceof RegExp) {
            if (!search.global) throw new TypeError("replaceAll must be called with a global RegExp");
            return this.replace(search, repl);
          }
          var s = String(this), needle = String(search);
          if (needle === "") return s.replace(/(?:)/g, repl);
          return s.split(needle).join(typeof repl === "function" ? repl(needle) : String(repl));
        },
        writable: true, configurable: true
      });
    } catch (e) {}
  }
  if (typeof Promise !== "undefined" && typeof Promise.any !== "function") {
    Promise.any = function (iterable) {
      return new Promise(function (resolve, reject) {
        var items = Array.from(iterable || []);
        var errors = new Array(items.length), remaining = items.length;
        if (!remaining) { var e = new Error("All promises were rejected"); e.name = "AggregateError"; reject(e); return; }
        items.forEach(function (p, i) {
          Promise.resolve(p).then(resolve, function (err) {
            errors[i] = err;
            if (--remaining === 0) { var ae = new Error("All promises were rejected"); ae.name = "AggregateError"; ae.errors = errors; reject(ae); }
          });
        });
      });
    };
  }
  if (typeof g.queueMicrotask !== "function") {
    g.queueMicrotask = function (fn) { Promise.resolve().then(fn); };
  }
  if (g.crypto && typeof g.crypto.randomUUID !== "function") {
    try {
      Object.defineProperty(g.crypto, "randomUUID", {
        value: function () {
          var b = new Uint8Array(16);
          if (g.crypto && typeof g.crypto.getRandomValues === "function") g.crypto.getRandomValues(b);
          else for (var i = 0; i < 16; i++) b[i] = Math.floor(Math.random() * 256);
          b[6] = (b[6] & 0x0f) | 0x40; b[8] = (b[8] & 0x3f) | 0x80;
          var h = Array.prototype.map.call(b, function (x) { return (x + 0x100).toString(16).slice(1); }).join("");
          return h.slice(0, 8) + "-" + h.slice(8, 12) + "-" + h.slice(12, 16) + "-" + h.slice(16, 20) + "-" + h.slice(20);
        },
        configurable: true, writable: true
      });
    } catch (e) {}
  }
})();
