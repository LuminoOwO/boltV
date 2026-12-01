// Vinted Lite - runs after every page load / navigation. __CSS__ is replaced by the app with inject.css.
(function () {
  var id = 'vlite-style';
  var el = document.getElementById(id);
  if (!el) {
    el = document.createElement('style');
    el.id = id;
    (document.head || document.documentElement).appendChild(el);
  }
  el.textContent = __CSS__;
  document.documentElement.classList.add('vlite');

  // DOM restructuring goes here (only where CSS alone is not enough).
})();
