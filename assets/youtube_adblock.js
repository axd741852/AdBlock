(function () {
  if (window.__dshAdblockInstalled) return;
  window.__dshAdblockInstalled = true;

  function stripAds(obj) {
    try {
      if (!obj || typeof obj !== 'object') return obj;
      delete obj.adPlacements;
      delete obj.adSlots;
      delete obj.playerAds;
      delete obj.adBreakHeartbeatParams;
      if (obj.playerResponse) stripAds(obj.playerResponse);
      if (obj.contents && obj.contents.twoColumnWatchNextResults) {
        try {
          var r = obj.contents.twoColumnWatchNextResults;
          if (r.results && r.results.results && r.results.results.contents) {
            var c = r.results.results.contents;
            for (var i = c.length - 1; i >= 0; i--) {
              var t = c[i] && c[i].adSlotRenderer ? c[i] : (c[i] && c[i].promotedSparklesWebRenderer ? c[i] : null);
              if (t) c.splice(i, 1);
            }
          }
        } catch (e) {}
      }
    } catch (e) {}
    return obj;
  }
  window.__dshStripAds = stripAds;

  // 攔截 fetch 的 /youtubei/v1/player 回應，移除廣告欄位
  try {
    var origFetch = window.fetch;
    if (origFetch) {
      window.fetch = function () {
        var args = arguments;
        var url = '';
        try {
          url = typeof args[0] === 'string' ? args[0] : (args[0] && args[0].url) || '';
        } catch (e) {}
        var p = origFetch.apply(this, args);
        if (url.indexOf('/youtubei/v1/player') >= 0) {
          p = p.then(function (res) {
            try {
              return res.clone().json().then(function (j) {
                stripAds(j);
                return new Response(JSON.stringify(j), {
                  status: res.status,
                  statusText: res.statusText,
                  headers: res.headers
                });
              });
            } catch (e) {
              return res;
            }
          });
        }
        return p;
      };
    }
  } catch (e) {}

  // 初始的 ytInitialPlayerResponse 可能在頁面內嵌腳本中設定，輪詢處理
  (function () {
    var tries = 0;
    var t = setInterval(function () {
      tries++;
      try {
        if (window.ytInitialPlayerResponse) stripAds(window.ytInitialPlayerResponse);
      } catch (e) {}
      if (tries > 100) clearInterval(t);
    }, 100);
  })();

  function injectCss() {
    try {
      if (document.getElementById('dsh-adblock-css')) return;
      var css = document.createElement('style');
      css.id = 'dsh-adblock-css';
      css.textContent = [
        '.video-ads', '.ytp-ad-module', '.ytp-ad-overlay-container', '#player-ads',
        'ytd-ad-slot-renderer', 'ytd-promoted-sparkles-web-renderer', 'ytd-display-ad-renderer',
        'ytd-companion-slot-renderer', 'ytd-in-feed-ad-layout-renderer', 'ytd-banner-promo-renderer',
        'ytd-statement-banner-renderer', 'ytd-merch-shelf-renderer', '#masthead-ad',
        'ytd-enforcement-message-view-model', 'ytm-promoted-video-renderer',
        'ytm-companion-slot-renderer', 'ytm-promoted-sparkles-web-renderer'
      ].join(',') + '{ display: none !important; visibility: hidden !important; }';
      (document.head || document.documentElement).appendChild(css);
    } catch (e) {}
  }

  function hideAdParents() {
    try {
      var slots = document.querySelectorAll('ytd-ad-slot-renderer, ytd-in-feed-ad-layout-renderer');
      for (var i = 0; i < slots.length; i++) {
        var s = slots[i];
        var p = s.closest('ytd-rich-item-renderer, ytd-reel-item-renderer, ytd-rich-section-renderer');
        if (p) p.style.display = 'none';
      }
    } catch (e) {}
  }

  function skipAds() {
    try {
      var v = document.querySelector('video');
      var adShowing = document.querySelector('.ad-showing');
      if (v && adShowing) {
        try { v.muted = true; } catch (e) {}
        try {
          if (isFinite(v.duration) && v.duration > 0) v.currentTime = v.duration;
        } catch (e) {}
      }
      var btn = document.querySelector('.ytp-ad-skip-button, .ytp-skip-button, .ytp-ad-skip-button-modern');
      if (btn) {
        try { btn.click(); } catch (e) {}
      }
      // 關閉「偵測到廣告攔截器」對話框
      var dialogs = document.querySelectorAll('ytd-enforcement-message-view-model, tp-yt-paper-dialog');
      for (var i = 0; i < dialogs.length; i++) {
        var d = dialogs[i];
        var txt = d.textContent || '';
        if (txt.indexOf('廣告') >= 0 || txt.indexOf('ad blocker') >= 0 || txt.indexOf('Ad blocker') >= 0) {
          try { d.style.display = 'none'; } catch (e) {}
        }
      }
    } catch (e) {}
  }

  injectCss();
  hideAdParents();
  skipAds();
  setInterval(function () { injectCss(); hideAdParents(); skipAds(); }, 300);
  document.addEventListener('yt-navigate-finish', function () { injectCss(); hideAdParents(); skipAds(); });
})();
