// A title bar with Back on pages the app shows that way (not Home, search, item, sell or inbox pages).
var d = document, h = d.documentElement, app = window.boltvApp;
var BACK = '<svg viewBox="0 0 24 24"><path fill="none" stroke="currentColor" stroke-width="1.5" d="M20.5 12H3.75M10.75 5l-7 7 7 7"/></svg>';
var CHECK = '<svg viewBox="0 0 24 24"><path fill="none" stroke="currentColor" stroke-width="1.5" d="M4.5 12.5l5 5 10-11"/></svg>';
var SAVE = '[data-testid$="settings--save-button"]';
var OWN = { home: 1, search: 1, catalog: 1, item: 1, sell: 1, inbox: 1, notifications: 1 };

function title() {
  // the site's settings pages: the app's names ("Postage", not the tab title "My Settings")
  var t = boltv.texts && boltv.texts.titles && boltv.texts.titles[location.pathname.replace(/\/$/, '')];
  return t || d.title.replace(/\s*[|·–-]\s*Vinted\s*$/i, '');
}
function run() {
  var on = !OWN[boltv.page] && !!d.body, bar = d.getElementById('boltv-pagebar');
  h.classList.toggle('boltv-titled', on);
  if (!on) { if (bar) bar.remove(); return; }
  if (!bar) {
    bar = d.createElement('div'); bar.id = 'boltv-pagebar';
    var b = d.createElement('button'); b.type = 'button'; b.innerHTML = BACK;
    b.setAttribute('aria-label', (boltv.texts && boltv.texts.back) || 'Back');
    b.onclick = function () { if (app && app.back) app.back(); else history.back(); };
    var t = d.createElement('div'); t.className = 't';
    bar.appendChild(b); bar.appendChild(t); d.body.appendChild(bar);
  }
  var t2 = title(), el = bar.querySelector('.t');
  if (el.textContent !== t2) el.textContent = t2;
  // settings pages that save (profile, account): the app's check mark in the bar, for the page's Save
  var save = boltv.page === 'settings' && d.querySelector(SAVE), ok = bar.querySelector('.ok');
  if (save && !ok) {
    ok = d.createElement('button'); ok.type = 'button'; ok.className = 'ok'; ok.innerHTML = CHECK;
    ok.setAttribute('aria-label', save.textContent.trim() || 'Save');
    ok.onclick = function () { var s = d.querySelector(SAVE); if (s) s.click(); };
    bar.appendChild(ok);
  } else if (!save && ok) ok.remove();
  // a logo-only header row under the bar (e.g. checkout): the bar replaces it
  var hs = d.querySelectorAll('header');
  for (var i = 0; i < hs.length; i++) {
    var hd = hs[i];
    if (hd.style.display === 'none' || hd.querySelector('input, button') || hd.innerText.trim()) continue;
    if (hd.getBoundingClientRect().top < 120 && hd.querySelector('svg, img')) hd.style.display = 'none';
  }
  // the page's own heading repeats the bar's title
  var h1 = d.querySelector('#content h1');
  if (h1 && h1.textContent.trim() === t2 && h1.style.display !== 'none') h1.style.display = 'none';
  // on a settings page, a group that holds only a heading with the bar's title ("Privacy settings")
  if (boltv.page === 'settings') {
    var hs2 = d.querySelectorAll('nav[class*="_sidebar"] ~ div > .web_ui__Cell__cell h2');
    for (var j = 0; j < hs2.length; j++) {
      var cell = hs2[j].closest('.web_ui__Cell__cell');
      if (hs2[j].textContent.trim().toLowerCase() === t2.toLowerCase() && cell.textContent.trim() === hs2[j].textContent.trim())
        cell.style.display = 'none';
    }
  }
}
// Settings → Language opens Edit profile here: its Language field, in view and focused
function language() {
  if (location.hash !== '#boltv-language') return;
  var sel = d.getElementById('language');
  if (!sel || sel.dataset.boltvShown) return;
  sel.dataset.boltvShown = '1';
  sel.scrollIntoView({ block: 'center' });
  sel.focus({ preventScroll: true });
}
window.__boltvPageBar = function () { run(); language(); };
window.__boltvPageBar();
boltv.once('app-look', function () {
  // the title changes after soft navigation
  var tt = d.querySelector('title');
  new MutationObserver(function () { window.__boltvPageBar(); })
    .observe(tt || d.head, { childList: true, subtree: true, characterData: true });
  // headers can come in after the first pass (logo-only row under the bar)
  var q = 0;
  new MutationObserver(function () {
    if (q) return;
    q = setTimeout(function () { q = 0; window.__boltvPageBar(); }, 300);
  }).observe(d.body || h, { childList: true, subtree: true });
});
