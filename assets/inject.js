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
    // A few parts bring their own light colour instead of a theme token (e.g. the Showcase and Bump
    // banners on your profile), so the dark theme's light text sits on a light box. Those boxes get
    // a dark surface with a hint of their own colour.
    var checked = new WeakSet(), darkQueued = false;
    var darkFix = function () {
      darkQueued = false;
      var els = d.querySelectorAll('[style*="background"], [class*="anner"], [class*="romo"], [class*="Card"], [class*="card"]');
      for (var i = 0; i < els.length; i++) {
        var el = els[i];
        if (checked.has(el)) continue;
        checked.add(el);
        if (el.closest('#onetrust-consent-sdk, [data-testid="item-photos"], [class*="Image__"], img, picture, video')) continue;
        var m = /rgba?\((\d+), (\d+), (\d+)(?:, ([\d.]+))?\)/.exec(getComputedStyle(el).backgroundColor);
        if (!m || m[4] !== undefined) continue; // see-through layers: scrim() below
        var r = +m[1], g = +m[2], b = +m[3];
        if (Math.min(r, g, b) < 200 || el.offsetWidth < 120 || el.offsetHeight < 40) continue;
        var mix = function (c, base) { return Math.round(base + (c - Math.max(r, g, b) + 255 - base) * 0.12); };
        el.style.setProperty('background-color', 'rgb(' + mix(r, 23) + ',' + mix(g, 28) + ',' + mix(b, 28) + ')', 'important');
      }
    };
    // A light see-through layer over the whole screen while something loads (e.g. checkout when the
    // delivery option changes) turns dark, as see-through.
    var scrim = function () {
      var c = d.elementFromPoint(innerWidth / 2, innerHeight / 2), list = [];
      for (; c && c !== d.body; c = c.parentElement) list.push(c);
      for (var k = d.body ? d.body.children.length - 1 : -1; k >= 0; k--) list.push(d.body.children[k]);
      for (var i = 0; i < list.length; i++) {
        var el = list[i], cs = getComputedStyle(el);
        if (cs.position !== 'fixed' && cs.position !== 'absolute') continue;
        var m = /rgba\((\d+), (\d+), (\d+), ([\d.]+)\)/.exec(cs.backgroundColor);
        if (!m || +m[4] >= 0.95 || +m[4] === 0 || Math.min(+m[1], +m[2], +m[3]) < 200) continue;
        var r = el.getBoundingClientRect();
        if (r.width < innerWidth * 0.9 || r.height < innerHeight * 0.8) continue;
        // it may still be fading in: the dark layer gets at least a usual dimming, not the momentary value
        el.style.setProperty('background-color', 'rgba(15, 18, 18, ' + Math.max(+m[4], 0.6) + ')', 'important');
      }
    };
    new MutationObserver(function () {
      if (darkQueued) return;
      darkQueued = true;
      setTimeout(function () { darkFix(); scrim(); }, 60);
      // a layer that fades in has its colour only after its transition: look again a few times
      setTimeout(scrim, 200); setTimeout(scrim, 450); setTimeout(scrim, 900); setTimeout(scrim, 1500);
    }).observe(d.documentElement, { childList: true, subtree: true });
    darkFix();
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

  // Pages open as new layers in the app (window.boltvApp, MainActivity.Bridge), so Back shows the
  // page underneath exactly as it was, like the official app. Flows that must stay in one page
  // (checkout, sign-in) are left alone.
  var app = window.boltvApp;
  if (app && !window.__boltvLinks) {
    window.__boltvLinks = 1;
    var flow = /^\/(checkout|transaction|session|member\/(login|signup|register)|oauth|auth|payments|wallet\/(setup|payout))/;
    var pushable = function (u) {
      return u.origin === location.origin && u.pathname !== location.pathname
        && !flow.test(location.pathname) && !flow.test(u.pathname) && !/\/logout/.test(u.pathname);
    };
    window.addEventListener('click', function (e) {
      if (e.defaultPrevented || e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
      var t = e.target;
      // Item photos: the app's full-screen viewer instead of the site's
      var ph = t.closest && t.closest('[class*="item-photos"] [data-testid^="item-photo-"]');
      if (ph && /^\/items\/\d+/.test(location.pathname)) {
        var imgs = d.querySelectorAll('[class*="item-photos"] img[data-testid^="item-photo-"]'), list = [], at = 0;
        var mine = ph.querySelector('img') || ph;
        for (var k = 0; k < imgs.length; k++) {
          var src = imgs[k].currentSrc || imgs[k].src;
          if (!src || list.indexOf(src) >= 0) continue;
          if (imgs[k] === mine) at = list.length;
          list.push(src);
        }
        if (list.length) {
          e.preventDefault(); e.stopPropagation(); e.stopImmediatePropagation();
          app.photos(JSON.stringify(list), at);
          return;
        }
      }
      var a = t.closest && t.closest('a[href]');
      if (!a || (a.target && a.target !== '_self') || a.hasAttribute('download')) return;
      var u;
      try { u = new URL(a.href, location.href); } catch (x) { return; }
      if (!pushable(u)) return;
      e.preventDefault(); e.stopPropagation(); e.stopImmediatePropagation();
      app.open(u.href);
    }, true);
    // The search field opens the app's search page instead (recent searches, suggestions, Items | Members)
    if (app.search) {
      var field = function (t) { return t && t.closest && t.closest('[data-testid="search-text--input"], input#search_text'); };
      var tx = 0, ty = 0;
      window.addEventListener('touchstart', function (e) { tx = e.touches[0].clientX; ty = e.touches[0].clientY; }, { capture: true, passive: true });
      var open = function (e) {
        var f = field(e.target);
        if (!f) return;
        var t = e.changedTouches && e.changedTouches[0];
        if (t && Math.abs(t.clientX - tx) + Math.abs(t.clientY - ty) > 12) return; // a scroll, not a tap
        e.preventDefault(); e.stopPropagation();
        f.blur();
        var members = !!(f.form && /\/member\//.test(f.form.getAttribute('action') || ''));
        app.search(location.pathname === '/catalog' || /^\/member\/general\/search/.test(location.pathname) ? f.value : '', members);
      };
      window.addEventListener('touchend', open, { capture: true, passive: false });
      window.addEventListener('click', open, true);
      window.addEventListener('focusin', function (e) { if (field(e.target)) e.target.blur(); }, true);
    }
    // Swipe between tabs (a setting, off by default): the app moves the screen with the finger; the page
    // only says whether this spot may swipe: not on something that scrolls sideways itself (photo strips,
    // chip rows, sliders), not in a field, not while a sheet is open
    if (__SWIPE__ && app.swipeOk) {
      var sideways = function (el) {
        for (; el && el !== d.documentElement; el = el.parentElement) {
          if (el.scrollWidth > el.clientWidth + 2) {
            var ox = getComputedStyle(el).overflowX;
            if (ox === 'auto' || ox === 'scroll') return true;
          }
          if (/^(INPUT|TEXTAREA|SELECT)$/.test(el.tagName) || el.getAttribute('role') === 'slider') return true;
        }
        return false;
      };
      window.addEventListener('touchstart', function (e) {
        app.swipeOk(e.touches.length === 1 && !sideways(e.target)
          && !h.classList.contains('web_ui__Dialog__dialog-open') && !d.querySelector('[data-testid="modal"]'));
      }, { passive: true, capture: true });
    }
    // Loading on touch: a finger that rests on an item for a moment (not a scroll) starts the load
    if (__PRELOAD__ && app.preload) {
      var pre = null, sx = 0, sy = 0;
      window.addEventListener('touchstart', function (e) {
        var a = e.target.closest && e.target.closest('a[href]');
        if (!a || e.touches.length > 1) return;
        var u;
        try { u = new URL(a.href, location.href); } catch (x) { return; }
        if (!/^\/items\/\d+/.test(u.pathname) || !pushable(u)) return;
        sx = e.touches[0].clientX; sy = e.touches[0].clientY;
        clearTimeout(pre);
        pre = setTimeout(function () { pre = 'sent'; app.preload(u.href); }, 70);
      }, { passive: true, capture: true });
      window.addEventListener('touchmove', function (e) {
        if (!pre) return;
        var t = e.touches[0];
        if (Math.abs(t.clientX - sx) + Math.abs(t.clientY - sy) < 12) return;
        if (pre === 'sent') app.cancelPreload(); else clearTimeout(pre);
        pre = null;
      }, { passive: true, capture: true });
      window.addEventListener('touchend', function () { if (pre !== 'sent') clearTimeout(pre); pre = null; }, { passive: true, capture: true });
    }
    // The search field outside the catalog (Home): results open as their own page
    window.addEventListener('submit', function (e) {
      var f = e.target;
      if (!f || !f.getAttribute || f.method.toLowerCase() !== 'get') return;
      var u;
      try { u = new URL(f.getAttribute('action') || location.pathname, location.href); } catch (x) { return; }
      if (u.pathname !== '/catalog' || location.pathname === '/catalog' || !pushable(u)) return;
      var q = new URLSearchParams(new FormData(f));
      if (!q.get('search_text')) return;
      e.preventDefault(); e.stopPropagation(); e.stopImmediatePropagation();
      app.open(u.origin + u.pathname + '?' + q.toString());
    }, true);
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
