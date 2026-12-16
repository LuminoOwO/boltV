// Search results like the app: Back beside the search field, and quick filter chips that open the
// site's own filter list at that section (Size, Brand, ...). The chip names come from the filter list
// the last time it was open, so they follow the site's language.
var d = document, app = window.boltvApp, KEY = 'boltv-filter-rows';
var BACK = '<svg viewBox="0 0 24 24"><path fill="currentColor" d="M20 11.25H6.56l5.97-5.97-1.06-1.06L3.69 12l7.78 7.78 1.06-1.06-5.97-5.97H20z"/></svg>';
var search = boltv.page === 'search' || boltv.page === 'catalog';

function rows() { var m = d.querySelector('[data-testid="modal"]'); return m ? [].slice.call(m.querySelectorAll('.web_ui__Cell__navigating')) : []; }
function titleOf(r) { var t = r.querySelector('.web_ui__Cell__title'); return t ? t.textContent.trim() : ''; }
function names() {
  try { var a = JSON.parse(localStorage.getItem(KEY)); if (a && a.length) return a; } catch (e) { }
  return ['Size', 'Brand', 'Condition', 'Colour', 'Price'];
}
// remember the section names (all but "Sort by", "Category" and the last, rarer ones)
function learn() {
  var t = rows().map(titleOf).filter(Boolean);
  if (t.length >= 7) {
    var keep = t.slice(2, 7);
    if (JSON.stringify(keep) !== JSON.stringify(names())) { try { localStorage.setItem(KEY, JSON.stringify(keep)); } catch (e) { } chips(true); }
  }
}

function open(name) {
  var trig = d.querySelector('[data-testid="trigger"]');
  if (!trig) return;
  d.documentElement.classList.add('boltv-qopen');
  trig.click();
  var n = 0, t = setInterval(function () {
    var r = rows().filter(function (x) { return titleOf(x) === name; })[0];
    if (r || ++n > 30) {
      clearInterval(t);
      if (r) r.click();
      setTimeout(function () { d.documentElement.classList.remove('boltv-qopen'); }, 60);
    }
  }, 50);
}

function chips(force) {
  var trig = d.querySelector('[data-testid="trigger"]');
  var holder = trig && trig.parentElement, box = holder && holder.parentElement.querySelector('.boltv-qchips');
  if (!trig || !boltv.ready(holder.parentElement)) return;
  if (box && !force) return;
  if (box) box.remove();
  box = d.createElement('div'); box.className = 'boltv-qchips';
  names().forEach(function (n) {
    var b = d.createElement('button'); b.type = 'button'; b.textContent = n;
    b.onclick = function () { open(n); };
    box.appendChild(b);
  });
  holder.parentElement.insertBefore(box, holder.nextSibling);
}

function back() {
  var save = d.querySelector('.js-header-search [data-testid="catalog-search-save-button"]');
  var row = save && save.closest('.u-flexbox');
  var mine = d.querySelector('.boltv-sback');
  if (!search || !row) { if (mine) mine.remove(); return; }
  if (mine && mine.parentElement === row || !boltv.ready(row)) return;
  if (mine) mine.remove();
  mine = d.createElement('button'); mine.type = 'button'; mine.className = 'boltv-sback'; mine.innerHTML = BACK;
  mine.setAttribute('aria-label', (boltv.texts && boltv.texts.back) || 'Back');
  mine.onclick = function () { if (app && app.back) app.back(); else history.back(); };
  row.insertBefore(mine, row.firstChild);
}

function run() {
  search = boltv.page === 'search' || boltv.page === 'catalog';
  back();
  if (!search) return;
  chips(false);
  mark();
  learn();
}
// a chip whose filter is set (in the address) is shown as on, as in the app
var PARAM = { Size: /size_ids/, Brand: /brand_ids/, Condition: /status_ids/, Colour: /color_ids/, Price: /price_(from|to)=/ };
function mark() {
  var q = decodeURIComponent(location.search), bs = d.querySelectorAll('.boltv-qchips button');
  for (var i = 0; i < bs.length; i++) {
    var re = PARAM[bs[i].textContent], on = !!(re && re.test(q));
    if (bs[i].classList.contains('on') !== on) bs[i].classList.toggle('on', on);
  }
}
window.__boltvSearchPage = run;
run();
boltv.once('search-page', function () {
  var timer = 0;
  new MutationObserver(function () {
    if (timer) return;
    timer = setTimeout(function () { timer = 0; window.__boltvSearchPage(); }, 150);
  }).observe(d.body || d.documentElement, { childList: true, subtree: true });
});
