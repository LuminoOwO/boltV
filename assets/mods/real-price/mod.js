// Real price: adds the cheapest shipping to prices. Item pages are exact (the site shows "from €x");
// cards are estimated from the shipping prices of items opened before (stored per site), or exact
// when "exact" is on (item pages fetched one by one, like opening them).
var S = boltv.settings || {};
var d = document;
var STORE = 'boltv-ship';
// Home delivery: the site only shows the cheapest option (usually a pick-up point), so home
// delivery is that plus the extra the user set, and always an estimate
var HOME = S.ship === 'home', EXTRA = HOME ? (+S.home_extra || 0) : 0;
var SHIP_WORD = HOME ? 'home delivery' : 'shipping';
// "Moritz Real Prices" (its own settings page): one price per item, what you pay. It always has the
// Vinted fee in it, and the site's price without the fee and its "incl." line are hidden (mod.css
// hides them wherever a .boltv-mz price is). Shipping is added only when asked for; pink if wanted.
var MZ = S.moritz === true, MZ_SHIP = MZ && S.moritz_ship === true, MZ_PINK = MZ && S.moritz_pink !== false;
if (MZ !== d.documentElement.hasAttribute('data-boltv-mz')) d.documentElement.toggleAttribute('data-boltv-mz', MZ);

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

// ---- Item page: exact ----
function itemPage() {
  var box = d.querySelector('[data-testid="item-sidebar-price-container"]');
  var bp = prices(d.querySelector('[data-testid="item-price"]')), base = bp && bp.now;
  var total = parse((d.querySelector('[data-testid="total-combined-price"]') || {}).textContent);
  var shipEl = d.querySelector('[data-testid="item-shipping-banner-price"]');
  // Moritz Real Prices shows the price with the fee for an item without a shipping price too
  var needShip = !MZ;
  // an item without shipping (or the site changed): the room kept for the line goes (mod.css)
  var no = !!box && boltv.settled() && (!base || (needShip && !shipEl));
  if (no !== d.documentElement.hasAttribute('data-boltv-noreal')) d.documentElement.toggleAttribute('data-boltv-noreal', no);
  if (!box || !base || (needShip && !shipEl) || !boltv.ready(box)) return;
  var ship = shipEl ? parse(shipEl.textContent) : null;
  var shipV = ship ? ship.v : 0; // no number: free shipping
  if (ship) learn(ship.v);
  var id = (location.pathname.match(/\/items\/(\d+)/) || [])[1];
  if (id && shipEl) setExact(id, shipV);
  if (MZ) return mzItem(box, base, total, shipEl ? shipV : null);
  var withFee = S.fee !== false && total;
  var real = (withFee ? total.v : base.v) + shipV + EXTRA;
  var key = real.toFixed(2) + '|' + location.pathname;
  var el = d.getElementById('boltv-real');
  if (el && el.getAttribute('data-k') === key) return;
  if (!el) { el = d.createElement('div'); el.id = 'boltv-real'; el.className = 'boltv-real'; }
  el.setAttribute('data-k', key);
  var parts = money(base, base.v) + (withFee ? ' + ' + money(base, total.v - base.v) + ' fee' : '') + shipParts(base, shipV);
  fill(el, (HOME ? '≈ ' : '') + money(base, real), ' with ' + SHIP_WORD, parts);
  if (el.parentNode !== box) box.appendChild(el);
}
// " + €3.00 shipping (cheapest)", or what home delivery is estimated from
function shipParts(base, shipV) {
  return HOME ? ' + ≈ ' + money(base, shipV + EXTRA) + ' home delivery (cheapest shipping ' + (shipV ? money(base, shipV) : 'free') + ' + ' + money(base, EXTRA) + ')'
    : ' + ' + (shipV ? money(base, shipV) : 'free') + ' shipping (cheapest)';
}
function fill(el, total, label, parts) {
  el.innerHTML = '';
  var t = d.createElement('span'); t.className = 'boltv-real__total'; t.textContent = total;
  var l = d.createElement('span'); l.className = 'boltv-real__label'; l.textContent = label;
  var p = d.createElement('div'); p.className = 'boltv-real__parts'; p.textContent = parts;
  el.appendChild(t); el.appendChild(l); el.appendChild(p);
}
// Moritz Real Prices on the item page: the price with the fee (and shipping, if asked for) takes
// the place of the site's two price lines. shipV is null when the page shows no shipping price.
function mzItem(box, base, total, shipV) {
  var fee = total && total.v > base.v ? total.v - base.v : 0;
  var add = MZ_SHIP && shipV != null;
  var real = base.v + fee + (add ? shipV + EXTRA : 0);
  var key = 'mz|' + real.toFixed(2) + '|' + add + '|' + location.pathname;
  var el = d.getElementById('boltv-real');
  if (el && el.getAttribute('data-k') === key) return;
  if (!el) {
    el = d.createElement('div'); el.id = 'boltv-real';
    // as tall as the lines it stands in for (they are still shown now), so nothing below moves
    var h = 0;
    for (var i = 0; i < box.children.length; i++) if (!/^boltv-/.test(box.children[i].id || '')) h += box.children[i].offsetHeight;
    if (h) el.style.minHeight = h + 'px';
  }
  el.className = 'boltv-real boltv-mz' + (MZ_PINK ? ' boltv-mz-pink' : '');
  el.setAttribute('data-k', key);
  var label = add ? (fee ? ' with fee and ' : ' with ') + SHIP_WORD : fee ? ' with Vinted fee' : '';
  var parts = money(base, base.v) + (fee ? ' + ' + money(base, fee) + ' fee' : '')
    + (add ? shipParts(base, shipV) : MZ_SHIP ? ' (no shipping price on this page)' : '');
  fill(el, (add && HOME ? '≈ ' : '') + money(base, real), label, parts);
  if (el.parentNode !== box) box.insertBefore(el, box.firstChild);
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
    var bp = prices(priceEl), base = bp && bp.now, total = totalEl ? parse(totalEl.textContent) : null;
    if (!base) continue;
    var id = cardId(card);
    var isExact = id != null && exact[id] != null;
    var ship = isExact ? exact[id] : est;
    // Moritz Real Prices without shipping needs no shipping price: nothing is looked up for it
    var needShip = !MZ || MZ_SHIP;
    if (needShip && ship == null) { if (id && S.exact) want(id); else if (id) learnFrom(id); }
    if (ship == null && !MZ) continue;
    if (needShip && ship != null && !isExact && S.exact && id) want(id);
    var add = needShip && ship != null;        // shipping is in the price shown
    var rough = add && (!isExact || HOME);     // ... and it is an estimate
    var withFee = (MZ || S.fee !== false) && total;
    var real = (withFee ? total.v : base.v) + (add ? ship + EXTRA : 0);
    var text = (rough ? '≈ ' : '') + money(base, real) + (MZ ? '' : ' with ' + SHIP_WORD);
    var anchor = bd || priceEl.parentElement;
    var el = card.querySelector('.boltv-real-card');
    if (!el) {
      if (!boltv.ready(anchor.parentNode)) continue;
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
    el.classList.toggle('boltv-est', rough);
    if (MZ) {
      el.classList.add('boltv-mz');
      el.classList.toggle('boltv-mz-pink', MZ_PINK);
      // shipping wanted but not known yet (no item opened so far): say that it is still missing
      var note = el.querySelector('.boltv-mz__note');
      if (MZ_SHIP && !add) {
        if (!note) { note = el.appendChild(d.createElement('span')); note.className = 'boltv-mz__note'; note.textContent = ' + shipping'; }
      } else if (note) note.remove();
      var fee = withFee && total.v > base.v ? total.v - base.v : 0;
      var how = money(base, base.v) + (fee ? ' + ' + money(base, fee) + ' Vinted fee' : '')
        + (add ? ' + ' + (rough ? '≈ ' : '') + (ship + EXTRA ? money(base, ship + EXTRA) : 'free') + ' ' + SHIP_WORD
            + (HOME ? ' (estimated: the cheapest shipping plus the extra you set)' : rough ? ' (estimated; the item page shows the exact price)' : ' (cheapest)')
          : MZ_SHIP ? '. Shipping is not known yet: open an item, or turn on exact prices on cards.' : '. Shipping is not included.');
      if (el.getAttribute('data-tip') !== how) el.setAttribute('data-tip', how);
    } else if (bd) bd.classList.toggle('boltv-real-hide', S.show === 'instead');
  }
}

function tip(e) {
  e.preventDefault(); e.stopPropagation();
  var el = e.currentTarget;
  var old = el.querySelector('.boltv-real-tip');
  if (old) { old.remove(); return; }
  var t = d.createElement('div');
  t.className = 'boltv-real-tip';
  t.textContent = el.getAttribute('data-tip') ? el.getAttribute('data-tip') : HOME
    ? 'Estimated: the cheapest shipping for this item (or, without an exact price, of items you opened) plus the ' + money(parse(el.textContent) || { pre: '€', post: '', dec: '.' }, EXTRA) + ' you set for home delivery. Checkout shows the real home delivery price.'
    : el.classList.contains('boltv-est')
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
  boltv.fetchPage('/items/' + id).then(function (r) { return r.ok && !/session-refresh/.test(r.url) ? r.text() : ''; }).then(function (html) {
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
