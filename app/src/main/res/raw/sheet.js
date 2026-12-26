// Bảng ở đáy trang Maps chiếm mấy phần chiều cao. Chỉ đo, không sửa gì trong trang.
(function () {
  var w = innerWidth, h = innerHeight, high = 0;
  [.5, .15, .85].forEach(function (x) {
    for (var n = document.elementFromPoint(w * x, h - 6); n && n !== document.body && n !== document.documentElement; n = n.parentElement) {
      var r = n.getBoundingClientRect();
      if (r.width >= w * .8 && r.bottom >= h - 8 && r.top > h * .1 && r.height >= 24) high = Math.max(high, h - r.top);
    }
  });
  return h > 0 ? high / h : 0;
})();
