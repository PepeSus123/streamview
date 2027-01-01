package de.pepesus.streamview

/** Filme und Serien im Aufbau der Kraven-MovieSelection mit grossem Cover. */
class MovieScreen(a: MainActivity, private var series: Boolean, private val preset: Preset? = null) : Screen(a) {
    class Preset(val title: String, val items: List<Vod>, val sel: Int)
    companion object { var last: MovieScreen? = null
        private val kept = HashMap<String, Pair<Long, java.lang.ref.SoftReference<List<Vod>>>>()
        /** Komplette Film- oder Serienliste, eine Stunde im Speicher gehalten. Im Hintergrund aufrufen. */
        fun catalog(d: ServerData, series: Boolean): List<Vod> { val s = d.server; if (!s.xtream) return local(d.vodM3u, series); val k = s.id + series
            synchronized(kept) { kept[k]?.let { (t, r) -> if (nowSec() - t < 3600) r.get()?.let { return it } } }
            val l = if (series) Xtream(s).series(null) else Xtream(s).vod(null); synchronized(kept) { kept[k] = nowSec() to java.lang.ref.SoftReference(l) }; return l }
        private fun local(m3u: List<Vod>, series: Boolean): List<Vod> = if (!series) m3u.filter { it.label.isEmpty() } else m3u.filter { it.label.isNotEmpty() }.groupBy { it.title.replace(epi, "").trim() to it.cat }.map { (k, v) -> Vod("g" + k.first.hashCode(), k.first, k.first, v[0].cover, k.second, "", true, v.last().added) }
        private val epi = Regex("[\\s._-]*[Ss]\\d{1,2}\\s*[Ee]\\d{1,3}.*$") }
    private class Level(val title: String, val cats: List<Category>?, val items: List<Vod>, var sel: Int = 0, val eps: Boolean = false, val raw: List<Vod> = items)
    private val stackL = ArrayList<Level>(); private val list = ListBox(36f, 77f, 760f, 35f, 16)
    private val s = Core.data!!.server; private val m3u = Core.data!!.vodM3u; private var busy = false; private var err = ""; private var token = 0
    private var sort = Core.str("vodsort", "2").toIntOrNull() ?: 2; private var all: List<Vod>? = null; private var cats: List<Category> = emptyList(); private var off = HashSet<String>()
    init { if (preset != null) open(Level(preset.title, null, preset.items, preset.sel)) else root() }
    override fun shown() { last = this; if (cats.isNotEmpty() && Core.list(hk(), s).toHashSet() != off) rootLevel() }
    private fun hk() = if (series) "hides" else "hidem"
    override val pig: android.graphics.RectF? = null

    private fun bg(work: () -> Unit) { busy = true; err = ""; val t = ++token
        Core.io.execute { val e = try { work(); null } catch (x: Throwable) { Net.msg(x) }; Core.ui.post { if (t == token) { busy = false; err = e ?: ""; a.draw() } } } }
    private fun post(t: Int, f: () -> Unit) = Core.ui.post { if (t == token) f() }
    private fun open(l: Level) { stackL.lastOrNull()?.sel = list.sel; stackL.add(l); list.size = l.cats?.size ?: l.items.size; list.sel = l.sel; dwell() }
    private fun back(): Boolean { if (stackL.size <= 1) return false; token++; busy = false; stackL.removeAt(stackL.size - 1); val l = stackL.last(); list.size = l.cats?.size ?: l.items.size; list.sel = l.sel; return true }

    private fun root() {
        stackL.clear(); list.size = 0; all = null; err = ""; cats = emptyList()
        if (!s.xtream) { cats = src().map { it.cat }.distinct().map { Category(it, it) }; rootLevel(); return }
        bg { val t = token; val c = Xtream(s).categories(if (series) "series" else "vod"); post(t) { cats = c; rootLevel() } }
    }
    private fun rootLevel() {
        stackL.clear(); off = Core.list(hk(), s).toHashSet()
        val head = listOf(Category("*cont", "Weiterschauen"), Category("*new", if (series) "Zuletzt aktualisiert" else "Neu hinzugefügt"), Category("*all", if (series) "Alle Serien" else "Alle Filme"))
        open(Level(if (series) "Serien" else "Filme", head + cats.filter { it.id !in off }, emptyList()))
    }
    private fun src(): List<Vod> = local(m3u, series)
    private fun loadAll(): List<Vod> = all ?: catalog(Core.data!!, series).also { all = it }
    /** Alles ausser den ausgeblendeten Kategorien. */
    private fun shownAll() = loadAll().let { l -> if (off.isEmpty()) l else l.filter { it.cat !in off } }
    private fun sorted(l: List<Vod>) = when (sort) { 1 -> l.sortedBy { it.title.lowercase() }; 2 -> l.sortedByDescending { it.added }; else -> l }

    private fun openCat(c: Category) {
        if (c.id == "*cont") { open(Level("Weiterschauen", null, Core.continueList(s).filter { it.label.isNotEmpty() == series })); return }
        bg { val t = token; val l = when (c.id) { "*new" -> shownAll().sortedByDescending { it.added }.take(200); "*all" -> shownAll()
            else -> if (!s.xtream) src().filter { it.cat == c.id } else if (series) Xtream(s).series(c.id) else Xtream(s).vod(c.id) }
            val o = if (c.id == "*new") l else sorted(l); post(t) { open(Level(c.name, null, o, raw = l)) } }
    }
    private fun openItem(v: Vod) {
        if (!v.series) { play(v); return }
        bg { val t = token; val e = if (s.xtream) Xtream(s).episodes(v) else m3u.filter { it.label.isNotEmpty() && it.cat == v.cat && it.title.replace(epi, "").trim() == v.id }.sortedBy { it.label.lowercase() }
            post(t) { if (e.isEmpty()) err = "Keine Folgen gefunden" else {
                // zur zuletzt gesehenen Folge springen
                val i = e.indexOfLast { Core.resume(s.id + it.key) != null }; val k = if (i >= 0 && Core.resume(s.id + e[i].key)!![0] == -1L) minOf(i + 1, e.size - 1) else maxOf(0, i)
                open(Level(v.title, null, e, k, true)) } } }
    }
    private fun play(v: Vod) {
        val l = stackL.last(); val i = l.items.indexOf(v); val r = Core.resume(s.id + v.key)
        fun go(p: Long) { a.closeAll(); if (l.eps) a.playVod(l.items, i, p) else a.playVod(listOf(v), 0, p) }
        if (r != null && r[0] > 0) a.push(Choice(a, v.title, listOf("Fortsetzen bei " + Skin.dur(r[0]), "Von Anfang an"), 0) { go(if (it == 0) r[0] else 0) }) else go(0)
    }
    private val detail = Runnable { val v = stackL.lastOrNull()?.takeIf { it.cats == null }?.items?.getOrNull(list.sel) ?: return@Runnable
        if (!v.detailed && !v.series && s.xtream) Core.io.execute { try { Xtream(s).movieInfo(v) } catch (e: Exception) { v.detailed = true }; Core.redraw() } }
    private fun dwell() { a.stage.removeCallbacks(detail); a.stage.postDelayed(detail, 500) }
    override fun hidden() { a.stage.removeCallbacks(detail) }

    override fun draw(g: G) {
        val l = stackL.lastOrNull(); val kind = if (series) "Serien" else "Filme"
        g.window(if (l == null || stackL.size == 1) kind else "$kind – ${l.title}", null)
        if (busy) g.text("Wird geladen …", 36f, 300f, 760f, 40f, 24f, Skin.accent, G.A.C) else if (err.isNotEmpty()) g.text(err, 36f, 300f, 760f, 40f, 22f, Skin.KEYYELLOW, G.A.C)
        if (l != null && !busy) { if (l.cats != null) list.draw(g) { i, y, _ -> g.text(l.cats[i].name, 56f, y, 730f, 35f, 24f, if (l.cats[i].id.startsWith("*")) Skin.accent else Skin.WHITE) }
            else { if (l.items.isEmpty() && err.isEmpty()) g.text("Nichts vorhanden", 36f, 300f, 760f, 40f, 24f, Skin.GREY, G.A.C)
                list.draw(g) { i, y, sel -> val v = l.items[i]; val r = if (v.series) null else Core.resume(s.id + v.key)
                    g.frame(46f, y + 11, 13f, 13f, 1.5f, if (r != null) Skin.accent else 0xFF707070.toInt()); if (r != null) { val f = if (r[0] < 0) 1f else if (r[1] > 0) r[0].toFloat() / r[1] else .5f; g.rect(48f, y + 13, 9 * f, 9f, if (r[0] < 0) Skin.KEYGREEN else Skin.accent) }
                    var x = 72f; if (v.label.isNotEmpty()) x += g.text(v.label, x, y, 100f, 35f, 20f, if (sel) Skin.WHITE else Skin.accent) + 12
                    val rt = v.rating.toFloatOrNull()?.takeIf { it > 0 }?.let { "%.1f".format(it) } ?: ""; g.text(v.title, x, y, 720 - x, 35f, 23f, Skin.WHITE); g.text(rt, 720f, y, 66f, 35f, 19f, if (sel) Skin.WHITE else Skin.accent, G.A.R) }
                l.items.getOrNull(list.sel)?.let { v -> val b = Core.image(v.cover, 480); val ep = l.eps && b != null && b.width > b.height; val h = if (ep) 215f else 300f
                    if (b != null) g.image(b, 838f, 80f, 402f, h) else { g.rect(938f, 80f, 200f, 300f, 0x50303030); g.text("Kein Bild", 938f, 80f, 200f, 300f, 18f, Skin.GREY, G.A.C) }
                    var y = 80 + h + 8; val two = g.width(v.title, 24f) > 395; g.para(v.title, 838f, y, 402f, 64f, 24f, Skin.accent); y += if (two) 66f else 34f
                    if (v.info.isNotEmpty()) { g.text(v.info, 838f, y, 402f, 26f, 18f, Skin.GREY); y += 30 }
                    g.para(v.plot.ifBlank { if (v.detailed || v.series) "Keine Beschreibung" else "" }, 838f, y, 402f, 662 - y, 19f, Skin.WHITE) } }
            if (l.cats == null) g.text("${list.sel + if (list.size > 0) 1 else 0} / ${list.size}", 700f, 50f, 96f, 24f, 16f, Skin.GREY, G.A.R) }
        g.hints("<" to if (stackL.size > 1) "Zurück" else "", "OK" to if (l?.cats != null) "Öffnen" else "Abspielen", "P" to if (series) "Zu den Filmen" else "Zu den Serien", "M" to "Suchen und sortieren", "R" to " ", "F" to "Seite")
    }
    private fun search() = a.input(if (series) "Serie suchen" else "Film suchen", "") { q -> if (q.isNotBlank()) { token++; bg { val t = token; val r = shownAll().filter { it.title.contains(q, true) }; val o = sorted(r); post(t) { open(Level("Suche: $q", null, o, raw = r)) } } } }
    private fun order(n: Int) { sort = n; Core.set("vodsort", "$n"); val l = stackL.lastOrNull() ?: return; if (l.cats != null || l.eps) return; stackL[stackL.size - 1] = Level(l.title, null, sorted(l.raw), raw = l.raw); list.sel = 0; dwell() }
    override fun key(k: K, rep: Boolean): Boolean {
        val l = stackL.lastOrNull()
        when (k) { K.UP -> { list.move(-1, rep); dwell() }; K.DOWN -> { list.move(1, rep); dwell() }; K.REW, K.CHUP -> { list.page(-1); dwell() }; K.FF, K.CHDN -> { list.page(1); dwell() }
            K.OK, K.RIGHT -> if (rep) {} else if (!busy && l != null) { l.sel = list.sel; if (l.cats != null) l.cats.getOrNull(list.sel)?.let { openCat(it) } else l.items.getOrNull(list.sel)?.let { if (k == K.OK || it.series) openItem(it) } } else if (l == null && !busy) root()
            K.BACK -> { if (back()) return true; token++; if (preset != null) a.pop() else a.closeAll() }
            K.LEFT, K.RED -> if (!rep) back(); K.GREEN, K.PLAY -> { series = !series; root() }; K.BLUE -> search()
            K.MENU, K.OKLONG, K.YELLOW -> { val r = ArrayList<Pair<String, () -> Unit>>(); r.add((if (series) "Serie suchen" else "Film suchen") to { search() })
                if (l?.eps != true && !busy) for ((n, x) in listOf(2 to "Neueste zuerst", 1 to "A bis Z", 0 to "Reihenfolge vom Server")) r.add("Sortieren: $x" + (if (sort == n) "  (aktiv)" else "") to { order(n) })
                if (cats.isNotEmpty() && !busy) r.add("Kategorien ein- und ausblenden" to { val k = hk(); a.push(CheckScreen(a, if (series) "Serien-Kategorien auswählen" else "Film-Kategorien auswählen", cats.map { Triple(it.id, it.name, "") }, Core.list(k, s)) { n -> Core.saveList(k, s, n) }) })
                r.add("Hauptmenü" to { a.push(MainMenu(a)) }); a.push(Choice(a, if (series) "Serien" else "Filme", r.map { it.first }, 0) { r[it].second() }) }
            else -> return false }
        return true
    }
}
