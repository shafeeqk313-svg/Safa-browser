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
            "html, body { overflow: auto !important; pointer-events: auto !important; }"

    /**
     * Injects permanent video/audio hiding stylesheet, blocks media playback,
     * blocks large unscreened inline data:image/ URIs (which bypass shouldInterceptRequest),
     * hides SVGs containing embedded raster photos, hides visual search tabs, and removes
     * cookie/consent overlays safely while allowing ML Kit-verified non-human photos to render.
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
                  // Inline base64 photos bypass shouldInterceptRequest, so block large data:image/ URIs
                  if (lowerSrc.indexOf('data:image/') === 0 && imgSrc.length > 512) {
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
                    el.remove();
                  }
                } catch (e) {}
              }

              // Block large inline CSS background-image data URIs that bypass network filtering
              try {
                if (el.style && el.style.backgroundImage) {
                  var bg = el.style.backgroundImage.toLowerCase();
                  if (bg.indexOf('data:image/') !== -1 && bg.length > 512) {
                    el.style.setProperty('background-image', 'none', 'important');
                  }
                }
              } catch (e) {}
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
                  var text = (node.innerText || node.textContent || '').trim().toLowerCase();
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
                // Never wipe main page content on standalone consent endpoints
                var host = (window.location.hostname || '').toLowerCase();
                if (host.indexOf('consent.google.com') !== -1) return;

                var bodyLen = (document.body && document.body.innerText) ? document.body.innerText.length : 0;
                var removedAny = false;
                for (var s = 0; s < POPUP_SELECTORS.length; s++) {
                  var nodes = document.querySelectorAll(POPUP_SELECTORS[s]);
                  for (var i = 0; i < nodes.length; i++) {
                    var el = nodes[i];
                    var tag = (el.tagName || '').toLowerCase();
                    if (tag === 'html' || tag === 'body' || tag === 'main' || tag === 'article') continue;
                    if (tag === 'iframe') {
                      el.remove();
                      removedAny = true;
                      continue;
                    }
                    // Never delete login/sign-in forms, verification modals, or any interactive input
                    if (el.querySelector && el.querySelector('form, input, textarea, select, [type="password"], [type="email"], [name="email"], [name="pass"], [name="login"]')) {
                      continue;
                    }
                    var txt = (el.innerText || el.textContent || '').toLowerCase();
                    // Safety guard: never remove a container that holds the bulk of the page text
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
                      el.remove();
                      removedAny = true;
                    }
                  }
                }
                if (removedAny) {
                  if (document.documentElement) {
                    document.documentElement.style.setProperty('overflow', 'auto', 'important');
                    document.documentElement.style.setProperty('pointer-events', 'auto', 'important');
                  }
                  if (document.body) {
                    document.body.style.setProperty('overflow', 'auto', 'important');
                    document.body.style.setProperty('pointer-events', 'auto', 'important');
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
                if (window.__safaObserver) window.__safaObserver.disconnect();
                ensureStyle();
                // Always hide media permanently via CSS; skip destructive attribute stripping
                // during active password/auth flows so login scripts & bot checks do not fail
                if (!isAuthPage()) {
                  var nodes = document.querySelectorAll('img, video, source, audio, svg, object, embed, iframe, [style*="data:image/"]');
                  for (var i = 0; i < nodes.length; i++) {
                    stripMediaElement(nodes[i]);
                  }
                }
                hideSearchMediaTabs();
                cleanPopups();
              } catch (e) {
              } finally {
                if (window.__safaObserver && document.documentElement) {
                  try {
                    window.__safaObserver.observe(document.documentElement, {
                      childList: true,
                      subtree: true
                    });
                  } catch (e) {}
                }
                window.__safaCleaning = false;
              }
            }

            // Block programmatic video/audio playback
            if (!window.__safaPlayBlocked && window.HTMLMediaElement && HTMLMediaElement.prototype) {
              window.__safaPlayBlocked = true;
              HTMLMediaElement.prototype.play = function() {
                try { this.pause(); } catch (e) {}
                return Promise.reject(new Error('Media playback is permanently disabled in Safa Browser.'));
              };
            }

            runFullClean();

            // Single debounced childList observer — disconnects during cleanup to prevent infinite loops
            if (!window.__safaObserverInstalled && typeof MutationObserver !== 'undefined') {
              window.__safaObserverInstalled = true;
              window.__safaCleanTimer = null;
              window.__safaObserver = new MutationObserver(function() {
                if (window.__safaCleanTimer) return;
                window.__safaCleanTimer = setTimeout(function() {
                  window.__safaCleanTimer = null;
                  runFullClean();
                }, 180);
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

    private fun jsStringLiteral(raw: String): String {
        val escaped = raw
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "")
        return "\"$escaped\""
    }
}
