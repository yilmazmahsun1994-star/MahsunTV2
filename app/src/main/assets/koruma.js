// Her sayfaya ve çerçeveye, sayfanın kendi betiklerinden önce eklenir.
(function () {
  'use strict';
  var kopru = window.MahsunTV;
  if (!kopru || window.__mahsuntv) return;
  Object.defineProperty(window, '__mahsuntv', { value: true });

  // 1) Görünmez reklam katmanı: tıklamayı kapıp başka siteyi yeni pencerede açan boş bağlantılar
  document.addEventListener('click', function (e) {
    if (!kopru.engelAcik()) return;
    var a = e.target && e.target.closest && e.target.closest('a[target]');
    if (!a || a.target === '_self' || !a.hostname || a.hostname === location.hostname) return;
    if ((a.innerText || '').trim() || a.querySelector('img,svg,picture,video,canvas,i')) return;
    if (getComputedStyle(a).backgroundImage !== 'none') return;
    e.preventDefault();
    e.stopImmediatePropagation();
    a.style.setProperty('pointer-events', 'none', 'important'); // sonraki tık alttaki oynatıcıya gitsin
    kopru.pencereEngellendi(a.href);
  }, true);

  // 2) Video yakalama: uzantısı olmayan yayın adresleri içerik türünden tanınır
  function bildir(url, tur) {
    try { if (url && tur && /mpegurl|dash\+xml|^video\//i.test(tur)) kopru.video(String(url), tur, location.href); } catch (_) {}
  }
  var asilFetch = window.fetch;
  if (asilFetch) {
    window.fetch = function () {
      var s = asilFetch.apply(this, arguments);
      s.then(function (y) { bildir(y.url, y.headers.get('content-type')); }, function () {});
      return s;
    };
  }
  var asilSend = XMLHttpRequest.prototype.send;
  XMLHttpRequest.prototype.send = function () {
    this.addEventListener('load', function () {
      try { bildir(this.responseURL, this.getResponseHeader('content-type')); } catch (_) {}
    });
    return asilSend.apply(this, arguments);
  };
  document.addEventListener('playing', function (e) {
    var v = e.target;
    if (v && v.tagName === 'VIDEO' && /^https?:/.test(v.currentSrc)) kopru.video(v.currentSrc, 'video/*', location.href);
  }, true);
})();
