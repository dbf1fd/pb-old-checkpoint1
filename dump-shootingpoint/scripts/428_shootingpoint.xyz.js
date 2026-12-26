
      // [RECRIADO] Zoom guard, before anything else loads: Safari's pinch gestures (gesture* events), two-finger touch moves,
      // desktop dblclick, Ctrl / Cmd + wheel and Ctrl / Cmd + "+" "-" "0". Mobile double-tap uses the CSS above
      // (Safari's zoom gesture need not emit dblclick); TouchControls also cancels native touchend on its pointer controls.
      (function () {
        var stop = function (e) { e.preventDefault(); };
        ["gesturestart", "gesturechange", "gestureend"].forEach(function (n) { document.addEventListener(n, stop, { passive: false }); });
        document.addEventListener("touchmove", function (e) { if (e.touches.length > 1 || (e.scale !== undefined && e.scale !== 1)) e.preventDefault(); }, { passive: false });
        document.addEventListener("dblclick", stop, { passive: false });
        document.addEventListener("wheel", function (e) { if (e.ctrlKey || e.metaKey) e.preventDefault(); }, { passive: false });
        document.addEventListener("keydown", function (e) {
          if ((e.ctrlKey || e.metaKey) && (e.key === "+" || e.key === "-" || e.key === "=" || e.key === "0" || e.code === "NumpadAdd" || e.code === "NumpadSubtract")) e.preventDefault();
        }, { passive: false });
        // landscape lock where the browser allows it (Android Chrome in full screen / installed app); iPhone keeps the #rotate cover
        var lock = function () { try { if (screen.orientation && screen.orientation.lock) screen.orientation.lock("landscape").catch(function () {}); } catch (e) {} };
        lock();
        document.addEventListener("fullscreenchange", lock);
        document.addEventListener("pointerdown", lock, { once: true, capture: true });
        // the cover swallows every touch, so nothing behind it reacts while the phone is upright
        var cover = document.getElementById("rotate");
        ["touchstart", "touchmove", "pointerdown", "click"].forEach(function (n) { cover.addEventListener(n, function (e) { e.preventDefault(); e.stopPropagation(); }, { passive: false }); });
        // iPhone / iPad Safari in the browser (not added to the Home Screen): the address bar keeps part of the screen, so the tip
        var ios = /iPhone|iPad|iPod/.test(navigator.userAgent) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);
        var seen = false; try { seen = localStorage.getItem("pb.iosTip") === "1"; } catch (e) {}
        if (ios && navigator.standalone === false && !seen) {
          var tip = document.getElementById("ios-tip");
          tip.classList.add("on");
          tip.querySelector("button").addEventListener("click", function () { tip.classList.remove("on"); try { localStorage.setItem("pb.iosTip", "1"); } catch (e) {} });
        }
        // Safari keeps a zoom the user forced anyway (accessibility): a late correction of the viewport meta resets it
        var vp = document.querySelector('meta[name="viewport"]');
        if (vp && window.visualViewport) window.visualViewport.addEventListener("resize", function () {
          if (window.visualViewport.scale !== 1) { var c = vp.getAttribute("content"); vp.setAttribute("content", c + ", minimum-scale=1"); vp.setAttribute("content", c); }
        });
      })();
    