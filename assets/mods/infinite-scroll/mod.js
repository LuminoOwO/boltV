// Infinite scroll: loads more items as you near the end of a list, in place of the site's "See more"
// button (Home) and its page numbers (search, categories). Not spammy: one load at a time, only while
// the end of the list is near on the page on screen, a short pause between loads, and after a number
// of loads (a setting) a "Show more" button to go on.
var S = boltv.settings || {}, d = document, h = d.documentElement;
boltv.once('infinite-scroll', function () {
  var LIMIT = +(S.limit == null ? 10 : S.limit) || 0;
  var st;
  function fresh() {
    if (st && st.box) st.box.remove();
    if (st && st.end) st.end.remove();
    h.classList.remove('boltv-inf');
    st = { href: location.href, loads: 0, busy: false, done: false, paused: false, next: null, last: 0, box: null, end: null };
  }
  fresh();
  // Adding a batch of cards costs the page a few hundred ms (on Home the site's own rendering), which
  // stops a fling for that long. So the next batch is fetched early, three screens ahead, and only
  // while the list is at rest between flings; only when the end is about a screen away it goes at once.
  var lastScroll = 0;
  function resting() { return Date.now() - lastScroll > 300; }
  function near(el) {
    var r = el.getBoundingClientRect();
    if (!(r.width || r.height)) return false;
    return r.top < innerHeight * 1.2 || (r.top < innerHeight * 3 && resting());
  }
  // runs fn once the list is at rest (at most 1.5 s later)
  function atRest(fn, t0) {
    t0 = t0 || Date.now();
    if (resting() || Date.now() - t0 > 1500) fn();
    else setTimeout(function () { atRest(fn, t0); }, 100);
  }
  function count() { return d.querySelectorAll('[data-testid="grid-item"]').length; }
  function endRow() {
    if (!st.end) { st.end = d.createElement('div'); st.end.className = 'boltv-inf-end'; }
    return st.end;
  }
  function spinner(on) {
    var e = endRow();
    e.innerHTML = on ? '<div class="boltv-inf-spin"></div>' : '';
  }
  // Paused (limit reached or a load failed): a button goes on
  function pause(where) {
    st.paused = true;
    var e = endRow(), b = d.createElement('button');
    b.type = 'button';
    b.textContent = 'Show more';
    b.onclick = function () { st.paused = false; st.loads = 0; spinner(false); tick(); };
    e.innerHTML = '';
    e.appendChild(b);
    if (where && !e.parentNode) where.after(e);
  }

  // Home: taps the site's own "See more" button when it comes near
  function home() {
    var b = d.querySelector('[data-testid="feed-load-more-button"]');
    if (!b || b.disabled || !near(b)) return;
    if (LIMIT && st.loads >= LIMIT) return; // the site's button stays for the user
    var n = count(), t0 = Date.now();
    st.busy = true;
    st.loads++;
    b.click();
    var w = setInterval(function () {
      if (count() > n || Date.now() - t0 > 10000) {
        clearInterval(w);
        st.busy = false;
        st.last = Date.now();
      }
    }, 300);
  }

  // Search and categories: the page the "next page" link leads to, its items added under the list
  function idOf(card) {
    var a = card.querySelector('a[href*="/items/"]'), m = a && /\/items\/(\d+)/.exec(a.getAttribute('href'));
    return m ? m[1] : null;
  }
  function nextLink(doc) {
    var a = doc.querySelector('[data-testid="catalog-pagination--next-page"]');
    if (!a || a.getAttribute('aria-disabled') === 'true' || !a.getAttribute('href')) return null;
    return new URL(a.getAttribute('href'), location.href).href;
  }
  function catalog() {
    var first = d.querySelector('[data-testid="grid-item"]'), grid = first && first.parentElement;
    if (!grid) return;
    var nav = d.querySelector('[data-testid="catalog-pagination"]');
    var mark = st.end && st.end.parentNode ? st.end : nav;
    if (!mark || !near(mark)) return;
    if (!st.box && !(st.next = nextLink(d))) { st.done = true; return; }
    if (LIMIT && st.loads >= LIMIT) return pause(st.box || grid);
    if (!st.box) {
      if (!boltv.ready(grid.parentNode)) return;
      st.box = d.createElement('div');
      st.box.className = grid.className + ' boltv-inf-grid';
      grid.after(st.box);
      st.box.after(endRow());
      h.classList.add('boltv-inf');
    }
    var href = st.href;
    st.busy = true;
    st.loads++;
    spinner(true);
    (boltv.fetchPage ? boltv.fetchPage(st.next) : fetch(st.next, { credentials: 'include' })).then(function (r) {
      if (!r.ok || new URL(r.url).pathname !== new URL(st.next).pathname) throw new Error('not a list page');
      return r.text();
    }).then(function (t) {
      return new Promise(function (ok) { atRest(function () { ok(t); }); });
    }).then(function (t) {
      if (location.href !== href) return;
      var doc = new DOMParser().parseFromString(t, 'text/html'), have = {}, added = 0;
      var mine = d.querySelectorAll('[data-testid="grid-item"]');
      for (var i = 0; i < mine.length; i++) have[idOf(mine[i])] = 1;
      var cards = doc.querySelectorAll('[data-testid="grid-item"]');
      for (var k = 0; k < cards.length; k++) {
        var id = idOf(cards[k]);
        if (!id || have[id]) continue; // new listings move items to the next page: no doubles
        have[id] = 1;
        var c = d.importNode(cards[k], true), imgs = c.querySelectorAll('img');
        for (var j = 0; j < imgs.length; j++) imgs[j].loading = 'lazy';
        st.box.appendChild(c);
        added++;
      }
      st.next = nextLink(doc);
      if (!st.next || !cards.length) st.done = true;
      spinner(false);
    }).catch(function () {
      if (location.href !== href) return;
      pause(st.box);
      st.loads = LIMIT; // stays paused until the button
    }).then(function () {
      st.busy = false;
      st.last = Date.now();
    });
  }

  function tick() {
    if (location.href !== st.href) fresh(); // a new search or filter: start over
    // the site drew the list again and dropped what was added: start over from its own list
    else if (st.box && !st.box.isConnected) fresh();
    else if (st.box && !h.classList.contains('boltv-inf')) h.classList.add('boltv-inf'); // the site reset <html>'s classes
    if (st.busy || st.done || st.paused || d.hidden || Date.now() - st.last < 1200) return;
    var p = h.getAttribute('data-boltv-page');
    if (p === 'home' && S.home !== false) home();
    else if ((p === 'search' || p === 'catalog') && S.search !== false) catalog();
  }
  // The user's own tap on "See more" (after a pause) starts the count again
  d.addEventListener('click', function (e) {
    if (e.isTrusted && e.target.closest && e.target.closest('[data-testid="feed-load-more-button"]')) st.loads = 0;
  }, true);
  var queued = false, rest = 0;
  window.addEventListener('scroll', function () {
    lastScroll = Date.now();
    clearTimeout(rest);
    rest = setTimeout(tick, 350); // the list came to rest
    if (queued) return;
    queued = true;
    setTimeout(function () { queued = false; tick(); }, 150);
  }, { passive: true });
  setInterval(tick, 1500); // after a load the end may still be near without any scrolling
});
