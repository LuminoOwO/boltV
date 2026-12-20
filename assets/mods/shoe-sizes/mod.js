// Shoe size filter: hides shoes of the sizes not picked (settings: mod.json, values in boltv.settings).
// Item cards only carry the brand and "44.5 · Very good", not the category, so an item only counts as
// shoes once its category is known (see below): clothes with number sizes are never hidden. In men's/
// women's shoe categories the site's own size filter is preset instead.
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
  if (searchGender() && presetDone()) return null; // preset once; what the user does next stays
  var ids = all('brand_ids'), entries = [];
  for (var i = 0; i < ids.length; i++) { var e = brandEntry(null, ids[i]); if (e) entries.push(e); }
  if (S.search === 'brand' && !entries.length) return null;
  return { gender: searchGender(), entries: entries, any: S.search === 'all' };
}

var R = rules();

// Preset the site's own size filter once per search, in a shoe category
if (R && isSearch && R.gender) {
  var entry = R.entries && R.entries.length === 1 ? R.entries[0] : null;
  var sizes = sizesFor(entry, R.gender);
  if (sizes.length && (entry || R.any)) {
    sessionStorage.setItem(searchKey, '1'); // never again for this search, whatever the user picks next
    var q = new URLSearchParams(location.search);
    q.delete('search_id');
    for (var k = 0; k < sizes.length; k++) if (SIZE_IDS[R.gender][sizes[k]]) q.append('size_ids[]', SIZE_IDS[R.gender][sizes[k]]);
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
  var keys = Object.keys(c);
  if (keys.length > 5000) for (var i = 0; i < keys.length - 4000; i++) delete c[keys[i]];
  try { localStorage.setItem(CAT_KEY, JSON.stringify(c)); } catch (e) { }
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
  fetch('/items/' + id, { credentials: 'include' }).then(function (r) {
    if (/session-refresh|login/.test(r.url)) { queue.stop = true; return ''; } // the page will refresh it itself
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
  cell.classList.toggle('boltv-shoe-wait', wait);
  return { cell: cell, wait: wait };
}

function scan() {
  learnPage();
  var known = cats();
  var cards = document.querySelectorAll('[class*="new-item-box__container"]');
  // Nothing shows below a card that is still being checked: the list only ever grows at the bottom,
  // so no shoe can turn up above where you have already scrolled, and nothing jumps
  var held = false, lastShown = null;
  for (var i = 0; i < cards.length; i++) {
    var r = check(cards[i], known, i);
    if (!r) continue;
    r.cell.classList.toggle('boltv-shoe-hold', held && !r.wait);
    if (r.wait) held = true;
    else if (!held && !r.cell.classList.contains('boltv-shoe-hidden')) lastShown = r.cell;
  }
  note(held && (!lastShown || lastShown.getBoundingClientRect().bottom < innerHeight * 1.5));
  pump();
}

// "Checking sizes…" at the bottom while the rest of the list waits, so it doesn't look like its end
function note(on) {
  var n = document.getElementById('boltv-shoe-check');
  if (!on) { if (n) n.remove(); return; }
  if (n) return;
  n = document.createElement('div');
  n.id = 'boltv-shoe-check';
  n.innerHTML = '<i></i>';
  n.appendChild(document.createTextNode((boltv.texts && boltv.texts.checking_sizes) || 'Checking sizes…'));
  document.body.appendChild(n);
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
    if (st) return;
    st = setTimeout(function () { st = 0; window.__boltvShoeScan(); }, 150);
  }, { passive: true });
  document.addEventListener('visibilitychange', function () { window.__boltvShoeScan(); });
});
