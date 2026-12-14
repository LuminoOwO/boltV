// boltV core: runs on every page commit, load and history update; must stay idempotent.
// MainActivity fills in the CSS, TEXTS, DARK, CONSENT, VERSION and MODS placeholders
// (double-underscore names) before running it. Mods: docs/MODS.md.
(function () {
  var d = document, h = d.documentElement;
  if (!h) return;

  var el = d.getElementById('boltv-style');
  if (!el) {
    el = d.createElement('style');
    el.id = 'boltv-style';
    el.textContent = __CSS__;
  }
  if (!el.isConnected) (d.head || h).appendChild(el);
  h.classList.add('boltv');

  // Page kind for CSS (html[data-boltv-page=...]); refreshed on every run, including history updates.
  var path = location.pathname, page = 'other';
  if (path === '/' || path === '') page = 'home';
  else if (/^\/items\/new/.test(path)) page = 'sell';
  else if (/^\/items\/\d+/.test(path)) page = 'item';
  else if (path === '/catalog' || path === '/catalog/') page = 'search';
  else if (/^\/catalog/.test(path)) page = 'catalog';
  else if (/^\/inbox/.test(path)) page = 'inbox';
  else if (/^\/member\/notifications/.test(path)) page = 'notifications';
  else if (/^\/member\/\d+/.test(path)) page = 'member';
  else if (/^\/settings/.test(path)) page = 'settings';
  if (h.getAttribute('data-boltv-page') !== page) h.setAttribute('data-boltv-page', page);

  // boltV colours (assets/theme.css): the site's teal tokens swapped for the logo's pink.
  if (__PINK__) h.classList.add('boltv-pink'); else h.classList.remove('boltv-pink');

  // The site ships a complete [data-theme=dark] token theme; switch it on with the system theme.
  if (__DARK__ && h.getAttribute('data-theme') !== 'dark') h.setAttribute('data-theme', 'dark');
  if (__DARK__ && !window.__boltvTheme && window.MutationObserver) {
    window.__boltvTheme = 1;
    new MutationObserver(function () {
      if (h.getAttribute('data-theme') !== 'dark') h.setAttribute('data-theme', 'dark');
    }).observe(h, { attributes: true, attributeFilter: ['data-theme'] });
  }

  // Unread counts for the Inbox badge, read from the site's own requests (no extra traffic), and the
  // headers the site sends with them, so the background check can make the same request as the site.
  if (!window.__boltvNet && window.XMLHttpRequest) {
    var net = window.__boltvNet = { t: 0, at: Date.now() };
    var X = XMLHttpRequest.prototype, xOpen = X.open, xHeader = X.setRequestHeader, xSend = X.send;
    var countUrl = /\/(messaging|inbox-notifications)\/.*\/unread_count(\?|$)/;
    X.open = function (m, u) { this.__boltvUrl = String(u); return xOpen.apply(this, arguments); };
    X.setRequestHeader = function (k, v) {
      if (countUrl.test(this.__boltvUrl || '')) (this.__boltvHdr = this.__boltvHdr || {})[k] = v;
      return xHeader.apply(this, arguments);
    };
    X.send = function () {
      var x = this, u = x.__boltvUrl || '';
      if (countUrl.test(u)) x.addEventListener('load', function () {
        if (x.status !== 200) return;
        try {
          var j = JSON.parse(x.responseText);
          if (/messaging/.test(u)) net.m = j.unread_count; else net.n = j.count;
          net.h = x.__boltvHdr || {};
          net.t = Date.now();
        } catch (e) { }
      });
      return xSend.apply(this, arguments);
    };
  }

  // The mod API: what mods get as `boltv` (see docs/MODS.md).
  var api = window.boltv;
  if (!api) {
    var done = {};
    api = window.boltv = {
      version: __VERSION__,
      // Runs fn once per document (mods run again on every pass, like this script).
      once: function (key, fn) { if (!done[key]) { done[key] = 1; fn(); } }
    };
  }
  api.page = page;
  api.dark = __DARK__;
  api.texts = __TEXTS__;

  // Cookie consent: choose "necessary only" automatically (opt-in setting, on by default).
  // The banner is hidden while this runs; the preference center stays reachable later.
  if (__CONSENT__ && !window.__boltvConsent && d.cookie.indexOf('OptanonAlertBoxClosed') < 0) {
    window.__boltvConsent = 1;
    h.classList.add('boltv-consent');
    var n = 0, timer = setInterval(function () {
      var b = d.getElementById('onetrust-reject-all-handler');
      if (b) b.click();
      if (b || ++n > 40 || d.cookie.indexOf('OptanonAlertBoxClosed') >= 0) {
        clearInterval(timer);
        setTimeout(function () { h.classList.remove('boltv-consent'); }, 600);
      }
    }, 250);
  }

  // Enabled mods, each wrapped as (function (boltv) { ... })(api) in its own try/catch.
  __MODS__
})();
