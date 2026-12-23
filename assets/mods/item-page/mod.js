// Item page like the app: a top bar over the photo (Back, more: Share, Report), photo dots, a small
// "Ask seller" in the seller card, the member's/similar items as tabs and the buyer protection link
// under the buy buttons. The site's own buttons do the work; nothing here talks to the site itself.
var d = document, app = window.boltvApp, T = boltv.texts || {};
var BACK = '<svg viewBox="0 0 24 24"><path fill="currentColor" d="M20 11.25H6.56l5.97-5.97-1.06-1.06L3.69 12l7.78 7.78 1.06-1.06-5.97-5.97H20z"/></svg>';
var MORE = '<svg viewBox="0 0 24 24"><circle fill="currentColor" cx="12" cy="5" r="1.75"/><circle fill="currentColor" cx="12" cy="12" r="1.75"/><circle fill="currentColor" cx="12" cy="19" r="1.75"/></svg>';

function q(s, r) { return (r || d).querySelector(s); }
function el(tag, cls, html) { var e = d.createElement(tag); if (cls) e.className = cls; if (html) e.innerHTML = html; return e; }

// only when it changed, so the observer below doesn't keep waking itself
function setText(e, t) { if (e.textContent !== t) e.textContent = t; }
function title() { return d.title.replace(/\s*[|·–-]\s*Vinted\s*$/i, ''); }

function closeMenu() { ['boltv-itemmenu', 'boltv-itemmenu-shade'].forEach(function (id) { var e = d.getElementById(id); if (e) e.remove(); }); }
function menu() {
  closeMenu();
  var shade = el('div'); shade.id = 'boltv-itemmenu-shade'; shade.onclick = closeMenu;
  var m = el('div'); m.id = 'boltv-itemmenu';
  var report = q('[data-testid="item-report-button"]');
  var items = [[T.share || 'Share', function () {
    if (app && app.share) app.share(location.origin + location.pathname, title());
  }]];
  if (report) items.push([T.report || 'Report', function () { report.click(); }, 'warn']);
  items.forEach(function (it) {
    var b = el('button', it[2]); b.type = 'button'; b.textContent = it[0];
    b.onclick = function () { closeMenu(); it[1](); };
    m.appendChild(b);
  });
  d.body.appendChild(shade); d.body.appendChild(m);
}

function bar() {
  var b = d.getElementById('boltv-itembar');
  if (boltv.page !== 'item') { if (b) b.remove(); closeMenu(); return; }
  if (!b) {
    b = el('div'); b.id = 'boltv-itembar';
    var back = el('button', '', BACK); back.type = 'button'; back.setAttribute('aria-label', T.back || 'Back');
    back.onclick = function () { if (app && app.back) app.back(); else history.back(); };
    var t = el('div', 't');
    var more = el('button', '', MORE); more.type = 'button'; more.setAttribute('aria-label', T.more || 'More');
    more.onclick = menu;
    b.appendChild(back); b.appendChild(t); b.appendChild(more);
    d.body.appendChild(b);
  }
  setText(b.querySelector('.t'), title());
  solid();
}
// The scroll listener stays when the site moves on to another page: only the item page looks for the photo
function solid() {
  var b = d.getElementById('boltv-itembar');
  if (!b || d.documentElement.getAttribute('data-boltv-page') !== 'item') return;
  var p = q('[class*="item-photos__container"]');
  var edge = p ? p.getBoundingClientRect().bottom : 0;
  b.classList.toggle('solid', edge < 220);
}

function dots() {
  var c = q('[class*="item-photos__container"]'), strip = c && q('[class*="item-photos"]:not([class*="container"])', c);
  if (!strip) return;
  var n = strip.querySelectorAll('[class*="item-photo--"]').length, box = q('.boltv-dots', c);
  if (n < 2) { if (box) box.remove(); return; }
  if (!box || box.children.length !== n) {
    if (!boltv.ready(c)) return;
    if (box) box.remove();
    box = el('div', 'boltv-dots');
    for (var i = 0; i < n; i++) box.appendChild(el('i'));
    c.appendChild(box);
  }
  var at = Math.round(strip.scrollLeft / (strip.clientWidth || 1));
  for (var k = 0; k < n; k++) box.children[k].className = k === at ? 'on' : '';
  if (!strip.__boltvDots) { strip.__boltvDots = 1; strip.addEventListener('scroll', dots, { passive: true }); }
}

function ask() {
  var card = q('[class*="item-page-sidebar-content"] > .web_ui__Card__card:has([data-testid="profile-username"])');
  var orig = q('[data-testid="ask-seller-button"]');
  var mine = card && q('.boltv-ask', card);
  if (!card || !orig) { if (mine) mine.remove(); return; }
  if (mine || !boltv.ready(card)) return;
  mine = orig.cloneNode(true);
  mine.removeAttribute('data-testid');
  mine.classList.add('boltv-ask');
  mine.addEventListener('click', function (e) { e.preventDefault(); e.stopPropagation(); orig.click(); });
  card.appendChild(mine);
}

function tabs() {
  var feed = q('[class*="item-feed"]');
  var h1 = q('[data-testid="item-page-other_user_items_header-plugin--title"]');
  var h2 = q('[data-testid="item-page-similar_items_header-plugin--title"]');
  var box = feed && q('.boltv-feedtabs', feed);
  if (!feed || !h1 || !h2) { if (box) box.remove(); d.documentElement.removeAttribute('data-boltv-feed'); return; }
  if (!box) {
    if (!boltv.ready(feed)) return;
    box = el('div', 'boltv-feedtabs');
    [['members', h1], ['similar', h2]].forEach(function (t) {
      var b = el('button'); b.type = 'button'; b.dataset.tab = t[0];
      b.onclick = function () {
        if (t[0] === 'similar') d.documentElement.setAttribute('data-boltv-feed', 'similar');
        else d.documentElement.removeAttribute('data-boltv-feed');
        mark(box);
      };
      box.appendChild(b);
    });
    feed.insertBefore(box, feed.firstChild);
  }
  setText(box.children[0], h1.textContent.trim());
  setText(box.children[1], h2.textContent.trim());
  mark(box);
}
function mark(box) {
  var on = d.documentElement.getAttribute('data-boltv-feed') === 'similar' ? 1 : 0;
  box.children[0].className = on ? '' : 'on';
  box.children[1].className = on ? 'on' : '';
}

function protects() {
  var row = q('[data-testid="item-sticky-buttons"]'),
    link = q('[data-testid="buyer-protection-information-block"] a, [data-testid="buyer-protection-information-block"] button');
  var mine = row && q('.boltv-protects', row);
  var no = !!row && !link && boltv.settled(); // then the room kept for the link goes (mod.css)
  if (no !== d.documentElement.hasAttribute('data-boltv-noprotects')) d.documentElement.toggleAttribute('data-boltv-noprotects', no);
  if (!row || !link) { if (mine) mine.remove(); return; }
  if (mine || !boltv.ready(row)) return;
  mine = el('button', 'boltv-protects'); mine.type = 'button';
  mine.textContent = T.protects || link.textContent;
  mine.onclick = function () { link.click(); };
  row.appendChild(mine);
}

// The site shows up to 5 photos, the last with "+ N" on it. The app shows them all: the others come
// from the page's own data (their full-size addresses), as more photos in the strip and the viewer.
var morePhotos = { key: null, urls: null };
function allPhotoUrls(want) {
  if (morePhotos.key === location.pathname) return morePhotos.urls;
  var h = d.documentElement.innerHTML, i = h.search(/\\?"photos\\?":\[/), ids = [], re = /\\?"id\\?":\\?"(\d\d_[0-9a-f]{5}_[A-Za-z0-9]+)/g, m;
  if (i < 0) return null;
  re.lastIndex = i;
  while (ids.length < want && (m = re.exec(h))) if (ids.indexOf(m[1]) < 0) ids.push(m[1]);
  var urls = [];
  for (var k = 0; k < ids.length; k++) {
    var u = new RegExp('https://[\\w.]+/t/' + ids[k] + '/f800/[^"\\\\\\s]+').exec(h);
    urls.push(u ? u[0].replace(/\\u0026/g, '&') : null);
  }
  morePhotos = { key: location.pathname, urls: urls, ids: ids };
  return urls;
}
function photos() {
  var c = q('[class*="item-photos__container"]'), strip = c && q('[class*="item-photos"]:not([class*="container"])', c);
  if (!strip) return;
  var figs = strip.querySelectorAll('[class*="item-photo--"]'), last = figs[figs.length - 1];
  var label = last && q('[data-testid$="--label"]', last), n = label && +((/\+\s*(\d+)/.exec(label.textContent) || [])[1]);
  if (!n || strip.querySelector('.boltv-more') || !boltv.ready(strip)) return;
  var urls = allPhotoUrls(figs.length + n);
  if (!urls) return;
  for (var k = figs.length; k < urls.length; k++) {
    if (!urls[k]) continue;
    var f = last.cloneNode(true), no = k + 1;
    f.classList.add('boltv-more');
    var lb = q('[data-testid$="--label"]', f);
    if (lb) lb.remove();
    var bt = q('[data-photoid]', f);
    if (bt) bt.setAttribute('data-photoid', morePhotos.ids[k]);
    var box = q('[data-testid^="item-photo-"]', f);
    if (box) { box.setAttribute('data-testid', 'item-photo-' + no); box.style.backgroundColor = ''; }
    var im = q('img', f);
    if (im) {
      im.removeAttribute('srcset'); im.removeAttribute('sizes');
      im.src = urls[k];
      im.setAttribute('data-testid', 'item-photo-' + no + '--img');
      im.alt = im.alt.replace(/\d+$/, no);
    }
    strip.appendChild(f);
  }
}

// The first photo comes first; once it is in, the others load at once (not only when swiped to)
function eager() {
  var c = q('[class*="item-photos__container"]'), imgs = c ? c.querySelectorAll('img') : [], first = imgs[0];
  if (!first) return;
  if (!(first.complete && first.naturalWidth)) {
    if (!first.__boltvEager) { first.__boltvEager = 1; first.addEventListener('load', eager, { once: true }); }
    return;
  }
  for (var i = 1; i < imgs.length; i++) if (imgs[i].loading === 'lazy') imgs[i].loading = 'eager';
}

function run() {
  d.documentElement.style.setProperty('--boltv-desc', JSON.stringify(T.description || 'Description'));
  bar();
  if (boltv.page !== 'item') return;
  eager(); photos(); dots(); ask(); tabs(); protects();
}
window.__boltvItemPage = run;
run();
boltv.once('item-page', function () {
  if (boltv.onBack) boltv.onBack(function () {
    if (!d.getElementById('boltv-itemmenu')) return false;
    closeMenu();
    return true;
  });
  var timer = 0;
  new MutationObserver(function () {
    if (timer) return;
    timer = setTimeout(function () { timer = 0; window.__boltvItemPage(); }, 120);
  }).observe(d.body || d.documentElement, { childList: true, subtree: true });
  window.addEventListener('scroll', solid, { passive: true });
});
