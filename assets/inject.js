// boltV core: runs on every page commit, load and history update; must stay idempotent.
// MainActivity fills in the CSS, TEXTS, DARK, OLED, CONSENT, VERSION and MODS placeholders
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

  // The site ships a complete [data-theme=dark] token theme; switch it on with the system theme.
  if (__DARK__ && h.getAttribute('data-theme') !== 'dark') h.setAttribute('data-theme', 'dark');
  if (__DARK__ && !window.__boltvTheme && window.MutationObserver) {
    window.__boltvTheme = 1;
    // the dark surface these fixes blend into: the site's dark grey, or black with OLED black
    var SURFACE = __OLED__ ? [0, 0, 0] : [23, 28, 28], BAND = __OLED__ ? '0, 0, 0' : '15, 18, 18';
    new MutationObserver(function () {
      if (h.getAttribute('data-theme') !== 'dark') h.setAttribute('data-theme', 'dark');
    }).observe(h, { attributes: true, attributeFilter: ['data-theme'] });
    // A few parts bring their own light colour instead of a theme token (the Showcase and Bump banners
    // on your profile, "You saved … with an offer" at checkout), so the dark theme's light text sits on
    // a light box. Those boxes get a dark surface with a hint of their own colour. Checked again when
    // their class changes.
    // Only the parts that changed are looked at: the whole page is tens of thousands of nodes after a long
    // scroll on Home, and it changes all the time.
    var seen = new WeakMap(), darkQueued = false, changed = [], changedAll = true;
    var LIGHT = '[style*="background"], [class*="_"], [class*="u-background"], [class*="anner"], [class*="romo"], [class*="ard"]';
    var darkFix = function () {
      darkQueued = false;
      var els = [], roots = changedAll ? [d] : changed;
      changed = []; changedAll = false;
      for (var r = 0; r < roots.length; r++) {
        var root = roots[r];
        if (root !== d && (!root.isConnected || root.nodeType !== 1)) continue;
        if (root !== d && root.matches(LIGHT)) els.push(root);
        var found = root.querySelectorAll(LIGHT);
        for (var f = 0; f < found.length; f++) els.push(found[f]);
      }
      for (var i = 0; i < els.length; i++) {
        var el = els[i], cl = String(el.className && el.className.baseVal !== undefined ? el.className.baseVal : el.className);
        if (seen.get(el) === cl) continue;
        seen.set(el, cl);
        if (el.closest('#onetrust-consent-sdk, [data-testid="item-photos"], [class*="Image__"], img, picture, video, svg')) continue;
        var m = /rgba?\((\d+), (\d+), (\d+)(?:, ([\d.]+))?\)/.exec(getComputedStyle(el).backgroundColor);
        if (!m || m[4] !== undefined) continue; // see-through layers: scrim() below
        var r = +m[1], g = +m[2], b = +m[3];
        if (Math.min(r, g, b) < 200) continue;
        // light, but hidden or not laid out yet: looked at again when something around it changes
        if (el.offsetWidth < 120 || el.offsetHeight < 40) { seen.delete(el); continue; }
        var mix = function (c, base) { return Math.round(base + (c - Math.max(r, g, b) + 255 - base) * 0.12); };
        el.style.setProperty('background-color', 'rgb(' + mix(r, SURFACE[0]) + ',' + mix(g, SURFACE[1]) + ',' + mix(b, SURFACE[2]) + ')', 'important');
      }
    };
    // A light layer over the whole screen while something loads (checkout, after changing the delivery
    // option): see-through by its colour or by opacity. It may sit in the page all along and only be
    // shown by a class, so this runs on class and style changes too, and again while it fades in.
    var scrim = function () {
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
        el.style.setProperty('background-color', 'rgba(' + BAND + ', ' + (bg === 1 ? 1 : Math.max(bg, 0.6)) + ')', 'important');
      }
    };
    // scrim() makes the page lay itself out: it waits while the page scrolls, and runs at most once per
    // 150 ms (an overlay that shows up is still caught as it fades in)
    var later = [200, 450, 900, 1500], scrolled = 0, scrimAt = 0, scrimTimer = 0;
    window.addEventListener('scroll', function () { scrolled = Date.now(); }, { passive: true });
    var scrimSoon = function () {
      if (scrimTimer) return;
      var wait = Math.max(150 - (Date.now() - scrimAt), Date.now() - scrolled < 300 ? 300 : 0, 0);
      scrimTimer = setTimeout(function () {
        scrimTimer = 0;
        if (Date.now() - scrolled < 300) { scrimSoon(); return; }
        scrimAt = Date.now(); scrim();
      }, wait);
    };
    // The site loads a part's styles later than the part itself (a box that is clear at first turns light):
    // when a stylesheet arrives, everything is looked at again
    d.addEventListener('load', function (e) {
      var t = e.target;
      if (!t || t.tagName !== 'LINK' || !/stylesheet/i.test(t.rel || '')) return;
      seen = new WeakMap(); changedAll = true;
      if (darkQueued) return;
      darkQueued = true;
      setTimeout(function () { darkFix(); scrimSoon(); }, 60);
    }, true);
    new MutationObserver(function (records) {
      for (var c = 0; c < records.length && !changedAll; c++) {
        var rec = records[c];
        if (rec.type === 'attributes') changed.push(rec.target);
        else for (var a = 0; a < rec.addedNodes.length; a++) if (rec.addedNodes[a].nodeType === 1) changed.push(rec.addedNodes[a]);
        if (changed.length > 400) changedAll = true; // a big change: look at the whole page once
      }
      if (changedAll) changed = [];
      if (darkQueued) return;
      darkQueued = true;
      setTimeout(function () { darkFix(); scrimSoon(); }, 60);
      for (var t = 0; t < later.length; t++) setTimeout(scrimSoon, later[t]);
    }).observe(d.documentElement, { childList: true, subtree: true, attributes: true, attributeFilter: ['class', 'style', 'hidden', 'aria-busy'] });
    darkFix();
  }

  // The site's category icons (in the filter sheets) are teal pictures, not styled shapes: each one is
  // drawn in the colour scheme's accent instead. Only open sheets are looked at, after they change.
  if (!window.__boltvTint && window.MutationObserver) {
    window.__boltvTint = 1;
    var tintQueued = false;
    var tint = function () {
      tintQueued = false;
      var m = d.querySelectorAll('.web_ui__Dialog__portal, .ReactModal__Portal');
      for (var i = 0; i < m.length; i++) {
        var im = m[i].querySelectorAll('img[src*="/ontologies/icons/"]');
        for (var j = 0; j < im.length; j++) {
          var e = im[j], src = e.currentSrc || e.src;
          if (e.getAttribute('data-boltv-tint') === src) continue;
          e.setAttribute('data-boltv-tint', src);
          // its shadow in the accent sits where it was; the picture itself is moved out of its clipped box
          // (a mask would need the picture's server to allow it, a shadow doesn't)
          e.style.setProperty('filter', 'drop-shadow(1000px 0 0 rgb(var(--primary-default)))');
          e.style.setProperty('transform', 'translateX(-1000px)');
          if (e.parentElement) e.parentElement.style.setProperty('overflow', 'hidden');
        }
      }
    };
    // the site puts its sheets in portals right under <body>: only those few are checked
    var sheetOpen = function () {
      var c = d.body ? d.body.children : [];
      for (var i = 0; i < c.length; i++) if ((c[i].classList.contains('web_ui__Dialog__portal') || c[i].classList.contains('ReactModal__Portal')) && c[i].firstElementChild) return true;
      return false;
    };
    new MutationObserver(function () {
      if (tintQueued || !sheetOpen()) return;
      tintQueued = true;
      setTimeout(tint, 30);
    }).observe(d.documentElement, { childList: true, subtree: true });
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
    // What the item page will show first, as the card has it, with the page's colours: the app draws
    // it under the card's photo while the page loads (Placeholder.java), so text is there at once.
    // The words and colours only an item page has, the app keeps from the last one (Bridge.built).
    var cardInfo = function (box) {
      var q = function (sel) { var e = box.querySelector(sel); return e ? e.textContent.trim() : ''; };
      var col = function (sel) { var e = box.querySelector(sel); return e ? getComputedStyle(e).color : ''; };
      var t = box.querySelector('[title]'), title = t ? t.getAttribute('title').split(/, \w+: /)[0] : '';
      var info = {
        title: title || q('[data-testid$="--description-title"]'), brand: q('[data-testid$="--description-title"]'),
        sub: q('[data-testid$="--description-subtitle"]'), price: q('[data-testid$="--price-text"]'),
        total: q('[data-testid="total-combined-price"]'),
        text: getComputedStyle(d.body).color, muted: col('[data-testid$="--description-subtitle"]'),
        accent: col('[data-testid="total-combined-price"]'), bg: getComputedStyle(d.body).backgroundColor,
        favs: q('[data-testid="favourite-count-text"]'),
        dark: !!window.boltv.dark
      };
      // a mod's one price in place of the site's two lines (Real price): the cover draws that instead
      var one = box.querySelector('.boltv-one > span');
      if (one) { info.price = ''; info.total = one.textContent.trim(); info.one = true; info.totalcol = getComputedStyle(one).color; }
      return info;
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
      u = brandSearch(u);
      if (!pushable(u)) return;
      e.preventDefault(); e.stopPropagation(); e.stopImmediatePropagation();
      // an item card: its photo goes along, so the app shows it at once while the item page loads
      if (/^\/items\/\d+/.test(u.pathname) && app.openItem) {
        var box = a.closest('[data-testid$="feed-item"], [data-testid="grid-item"]') || a.parentElement;
        var im = box && box.querySelector('img'), src = im && (im.currentSrc || im.src);
        if (src && /^https:\/\//.test(src)) {
          if (app.openCard) { app.openCard(u.href, src, JSON.stringify(cardInfo(box))); return; }
          app.openItem(u.href, src); return;
        }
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
      // the site opens its own recent-searches list on the press itself: that stays closed (it showed
      // over the page later, once the app's search page was gone)
      ['pointerdown', 'mousedown'].forEach(function (k) {
        window.addEventListener(k, function (e) { if (field(e.target)) { e.preventDefault(); e.stopPropagation(); } }, true);
      });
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
    // Loading on touch: a finger that rests on an item (or a chat, Fast inbox mod) for a moment
    // (not a scroll) starts the load
    if (__PRELOAD__ && app.preload) {
      var pre = null, sx = 0, sy = 0;
      window.addEventListener('touchstart', function (e) {
        var a = e.target.closest && e.target.closest('a[href]');
        if (!a || e.touches.length > 1) return;
        var u;
        try { u = new URL(a.href, location.href); } catch (x) { return; }
        var chat = /^\/inbox\/\d+/.test(u.pathname) && app.chatPreload && app.chatPreload();
        if ((!/^\/items\/\d+/.test(u.pathname) && !chat) || !pushable(u)) return;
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
    // Back: a mod with something open over the page (a menu, a sheet) closes it first.
    // boltv.onBack(fn): fn returns true when it closed something, and Back stops there.
    var backs = [];
    api.onBack = function (fn) { backs.push(fn); };
    window.__boltvBack = function () {
      for (var i = backs.length - 1; i >= 0; i--) { try { if (backs[i]()) return 1; } catch (e) { } }
      // one of the site's own sheets (filters, sort, a menu): its leading button, Close or Back a level
      var m = d.querySelectorAll('[aria-modal="true"]');
      for (var k = m.length - 1; k >= 0; k--) {
        var r = m[k].getBoundingClientRect();
        if (!r.width || !r.height) continue;
        var b = m[k].querySelector('[data-testid="modal-navigation-prefix"]');
        if (!b) { // else the icon-only button at its top left (its label is in the site's language)
          var bs = m[k].querySelectorAll('button');
          for (var j = 0; j < bs.length && !b; j++) {
            var q = bs[j].getBoundingClientRect();
            if (q.width && q.top - r.top < 80 && q.left - r.left < 80 && !bs[j].textContent.trim()) b = bs[j];
          }
        }
        if (b) { b.click(); return 1; }
        var el = m[k];
        el.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', keyCode: 27, bubbles: true }));
        return el.isConnected && el.getBoundingClientRect().height ? 0 : 1; // not closed: Back goes on
      }
      return 0;
    };
    // Every mod could do its part and React (if the page has it) has taken the page over
    api.settled = function () {
      if (d.readyState === 'loading' || waiting.length) return false;
      if (!(forced || !window.__next_f || own(d, '__reactContainer$'))) return false;
      // the site's own loading look (grey skeletons, a spinner) on screen: its content is still coming
      var l = d.querySelectorAll('.react-loading-skeleton, [data-testid$="-skeleton"], [class*="web_ui__Loader__loader"]');
      for (var i = 0; i < l.length; i++) {
        var r = l[i].getBoundingClientRect();
        if (r.width && r.height && r.bottom > 0 && r.top < innerHeight) return false;
      }
      return true;
    };
    api.ready = function (el) {
      if (!el) return false;
      if (can(el)) return true;
      if (waiting.indexOf(el) < 0 && waiting.push(el) === 1) setTimeout(poll, 120);
      return false;
    };
    // A page fetched in the background lands on /session-refresh once the sign-in token has expired:
    // that page renews it with the site's own code and then moves on, which a fetch can't do. So the
    // page runs in a hidden frame, moving on to a tiny page, and the fetch is made again.
    var refreshing = null;
    api.refreshSession = function () {
      if (refreshing) return refreshing;
      refreshing = new Promise(function (ok) {
        var f = d.createElement('iframe'), t0 = Date.now();
        f.setAttribute('aria-hidden', 'true');
        f.style.cssText = 'position:fixed;left:-10px;top:0;width:1px;height:1px;border:0;opacity:0;pointer-events:none';
        f.src = '/session-refresh?ref_url=' + encodeURIComponent('/robots.txt');
        (d.body || h).appendChild(f);
        var check = function () {
          var p = '';
          try { p = f.contentWindow.location.pathname; } catch (e) { }
          if (p === '/robots.txt' || Date.now() - t0 > 15000) {
            f.remove();
            setTimeout(function () { refreshing = null; }, 30000); // at most one refresh every 30 s
            ok(p === '/robots.txt');
            return;
          }
          setTimeout(check, 200);
        };
        setTimeout(check, 200);
      });
      return refreshing;
    };
    api.fetchPage = function (url) {
      var get = function () { return fetch(url, { credentials: 'include' }); };
      return get().then(function (r) {
        if (!/\/session-refresh/.test(r.url)) return r;
        return api.refreshSession().then(function (ok) { return ok ? get() : r; });
      });
    };
  }
  api.page = page;
  // The item page's photos, for the viewer (inject.js's tap on a photo; the app, after the cover)
  api.photoList = function () {
    var l = [];
    [].forEach.call(d.querySelectorAll('[class*="item-photos"] img[data-testid^="item-photo-"]'), function (i) {
      var s = i.currentSrc || i.src;
      if (s && l.indexOf(s) < 0) l.push(s);
    });
    return JSON.stringify(l);
  };
  // The tapped card's photo under the item page's first one while that loads (the app, from its cover)
  api.thumb = function (url) {
    var i = [].find.call(d.images, function (i) { var r = i.getBoundingClientRect(); return Math.abs(r.top) < 4 && r.width > innerWidth * 0.9; });
    if (!i || (i.complete && i.naturalWidth) || !/^https:\/\/[^/]*vinted\.net\//.test(url)) return;
    var pre = new Image();
    pre.onload = function () {
      if (i.complete && i.naturalWidth) return;
      i.style.background = 'url("' + url.replace(/["\\]/g, '') + '") center / cover no-repeat';
      i.__boltvThumb = 1;
      i.addEventListener('load', function () { i.style.background = ''; }, { once: true });
    };
    pre.src = url;
  };
  api.dark = __DARK__;
  api.oled = __OLED__;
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
    built();
  };
  // Tells the app once the site has taken this page over and every mod could do its part: until
  // then the app covers it (Placeholder.java), so the page shows up finished and never half built.
  // The item page is laid out as it will stay: title and buy buttons in place, the photo at its
  // size, none of the site's grey placeholders on screen (the server's page is partly those)
  function itemShown() {
    var t = d.querySelector('[data-testid="item-page-summary-plugin"] h1'), b = d.querySelector('[data-testid="item-sticky-buttons"]'),
      p = d.querySelector('[class*="item-photos__container"]');
    if (!t || !b || !p) return false;
    var tr = t.getBoundingClientRect(), pr = p.getBoundingClientRect();
    if (!tr.height || tr.top < pr.bottom || !b.getBoundingClientRect().height || pr.height < innerWidth) return false;
    var l = d.querySelectorAll('.react-loading-skeleton, [data-testid$="-skeleton"], [class*="web_ui__Loader__loader"]');
    for (var i = 0; i < l.length; i++) {
      var r = l[i].getBoundingClientRect();
      if (r.width && r.height && r.bottom > 0 && r.top < innerHeight) return false;
    }
    return true;
  }
  function built() {
    if (api.builtSent || !app || !app.built) return;
    // the page also has to hold still for a moment: the site swaps parts after taking over (a
    // menu the server drew, then the form; a list, then its content)
    if (!api.quietSince) {
      api.quietSince = Date.now();
      if (window.MutationObserver) {
        // only what can be seen counts: not scripts and frames that trackers add, nothing below the screen
        var unseen = /^(SCRIPT|STYLE|LINK|META|IFRAME|NOSCRIPT|TITLE|HEAD)$/;
        var mo = new MutationObserver(function (rs) {
          if (api.builtSent) { mo.disconnect(); return; }
          for (var i = 0; i < rs.length; i++) {
            var r = rs[i], t = r.target.nodeType === 1 ? r.target : r.target.parentElement;
            if (!t || unseen.test(t.tagName) || (d.head && d.head.contains(t))) continue;
            if (r.type === 'childList') {
              var n = r.addedNodes.length ? r.addedNodes : r.removedNodes, all = true;
              for (var j = 0; j < n.length && all; j++) if (n[j].nodeType !== 1 || !unseen.test(n[j].tagName)) all = false;
              if (all && n.length) continue;
            }
            if (t !== d.body && t !== h && t.getBoundingClientRect().top > innerHeight) continue;
            api.quietSince = Date.now();
            return;
          }
        });
        mo.observe(d.documentElement, { childList: true, subtree: true, characterData: true });
      }
    }
    // An item page the server drew is shown at once, before the site takes it over: it is the page
    // itself, text in place; what comes after (the price with shipping, the protection link) has its
    // room kept, and the cover's photo stays in its place until the page's own has loaded.
    var item = page === 'item' && d.readyState !== 'loading' && itemShown();
    if (!item && (!api.settled() || Date.now() - api.quietSince < 200)) return setTimeout(built, 100);
    api.builtSent = true;
    api.builtAt = Math.round(performance.now()); // for measuring
    // the item page's own words for the buttons and the fee, for the cover of the next item opened
    var tx = function (sel) { var e = d.querySelector(sel); return e ? e.textContent.trim() : ''; };
    var t = { offer: tx('[data-testid="item-buyer-offer-button"]'), buy: tx('[data-testid="item-buy-button"]'),
      incl: tx('[data-testid="service-fee-included-title"]'), protects: tx('.boltv-protects') };
    var h1 = d.querySelector('[data-testid="item-page-summary-plugin"] h1');
    if (h1) {
      t.title = getComputedStyle(h1).color; t.dark = api.dark;
      // the grey of "size · condition" under the title (its first word that isn't a link)
      var sub = [].find.call(h1.parentNode.parentNode.querySelectorAll('span, div'), function (e) {
        return !e.children.length && e.textContent.trim() && !e.closest('a, button, h1');
      });
      if (sub) t.muted = getComputedStyle(sub).color;
      t.cssw = innerWidth;
      // a banner between photo and title (shipping discounts: then on most items) keeps its room on the next cover
      var ph = d.querySelector('[class*="item-photos__container"]'), sm = d.querySelector('[data-testid="item-page-summary-plugin"]'),
        bn = d.querySelector('[data-testid="shipping-discount-banner"]');
      // (other blocks there, as electronics have, are this item's own: then the last plain item's room stays)
      if (ph && sm) {
        var pb = ph.getBoundingClientRect().bottom, st = sm.getBoundingClientRect().top, br = bn && bn.getBoundingClientRect();
        if (Math.abs(st - pb) < 2) t.gap = '0';
        else if (br && Math.abs(br.top - pb) < 2 && Math.abs(st - br.bottom) < 2) { t.gap = String(Math.round(br.height)); t.gapbg = getComputedStyle(bn).backgroundColor; t.gaprad = String(parseFloat(getComputedStyle(bn).borderTopLeftRadius) || 0); }
      }
      var fav = d.querySelector('[class*="item-photos__container"] [data-testid="favourite-button"]');
      if (fav) { var fc = getComputedStyle(fav); t.hbg = fc.backgroundColor; t.hbd = fc.borderTopColor; t.hcol = fc.color; }
      var bar = d.querySelector('[data-testid="item-sticky-buttons"]');
      if (bar) { t.barline = getComputedStyle(bar).borderTopColor; t.barbg = getComputedStyle(bar).backgroundColor; }
      var pl = d.querySelector('.boltv-protects');
      if (pl) { var rg = d.createRange(); rg.selectNodeContents(pl); t.protw = String(Math.round(rg.getBoundingClientRect().width * 10) / 10); }
    }
    // one frame later: the mods' changes are painted by then
    requestAnimationFrame(function () { requestAnimationFrame(function () { app.built(t.buy ? JSON.stringify(t) : null); }); });
    if (app.outlineOn && app.outlineOn()) setTimeout(outline, 1500);
  }
  // The Loading outlines mod: the page's first screen as shapes, for the app to draw the next time
  // this kind of page loads (Skeleton.java): its photos, its lines of text (as long as they were), fields, buttons, dividers.
  // Only where things are, nothing they say.
  function outline() {
    var W = innerWidth, H = innerHeight;
    if (!W || !H || (d.scrollingElement || h).scrollTop > 4 || d.visibilityState === 'hidden') return;
    var out = [], max = 400, rg = d.createRange();
    var R = function (v) { return Math.round(v * 10) / 10; };
    var seen = function (e) { return !e.checkVisibility || e.checkVisibility({ opacityProperty: true, visibilityProperty: true }); };
    var solid = function (c) { var m = /rgba?\(([^)]+)\)/.exec(c); if (!m) return false; var p = m[1].split(','); return p.length < 4 || parseFloat(p[3]) > 0.1; };
    // the colour behind an element: its nearest ancestor's own (a box only counts if it stands out)
    var behind = function (e) {
      for (var p = e.parentElement; p; p = p.parentElement) { var c = getComputedStyle(p).backgroundColor; if (solid(c)) return c; }
      return getComputedStyle(h).backgroundColor;
    };
    var add = function (t, x, y, w, hh, r) {
      if (out.length >= max) return;
      var x2 = Math.min(W, x + w), y2 = Math.min(H, y + hh);
      x = Math.max(0, x); y = Math.max(0, y);
      if (x2 - x < 2 || y2 - y < 1) return;
      out.push([t, R(x), R(y), R(x2 - x), R(y2 - y), R(Math.min(r || 0, (y2 - y) / 2, (x2 - x) / 2))]);
    };
    var els = d.body.getElementsByTagName('*');
    for (var i = 0; i < els.length && out.length < max; i++) {
      var e = els[i], tg = e.tagName;
      if (/^(SCRIPT|STYLE|NOSCRIPT|IFRAME|TEMPLATE|HEAD|BR)$/.test(tg)) continue;
      var r = e.getBoundingClientRect();
      if (r.width < 4 || r.height < 1 || r.bottom <= 0 || r.top >= H || r.right <= 0 || r.left >= W) continue;
      if (e.closest('[aria-modal="true"], #onetrust-consent-sdk')) continue;
      if (!seen(e)) continue;
      var cs = getComputedStyle(e), rad = parseFloat(cs.borderTopLeftRadius) || 0;
      if (tg === 'IMG' || tg === 'VIDEO' || tg === 'PICTURE' || (cs.backgroundImage.indexOf('url(') >= 0 && r.width > 24)) {
        if (tg === 'PICTURE') continue; // its img counts
        // a photo is cut to its box's corners: the box's, if it is no bigger
        var pe = e.parentElement;
        for (var n = 0; pe && n < 3; n++, pe = pe.parentElement) {
          var pr = pe.getBoundingClientRect();
          if (pr.width > r.width + 2 || pr.height > r.height + 2) break;
          rad = Math.max(rad, parseFloat(getComputedStyle(pe).borderTopLeftRadius) || 0);
        }
        add('i', r.left, r.top, r.width, r.height, rad);
        continue;
      }
      if (tg === 'svg' || tg === 'SVG') { if (r.width <= 48 && r.height <= 48) add('i', r.left, r.top, r.width, r.height, Math.min(r.width, r.height) * 0.3); continue; }
      if (e.closest('svg')) continue;
      var big = r.width > W * 0.95 && r.height > H * 0.4;
      if (!big && r.height >= 16 && solid(cs.backgroundColor) && cs.backgroundColor !== behind(e)) { add('b', r.left, r.top, r.width, r.height, rad); continue; }
      var bw = parseFloat(cs.borderTopWidth) || 0, bb = parseFloat(cs.borderBottomWidth) || 0;
      if (!big && bw > 0 && solid(cs.borderTopColor) && parseFloat(cs.borderLeftWidth) > 0 && r.height >= 16) add('o', r.left, r.top, r.width, r.height, rad);
      else if (bb > 0 && solid(cs.borderBottomColor) && r.width > W * 0.5) add('l', r.left, r.bottom - bb, r.width, bb, 0);
    }
    // lines of text: as wide as they were, a bar of about the letters' height
    var tw = d.createTreeWalker(d.body, NodeFilter.SHOW_TEXT, null);
    for (var tn = tw.nextNode(); tn && out.length < max; tn = tw.nextNode()) {
      if (!/\S/.test(tn.data)) continue;
      var pe2 = tn.parentElement;
      if (!pe2 || /^(SCRIPT|STYLE|NOSCRIPT|TEMPLATE)$/.test(pe2.tagName) || pe2.closest('[aria-modal="true"], #onetrust-consent-sdk')) continue;
      var pr2 = pe2.getBoundingClientRect();
      if (pr2.bottom <= 0 || pr2.top >= H || !seen(pe2)) continue;
      var fs = parseFloat(getComputedStyle(pe2).fontSize) || 14;
      rg.selectNodeContents(tn);
      var rs = rg.getClientRects();
      for (var j = 0; j < rs.length; j++) {
        var q = rs[j];
        if (q.width < 2 || q.bottom <= 0 || q.top >= H) continue;
        var bh = Math.max(6, fs * 0.62), cy = q.top + q.height / 2;
        add('t', q.left, cy - bh / 2, q.width, bh, bh / 2);
      }
    }
    if (out.length) app.outline(location.href, JSON.stringify({ w: W, h: H, s: out }));
  }
  api.rerun();
})();
