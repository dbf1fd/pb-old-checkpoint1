(function() {
          let nextIndex =
              window.content_cosmetic.cosmeticStyleSheet.rules.length;
          const selectors = ["#app a[href^=\"https://s.smartfloralab.com/\"]","#app a[href^=\"https://t.nettrck.store/\"]"];
          selectors.forEach(selector => {
            if ((typeof selector === 'string') &&
                (window.content_cosmetic.hide1pContent ||
                !window.content_cosmetic.allSelectorsToRules.has(selector))) {
              let rule = selector + '{display:none !important;}';
              try {
                window.content_cosmetic.cosmeticStyleSheet.insertRule(
                  `${rule}`, nextIndex);
                if (!window.content_cosmetic.hide1pContent) {
                  window.content_cosmetic.allSelectorsToRules.set(
                    selector, nextIndex);
                  window.content_cosmetic.firstRunQueue.add(selector);
                }
                nextIndex++;
              } catch (e) {
                console.warn('Brave Shields ignored an invalid CSS injection: ' + rule)
              }
            }
          });
          if (!document.adoptedStyleSheets.includes(
              window.content_cosmetic.cosmeticStyleSheet)) {
            document.adoptedStyleSheets =
              [window.content_cosmetic.cosmeticStyleSheet,
                ...document.adoptedStyleSheets];
          };
        })();