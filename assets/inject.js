// Vinted Lite: runs on every page commit, load and history update; must stay idempotent.
// MainActivity fills in the CSS, DARK and CONSENT placeholders (double-underscore names) before running it.
(function () {
  var d = document, h = d.documentElement;
  if (!h) return;

  var el = d.getElementById('vlite-style');
  if (!el) {
    el = d.createElement('style');
    el.id = 'vlite-style';
    el.textContent = __CSS__;
  }
  if (!el.isConnected) (d.head || h).appendChild(el);
  h.classList.add('vlite');

  // Page kind for CSS (html[data-vlite-page=...]); refreshed on every run, including history updates.
  var path = location.pathname, page = 'other';
  if (path === '/' || path === '') page = 'home';
  else if (/^\/items\/new/.test(path)) page = 'sell';
  else if (/^\/items\/\d+/.test(path)) page = 'item';
  else if (/^\/catalog/.test(path)) page = 'catalog';
  else if (/^\/inbox/.test(path)) page = 'inbox';
  else if (/^\/member\/notifications/.test(path)) page = 'notifications';
  else if (/^\/member\/\d+/.test(path)) page = 'member';
  else if (/^\/settings/.test(path)) page = 'settings';
  if (h.getAttribute('data-vlite-page') !== page) h.setAttribute('data-vlite-page', page);

  // The site ships a complete [data-theme=dark] token theme; switch it on with the system theme.
  if (__DARK__ && h.getAttribute('data-theme') !== 'dark') h.setAttribute('data-theme', 'dark');
  if (__DARK__ && !window.__vliteTheme && window.MutationObserver) {
    window.__vliteTheme = 1;
    new MutationObserver(function () {
      if (h.getAttribute('data-theme') !== 'dark') h.setAttribute('data-theme', 'dark');
    }).observe(h, { attributes: true, attributeFilter: ['data-theme'] });
  }

  // Cookie consent: choose "necessary only" automatically (opt-in setting, on by default).
  // The banner is hidden while this runs; the preference center stays reachable later.
  if (__CONSENT__ && !window.__vliteConsent && d.cookie.indexOf('OptanonAlertBoxClosed') < 0) {
    window.__vliteConsent = 1;
    h.classList.add('vlite-consent');
    var n = 0, t = setInterval(function () {
      var b = d.getElementById('onetrust-reject-all-handler');
      if (b) b.click();
      if (b || ++n > 40 || d.cookie.indexOf('OptanonAlertBoxClosed') >= 0) {
        clearInterval(t);
        setTimeout(function () { h.classList.remove('vlite-consent'); }, 600);
      }
    }, 250);
  }
})();
