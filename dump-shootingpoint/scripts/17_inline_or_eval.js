(function() {
          if (window.content_cosmetic == undefined) {
            window.content_cosmetic = {};
          }
          {
        const CC = window.content_cosmetic
        if (CC.hide1pContent === undefined)
          CC.hide1pContent = false;
        if (CC.generichide === undefined)
          CC.generichide = false;
        if (CC.firstSelectorsPollingDelayMs === undefined)
          CC.firstSelectorsPollingDelayMs = 1000;
        if (CC.switchToSelectorsPollingThreshold === undefined)
          CC.switchToSelectorsPollingThreshold = 1000;
        if (CC.fetchNewClassIdRulesThrottlingMs === undefined)
          CC.fetchNewClassIdRulesThrottlingMs = 100;
       }
        })();