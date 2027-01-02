
      // [RECRIADO] The picked UI language (src/lobby/ui/language.ts, key pbweb.language) before anything paints: the static
      // tips below and the CSS captions follow html[lang]
      (function () {
        var l = null;
        try { l = localStorage.getItem("pbweb.language"); } catch (e) { /* no storage */ }
        if (l !== "th" && l !== "en" && l !== "id") l = /^(id|in)\b/i.test(navigator.language || "") ? "id" : "th";
        document.documentElement.lang = l;
        // [RECRIADO] First-paint status and a retry path do not depend on the application module graph.
        var bootTimer = setTimeout(function () {
          var cover = document.getElementById("pb-page-return");
          if (cover && document.documentElement.classList.contains("pb-booting")) cover.setAttribute("data-boot-slow", "true");
        }, 30000);
        window.addEventListener("pb:bootstrap-ready", function () { clearTimeout(bootTimer); }, { once: true });
        document.addEventListener("click", function (event) {
          // A stalled module also delays DOMContentLoaded. Delegate now so the retry button still works.
          if (event.target && event.target.closest && event.target.closest("#pb-boot-retry")) location.reload();
        });
        // [RECRIADO] Continue the match's curtain before modules, account UI or room assets can paint.
        // Peek only; pageEntry owns consuming and validating the one-use transfer.
        try {
          var transfer = JSON.parse(sessionStorage.getItem("pbweb.pageTransfer.v1") || "null");
          var reload = JSON.parse(sessionStorage.getItem("pb.reloadRejoin.v1") || "null");
          var age = reload && Date.now() - reload.at;
          if ((transfer && (transfer.destination === "match" || transfer.destination === "room" || transfer.destination === "lobby")) ||
              (reload && typeof reload.at === "number" && age >= 0 && age < 120000))
            document.documentElement.classList.add("pb-page-returning");
        } catch (e) { /* pageEntry handles invalid transfers */ }
        ["keydown", "keyup"].forEach(function (type) {
          document.addEventListener(type, function (event) {
            var cover = document.getElementById("pb-page-return");
            if (document.documentElement.classList.contains("pb-page-returning") && !(cover && cover.hasAttribute("data-failed"))) {
              event.preventDefault(); event.stopImmediatePropagation();
            }
          }, true);
        });
      })();
    