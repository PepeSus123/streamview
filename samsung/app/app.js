/* StreamView by PepeSus fuer Samsung (Tizen). Bewusst nur ES5, damit es auch auf Geraeten von 2017 laeuft. */
(function () {
'use strict';
var VERSION = '0.9.0';
var WHITE = '#fff', ACC = '#f5871f', GREY = '#a0a0a0', PRIME = '#70ad11', SEL = '#0050ef', PROG = '#c3461b';
function $(i) { return document.getElementById(i); }
function now() { return Date.now() / 1000; }
function pad(n) { return (n < 10 ? '0' : '') + n; }
function clock(t) { var d = new Date(t * 1000); return pad(d.getHours()) + ':' + pad(d.getMinutes()); }
var DAYS = ['Sonntag', 'Montag', 'Dienstag', 'Mittwoch', 'Donnerstag', 'Freitag', 'Samstag'];
var MONTHS = ['Januar', 'Februar', 'März', 'April', 'Mai', 'Juni', 'Juli', 'August', 'September', 'Oktober', 'November', 'Dezember'];

// --- Protokoll fuer Testpersonen, Zugangsdaten werden unkenntlich gemacht
var logs = [];
function log(s) {
    s = String(s); store.servers.forEach(function (q) { [q.user, q.pass, encodeURIComponent(q.user), encodeURIComponent(q.pass)].forEach(function (z) { if (z && z.length > 2) s = s.split(z).join('***'); }); try { s = s.split(q.url.replace(/^https?:\/\//, '')).join('SERVER'); } catch (e) {} });
    s = s.replace(/https?:\/\/[^\s]+/g, 'ADRESSE');
    logs.push(clock(now()) + ':' + pad(new Date().getSeconds()) + '  ' + s); if (logs.length > 200) logs.shift();
}

// --- Speicher
var placed = null;
var store = { servers: [], active: 0, id: 1 };
function save() { placed = null; try { localStorage.setItem('sv', JSON.stringify(store)); } catch (e) {} }
try { var o = JSON.parse(localStorage.getItem('sv')); if (o && o.servers) store = o; } catch (e) {}
window.onerror = function (m, f, l) { log('FEHLER ' + m + ' Zeile ' + l); };
function server() { return store.servers[store.active]; }

// --- Netz
function getJson(url, ok, bad, ms) { getText(url, function (t) { var j; try { j = JSON.parse(t); } catch (e) { bad('Server liefert keine gültigen Daten'); return; } ok(j); }, bad, ms); }
function getText(url, ok, bad, ms) {
    var x = new XMLHttpRequest(), done = false;
    function end(f, v) { if (!done) { done = true; f(v); } }
    try { x.open('GET', url, true); } catch (e) { bad('Adresse ungültig'); return; }
    x.timeout = ms || 30000;
    x.onload = function () { if (x.status !== 200) { end(bad, 'Server antwortet mit Fehler ' + x.status); return; } end(ok, x.responseText || ''); };
    x.onerror = function () { end(bad, 'Server nicht erreichbar'); }; x.ontimeout = function () { end(bad, 'Server antwortet nicht'); };
    try { x.send(); } catch (e) { end(bad, 'Server nicht erreichbar'); }
}
function api(s, a, ok, bad, ms) { getJson(s.url + '/player_api.php?username=' + encodeURIComponent(s.user) + '&password=' + encodeURIComponent(s.pass) + (a ? '&action=' + a : ''), ok, bad, ms); }
// --- M3U-Listen: Sender, Filme und Serien aus einer Datei vom Server
function hash(t) { var h = 0, i; for (i = 0; i < t.length; i++) h = (h * 31 + t.charCodeAt(i)) | 0; return (h >>> 0).toString(36); }
function parseM3u(t) { var R = { all: [], groups: [], vod: [], series: [], epg: '' }, by = {}, ids = {}, shows = {}, info = null, grp = '', ua = '', pos = 0, e, l, a, q, k, name, g, u, m, v, sh, x;
    function attrs(z) { var o = {}, r = /([A-Za-z0-9_-]+)="([^"]*)"/g, n; while ((n = r.exec(z))) o[n[1].toLowerCase()] = n[2]; return o; }
    if (t.substr(0, 2000).toUpperCase().indexOf('#EXT') < 0) return null;
    while (pos < t.length) { e = t.indexOf('\n', pos); if (e < 0) e = t.length; l = t.substring(pos, e).trim(); pos = e + 1; if (!l) continue;
        if (l.charAt(0) === '#') { u = l.substr(0, 8).toUpperCase(); if (u === '#EXTINF:') { info = l; grp = ''; } else if (u === '#EXTGRP:') grp = l.substr(8).trim(); else if (u.substr(0, 7) === '#EXTM3U') { a = attrs(l); R.epg = (a['url-tvg'] || a['x-tvg-url'] || a['tvg-url'] || '').split(',')[0].trim(); } continue; }
        if (!info || !/^[a-z]+:/i.test(l)) { info = null; continue; } a = attrs(info); q = false; x = -1; for (k = 0; k < info.length; k++) { m = info.charAt(k); if (m === '"') q = !q; else if (m === ',' && !q) { x = k; break; } } name = ((x >= 0 ? info.substr(x + 1).trim() : '') || a['tvg-name'] || '?'); info = null;
        g = a['group-title'] || grp || 'Ohne Bouquet'; u = l.split('|')[0].trim();
        if (/\/(movie|series)\//.test(u) || /\.(mp4|mkv|avi|mov|m4v|wmv|flv|mpg|mpeg)(\?.*)?$/i.test(u)) { m = /[Ss](\d{1,2})\s*[Ee](\d{1,3})/.exec(name); k = hash(name + '\u0001' + g); x = (/\.([a-z0-9]{2,4})(\?.*)?$/i.exec(u) || [])[1] || 'mp4';
            v = { key: 'u' + k, id: k, title: name, label: '', cover: a['tvg-logo'] || '', cat: g, ext: x, url: u, rate: 0, added: R.vod.length, series: false, full: true };
            if (m) { sh = name.substr(0, m.index).replace(/[\s\-–:|.]+$/, '') || g; v.series = true; v.label = 'S' + pad(+m[1]) + 'E' + pad(+m[2]); v.title = name.substr(m.index + m[0].length).replace(/^[\s\-–:|.]+/, '') || v.label; v.show = sh; v.o = +m[1] * 10000 + +m[2]; k = sh + '\u0001' + g; if (!shows[k]) { shows[k] = { id: hash(k), title: sh, label: '', cover: v.cover, cat: g, plot: '', info: '', rate: 0, added: R.series.length, folder: true, eps: [] }; R.series.push(shows[k]); } shows[k].eps.push(v); } else R.vod.push(v); continue; }
        k = 'u' + hash(name + '\u0001' + g); while (ids[k]) k += '_'; ids[k] = 1; if (!by[g]) { by[g] = { id: g, name: g, items: [] }; R.groups.push(by[g]); }
        v = { id: k, name: name, logo: a['tvg-logo'] || '', cat: g, url: u, tvg: (a['tvg-id'] || '').toLowerCase() }; by[g].items.push(v); R.all.push(v); }
    R.series.forEach(function (z) { z.eps.sort(function (c, d) { return c.o - d.o; }); z.info = z.eps.length + (z.eps.length === 1 ? ' Folge' : ' Folgen'); }); return R; }
function isM3u(s) { return !!(s && s.type === 'm3u'); }
function arr(v) { if (!v) return []; if (Array.isArray(v)) return v; if (typeof v !== 'object') return []; return Object.keys(v).map(function (k) { return v[k]; }).filter(function (q) { return q && typeof q === 'object'; }); }

// --- Senderdaten
var data = null, status = '', loadNo = 0;
function loadServer(cb) {
    var s = server(), no = ++loadNo, cats = null, chans = null, t0 = Date.now(); data = null; epg = {}; wait = []; movies.reset(); if (!s) return;
    status = 'Senderliste wird geladen …'; redraw();
    function fail(m) { if (no !== loadNo) return; ++loadNo; status = m; log('Senderliste: ' + m); redraw(); if (cb) cb(m); }
    function ready() {
        if (no !== loadNo || !cats || !chans) return; var g = [], by = {};
        cats.forEach(function (c) { var q = { id: String(c.category_id), name: String(c.category_name || '?').trim(), items: [] }; if (!by[q.id]) { by[q.id] = q; g.push(q); } });
        var all = []; chans.forEach(function (c) { if (c.stream_id == null) return;
            var q = { id: String(c.stream_id), name: String(c.name || '?').trim(), logo: c.stream_icon || '', cat: String(c.category_id) }; all.push(q);
            if (!by[q.cat]) { by[q.cat] = { id: q.cat, name: 'Ohne Bouquet', items: [] }; g.push(by[q.cat]); } by[q.cat].items.push(q); });
        done(g.filter(function (q) { return q.items.length; }), all, null);
    }
    function done(g, all, m3u) {
        data = { groups: g, all: all, byId: {}, m3u: m3u }; all.forEach(function (q) { data.byId[q.id] = q; }); placed = null; repair(); remember(); save();
        status = ''; log(all.length + ' Sender in ' + data.groups.length + ' Bouquets, ' + (Date.now() - t0) + ' ms'); redraw(); if (cb) cb(null);
    }
    if (isM3u(s)) { getText(s.url, function (t) { var r; if (no !== loadNo) return; r = parseM3u(t); if (!r) { fail('Unter der Adresse liegt keine M3U-Liste'); return; } if (!r.all.length && !r.vod.length && !r.series.length) { fail('Die Liste enthält keine Sender'); return; }
            done(r.groups, r.all, r); }, fail, 120000); return; }
    api(s, '', function (r) { var u = r && r.user_info; if (no !== loadNo) return;
        if (!u || String(u.auth) === '0') { fail('Benutzername oder Passwort falsch'); return; }
        if (u.status && u.status !== 'Active') { fail('Zugang ist nicht aktiv (' + u.status + ')'); return; }
        api(s, 'get_live_categories', function (c) { cats = arr(c); ready(); }, fail, 60000);
        api(s, 'get_live_streams', function (c) { chans = arr(c); ready(); }, fail, 120000);
    }, fail);
}
function hidden() { var s = server(); return s.hide || (s.hide = []); }
function order() { var s = server(); return s.order || []; }
function ordered() { if (!data) return []; var o = {}, l = order(); if (!l.length) return groups(); l.forEach(function (k, i) { o[k] = i; }); return groups().map(function (g, i) { return [o[g.id] == null ? 1e6 + i : o[g.id], g]; }).sort(function (a, b) { return a[0] - b[0]; }).map(function (q) { return q[1]; }); }
function visible() { var h = hidden(); return ordered().filter(function (g) { return h.indexOf(g.id) < 0; }); }
function ids(l) { return l.map(function (g) { return g.id; }); }
function moveGroup(id, n) { var v = ids(visible()), i = v.indexOf(id), to = Math.max(0, Math.min(v.length - 1, i + n)), a; if (i < 0 || to === i) return; a = ids(ordered()); a.splice(a.indexOf(id), 1); a.splice(a.indexOf(v[to]) + (to > i ? 1 : 0), 0, id); server().order = a; save(); }
/** Mehrere gemeinsam versetzen: vor ein anderes, oder mit null ganz nach unten. */
function moveGroups(m, before) { var a = ids(ordered()), rest = a.filter(function (k) { return m.indexOf(k) < 0; }), i = before == null ? rest.length : Math.max(0, rest.indexOf(before)); server().order = rest.slice(0, i).concat(a.filter(function (k) { return m.indexOf(k) >= 0; }), rest.slice(i)); save(); }
function favs() { var s = server(); return s.fav || (s.fav = []); }
// Einzelne Sender: s.cord = eigene Reihenfolge je Bouquet, s.chide = ausgeblendete
function chide() { var s = server(); return s.chide || (s.chide = []); }
function cord() { var s = server(); return s.cord || (s.cord = {}); }
function setOf(l) { var o = {}; l.forEach(function (k) { o[k] = 1; }); return o; }
function shown(l) { var h = chide(), o; if (!h.length) return l; o = setOf(h); return l.filter(function (c) { return !o[c.id]; }); }
function ownOrder(g) { var l = cord()[g.id], o = {}; if (!l) return g.items; l.forEach(function (k, i) { o[k] = i; }); return g.items.map(function (c, i) { return [o[c.id] == null ? 1e6 + i : o[c.id], c]; }).sort(function (a, b) { return a[0] - b[0]; }).map(function (q) { return q[1]; }); }
function groupOf(id) { return data ? groups().filter(function (q) { return q.id === id; })[0] : null; }
function keysOf(gid) { return gid === '*fav' ? favs().slice() : ids(ownOrder(groupOf(gid))); }
function saveKeys(gid, l) { if (gid === '*fav') server().fav = l; else cord()[gid] = l; save(); }
function moveChannel(gid, id, n) { var v = ids(groupItems(gid)), i = v.indexOf(id), to = Math.max(0, Math.min(v.length - 1, i + n)), a; if (i < 0 || to === i) return; a = keysOf(gid); a.splice(a.indexOf(id), 1); a.splice(a.indexOf(v[to]) + (to > i ? 1 : 0), 0, id); saveKeys(gid, a); }
function moveChannels(gid, m, before) { var a = keysOf(gid), o = setOf(m), rest = a.filter(function (k) { return !o[k]; }), i = before == null ? rest.length : Math.max(0, rest.indexOf(before)); saveKeys(gid, rest.slice(0, i).concat(a.filter(function (k) { return o[k]; }), rest.slice(i))); }
// Eigene Bouquets: s.own = [[Kennung, Name]]. s.cin = zusaetzlich in einem Bouquet, s.cout = aus dem vom Server herausgenommen
function isOwn(id) { return id[0] === '~'; }
function ownGroups() { return server().own || (server().own = []); }
function cin() { return server().cin || (server().cin = {}); }
function places() { if (placed) return placed; var c = cin(), there = {}, moved = {}, all = ownGroups().map(function (q) { return { id: q[0], name: q[1], items: [] }; }).concat(data.groups);
    all.forEach(function (g) { (c[g.id] || []).forEach(function (k) { there[k] = 1; }); });
    // Ein herausgenommener Sender muss woanders stehen, sonst ist er wieder in seinem urspruenglichen Bouquet
    (server().cout || []).forEach(function (k) { if (there[k]) moved[k] = 1; });
    var any = Object.keys(moved).length, list2 = all.map(function (g) { var add = (c[g.id] || []).map(function (k) { return data.byId[k]; }).filter(function (q) { return q && q.cat !== g.id; }); return !add.length && !any ? g : { id: g.id, name: g.name, items: g.items.filter(function (q) { return !moved[q.id]; }).concat(add) }; });
    return (placed = { groups: list2, moved: moved }); }
function groups() { return places().groups; }
function home(q) { var c = cin(), g; if (!places().moved[q.id]) return q.cat; g = groups().filter(function (x) { return (c[x.id] || []).indexOf(q.id) >= 0; })[0]; return g ? g.id : q.cat; }
/** Steht ein Sender in mindestens einem nicht ausgeblendeten Bouquet? */
function seen() { var h = setOf(hidden()), m = places().moved, c = cin(), x = {}; groups().forEach(function (g) { if (!h[g.id]) (c[g.id] || []).forEach(function (k) { x[k] = 1; }); }); return function (q) { return (!h[q.cat] && !m[q.id]) || !!x[q.id]; }; }
function savePlaces(c, out) { var there = {}; Object.keys(c).forEach(function (g) { if (!c[g].length) delete c[g]; else c[g].forEach(function (k) { there[k] = 1; }); }); server().cin = c; server().cout = Object.keys(out).filter(function (k) { return there[k]; }); remember(); save(); }
/** Sender in ein anderes Bouquet verschieben oder kopieren. from darf auch *all oder *fav sein. */
function put(l, from, to, copy) { var c = cin(), m = places().moved, out = {}, src = {}, gone = {}, have = setOf(c[to] || []); Object.keys(m).forEach(function (k) { out[k] = 1; });
    l = l.map(function (k) { return data.byId[k]; }).filter(Boolean); l.forEach(function (q) { src[q.id] = from[0] === '*' ? home(q) : from; });
    l.forEach(function (q) { var f = src[q.id]; if (f !== to && !copy) { if (f === q.cat) out[q.id] = 1; else (gone[f] || (gone[f] = {}))[q.id] = 1; } if (q.cat === to) delete out[q.id]; else if (!have[q.id]) { have[q.id] = 1; (c[to] || (c[to] = [])).push(q.id); } });
    Object.keys(gone).forEach(function (f) { c[f] = (c[f] || []).filter(function (k) { return !gone[f][k]; }); }); savePlaces(c, out); }
/** Nimmt hinzugefuegte Sender wieder heraus; back legt verschobene zurueck in das Bouquet vom Server. */
function takeOut(l, gid, back) { var o = setOf(l), c = cin(), m = places().moved, out = {}; Object.keys(m).forEach(function (k) { if (!back || !o[k]) out[k] = 1; }); c[gid] = (c[gid] || []).filter(function (k) { return !o[k]; }); savePlaces(c, out); }
function anyMoved() { return Object.keys(places().moved).length > 0 || Object.keys(cin()).some(function (g) { return !isOwn(g); }); }
function resetPlaces() { var c = cin(); Object.keys(c).forEach(function (g) { if (!isOwn(g)) delete c[g]; }); savePlaces(c, {}); }
function newGroup(name) { var l = ownGroups(), o = order(), n = 0, i, id, at = 0; for (i = 0; i < l.length; i++) { if (l[i][1].toLowerCase() === name.toLowerCase()) return l[i][0]; n = Math.max(n, +l[i][0].substr(1) || 0); }
    id = '~' + (n + 1); l.push([id, name]); if (o.length) { o.forEach(function (k, j) { if (isOwn(k)) at = j + 1; }); o.splice(at, 0, id); } save(); return id; }
function deleteGroup(id) { var s = server(), c = cin(), m = places().moved; delete c[id]; s.own = ownGroups().filter(function (q) { return q[0] !== id; }); delete cord()[id]; s.hide = hidden().filter(function (k) { return k !== id; }); s.order = order().filter(function (k) { return k !== id; }); placed = null; savePlaces(c, m); }

// Aendert der Anbieter seine internen Nummern, wird ueber die gemerkten Namen neu zugeordnet
function usedIds() { var s = server(), l = (s.fav || []).concat(s.chide || [], s.cout || []); [s.cin || {}, s.cord || {}].forEach(function (m) { Object.keys(m).forEach(function (g) { l = l.concat(m[g]); }); }); return Object.keys(setOf(l)); }
function remember() { if (!data) return; var s = server(), n = {}, old = s.nm || {}, gn = {}; data.groups.forEach(function (g) { gn[g.id] = g.name; }); usedIds().forEach(function (k) { var q = data.byId[k]; if (q) n[k] = [q.name, gn[q.cat]]; else if (old[k]) n[k] = old[k]; }); s.nm = n; s.gn = gn; }
function repair() { var s = server(), nm = s.nm || {}, gn = s.gn || {}, gi = {}, gm = {}, by = {}, m = {}, lost, any = false;
    data.groups.forEach(function (g) { gi[g.id] = g.name; }); Object.keys(gn).forEach(function (k) { if (gi[k] != null) return; var f = data.groups.filter(function (g) { return g.name === gn[k] && gn[g.id] == null; })[0]; if (f) { gm[k] = f.id; any = true; } });
    lost = usedIds().filter(function (k) { return !data.byId[k] && nm[k]; });
    if (lost.length) { data.all.forEach(function (q) { var k = q.name + '\u0001' + gi[q.cat]; if (!by['n' + q.name]) by['n' + q.name] = q.id; if (!by['g' + k]) by['g' + k] = q.id; }); lost.forEach(function (k) { var t = by['g' + nm[k][0] + '\u0001' + nm[k][1]] || by['n' + nm[k][0]]; if (t) { m[k] = t; any = true; } }); }
    if (!any) return; function t(l, x) { var o = {}; return (l || []).map(function (k) { return x[k] || k; }).filter(function (k) { if (o[k]) return false; return (o[k] = 1); }); } function u(a) { var b = {}; Object.keys(a || {}).forEach(function (g) { b[gm[g] || g] = t(a[g], m); }); return b; }
    s.fav = t(s.fav, m); s.chide = t(s.chide, m); s.cout = t(s.cout, m); s.hide = t(s.hide, gm); s.order = t(s.order, gm); s.cin = u(s.cin); s.cord = u(s.cord); if (s.last) { s.last.g = gm[s.last.g] || s.last.g; if (gm[group]) group = gm[group]; } log('Anbieter hat Nummern geändert: ' + Object.keys(m).length + ' Sender und ' + Object.keys(gm).length + ' Bouquets neu zugeordnet'); }
function groupItems(id) { if (!data) return [];
    if (id === '*fav') return favs().map(function (k) { return data.byId[k]; }).filter(Boolean);
    if (id === '*all') { var h = hidden(); return shown(h.length ? data.all.filter(seen()) : data.all); }
    var g = groupOf(id); return g ? shown(ownOrder(g)) : []; }
function groupList() { if (!data) return []; return [{ id: '*fav', name: 'Favoriten', n: groupItems('*fav').length }, { id: '*all', name: 'Alle Sender', n: groupItems('*all').length }].concat(visible().map(function (g) { return { id: g.id, name: g.name, n: shown(g.items).length }; })); }
function groupName(id) { var g = groupOf(id); return id === '*fav' ? 'Favoriten' : id === '*all' ? 'Alle Sender' : g ? g.name : 'Kanalliste'; }

// --- EPG, wird nur fuer sichtbare Sender geholt
var epg = {}, wait = [], busy = 0;
function b64(s) { try { return decodeURIComponent(escape(atob(s || ''))); } catch (e) { try { return atob(s || ''); } catch (f) { return s || ''; } } }
function events(r) { return arr(r && r.epg_listings).map(function (e) { return { a: +e.start_timestamp, b: +e.stop_timestamp, t: b64(e.title).trim() || 'Ohne Titel', d: b64(e.description).trim() }; }).filter(function (e) { return e.b > e.a; }).sort(function (x, y) { return x.a - y.a; }); }
function fresh(q) { var t = now(); return q && (q.busy || (t - q.at < (q.l.length ? 1800 : 900) && (!q.l.length || q.l[q.l.length - 1].b > t))); }
function need(c) { if (c && isM3u(server())) { if (!epg[c.id]) epg[c.id] = { l: [], at: now() }; return; } if (!c || fresh(epg[c.id])) return; if (wait.indexOf(c) < 0) wait.push(c); pump(); }
function pump() { var no = loadNo;
    while (busy < 3 && wait.length) { (function (c) { if (fresh(epg[c.id])) return; busy++; epg[c.id] = { l: epg[c.id] ? epg[c.id].l : [], at: now(), busy: true, first: !epg[c.id] };
        function end(l) { busy--; if (no === loadNo) { epg[c.id] = { l: l, at: now() }; redraw(); } pump(); }
        api(server(), 'get_short_epg&stream_id=' + c.id + '&limit=10', function (r) { end(events(r)); }, function () { end([]); }, 12000); })(wait.shift()); } }
function near(c) { var q = c && epg[c.id]; if (!q || (q.busy && q.first)) return null; return q.l; }
function live(l) { var t = now(); return l && l.filter(function (e) { return e.a <= t && e.b > t; })[0]; }
function part(e) { return Math.max(0, Math.min(1, (now() - e.a) / (e.b - e.a))); }
function left(e) { return Math.ceil((e.b - now()) / 60); }

// --- Bilder
var imgs = {}, imgKeys = [], settled = true, setTimer = 0;
function image(u) { if (!u || !/^https?:/.test(u)) return null; var i = imgs[u]; if (i) return i.ok ? i : null; if (!settled) return null;
    i = imgs[u] = new Image(); imgKeys.push(u); i.onload = function () { i.ok = i.width > 0; redraw(); }; i.src = u; if (imgKeys.length > 250) { delete imgs[imgKeys.shift()]; } return null; }
function touch() { settled = false; clearTimeout(setTimer); setTimer = setTimeout(function () { settled = true; if (view === list) list.fetch(); redraw(); }, 180); }

// --- Zeichnen, alle Masse in 1280x720 wie bei der Fire-Version
var cv = $('cv'), g = cv.getContext('2d'), queued = false; g.scale(1.5, 1.5); g.textBaseline = 'alphabetic';
function redraw() { if (queued) return; queued = true; requestAnimationFrame(function () { queued = false; paint(); }); }
function font(z, b) { g.font = (b ? '700 ' : '400 ') + z + 'px SV, sans-serif'; }
function width(s, z, b) { font(z, b); return g.measureText(s).width; }
function cut(s, w) { var a = 0, b = s.length, m; if (g.measureText(s).width <= w) return s; while (a < b) { m = (a + b + 1) >> 1; if (g.measureText(s.substr(0, m) + '…').width <= w) a = m; else b = m - 1; } return a ? s.substr(0, a).trim() + '…' : ''; }
function text(s, x, y, w, h, z, col, al, b) { s = String(s).replace(/[\r\n\t]+/g, ' ').substr(0, 200); if (!s || w <= 0) return 0; font(z, b); s = cut(s, w); g.fillStyle = col; var m = g.measureText(s).width; g.fillText(s, al === 'R' ? x + w - m : al === 'C' ? x + (w - m) / 2 : x, y + h / 2 + z * .365); return m; }
var wraps = {}, wrapN = 0;
function para(s, x, y, w, h, z, col, center, skip) { var k = z + '|' + w + '|' + s, L = wraps[k], i; font(z);
    if (!L) { if (++wrapN > 60) { wraps = {}; wrapN = 1; } L = wraps[k] = []; String(s).split('\n').forEach(function (p) { var q = ''; p.split(/\s+/).forEach(function (v) { var n = q ? q + ' ' + v : v; if (q && g.measureText(n).width > w) { L.push(q); q = v; } else q = n; }); L.push(q); }); }
    var lh = z * 1.42, max = Math.floor(h / lh); skip = Math.max(0, Math.min(skip || 0, L.length - max)); for (i = 0; i < max && i + skip < L.length; i++) text(L[i + skip], x, y + i * lh, w, lh, z, col, center ? 'C' : 'L'); return skip; }
function rect(x, y, w, h, c) { g.fillStyle = c; g.fillRect(x, y, w, h); }
function frame(x, y, w, h, t, c) { rect(x, y, w, t, c); rect(x, y + h - t, w, t, c); rect(x, y, t, h, c); rect(x + w - t, y, t, h, c); }
function pic(i, x, y, w, h) { var s = Math.min(w / i.width, h / i.height), a = i.width * s, b = i.height * s; try { g.drawImage(i, x + (w - a) / 2, y + (h - b) / 2, a, b); } catch (e) {} }
function progress(x, y, w, f) { rect(x, y + 2, w, 1, WHITE); if (f > 0) rect(x, y, w * Math.min(1, f), 5, PROG); }
function select(x, y, w, h) { rect(x, y, w, h, SEL); frame(x, y, w, h, 1, 'rgba(255,255,255,.69)'); }
function check(x, y) { frame(x, y, 19, 19, 1.5, WHITE); g.strokeStyle = '#20c020'; g.lineWidth = 3; g.beginPath(); g.moveTo(x + 4, y + 10); g.lineTo(x + 8, y + 14); g.lineTo(x + 15, y + 5); g.stroke(); }
function tri(a, y, b) { g.beginPath(); g.moveTo(a, y); g.lineTo(a, y + 13); g.lineTo(b, y + 6.5); g.closePath(); g.fill(); }
function hints(l) { var x = 42, i, k, w; for (i = 0; i < l.length; i++) { k = l[i][0]; if (!l[i][1]) continue; w = k === '<' || k === '>' ? 26 : k === 'P' ? 32 : width(k, 15) + 14; frame(x, 676, w, 23, 1, '#808080');
    if (k === '<') { g.fillStyle = '#d8d8d8'; tri(x + 17, 681, x + 8); } else if (k === '>') { g.fillStyle = '#d8d8d8'; tri(x + 9, 681, x + 18); } else if (k === 'P') { g.fillStyle = '#d8d8d8'; tri(x + 7, 681, x + 16); g.fillRect(x + 18, 681, 2.5, 13); g.fillRect(x + 22.5, 681, 2.5, 13); } else text(k, x + 7, 676, w, 23, 15, '#d8d8d8');
    x += w + 8; x += text(l[i][1], x, 672, 400, 31, 18, WHITE) + 26; } }
// Mini-TV: ergibt auf dem Schirm genau 1272,216 mit 576x324, also gerade Werte und exakt 16:9
var PIG = { x: 848, y: 144, w: 384, h: 216 };
var MINI = [{ n: 'Variante 1 (Standard)', obj: true, m: 'FULL_SCREEN' }, { n: 'Variante 2', obj: false, m: 'FULL_SCREEN' }, { gone: true }, { n: 'Variante 3 (Sender startet beim Wechsel neu)', obj: true, m: 'FULL_SCREEN', re: true }, { n: 'Aus', off: true }];
function mini() { var m = MINI[store.mini || 0]; return m && !m.gone ? m : MINI[0]; }
function windowBg(title, pig) { var P = PIG; if (!pig) rect(0, 0, 1280, 720, 'rgba(0,0,0,.86)'); else { rect(0, 0, 1280, P.y, '#000'); rect(0, P.y + P.h, 1280, 720 - P.y - P.h, '#000'); rect(0, P.y, P.x, P.h, '#000'); rect(P.x + P.w, P.y, 1280 - P.x - P.w, P.h, '#000'); frame(P.x - 3, P.y - 3, P.w + 6, P.h + 6, 3, '#3f3f3f'); }
    text(title, 42, 12, 780, 46, 32, ACC, 'L', true); text(clock(now()), 1138, 20, 100, 30, 25, WHITE, 'R'); }
function Box(x, y, w, rh, rows) { this.x = x; this.y = y; this.w = w; this.rh = rh; this.rows = rows; this.sel = 0; this.n = 0; }
Box.prototype.top = function () { return Math.floor(this.sel / this.rows) * this.rows; };
Box.prototype.move = function (d, rep) { if (!this.n) return; var s = this.sel + d; this.sel = s < 0 ? (rep ? 0 : this.n - 1) : s >= this.n ? (rep ? this.n - 1 : 0) : s; };
Box.prototype.page = function (d) { if (this.n) this.sel = Math.max(0, Math.min(this.n - 1, this.sel + d * this.rows)); };
Box.prototype.draw = function (row) { this.sel = Math.max(0, Math.min(this.sel, this.n - 1)); var t = this.top(), k, i, y, h = this.rows * this.rh, p, bh;
    for (k = 0; k < this.rows; k++) { i = t + k; if (i >= this.n) break; y = this.y + k * this.rh; if (i === this.sel) select(this.x, y, this.w, this.rh); row(i, y, i === this.sel); }
    if (this.n > this.rows) { p = Math.ceil(this.n / this.rows); bh = Math.max(24, h / p); frame(this.x + this.w + 4, this.y, 8, h, 1, '#c8c8c8'); rect(this.x + this.w + 4, this.y + (h - bh) * (t / this.rows) / Math.max(1, p - 1), 8, bh, '#c8c8c8'); } };

// --- Player ueber Samsungs AVPlay
var player = (function () {
    var av = null, no = 0, tries = 0, url = '', ch = null, dog = 0, retry = 0, began = 0, vod = null, P = { state: 'aus', info: [], paused: false, small: false, pos: 0, dur: 0, seeking: false };
    try { av = window.webapis.avplay; } catch (e) {}
    P.has = function () { return !!av; };
    function st() { try { return av.getState(); } catch (e) { return 'NONE'; } }
    function close() { clearTimeout(dog); clearTimeout(retry); if (!av) return; try { if (st() !== 'NONE' && st() !== 'IDLE') av.stop(); } catch (e) {} try { if (st() !== 'NONE') av.close(); } catch (e) {} }
    P.place = function () { var m = mini(), r = P.small ? [Math.round(PIG.x * 1.5), Math.round(PIG.y * 1.5), Math.round(PIG.w * 1.5), Math.round(PIG.h * 1.5)] : [0, 0, 1920, 1080], o = P.small && !m.obj ? [0, 0, 1920, 1080] : r, e = $('av').style;
        e.left = o[0] + 'px'; e.top = o[1] + 'px'; e.width = o[2] + 'px'; e.height = o[3] + 'px'; if (!av || st() === 'NONE') return;
        try { av.setDisplayMethod('PLAYER_DISPLAY_MODE_' + (P.small ? m.m : 'LETTER_BOX')); } catch (x) { log('Bildmodus: ' + x.name); }
        try { av.setDisplayRect(r[0], r[1], r[2], r[3]); } catch (x) { log('Bildfenster: ' + x.name); } };
    P.resize = function (small) { if (P.small === small) return; P.small = small; if (mini().re && (ch || vod)) P.again(); else P.place(); };
    var NAMES = { ac3: 'Dolby Digital', 'ac-3': 'Dolby Digital', eac3: 'Dolby Digital+', 'ec-3': 'Dolby Digital+', ec3: 'Dolby Digital+', aac: 'AAC', mp4a: 'AAC', aacl: 'AAC', mpeg: 'MPEG', mp2: 'MPEG', mpga: 'MPEG', mp3: 'MP3', dts: 'DTS', h264: 'H.264', avc1: 'H.264', hevc: 'HEVC', h265: 'HEVC', hev1: 'HEVC', hvc1: 'HEVC', mpeg2: 'MPEG-2', mp2v: 'MPEG-2' };
    function nice(c) { c = String(c).trim(); return NAMES[c.toLowerCase()] || c; }
    function info() { var l = [], x, v; try { av.getCurrentStreamInfo().forEach(function (q) { try { x = JSON.parse(q.extra_info); } catch (e) { return; }
            if (q.type === 'VIDEO') { v = +x.Width; if (v) { l.push(x.Width + 'x' + x.Height); if (v >= 3800) l.push('4K'); else if (+x.Height >= 700) l.push('HD'); } if (x.fourCC) l.push(nice(x.fourCC)); }
            if (q.type === 'AUDIO') { if (x.fourCC) l.push(nice(x.fourCC)); if (+x.channels === 6) l.push('5.1'); else if (+x.channels === 2) l.push('Stereo'); } }); } catch (e) {} P.info = l; redraw(); }
    function fail(why) { log('Player: ' + why + ' (' + (vod ? 'Video' : fmt()) + ', Versuch ' + (tries + 1) + ')'); close(); tries++;
        if (tries < (vod ? 2 : 4)) { P.state = 'Neuer Versuch …'; retry = setTimeout(start, 600 + tries * 700); } else { P.state = vod ? 'Video lässt sich nicht abspielen' : 'Sender liefert kein Bild'; app.bar(true); } redraw(); }
    // ts schaltet schneller um. m3u8 merkt sich die App nur fuer den Sender, der es braucht, und nur eine Woche
    function fmt() { if (isM3u(server())) return 'M3U'; var q = server(), m = q.m3 || {}, a = (ch && m[ch.id] > now() - 7 * 86400) || (!q.tsok && Object.keys(m).length > 2) ? 'm3u8' : 'ts'; return tries % 2 ? (a === 'ts' ? 'm3u8' : 'ts') : a; }
    function start() { var s = server(), my = ++no, f = fmt(), ok = false; close(); P.info = []; P.paused = false; P.seeking = false; if (!ch && !vod) return;
        if (!av) { P.state = 'Kein Samsung-Player vorhanden'; redraw(); return; }
        url = isM3u(s) ? (vod || ch).url || '' : s.url + (vod ? vod.series ? '/series/' : '/movie/' : '/live/') + encodeURIComponent(s.user) + '/' + encodeURIComponent(s.pass) + '/' + (vod ? vod.id + '.' + vod.ext : ch.id + '.' + f); P.state = 'Lädt …'; began = Date.now(); log('Öffne ' + (vod ? 'Video' : ch.name) + ' als ' + (vod ? vod.ext + (P.pos ? ' ab ' + dur(P.pos) : '') : f));
        function mine(fn) { return function (a, b) { if (my === no) fn(a, b); }; }
        function good() { if (ok) return; ok = true; clearTimeout(dog); P.state = ''; if (!vod && !isM3u(s)) { if (!s.m3) s.m3 = {}; delete s.fmt; if (f === 'm3u8') s.m3[ch.id] = Math.round(now()); else { s.tsok = true; delete s.m3[ch.id]; } save(); } log('Bild nach ' + (Date.now() - began) + ' ms'); if (vod) { try { P.dur = +av.getDuration() || 0; } catch (e) {} } info(); setTimeout(mine(function () { info(); log('Stream: ' + P.info.join(' ')); }), 2500); redraw(); }
        try {
            av.open(url);
            av.setListener({ onbufferingstart: mine(function () { if (ok) { P.state = 'Puffert …'; redraw(); } }), onbufferingprogress: function () {}, onbufferingcomplete: mine(function () { if (ok) { P.state = ''; redraw(); } }),
                oncurrentplaytime: mine(function (t) { if (vod) { if (!P.seeking) P.pos = +t || P.pos; good(); } else if (t > 0) good(); }), onstreamcompleted: mine(function () { if (vod) { if (ok) app.vodEnd(); else fail('Video leer'); return; } if (ok) tries = Math.max(0, tries - 1); fail('Stream zu Ende'); }), onerror: mine(function (e) { fail('Fehler ' + (e && e.name || e)); }), onevent: function () {}, onsubtitlechange: function () {}, ondrmevent: function () {} });
            P.place(); try { av.setTimeoutForBuffering(10); } catch (e) {}
            try { av.setBufferingParam('PLAYER_BUFFER_FOR_PLAY', 'PLAYER_BUFFER_SIZE_IN_SECOND', 4); } catch (e) {}
            if (/\b(4k|uhd)\b/i.test(vod ? vod.title : ch.name)) { try { av.setStreamingProperty('SET_MODE_4K', 'TRUE'); } catch (e) {} }
            dog = setTimeout(mine(function () { fail('Zeitüberschreitung'); }), vod ? 30000 : 15000);
            av.prepareAsync(mine(function () { var went = false, go = mine(function () { if (went) return; went = true; P.seeking = false; try { av.play(); P.place(); } catch (e) { fail('Start ' + e.name); } });
                if (vod && P.pos > 0) { P.seeking = true; try { av.seekTo(P.pos, go, function () { log('Sprung zum Start nicht möglich'); go(); }); setTimeout(go, 8000); } catch (e) { go(); } } else go(); }), mine(function (e) { fail('Vorbereiten ' + (e && e.name || e)); }));
        } catch (e) { fail('Öffnen ' + (e && e.name || e)); }
        redraw(); }
    P.play = function (c) { vod = null; ch = c; tries = 0; P.pos = P.dur = 0; start(); };
    P.video = function (v, from) { ch = null; vod = v; tries = 0; P.pos = from || 0; P.dur = 0; start(); };
    P.seek = function (ms) { if (!av || !vod || (st() !== 'PLAYING' && st() !== 'PAUSED')) return; var my = no; P.seeking = true; P.pos = ms; function end(t) { return function () { if (my !== no) return; P.seeking = false; if (t) log(t); redraw(); }; } try { av.seekTo(ms, end(''), end('Springen nicht möglich')); } catch (e) { end('Springen: ' + e.name)(); } redraw(); };
    P.ready = function () { return st() === 'PLAYING' || st() === 'PAUSED'; };
    P.stop = function () { no++; close(); ch = vod = null; P.state = 'aus'; P.info = []; };
    P.toggle = function () { if (!av || (!ch && !vod)) return; try { if (P.paused) { av.play(); P.paused = false; } else if (st() === 'PLAYING') { av.pause(); P.paused = true; } } catch (e) { log('Pause ' + e.name); } redraw(); };
    P.again = function () { if (ch || vod) { tries = 0; start(); } };
    P.sleep = function () { no++; close(); };
    return P;
})();

// --- Ablauf
var view = null, stack = [], channel = null, group = '*all', playlist = [], prev = null, bar = 0, detail = false, toastT = '', toastNo = 0, digits = '', digitNo = 0, vod = null, seekAt = -1, seekNo = 0, seekN = 0;
var app = {
    bar: function (stay) { bar = stay ? Infinity : Date.now() + 6000; redraw(); },
    toast: function (s) { toastT = s; clearTimeout(toastNo); toastNo = setTimeout(function () { toastT = ''; redraw(); }, 3500); redraw(); },
    push: function (v) { if (view) stack.push(view); view = v; if (v.show) v.show(); app.pig(); },
    pop: function () { view = stack.pop() || null; if (view && view.show) view.show(true); app.pig(); },
    clear: function (quiet) { view = null; stack = []; if (quiet) { player.small = false; redraw(); } else app.pig(); },
    pig: function () { var v = view, i = stack.length - 1; while (v && v.over && i >= 0) v = stack[i--]; player.resize(!!(v && v.pig && !mini().off)); redraw(); },
    video: function (l, i, from) { app.leave(); vod = { l: l, i: i, v: l[i] }; detail = false; seekAt = -1; app.clear(true); player.video(vod.v, from); movies.info(vod.v); app.bar(); },
    leave: function () { if (vod) savePos(); vod = null; seekAt = -1; },
    live: function () { app.leave(); if (channel) { player.play(channel); need(channel); } else player.stop(); },
    vodEnd: function () { var q = vod; if (!q) return; player.pos = player.dur || player.pos; savePos(true); if (q.v.series && q.l[q.i + 1]) { app.video(q.l, q.i + 1, 0); app.toast('Nächste Folge: ' + q.l[q.i + 1].label); } else app.vodBack(); },
    vodBack: function () { if (vod) movies.select(vod); app.live(); bar = 0; if (!view) app.push(movies); },
    zap: function (c, gid) { if (!c) return; app.leave(); if (channel && channel.id !== c.id) prev = { c: channel, g: group }; channel = c; if (gid) { group = gid; playlist = groupItems(gid); } detail = false; player.play(c); need(c); var s = server(); s.last = { c: { id: c.id, name: c.name, logo: c.logo, cat: c.cat, url: c.url }, g: group }; save(); app.bar(); },
    step: function (d) { if (!playlist.length || !channel) return; var i = index(channel); i = i < 0 ? 0 : (i + d + playlist.length) % playlist.length; app.zap(playlist[i]); },
    start: function () { var s = server(); app.leave(); player.stop(); channel = null; prev = null; playlist = []; data = null; if (!s) { form.open(null); return; }
        if (s.last) { player.small = !!(view && view.pig && !mini().off); group = s.last.g; channel = s.last.c; player.play(channel); app.bar(); }
        loadServer(function (err) { if (err) { app.toast(err); if (!view) app.push(list); return; }
            if (!channel || !data.byId[channel.id]) { group = favs().length ? '*fav' : data.groups.length ? groupList()[2] ? groupList()[2].id : '*all' : '*all'; playlist = groupItems(group); if (playlist.length) app.zap(playlist[0], group); }
            else { channel = data.byId[channel.id]; playlist = groupItems(group); if (!playlist.length || index(channel) < 0) { group = '*all'; playlist = groupItems('*all'); } need(channel); }
            if (view === list) list.show(); app.toast('„' + s.name + '“: ' + data.all.length + ' Sender'); }); },
    exit: function () { app.leave(); player.stop(); try { window.tizen.application.getCurrentApplication().exit(); } catch (e) {} }
};
function index(c) { for (var i = 0; i < playlist.length; i++) if (playlist[i].id === c.id) return i; return -1; }

// --- Filme: merken, wo man war. Aufbau je Eintrag: [Stelle, Dauer, Zeitpunkt, Kurzdaten], Stelle -1 = gesehen
function dur(ms) { var q = Math.max(0, Math.floor(ms / 1000)), h = Math.floor(q / 3600); return (h ? h + ':' + pad(Math.floor(q / 60) % 60) : Math.floor(q / 60)) + ':' + pad(q % 60); }
function poss() { var s = server(); return s.pos || (s.pos = {}); }
function resume(v) { return v.key ? poss()[v.key] : null; }
function savePos(end) { var v = vod && vod.v, p = player.pos, d = player.dur, m = poss(), k; if (!v || (!end && p < 30000)) return;
    m[v.key] = [end || (d && p > d * .95) ? -1 : Math.round(p), Math.round(d), Math.round(now()), { id: v.id, key: v.key, title: v.title, label: v.label, cover: v.cover, ext: v.ext, series: v.series, show: v.show, url: v.url }];
    k = Object.keys(m); if (k.length > 300) { k.sort(function (a, b) { return m[a][2] - m[b][2]; }); k.slice(0, k.length - 300).forEach(function (q) { delete m[q]; }); } save(); }
function seekBy(sec) { if (!player.ready()) return; var f = seekAt >= 0 ? seekAt : player.pos; seekN++; if (Math.abs(sec) < 60 && seekN > 6) sec *= seekN > 18 ? 6 : 3; seekAt = Math.max(0, f + sec * 1000); if (player.dur) seekAt = Math.min(seekAt, Math.max(0, player.dur - 5000)); app.bar();
    clearTimeout(seekNo); seekNo = setTimeout(function () { var q = seekAt; seekAt = -1; seekN = 0; if (vod && q >= 0) player.seek(q); }, 700); }

// --- Infobar
function infobar() { var c = channel, t = now(), d = new Date(), a = clock(t), w = width(a, 44), sec = ':' + pad(d.getSeconds()), w2 = width(sec, 26), x = 1050 + (190 - w - w2) / 2, l, e, n, i;
    rect(0, 574, 1280, 146, 'rgba(0,0,0,.84)'); rect(0, 574, 1280, 1.5, '#9a9a9a');
    text(a, x, 600, 190, 52, 44, WHITE); text(sec, x + w, 607, 80, 48, 26, WHITE); text(DAYS[d.getDay()], 1050, 652, 190, 24, 18, ACC, 'C'); text(d.getDate() + '. ' + MONTHS[d.getMonth()], 1050, 675, 190, 24, 18, ACC, 'C');
    if (player.info.length) { w = 0; player.info.forEach(function (q) { w += width(q, 14) + 18; }); x = 1246 - w; rect(x - 8, 11, 1256 - x, 34, 'rgba(0,0,0,.63)'); player.info.forEach(function (q) { var z = width(q, 14) + 12; frame(x, 18, z, 20, 1, '#c8c8c8'); text(q, x + 6, 18, z, 20, 14, '#c8c8c8'); x += z + 6; }); }
    if (vod) { c = vod.v; i = image(c.cover); if (i) pic(i, 42, 582, 170, 130); l = seekAt >= 0 ? seekAt : player.pos; n = player.dur; text([c.label, c.show].filter(Boolean).join('  '), 273, 582, 500, 30, 22, ACC); text(c.title, 273, 612, 746, 42, 29, WHITE);
        text(seekAt >= 0 || player.seeking ? 'Springt …' : player.paused ? 'PAUSE' : player.state !== 'aus' ? player.state : '', 780, 582, 239, 30, 18, ACC, 'R'); progress(273, 658, 746, n ? l / n : 0); text(dur(l), 273, 670, 200, 32, 22, WHITE); if (n) { text('noch ' + dur(n - l), 546, 670, 200, 32, 20, ACC, 'C'); text(dur(n), 819, 670, 200, 32, 22, WHITE, 'R'); } return; }
    if (!c) { text(status || 'Kein Sender', 273, 614, 746, 38, 24, GREY); return; }
    i = image(c.logo); if (i) pic(i, 32, 592, 200, 112); else para(c.name, 30, 622, 205, 80, 24, WHITE, true);
    n = index(c) + 1; text((n ? n + '  ' : '') + c.name, 273, 582, 500, 30, 22, ACC, 'L', true); text(player.paused ? 'PAUSE' : player.state && player.state !== 'aus' ? player.state : '', 780, 582, 239, 30, 18, ACC, 'R');
    l = near(c); e = live(l); n = l && l.filter(function (v) { return v.a >= (e ? e.b : t); })[0]; progress(273, 658, 746, e ? part(e) : 0);
    function row(v, y, col, r) { text(clock(v.a), 273, y, 62, 38, 21, col); text('bis', 335, y, 34, 38, 18, col === WHITE ? ACC : WHITE, 'C'); text(clock(v.b), 374, y, 62, 38, 21, col); text(v.t, 446, y, 462, 38, 28, col); text(r, 914, y, 105, 38, 21, col, 'R'); }
    if (e) row(e, 614, WHITE, left(e) + ' min'); else text(l ? isM3u(server()) ? 'Kein EPG bei M3U-Listen' : 'Keine EPG-Daten' : '…', 273, 614, 700, 38, 24, GREY); if (n) row(n, 668, ACC, Math.round((n.b - n.a) / 60) + ' min'); }
function details() { if (vod) { rect(0, 0, 1280, 720, 'rgba(0,0,0,.75)'); text(vod.v.title, 40, 50, 1200, 44, 32, WHITE, 'C', true); text(vod.v.info || vod.v.label, 40, 96, 1200, 30, 20, ACC, 'C'); para(vod.v.plot || 'Keine Beschreibung', 90, 145, 1100, 500, 24, WHITE, true); hints([['Zurück', 'Schließen']]); return; }
    var l = near(channel), e = live(l), n = l && l.filter(function (v) { return v.a >= (e ? e.b : now()); })[0]; rect(0, 0, 1280, 720, 'rgba(0,0,0,.75)'); text(channel.name, 40, 14, 1200, 34, 22, GREY, 'C');
    function bl(v, y, h, c) { text(clock(v.a) + ' – ' + clock(v.b) + '   ' + v.t, 40, y, 1200, 42, 29, c, 'C', true); para(v.d || 'Keine Beschreibung', 60, y + 46, 1160, h, 23, c, true); }
    if (e) bl(e, 52, 260, WHITE); else text('Keine EPG-Daten', 40, 100, 1200, 42, 26, GREY, 'C'); if (n) bl(n, 375, 230, ACC); hints([['>', 'EPG'], ['OK', 'Kanalliste'], ['Zurück', 'Schließen']]); }

// --- Kanalliste mit Bouquets und Servern
var list = { pig: true, f: 'ch', box: new Box(36, 77, 758, 35, 16), col: new Box(36, 77, 262, 35, 16), gid: '*all', items: [], groups: [], title: '', marks: [], moving: false, cm: null, cmove: false,
    show: function (back) { var k = list.items[list.box.sel], i; if (!back) { list.f = 'ch'; list.marks = []; list.moving = false; list.cm = null; list.cmove = false; list.load(group); return; } list.groups = groupList(); list.items = groupItems(list.gid); list.box.n = list.items.length; i = k ? list.items.indexOf(k) : -1; if (i >= 0) list.box.sel = i; if (list.f === 'grp') list.openGroups(); touch(); },
    load: function (id) { var i; list.gid = id; list.items = groupItems(id); list.title = groupName(id); list.box.n = list.items.length; list.box.sel = 0; if (channel) for (i = 0; i < list.items.length; i++) if (list.items[i].id === channel.id) { list.box.sel = i; break; } touch(); },
    /** Nach dem Verschieben oder Ausblenden: gleiche Liste neu lesen und den Sender wieder anfahren */
    again: function (id, pos) { var b = list.box, i = id == null ? -1 : 0, p = pos == null ? b.sel : pos; list.items = groupItems(list.gid); b.n = list.items.length; if (i === 0) i = ids(list.items).indexOf(id); b.sel = Math.max(0, Math.min(i < 0 ? p : i, b.n - 1)); playlist = list.gid === group ? list.items : groupItems(group); touch(); },
    fetch: function () { var b = list.box, t = b.top(), i; wait = []; need(list.items[b.sel]); for (i = t; i < Math.min(t + b.rows, b.n); i++) need(list.items[i]); },
    openGroups: function () { var i; list.f = 'grp'; list.groups = groupList(); list.col.n = list.groups.length; list.col.sel = 0; for (i = 0; i < list.groups.length; i++) if (list.groups[i].id === list.gid) list.col.sel = i; },
    openServers: function () { list.f = 'srv'; list.col.n = store.servers.length; list.col.sel = store.active; },
    draw: function () { var open = list.f !== 'ch', b = list.box, c = list.col, fv = favs(), nw, it, l, e, n, t = now(), nx; var tvOn = !mini().off, y0 = tvOn ? 374 : 145; windowBg(list.f === 'srv' ? 'Server' : list.moving ? 'Bouquet verschieben: ' + list.title : list.cmove ? 'Sender verschieben: ' + list.title : list.cm ? 'Sender markieren: ' + list.title : data ? list.title : 'Kanalliste', tvOn); if (store.servers.length > 1) text(server().name, 860, 22, 260, 26, 18, GREY, 'R');
        b.x = open ? 318 : 36; b.w = open ? 476 : 758;
        if (open) c.draw(function (i, y, s) { var q, w, m; if (list.f === 'grp') { q = list.groups[i]; w = width(String(q.n), 17); m = list.marks.indexOf(q.id) >= 0 ? 24 : 0; if (m) { if (!s) rect(c.x, y, c.w, 35, '#5a3c00'); check(c.x + 6, y + 8); } text(q.n, c.x, y, c.w - 8, 35, 17, s ? WHITE : GREY, 'R'); text(q.name, c.x + 10 + m, y, c.w - w - 28 - m, 35, 22, q.id === group && !s ? PRIME : q.id[0] === '*' && !s ? ACC : WHITE); } else { q = store.servers[i]; text(q.name, c.x + 10, y, c.w - 18, 35, 22, i === store.active && !s ? PRIME : WHITE); } });
        if (!list.items.length) para(!data ? status || 'Kein Server geladen' : list.gid === '*fav' ? 'Noch keine Favoriten.\nIn der Kanalliste fügt die Pause-Taste einen Sender hinzu.' : isOwn(list.gid) ? 'Noch leer.\nIn einem anderen Bouquet: OK lang → Sender verschieben, markieren, ausblenden → In anderes Bouquet kopieren.' : 'Keine Sender', b.x + 10, 200, b.w - 20, 120, 21, GREY, true);
        nw = Math.max(34, width(String(list.items.length), 22));
        b.draw(function (i, y, s0) { var q = list.items[i], s = s0 && !open, e = live(near(q)), x = b.x + 4, on = channel && q.id === channel.id && !s, end = b.x + b.w - 8, im, bx, m;
            if (s0 && open) { rect(b.x, y, b.w, 35, '#000'); frame(b.x, y, b.w, 35, 1, '#606060'); }
            if (list.cm && list.cm.indexOf(q.id) >= 0) { if (!s) rect(b.x, y, b.w, 35, '#5a3c00'); check(x + nw - 20, y + 8); } else text(i + 1, x, y, nw, 35, 22, on ? PRIME : WHITE, 'R'); x += nw + 9; im = image(q.logo); if (im) pic(im, x, y + 3, 52, 29); x += 61;
            if (e) { if (!open) text(left(e) + ' min', end - 68, y, 68, 35, 18, s ? WHITE : ACC, 'R'); bx = end - (open ? 62 : 140); frame(bx, y + 11, 62, 13, 1, '#c8c8c8'); rect(bx + 2, y + 13, 58 * part(e), 9, PROG); } end -= open ? 72 : 150;
            if (fv.indexOf(q.id) >= 0 && list.gid !== '*fav') { text('★', end - 18, y, 18, 35, 17, s ? WHITE : ACC, 'R'); end -= 24; }
            m = text(q.name, x, y, end - x, 35, 23, on ? PRIME : WHITE); if (e && end - x - m > (open ? 125 : 60)) text(e.t, x + m + 14, y, end - x - m - 14, 35, 21, s ? WHITE : ACC); });
        if (list.f === 'srv') { it = store.servers[c.sel]; if (it) { text(it.name, 838, 64, 402, 40, 27, ACC); para(it.url, 838, y0 + 2, 402, 90, 20, WHITE); } }
        else if ((it = list.items[b.sel])) { l = near(it); e = live(l); text(e ? e.t : it.name, 838, 64, 402, 40, 26, ACC);
            if (e) { text(clock(e.a), 838, 108, 60, 24, 18, WHITE); text(clock(e.b), 1180, 108, 60, 24, 18, WHITE, 'R'); progress(900, 118, 278, part(e)); para(e.d || 'Keine Beschreibung', 838, y0, 402, 578 - y0, 19, WHITE); } else text(l ? 'Keine EPG-Daten' : '…', 838, y0, 402, 30, 20, GREY);
            rect(838, 584, 402, 1, '#9a9a9a'); nx = l ? l.filter(function (v) { return v.a >= (e ? e.b : t); }) : []; for (n = 0; n < 3 && n < nx.length; n++) text(clock(nx[n].a) + '  ' + nx[n].t, 838, 588 + n * 26, 402, 26, 19, ACC); }
        if (tvOn && player.state && player.state !== 'aus') { text(player.state, PIG.x, PIG.y + 95, PIG.w, 34, 20, WHITE, 'C'); }
        hints(list.moving || list.cmove ? [['Hoch/Runter', 'Verschieben'], ['CH', 'Seitenweise'], ['OK', 'Fertig']] : list.cm ? [['OK', 'Markieren'], ['OK lang', list.cm.length ? list.cm.length + ' markiert: verschieben, ausblenden' : ''], ['CH', 'Seite'], ['Zurück', 'Beenden']] : list.f === 'ch' ? [['<', 'Bouquets'], ['>', 'EPG'], ['OK', 'Umschalten'], ['P', it && fv.indexOf(it.id) >= 0 ? 'Favorit entfernen' : 'Favorit'], ['OK lang', 'Menü, verschieben'], ['CH', 'Seite']] : list.f === 'grp' ? list.marks.length ? [['P', 'Markieren'], ['OK lang', list.marks.length + ' markiert: ausblenden, verschieben'], ['Zurück', 'Aufheben']] : [['<', 'Server'], ['>', 'Senderliste'], ['OK', 'Öffnen'], ['P', 'Markieren'], ['OK lang', 'Verschieben, ausblenden']] : [['>', 'Bouquets'], ['OK', 'Server aktivieren'], ['OK lang', 'Verwalten']]); },
    mark: function () { var q = list.groups[list.col.sel], i; if (!q) return; if (q.id[0] === '*') app.toast('Favoriten und Alle Sender stehen immer oben'); else { i = list.marks.indexOf(q.id); if (i < 0) list.marks.push(q.id); else list.marks.splice(i, 1); } if (list.col.sel < list.col.n - 1) { list.col.sel++; list.load(list.groups[list.col.sel].id); } },
    key: function (k, rep) { var b = list.f === 'ch' ? list.box : list.col, q;
        if (list.moving) { if (k === 'up' || k === 'down' || k === 'chup' || k === 'chdn') { moveGroup(list.gid, k === 'up' ? -1 : k === 'down' ? 1 : k === 'chup' ? -16 : 16); list.openGroups(); } else if (k === 'ok' || k === 'back' || k === 'long') list.moving = false; return true; }
        if (list.cmove) { q = list.items[list.box.sel]; if (q && (k === 'up' || k === 'down' || k === 'chup' || k === 'chdn')) { moveChannel(list.gid, q.id, k === 'up' ? -1 : k === 'down' ? 1 : k === 'chup' ? -16 : 16); list.again(q.id); } else if (k === 'ok' || k === 'back' || k === 'long') list.cmove = false; return true; }
        if (list.cm) { b = list.box; q = list.items[b.sel]; if (k === 'up' || k === 'down') b.move(k === 'up' ? -1 : 1, rep); else if (k === 'chup' || k === 'chdn') b.page(k === 'chup' ? -1 : 1); else if ((k === 'ok' || k === 'play') && q) { var at = list.cm.indexOf(q.id); if (at < 0) list.cm.push(q.id); else if (!rep) list.cm.splice(at, 1); if (b.sel < b.n - 1) b.sel++; }
            else if (k === 'long' || k === 'menu' || k === 'yellow') { if (list.cm.length) markMenu(list.cm.slice()); else app.toast('Erst mit OK Sender markieren'); } else if (k === 'back') list.cm = null; touch(); return true; }
        if (k === 'play') { if (list.f === 'grp') list.mark(); else if (list.f === 'ch' && !rep && list.items[b.sel]) { fav(list.items[b.sel]); list.show(true); } return true; }
        if (k === 'up' || k === 'down' || k === 'chup' || k === 'chdn') { if (k === 'up') b.move(-1, rep); else if (k === 'down') b.move(1, rep); else b.page(k === 'chup' ? -1 : 1); if (list.f === 'grp') list.load(list.groups[b.sel].id); touch(); return true; }
        if (k === 'red') { list.f = 'ch'; list.load('*all'); return true; } if (k === 'blue') { list.f = 'ch'; list.load('*fav'); return true; }
        if (list.f === 'ch') { q = list.items[b.sel];
            if (k === 'left') { if (!rep) { if (data) list.openGroups(); else list.openServers(); } } else if (k === 'right' || k === 'info' || k === 'guide') { if (!rep && q) app.push(epgView(q)); }
            else if (k === 'ok') { if (!q) { if (!data && status && !/geladen/.test(status)) app.start(); return true; } if (!vod && channel && q.id === channel.id && !/kein Bild/.test(player.state)) { group = list.gid; playlist = list.items; server().last.g = group; save(); app.clear(); app.bar(); } else { app.clear(true); app.zap(q, list.gid); } }
            else if (k === 'long' || k === 'menu') chanMenu(q); else return false; }
        else if (k === 'left') { if (list.f === 'grp' && !rep) list.openServers(); } else if (k === 'right') { if (!rep) { if (list.f === 'srv') { if (data) list.openGroups(); else list.f = 'ch'; } else list.f = 'ch'; } }
        else if (k === 'back') { if (list.marks.length) list.marks = []; else list.f = 'ch'; }
        else if (k === 'ok') { if (list.f === 'grp') { list.f = 'ch'; list.marks = []; } else if (b.sel === store.active && data) list.openGroups(); else { store.active = b.sel; save(); list.items = []; list.box.n = 0; app.start(); list.f = 'ch'; } }
        else if (k === 'long' || k === 'menu') { if (list.f === 'srv') serverMenu(b.sel); else groupMenu(list.groups[b.sel]); } else return false;
        return true; } };
function fav(c) { var l = favs(), i = l.indexOf(c.id); if (i < 0) l.push(c.id); else l.splice(i, 1); save(); if (group === '*fav') playlist = groupItems('*fav'); app.toast(i < 0 ? 'Zu den Favoriten hinzugefügt' : 'Aus den Favoriten entfernt'); }
function own() { return list.gid === '*fav' || list.gid[0] !== '*'; }
function hideCh(l) { var h = chide(), o = setOf(h); l.forEach(function (k) { if (!o[k]) h.push(k); }); save(); }
/** Zielbouquet waehlen und die Sender dorthin verschieben oder kopieren */
function target(m, copy, done) { var from = list.gid, gs = visible().filter(function (g) { return g.id !== from; });
    function go(id, name) { put(m, from, id, copy); done((m.length === 1 ? '„' + data.byId[m[0]].name + '“' : m.length + ' Sender') + ' nach „' + name + '“ ' + (copy ? 'kopiert' : 'verschoben')); }
    app.push(choice(copy ? 'Wohin kopieren?' : 'Wohin verschieben?', [['Neues Bouquet anlegen …', function () { ask('Name des neuen Bouquets', function (v) { var id = newGroup(v); go(id, groupName(id)); }); }]].concat(gs.map(function (g) { return [g.name, function () { go(g.id, g.name); }]; })), gs.length ? 1 : 0)); }
function sortMenu(c) { var r = [], n = list.items.length, at = list.box.sel, g = isOwn(list.gid) ? null : groupOf(list.gid), h = chide(), hid;
    if (own()) { r.push(['Verschieben', function () { list.cmove = true; }]); r.push(['Ganz nach oben', function () { moveChannel(list.gid, c.id, -n); list.again(c.id); }]); r.push(['Ganz nach unten', function () { moveChannel(list.gid, c.id, n); list.again(c.id); }]); }
    if (list.gid !== '*fav') r.push(['In anderes Bouquet verschieben', function () { target([c.id], false, function (t) { list.again(own() ? null : c.id, at); app.toast(t); }); }]);
    r.push(['In anderes Bouquet kopieren', function () { target([c.id], true, function (t) { list.again(c.id); app.toast(t); }); }]);
    if ((cin()[list.gid] || []).indexOf(c.id) >= 0) { if (places().moved[c.id]) r.push(['Zurück nach „' + groupName(c.cat) + '“', function () { takeOut([c.id], list.gid, true); list.again(null, at); app.toast('„' + c.name + '“ zurückgelegt'); }]); else r.push(['Aus diesem Bouquet entfernen', function () { takeOut([c.id], list.gid, false); list.again(null, at); app.toast('„' + c.name + '“ entfernt'); }]); }
    r.push(['Mehrere markieren', function () { list.cm = []; }]);
    if (list.gid !== '*fav' && !isOwn(list.gid)) r.push(['Ausblenden', function () { hideCh([c.id]); list.again(null); app.toast('„' + c.name + '“ ausgeblendet'); }]);
    hid = h.length ? (g ? ownOrder(g) : data.all).filter(function (q) { return h.indexOf(q.id) >= 0; }) : [];
    if (hid.length) r.push(['Ausgeblendete wieder zeigen (' + hid.length + ')', function () { function show(l) { var o = setOf(ids(l)); server().chide = chide().filter(function (k) { return !o[k]; }); save(); list.again(l[0].id); }
        app.push(choice('Wieder zeigen', [['Alle ' + hid.length, function () { show(hid); }]].concat(hid.map(function (q) { return [q.name, function () { show([q]); }]; })))); }]);
    if (g && cord()[g.id]) r.push(['Reihenfolge vom Server wiederherstellen', function () { delete cord()[g.id]; save(); list.again(c.id); }]);
    if (!own()) r.push(['Zum Verschieben bitte ein Bouquet öffnen', function () { list.openGroups(); }]);
    app.push(choice(c.name, r)); }
function markMenu(m) { var r = [], n = m.length, c = list.items[list.box.sel], o = setOf(m), first = list.items.filter(function (q) { return o[q.id]; })[0], rest = list.items.filter(function (q) { return !o[q.id]; });
    function done(t, id) { list.cm = null; list.again(id); app.toast(t); }
    if (own()) { if (c && !o[c.id]) r.push(['Vor „' + c.name + '“ verschieben', function () { moveChannels(list.gid, m, c.id); done(n + ' verschoben', first.id); }]);
        r.push(['Ganz nach oben', function () { moveChannels(list.gid, m, rest[0] && rest[0].id); done(n + ' verschoben', first.id); }]); r.push(['Ganz nach unten', function () { moveChannels(list.gid, m, null); done(n + ' verschoben', first.id); }]); }
    if (list.gid !== '*fav') r.push(['In anderes Bouquet verschieben', function () { var nx = list.items.slice(list.box.sel).filter(function (q) { return !o[q.id]; })[0]; target(m, false, function (t) { done(t, own() ? nx && nx.id : c && c.id); }); }]);
    r.push(['In anderes Bouquet kopieren', function () { target(m, true, function (t) { done(t, c && c.id); }); }]);
    var ad = setOf(cin()[list.gid] || []); if (m.every(function (k) { return ad[k]; })) r.push([isOwn(list.gid) ? 'Aus diesem Bouquet entfernen' : 'Zurück ins ursprüngliche Bouquet', function () { takeOut(m, list.gid, true); done(n + ' entfernt', null); }]);
    if (list.gid !== '*fav') { if (!isOwn(list.gid)) r.push(['Markierte ausblenden', function () { var nx = list.items.slice(list.box.sel).filter(function (q) { return !o[q.id]; })[0]; hideCh(m); done(n + ' ausgeblendet', nx && nx.id); }]);
        r.push(['Zu den Favoriten hinzufügen', function () { var f = favs(); m.forEach(function (k) { if (f.indexOf(k) < 0) f.push(k); }); save(); done(n + ' zu den Favoriten hinzugefügt', c && c.id); }]); }
    else r.push(['Aus den Favoriten entfernen', function () { server().fav = favs().filter(function (k) { return !o[k]; }); save(); done(n + ' aus den Favoriten entfernt', null); }]);
    r.push(['Markierung aufheben', function () { list.cm = null; }]); app.push(choice(n === 1 ? '1 Sender markiert' : n + ' Sender markiert', r)); }
function chanMenu(c) { var r = []; if (c) { r.push([favs().indexOf(c.id) < 0 ? 'Zu Favoriten hinzufügen' : 'Aus Favoriten entfernen', function () { fav(c); list.show(true); }]); if (data) r.push(['Sender verschieben, markieren, ausblenden', function () { sortMenu(c); }]); r.push(['EPG des Senders', function () { app.push(epgView(c)); }]); } r.push(['Hauptmenü', mainMenu]); app.push(choice(c ? c.name : 'Kanalliste', r)); }
function groupMenu(q) { var r = [], m = list.marks.slice(), n; if (!data || !q) return;
    function fresh(id, pos, t) { list.marks = []; list.groups = groupList(); var i = ids(list.groups).indexOf(id); if (i < 0) i = Math.max(0, Math.min(pos, list.groups.length - 1)); list.load(list.groups[i].id); list.openGroups(); if (group === '*all') playlist = groupItems('*all'); if (t) app.toast(t); }
    function hide(l) { var h = hidden(); l.forEach(function (k) { if (h.indexOf(k) < 0) h.push(k); }); save(); }
    if (m.length) { n = m.length; var pos = list.col.sel, star = q.id[0] === '*';
        r.push(['Markierte ausblenden', function () { var nx = list.groups.slice(pos).filter(function (g) { return m.indexOf(g.id) < 0; })[0]; hide(m); fresh(nx && nx.id, pos, n + ' ausgeblendet'); }]);
        r.push(['Nur Markierte anzeigen, andere ausblenden', function () { server().hide = ids(groups()).filter(function (k) { return m.indexOf(k) < 0; }); save(); fresh(m[0], 2, 'Nur noch ' + n + ' sichtbar'); }]);
        if (!star && m.indexOf(q.id) < 0) r.push(['Vor „' + q.name + '“ verschieben', function () { moveGroups(m, q.id); fresh(m[0], pos, n + ' verschoben'); }]);
        r.push(['Ganz nach oben', function () { var f = ids(ordered()).filter(function (k) { return m.indexOf(k) < 0; })[0]; moveGroups(m, f); fresh(m[0], 2, n + ' verschoben'); }]);
        r.push(['Ganz nach unten', function () { moveGroups(m, null); fresh(m[0], 2, n + ' verschoben'); }]);
        r.push(['Markierung aufheben', function () { list.marks = []; }]); app.push(choice(n === 1 ? '1 Bouquet markiert' : n + ' Bouquets markiert', r)); return; }
    if (q.id[0] !== '*') { r.push(['Verschieben', function () { list.moving = true; }]); r.push(['Markieren', function () { list.mark(); }]); r.push(['Ganz nach oben', function () { moveGroup(q.id, -1e6); fresh(q.id, 2); }]); r.push(['Ganz nach unten', function () { moveGroup(q.id, 1e6); fresh(q.id, 2); }]); r.push(['Ausblenden', function () { var p = list.col.sel; hide([q.id]); fresh(null, p, '„' + q.name + '“ ausgeblendet'); }]); }
    if (hidden().length) r.push(['Ausgeblendete wieder zeigen (' + hidden().length + ')', function () { var h = hidden().slice(), l = ordered().filter(function (g) { return h.indexOf(g.id) >= 0; }); app.push(choice('Wieder zeigen', [['Alle ' + l.length, function () { server().hide = []; save(); fresh(q.id, 0); }]].concat(l.map(function (g) { return [g.name, function () { server().hide = hidden().filter(function (k) { return k !== g.id; }); save(); fresh(g.id, 0); }]; })))); }]);
    if (isOwn(q.id)) { r.push(['Umbenennen', function () { ask('Name des Bouquets', function (v) { ownGroups().forEach(function (x) { if (x[0] === q.id) x[1] = v; }); save(); fresh(q.id, 0); }, q.name); }]);
        r.push(['Löschen', function () { app.push(choice('„' + q.name + '“ löschen?', [['Nein', function () {}], ['Ja, löschen', function () { var p = list.col.sel; deleteGroup(q.id); if (group === q.id) group = '*all'; fresh(null, p, '„' + q.name + '“ gelöscht, die Sender sind noch da'); playlist = groupItems(group); }]])); }]); }
    r.push(['Neues Bouquet anlegen', function () { ask('Name des neuen Bouquets', function (v) { fresh(newGroup(v), 2); }); }]);
    if (anyMoved()) r.push(['Alle verschobenen Sender zurücklegen', function () { resetPlaces(); fresh(q.id, 0, 'Alle Sender stehen wieder im ursprünglichen Bouquet'); playlist = groupItems(group); }]);
    if (order().length) r.push(['Reihenfolge vom Server wiederherstellen', function () { server().order = []; save(); fresh(q.id, 0); }]);
    if (r.length) app.push(choice(q.name, r)); else app.toast('Dieses Bouquet bleibt immer oben'); }
function serverMenu(i) { var s = store.servers[i]; app.push(choice(s.name, [['Bearbeiten', function () { form.open(i); }], ['Neuen Server hinzufügen', function () { form.open(null); }], ['Löschen', function () { app.push(choice('„' + s.name + '“ löschen?', [['Nein', function () {}], ['Ja, löschen', function () { store.servers.splice(i, 1); store.active = i < store.active ? store.active - 1 : i === store.active ? 0 : store.active; save(); app.clear(); app.start(); }]])); }]])); }
function mainMenu() { app.push(choice('Hauptmenü', [['Kanalliste', function () { app.clear(); app.push(list); }], ['Filme', function () { movies.open(false); }], ['Serien', function () { movies.open(true); }], ['Senderliste neu laden', function () { loadServer(function (e) { if (e) app.toast(e); else { playlist = groupItems(group); if (channel) channel = data.byId[channel.id] || channel; if (view === list) list.show(); app.toast(data.all.length + ' Sender geladen'); } }); }], ['Sender neu starten', function () { app.clear(); player.again(); }], ['Mini-TV: ' + mini().n.replace(/ \(.*/, ''), miniMenu], ['Server verwalten', function () { app.clear(); app.push(list); list.openServers(); }], ['Nach Updates suchen', function () { update(false); }], ['Testprotokoll', function () { app.push(logView()); }], ['StreamView beenden', app.exit]])); }

// --- Neue Version: nur ein Hinweis, installiert wird am PC mit Apps2Samsung
var UPD = 'https://api.github.com/repos/PepeSus123/streamview/releases/latest';
function newer(a, b) { function q(s) { return String(s).replace(/^v/i, '').split(/[.-]/).map(function (x) { return parseInt(x, 10) || 0; }); } var x = q(a), y = q(b), i, d; for (i = 0; i < Math.max(x.length, y.length); i++) { d = (x[i] || 0) - (y[i] || 0); if (d) return d > 0; } return false; }
function update(quiet) { if (quiet && now() - (store.updat || 0) < 20 * 3600) return; if (!quiet) app.toast('Suche nach Updates …');
    getJson(store.updurl || UPD, function (o) { var v = String(o && o.tag_name || '').replace(/^v/i, ''), f = arr(o && o.assets).some(function (a) { return /\.wgt$/i.test(a.name || ''); }), n = v && newer(v, VERSION);
        if (quiet && n && f && v !== store.updskip && (view || vod || form.on || asking)) return; store.updat = Math.round(now()); save(); log('Update-Suche: ' + (v || '?') + (f ? '' : ' ohne Samsung-Datei'));
        if (n && f && !(quiet && v === store.updskip)) app.push(updateView(v, String(o.body || ''))); else if (!quiet) app.toast(n ? 'Version ' + v + ' gibt es, die Samsung-Datei fehlt aber noch' : 'Du hast die neueste Version (' + VERSION + ')'); },
    function (e) { log('Update-Suche: ' + e); if (!quiet) app.toast('GitHub ist gerade nicht erreichbar'); }, 15000); }
function updateView(v, notes) { var t = notes.replace(/[#*`]/g, '').split('\n').map(function (l) { return l.trim(); }).join('\n') || 'Keine Angaben', off = 0;
    return { draw: function () { windowBg('Neue Version ' + v, false); text('Installiert ist ' + VERSION, 42, 62, 700, 30, 20, GREY); text('Was ist neu?', 42, 110, 700, 36, 24, ACC); off = para(t, 42, 152, 700, 500, 20, WHITE, false, off);
            text('So kommt sie auf den Fernseher', 790, 110, 450, 36, 24, ACC); para('1. Am PC diese Seite öffnen:\ngithub.com/PepeSus123/streamview/releases\n2. Die Datei mit der Endung .wgt herunterladen.\n3. Mit Apps2Samsung über die alte Version installieren.\n\nServer und Favoriten sollten dabei erhalten bleiben. Am besten denselben PC und dasselbe Samsung-Konto wie beim ersten Mal verwenden.', 790, 152, 450, 480, 20, WHITE);
            hints([['OK', 'Später'], ['P', 'Diese Version überspringen'], ['Hoch/Runter', 'Blättern']]); },
        key: function (k) { if (k === 'up') off = Math.max(0, off - 3); else if (k === 'down') off += 3; else if (k === 'ok') app.pop(); else if (k === 'play') { store.updskip = v; save(); app.pop(); app.toast('Version ' + v + ' wird nicht mehr gemeldet'); } else return k !== 'back'; return true; } }; }

function miniMenu() { app.push(choice('Mini-TV in der Kanalliste', MINI.filter(function (m) { return !m.gone; }).map(function (m) { var i = MINI.indexOf(m); return [m.n + (m === mini() ? '  (aktiv)' : ''), function () { store.mini = i; save(); log('Mini-TV: ' + m.n); app.clear(); app.push(list); app.toast(m.off ? 'Mini-TV ist aus' : m.n.replace(/ \(.*/, '') + ' ist aktiv. Stimmt das Bild?'); }]; }))); }

// --- Filme und Serien
var movies = (function () {
    var b = new Box(36, 77, 760, 35, 16), L = [], series = false, busy = false, err = '', no = 0, all = {}, dwellNo = 0, M = {};
    function S(v) { return v == null || typeof v === 'object' ? '' : String(v).trim(); }
    function film(q) { return { key: 'm' + q.stream_id, id: S(q.stream_id), title: S(q.name) || '?', label: '', cover: S(q.stream_icon), cat: S(q.category_id), ext: S(q.container_extension) || 'mp4', rate: parseFloat(q.rating) || 0, added: +q.added || 0, series: false }; }
    function serie(q) { return { id: S(q.series_id), title: S(q.name) || '?', label: '', cover: S(q.cover), cat: S(q.category_id), plot: S(q.plot), info: [S(q.genre), (S(q.releaseDate) || S(q.release_date)).substr(0, 4)].filter(Boolean).join(' · '), rate: parseFloat(q.rating) || 0, added: +q.last_modified || 0, folder: true }; }
    function episodes(r, sv) { var o = r && r.episodes, l = []; function add(x, n) { arr(x).forEach(function (e) { if (e.id == null) return; var i = e.info && !Array.isArray(e.info) ? e.info : {}, a = +(e.season || n) || 1, k = +e.episode_num || 0, lab = 'S' + pad(a) + 'E' + pad(k), d = Math.round((+i.duration_secs || 0) / 60); l.push({ key: 'e' + e.id, id: S(e.id), title: S(e.title) || lab, label: lab, show: sv.title, cover: S(i.movie_image) || sv.cover, ext: S(e.container_extension) || 'mp4', plot: S(i.plot), info: d ? d + ' min' : '', rate: 0, series: true, full: true, o: a * 10000 + k }); }); }
        if (Array.isArray(o)) o.forEach(function (x, i) { if (Array.isArray(x)) add(x, i + 1); else add([x], 1); }); else if (o) Object.keys(o).forEach(function (n) { add(o[n], n); }); return l.sort(function (x, y) { return x.o - y.o; }); }
    function top() { return L[L.length - 1]; }
    function open(l) { if (top()) top().sel = b.sel; L.push(l); b.n = (l.cats || l.items).length; b.sel = l.sel || 0; dwell(); redraw(); }
    function back() { no++; busy = false; err = ''; if (L.length < 2) return false; L.pop(); b.n = (top().cats || top().items).length; b.sel = top().sel || 0; dwell(); return true; }
    /** Antwortet bei M3U-Listen aus der geladenen Datei, in derselben Form wie der Server */
    function fromList(a, ok) { var m = data && data.m3u, l = m ? series ? m.series : m.vod : [], c = /category_id=(.*)$/.exec(a), o = {}, r = [], id; if (!data) { err = 'Die Senderliste ist noch nicht geladen'; return; }
        if (/categories$/.test(a)) { l.forEach(function (v) { if (!o[v.cat]) { o[v.cat] = 1; r.push({ category_id: v.cat, category_name: v.cat }); } }); ok(r); } else if (c) { id = decodeURIComponent(c[1]); ok(l.filter(function (v) { return v.cat === id; })); } else ok(l); }
    function load(a, ok) { if (isM3u(server())) { no++; busy = false; err = ''; fromList(a, ok); redraw(); return; } var my = ++no; busy = true; err = ''; redraw(); api(server(), a, function (r) { if (my !== no) return; busy = false; ok(r); redraw(); }, function (e) { if (my !== no) return; busy = false; err = e; log('Filme: ' + e); redraw(); }, 120000); }
    function sorted(l) { var m = store.sort == null ? 2 : store.sort; l = l.slice(); if (m === 1) l.sort(function (x, y) { return x.title.toLowerCase() < y.title.toLowerCase() ? -1 : 1; }); else if (m === 2) l.sort(function (x, y) { return y.added - x.added; }); return l; }
    function root() { L = []; b.n = 0; b.sel = 0; load(series ? 'get_series_categories' : 'get_vod_categories', function (r) { var c = [{ id: '*cont', name: 'Weiterschauen' }, { id: '*new', name: series ? 'Zuletzt aktualisiert' : 'Neu hinzugefügt' }, { id: '*all', name: series ? 'Alle Serien' : 'Alle Filme' }].concat(arr(r).map(function (q) { return { id: String(q.category_id), name: S(q.category_name) || '?' }; })); open({ title: '', cats: c }); }); }
    function items(r) { return isM3u(server()) ? r : arr(r).map(series ? serie : film).filter(function (q) { return q.id; }); }
    function catalog(ok) { var k = String(series); if (all[k] && Date.now() - all[k].t < 36e5) { ok(all[k].l); return; } load(series ? 'get_series' : 'get_vod_streams', function (r) { all = {}; all[k] = { t: Date.now(), l: items(r) }; log(all[k].l.length + (series ? ' Serien' : ' Filme')); ok(all[k].l); }); }
    function list2(t, raw, fix) { open({ title: t, raw: raw, items: fix ? raw : sorted(raw), fix: fix }); }
    function openCat(c) { var m; if (c.id === '*cont') { m = poss(); list2(c.name, Object.keys(m).filter(function (k) { return m[k][0] > 0 && !!m[k][3].series === series; }).sort(function (x, y) { return m[y][2] - m[x][2]; }).map(function (k) { return m[k][3]; }), true); }
        else if (c.id === '*new') catalog(function (l) { list2(c.name, l.slice().sort(function (x, y) { return y.added - x.added; }).slice(0, 200), true); }); else if (c.id === '*all') catalog(function (l) { list2(c.name, l); });
        else load((series ? 'get_series' : 'get_vod_streams') + '&category_id=' + encodeURIComponent(c.id), function (r) { list2(c.name, items(r)); }); }
    function openItem(v) { if (!v.folder) { play(v); return; } if (v.eps) { folge(v.eps); return; } load('get_series_info&series_id=' + v.id, function (r) { folge(episodes(r, v)); });
        function folge(e) { var i, k = 0, p; if (!e.length) { err = 'Keine Folgen gefunden'; return; } for (i = 0; i < e.length; i++) { p = resume(e[i]); if (p) k = p[0] < 0 ? Math.min(i + 1, e.length - 1) : i; } open({ title: v.title, items: e, eps: true, fix: true, sel: k }); } }
    function play(v) { var l = top().items, i = l.indexOf(v), p = resume(v), e = top().eps; top().sel = b.sel; function go(from) { if (e) app.video(l, i, from); else app.video([v], 0, from); } if (p && p[0] > 0) app.push(choice(v.title, [['Fortsetzen bei ' + dur(p[0]), function () { go(p[0]); }], ['Von Anfang an', function () { go(0); }]])); else go(0); }
    function dwell() { touch(); clearTimeout(dwellNo); dwellNo = setTimeout(function () { var l = top(), v = l && !l.cats && l.items[b.sel]; if (v && view === M) M.info(v); }, 500); }
    M.info = function (v) { if (v.folder || v.series || v.full || v.plot) return; v.full = true;
        api(server(), 'get_vod_info&vod_id=' + v.id, function (r) { var i = r && r.info; if (!i || Array.isArray(i)) { redraw(); return; } var d = Math.round((+i.duration_secs || 0) / 60); v.plot = S(i.plot) || S(i.description); v.info = [S(i.genre), (S(i.releasedate) || S(i.release_date)).substr(0, 4), d ? d + ' min' : ''].filter(Boolean).join(' · '); if (!v.cover) v.cover = S(i.movie_image); redraw(); }, function () { redraw(); }, 15000); };
    M.select = function (q) { var l = top(); if (l && l.items === q.l && view !== M) { b.sel = q.i; l.sel = q.i; } };
    M.reset = function () { L = []; all = {}; no++; busy = false; };
    M.open = function (s) { if (!server()) return; var same = series === s && L.length; series = s; if (!same) { no++; busy = false; L = []; } app.clear(); app.push(M); };
    M.show = function () { if (!L.length && !busy) root(); dwell(); };
    M.draw = function () { var l = top(), kind = series ? 'Serien' : 'Filme', v, i, y, h, wide;
        windowBg(l && l.title ? kind + ' – ' + l.title : kind, false); if (busy) text('Wird geladen …', 36, 300, 760, 40, 24, ACC, 'C'); else if (err) text(err, 36, 300, 760, 40, 22, '#e8d800', 'C');
        if (l && !busy) { if (l.cats) b.draw(function (i, y) { text(l.cats[i].name, 56, y, 730, 35, 24, l.cats[i].id[0] === '*' ? ACC : WHITE); }); else { if (!l.items.length && !err) text('Nichts vorhanden', 36, 300, 760, 40, 24, GREY, 'C');
            b.draw(function (i, y, s) { var q = l.items[i], p = q.folder ? null : resume(q), x = 72; frame(46, y + 11, 13, 13, 1.5, p ? ACC : '#707070'); if (p) rect(48, y + 13, 9 * (p[0] < 0 ? 1 : p[1] ? p[0] / p[1] : .5), 9, p[0] < 0 ? '#20c020' : ACC); if (q.label) x += text(q.label, x, y, 100, 35, 20, s ? WHITE : ACC) + 12; text(!l.eps && q.show ? q.show + ' – ' + q.title : q.title, x, y, 720 - x, 35, 23, WHITE); if (q.rate > 0) text(q.rate.toFixed(1), 720, y, 66, 35, 19, s ? WHITE : ACC, 'R'); });
            text((b.n ? b.sel + 1 : 0) + ' / ' + b.n, 640, 50, 156, 24, 16, GREY, 'R'); v = l.items[b.sel];
            if (v) { i = image(v.cover); wide = i && i.width > i.height; h = wide ? 215 : 300; if (i) pic(i, 838, 80, 402, h); else { rect(938, 80, 200, 300, 'rgba(48,48,48,.5)'); text('Kein Bild', 938, 80, 200, 300, 18, GREY, 'C'); }
                y = 80 + h + 8; para(v.title, 838, y, 402, 70, 24, ACC); y += width(v.title, 24) > 395 ? 70 : 36; if (v.info) { text(v.info, 838, y, 402, 26, 18, GREY); y += 30; } para(v.plot || (v.full || v.folder ? 'Keine Beschreibung' : ''), 838, y, 402, 662 - y, 19, WHITE); } } }
        hints([['<', L.length > 1 ? 'Zurück' : ''], ['OK', l && (l.cats || (l.items[b.sel] || {}).folder) ? 'Öffnen' : 'Abspielen'], ['P', series ? 'Zu den Filmen' : 'Zu den Serien'], ['OK lang', 'Suchen und sortieren'], ['CH', 'Seite']]); };
    function search() { ask(series ? 'Serie suchen' : 'Film suchen', function (q) { var z = q.toLowerCase(); catalog(function (l) { list2('Suche: ' + q, l.filter(function (v) { return v.title.toLowerCase().indexOf(z) >= 0; })); }); }); }
    M.key = function (k, rep) { var l = top(), r;
        if (k === 'up' || k === 'down') { b.move(k === 'up' ? -1 : 1, rep); dwell(); } else if (k === 'chup' || k === 'chdn') { b.page(k === 'chup' ? -1 : 1); dwell(); }
        else if (k === 'ok' || k === 'right') { if (rep || busy) return true; if (!l) { root(); return true; } err = ''; if (l.cats) openCat(l.cats[b.sel]); else if (l.items[b.sel] && (k === 'ok' || l.items[b.sel].folder)) openItem(l.items[b.sel]); }
        else if (k === 'left') { if (!rep) back(); } else if (k === 'back') return back(); else if (k === 'play') { if (!rep) { series = !series; root(); } } else if (k === 'blue') search();
        else if (k === 'long' || k === 'menu' || k === 'yellow') { r = [[series ? 'Serie suchen' : 'Film suchen', search]]; if (!l || !l.fix) [[2, 'Neueste zuerst'], [1, 'A bis Z'], [0, 'Reihenfolge vom Server']].forEach(function (q) { r.push(['Sortieren: ' + q[1] + ((store.sort == null ? 2 : store.sort) === q[0] ? '  (aktiv)' : ''), function () { store.sort = q[0]; save(); if (l && l.raw && !l.fix) { l.items = sorted(l.raw); b.sel = 0; dwell(); } }]); }); r.push(['Hauptmenü', mainMenu]); app.push(choice(series ? 'Serien' : 'Filme', r)); } else return false; return true; };
    return M;
})();

// --- Einzelne Texteingabe
var asking = null;
function ask(t, cb, v) { asking = cb; $('atitle').textContent = t; $('ai').value = v || ''; $('ask').style.display = 'block'; setTimeout(function () { if (asking) $('ai').focus(); }, 50); }
function askKey(c) { var f = asking, v = $('ai').value.trim(); if (c !== 13 && c !== 65376 && c !== 65385 && c !== 10009) return; asking = null; $('ai').blur(); $('ask').style.display = 'none'; if ((c === 13 || c === 65376) && v) f(v); redraw(); }

function choice(title, rows, sel) { var n = Math.min(rows.length, 10), w = 760, h = n * 44 + 92, y = (720 - h) / 2, b = new Box(280, y + 70, 720, 44, 10); b.n = rows.length; b.sel = sel || 0; var v = { over: true,
    draw: function () { rect(260, y, w, h, 'rgba(0,0,0,.94)'); frame(260, y, w, h, 2, '#9a9a9a'); text(title, 284, y + 12, 710, 44, 28, ACC, 'L', true); b.draw(function (i, yy) { text(rows[i][0], 294, yy, 690, 44, 24, WHITE); }); },
    key: function (k, rep) { if (k === 'up') b.move(-1, rep); else if (k === 'down') b.move(1, rep); else if (k === 'ok') { app.pop(); rows[b.sel][1](); } else if (k === 'left') app.pop(); else return k !== 'back'; return true; } }; return v; }

function epgView(c) { var b = new Box(36, 77, 640, 35, 16), l = null, v = { draw: function () { windowBg(c.name, false); if (!l || !l.length) { text(l ? 'Keine EPG-Daten' : 'EPG wird geladen …', 36, 200, 640, 40, 24, GREY, 'C'); hints([['Zurück', 'Schließen']]); return; } var t = now();
        b.draw(function (i, y, s) { var e = l[i], d = new Date(e.a * 1000), on = e.a <= t && e.b > t; text(DAYS[d.getDay()].substr(0, 2) + ' ' + pad(d.getDate()) + '.' + pad(d.getMonth() + 1) + '.', 46, y, 90, 35, 19, s ? WHITE : GREY); text(clock(e.a), 140, y, 62, 35, 21, s ? WHITE : ACC); text(e.t, 212, y, 455, 35, 22, on && !s ? PRIME : e.b < t && !s ? GREY : WHITE); });
        var e = l[b.sel], d = new Date(e.a * 1000); para(e.t, 730, 72, 510, 84, 27, ACC); text(DAYS[d.getDay()] + ', ' + clock(e.a) + ' – ' + clock(e.b) + '  (' + Math.round((e.b - e.a) / 60) + ' min)', 730, 160, 510, 30, 19, WHITE); para(e.d || 'Keine Beschreibung', 730, 205, 510, 445, 21, WHITE); hints([['CH', 'Seite'], ['OK', 'Sender einschalten'], ['Zurück', 'Schließen']]); },
    key: function (k, rep) { if (k === 'up') b.move(-1, rep); else if (k === 'down') b.move(1, rep); else if (k === 'chup') b.page(-1); else if (k === 'chdn') b.page(1); else if (k === 'left') app.pop(); else if (k === 'ok') { var p = index(c) >= 0 ? group : list.gid; app.clear(true); app.zap(c, p); } else return k !== 'back'; return true; } };
    function got(e) { l = e; b.n = e.length; b.sel = 0; var t = now(); for (var i = 0; i < e.length; i++) if (e[i].b > t) { b.sel = i; break; } redraw(); }
    if (isM3u(server())) got([]); else api(server(), 'get_simple_data_table&stream_id=' + c.id, function (r) { var e = events(r), t = now() - 7200; e = e.filter(function (q) { return q.b > t; }); got(e.length ? e : near(c) || []); }, function () { got(near(c) || []); }); return v; }

function device() { var l = ['StreamView ' + VERSION]; try { l.push('Modell ' + window.webapis.productinfo.getRealModel()); } catch (e) { try { l.push('Modell ' + window.webapis.productinfo.getModel()); } catch (f) {} } try { l.push('Firmware ' + window.webapis.productinfo.getFirmware()); } catch (e) {} try { l.push('Tizen ' + window.tizen.systeminfo.getCapability('http://tizen.org/feature/platform.version')); } catch (e) {} l.push(player.has() ? 'AVPlay vorhanden' : 'AVPlay FEHLT'); return l.join('   '); }
function logView() { var off = 0; return { draw: function () { windowBg('Testprotokoll', false); para(device() + '\n' + navigator.userAgent, 42, 66, 1196, 80, 17, ACC); var n = 20, e = logs.length - off, a = Math.max(0, e - n), i; for (i = a; i < e; i++) text(logs[i], 42, 150 + (i - a) * 25, 1196, 25, 17, /FEHLER|Player:/.test(logs[i]) ? ACC : WHITE); hints([['Zurück', 'Schließen']]); text('Zum Melden diese Seite abfotografieren, Zugangsdaten stehen nicht drin.', 300, 672, 940, 31, 18, GREY, 'R'); },
    key: function (k) { if (k === 'up') off = Math.min(Math.max(0, logs.length - 20), off + 5); else if (k === 'down') off = Math.max(0, off - 5); else return k !== 'back'; return true; } }; }

// --- Eingabe der Serverdaten
var form = { i: 0, edit: null, typing: false, busy: false,
    open: function (n) { var s = n == null ? {} : store.servers[n]; form.edit = n; form.i = n == null ? 1 : 1; form.busy = false; $('f0').value = s.name || ''; $('f1').value = s.url || 'http://'; $('f2').value = s.user || ''; $('f3').value = s.pass || ''; $('ftitle').textContent = n == null ? (store.servers.length ? 'Neuer Server' : 'Willkommen bei StreamView') : 'Server bearbeiten'; $('msg').textContent = ''; $('form').style.display = 'block'; form.on = true; form.type(s.type === 'm3u'); },
    close: function () { form.stop(); form.on = false; $('form').style.display = 'none'; redraw(); },
    /** Reihenfolge auf dem Schirm: Art, Name, Adresse, Benutzer, Passwort, Speichern */
    go: function (d) { var l = form.m3u ? [5, 0, 1, 4] : [5, 0, 1, 2, 3, 4], i = l.indexOf(form.i); form.i = l[Math.max(0, Math.min(l.length - 1, i + d))]; },
    type: function (m) { form.m3u = m; $('f5').innerHTML = m ? 'Xtream-Zugang &nbsp;·&nbsp; <b>M3U-Link</b>' : '<b>Xtream-Zugang</b> &nbsp;·&nbsp; M3U-Link'; $('r2').style.display = $('r3').style.display = m ? 'none' : 'block'; $('l1').textContent = m ? 'M3U-Link' : 'Adresse'; form.mark(); },
    mark: function () { for (var j = 0; j < 6; j++) $('f' + j).className = (j >= 4 ? 'b' : '') + (j === form.i ? form.typing ? ' e' : ' f' : ''); },
    stop: function () { form.typing = false; if (document.activeElement) document.activeElement.blur(); form.mark(); },
    key: function (k, code) {
        if (form.typing) { if (code === 65376 || code === 13) { form.stop(); form.go(1); form.mark(); } else if (code === 65385 || code === 10009) form.stop(); else if (code === 38 || code === 40) { form.stop(); form.go(code === 38 ? -1 : 1); form.mark(); } return; }
        if (k === 'up') form.go(-1); else if (k === 'down') form.go(1); else if ((k === 'left' || k === 'right') && form.i === 5) form.type(!form.m3u); else if (k === 'back') { if (store.servers.length) form.close(); else app.exit(); return; }
        else if (k === 'ok') { if (form.i === 5) { form.type(!form.m3u); return; } if (form.i === 4) { form.save(); return; } var q = $('f' + form.i); form.typing = true; q.focus(); try { q.setSelectionRange(q.value.length, q.value.length); } catch (e) {} } form.mark(); },
    /** Geprueften Server uebernehmen; gleiche Quelle behaelt Favoriten, Bouquets und Reihenfolge */
    store: function (s, name) { var tag = form.edit, old = tag == null ? null : store.servers[tag], m3 = s.type === 'm3u'; s.name = name || s.url.replace(/^https?:\/\//, '').replace(/[:\/].*$/, '');
        if (old && (m3 ? old.type === 'm3u' : old.url === s.url && old.user === s.user && old.type !== 'm3u')) Object.keys(old).forEach(function (k) { if (['name', 'url', 'user', 'pass', 'type'].indexOf(k) < 0) s[k] = old[k]; });
        if (old) { store.servers[tag] = s; store.active = tag; } else { store.servers.push(s); store.active = store.servers.length - 1; } save(); form.close(); app.clear(); app.start(); },
    saveM3u: function (name, u) { if (!/^https?:\/\//i.test(u)) u = 'http://' + u; if (!/^https?:\/\/[^\/\s]+\/./i.test(u)) { $('msg').textContent = 'Bitte den kompletten M3U-Link eintragen.'; return; } form.busy = true; $('msg').textContent = 'Die Liste wird geladen …';
        getText(u, function (t) { form.busy = false; if (!form.on) return; var r = parseM3u(t); if (!r) { $('msg').textContent = 'Unter dieser Adresse liegt keine M3U-Liste.'; return; } if (!r.all.length && !r.vod.length && !r.series.length) { $('msg').textContent = 'Die Liste enthält keine Sender.'; return; } form.store({ type: 'm3u', url: u, user: '', pass: '' }, name); },
            function (e) { form.busy = false; $('msg').textContent = e + '. Adresse und Internetverbindung prüfen.'; }, 120000); },
    save: function () { if (form.busy) return; if (form.m3u && !/[?&]username=[^&]+.*[?&]password=|[?&]password=[^&]+.*[?&]username=/.test($('f1').value)) { form.saveM3u($('f0').value.trim(), $('f1').value.trim()); return; } var v = [0, 1, 2, 3].map(function (j) { return $('f' + j).value.trim(); }), m, u = v[1]; function par(n) { m = new RegExp('[?&]' + n + '=([^&#]*)').exec(v[1]); if (!m) return ''; try { return decodeURIComponent(m[1].replace(/\+/g, ' ')); } catch (e) { return m[1]; } }
        if (par('username')) { v[2] = par('username'); v[3] = par('password'); $('f2').value = v[2]; $('f3').value = v[3]; }
        if (!/^https?:\/\//i.test(u)) u = 'http://' + u; u = u.replace(/[?#].*$/, '').replace(/\/(get|player_api|xmltv)\.php$/i, '').replace(/\/c\/?$/, '').replace(/\/+$/, '');
        if (!/^https?:\/\/[^\/\s]+/i.test(u)) { $('msg').textContent = 'Bitte die Adresse eintragen.'; return; } if (!v[2] || !v[3]) { $('msg').textContent = 'Bitte Benutzername und Passwort eintragen.'; return; }
        $('f1').dataset.link = form.m3u ? v[1] : ''; if (!form.m3u) $('f1').value = u; form.busy = true; $('msg').textContent = 'Anmeldung wird geprüft …'; var s = { url: u, user: v[2], pass: v[3] }, link = $('f1').dataset.link || '';
        api(s, '', function (r) { form.busy = false; if (!form.on) return; var q = r && r.user_info; if (!q || String(q.auth) === '0') { $('msg').textContent = 'Benutzername oder Passwort falsch.'; return; } if (q.status && q.status !== 'Active') { $('msg').textContent = 'Der Zugang ist nicht aktiv (' + q.status + ').'; return; }
            form.store(s, v[0]); },
            function (e) { form.busy = false; if (link && form.on) { form.saveM3u(v[0], link); return; } $('msg').textContent = e + '. Adresse und Internetverbindung prüfen.'; }, 20000); } };

// --- Gesamtbild
function paint() { var i, a; g.clearRect(0, 0, 1280, 720); if (form.on) return;
    if (!view) { if (detail && (channel || vod)) details(); else if (bar > Date.now() || !(channel || vod)) infobar(); if (!detail && player.state && player.state !== 'aus' && !(bar > Date.now())) { a = width(player.state, 22) + 50; rect(640 - a / 2, 620, a, 46, 'rgba(0,0,0,.8)'); text(player.state, 640 - a / 2, 620, a, 46, 22, WHITE, 'C'); } }
    else { a = [view]; for (i = stack.length - 1; a[0].over && i >= 0; i--) a.unshift(stack[i]); a.forEach(function (v) { v.draw(); }); }
    if (digits) { rect(1080, 60, 160, 76, 'rgba(0,0,0,.85)'); frame(1080, 60, 160, 76, 2, ACC); text(digits, 1080, 60, 160, 76, 46, WHITE, 'C'); }
    if (toastT) { a = Math.min(1100, width(toastT, 22) + 60); rect(640 - a / 2, 490, a, 54, 'rgba(0,0,0,.94)'); frame(640 - a / 2, 490, a, 54, 2, ACC); text(toastT, 640 - a / 2 + 20, 490, a - 40, 54, 22, WHITE, 'C'); } }

// --- Tasten
var KEYS = { 37: 'left', 38: 'up', 39: 'right', 40: 'down', 13: 'ok', 10009: 'back', 27: 'back', 427: 'chup', 33: 'chup', 428: 'chdn', 34: 'chdn', 403: 'red', 404: 'green', 405: 'yellow', 406: 'blue', 457: 'info', 458: 'guide', 10073: 'chlist', 10190: 'prev', 10252: 'play', 415: 'play', 19: 'play', 413: 'stop', 10133: 'menu', 18: 'menu', 412: 'rew', 417: 'ff', 10182: 'exit' };
function tv(k, rep) {
    if (vod) { if (k === 'left' || k === 'right') { if (!detail) seekBy(k === 'left' ? -10 : 10); } else if (k === 'rew' || k === 'ff') seekBy(k === 'rew' ? -60 : 60); else if (k === 'ok' || k === 'play') { if (!rep) { if (detail) detail = false; else { player.toggle(); app.bar(player.paused); } } }
        else if (k === 'up' || k === 'down') app.bar(); else if (k === 'chup' || k === 'chdn') { var j = vod.i + (k === 'chup' ? 1 : -1); if (!rep && vod.l[j]) app.video(vod.l, j, 0); } else if (k === 'long' || k === 'info') detail = !detail; else if (k === 'menu' || k === 'yellow') mainMenu(); else if (k === 'back') { if (detail) detail = false; else app.vodBack(); } else if (k === 'stop') app.vodBack(); redraw(); return; }
    if (k === 'chup') app.step(1); else if (k === 'chdn') app.step(-1);
    else if (k === 'ok' || k === 'up' || k === 'down' || k === 'chlist') { if (rep) return; detail = false; app.push(list); if (k === 'up') list.box.move(-1); if (k === 'down') list.box.move(1); }
    else if (k === 'left') { if (!rep) { app.push(list); if (data) list.openGroups(); } }
    else if (k === 'right' || k === 'guide') { if (!rep && channel && data) { detail = false; app.push(epgView(channel)); } }
    else if (k === 'long' || k === 'info') { if (detail) { detail = false; } else if (bar > Date.now() && channel) detail = true; else app.bar(); }
    else if (k === 'menu' || k === 'yellow') mainMenu(); else if (k === 'prev' || k === 'red') { if (prev) { var p = prev; app.zap(p.c, p.g); } } else if (k === 'play' || k === 'stop') { player.toggle(); app.bar(player.paused); }
    else if (k === 'back') { if (detail) detail = false; else if (bar > Date.now()) bar = 0; else mainMenu(); } redraw(); }
function press(k, rep) { if (view && k === 'rew') k = 'chup'; if (view && k === 'ff') k = 'chdn'; if (k === 'exit') { app.exit(); return; } if (!view) { tv(k, rep); return; } if (!view.key(k, rep)) { if (k === 'back') app.pop(); else if (k === 'yellow' || k === 'menu') mainMenu(); } redraw(); }
function digit(n) { if (view ? view !== list : vod) return; digits = (digits + n).substr(-5); clearTimeout(digitNo); digitNo = setTimeout(function () { var n = +digits - 1, l = view === list ? list.items : playlist; digits = ''; if (l[n]) { if (view === list) { list.f = 'ch'; list.box.sel = n; touch(); } else app.zap(l[n]); } else if (n >= 0) app.toast('Programmplatz ' + (n + 1) + ' gibt es nicht'); redraw(); }, 1600); redraw(); }
var okNo = 0, okDown = false;
document.addEventListener('keydown', function (e) { var c = e.keyCode, k = KEYS[c]; if (asking) { if (c === 13 || c === 10009) e.preventDefault(); askKey(c); return; } if (form.on) { if (!form.typing || c === 10009 || c === 13 || c === 38 || c === 40) e.preventDefault(); form.key(k, c); return; }
    if (c >= 48 && c <= 57) { digit(c - 48); return; } if (!k) return; e.preventDefault();
    if (k === 'ok') { if (okDown) return; okDown = true; okNo = setTimeout(function () { okNo = 0; press('long', false); }, 650); return; } press(k, e.repeat); });
document.addEventListener('keyup', function (e) { if (e.keyCode !== 13) return; okDown = false; if (okNo) { clearTimeout(okNo); okNo = 0; if (!form.on) press('ok', false); } });
document.addEventListener('visibilitychange', function () { if (document.hidden) { if (vod) savePos(); player.sleep(); } else if (!form.on && (channel || vod)) { player.again(); app.bar(); setTimeout(function () { update(true); }, 8000); } });
var ticks = 0;
setInterval(function () { if (form.on) return; if (vod && !player.paused && player.ready() && ++ticks % 15 === 0) savePos(); if (channel && !vod && settled) need(channel); if (!view && (bar > Date.now() - 1500 || !(channel || vod))) redraw(); else if (view && new Date().getSeconds() === 0) { if (view === list) list.fetch(); redraw(); } }, 1000);
try { ['0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'ChannelUp', 'ChannelDown', 'ChannelList', 'PreviousChannel', 'MediaPlayPause', 'MediaPlay', 'MediaPause', 'MediaStop', 'MediaRewind', 'MediaFastForward', 'ColorF0Red', 'ColorF1Green', 'ColorF2Yellow', 'ColorF3Blue', 'Info', 'Guide'].forEach(function (n) { try { window.tizen.tvinputdevice.registerKey(n); } catch (e) {} }); } catch (e) {}
try { window.webapis.appcommon.setScreenSaver(window.webapis.appcommon.AppCommonScreenSaverState.SCREEN_SAVER_OFF); } catch (e) {}
log(device()); setTimeout(redraw, 300); setTimeout(redraw, 1500); app.start(); setTimeout(function () { update(true); }, 12000);
})();
