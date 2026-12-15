// Price history: notes the price of every item card and item page seen (no requests), per item and
// site, and shows drops (or rises) against the prices seen before.
var S = boltv.settings || {}, d = document, KEY = 'boltv-prices';
var DAY = Math.floor(Date.now() / 864e5), KEEP = +(S.keep || 90);

function load() { try { return JSON.parse(localStorage.getItem(KEY)) || {}; } catch (e) { return {}; } }
var db = load(), dirty = false;
// db[id] = { s: last day seen, p: [[price, first day at this price], ...] } (oldest first)
function note(id, v) {
  if (!(v > 0)) return null;
  var e = db[id];
  if (!e) e = db[id] = { s: DAY, p: [] };
  var last = e.p[e.p.length - 1];
  if (!last || last[0] !== v) { e.p.push([v, DAY]); if (e.p.length > 8) e.p = e.p.slice(-8); dirty = true; }
  if (e.s !== DAY) { e.s = DAY; dirty = true; }
  return e;
}
function save() {
  if (!dirty) return;
  dirty = false;
  var ids = Object.keys(db);
  for (var i = 0; i < ids.length; i++) if (DAY - db[ids[i]].s > KEEP) delete db[ids[i]];
  ids = Object.keys(db);
  if (ids.length > 6000) { // the least recently seen go first
    ids.sort(function (a, b) { return db[a].s - db[b].s; });
    for (var k = 0; k < ids.length - 5000; k++) delete db[ids[k]];
  }
  try { localStorage.setItem(KEY, JSON.stringify(db)); } catch (e) { }
}

// "€1,234.50", "13,30 €" -> {v, pre, post, dec}
function parse(s) {
  s = String(s || '').replace(/\s+/g, ' ').trim();
  var m = /\d[\d.,   ]*\d|\d/.exec(s);
  if (!m) return null;
  var num = m[0].replace(/[\s  ]/g, ''), k = Math.max(num.lastIndexOf('.'), num.lastIndexOf(','));
  var dec = k >= 0 && num.length - k - 1 === 2 ? num.charAt(k) : null;
  var v = dec ? +(num.slice(0, k).replace(/[.,]/g, '') + '.' + num.slice(k + 1)) : +num.replace(/[.,]/g, '');
  return { v: v, pre: s.slice(0, m.index), post: s.slice(m.index + m[0].length), dec: dec || '.' };
}
function money(tpl, v) {
  var t = v.toFixed(2);
  if (tpl.dec === ',') t = t.replace('.', ',');
  return (tpl.pre.replace(/^\D*?(?=[^\s\w]|$)/, '') + t + tpl.post).trim();
}
function date(day) {
  try { return new Date(day * 864e5).toLocaleDateString(d.documentElement.lang || undefined, { day: 'numeric', month: 'short' }); }
  catch (e) { return new Date(day * 864e5).toDateString().slice(4, 10); }
}
// the highest (or lowest, for rises) earlier price, if the current one differs
function compare(e) {
  if (!e || e.p.length < 2) return null;
  var now = e.p[e.p.length - 1][0], best = null;
  for (var i = 0; i < e.p.length - 1; i++) {
    var v = e.p[i][0];
    if (v > now && (best == null || v > best)) best = v;
  }
  if (best != null) return { was: best, down: true };
  if (S.rises) {
    var prev = e.p[e.p.length - 2][0];
    if (prev < now) return { was: prev, down: false };
  }
  return null;
}

function escHtml(t) { return String(t).replace(/[&<>"]/g, function (c) { return '&#' + c.charCodeAt(0) + ';'; }); }
function setText(el, t, cls) { if (el.textContent !== t) el.textContent = t; if (el.className !== cls) el.className = cls; }

function cards() {
  var list = d.querySelectorAll('[class*="new-item-box__container"]');
  for (var i = 0; i < list.length; i++) {
    var c = list[i], a = c.querySelector('a[href*="/items/"]');
    var m = a && /\/items\/(\d+)/.exec(a.getAttribute('href'));
    var pe = c.querySelector('[data-testid$="--price-text"]');
    if (!m || !pe) continue;
    var p = parse(pe.textContent), e = p && note(m[1], p.v);
    var mine = c.querySelector('.boltv-ph-card'), cmp = S.cards !== false && compare(e);
    if (!cmp) { if (mine) mine.remove(); continue; }
    if (!mine) {
      mine = d.createElement('span');
      var box = pe.closest('[class*="new-item-box__summary"]') || pe.parentElement;
      box.appendChild(mine);
    }
    setText(mine, (cmp.down ? '↓ ' : '↑ ') + (boltv.texts && boltv.texts.was || 'was') + ' ' + money(p, cmp.was), 'boltv-ph-card' + (cmp.down ? ' down' : ''));
  }
}

function itemPage() {
  var m = /^\/items\/(\d+)/.exec(location.pathname);
  var pe = d.querySelector('[data-testid="item-price"]'), box = d.querySelector('[data-testid="item-sidebar-price-container"]');
  var mine = d.getElementById('boltv-ph');
  if (!m || !pe || !box) { if (mine) mine.remove(); return; }
  var p = parse(pe.textContent), e = p && note(m[1], p.v);
  if (S.item === false || !e || e.p.length < 2) { if (mine) mine.remove(); return; }
  if (!mine) { mine = d.createElement('div'); mine.id = 'boltv-ph'; mine.className = 'boltv-ph'; box.appendChild(mine); }
  var parts = e.p.map(function (x, i) {
    var last = i === e.p.length - 1;
    return (last ? '<b>' : '') + escHtml(money(p, x[0])) + (last ? '</b>' : '') + ' (' + escHtml(date(x[1])) + ')';
  });
  var cmp = compare(e);
  var html = parts.join(' → ') + (cmp ? ' <span class="' + (cmp.down ? 'down' : '') + '">' +
    (cmp.down ? '−' : '+') + Math.round(Math.abs(cmp.was - p.v) / cmp.was * 100) + '%</span>' : '');
  if (mine.innerHTML !== html) mine.innerHTML = html;
}

function run() {
  db = load(); // other pages (layers) write too
  if (boltv.page === 'item') itemPage();
  cards();
  save();
}
window.__boltvPriceHistory = run;
run();
boltv.once('price-history', function () {
  var timer = 0;
  new MutationObserver(function () {
    if (timer) return;
    timer = setTimeout(function () { timer = 0; window.__boltvPriceHistory(); }, 300);
  }).observe(d.body || d.documentElement, { childList: true, subtree: true });
});
