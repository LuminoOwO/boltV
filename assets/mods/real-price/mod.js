// Real price: adds the cheapest shipping to prices. Item pages are exact (the site shows "from €x");
// cards are estimated from the shipping prices of items opened before (stored per site), or exact
// when "exact" is on (item pages fetched one by one, like opening them).
var S = boltv.settings || {};
var d = document;
var STORE = 'boltv-ship';

function learned() { try { return JSON.parse(localStorage.getItem(STORE)) || []; } catch (e) { return []; } }
function learn(v) {
  if (!(v > 0)) return;
  var a = learned(); a.push(v); if (a.length > 40) a = a.slice(-40);
  try { localStorage.setItem(STORE, JSON.stringify(a)); } catch (e) { }
}
// The typical cheapest shipping (median of what was seen)
function estimate() { var a = learned().slice().sort(function (x, y) { return x - y; }); return a.length ? a[a.length >> 1] : null; }
function exactCache() { try { return JSON.parse(sessionStorage.getItem(STORE + '-exact')) || {}; } catch (e) { return {}; } }
function setExact(id, v) { var c = exactCache(); c[id] = v; try { sessionStorage.setItem(STORE + '-exact', JSON.stringify(c)); } catch (e) { } }

// "€1,234.50", "13,30 €", "£3.85" -> {v, pre, post, dec}
function parse(s) {
  s = String(s || '').replace(/\s+/g, ' ').trim();
  var m = /\d[\d.,   ]*\d|\d/.exec(s);
  if (!m) return null;
  var num = m[0].replace(/[\s  ]/g, ''), k = Math.max(num.lastIndexOf('.'), num.lastIndexOf(','));
  var dec = k >= 0 && num.length - k - 1 === 2 ? num.charAt(k) : null;
  var v = dec ? +(num.slice(0, k).replace(/[.,]/g, '') + '.' + num.slice(k + 1)) : +num.replace(/[.,]/g, '');
  return { v: v, pre: s.slice(0, m.index), post: s.slice(m.index + m[0].length), dec: dec || '.' };
}
function money(tpl, v) {
  var t = v.toFixed(2);
  if (tpl.dec === ',') t = t.replace('.', ',');
  return (tpl.pre.replace(/^\D*?(?=[^\s\w]|$)/, '') + t + tpl.post).trim();
}

// ---- Item page: exact ----
function itemPage() {
  var box = d.querySelector('[data-testid="item-sidebar-price-container"]');
  var base = parse((d.querySelector('[data-testid="item-price"]') || {}).textContent);
  var total = parse((d.querySelector('[data-testid="total-combined-price"]') || {}).textContent);
  var shipEl = d.querySelector('[data-testid="item-shipping-banner-price"]');
  if (!box || !base || !shipEl) return;
  var ship = parse(shipEl.textContent);
  var shipV = ship ? ship.v : 0; // no number: free shipping
  if (ship) learn(ship.v);
  var id = (location.pathname.match(/\/items\/(\d+)/) || [])[1];
  if (id) setExact(id, shipV);
  var withFee = S.fee !== false && total;
  var real = (withFee ? total.v : base.v) + shipV;
  var key = real.toFixed(2) + '|' + location.pathname;
  var el = d.getElementById('boltv-real');
  if (el && el.getAttribute('data-k') === key) return;
  if (!el) { el = d.createElement('div'); el.id = 'boltv-real'; el.className = 'boltv-real'; }
  el.setAttribute('data-k', key);
  var parts = money(base, base.v) + (withFee ? ' + ' + money(base, total.v - base.v) + ' fee' : '')
    + ' + ' + (shipV ? money(base, shipV) : 'free') + ' shipping (cheapest)';
  el.innerHTML = '';
  var t = d.createElement('span'); t.className = 'boltv-real__total'; t.textContent = money(base, real);
  var l = d.createElement('span'); l.className = 'boltv-real__label'; l.textContent = ' with shipping';
  var p = d.createElement('div'); p.className = 'boltv-real__parts'; p.textContent = parts;
  el.appendChild(t); el.appendChild(l); el.appendChild(p);
  if (el.parentNode !== box) box.appendChild(el);
}

// ---- Cards: estimate (or exact) ----
function cardId(card) {
  var a = card.querySelector('a[href*="/items/"]') || (card.parentElement && card.parentElement.querySelector('a[href*="/items/"]'));
  var m = a && /\/items\/(\d+)/.exec(a.getAttribute('href'));
  return m ? m[1] : null;
}

function cards() {
  var est = estimate(), exact = exactCache();
  var list = d.querySelectorAll('[class*="new-item-box__container"]');
  for (var i = 0; i < list.length; i++) {
    var card = list[i];
    var priceEl = card.querySelector('[data-testid$="--price-text"]');
    var totalEl = card.querySelector('[data-testid="total-combined-price"]');
    var bd = card.querySelector('[data-testid$="--breakdown"]');
    if (!priceEl) continue;
    var base = parse(priceEl.textContent), total = totalEl ? parse(totalEl.textContent) : null;
    if (!base) continue;
    var id = cardId(card);
    var isExact = id != null && exact[id] != null;
    var ship = isExact ? exact[id] : est;
    if (ship == null) { if (id && S.exact) want(id); else if (id) learnFrom(id); continue; }
    if (!isExact && S.exact && id) want(id);
    var real = (S.fee !== false && total ? total.v : base.v) + ship;
    var text = (isExact ? '' : '≈ ') + money(base, real) + ' with shipping';
    var anchor = bd || priceEl.parentElement;
    var el = card.querySelector('.boltv-real-card');
    if (!el) {
      el = d.createElement('div');
      el.className = 'boltv-real-card';
      el.addEventListener('click', tip, true);
      anchor.parentNode.insertBefore(el, anchor.nextSibling);
    }
    if (el.getAttribute('data-t') !== text) {
      el.setAttribute('data-t', text);
      var span = el.querySelector('span') || el.appendChild(d.createElement('span'));
      span.textContent = text;
    }
    el.classList.toggle('boltv-est', !isExact);
    if (bd) bd.classList.toggle('boltv-real-hide', S.show === 'instead');
  }
}

function tip(e) {
  e.preventDefault(); e.stopPropagation();
  var el = e.currentTarget;
  var old = el.querySelector('.boltv-real-tip');
  if (old) { old.remove(); return; }
  var t = d.createElement('div');
  t.className = 'boltv-real-tip';
  t.textContent = el.classList.contains('boltv-est')
    ? 'Estimated: shipping depends on the parcel size, the seller and the carrier. The item page shows the exact price.'
    : 'Exact: price with the cheapest shipping option for this item.';
  el.appendChild(t);
  setTimeout(function () { t.remove(); }, 4000);
}

// Exact shipping, one item page at a time (like opening it), never more than one every 1.5 s
var queue = window.__boltvShipQ || (window.__boltvShipQ = { ids: [], busy: false, seen: {} });
var SHIP_RE = /shipping\\?"\s*:\s*\{\s*\\?"type\\?"\s*:\s*\\?"shipping\\?"[\s\S]{0,300}?finalPrice\\?"\s*:\s*\{\s*\\?"amount\\?"\s*:\s*\\?"([\d.]+)/;
function want(id) {
  if (queue.seen[id]) return;
  queue.seen[id] = 1;
  queue.ids.push(id);
  pump();
}
// Without any known price yet: learn from one item, once per page
function learnFrom(id) {
  if (window.__boltvShipLearn) return;
  window.__boltvShipLearn = 1;
  want(id);
}
function pump() {
  if (queue.busy || !queue.ids.length || d.hidden) return;
  queue.busy = true;
  var id = queue.ids.shift();
  fetch('/items/' + id, { credentials: 'include' }).then(function (r) { return r.ok ? r.text() : ''; }).then(function (html) {
    var m = SHIP_RE.exec(html);
    if (m) { setExact(id, +m[1]); learn(+m[1]); }
  }).catch(function () { }).then(function () {
    setTimeout(function () { queue.busy = false; window.__boltvRealCards && window.__boltvRealCards(); pump(); }, 1500);
  });
}

function run() {
  if (boltv.page === 'item') itemPage();
  cards();
  pump(); // waiting lookups go once the page is on screen
}
window.__boltvRealCards = run;
run();
boltv.once('real-price', function () {
  var timer = 0;
  new MutationObserver(function () {
    if (timer) return;
    timer = setTimeout(function () { timer = 0; window.__boltvRealCards(); }, 150);
  }).observe(d.body || d.documentElement, { childList: true, subtree: true, characterData: true });
  d.addEventListener('visibilitychange', function () { window.__boltvRealCards(); });
});
