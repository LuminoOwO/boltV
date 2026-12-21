// Shoe size filter: hides shoes of the sizes not picked (settings: mod.json, values in boltv.settings).
// Item cards only carry the brand and "44.5 · Very good", not the category, so an item only counts as
// shoes once its category is known (see below): clothes with number sizes are never hidden. In men's/
// women's shoe categories, and in searches filtered to one of your brands, the site's own size filter
// is preset instead.
var S = boltv.settings || {};
var SIZE_IDS = { men: {"38": 776, "38.5": 777, "39": 778, "39.5": 779, "40": 780, "40.5": 781, "41": 782, "41.5": 783, "42": 784, "42.5": 785, "43": 786, "43.5": 787, "44": 788, "44.5": 789, "45": 790, "45.5": 791, "46": 792, "46.5": 793, "47": 794, "47.5": 795, "48": 1190, "48.5": 1621, "49": 1191, "50": 1327, "51": 1622, "52": 1623}, women: {"34": 1364, "34.5": 1580, "35": 55, "35.5": 1195, "36": 56, "36.5": 1196, "37": 57, "37.5": 1197, "38": 58, "38.5": 1198, "39": 59, "39.5": 1199, "40": 60, "40.5": 1200, "41": 61, "41.5": 1201, "42": 62, "42.5": 1579, "43": 63, "43.5": 1573, "44": 1574, "44.5": 1575, "45": 1576, "45.5": 1577, "46": 1578} };
var CATS = { men: [1231, 2656, 1233, 2661, 2662, 2663, 1795, 2664, 2970, 2657, 2969, 1238, 2968, 2659, 1452, 2672, 2673, 2674, 2675, 2676, 2677, 2678, 2679, 2680, 1467, 2681, 2682, 1453, 2683, 2684, 2685, 2686, 1242, 2990], women: [16, 2955, 2954, 1049, 2618, 2619, 211, 2620, 2621, 213, 2622, 2623, 2953, 2952, 543, 2951, 2950, 2949, 215, 2630, 2639, 2640, 2641, 2642, 2643, 2644, 2645, 2646, 2647, 2648, 2649, 2650, 2651, 2652, 2653, 2654, 2655, 2632, 2985] };

function norm(s) { return String(s || '').trim().replace(',', '.'); }
function lower(s) { return String(s || '').trim().toLowerCase(); }
function brandEntry(byTitle, byId) {
  var list = S.brands || [];
  for (var i = 0; i < list.length; i++) {
    if (byId != null && String(list[i].id) === String(byId)) return list[i];
    if (byTitle != null && lower(list[i].title) === lower(byTitle)) return list[i];
  }
  return null;
}
// The sizes that count for a brand entry (or none): its own grid, else the all-brands grid
function sizesFor(entry, gender) {
  var pick = function (g) { var own = entry && entry[g] && entry[g].length ? entry[g] : null; return own || S[g] || []; };
  return gender ? pick(gender) : pick('men').concat(pick('women'));
}
function filtering(entry) {
  return !!entry || (S.men && S.men.length) || (S.women && S.women.length);
}

var params = new URLSearchParams(location.search);
function all(name) { return params.getAll(name + '[]').concat(params.getAll(name)); }
// One search = its text, category and brands; the preset happens once per search and page
var searchKey = 'boltv-shoes:' + [params.get('search_text') || '', all('catalog').join(','), all('brand_ids').join(','), location.pathname].join('|');
function presetDone() { try { return !!sessionStorage.getItem(searchKey); } catch (e) { return true; } }
var page = boltv.page, isHome = page === 'home';
var isSearch = page === 'search' || page === 'catalog' || /^\/brand\//.test(location.pathname);

// Gender of the catalog the search is in (only a single shoe category counts)
function searchGender() {
  var cats = all('catalog').map(Number), g = null;
  var m = /^\/catalog\/(\d+)/.exec(location.pathname);
  if (m) cats.push(+m[1]);
  for (var i = 0; i < cats.length; i++) {
    var c = CATS.men.indexOf(cats[i]) >= 0 ? 'men' : CATS.women.indexOf(cats[i]) >= 0 ? 'women' : 'x';
    if (g && g !== c) return null;
    g = c;
  }
  return g === 'x' ? null : g;
}

// What applies on this page: null = leave it alone
function rules() {
  if (isHome) return S.home === false ? null : { gender: null, any: true };
  if (!isSearch || S.search === 'off') return null;
  if (all('size_ids').length) return null; // sizes chosen in the site's filter win
  if (presetDone()) return null; // preset once; what the user does next stays
  var ids = all('brand_ids'), entries = [];
  for (var i = 0; i < ids.length; i++) { var e = brandEntry(null, ids[i]); if (e) entries.push(e); }
  if (S.search === 'brand' && !entries.length) return null;
  return { gender: searchGender(), entries: entries, any: S.search === 'all' };
}

var R = rules();

// Preset the site's own size filter once per search: in a shoe category, or in a search filtered to
// one of your brands with no category (then with both the men's and the women's sizes)
var noCategory = !all('catalog').length && !/^\/catalog\/\d+/.test(location.pathname);
var presetGenders = !R || !isSearch ? [] : R.gender ? [R.gender]
  : noCategory && R.entries && R.entries.length ? ['men', 'women'] : [];
if (presetGenders.length) {
  var entry = R.entries && R.entries.length === 1 ? R.entries[0] : null;
  var add = [];
  for (var gi = 0; gi < presetGenders.length; gi++) {
    var g = presetGenders[gi], sizes = sizesFor(entry, g);
    for (var k = 0; k < sizes.length; k++) if (SIZE_IDS[g][sizes[k]]) add.push(SIZE_IDS[g][sizes[k]]);
  }
  if (add.length && (entry || R.any || !R.gender)) {
    sessionStorage.setItem(searchKey, '1'); // never again for this search, whatever the user picks next
    var q = new URLSearchParams(location.search);
    q.delete('search_id');
    for (var k2 = 0; k2 < add.length; k2++) q.append('size_ids[]', add[k2]);
    var to = location.pathname + '?' + q.toString();
    if (window.next && window.next.router && window.next.router.replace) window.next.router.replace(to);
    else location.replace(to);
  }
}
// Remembered as applied even when the user arrives with sizes already set
if (isSearch && all('size_ids').length) {
  try { sessionStorage.setItem(searchKey, '1'); } catch (e) { }
}

// Which items are shoes: the cards don't say, so the category is learned (cached per item):
// from shoe-category pages, from item pages you open, or by looking the item up like opening it.
var CAT_KEY = 'boltv-shoe-cat';
// kept in memory too: scans run on every change of the page, before it is drawn
var memo = window.__boltvShoeCats;
function cats() {
  if (!memo) { try { memo = JSON.parse(localStorage.getItem(CAT_KEY)) || {}; } catch (e) { memo = {}; } window.__boltvShoeCats = memo; }
  return memo;
}
function setCat(id, g) {
  var c = cats(); if (c[id] === g) return;
  c[id] = g;
  var space = (+(boltv.settings || {}).space || 250) * 1000, text = JSON.stringify(c);
  for (var n = 0; n < 8; n++) {
    // within the space chosen (and what the storage takes): the oldest go first
    if (text.length <= space) { try { localStorage.setItem(CAT_KEY, text); return; } catch (e) { } }
    var keys = Object.keys(c), drop = Math.max(1, Math.ceil(keys.length * Math.max(0.1, 1 - space * 0.9 / text.length)));
    for (var i = 0; i < drop && i < keys.length; i++) delete c[keys[i]];
    text = JSON.stringify(c);
  }
}
function genderOfCat(id) { id = +id; return CATS.men.indexOf(id) >= 0 ? 'men' : CATS.women.indexOf(id) >= 0 ? 'women' : 'x'; }
function idOf(card) {
  var a = card.querySelector('a[href*="/items/"]');
  var m = a && /\/items\/(\d+)/.exec(a.getAttribute('href'));
  return m ? m[1] : null;
}
// this page tells: an item page (its breadcrumb), or a single shoe category
function learnPage() {
  var m = /^\/items\/(\d+)/.exec(location.pathname);
  if (m) {
    var b = document.querySelectorAll('a[data-testid="breadcrumb"]'), last = b[b.length - 1];
    var c = last && /\/catalog\/(\d+)/.exec(last.getAttribute('href'));
    if (c) setCat(m[1], genderOfCat(c[1]));
  }
}
var pageGender = isSearch ? searchGender() : null; // every card here is shoes of this gender

var placedNow = [];
var queue = window.__boltvShoeQueue || (window.__boltvShoeQueue = { ids: [], tried: {}, busy: 0, stop: false, done: {}, failed: {} });
// each item at most once per page, found or not; the cards nearest the screen first
function want(id, dist) {
  if (queue.stop || queue.done[id]) return;
  queue.tried[id] = dist;
  if (queue.ids.indexOf(id) < 0) queue.ids.push(id);
}
function pump() {
  while (queue.busy < 2 && !queue.stop && queue.ids.length && !document.hidden) one();
}
function one() {
  queue.ids.sort(function (x, y) { return queue.tried[x] - queue.tried[y]; });
  var id = queue.ids.shift();
  queue.done[id] = 1;
  queue.busy++;
  var answered = false;
  boltv.fetchPage('/items/' + id).then(function (r) {
    if (/session-refresh|login/.test(r.url)) { queue.stop = true; return ''; } // signed out: stop looking
    answered = r.ok;
    return r.ok ? r.text() : '';
  }).then(function (html) {
    var m = new RegExp('catalog_id\\\\?":\\\\?"?(\\d+)\\\\?"?,\\\\?"item_id\\\\?":\\\\?"?' + id).exec(html || '');
    if (m) setCat(id, genderOfCat(m[1]));
    else if (answered) setCat(id, 'x'); // the page has no category: not shoes as far as we know, it shows
  }).catch(function () { }).then(function () {
    if (!cats()[id]) queue.failed[id] = 1; // no answer: the card shows as it is, never held back
    setTimeout(function () { queue.busy--; window.__boltvShoeScan && window.__boltvShoeScan(); }, 250);
  });
}

// Cards: a shoe (known category) of a filtered brand in another size is hidden or faded
function check(card, known, order) {
  var t = card.querySelector('[data-testid$="description-title"]');
  var sub = card.querySelector('[data-testid$="description-subtitle"]');
  if (!t || !sub) return null;
  var size = norm(sub.textContent.split('·')[0]);
  var cell = card.closest('[data-testid="grid-item"]') || card;
  var bad = false, wait = false;
  if (R && /^\d{2}(\.5)?$/.test(size) && +size >= 34 && +size <= 52) {
    var e = brandEntry(t.textContent, null);
    var applies = isHome ? filtering(e) : (e ? true : R.any && filtering(null));
    if (applies) {
      var id = idOf(card), g = pageGender || (id && known[id]);
      if (!g && id) {
        // not known yet: out of sight until it is, so it never shows and then disappears
        if (S.lookup !== false && !queue.stop && !(queue.failed && queue.failed[id])) {
          wait = true;
          want(id, order); // hidden cards have no place on screen: page order, top first
        }
      } else if (g === 'men' || g === 'women') {
        var ok = sizesFor(e, g);
        bad = ok.length > 0 && ok.indexOf(size) < 0;
      }
    }
  }
  var mode = S.hidden === 'fade' ? 'boltv-shoe-faded' : 'boltv-shoe-hidden';
  cell.classList.toggle(mode, bad);
  // a fitting shoe stays out of sight until it has a place off screen (see place)
  if (!wait && !bad && cell.classList.contains('boltv-shoe-wait') && !place(cell)) wait = true;
  cell.classList.toggle('boltv-shoe-wait', wait);
  return { cell: cell, wait: wait };
}

// A shoe that turned out to fit shows up off screen, never where you are looking: at its own place
// if that is still below the screen, else just below the screen. Only the order on screen changes
// (CSS order, every card of the list numbered in its own order), nothing visible moves.
function number(list) {
  for (var i = 0; i < list.children.length; i++) {
    var c = list.children[i];
    if (!c.style.order) c.style.order = String((i + 1) * 10);
  }
}
function place(cell) {
  var list = cell.parentElement;
  if (!list) return true;
  // While the page scrolls, Android moves it on its own, ahead of what a script measures: place only
  // once scrolling has stopped for a moment, so "below the screen" is really below the screen
  if (Date.now() - (window.__boltvShoeScrolled || 0) < 250) {
    setTimeout(function () { window.__boltvShoeScan(); }, 300);
    return false;
  }
  number(list);
  var mine = cell.style.order, spots = [], seen = [];
  for (var i = 0; i < list.children.length; i++) {
    var c = list.children[i];
    if (c === cell || c.offsetParent === null) continue;
    var r = c.getBoundingClientRect();
    if (r.top >= innerHeight * 1.2) spots.push(+c.style.order);
    else if (r.bottom > 0) seen.push([c, r.top]); // on screen now: must not move
  }
  spots.sort(function (x, y) { return x - y; });
  // its own place if that is far enough down, else just before one of the cards down there. The
  // layout decides where it really goes (Home's grid fills gaps with later items), so each try is
  // measured before the screen is drawn and undone if it would show or move anything you see.
  var tries = [];
  if (spots.length && +mine > spots[0]) tries.push(+mine);
  for (var k = 0; k < spots.length && tries.length < 8; k++) tries.push(spots[k] - 5);
  cell.classList.remove('boltv-shoe-wait');
  for (var t = 0; t < tries.length; t++) {
    cell.style.order = String(tries[t]);
    var top = cell.getBoundingClientRect().top, ok = top >= innerHeight;
    for (var v = 0; ok && v < seen.length; v++) if (Math.abs(seen[v][0].getBoundingClientRect().top - seen[v][1]) > 1) ok = false;
    if (ok) { cell.__boltvOrder = mine; placedNow.push(cell); return true; }
  }
  // no such place yet (near the end of the list): out of sight until more items load or you scroll up
  cell.style.order = mine;
  cell.classList.add('boltv-shoe-wait');
  return false;
}

function scan() {
  learnPage();
  var known = cats();
  var cards = document.querySelectorAll('[class*="new-item-box__container"]');
  // what is on screen now; whatever this pass changes must leave it exactly as it is (checked below)
  var before = [], cells = document.querySelectorAll('[data-testid="grid-item"]');
  for (var b = 0; b < cells.length; b++) {
    if (cells[b].offsetParent === null) continue;
    var rb = cells[b].getBoundingClientRect();
    if (rb.bottom > 0 && rb.top < innerHeight) before.push([cells[b], rb.top]);
  }
  placedNow = [];
  var lists = [];
  for (var i = 0; i < cards.length; i++) {
    var cell = cards[i].closest('[data-testid="grid-item"]') || cards[i];
    if (R && cell.parentElement && lists.indexOf(cell.parentElement) < 0) { lists.push(cell.parentElement); number(cell.parentElement); }
    check(cards[i], known, i);
  }
  // Home's grid fills gaps with later items, so moves can add up: if anything on screen moved, or a
  // placed shoe ended up in view, all of this pass's placements are undone (before anything is drawn)
  var moved = false;
  for (var v = 0; !moved && v < before.length; v++) {
    if (before[v][0].offsetParent === null || Math.abs(before[v][0].getBoundingClientRect().top - before[v][1]) > 1) moved = true;
  }
  for (var w = 0; !moved && w < placedNow.length; w++) if (placedNow[w].getBoundingClientRect().top < innerHeight) moved = true;
  if (moved) for (var u = 0; u < placedNow.length; u++) {
    placedNow[u].style.order = placedNow[u].__boltvOrder;
    placedNow[u].classList.add('boltv-shoe-wait');
  }
  pump();
}


// Every pass (also after the site changes the URL itself) brings its own rules; cards that no
// longer match are shown again
window.__boltvShoeScan = scan;
scan();
boltv.once('shoe-sizes', function () {
  // New cards are checked as they are added, before the screen is drawn
  var queued = false;
  new MutationObserver(function () {
    if (queued) return;
    queued = true;
    Promise.resolve().then(function () { queued = false; window.__boltvShoeScan(); });
  }).observe(document.body || document.documentElement, { childList: true, subtree: true });
  var st = 0;
  window.addEventListener('scroll', function () {
    window.__boltvShoeScrolled = Date.now();
    if (st) return;
    st = setTimeout(function () { st = 0; window.__boltvShoeScan(); }, 150);
  }, { passive: true });
  document.addEventListener('visibilitychange', function () { window.__boltvShoeScan(); });
});
