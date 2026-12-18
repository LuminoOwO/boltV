// boltV core: runs on every page commit, load and history update; must stay idempotent.
// MainActivity fills in the CSS, TEXTS, DARK, OLED, VINTED_COLORS, CONSENT, VERSION and MODS placeholders
// (double-underscore names) before running it. Mods: docs/MODS.md.
(function () {
  var d = document, h = d.documentElement;
  if (!h) return;

  var themeState = window.__boltvThemeState || (window.__boltvThemeState = {});
  themeState.oled = __OLED__;
  themeState.vintedColors = __VINTED_COLORS__;
  themeState.showControl = __SHOW_THEME_CONTROL__;
  function applyOptions() {
    h.setAttribute('data-boltv-oled', themeState.oled ? 'true' : 'false');
    h.setAttribute('data-boltv-vinted-colors', themeState.vintedColors ? 'true' : 'false');
    if (__DARK__ || themeState.oled) {
      h.setAttribute('data-theme', 'dark');
      h.setAttribute('data-boltv-forced-dark', 'true');
    } else if (h.getAttribute('data-boltv-forced-dark') === 'true') {
      h.removeAttribute('data-theme');
      h.removeAttribute('data-boltv-forced-dark');
    }
  }
  applyOptions();
  function ensureThemeControl() {
    var existing = d.getElementById('boltv-theme-control');
    if (!themeState.showControl) {
      if (existing) existing.remove();
      return true;
    }
    if (existing) {
      var oledInput = existing.querySelector('[data-boltv-oled]');
      var colorsInput = existing.querySelector('[data-boltv-vinted-colors]');
      if (oledInput) oledInput.checked = themeState.oled;
      if (colorsInput) colorsInput.checked = themeState.vintedColors;
      return true;
    }
    var logo = d.querySelector('[data-testid="header-logo-id"]');
    var header = (logo && (logo.closest('header') || logo.closest('.js-header')))
      || d.querySelector('.js-header header') || d.querySelector('header');
    if (!header) return false;
    header.classList.add('boltv-theme-header');
    var root = d.createElement('div');
    root.id = 'boltv-theme-control';
    var button = d.createElement('button');
    button.type = 'button';
    button.setAttribute('aria-label', __TEXTS__.theme);
    button.setAttribute('aria-expanded', 'false');
    button.innerHTML = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3a9 9 0 1 0 9 9c0-.5 0-1-.1-1.5A7 7 0 0 1 12 3z"/></svg>';
    var menu = d.createElement('div');
    menu.id = 'boltv-theme-menu';
    menu.hidden = true;
    function option(label, attribute, checked) {
      var row = d.createElement('label');
      var input = d.createElement('input');
      input.type = 'checkbox';
      input.setAttribute(attribute, 'true');
      input.checked = checked;
      row.appendChild(input);
      row.appendChild(d.createTextNode(label));
      menu.appendChild(row);
      return input;
    }
    var oledInput = option(__TEXTS__.oled, 'data-boltv-oled', themeState.oled);
    var colorsInput = option(__TEXTS__.vintedColors, 'data-boltv-vinted-colors', themeState.vintedColors);
    function changed() {
      themeState.oled = oledInput.checked;
      themeState.vintedColors = colorsInput.checked;
      applyOptions();
      if (window.boltvApp && window.boltvApp.setThemeOptions)
        window.boltvApp.setThemeOptions(themeState.oled, themeState.vintedColors);
      if (window.__boltvRefreshDarkSurfaces) window.__boltvRefreshDarkSurfaces();
    }
    oledInput.addEventListener('change', changed);
    colorsInput.addEventListener('change', changed);
    button.addEventListener('click', function (e) {
      e.preventDefault();
      e.stopPropagation();
      menu.hidden = !menu.hidden;
      button.setAttribute('aria-expanded', menu.hidden ? 'false' : 'true');
    });
    menu.addEventListener('click', function (e) { e.stopPropagation(); });
    root.appendChild(button);
    root.appendChild(menu);
    header.appendChild(root);
    return true;
  }
  ensureThemeControl();
  window.__boltvThemeControlVisibility = function (show) {
    themeState.showControl = !!show;
    ensureThemeControl();
  };
  if (!window.__boltvThemeControlObserver && window.MutationObserver) {
    window.__boltvThemeControlObserver = new MutationObserver(function () {
      if (ensureThemeControl()) {
        window.__boltvThemeControlObserver.disconnect();
        window.__boltvThemeControlObserver = null;
      }
    });
    window.__boltvThemeControlObserver.observe(h, { childList: true, subtree: true });
  }
  if (!window.__boltvThemeControlClicks) {
    window.__boltvThemeControlClicks = 1;
    window.addEventListener('click', function (e) {
      var control = d.getElementById('boltv-theme-control');
      var menu = d.getElementById('boltv-theme-menu');
      if (menu && control && !control.contains(e.target)) {
        menu.hidden = true;
        var button = control.querySelector('button');
        if (button) button.setAttribute('aria-expanded', 'false');
      }
    }, true);
  }
  window.__boltvSetOptions = function (black, siteColors) {
    themeState.oled = !!black;
    themeState.vintedColors = !!siteColors;
    applyOptions();
    ensureThemeControl();
    if (window.__boltvRefreshDarkSurfaces) window.__boltvRefreshDarkSurfaces();
  };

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

  // The site ships a complete [data-theme=dark] token theme; OLED black uses it as a base.
  if (!window.__boltvTheme && window.MutationObserver) {
    window.__boltvTheme = 1;
    new MutationObserver(function () {
      if ((__DARK__ || themeState.oled) && h.getAttribute('data-theme') !== 'dark') h.setAttribute('data-theme', 'dark');
    }).observe(h, { attributes: true, attributeFilter: ['data-theme'] });
    // A few parts bring their own light colour instead of a theme token (the Showcase and Bump banners
    // on your profile, "You saved … with an offer" at checkout), so the dark theme's light text sits on
    // a light box. Those boxes get a dark surface with a hint of their own colour. Checked again when
    // their class changes.
    var seen = new WeakMap(), originals = new WeakMap(), touched = [], darkQueued = false;
    var darkFix = function () {
      darkQueued = false;
      if (!__DARK__ && !themeState.oled) {
        for (var r = 0; r < touched.length; r++) {
          var target = touched[r], original = originals.get(target);
          if (!original || target.style.getPropertyValue('background-color') !== original.last) continue;
          if (original.value) target.style.setProperty('background-color', original.value, original.priority);
          else target.style.removeProperty('background-color');
        }
        touched = [];
        originals = new WeakMap();
        seen = new WeakMap();
        return;
      }
      var els = d.querySelectorAll('[style*="background"], [class*="_"], [class*="anner"], [class*="romo"], [class*="ard"]');
      for (var i = 0; i < els.length; i++) {
        var el = els[i], cl = String(el.className && el.className.baseVal !== undefined ? el.className.baseVal : el.className);
        var key = cl + (themeState.oled ? '|oled' : '|dark');
        if (seen.get(el) === key) continue;
        seen.set(el, key);
        if (el.closest('#onetrust-consent-sdk, [data-testid="item-photos"], [class*="Image__"], img, picture, video, svg')) continue;
        var m = /rgba?\((\d+), (\d+), (\d+)(?:, ([\d.]+))?\)/.exec(getComputedStyle(el).backgroundColor);
        if (!m || m[4] !== undefined) continue; // see-through layers: scrim() below
        var r = +m[1], g = +m[2], b = +m[3];
        if (Math.min(r, g, b) < 200 || el.offsetWidth < 120 || el.offsetHeight < 40) continue;
        var original = originals.get(el);
        if (!original) {
          original = { value: el.style.getPropertyValue('background-color'),
            priority: el.style.getPropertyPriority('background-color'), last: null };
          originals.set(el, original);
          touched.push(el);
        }
        if (themeState.oled) {
          original.last = '#000000';
          el.style.setProperty('background-color', '#000000', 'important');
          continue;
        }
        var mix = function (c, base) { return Math.round(base + (c - Math.max(r, g, b) + 255 - base) * 0.12); };
        original.last = 'rgb(' + mix(r, 23) + ',' + mix(g, 28) + ',' + mix(b, 28) + ')';
        el.style.setProperty('background-color', original.last, 'important');
      }
    };
    window.__boltvRefreshDarkSurfaces = function () { darkFix(); scrim(); };
    // A light layer over the whole screen while something loads (checkout, after changing the delivery
    // option): see-through by its colour or by opacity. It may sit in the page all along and only be
    // shown by a class, so this runs on class and style changes too, and again while it fades in.
    var scrim = function () {
      if (!__DARK__ && !themeState.oled) return;
      var list = d.elementsFromPoint ? d.elementsFromPoint(innerWidth / 2, innerHeight / 2) : [];
      var named = d.querySelectorAll('[class*="verlay"], [class*="ackdrop"], [class*="oader"], [class*="oading"], [aria-busy="true"]');
      for (var n = 0; n < named.length; n++) list.push(named[n]);
      var top = d.body ? d.body.children : [];
      for (var k = 0; k < top.length; k++) {
        list.push(top[k]);
        for (var j = 0; j < top[k].children.length; j++) list.push(top[k].children[j]);
      }
      for (var i = 0; i < list.length; i++) {
        var el = list[i], cs = getComputedStyle(el);
        if (cs.position !== 'fixed' && cs.position !== 'absolute') continue;
        var m = /rgba?\((\d+), (\d+), (\d+)(?:, ([\d.]+))?\)/.exec(cs.backgroundColor);
        if (!m || Math.min(+m[1], +m[2], +m[3]) < 200) continue;
        var bg = m[4] === undefined ? 1 : +m[4];
        // a solid light page shown on top is left alone; a hidden one (opacity 0) is made dark already
        if (bg === 0 || bg * +cs.opacity >= 0.95) continue;
        var r = el.getBoundingClientRect();
        if (r.width < innerWidth * 0.9 || r.height < innerHeight * 0.8) continue;
        // the opacity stays the site's (it fades the layer in and out); a colour caught mid fade-in
        // gets at least the usual dimming
        el.style.setProperty('background-color', 'rgba(' + (themeState.oled ? '0, 0, 0' : '15, 18, 18')
          + ', ' + (bg === 1 ? 1 : Math.max(bg, 0.6)) + ')', 'important');
      }
    };
    var later = [200, 450, 900, 1500];
    new MutationObserver(function () {
      if (!__DARK__ && !themeState.oled) return;
      if (darkQueued) return;
      darkQueued = true;
      setTimeout(function () { darkFix(); scrim(); }, 60);
      for (var t = 0; t < later.length; t++) setTimeout(scrim, later[t]);
    }).observe(d.documentElement, { childList: true, subtree: true, attributes: true, attributeFilter: ['class', 'style', 'hidden', 'aria-busy'] });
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
    // A brand link (the brand on an item page) opens the search for that brand, as in the app,
    // instead of the site's brand page
    var brandSearch = function (u) {
      var m = u.origin === location.origin && /^\/brand\/(\d+)(-[^/]*)?\/?$/.exec(u.pathname);
      // a new search: the "Default sizes" mod's sizes go with it, as with a typed search
      var sizes = m && app.defaultSizes ? String(app.defaultSizes() || '') : '';
      return m ? new URL('/catalog?brand_ids[]=' + m[1] + sizes, location.href) : u;
    };
    if (/^\/brand\/\d+(-[^/]*)?\/?$/.test(location.pathname)) location.replace(brandSearch(new URL(location.href)).href);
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
      u = brandSearch(u);
      if (!pushable(u)) return;
      e.preventDefault(); e.stopPropagation(); e.stopImmediatePropagation();
      // an item card: its photo goes along, so the app shows it at once while the item page loads
      if (/^\/items\/\d+/.test(u.pathname) && app.openItem) {
        var box = a.closest('[data-testid$="feed-item"], [data-testid="grid-item"]') || a.parentElement;
        var im = box && box.querySelector('img'), src = im && (im.currentSrc || im.src);
        if (src && /^https:\/\//.test(src)) { app.openItem(u.href, src); return; }
      }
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
    // Pull to refresh on Home: dragging down at the top of the feed shows a circle that follows the
    // finger; let go past the mark and the page loads again (new items)
    if (!window.__boltvPull) {
      window.__boltvPull = 1;
      var pull = null, ring = null, PULL = 72;
      var ringOf = function () {
        if (!ring) {
          ring = d.createElement('div');
          ring.id = 'boltv-pull';
          ring.innerHTML = '<svg viewBox="0 0 24 24"><path fill="currentColor" d="M12 5V2L8 6l4 4V7a5 5 0 1 1-5 5H5a7 7 0 1 0 7-7z"/></svg>';
          d.body.appendChild(ring);
        }
        return ring;
      };
      window.addEventListener('touchstart', function (e) {
        pull = null;
        if (h.getAttribute('data-boltv-page') !== 'home' || e.touches.length > 1 || (d.scrollingElement || h).scrollTop > 0) return;
        if (d.querySelector('[data-testid="modal"]') || h.classList.contains('web_ui__Dialog__dialog-open')) return;
        pull = { y: e.touches[0].clientY, x: e.touches[0].clientX, d: 0, on: false };
      }, { passive: true, capture: true });
      window.addEventListener('touchmove', function (e) {
        if (!pull) return;
        var t = e.touches[0], dy = t.clientY - pull.y, dx = t.clientX - pull.x;
        if (!pull.on) {
          if (dy < 10 || Math.abs(dx) > dy || (d.scrollingElement || h).scrollTop > 0) { if (dy < -10 || Math.abs(dx) > 10) pull = null; return; }
          pull.on = true;
        }
        pull.d = Math.max(0, Math.min(dy * 0.5, PULL * 1.6));
        var r = ringOf();
        r.className = pull.d >= PULL ? 'ready' : '';
        r.style.transform = 'translate(-50%,' + pull.d + 'px) rotate(' + pull.d * 4 + 'deg)';
        r.style.opacity = Math.min(1, pull.d / PULL);
      }, { passive: true, capture: true });
      var letGo = function () {
        if (!pull || !pull.on) { pull = null; return; }
        var go = pull.d >= PULL, r = ringOf();
        pull = null;
        r.style.transition = 'transform .2s, opacity .2s';
        if (go) {
          r.className = 'spin';
          r.style.transform = 'translate(-50%,' + PULL + 'px)';
          location.reload();
        } else {
          r.style.transform = 'translate(-50%,0)';
          r.style.opacity = 0;
        }
        setTimeout(function () { r.style.transition = ''; }, 220);
      };
      window.addEventListener('touchend', letGo, { passive: true, capture: true });
      window.addEventListener('touchcancel', letGo, { passive: true, capture: true });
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
    // The site's React takes over the server's HTML a while after it shows (seconds on a slow phone).
    // Adding to a part it hasn't taken over yet makes React throw that part away and build it again,
    // which shows its loading skeleton for a moment. boltv.ready(el) says whether el can be changed
    // now; when it can't, the mods run again once it can. Adding to <body> itself is always fine.
    var own = function (o, pre) { var k = Object.keys(o); for (var i = 0; i < k.length; i++) if (k[i].lastIndexOf(pre, 0) === 0) return true; return false; };
    var can = function (el) {
      if (forced || el === d.body || el === h) return true;
      if (own(d, '__reactContainer$')) {
        // React takes a part over in slices, its last children last: check down that side too
        for (var e = el, n = 0; e && n < 4; n++) {
          if (!own(e, '__reactFiber$')) return false;
          e = e.lastElementChild;
          while (e && /boltv/.test(e.id + ' ' + e.getAttribute('class'))) e = e.previousElementSibling;
        }
        return true;
      }
      return d.readyState !== 'loading' && !window.__next_f; // not a React page
    };
    var waiting = [], polls = 0, forced = false;
    var poll = function () {
      var left = waiting.filter(function (e) { return e.isConnected && !can(e); });
      if (left.length && ++polls < 120) { waiting = left; setTimeout(poll, 120); return; }
      if (left.length) forced = true; // never taken over: stop waiting
      waiting = []; polls = 0;
      if (api.rerun) api.rerun();
    };
    api.ready = function (el) {
      if (!el) return false;
      if (can(el)) return true;
      if (waiting.indexOf(el) < 0 && waiting.push(el) === 1) setTimeout(poll, 120);
      return false;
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
  api.rerun = function () {
    __MODS__
  };
  api.rerun();
})();
