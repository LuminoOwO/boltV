// A title bar with Back on pages the app shows that way (not Home, search, item, sell or inbox pages).
var d = document, h = d.documentElement, app = window.boltvApp;
var BACK = '<svg viewBox="0 0 24 24"><path fill="currentColor" d="M20 11.25H6.56l5.97-5.97-1.06-1.06L3.69 12l7.78 7.78 1.06-1.06-5.97-5.97H20z"/></svg>';
var OWN = { home: 1, search: 1, catalog: 1, item: 1, sell: 1, inbox: 1, notifications: 1 };

function title() { return d.title.replace(/\s*[|·–-]\s*Vinted\s*$/i, ''); }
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
}
window.__boltvPageBar = run;
run();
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
