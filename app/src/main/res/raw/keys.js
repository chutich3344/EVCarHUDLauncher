// Nút vô lăng cho ô YouTube. Thử lần lượt từ cách chuẩn nhất, vì trang YouTube hay đổi.
(function () {
  if (window.__evl) return;
  var saved = {};
  var real = navigator.mediaSession;
  function keep(a, f) { saved[a] = f; }
  if (real) {
    var old = real.setActionHandler.bind(real);
    real.setActionHandler = function (a, f) { keep(a, f); try { old(a, f); } catch (e) { } };
  } else {
    // WebView không có Media Session: dựng cái giả để trang giao cho mình hàm chuyển bài.
    try { Object.defineProperty(navigator, 'mediaSession', { configurable: true, value: { metadata: null, playbackState: 'none', setActionHandler: keep, setPositionState: function () { } } }); } catch (e) { }
    if (!window.MediaMetadata) window.MediaMetadata = function (o) { Object.assign(this, o); };
  }
  function on(v) { return v && !v.paused && !v.ended && (v.currentSrc || v.src); }
  // Trang có thể có vài video (xem trước, quảng cáo): lấy cái đang phát, đang có tiếng thì càng tốt.
  function video() { var all = document.querySelectorAll('video'), any = null; for (var k = 0; k < all.length; k++) if (on(all[k])) { if (!all[k].muted) return all[k]; any = any || all[k]; } if (any) return any; for (var i = 0; i < all.length; i++) if (all[i].currentSrc || all[i].src) return all[i]; return all[0] || null; }
  function id(u) { var m = /[?&]v=([^&#]+)/.exec(u) || /\/shorts\/([^/?#]+)/.exec(u); return m ? m[1] : ''; }
  function mark() { var v = video(); return id(location.href) + '|' + (v ? v.currentSrc : ''); }
  function press(list) {
    for (var i = 0; i < list.length; i++) {
      var b = document.querySelector(list[i]);
      if (b && !b.disabled && b.getAttribute('aria-disabled') !== 'true') { b.click(); return true; }
    }
    return false;
  }
  function related() {
    var now = id(location.href), all = document.querySelectorAll('a[href*="/watch?v="]');
    if (!now) return false;
    for (var i = 0; i < all.length; i++) if (id(all[i].href) && id(all[i].href) !== now) { all[i].click(); return true; }
    return false;
  }
  function player() { return document.querySelector('#movie_player'); }
  function call(name) { var p = player(); if (p && typeof p[name] === 'function') { p[name](); return true; } return false; }
  var turn = 0;
  function chain(steps) {
    var mine = ++turn, was = mark();
    (function go(i) {
      if (mine !== turn || mark() !== was) return;
      while (i < steps.length) { var ok = false; try { ok = steps[i](); } catch (e) { } i++; if (ok) { setTimeout(function () { go(i); }, 1500); return; } }
    })(0);
  }
  function handler(a) { return function () { if (typeof saved[a] !== 'function') return false; saved[a]({ action: a }); return true; }; }
  // Hết bài mà trang không tự sang bài thì bấm giúp. Quảng cáo hết thì không tính.
  document.addEventListener('ended', function (e) {
    var v = e.target, was = mark();
    if (!window.__evl.auto || !v || v !== video() || !id(location.href) || document.querySelector('.ad-showing')) return;
    setTimeout(function () {
      if (!window.__evl.auto || mark() !== was || !v.ended) return;
      window.__evl.key('next');
      setTimeout(function () { var n = video(); if (n && n.paused && !n.ended && mark() !== was) window.__evl.key('play'); }, 4000);
    }, 2500);
  }, true);
  // App khác che màn: WebView tự dừng video. Tài khoản Premium được phát nền nên phát tiếp, không Premium thì thôi.
  var behind = 0;
  function premium() { return /YOUTUBE_PREMIUM_LOGO/.test(document.documentElement.innerHTML); }
  window.__evl = {
    auto: true,
    away: function (yes) {
      var mine = ++behind, v = video();
      if (!yes || !on(v) || !premium()) return;
      [300, 1200, 3000].forEach(function (t) { setTimeout(function () {
        if (mine === behind && v.paused && !v.ended) { var r = v.play(); if (r && r.catch) r.catch(function () { }); }
      }, t); });
    },
    key: function (k) {
      behind++;
      var v = video();
      if (k === 'next') chain([handler('nexttrack'), function () { return press(['.ytp-next-button', 'button[aria-label^="Next"]', 'button[aria-label*="tiếp theo"]', 'button[aria-label^="Tiếp"]']); }, function () { return call('nextVideo'); }, related]);
      else if (k === 'prev') {
        if (v && v.currentTime > 5) { v.currentTime = 0; return; }
        chain([handler('previoustrack'), function () { return press(['.ytp-prev-button', 'button[aria-label^="Previous"]', 'button[aria-label*="trước"]']); }, function () { if (!id(location.href) || history.length < 2) return false; history.back(); return true; }]);
      } else if (v) {
        if (k === 'play' || k === 'toggle' && v.paused) {
          var r = v.play(); if (r && r.catch) r.catch(function () { });
          setTimeout(function () { if (v.paused) try { call('playVideo'); } catch (e) { } }, 400);
        } else {
          var stop = function () { var all = document.querySelectorAll('video'); for (var i = 0; i < all.length; i++) if (!all[i].paused) all[i].pause(); };
          stop();
          setTimeout(function () { if (on(video())) { try { call('pauseVideo'); } catch (e) { } stop(); } }, 400);
        }
      }
    },
    state: function () { var v = video(); return !v || !v.currentSrc && !v.src ? 0 : v.paused ? 1 : 2; }
  };
})();
