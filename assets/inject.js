// Vinted Lite core: runs on every page commit, load and history update; must stay idempotent.
// MainActivity fills in the CSS, TEXTS, DARK, CONSENT, VERSION and MODS placeholders
// (double-underscore names) before running it. Mods: docs/MODS.md.
(function () {
  var d = document, h = d.documentElement;
  if (!h) return;

  var el = d.getElementById('vlite-style');
  if (!el) {
    el = d.createElement('style');
    el.id = 'vlite-style';
    el.textContent = __CSS__;
  }
  if (!el.isConnected) (d.head || h).appendChild(el);
  h.classList.add('vlite');

  // Page kind for CSS (html[data-vlite-page=...]); refreshed on every run, including history updates.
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
  if (h.getAttribute('data-vlite-page') !== page) h.setAttribute('data-vlite-page', page);

  // The site ships a complete [data-theme=dark] token theme; switch it on with the system theme.
  if (__DARK__ && h.getAttribute('data-theme') !== 'dark') h.setAttribute('data-theme', 'dark');
  if (__DARK__ && !window.__vliteTheme && window.MutationObserver) {
    window.__vliteTheme = 1;
    new MutationObserver(function () {
      if (h.getAttribute('data-theme') !== 'dark') h.setAttribute('data-theme', 'dark');
    }).observe(h, { attributes: true, attributeFilter: ['data-theme'] });
  }

  // Unread counts for the Inbox badge, read from the site's own requests (no extra traffic), and the
  // headers the site sends with them, so the background check can make the same request as the site.
  if (!window.__vliteNet && window.XMLHttpRequest) {
    var net = window.__vliteNet = { t: 0, at: Date.now() };
    var X = XMLHttpRequest.prototype, xOpen = X.open, xHeader = X.setRequestHeader, xSend = X.send;
    var countUrl = /\/(messaging|inbox-notifications)\/.*\/unread_count(\?|$)/;
    X.open = function (m, u) { this.__vliteUrl = String(u); return xOpen.apply(this, arguments); };
    X.setRequestHeader = function (k, v) {
      if (countUrl.test(this.__vliteUrl || '')) (this.__vliteHdr = this.__vliteHdr || {})[k] = v;
      return xHeader.apply(this, arguments);
    };
    X.send = function () {
      var x = this, u = x.__vliteUrl || '';
      if (countUrl.test(u)) x.addEventListener('load', function () {
        if (x.status !== 200) return;
        try {
          var j = JSON.parse(x.responseText);
          if (/messaging/.test(u)) net.m = j.unread_count; else net.n = j.count;
          net.h = x.__vliteHdr || {};
          net.t = Date.now();
        } catch (e) { }
      });
      return xSend.apply(this, arguments);
    };
  }

  // The mod API: what mods get as `vlite` (see docs/MODS.md).
  var api = window.vlite;
  if (!api) {
    var done = {};
    api = window.vlite = {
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
  if (__CONSENT__ && !window.__vliteConsent && d.cookie.indexOf('OptanonAlertBoxClosed') < 0) {
    window.__vliteConsent = 1;
    h.classList.add('vlite-consent');
    var n = 0, timer = setInterval(function () {
      var b = d.getElementById('onetrust-reject-all-handler');
      if (b) b.click();
      if (b || ++n > 40 || d.cookie.indexOf('OptanonAlertBoxClosed') >= 0) {
        clearInterval(timer);
        setTimeout(function () { h.classList.remove('vlite-consent'); }, 600);
      }
    }, 250);
  }

  // Enabled mods, each wrapped as (function (vlite) { ... })(api) in its own try/catch.
  __MODS__
})();
