// Keyword mute: hides item cards whose title or brand contains a muted word (settings: mod.json).
// The title is in the card's link text (",,<title>, brand: <brand>, ..."); the brand is the card's
// first line.
var S = boltv.settings || {}, d = document;
var page = boltv.page;
var where = page === 'home' ? S.home !== false
  : (page === 'search' || page === 'catalog') ? S.search !== false : S.other !== false;

function esc(s) { return s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'); }
var rules = (S.words || []).map(function (w) {
  w = String(w).trim();
  if (!w) return null;
  var prefix = /\*$/.test(w), core = esc(w.replace(/\*+$/, ''));
  try {
    return { w: w, re: new RegExp('(^|[^\\p{L}\\p{N}])' + core + (prefix ? '' : '(?=$|[^\\p{L}\\p{N}])'), 'iu') };
  } catch (e) { return null; }
}).filter(Boolean);

function textOf(card) {
  var a = card.querySelector('a[href*="/items/"]');
  var t = card.querySelector('[data-testid$="description-title"]');
  // the link's label starts with the title, then ", brand: ..." (and condition, size, price)
  var label = a ? (a.getAttribute('title') || a.textContent || '') : '';
  label = label.replace(/^[\s,]+/, '').split(/,\s*[^,]{2,20}:\s/)[0];
  return label + ' \n ' + (t ? t.textContent : '');
}

function scan() {
  var mode = S.hidden === 'fade' ? 'boltv-mute-faded' : 'boltv-mute-hidden';
  var other = mode === 'boltv-mute-faded' ? 'boltv-mute-hidden' : 'boltv-mute-faded';
  var cards = d.querySelectorAll('[class*="new-item-box__container"]');
  for (var i = 0; i < cards.length; i++) {
    var cell = cards[i].closest('[data-testid="grid-item"]') || cards[i].closest('[class*="item-view-items__item"]') || cards[i];
    var hit = null;
    if (where && rules.length) {
      var text = textOf(cards[i]);
      for (var k = 0; k < rules.length && !hit; k++) if (rules[k].re.test(text)) hit = rules[k].w;
    }
    cell.classList.remove(other);
    cell.classList.toggle(mode, !!hit);
    if (hit) cell.setAttribute('data-boltv-muted', hit); else cell.removeAttribute('data-boltv-muted');
  }
}
window.__boltvMuteScan = scan;
scan();
boltv.once('keyword-mute', function () {
  var timer = 0;
  new MutationObserver(function () {
    if (timer) return;
    timer = setTimeout(function () { timer = 0; window.__boltvMuteScan(); }, 120);
  }).observe(d.body || d.documentElement, { childList: true, subtree: true });
});
