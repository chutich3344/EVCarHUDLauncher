// Bấm giúp nút vị trí của trang Maps.
(function () {
  var all = document.querySelectorAll('button,[role=button]');
  for (var i = 0; i < all.length; i++) {
    var s = ((all[i].getAttribute('aria-label') || '') + '').normalize('NFC').toLowerCase();
    if (/vị trí (hiện tại )?của (bạn|tôi)|(your|my) location/.test(s)) { all[i].click(); return 1; }
  }
  return 0;
})();
