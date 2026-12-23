// Animations: the page's part (the app does the loading outlines, slides, tab fades and icon
// bounce). Only Web Animations from script: nothing of the site's own CSS is touched, and if
// anything goes wrong the page just looks as it would without.
var S = boltv.settings || {}, d = document;
var on = function (k) { return S[k] !== false && S[k] !== 'false'; };

boltv.once('animations', function () {
  if (!Element.prototype.animate) return;
  var shown = function () { return boltv.builtSent && performance.now() - (boltv.builtAt || 0) > 150; };

  // A photo that arrives once the page is on screen fades in (not the ones there from the start)
  if (on('photos')) d.addEventListener('load', function (e) {
    var i = e.target;
    if (!i || i.tagName !== 'IMG' || !shown()) return;
    var r = i.getBoundingClientRect();
    if (r.width < 48 || r.height < 48 || r.bottom < 0 || r.top > innerHeight) return;
    i.animate([{ opacity: 0 }, { opacity: 1 }], { duration: 260, easing: 'ease-out' });
  }, true);

  // Items, buttons and chips give a little under the finger. A short wait first: a finger that
  // goes on to scroll (pointercancel) never presses anything.
  if (on('press')) {
    var el = null, anim = null, timer = 0, waiting = null;
    var depth = function (t) { return t.matches('[data-testid="grid-item"]') ? 0.97 : 0.94; };
    var target = function (t) {
      var e = t && t.closest && t.closest('[data-testid="grid-item"], button, [role="button"], [class*="Chip__chip"], [data-testid="item-sticky-buttons"] a');
      if (!e) return null;
      var r = e.getBoundingClientRect();
      if (!r.width || r.width * r.height > innerWidth * innerHeight * 0.5) return null; // a whole-screen wrapper
      return e;
    };
    var release = function (e) {
      clearTimeout(timer);
      // a quick tap, over before the wait: a whole press, down and up again
      if (waiting && e && e.type === 'pointerup') {
        var k = String(depth(waiting));
        waiting.animate([{ scale: '1' }, { scale: k, offset: 0.4 }, { scale: '1' }], { duration: 220, easing: 'ease-out' });
      }
      waiting = null;
      if (anim && el) {
        var a = anim;
        a.pause();
        var at = a.effect.getComputedTiming().progress || 0;
        a.cancel();
        // back from where it got to
        el.animate([{ scale: String(1 - (1 - el.__boltvScale) * at) }, { scale: '1' }], { duration: 160, easing: 'ease-out' });
      }
      el = anim = null;
    };
    d.addEventListener('pointerdown', function (e) {
      release();
      if (!e.isPrimary) return;
      var t = target(e.target);
      if (!t) return;
      waiting = t;
      timer = setTimeout(function () {
        waiting = null;
        el = t;
        el.__boltvScale = depth(t);
        anim = el.animate([{ scale: '1' }, { scale: String(el.__boltvScale) }], { duration: 120, easing: 'ease-out', fill: 'forwards' });
      }, 70);
    }, true);
    d.addEventListener('pointerup', release, true);
    d.addEventListener('pointercancel', release, true);
    addEventListener('scroll', function () { release(); }, true);
  }

  // The heart pops when an item goes into the favourites
  if (on('heart')) d.addEventListener('click', function (e) {
    var b = e.target && e.target.closest && e.target.closest('button[data-testid$="favourite"], [data-testid="favourite-button"], button[data-testid$="favourite-button"]');
    if (!b || b.getAttribute('aria-pressed') === 'true') return; // only adding
    var ic = b.querySelector('[class*="Icon__icon"], svg') || b;
    ic.animate([{ transform: 'scale(1)' }, { transform: 'scale(1.4)', offset: 0.35 }, { transform: 'scale(0.9)', offset: 0.7 }, { transform: 'scale(1)' }],
      { duration: 380, easing: 'ease-out' });
  }, true);
});
