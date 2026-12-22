// Offline favourites: keeps every favourite on the phone (the list's summary, the item page's details
// and photos; the app stores them, see FavStore.java) and gives the favourites page filters like a
// search. Everything is fetched the way the site itself does it, slowly and only while boltV is open:
// the list now and then, then one item page about every 12 seconds. When Vinted answers "too many
// requests" or with its bot check, nothing is fetched for an hour, then two, up to six.
var app = window.boltvApp, d = document, S = boltv.settings || {};
if (!app || !app.favIndex) return;

var KEY = 'boltv-favs', LOCK = 'boltv-favs-lock', FILTER = 'boltv-favf', READY = 'boltv-favs-ready';
var SYNC_EVERY = 3 * 3600e3, GAP = 10e3, JITTER = 5e3, PAGE_GAP = 4e3;

function load(k, store) { try { return JSON.parse((store || localStorage).getItem(k)) || {}; } catch (e) { return {}; } }
function keep(k, v, store) { try { (store || localStorage).setItem(k, JSON.stringify(v)); } catch (e) { } }

// ---------- Reading pages ----------

// Next.js sends the page's data as strings in self.__next_f.push([1,"..."]) scripts
function flight(html) {
  var re = /self\.__next_f\.push\(\[1,("(?:[^"\\]|\\.)*")\]\)/g, m, out = [];
  while ((m = re.exec(html))) { try { out.push(JSON.parse(m[1])); } catch (e) { } }
  return out.join('');
}
// The JSON value that starts at s[i] ('[' or '{'), as text
function slice(s, i) {
  var depth = 0, str = false;
  for (var j = i; j < s.length; j++) {
    var c = s.charAt(j);
    if (str) { if (c === '\\') j++; else if (c === '"') str = false; continue; }
    if (c === '"') str = true;
    else if (c === '[' || c === '{') depth++;
    else if (c === ']' || c === '}') { if (--depth === 0) return s.slice(i, j + 1); }
  }
  return null;
}
// "$1ae" is a text sent apart: a row "1ae:T<length in bytes, hex>,<text>"
function ref(f, v) {
  var m = /^\$([0-9a-f]+)$/.exec(v);
  if (!m) return v;
  var k = f.indexOf('\n' + m[1] + ':T');
  if (k < 0) return '';
  var c = f.indexOf(',', k), n = parseInt(f.slice(k + m[1].length + 3, c), 16);
  var b = new TextEncoder().encode(f.slice(c + 1, c + 1 + n));
  return new TextDecoder().decode(b.slice(0, n));
}
function parseItem(html) { return parseFlight(flight(html)); }
// The page's own data, still in its scripts (the site empties self.__next_f once it has read it)
function pageFlight() {
  return flight([].map.call(document.scripts, function (x) { return /__next_f\.push/.test(x.textContent) ? x.textContent : ''; }).join('\n'));
}
// The item page open on screen: its data is already here (unless the site moved to it without
// loading it, then the scripts are another page's)
function parseLive(id) {
  var f = pageFlight();
  return f.indexOf('"item_id":"' + id + '"') >= 0 ? parseFlight(f) : null;
}
function parseFlight(f) {
  var k = f.indexOf('"plugins":[');
  if (k < 0) return null;
  var plugins; try { plugins = JSON.parse(slice(f, k + 10)); } catch (e) { return null; }
  var by = {}; plugins.forEach(function (p) { if (p && p.name) by[p.name] = p.data || {}; });
  var d = { attrs: {} };
  ((by.attributes || {}).attributes || []).forEach(function (a) {
    var v = a.data || a; d.attrs[a.code] = v.value != null ? String(v.value) : v.title;
  });
  d.title = (by.attributes || {}).title || (by.summary || {}).title;
  d.description = ref(f, (by.description || {}).description || '');
  var bk = f.indexOf('"breadcrumbs":[{"title"'), bc = [];
  if (bk >= 0) try { bc = JSON.parse(slice(f, bk + 14)); } catch (e) { }
  d.path = bc.map(function (b) { return b.title; }).filter(Boolean);
  var cm = /"catalog_id":(\d+)/.exec(JSON.stringify(by.breadcrumbs || {})) || /"catalog_id\\?":\\?"?(\d+)/.exec(f);
  if (cm) d.catalog = +cm[1];
  var ph = (by.photos || {}).photos;
  if (!ph) { var pk = f.indexOf('"photos":[{'); if (pk >= 0) try { ph = JSON.parse(slice(f, pk + 9)); } catch (e) { } }
  d.photos = (ph || []).map(function (p) { return p.url || p.full_size_url; }).filter(Boolean);
  var mo = by.make_offer || {};
  if (mo.price) d.price = mo.price;
  return d;
}

// ---------- The downloader (one per app, in whichever page is open) ----------

boltv.once('fav-offline', function () {
  var me = Math.random().toString(36).slice(2), need = null, needAt = 0, skip = {}, busy = false;

  function lead() { // one downloader for all open pages: the one that holds a fresh lock
    var l = load(LOCK), now = Date.now();
    if (l.id && l.id !== me && now - l.t < 20e3) return false;
    keep(LOCK, { id: me, t: now });
    return true;
  }
  function later(ms) { setTimeout(tick, ms); }
  function backoff(long) { // Vinted asked to slow down: an hour, doubling up to six (bot check: six)
    var st = load(KEY);
    st.wait = long ? 6 * 3600e3 : Math.min(6 * 3600e3, Math.max(3600e3, (st.wait || 0) * 2));
    st.until = Date.now() + st.wait;
    keep(KEY, st);
    console.log('boltV favourites: paused for ' + Math.round(st.wait / 60e3) + ' min');
  }
  function fine() { var st = load(KEY); if (st.wait) { delete st.wait; keep(KEY, st); } }
  function blocked(r, text) {
    if (r.status === 429 || r.status === 403) return true;
    return /captcha-delivery|geo\.captcha|datadome/i.test(text || '') && !/__next_f/.test(text || '');
  }

  // the signed-in member: from the page's session data (the last_user_id cookie is not it)
  function uid() {
    var m = /initialSessionData\\?":\{\\?"userId\\?":(\d+)/.exec([].map.call(d.scripts, function (x) { return x.textContent; }).join(''));
    if (m) { var st = load(KEY); if (st.uid !== m[1]) { st.uid = m[1]; keep(KEY, st); } return m[1]; }
    return load(KEY).uid;
  }

  function summary(it, i) {
    var ph = it.photo || {}, hr = ph.high_resolution || {};
    return {
      id: String(it.id), url: it.url, title: it.title || '', brand: it.brand_title || '', size: it.size_title || '',
      status: it.status || '', price: +(it.price && it.price.amount) || 0, cur: it.price && it.price.currency_code || '',
      total: +(it.total_item_price && it.total_item_price.amount) || 0, photo: ph.url || '', ts: hr.timestamp || 0,
      user: it.user && it.user.login || '', closed: !!it.is_closed, reserved: !!it.is_reserved, hidden: !!it.is_hidden,
      favs: it.favourite_count || 0, pos: i
    };
  }

  // The whole list, a page of 50 every few seconds, with the site's own request
  function sync() {
    var id = uid(), retry = function () { var st = load(KEY); st.sync = Date.now() - SYNC_EVERY + 600e3; delete st.soon; keep(KEY, st); };
    if (!id) { retry(); return Promise.resolve(); } // not signed in: try again in 10 minutes
    var all = [], page = 1;
    function next() {
      return fetch('/api/v2/users/' + id + '/items/favourites?page=' + page + '&per_page=50',
        { credentials: 'include', headers: { Accept: 'application/json' } }).then(function (r) {
        if (r.status === 429 || (r.status === 403 && !/json/.test(r.headers.get('content-type') || ''))) { backoff(false); return null; }
        if (!r.ok) { var st = load(KEY); delete st.uid; keep(KEY, st); return null; } // not this member's list
        return r.json().catch(function () { backoff(false); return null; }); // a bot check instead of data
      }).then(function (j) {
        if (!j || !j.items) return false;
        j.items.forEach(function (it) { all.push(summary(it, all.length)); });
        if (j.items.length < 50 || page >= 100) return true;
        page++;
        return new Promise(function (ok) { setTimeout(ok, PAGE_GAP); }).then(next);
      });
    }
    return next().then(function (complete) {
      if (complete === null || (!complete && !all.length)) { retry(); return; }
      need = JSON.parse(app.favSync(JSON.stringify(all), !!complete));
      var st = load(KEY); st.sync = Date.now(); st.n = all.length; delete st.soon; keep(KEY, st);
    });
  }

  // Which favourites still need their item page (first run in this page: from what is stored)
  function pending(idx) {
    var now = Date.now();
    return idx.filter(function (r) {
      return !r.gone && (!r.details || now - (r.details_at || 0) > 7 * 86400e3);
    }).map(function (r) { return r.id; });
  }

  function detail(id) {
    var rec = null, ready = load(READY);
    if (ready[id]) { // hearted on its item page: saved from that page, nothing to fetch
      app.favDetails(id, JSON.stringify(ready[id].rec));
      delete ready[id]; keep(READY, ready);
      return null;
    }
    return boltv.fetchPage('/items/' + id).then(function (r) {
      if (r.status === 404 || r.status === 410) { app.favDetails(id, '{"gone":true}'); return; }
      if (/session-refresh|\/member\/login|signup/.test(r.url)) { skip[id] = 1; return; } // signed out
      return r.text().then(function (html) {
        if (blocked(r, html)) { backoff(/captcha/i.test(html)); need.unshift(id); return; }
        if (!r.ok) { skip[id] = 1; return; }
        if (!/\/items\/\d+/.test(new URL(r.url).pathname)) { app.favDetails(id, '{"gone":true}'); return; }
        rec = parseItem(html);
        if (!rec) { skip[id] = 1; return; }
        rec.color = rec.attrs.color || '';
        app.favDetails(id, JSON.stringify(rec));
        fine();
      });
    }).catch(function () { skip[id] = 1; });
  }

  function tick() {
    if (busy) return;
    var st = load(KEY), now = Date.now();
    // when it may download: always (boltV closed too: FavJob runs this in a hidden page), while
    // boltV is open, or only on the favourites page
    var here = boltv.background || (!d.hidden && (S.when !== 'page' || /^\/member\/items\/favourite_list/.test(location.pathname)));
    if (!here || !lead()) return later(5e3);
    if (now < (st.until || 0)) return later(Math.min(60e3, st.until - now + 1e3));
    var wifi = S.wifi !== false && app.favMetered();
    if (!!st.metered !== wifi) { st.metered = wifi; keep(KEY, st); } // for the progress line
    if (wifi) return later(60e3);
    var due = !st.sync || now - st.sync > SYNC_EVERY || (st.soon && now >= st.soon);
    var job = null;
    if (!due && (!need || !need.length) && now - needAt > 60e3) { // what is still missing, from what is stored
      needAt = now;
      var idx = JSON.parse(app.favIndex());
      if (st.n && !idx.length) due = true; // the saved favourites were deleted: read the list again
      else need = pending(idx);
    }
    if (due) job = sync();
    else {
      need = need || [];
      while (need.length && (skip[need[0]] || !app.favHas(need[0]))) need.shift(); // deleted meanwhile: not fetched
      while (need.length && !job && load(READY)[need[0]]) detail(need.shift()); // no request: at once
      if (need.length) job = detail(need.shift());
    }
    if (!job) return later(need && need.length ? 1e3 : 30e3);
    busy = true;
    job.catch(function () { }).then(function () {
      busy = false;
      var gap = GAP + Math.random() * JITTER, st = load(KEY);
      if (need && need.length && load(READY)[need[0]]) gap = 500; // saved from its page: no request, no wait
      st.next = Date.now() + gap; keep(KEY, st); // for the progress line
      later(gap);
    });
  }

  // A heart tapped anywhere: the list changed, read it again soon (not more than once a minute)
  d.addEventListener('click', function (e) {
    var t = e.target;
    if (!t.closest || !t.closest('[data-testid$="--favourite"], [data-testid*="favourite-button"], [data-testid="item-favourite"]')) return;
    var st = load(KEY);
    st.soon = Math.max(Date.now() + 5e3, (st.sync || 0) + 60e3);
    keep(KEY, st);
    // on its item page: keep the page's details now, so the item needs no request of its own
    var m = /^\/items\/(\d+)/.exec(location.pathname);
    if (!m) return;
    var rec = parseLive(m[1]);
    if (!rec) return;
    rec.color = rec.attrs.color || '';
    var ready = load(READY), now = Date.now();
    Object.keys(ready).forEach(function (k) { if (now - ready[k].at > 3600e3) delete ready[k]; });
    ready[m[1]] = { at: now, rec: rec };
    keep(READY, ready);
  }, true);
  d.addEventListener('visibilitychange', function () { if (!d.hidden) { var l = load(LOCK); if (l.id === me) keep(LOCK, { id: me, t: Date.now() }); } });
  later(3e3);
  setInterval(function () { var l = load(LOCK); if (l.id === me && !d.hidden) keep(LOCK, { id: me, t: Date.now() }); }, 5e3);
});

// ---------- The favourites page: filters like a search ----------

var onPage = /^\/member\/items\/favourite_list/.test(location.pathname);
d.documentElement.classList.toggle('boltv-favpage', onPage);
if (!onPage) { d.documentElement.classList.remove('boltv-favf'); return; }

var CLOSE = '<svg viewBox="0 0 24 24"><path fill="currentColor" d="M18.53 6.53l-1.06-1.06L12 10.94 6.53 5.47 5.47 6.53 10.94 12l-5.47 5.47 1.06 1.06L12 13.06l5.47 5.47 1.06-1.06L13.06 12z"/></svg>';
var BACK = '<svg viewBox="0 0 24 24"><path fill="currentColor" d="M20 11.25H6.56l5.97-5.97-1.06-1.06L3.69 12l7.78 7.78 1.06-1.06-5.97-5.97H20z"/></svg>';
var CHEV = '<svg viewBox="0 0 24 24"><path fill="currentColor" d="M9.53 18.53l-1.06-1.06L13.94 12 8.47 6.53l1.06-1.06L16.06 12z"/></svg>';
var TUNE = '<svg viewBox="0 0 24 24"><path fill="currentColor" d="M3 6.25h9.1a3 3 0 0 1 5.8 0H21v1.5h-3.1a3 3 0 0 1-5.8 0H3zm12 2.25a1.5 1.5 0 1 0 0-3 1.5 1.5 0 0 0 0 3zM3 16.25h3.1a3 3 0 0 1 5.8 0H21v1.5h-9.1a3 3 0 0 1-5.8 0H3zm6 2.25a1.5 1.5 0 1 0 0-3 1.5 1.5 0 0 0 0 3z"/></svg>';

var SORTS = [['fav', 'Recently favourited'], ['new', 'Newest first'], ['low', 'Price: low to high'], ['high', 'Price: high to low']];
// the lists: title, what a favourite has for it (one or more values)
var LISTS = [
  ['cat', 'Category', function (r) { var p = r.details && r.details.path || []; return p.length ? [p.slice(0, 2).join(' › ')] : []; }],
  ['size', 'Size', function (r) { return r.size ? [r.size] : []; }],
  ['brand', 'Brand', function (r) { return r.brand ? [r.brand] : []; }],
  ['status', 'Condition', function (r) { return r.status ? [r.status] : []; }],
  ['color', 'Colour', function (r) { return (r.details && r.details.color || '').split(/,\s*/).filter(Boolean); }]
];

var F = window.__boltvFav || (window.__boltvFav = { f: load(FILTER, sessionStorage), all: null, at: 0 });
function items() { // what the app stored, read again at most every few seconds
  if (!F.all || Date.now() - F.at > 5e3) { try { F.all = JSON.parse(app.favIndex()); } catch (e) { F.all = []; } F.at = Date.now(); }
  return F.all;
}
function save() { keep(FILTER, F.f, sessionStorage); }
function active() { var f = F.f; return !!(f.q || (f.sort && f.sort !== 'fav') || f.min || f.max || f.avail || LISTS.some(function (l) { return (f[l[0]] || []).length; })); }
function gone(r) { return r.gone || r.closed || r.hidden; }

function match(r, f, but) {
  if (f.avail && (gone(r) || r.reserved)) return false;
  if (f.min && r.price < +f.min) return false;
  if (f.max && r.price > +f.max) return false;
  for (var i = 0; i < LISTS.length; i++) {
    var l = LISTS[i], want = f[l[0]] || [];
    if (l[0] === but || !want.length) continue;
    if (!l[2](r).some(function (v) { return want.indexOf(v) >= 0; })) return false;
  }
  if (f.q) {
    var t = [r.title, r.brand, r.size, r.status, r.details && r.details.description, r.details && (r.details.path || []).join(' ')].join(' ').toLowerCase();
    if (!f.q.toLowerCase().split(/\s+/).every(function (w) { return t.indexOf(w) >= 0; })) return false;
  }
  return true;
}
function results(f) {
  var l = items().filter(function (r) { return match(r, f); }), s = f.sort || 'fav';
  if (s === 'new') l.sort(function (a, b) { return b.ts - a.ts; });
  else if (s === 'low') l.sort(function (a, b) { return a.price - b.price; });
  else if (s === 'high') l.sort(function (a, b) { return b.price - a.price; });
  return l;
}
// the values of a list with their counts, given the other filters
function values(key, f) {
  var l = LISTS.filter(function (x) { return x[0] === key; })[0], n = {};
  items().forEach(function (r) { if (match(r, f, key)) l[2](r).forEach(function (v) { n[v] = (n[v] || 0) + 1; }); });
  (f[key] || []).forEach(function (v) { if (!n[v]) n[v] = 0; });
  return Object.keys(n).sort(function (a, b) { return n[b] - n[a] || a.localeCompare(b); }).map(function (v) { return [v, n[v]]; });
}
function money(r, v) {
  try { return new Intl.NumberFormat(d.documentElement.lang || undefined, { style: 'currency', currency: r.cur || 'EUR' }).format(v); }
  catch (e) { return v.toFixed(2) + ' ' + (r.cur || ''); }
}
function el(tag, cls, html) { var e = d.createElement(tag); if (cls) e.className = cls; if (html != null) e.innerHTML = html; return e; }
function text(tag, cls, t) { var e = el(tag, cls); e.textContent = t; return e; }
function summaryOf(key) {
  var f = F.f;
  if (key === 'sort') return f.sort && f.sort !== 'fav' ? SORTS.filter(function (s) { return s[0] === f.sort; })[0][1] : '';
  if (key === 'price') return f.min || f.max ? (f.min || '0') + '–' + (f.max || '…') : '';
  if (key === 'avail') return f.avail ? 'Available' : '';
  var v = f[key] || [];
  return v.length > 1 ? v[0] + ' +' + (v.length - 1) : v[0] || '';
}

// ----- the bar above the list: search field and chips -----
function bar(box) {
  var b = el('div', 'boltv-fbar'), q = el('input', 'boltv-fq');
  q.type = 'search'; q.placeholder = 'Search favourites'; q.value = F.f.q || '';
  q.oninput = function () { F.f.q = q.value.trim(); save(); show(); };
  q.onkeydown = function (e) { if (e.key === 'Enter') q.blur(); };
  var chips = el('div', 'boltv-fchips');
  [['all', 'Filters'], ['sort', 'Sort'], ['cat', 'Category'], ['size', 'Size'], ['brand', 'Brand'], ['status', 'Condition'], ['color', 'Colour'], ['price', 'Price'], ['avail', 'Available']].forEach(function (c) {
    var x = el('button', 'boltv-fchip'); x.type = 'button'; x.setAttribute('data-k', c[0]);
    x.innerHTML = c[0] === 'all' ? TUNE : '';
    x.appendChild(text('span', '', c[1])); x.setAttribute('data-t', c[1]);
    x.onclick = function () {
      if (c[0] === 'avail') { F.f.avail = !F.f.avail; save(); show(); return; }
      sheet(c[0] === 'all' ? null : c[0]);
    };
    chips.appendChild(x);
  });
  b.appendChild(q); b.appendChild(chips);
  b.appendChild(el('div', 'boltv-fnote'));
  box.parentNode.insertBefore(b, box);
  return b;
}

// ----- progress: how many are saved, and what the downloader waits for -----
function progress(b) {
  var p = b.querySelector('.boltv-fprog');
  if (S.progress === false) { if (p) p.remove(); return; }
  var all = items(), done = all.filter(function (r) { return r.details || r.gone; }).length;
  var st = load(KEY), now = Date.now(), line;
  if (!st.sync) line = 'Reading your favourites…';
  else if (done >= all.length) { if (p) p.remove(); return; }
  else {
    var wait = '';
    if (now < (st.until || 0)) wait = 'paused until ' + new Date(st.until).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) + ', Vinted asked boltV to slow down';
    else if (st.metered) wait = 'waiting for Wi-Fi';
    else if (st.next > now) wait = 'next in ' + Math.ceil((st.next - now) / 1e3) + ' s';
    line = 'Saving favourites on this phone: ' + done + ' of ' + all.length + (wait ? ' · ' + wait : '');
  }
  if (!p) {
    p = el('div', 'boltv-fprog', '<span></span><i><b></b></i>');
    b.insertBefore(p, b.querySelector('.boltv-fnote'));
  }
  p.firstChild.textContent = line;
  p.querySelector('b').style.width = (all.length ? Math.round(done * 100 / all.length) : 0) + '%';
}

// ----- the result list (own cards from what is stored) -----
function card(r) {
  var a = el('a', 'boltv-fcard' + (gone(r) ? ' sold' : r.reserved ? ' res' : ''));
  a.href = r.url;
  var ph = el('div', 'boltv-fph');
  if (r.photo) { var im = el('img'); im.loading = 'lazy'; im.alt = ''; im.src = r.photo; ph.appendChild(im); }
  if (gone(r) || r.reserved) ph.appendChild(text('span', 'boltv-ftag', gone(r) ? 'Sold' : 'Reserved'));
  a.appendChild(ph);
  a.appendChild(text('div', 'boltv-fb', r.brand || r.title));
  var sub = [r.size, r.status].filter(Boolean).join(' · ');
  if (sub) a.appendChild(text('div', 'boltv-fs', sub));
  a.appendChild(text('div', 'boltv-fp', money(r, r.price)));
  if (r.total > r.price) a.appendChild(text('div', 'boltv-ft', money(r, r.total) + ' incl.'));
  return a;
}
function show() {
  var b = d.querySelector('.boltv-fbar');
  if (!b) return;
  var on = active(), h = d.documentElement, grid = b.parentNode.querySelector('.boltv-fgrid');
  h.classList.toggle('boltv-favf', on);
  [].forEach.call(b.querySelectorAll('.boltv-fchip'), function (c) {
    var k = c.getAttribute('data-k'), s = k === 'all' ? '' : summaryOf(k);
    c.classList.toggle('on', k === 'all' ? on : !!s);
    if (k !== 'all' && k !== 'avail') c.lastChild.textContent = s || c.getAttribute('data-t');
  });
  var all = items(), note = b.querySelector('.boltv-fnote');
  if (!on) { if (grid) grid.remove(); note.textContent = ''; return; }
  var l = results(F.f), missing = all.filter(function (r) { return !r.details && !r.gone; }).length;
  note.textContent = l.length + ' of ' + all.length + (missing ? ' · ' + missing + ' still being saved, so some filters miss them' : '');
  if (!grid) { grid = el('div', 'boltv-fgrid'); b.parentNode.insertBefore(grid, b.nextSibling); }
  grid.textContent = '';
  l.forEach(function (r) { grid.appendChild(card(r)); });
}

// ----- the filter sheet, built like the site's own -----
// Back closes the sheet (registered once per page)
if (boltv.onBack && !window.__boltvFavBack) {
  window.__boltvFavBack = 1;
  boltv.onBack(function () {
    var s = document.getElementById('boltv-fsheet');
    if (!s) return false;
    s.remove();
    document.documentElement.classList.remove('boltv-fsheet-open');
    return true;
  });
}
function sheet(page) {
  var s = d.getElementById('boltv-fsheet');
  if (!s) { s = el('div'); s.id = 'boltv-fsheet'; d.body.appendChild(s); }
  d.documentElement.classList.add('boltv-fsheet-open');
  var f = F.f, draft = JSON.parse(JSON.stringify(f));
  function close() { s.remove(); d.documentElement.classList.remove('boltv-fsheet-open'); }
  function apply() { F.f = draft; save(); close(); show(); }
  function head(title, left, leftAct, right, rightAct) {
    var h = el('div', 'boltv-fhead');
    var l = el('button', 'boltv-ficon', left); l.type = 'button'; l.onclick = leftAct; l.setAttribute('aria-label', left === CLOSE ? 'Close filters' : 'Back');
    h.appendChild(l); h.appendChild(text('div', 'boltv-ftitle', title));
    var r = text('button', 'boltv-flink', right); r.type = 'button'; r.onclick = rightAct; h.appendChild(r);
    return h;
  }
  function foot() {
    var n = results(draft).length, b = text('button', 'boltv-fshow', 'Show ' + n + ' result' + (n === 1 ? '' : 's'));
    b.type = 'button'; b.onclick = apply;
    var w = el('div', 'boltv-ffoot'); w.appendChild(b); return w;
  }
  function row(title, value, act, none) {
    var r = el('button', 'boltv-frow'); r.type = 'button';
    r.appendChild(text('span', 'boltv-frt', title));
    if (value != null) r.appendChild(text('span', 'boltv-frv' + (value ? ' on' : ''), value || none || 'All'));
    r.insertAdjacentHTML('beforeend', '<i>' + CHEV + '</i>');
    r.onclick = act; return r;
  }
  function check(title, count, on, radio, act) {
    var r = el('label', 'boltv-fcheck');
    var i = el('input'); i.type = radio ? 'radio' : 'checkbox'; i.name = 'boltv-f'; i.checked = on; i.onchange = act;
    r.appendChild(text('span', 'boltv-frt', title));
    if (count != null) r.appendChild(text('span', 'boltv-fcount', String(count)));
    r.appendChild(i); return r;
  }
  function draw(at, keepFind) {
    var body = el('div', 'boltv-fbody'), back = function () { if (page) draw(null); };
    var main = !at, again = function () { draw(at, true); };
    s.textContent = '';
    if (main) {
      s.appendChild(head('Filter', CLOSE, close, 'Clear all', function () { draft = { q: draft.q }; draw(null); }));
      var was = F.f; F.f = draft;
      body.appendChild(row('Sort by', summaryOf('sort'), function () { draw('sort'); }, SORTS[0][1]));
      LISTS.forEach(function (l) { body.appendChild(row(l[1], summaryOf(l[0]), function () { draw(l[0]); })); });
      body.appendChild(row('Price', summaryOf('price'), function () { draw('price'); }));
      body.appendChild(check('Only available items', null, !!draft.avail, false, function () { draft.avail = this.checked || undefined; draw(null); }));
      F.f = was;
    } else {
      var title = at === 'sort' ? 'Sort by' : at === 'price' ? 'Price' : LISTS.filter(function (l) { return l[0] === at; })[0][1];
      var toMain = page ? close : function () { draw(null); };
      s.appendChild(head(title, page ? CLOSE : BACK, toMain, 'Clear', function () {
        if (at === 'sort') delete draft.sort; else if (at === 'price') { delete draft.min; delete draft.max; } else delete draft[at];
        draw(at);
      }));
      if (at === 'sort') SORTS.forEach(function (o) {
        body.appendChild(check(o[1], null, (draft.sort || 'fav') === o[0], true, function () { draft.sort = o[0]; draw(at); }));
      });
      else if (at === 'price') {
        var p = el('div', 'boltv-fprice');
        ['min', 'max'].forEach(function (k) {
          var i = el('input'); i.type = 'number'; i.inputMode = 'decimal'; i.min = '0'; i.placeholder = k === 'min' ? 'From' : 'To';
          i.value = draft[k] || '';
          i.oninput = function () { if (i.value) draft[k] = i.value; else delete draft[k]; s.querySelector('.boltv-fshow').textContent = foot().firstChild.textContent; };
          p.appendChild(i);
        });
        body.appendChild(p);
      } else {
        var vals = values(at, draft), find = null;
        if (vals.length > 8) {
          find = el('input', 'boltv-ffind'); find.type = 'search'; find.placeholder = 'Search ' + title.toLowerCase();
          find.value = s.__find || '';
          find.oninput = function () { s.__find = find.value; again(); var x = s.querySelector('.boltv-ffind'); x.focus(); x.setSelectionRange(x.value.length, x.value.length); };
          body.appendChild(find);
        }
        var want = (s.__find || '').toLowerCase();
        vals.forEach(function (v) {
          if (want && v[0].toLowerCase().indexOf(want) < 0) return;
          var on = (draft[at] || []).indexOf(v[0]) >= 0;
          body.appendChild(check(v[0], v[1], on, false, function () {
            var l = (draft[at] || []).filter(function (x) { return x !== v[0]; });
            if (this.checked) l.push(v[0]);
            if (l.length) draft[at] = l; else delete draft[at];
            again();
          }));
        });
        if (!vals.length) body.appendChild(text('div', 'boltv-fempty', 'Nothing saved for this yet'));
      }
      if (!keepFind) s.__find = '';
    }
    s.appendChild(body); s.appendChild(foot());
  }
  s.__find = '';
  draw(page);
}

// the site's list (its class names carry a build prefix: "HmDNda_feed-grid")
var grid = [].filter.call(d.querySelectorAll('[class*="feed-grid"]'), function (e) {
  return [].some.call(e.classList, function (c) { return /(^|_)feed-grid$/.test(c); });
})[0], box = grid && grid.parentElement;
if (!box || !boltv.ready(box.parentElement)) return;
var b = box.parentNode.querySelector('.boltv-fbar');
if (!b) { b = bar(box); show(); }
progress(b);
if (!F.tick) F.tick = setInterval(function () { // the line counts down; read again every 5 s
  var x = d.querySelector('.boltv-fbar');
  if (x && !d.hidden) progress(x);
}, 1e3);
