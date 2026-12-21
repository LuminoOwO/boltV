// Price history: notes the price of every item card and item page seen (no requests), per item and
// site, and shows drops (or rises) against the prices seen before.
var S = boltv.settings || {}, d = document, KEY = 'boltv-prices';
var DAY = Math.floor(Date.now() / 864e5), KEEP = +(S.keep || 90), SPACE = (+S.space || 1000) * 1000;

function load() { try { return JSON.parse(localStorage.getItem(KEY)) || {}; } catch (e) { return {}; } }
var db = load(), dirty = false;
// Up to 1.5.0 an offer made to you was taken for the item's price, so prices flipped back and forth
// within a day: keep each day's first price only (once)
if (!localStorage.getItem(KEY + '-v2')) {
  Object.keys(db).forEach(function (id) {
    var out = [];
    (db[id].p || []).forEach(function (x) {
      var last = out[out.length - 1];
      if (last && last[1] === x[1]) return;
      if (last && last[0] === x[0]) return;
      out.push(x);
    });
    db[id].p = out;
  });
  try { localStorage.setItem(KEY, JSON.stringify(db)); localStorage.setItem(KEY + '-v2', '1'); } catch (e) { }
}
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
  var text = JSON.stringify(db);
  for (var n = 0; n < 8; n++) {
    // within the space chosen (and what the storage takes): the least recently seen go first
    if (text.length <= SPACE) { try { localStorage.setItem(KEY, text); return; } catch (e) { } }
    ids = Object.keys(db).sort(function (a, b) { return db[a].s - db[b].s; });
    var drop = Math.max(1, Math.ceil(ids.length * Math.max(0.1, 1 - SPACE * 0.9 / text.length)));
    for (var k = 0; k < drop && k < ids.length; k++) delete db[ids[k]];
    text = JSON.stringify(db);
  }
}

// "€1,234.50", "13,30 €" -> {v, pre, post, dec}
function parse(s) {
  s = String(s || '').replace(/\s+/g, ' ').trim();
  var m = /\d[\d.,   ]*\d|\d/.exec(s);
  if (!m) return null;
  var num = m[0].replace(/[\s  ]/g, ''), k = Math.max(num.lastIndexOf('.'), num.lastIndexOf(','));
  var dec = k >= 0 && num.length - k - 1 === 2 ? num.charAt(k) : null;
  var v = dec ? +(num.slice(0, k).replace(/[.,]/g, '') + '.' + num.slice(k + 1)) : +num.replace(/[.,]/g, '');
  var pre = s.slice(0, m.index), rest = s.slice(m.index + m[0].length);
  // only a currency after the number ("13,30 €"), never a second price after it
  var post = /\S/.test(pre) ? '' : (/^\s?[^\d\s]{1,4}/.exec(rest) || [''])[0];
  return { v: v, pre: pre, post: post, dec: dec || '.' };
}
// The prices in a price element: now (what you pay) and was (a struck-through price beside it,
// e.g. when the seller made you a lower offer), else was is null.
function prices(el) {
  if (!el) return null;
  var leaves = [].filter.call(el.querySelectorAll('*'), function (x) { return !x.children.length && /\d/.test(x.textContent); });
  if (leaves.length < 2) { var one = parse(el.textContent); return one && { now: one, was: null }; }
  var struck = null;
  for (var i = 0; i < leaves.length && !struck; i++) {
    var x = leaves[i];
    if (x.closest('s, del') || /line-through/.test(getComputedStyle(x).textDecorationLine || '') || /strike|through/i.test(x.className)) struck = x;
  }
  var vals = leaves.map(function (x) { return { el: x, p: parse(x.textContent) }; }).filter(function (o) { return o.p; });
  if (!vals.length) return null;
  if (!struck) { // no marking found: the lower price is the one that counts
    vals.sort(function (a, b) { return a.p.v - b.p.v; });
    var lo = vals[0].p, hi = vals[vals.length - 1].p;
    return { now: lo, was: hi.v > lo.v ? hi : null };
  }
  var now = vals.filter(function (o) { return o.el !== struck; })[0];
  return { now: now ? now.p : parse(struck.textContent), was: now ? parse(struck.textContent) : null };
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
    var pp = prices(pe), p = pp && pp.now, e = pp && note(m[1], (pp.was || pp.now).v);
    var mine = c.querySelector('.boltv-ph-card'), cmp = S.cards !== false && compare(e);
    if (!cmp) { if (mine) mine.remove(); continue; }
    if (!mine) {
      var box = pe.closest('[class*="new-item-box__summary"]') || pe.parentElement;
      if (!boltv.ready(box)) continue;
      mine = d.createElement('span');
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
  if (!boltv.ready(box)) return;
  // The item's own price: an offer made to you (shown with the price struck through) is not a price change
  var pp = prices(pe), p = pp && (pp.was || pp.now), e = p && note(m[1], p.v);
  if (S.item === false || !e || e.p.length < 2) { if (mine) mine.remove(); return; }
  if (!mine) { mine = d.createElement('div'); mine.id = 'boltv-ph'; mine.className = 'boltv-ph'; }
  if (mine.parentNode !== box) box.appendChild(mine);
  var rows = e.p.slice(-5), html = '<div class="boltv-ph__t">' + escHtml(boltv.texts && boltv.texts.prices_seen || "Prices you've seen") + '</div>';
  for (var i = 0; i < rows.length; i++) {
    var last = i === rows.length - 1, prev = i > 0 ? rows[i - 1][0] : (e.p.length > rows.length ? e.p[e.p.length - rows.length - 1][0] : null);
    var ch = '';
    if (prev != null && prev !== rows[i][0]) {
      var down = rows[i][0] < prev;
      ch = '<span class="boltv-ph__c' + (down ? ' down' : '') + '">' + (down ? '↓ ' : '↑ ') + Math.round(Math.abs(rows[i][0] - prev) / prev * 100) + '%</span>';
    }
    html += '<div class="boltv-ph__r' + (last ? ' now' : '') + '"><span class="boltv-ph__d">' + escHtml(last ? 'Now' : date(rows[i][1])) +
      '</span><span class="boltv-ph__p">' + escHtml(money(p, rows[i][0])) + '</span>' + ch + '</div>';
  }
  if (pp.was) html += '<div class="boltv-ph__o">' + escHtml('Your offer price ' + money(p, pp.now.v) + ' is not counted here') + '</div>';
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
