package com.example.safety

/**
 * Permanent CSS and JavaScript injectors enforced on every page start, progress tick,
 * and page finish, with a loop-free debounced MutationObserver so websites never freeze.
 */
object MediaBlockerScripts {

    private const val BLOCKED_CSS =
        "video, audio, object, embed, " +
            "iframe[src*=\"youtube\"], iframe[src*=\"youtu.be\"], iframe[src*=\"vimeo\"], " +
            "iframe[src*=\"tiktok\"], iframe[src*=\"instagram\"], iframe[src*=\"dailymotion\"], " +
            "iframe[src*=\"twitch\"], iframe[src*=\"consent.google.com\"], " +
            ".video-player, .ytd-thumbnail { " +
            "display: none !important; visibility: hidden !important; " +
            "width: 0 !important; height: 0 !important; " +
            "max-width: 0 !important; max-height: 0 !important; " +
            "opacity: 0 !important; pointer-events: none !important; overflow: hidden !important; } " +
            "@font-face { font-family: \"SafaLocalNastaliq\"; " +
            "src: local(\"Noto Nastaliq Urdu\"), local(\"Jameel Noori Nastaleeq\"); " +
            "font-weight: 400 700; font-display: swap; " +
            "unicode-range: U+0600-06FF, U+0750-077F, U+08A0-08FF, U+FB50-FDFF, U+FE70-FEFF, U+200C-200F; } " +
            "body, p, h1, h2, h3, h4, h5, h6, li, blockquote, article, td, th, label, textarea, input { " +
            "font-family: \"SafaNastaliqUrdu\", \"SafaLocalNastaliq\", \"Noto Nastaliq Urdu\", \"Jameel Noori Nastaleeq\", Roboto, -apple-system, Arial, sans-serif; } " +
            "[lang=\"ur\"]:not(i):not(svg):not([class*=\"icon\"]):not([class*=\"glyph\"]), " +
            "[lang^=\"ur-\"]:not(i):not(svg):not([class*=\"icon\"]):not([class*=\"glyph\"]), " +
            "[lang=\"ar\"]:not(i):not(svg):not([class*=\"icon\"]):not([class*=\"glyph\"]), " +
            "[dir=\"rtl\"]:not(i):not(svg):not([class*=\"icon\"]):not([class*=\"glyph\"]), " +
            "[dir=\"auto\"]:not(i):not(svg):not([class*=\"icon\"]):not([class*=\"glyph\"]), " +
            ".safa-urdu-text, " +
            ".safa-urdu-text *:not(i):not(svg):not([class*=\"icon\"]):not([class*=\"glyph\"]):not(.fa):not(.material-icons) { " +
            "font-family: \"SafaNastaliqUrdu\", \"SafaLocalNastaliq\", \"Noto Nastaliq Urdu\", \"Jameel Noori Nastaleeq\", Roboto, -apple-system, Arial, sans-serif !important; } " +
            "[lang=\"ur\"], [lang^=\"ur-\"], [dir=\"rtl\"], .safa-urdu-text { " +
            "line-height: 2.05 !important; }"

    /**
     * Injects permanent video/audio hiding stylesheet, blocks media playback,
     * blocks large unscreened inline data:image/ URIs (which bypass shouldInterceptRequest),
     * hides SVGs containing embedded raster photos, hides visual search tabs, and hides
     * cookie/consent overlays safely WITHOUT breaking SPA infinite scroll (Facebook, etc.)
     * or forcing synchronous layout reflows.
     */
    val INJECT_MEDIA_BLOCKER_JS: String = """
        (function() {
          try {
            var STYLE_ID = 'safa-permanent-media-block-style';
            var CSS = ${jsStringLiteral(BLOCKED_CSS)};

            function ensureStyle() {
              if (!document.getElementById(STYLE_ID)) {
                var style = document.createElement('style');
                style.id = STYLE_ID;
                style.type = 'text/css';
                style.appendChild(document.createTextNode(CSS));
                (document.head || document.documentElement).appendChild(style);
              }
            }

            function stripMediaElement(el) {
              if (!el || !el.tagName) return;
              var tag = el.tagName.toLowerCase();
              if (tag === 'video' || tag === 'audio') {
                try {
                  if (typeof el.pause === 'function') el.pause();
                  if (el.hasAttribute('autoplay')) el.removeAttribute('autoplay');
                  if (el.hasAttribute('src')) el.removeAttribute('src');
                  if (el.hasAttribute('srcset')) el.removeAttribute('srcset');
                  if (el.hasAttribute('poster')) el.removeAttribute('poster');
                  if (el.hasAttribute('data-src')) el.removeAttribute('data-src');
                  if (el.style.display !== 'none') el.style.setProperty('display', 'none', 'important');
                  if (el.style.visibility !== 'hidden') el.style.setProperty('visibility', 'hidden', 'important');
                  if (el.style.width !== '0px' && el.style.width !== '0') el.style.setProperty('width', '0', 'important');
                  if (el.style.height !== '0px' && el.style.height !== '0') el.style.setProperty('height', '0', 'important');
                  if (el.style.opacity !== '0') el.style.setProperty('opacity', '0', 'important');
                } catch (e) {}
              } else if (tag === 'img') {
                try {
                  var imgSrc = (el.getAttribute('src') || '').trim();
                  var lowerSrc = imgSrc.toLowerCase();
                  var isSafeSvg = lowerSrc.indexOf('data:image/svg+xml') === 0 &&
                                  lowerSrc.length <= 16384 &&
                                  lowerSrc.indexOf('<image') === -1 &&
                                  lowerSrc.indexOf('%3cimage') === -1 &&
                                  lowerSrc.indexOf('data:image/', 18) === -1;
                  // Inline base64 raster photos bypass shouldInterceptRequest, so block large non-SVG data:image/ URIs
                  if (lowerSrc.indexOf('data:image/') === 0 && imgSrc.length > 512 && !isSafeSvg) {
                    el.removeAttribute('src');
                    el.style.setProperty('display', 'none', 'important');
                  }
                } catch (e) {}
              } else if (tag === 'source') {
                try {
                  var sType = (el.getAttribute('type') || '').toLowerCase();
                  var sSrc = (el.getAttribute('src') || '').toLowerCase();
                  if (sType.indexOf('video') !== -1 || sType.indexOf('audio') !== -1 ||
                      sSrc.indexOf('.mp4') !== -1 || sSrc.indexOf('.webm') !== -1 ||
                      sSrc.indexOf('.m3u8') !== -1 || sSrc.indexOf('.mov') !== -1) {
                    if (el.hasAttribute('src')) el.removeAttribute('src');
                    if (el.style.display !== 'none') el.style.setProperty('display', 'none', 'important');
                  }
                } catch (e) {}
              } else if (tag === 'svg') {
                try {
                  // Allow vector UI icons, hide SVGs embedding raster photos
                  if (el.querySelector && el.querySelector('image')) {
                    if (el.style.display !== 'none') el.style.setProperty('display', 'none', 'important');
                    if (el.style.visibility !== 'hidden') el.style.setProperty('visibility', 'hidden', 'important');
                  }
                } catch (e) {}
              } else if (tag === 'object' || tag === 'embed') {
                try {
                  if (el.style.display !== 'none') el.style.setProperty('display', 'none', 'important');
                  if (el.style.visibility !== 'hidden') el.style.setProperty('visibility', 'hidden', 'important');
                } catch (e) {}
              } else if (tag === 'iframe') {
                try {
                  var src = (el.getAttribute('src') || '').toLowerCase();
                  if (src.indexOf('youtube') !== -1 || src.indexOf('youtu.be') !== -1 ||
                      src.indexOf('vimeo') !== -1 || src.indexOf('tiktok') !== -1 ||
                      src.indexOf('instagram') !== -1 || src.indexOf('dailymotion') !== -1 ||
                      src.indexOf('twitch') !== -1 || src.indexOf('snapchat') !== -1 ||
                      src.indexOf('consent.google.com') !== -1) {
                    el.removeAttribute('src');
                    el.style.setProperty('display', 'none', 'important');
                    el.style.setProperty('visibility', 'hidden', 'important');
                  }
                } catch (e) {}
              }

              // Block large inline CSS background-image raster data URIs while keeping pure-vector SVG UI icons
              try {
                if (el.style && el.style.backgroundImage) {
                  var bg = el.style.backgroundImage.toLowerCase();
                  var isSafeBgSvg = bg.indexOf('data:image/svg+xml') !== -1 &&
                                    bg.length <= 16384 &&
                                    bg.indexOf('<image') === -1 &&
                                    bg.indexOf('%3cimage') === -1 &&
                                    bg.indexOf('data:image/png') === -1 &&
                                    bg.indexOf('data:image/jpeg') === -1 &&
                                    bg.indexOf('data:image/webp') === -1;
                  if (bg.indexOf('data:image/') !== -1 && bg.length > 512 && !isSafeBgSvg) {
                    el.style.setProperty('background-image', 'none', 'important');
                  }
                }
              } catch (e) {}
            }

            var MEDIA_SELECTOR = 'img, video, source, audio, svg, object, embed, iframe, [style*="data:image/"]';

            var URDU_SCRIPT_RE = /[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF\uFB50-\uFDFF\uFE70-\uFEFF]/;

            function tagUrduElements(root) {
              try {
                if (!root || !document.createTreeWalker || !window.NodeFilter) return;
                var start = (root === document.documentElement && document.body) ? document.body : root;
                if (start.nodeType === 1) {
                  var rootTag = (start.tagName || '').toUpperCase();
                  if (rootTag === 'SCRIPT' || rootTag === 'STYLE' || rootTag === 'NOSCRIPT' || rootTag === 'SVG') return;
                }
                var walker = document.createTreeWalker(
                  start,
                  NodeFilter.SHOW_TEXT,
                  {
                    acceptNode: function(n) {
                      var p = n.parentElement;
                      if (!p || !p.tagName) return NodeFilter.FILTER_REJECT;
                      var t = p.tagName.toUpperCase();
                      if (t === 'SCRIPT' || t === 'STYLE' || t === 'NOSCRIPT' || t === 'TITLE' || t === 'OPTION' || t === 'SVG') {
                        return NodeFilter.FILTER_REJECT;
                      }
                      var v = n.nodeValue;
                      if (!v || v.length === 0) return NodeFilter.FILTER_SKIP;
                      return URDU_SCRIPT_RE.test(v) ? NodeFilter.FILTER_ACCEPT : NodeFilter.FILTER_SKIP;
                    }
                  },
                  false
                );
                var node;
                var tagged = 0;
                while ((node = walker.nextNode()) && tagged < 4000) {
                  var parent = node.parentElement;
                  if (parent && parent.classList && !parent.classList.contains('safa-urdu-text')) {
                    parent.classList.add('safa-urdu-text');
                    tagged++;
                  }
                }
              } catch (e) {}
            }

            function cleanSubtree(root) {
              if (!root || root.nodeType !== 1) return;
              if (root.matches && root.matches(MEDIA_SELECTOR)) {
                stripMediaElement(root);
              }
              if (root.querySelectorAll) {
                var nodes = root.querySelectorAll(MEDIA_SELECTOR);
                for (var i = 0; i < nodes.length; i++) {
                  stripMediaElement(nodes[i]);
                }
              }
              tagUrduElements(root);
            }

            var HIDE_TAB_LABELS = [
              'images', 'image', 'videos', 'video', 'short videos', 'shopping',
              'تصاویر', 'ویڈیوز', 'مختصر ویڈیوز', 'شاپنگ'
            ];

            function hideSearchMediaTabs() {
              try {
                var host = (window.location.hostname || '').toLowerCase();
                var isSearch = host.indexOf('google.') !== -1 ||
                               host.indexOf('duckduckgo.') !== -1 ||
                               host.indexOf('bing.') !== -1 ||
                               host.indexOf('yahoo.') !== -1 ||
                               host.indexOf('brave.') !== -1;
                if (!isSearch) return;

                var links = document.querySelectorAll('a, [role="tab"], [role="listitem"], li');
                for (var i = 0; i < links.length; i++) {
                  var node = links[i];
                  if (node.style && node.style.display === 'none') continue;
                  var href = ((node.getAttribute && node.getAttribute('href')) || '').toLowerCase();
                  var text = (node.textContent || '').trim().toLowerCase();
                  var matchesUrl = href.indexOf('tbm=isch') !== -1 ||
                                   href.indexOf('udm=2') !== -1 ||
                                   href.indexOf('tbm=vid') !== -1 ||
                                   href.indexOf('udm=7') !== -1 ||
                                   href.indexOf('tbm=shop') !== -1 ||
                                   href.indexOf('udm=28') !== -1 ||
                                   href.indexOf('ia=images') !== -1 ||
                                   href.indexOf('ia=videos') !== -1 ||
                                   href.indexOf('iax=images') !== -1 ||
                                   href.indexOf('iax=videos') !== -1 ||
                                   href.indexOf('/images/search') !== -1 ||
                                   href.indexOf('/videos/search') !== -1;
                  var matchesText = text.length > 0 && text.length <= 20 && HIDE_TAB_LABELS.indexOf(text) !== -1;
                  if (matchesUrl || (matchesText && (node.getAttribute('role') === 'tab' || node.tagName.toLowerCase() === 'a'))) {
                    node.style.setProperty('display', 'none', 'important');
                    node.style.setProperty('visibility', 'hidden', 'important');
                  }
                }
              } catch (e) {}
            }

            var POPUP_SELECTORS = [
              'div[aria-modal="true"]',
              'div[role="dialog"]',
              '[class*="consent"]',
              '[id*="consent"]',
              'iframe[src*="consent.google.com"]'
            ];

            var POPUP_KEYWORDS = [
              'akzeptieren', 'cookies', 'consent', 'g.co/privacytools',
              'zustimmen', 'ablehnen', 'accepter', 'aceptar', 'cookie policy'
            ];

            function cleanPopups() {
              try {
                // Skip standalone consent pages and React-heavy Facebook UIs so dialogs/feed scrolling never break
                var host = (window.location.hostname || '').toLowerCase();
                if (host.indexOf('consent.google.com') !== -1 || host.indexOf('facebook.com') !== -1) {
                  return;
                }

                // Use textContent (no synchronous layout reflow, unlike innerText)
                var bodyLen = (document.body && document.body.textContent) ? document.body.textContent.length : 0;
                var hiddenAny = false;
                for (var s = 0; s < POPUP_SELECTORS.length; s++) {
                  var nodes = document.querySelectorAll(POPUP_SELECTORS[s]);
                  for (var i = 0; i < nodes.length; i++) {
                    var el = nodes[i];
                    if (el.getAttribute && el.getAttribute('data-safa-checked') === '1') continue;
                    var tag = (el.tagName || '').toLowerCase();
                    if (tag === 'html' || tag === 'body' || tag === 'main' || tag === 'article') continue;
                    if (el.setAttribute) el.setAttribute('data-safa-checked', '1');
                    if (tag === 'iframe') {
                      el.style.setProperty('display', 'none', 'important');
                      el.style.setProperty('pointer-events', 'none', 'important');
                      hiddenAny = true;
                      continue;
                    }
                    // Never touch login/sign-in forms, verification modals, or any interactive input
                    if (el.querySelector && el.querySelector('form, input, textarea, select, [type="password"], [type="email"], [name="email"], [name="pass"], [name="login"]')) {
                      continue;
                    }
                    var txt = (el.textContent || '').toLowerCase();
                    // Safety guard: never hide a container holding the bulk of the page text
                    if (txt.length === 0 || txt.length > 2600) continue;
                    if (bodyLen > 0 && txt.length > bodyLen * 0.75) continue;

                    var matched = false;
                    for (var k = 0; k < POPUP_KEYWORDS.length; k++) {
                      if (txt.indexOf(POPUP_KEYWORDS[k]) !== -1) {
                        matched = true;
                        break;
                      }
                    }
                    if (matched) {
                      // Hide instead of calling .remove() so SPA frameworks (React/etc.) never throw DOM mismatch errors
                      el.style.setProperty('display', 'none', 'important');
                      el.style.setProperty('visibility', 'hidden', 'important');
                      el.style.setProperty('pointer-events', 'none', 'important');
                      hiddenAny = true;
                    }
                  }
                }
                if (hiddenAny) {
                  // Only clear explicit scroll locks — never force overflow:auto on both html & body
                  if (document.documentElement && document.documentElement.style.overflow === 'hidden') {
                    document.documentElement.style.overflow = '';
                  }
                  if (document.body && document.body.style.overflow === 'hidden') {
                    document.body.style.overflow = '';
                  }
                }
              } catch (e) {}
            }

            function isAuthPage() {
              try {
                var path = (window.location.pathname || '').toLowerCase();
                if (path.indexOf('/login') !== -1 ||
                    path.indexOf('/signin') !== -1 ||
                    path.indexOf('/signup') !== -1 ||
                    path.indexOf('/register') !== -1 ||
                    path.indexOf('/reg') !== -1 ||
                    path.indexOf('/r.php') !== -1 ||
                    path.indexOf('/confirm') !== -1 ||
                    path.indexOf('/verify') !== -1 ||
                    path.indexOf('/checkpoint') !== -1 ||
                    path.indexOf('/two_step') !== -1 ||
                    path.indexOf('/recover') !== -1 ||
                    path.indexOf('/auth') !== -1) {
                  return true;
                }
                return !!document.querySelector('input[type="password"]');
              } catch (e) {
                return false;
              }
            }

            function runFullClean() {
              if (window.__safaCleaning) return;
              window.__safaCleaning = true;
              try {
                ensureStyle();
                if (!isAuthPage() && document.documentElement) {
                  cleanSubtree(document.documentElement);
                } else if (document.body) {
                  tagUrduElements(document.body);
                }
                hideSearchMediaTabs();
                cleanPopups();
              } catch (e) {
              } finally {
                window.__safaCleaning = false;
              }
            }

            function flushPendingNodes() {
              if (window.__safaCleaning) return;
              var queue = window.__safaPendingNodes || [];
              window.__safaPendingNodes = [];
              if (queue.length === 0) return;
              window.__safaCleaning = true;
              try {
                ensureStyle();
                var limit = Math.min(queue.length, 150);
                if (!isAuthPage()) {
                  for (var i = 0; i < limit; i++) {
                    cleanSubtree(queue[i]);
                  }
                } else {
                  for (var j = 0; j < limit; j++) {
                    tagUrduElements(queue[j]);
                  }
                }
                hideSearchMediaTabs();
                cleanPopups();
              } catch (e) {
              } finally {
                window.__safaCleaning = false;
              }
            }

            // Block programmatic video/audio playback permanently
            if (!window.__safaPlayBlocked && window.HTMLMediaElement && HTMLMediaElement.prototype) {
              window.__safaPlayBlocked = true;
              HTMLMediaElement.prototype.play = function() {
                try { this.pause(); } catch (e) {}
                return Promise.reject(new Error('Media playback is permanently disabled in Safa Browser.'));
              };
            }

            // Only run initial full clean once per document lifecycle
            if (!window.__safaInitialCleanDone || document.readyState === 'complete') {
              window.__safaInitialCleanDone = true;
              runFullClean();
            } else {
              ensureStyle();
            }

            // Incremental debounced childList observer: scans ONLY newly added DOM nodes
            // so infinite scroll (e.g. Facebook feed) stays fast and responsive
            if (!window.__safaObserverInstalled && typeof MutationObserver !== 'undefined') {
              window.__safaObserverInstalled = true;
              window.__safaPendingNodes = [];
              window.__safaCleanTimer = null;
              window.__safaObserver = new MutationObserver(function(mutations) {
                if (window.__safaCleaning) return;
                for (var m = 0; m < mutations.length; m++) {
                  var added = mutations[m].addedNodes;
                  if (!added) continue;
                  for (var n = 0; n < added.length; n++) {
                    if (added[n] && added[n].nodeType === 1) {
                      window.__safaPendingNodes.push(added[n]);
                    }
                  }
                }
                if (window.__safaPendingNodes.length > 0 && !window.__safaCleanTimer) {
                  window.__safaCleanTimer = setTimeout(function() {
                    window.__safaCleanTimer = null;
                    flushPendingNodes();
                  }, 320);
                }
              });
              if (document.documentElement) {
                window.__safaObserver.observe(document.documentElement, {
                  childList: true,
                  subtree: true
                });
              }
            }
          } catch (e) {}
        })();
    """.trimIndent()

    /**
     * Safely extracts clean readable text from the current page as a JSON string.
     * Never exposes any native Android bridge object.
     */
    val EXTRACT_READER_TEXT_JS: String = """
        (function() {
          try {
            var root = document.querySelector('article') ||
                       document.querySelector('main') ||
                       document.querySelector('[role="main"]') ||
                       document.querySelector('.mw-parser-output') ||
                       document.body;
            var title = '';
            var h1 = document.querySelector('h1');
            if (h1 && h1.innerText && h1.innerText.trim().length > 0) {
              title = h1.innerText.trim();
            } else {
              title = (document.title || '').trim();
            }
            var dir = (document.documentElement && document.documentElement.getAttribute('dir')) ||
                      (root && root.getAttribute && root.getAttribute('dir')) || '';
            var paragraphs = [];
            var seen = {};
            var blocks = root ? root.querySelectorAll('h1, h2, h3, h4, p, li, blockquote') : [];
            for (var i = 0; i < blocks.length; i++) {
              var el = blocks[i];
              var tag = el.tagName.toLowerCase();
              if (el.closest && (el.closest('nav') || el.closest('header') || el.closest('footer') || el.closest('aside'))) {
                continue;
              }
              var style = window.getComputedStyle ? window.getComputedStyle(el) : null;
              if (style && (style.display === 'none' || style.visibility === 'hidden')) {
                continue;
              }
              var txt = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
              if (txt.length < (tag === 'p' ? 28 : 8)) continue;
              if (txt === title && tag === 'h1') continue;
              if (seen[txt]) continue;
              seen[txt] = true;
              paragraphs.push({ tag: tag, text: txt });
              if (paragraphs.length >= 250) break;
            }
            if (paragraphs.length === 0 && root) {
              var fallback = (root.innerText || '').split(/\n+/).map(function(s) { return s.trim(); }).filter(function(s) { return s.length > 25; });
              for (var j = 0; j < Math.min(fallback.length, 150); j++) {
                paragraphs.push({ tag: 'p', text: fallback[j] });
              }
            }
            return JSON.stringify({
              title: title,
              url: window.location.href || '',
              dir: dir,
              blocks: paragraphs
            });
          } catch (e) {
            return JSON.stringify({ title: '', url: '', dir: '', blocks: [] });
          }
        })();
    """.trimIndent()

    /**
     * Loads the bundled Noto Nastaliq Urdu font directly from memory into document.fonts
     * via FontFace(ArrayBuffer), which bypasses strict Content-Security-Policy (CSP)
     * font-src rules on Facebook, Google, Wikipedia, and news sites.
     */
    fun buildUrduFontFaceLoaderJs(base64Font: String): String = """
        (function() {
          try {
            if (window.__safaUrduFontState === 'loaded' || window.__safaUrduFontState === 'loading') return 'skip';
            if (!document.fonts || typeof window.FontFace !== 'function') {
              return 'retry';
            }
            window.__safaUrduFontState = 'loading';
            var b64 = ${jsStringLiteral(base64Font)};
            var binary = window.atob(b64);
            var len = binary.length;
            var bytes = new Uint8Array(len);
            for (var i = 0; i < len; i++) {
              bytes[i] = binary.charCodeAt(i);
            }
            var range = 'U+0600-06FF, U+0750-077F, U+08A0-08FF, U+FB50-FDFF, U+FE70-FEFF, U+200C-200F';
            var weights = ['400', '700'];
            for (var w = 0; w < weights.length; w++) {
              var face;
              try {
                face = new FontFace('SafaNastaliqUrdu', bytes.buffer, {
                  weight: weights[w],
                  style: 'normal',
                  unicodeRange: range
                });
              } catch (e1) {
                face = new FontFace('SafaNastaliqUrdu', bytes.buffer, {
                  weight: weights[w],
                  style: 'normal'
                });
              }
              document.fonts.add(face);
              if (typeof face.load === 'function') {
                face.load().catch(function() {});
              }
            }
            window.__safaUrduFontState = 'loaded';
            return 'loaded';
          } catch (e) {
            try {
              var sid = 'safa-urdu-data-font-style';
              if (!document.getElementById(sid)) {
                var st = document.createElement('style');
                st.id = sid;
                st.type = 'text/css';
                st.appendChild(document.createTextNode(
                  '@font-face { font-family: "SafaNastaliqUrdu"; src: url("data:font/ttf;base64,${base64Font}") format("truetype"); font-weight: 400; font-display: swap; unicode-range: U+0600-06FF, U+0750-077F, U+08A0-08FF, U+FB50-FDFF, U+FE70-FEFF, U+200C-200F; }'
                ));
                (document.head || document.documentElement).appendChild(st);
              }
              window.__safaUrduFontState = 'loaded';
              return 'fallback';
            } catch (e2) {
              window.__safaUrduFontState = 'error';
              return 'error';
            }
          }
        })();
    """.trimIndent()

    private fun jsStringLiteral(raw: String): String {
        val escaped = raw
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "")
        return "\"$escaped\""
    }
}
