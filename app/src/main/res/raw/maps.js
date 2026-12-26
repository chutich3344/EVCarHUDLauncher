// Nút "Bắt đầu" của trang Maps: báo cho EVLauncher để mở app Google Maps, vì trang tự gọi app thì hay bị chặn.
(function () {
  if (window.__evm) return;
  window.__evm = true;
  function start(e) {
    for (var n = e.target, i = 0; n && n.getAttribute && i < 7; n = n.parentElement, i++) {
      var button = n.tagName === 'BUTTON' || n.tagName === 'A' || n.getAttribute('role') === 'button';
      if (!button) continue;
      var words = [n.innerText, n.getAttribute('aria-label')];
      for (var k = 0; k < 2; k++) if (/^(bắt đầu|start)( chỉ đường| dẫn đường| navigation)?$/.test((words[k] || '').normalize('NFC').replace(/[^\p{L} ]/gu, ' ').replace(/\s+/g, ' ').trim().toLowerCase())) return true;
      return false;
    }
    return false;
  }
  document.addEventListener('click', function (e) {
    if (!e.isTrusted || !start(e)) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    location.href = 'evlstart:go';
  }, true);
})();
