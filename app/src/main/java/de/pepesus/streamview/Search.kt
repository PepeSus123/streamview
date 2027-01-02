package de.pepesus.streamview

import java.lang.ref.SoftReference

/** Ein Suchbegriff, Treffer aus Sendern, Programm, Filmen und Serien des aktiven Servers. */
class SearchScreen(a: MainActivity) : Screen(a) {
    private class Hit(val kind: Int, val title: String, val sub: String, val ch: Channel? = null, val ev: Event? = null, val vod: Vod? = null)
    private val names = listOf("Alle", "Sender", "Programm", "Filme", "Serien")
    private val d = Core.data!!; private val s = d.server
    private val list = ListBox(36f, 112f, 1196f, 35f, 15)
    private val found = Array<List<Hit>>(5) { emptyList() }; private val busy = BooleanArray(5); private val fail = Array(5) { "" }
    private var tab = 0; private var rows: List<Hit> = emptyList(); private var q = ""; private var token = 0; private var asked = false

    override fun shown() { if (!asked) { asked = true; ask() } }
    override fun hidden() { }
    private fun ask() = a.input("Überall suchen", q) { if (it.trim().length >= 2) run(it.trim()) else a.toast("Bitte mindestens zwei Buchstaben eingeben") }
    private fun refresh(keep: Boolean = true) { val p = list.sel; rows = if (tab == 0) (1..4).flatMap { found[it].take(if (it == 2) 40 else 25) } else found[tab]; list.size = rows.size; list.sel = if (keep) p else 0; list.clamp() }

    fun run(text: String) {
        q = text; val t = ++token; for (i in 1..4) { found[i] = emptyList(); busy[i] = true; fail[i] = "" }; tab = 0; refresh(false); a.draw()
        fun job(i: Int, work: () -> List<Hit>) = { var e = ""; val r = try { work() } catch (x: Throwable) { e = Net.msg(x); emptyList() }; Core.ui.post { if (t == token) { found[i] = r; busy[i] = false; fail[i] = e; refresh(); a.draw() } }; Unit }
        val visible = Core.allChannels(d)
        Core.io.execute(job(1) { visible.filter { it.name.contains(q, true) }.take(200).map { Hit(1, it.name, a.groupName(Core.home(d, it)), it) } })
        Core.epgPool.execute(job(2) { val now = nowSec(); val by = HashMap<String, Channel>(); visible.forEach { if (it.epgKey !in by) by[it.epgKey] = it }
            Core.epg.search(s, q, now - 3 * 86400).mapNotNull { (k, e) -> val c = by[k] ?: return@mapNotNull null
                if (e.end <= now && (c.archiveDays <= 0 || e.start < now - c.archiveDays * 86400L)) null else Hit(2, e.title, c.name, c, e) }
                .sortedWith(compareBy({ it.ev!!.end <= now }, { if (it.ev!!.end <= now) -it.ev.start else it.ev.start })).take(200) })
        Core.io.execute { job(3) { vods(false) }(); job(4) { vods(true) }() }
    }
    private fun vods(series: Boolean): List<Hit> { val off = Core.list(if (series) "hides" else "hidem", s).toHashSet()
        return MovieScreen.catalog(d, series).filter { it.title.contains(q, true) && it.cat !in off }.sortedByDescending { it.added }.take(200).map { Hit(if (series) 4 else 3, it.title, it.info, vod = it) } }

    override fun draw(g: G) {
        g.window(if (q.isEmpty()) "Überall suchen" else "Suche: $q", null); val now = nowSec()
        var x = 42f; for (i in names.indices) { val n = names[i] + if (i == 0 || q.isEmpty()) "" else if (busy[i]) " …" else " ${found[i].size}"; val w = g.width(n, 21f) + 28; if (i == tab) g.selection(x, 66f, w, 34f); g.text(n, x, 66f, w, 34f, 21f, if (i == tab) Skin.WHITE else Skin.GREY, G.A.C); x += w + 8 }
        if (rows.isEmpty()) g.text(if (q.isEmpty()) "Mit der Menü-Taste einen Suchbegriff eingeben" else if (if (tab == 0) (1..4).any { busy[it] } else busy[tab]) "Suche läuft …" else fail[tab].ifEmpty { "Nichts gefunden" }, 36f, 300f, 1196f, 40f, 24f, Skin.GREY, G.A.C)
        list.draw(g) { i, y, sel -> val h = rows[i]; val col = if (sel) Skin.WHITE else Skin.accent
            g.text(listOf("", "Sender", "Programm", "Film", "Serie")[h.kind], 48f, y, 100f, 35f, 17f, if (sel) Skin.WHITE else Skin.GREY)
            val e = h.ev
            if (e != null) { val live = e.live(now); if (e.end <= now) g.glyph(1, 156f, y + 12, Skin.KEYGREEN)
                g.text(if (live) "Jetzt" else Skin.short(e.start), 182f, y, 110f, 35f, 19f, if (live && !sel) Skin.PRIME else col); g.text(Skin.clock(e.start), 296f, y, 66f, 35f, 20f, col); g.text(h.title, 372f, y, 560f, 35f, 23f, Skin.WHITE); g.text(h.sub, 944f, y, 276f, 35f, 20f, col, G.A.R) }
            else { h.ch?.let { c -> Core.image(c.logo, 110)?.let { g.image(it, 156f, y + 3, 52f, 29f) } }; val w = g.text(h.title, if (h.ch != null) 220f else 156f, y, 640f, 35f, 23f, Skin.WHITE); val x0 = (if (h.ch != null) 220f else 156f) + w + 16; g.text(h.sub, x0, y, 1220 - x0, 35f, 19f, col, G.A.R) } }
        val h = rows.getOrNull(list.sel); val e = h?.ev
        g.hints("<" to " ", ">" to "Bereich", "OK" to when { h == null -> ""; h.kind == 1 || e?.live(now) == true -> "Umschalten"; e != null && e.end <= now -> "Aus dem Archiv ansehen"; e != null -> "Im EPG zeigen"; else -> "Öffnen" }, "M" to "Neue Suche", "R" to " ", "F" to "Seite")
    }
    override fun key(k: K, rep: Boolean): Boolean {
        when (k) { K.UP -> list.move(-1, rep); K.DOWN -> list.move(1, rep); K.REW, K.CHUP -> list.page(-1); K.FF, K.CHDN -> list.page(1)
            K.LEFT, K.RIGHT -> if (!rep) { tab = Math.floorMod(tab + if (k == K.LEFT) -1 else 1, 5); refresh(false) }
            K.MENU, K.OKLONG -> ask()
            K.OK -> rows.getOrNull(list.sel)?.let { h -> val now = nowSec(); val c = h.ch; val e = h.ev
                if (c != null && e != null && e.end <= now) { a.closeAll(); a.playArchive(c, e) }
                else if (c != null && e != null && e.start > now) a.push(EpgScreen(a, c, e.start))
                else if (c != null) { a.closeAll(); a.zap(c, Core.data?.let { Core.home(it, c) } ?: c.group) }
                else { val l = found[h.kind].mapNotNull { it.vod }; a.push(MovieScreen(a, h.kind == 4, MovieScreen.Preset("Suche: $q", l, maxOf(0, l.indexOf(h.vod))))) } }
            else -> return false }
        return true
    }
}

/** Findet denselben Sender in anderer Qualitaet oder auf anderen Servern. */
object Similar {
    class Source(val server: Server, val ch: Channel)
    private val land = Regex("^\\W*([a-z]{2,3})\\s*(?:[:|\\]]+|\\s-\\s)\\s*")
    private val noise = Regex("\\b(uhd|fhd|hd|sd|4k|8k|hevc|h265|h264|raw|hdr|\\d+p|\\d+fps|backup|low|lq|hq|dolby|vip)\\b")
    /** Laenderkennung und Kernname, z. B. "DE: RTL FHD" -> de, rtl */
    fun parts(n: String): Pair<String, String> { val t = java.text.Normalizer.normalize(n, java.text.Normalizer.Form.NFKC).lowercase(); val m = land.find(t)
        return (m?.groupValues?.get(1) ?: "") to (if (m != null) t.substring(m.range.last + 1) else t).replace(noise, " ").filter { it.isLetterOrDigit() || it == '+' } }
    fun same(x: Pair<String, String>, y: Pair<String, String>) = x.second.isNotEmpty() && x.second == y.second && (x.first.isEmpty() || y.first.isEmpty() || x.first == y.first)

    /** Im Hintergrund aufrufen: liest auch die gespeicherten Listen der anderen Server. */
    fun find(d: ServerData, c: Channel): List<Source> {
        val p = parts(c.name); val r = ArrayList<Source>()
        r.addAll(d.channels.filter { it.key != c.key && same(p, parts(it.name)) }.sortedBy { it.group != c.group }.take(4).map { Source(d.server, it) })
        for (s in Core.servers.toList()) if (s.id != d.server.id) Core.readCache(s)?.channels?.filter { same(p, parts(it.name)) }?.take(3)?.forEach { r.add(Source(s, it)) }
        return r
    }
}
