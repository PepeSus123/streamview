package de.pepesus.streamview

import android.graphics.RectF

object InfoBar {
    fun draw(a: MainActivity, g: G, seek: Long) {
        val b = Skin.bar; val c = a.channel; val now = nowSec()
        if (Skin.fade) { g.vgrad(0f, 500f, 1280f, 85f, Skin.mix(b, 0), Skin.mix(b, 225)); g.rect(0f, 585f, 1280f, 135f, Skin.mix(b, 225)) }
        else { g.rect(0f, 574f, 1280f, 146f, Skin.mix(b, 215)); g.rect(0f, 574f, 1280f, 1.5f, 0xFF9A9A9A.toInt()) }
        // Uhr rechts
        val x0 = 1050f; val t = Skin.clock(now); val tw = g.width(t, 44f); val sw = g.width(":" + Skin.secs(now), 26f); val xx = x0 + (190 - tw - sw) / 2
        g.text(t, xx, 600f, 190f, 52f, 44f, Skin.WHITE); g.text(":" + Skin.secs(now), xx + tw, 607f, 80f, 48f, 26f, Skin.WHITE)
        g.text(Skin.weekday(now), x0, 652f, 190f, 24f, 18f, Skin.accent, G.A.C); g.text(Skin.day(now), x0, 675f, 190f, 24f, 18f, Skin.accent, G.A.C)
        tech(a, g)
        if (a.mode == Mode.VOD) { val v = a.vod ?: return
            Core.image(v.cover, 300)?.let { g.image(it, 42f, if (Skin.fade) 520f else 582f, 170f, if (Skin.fade) 186f else 130f) }
            val p = if (seek >= 0) seek else a.player.position; val d = a.player.duration
            if (v.label.isNotEmpty()) g.text(v.label, 273f, 582f, 746f, 30f, 22f, Skin.accent)
            g.text(v.title, 273f, 612f, 640f, 42f, 29f, Skin.WHITE); g.text(if (a.player.playing) v.info else "PAUSE", 700f, 582f, 319f, 30f, 18f, Skin.accent, G.A.R)
            g.progress(273f, 658f, 746f, if (d > 0) p.toFloat() / d else 0f)
            g.text(Skin.dur(p), 273f, 670f, 200f, 32f, 22f, Skin.WHITE); g.text(if (d > 0) "noch " + Skin.dur(d - p) else "", 560f, 670f, 200f, 32f, 20f, Skin.accent); g.text(Skin.dur(d), 819f, 670f, 200f, 32f, 22f, Skin.WHITE, G.A.R); return }
        if (c == null) return
        val s = Core.data?.server ?: return
        val pic = Core.image(c.logo, 260); if (pic != null) g.image(pic, 32f, 592f, 200f, 112f) else g.para(c.name, 30f, 622f, 205f, 80f, 26f, Skin.WHITE, true)
        val n = a.playlist.indexOfFirst { it.key == c.key } + 1
        g.text((if (n > 0) "$n  " else "") + c.name, 273f, 582f, 560f, 30f, 22f, Skin.accent, G.A.L, true)
        if (a.mode == Mode.ARCHIVE) { val e = a.archEvent ?: return; val p = if (seek >= 0) seek / 1000 else a.archPos
            g.text(if (a.player.playing) "ARCHIV  ${Skin.short(e.start)}" else "PAUSE", 700f, 582f, 319f, 30f, 18f, Skin.KEYGREEN, G.A.R)
            g.text(e.title, 273f, 612f, 746f, 42f, 29f, Skin.WHITE); g.progress(273f, 658f, 746f, e.progress(p))
            g.text(Skin.clock(e.start), 273f, 670f, 100f, 32f, 22f, Skin.WHITE); g.text(Skin.clock(p) + "  (" + Skin.dur((p - e.start) * 1000) + ")", 446f, 670f, 400f, 32f, 20f, Skin.accent, G.A.C); g.text(Skin.clock(e.end), 919f, 670f, 100f, 32f, 22f, Skin.WHITE, G.A.R); return }
        if (!a.player.playing && a.player.url.isNotEmpty()) g.text("PAUSE", 700f, 582f, 319f, 30f, 18f, Skin.accent, G.A.R)
        else if (a.other != null) a.other!!.let { g.text("Quelle: " + it.ch.name + (if (it.server !== s) " (${it.server.name})" else ""), 640f, 582f, 379f, 30f, 16f, Skin.PRIME, G.A.R) }
        else if (c.archiveDays > 0) g.text("Archiv ${c.archiveDays} ${if (c.archiveDays == 1) "Tag" else "Tage"}", 700f, 582f, 319f, 30f, 16f, Skin.GREY, G.A.R)
        val l = Core.epg.near(s, c); val i = l?.indexOfFirst { it.live(now) } ?: -1; val e = l?.getOrNull(i); val nx = l?.firstOrNull { it.start >= (e?.end ?: now) }
        g.progress(273f, 658f, 746f, e?.progress(now) ?: 0f)
        fun row(v: Event, y: Float, col: Int, right: String) { g.text(Skin.clock(v.start), 273f, y, 62f, 38f, 21f, col); g.text("bis", 335f, y, 34f, 38f, 18f, if (col == Skin.WHITE) Skin.accent else Skin.WHITE, G.A.C); g.text(Skin.clock(v.end), 374f, y, 62f, 38f, 21f, col); g.text(v.title, 446f, y, 462f, 38f, 28f, col); g.text(right, 914f, y, 105f, 38f, 21f, col, G.A.R) }
        if (e != null) row(e, 614f, Skin.WHITE, "${(e.end - now + 59) / 60} min") else g.text(if (l == null) "…" else "Keine EPG-Daten", 273f, 614f, 700f, 38f, 24f, Skin.GREY)
        if (nx != null) row(nx, 668f, Skin.accent, "${(nx.end - nx.start) / 60} min")
    }
    private fun tech(a: MainActivity, g: G) {
        if (!Core.on("tech", true)) return
        val v = a.player.video; val u = a.player.audio; val l = ArrayList<String>()
        if (v != null) { if (v.width > 0) l.add("${v.width}x${v.height}"); if (v.width >= 3800) l.add("4K") else if (v.height >= 700) l.add("HD"); l.add(Player.codec(v)); if (v.frameRate > 0) l.add("%.0f Hz".format(v.frameRate)) }
        if (u != null) { l.add(Player.codec(u)); when (u.channelCount) { 1 -> l.add("Mono"); 2 -> l.add("Stereo"); 6 -> l.add("5.1"); 8 -> l.add("7.1") } }
        if (l.isEmpty()) return
        if (Skin.fade) g.vgrad(0f, 0f, 1280f, 70f, Skin.bar, Skin.mix(Skin.bar, 0)); var x = 1240 - l.sumOf { (g.width(it, 14f) + 18).toDouble() }.toFloat() + 6
        if (!Skin.fade) g.rect(x - 8, 11f, 1256 - x, 34f, 0xA0000000.toInt())
        for (q in l) x += g.box(q, x, 18f)
    }
}

/** Kanalliste mit einblendbarer Spalte: links die Bouquets, noch weiter links die Server. */
class ChannelScreen(a: MainActivity) : Screen(a) {
    private val left get() = Core.str("tvside", "Rechts") == "Links"
    private val ix get() = if (left) 42f else 838f; private val lx get() = if (left) 480f else 36f
    override val pig get() = if (Core.on("minitv", true)) RectF(ix + 3, 141f, ix + 399, 364f) else null
    private enum class F { CH, GROUP, SERVER }
    private var f = F.CH; private var gid = a.groupId; private var items = a.playlist; private var title = ""
    private val list = ListBox(36f, 77f, 758f, 35f, 16); private val col = ListBox(36f, 77f, 262f, 35f, 16)
    private var groups: List<Pair<String, String>> = emptyList(); private var counts: List<Int> = emptyList(); private var favs = HashSet<String>(); private var moving = false; private var gmove = false; private val marks = LinkedHashSet<String>()
    /** Sender markieren: null = aus */
    private var cm: LinkedHashSet<String>? = null
    override val repeatPlay get() = f == F.GROUP || cm != null
    init { load(gid) }
    override fun shown() { Core.data?.let { favs = Core.list("fav", it.server).toHashSet() }
        if (f == F.GROUP) { val p = col.sel; openGroups(); if (groups.none { it.first == gid }) { col.sel = p; col.clamp(); load(groups[col.sel].first) } }
        if (!gid.startsWith("?")) { val k = items.getOrNull(list.sel)?.key; val s = list.sel; val m = cm; load(gid); cm = m; list.sel = items.indexOfFirst { it.key == k }.let { if (it < 0) s else it }; list.clamp() } }
    private fun load(id: String) { gid = id; items = a.groupItems(id); title = a.groupName(id); list.size = items.size; list.sel = maxOf(0, items.indexOfFirst { it.key == a.channel?.key }); moving = false; cm = null; dwell() }
    /** Nach dem Verschieben oder Ausblenden: gleiche Liste neu lesen und den Sender wieder anfahren. */
    private fun again(key: String?, pos: Int = list.sel) { items = if (gid.startsWith("?")) Core.list("chide", Core.data!!.server).toHashSet().let { h -> items.filter { it.key !in h } } else a.groupItems(gid); list.size = items.size; list.sel = items.indexOfFirst { it.key == key }.let { if (it < 0) pos else it }; list.clamp(); a.playlist = if (a.groupId == gid) items else a.groupItems(a.groupId); dwell() }
    fun move(d: Int, rep: Boolean = false) { list.move(d, rep); dwell() }
    private val fb = Runnable { val s = Core.data?.server; val c = items.getOrNull(list.sel); if (s != null && c != null) Core.epg.fallback(s, c) }
    private fun dwell() { a.stage.removeCallbacks(fb); a.stage.postDelayed(fb, 700) }
    override fun hidden() { a.stage.removeCallbacks(fb) }

    private fun openGroups() { val d = Core.data ?: return; f = F.GROUP; val v = Core.visibleGroups(d)
        groups = listOf("*fav" to "Favoriten", "*all" to "Alle Sender") + v.map { it.id to it.name }; counts = listOf(favs.size, Core.allChannels(d).size) + Core.list("chide", d.server).toHashSet().let { h -> v.map { q -> if (h.isEmpty()) q.items.size else q.items.count { it.key !in h } } }
        col.size = groups.size; col.sel = maxOf(0, groups.indexOfFirst { it.first == gid }) }
    private fun openServers() { f = F.SERVER; col.size = Core.servers.size; col.sel = maxOf(0, Core.servers.indexOf(Core.active)) }

    override fun draw(g: G) {
        val d = Core.data; val s = d?.server; val now = nowSec()
        g.window(if (f == F.SERVER) "Server" else if (cm != null) "Sender markieren: $title" else if (moving) "Verschieben: $title" else if (gmove) "Bouquet verschieben: $title" else title.ifEmpty { "Kanalliste" }, pig)
        if (Core.servers.size > 1 && s != null) g.text(s.name, 860f, 22f, 260f, 26f, 18f, Skin.GREY, G.A.R)
        val open = f != F.CH; list.x = lx + if (open) 282 else 0; list.w = if (open) 476f else 758f; col.x = lx
        if (open) { col.draw(g) { i, y, sel ->
                if (f == F.GROUP) { val q = groups[i]; val w = g.width("${counts[i]}", 17f); val mk = q.first in marks; if (mk && !sel) g.rect(col.x, y, col.w, 35f, 0xFF5A3C00.toInt()); if (mk) g.check(col.x + 6, y + 8, true)
                    val o = if (mk) 24f else 0f; g.text("${counts[i]}", col.x, y, col.w - 8, 35f, 17f, if (sel) Skin.WHITE else Skin.GREY, G.A.R); g.text(q.second, col.x + 10 + o, y, col.w - w - 28 - o, 35f, 22f, if (q.first == a.groupId && !sel) Skin.PRIME else if (q.first.startsWith("*") && !sel) Skin.accent else Skin.WHITE) }
                else { val q = Core.servers[i]; g.text(q.name, col.x + 10, y, col.w - 18, 35f, 22f, if (q === s && !sel) Skin.PRIME else Skin.WHITE) } } }
        if (items.isEmpty()) g.para(if (d == null) Core.status.ifBlank { "Kein Server geladen" } else if (gid == "*fav") "Noch keine Favoriten.\nIn der Kanalliste fügt die Pause-Taste einen Sender hinzu." else if (Core.isOwn(gid)) "Noch leer.\nIn einem anderen Bouquet: ${Skin.menuName} → Sender verschieben, markieren, ausblenden → In anderes Bouquet kopieren." else "Keine Sender", list.x + 10, 200f, list.w - 20, 120f, 21f, Skin.GREY, true)
        val pic = Core.on("picons", true); val pr = Core.on("listprogress", true); val nw = maxOf(34f, g.width("${items.size}", 22f)); val cur = a.channel?.key
        list.draw(g) { i, y, sel0 -> val c = items[i]; val sel = sel0 && !open; val e = if (s != null) Core.epg.now(s, c) else null
            if (sel0 && open) { g.rect(list.x, y, list.w, 35f, 0xFF000000.toInt()); g.frame(list.x, y, list.w, 35f, 1f, 0xFF606060.toInt()) }
            var x = list.x + 4; val on = c.key == cur && !sel
            val mk = cm?.contains(c.key) == true; if (mk && !sel) g.rect(list.x, y, list.w, 35f, 0xFF5A3C00.toInt()); if (mk) g.check(x + nw - 20, y + 8, true) else g.text("${i + 1}", x, y, nw, 35f, 22f, if (on) Skin.PRIME else Skin.WHITE, G.A.R); x += nw + 9
            if (pic) { Core.image(c.logo, 110)?.let { g.image(it, x, y + 3, 52f, 29f) }; x += 61 }
            var end = list.x + list.w - 8
            // Restzeit und Balken rechts, untereinander ausgerichtet
            if (pr) { if (e != null) { if (!open) g.text("${(e.end - now + 59) / 60} min", end - 68, y, 68f, 35f, 18f, if (sel) Skin.WHITE else Skin.accent, G.A.R)
                    val bx = end - (if (open) 62 else 140); g.frame(bx, y + 11, 62f, 13f, 1f, 0xFFC8C8C8.toInt()); g.progressFill(bx + 2, y + 13, 58f, 9f, e.progress(now)) }
                end -= if (open) 72 else 150 }
            if (c.archiveDays > 0) { g.text("A", end - 14, y, 14f, 35f, 15f, if (sel) Skin.WHITE else Skin.PRIME, G.A.R, true) }; end -= 20
            if (c.key in favs && gid != "*fav") { g.text("★", end - 18, y, 18f, 35f, 17f, if (sel) Skin.WHITE else Skin.accent, G.A.R); end -= 24 }
            val name = g.text(c.name, x, y, end - x, 35f, 23f, if (on) Skin.PRIME else Skin.WHITE)
            if (e != null && end - x - name > (if (open) 125 else 60)) g.text(e.title, x + name + 14, y, end - x - name - 14, 35f, 21f, if (sel) Skin.WHITE else Skin.accent) }
        if (f == F.SERVER) Core.servers.getOrNull(col.sel)?.let { q -> g.text(q.name, ix, 64f, 402f, 40f, 27f, Skin.accent); g.para(ServerScreen.about(q), ix, 376f, 402f, 220f, 20f, Skin.WHITE) }
        else items.getOrNull(list.sel)?.let { c -> if (s != null) info(g, s, c, now) }
        when { moving -> g.hints("Hoch/Runter" to "Sender verschieben", "R" to " ", "F" to "Seitenweise", "OK" to "Fertig")
            cm != null -> g.hints("OK" to "Markieren", "P" to "halten: mehrere", "M" to if (cm!!.isEmpty()) "" else "${cm!!.size} markiert: verschieben, ausblenden", "R" to " ", "F" to "Seite", "Zurück" to "Beenden")
            f == F.CH -> g.hints("<" to "Bouquets", ">" to "EPG", "OK" to "Umschalten", "P" to if (items.getOrNull(list.sel)?.key in favs) "Favorit entfernen" else "Favorit", "M" to "Menü, verschieben", "R" to " ", "F" to "Seite")
            gmove -> g.hints("Hoch/Runter" to "Verschieben", "R" to " ", "F" to "Seitenweise", "OK" to "Fertig")
            f == F.GROUP && marks.isNotEmpty() -> g.hints((if (Skin.menuKey) "P" else "OK") to "Markieren" + (if (Skin.menuKey) " (halten: mehrere)" else ""), "M" to "${marks.size} markiert: ausblenden, verschieben", "Zurück" to "Aufheben")
            f == F.GROUP -> g.hints("<" to "Server", ">" to "Senderliste", "OK" to "Öffnen", "P" to "Markieren", "M" to "Verschieben, ausblenden")
            else -> g.hints(">" to "Bouquets", "OK" to "Server aktivieren", "M" to "Verwalten") }
    }
    private fun info(g: G, s: Server, c: Channel, now: Long) {
        val l = Core.epg.near(s, c); val e = l?.firstOrNull { it.live(now) }; val y0 = if (pig != null) 374f else 145f; val w = 402f
        g.text(e?.title ?: c.name, ix, 64f, w, 40f, 26f, Skin.accent)
        if (e != null) { g.text(Skin.clock(e.start), ix, 108f, 60f, 24f, 18f, Skin.WHITE); g.text(Skin.clock(e.end), ix + w - 60, 108f, 60f, 24f, 18f, Skin.WHITE, G.A.R); g.progress(ix + 62, 118f, w - 124, e.progress(now))
            g.para(e.desc.ifBlank { "Keine Beschreibung" }, ix, y0, w, 578 - y0, 19f, Skin.WHITE)
        } else g.text(if (l == null) "…" else "Keine EPG-Daten", ix, y0, w, 30f, 20f, Skin.GREY)
        g.rect(ix, 584f, w, 1f, 0xFF9A9A9A.toInt())
        val nx = l?.filter { it.start >= (e?.end ?: now) } ?: emptyList()
        nx.take(2).forEachIndexed { i, v -> g.text(Skin.clock(v.start) + "  " + v.title, ix, 588f + i * 26, w, 26f, 19f, Skin.accent) }
        val pt = prime(now); if (now < pt) l?.firstOrNull { it.live(pt + 60) && it !in nx.take(2) && it !== e }?.let { g.text(Skin.clock(it.start) + "  " + it.title, ix, 640f, w, 26f, 19f, Skin.PRIME) }
    }
    override fun key(k: K, rep: Boolean): Boolean {
        val d = Core.data
        if (moving) { when (k) { K.UP, K.DOWN, K.REW, K.FF, K.CHUP, K.CHDN -> items.getOrNull(list.sel)?.let { Core.moveChannel(d!!, gid, it.key, when (k) { K.UP -> -1; K.DOWN -> 1; K.REW, K.CHUP -> -16; else -> 16 }); again(it.key) }
            K.OK, K.BACK, K.MENU -> moving = false; else -> {} }; return true }
        cm?.let { m -> when (k) { K.UP -> move(-1, rep); K.DOWN -> move(1, rep); K.REW, K.CHUP -> { list.page(-1); dwell() }; K.FF, K.CHDN -> { list.page(1); dwell() }
            K.OK, K.PLAY -> items.getOrNull(list.sel)?.let { if (rep) m.add(it.key) else if (!m.remove(it.key)) m.add(it.key); if (list.sel < list.size - 1) move(1, true) }
            K.MENU, K.OKLONG -> if (m.isEmpty()) a.toast("Erst mit OK Sender markieren") else markMenu(m.toSet()); K.BACK -> cm = null; else -> {} }; return true }
        if (gmove) { val id = groups[col.sel].first
            when (k) { K.UP, K.DOWN, K.REW, K.FF, K.CHUP, K.CHDN -> { Core.moveGroup(d!!, id, when (k) { K.UP -> -1; K.DOWN -> 1; K.REW, K.CHUP -> -16; else -> 16 }); val g0 = gid; openGroups(); col.sel = groups.indexOfFirst { it.first == g0 } }
                K.OK, K.BACK, K.MENU -> gmove = false; else -> {} }; return true }
        when (k) { K.BLUE -> { load("*fav"); f = F.CH; return true }; K.RED -> { load("*all"); f = F.CH; return true }; K.YELLOW -> { openGroups(); return true }; K.GREEN -> { openServers(); return true }; else -> {} }
        if (f == F.CH) when (k) {
            K.UP -> move(-1, rep); K.DOWN -> move(1, rep)
            K.REW, K.CHUP -> { list.page(-1); dwell() }; K.FF, K.CHDN -> { list.page(1); dwell() }
            K.LEFT -> if (!rep) { if (d != null) openGroups() else openServers() }
            K.RIGHT, K.INFO, K.GUIDE -> if (!rep) items.getOrNull(list.sel)?.let { a.push(EpgScreen(a, it)) }
            K.OK -> items.getOrNull(list.sel)?.let { c ->
                val same = c.key == a.channel?.key && a.mode == Mode.LIVE; val grp = if (gid.startsWith("?")) Core.home(d!!, c) else gid
                if (!same) a.zap(c, grp) else { a.groupId = grp; a.playlist = a.groupItems(grp); Core.set("last.${d!!.server.id}", "$grp\u0001${c.key}") }
                if (same || !Core.on("preview", false)) { a.closeAll(); a.showBar() } }
            K.PLAY -> items.getOrNull(list.sel)?.let { fav(it) }
            K.OKLONG, K.MENU -> menu()
            else -> return false
        } else when (k) {
            K.UP, K.DOWN, K.REW, K.FF, K.CHUP, K.CHDN -> { when (k) { K.UP -> col.move(-1, rep); K.DOWN -> col.move(1, rep); K.REW, K.CHUP -> col.page(-1); else -> col.page(1) }; if (f == F.GROUP) load(groups[col.sel].first) }
            K.LEFT -> if (f == F.GROUP && !rep) openServers()
            K.RIGHT -> if (!rep) { if (f == F.SERVER) openGroups() else f = F.CH }
            K.BACK -> if (marks.isNotEmpty()) marks.clear() else f = F.CH
            K.PLAY -> if (f == F.GROUP) { val id = groups[col.sel].first
                if (id.startsWith("*")) { if (!rep) a.toast("Favoriten und Alle Sender stehen immer oben") } else { if (rep) marks.add(id) else if (!marks.remove(id)) marks.add(id) }
                if (col.sel < col.size - 1) { col.move(1, true); load(groups[col.sel].first) } }
            K.OK -> if (f == F.GROUP && marks.isNotEmpty() && !Skin.menuKey) return key(K.PLAY, false) else if (f == F.GROUP) f = F.CH else Core.servers.getOrNull(col.sel)?.let { q -> if (q === d?.server) openGroups() else { items = emptyList(); list.size = 0; title = q.name; a.startServer(q) { load(a.groupId); favs = Core.list("fav", q).toHashSet(); openGroups() } } }
            K.MENU, K.OKLONG -> if (f == F.SERVER) a.push(ServerScreen(a)) else hideMenu()
            else -> return false
        }
        return true
    }
    private fun fav(c: Channel) { val d = Core.data ?: return; val l = Core.list("fav", d.server); val del = c.key in l
        if (del) l.remove(c.key) else l.add(c.key); Core.saveList("fav", d.server, l); favs = l.toHashSet(); a.toast(if (del) "Aus den Favoriten entfernt" else "Zu den Favoriten hinzugefügt", 1800)
        if (a.groupId == "*fav") a.playlist = a.groupItems("*fav"); if (gid == "*fav") { val s = list.sel; load("*fav"); list.sel = s; list.clamp() } }
    private fun hideMenu() { val d = Core.data ?: return; val q = groups.getOrNull(col.sel) ?: return; val s = d.server; val h = Core.list("hide", s); val r = ArrayList<Pair<String, () -> Unit>>()
        if (marks.isNotEmpty()) { val m = marks.toSet()
            fun done(text: String, id: String?) { marks.clear(); openGroups(); col.sel = groups.indexOfFirst { it.first == id }.let { if (it < 0) minOf(2, groups.size - 1) else it }; load(groups[col.sel].first); if (a.groupId == "*all") a.playlist = a.groupItems("*all"); a.toast(text) }
            val nx = groups.drop(col.sel).firstOrNull { it.first !in m }?.first
            r.add("Markierte ausblenden" to { Core.setHidden(d, h + m); done("${m.size} ausgeblendet", nx) })
            r.add("Nur Markierte anzeigen, alle anderen ausblenden" to { Core.setHidden(d, Core.groups(d).map { it.id }.filter { it !in m }); done("Nur noch ${m.size} sichtbar", m.first()) })
            if (!q.first.startsWith("*") && q.first !in m) r.add("Vor „${q.second}“ verschieben" to { Core.moveGroups(d, m, q.first); done("${m.size} verschoben", m.first()) })
            r.add("Ganz nach oben" to { Core.moveGroups(d, m, Core.orderedGroups(d).firstOrNull { it.id !in m }?.id); done("${m.size} verschoben", m.first()) })
            r.add("Ganz nach unten" to { Core.moveGroups(d, m, null); done("${m.size} verschoben", m.first()) })
            r.add("Markierung aufheben" to { marks.clear() })
            a.push(Choice(a, if (m.size == 1) "1 Bouquet markiert" else "${m.size} Bouquets markiert", r.map { it.first }, 0) { r[it].second() }); return }
        fun fresh(pos: Int) { openGroups(); col.sel = pos; col.clamp(); load(groups[col.sel].first) }
        if (!q.first.startsWith("*")) { val n = groups.size
            r.add("Verschieben" to { gmove = true })
            r.add("Ganz nach oben" to { Core.moveGroup(d, q.first, -n); fresh(2) }); r.add("Ganz nach unten" to { Core.moveGroup(d, q.first, n); fresh(n - 1) })
            r.add("Ausblenden" to { val p = col.sel; h.add(q.first); Core.setHidden(d, h); fresh(p) }) }
        if (Core.isOwn(q.first)) { r.add("Umbenennen" to { a.input("Name des Bouquets", q.second) { if (it.isNotBlank()) { Core.renameGroup(d, q.first, it); fresh(col.sel) } } })
            r.add("Löschen" to { a.push(Choice(a, "„${q.second}“ löschen?", listOf("Nein", "Ja, löschen"), 0) { i -> if (i == 1) { val p = col.sel; Core.deleteGroup(d, q.first); if (a.groupId == q.first) a.groupId = "*all"; fresh(p); a.playlist = a.groupItems(a.groupId); a.toast("„${q.second}“ gelöscht, die Sender sind noch da") } }) }) }
        r.add("Ausgeblendete wieder zeigen (Liste mit Haken)" to { a.push(CheckScreen(a, "Bouquets auswählen", Core.orderedGroups(d).map { Triple(it.id, it.name, "${it.items.size}") }, h) { n -> Core.setHidden(d, n); if (a.groupId == "*all") a.playlist = a.groupItems("*all") }) })
        r.add("Neues Bouquet anlegen" to { a.input("Name des neuen Bouquets", "") { if (it.isNotBlank()) { val id = Core.newGroup(d, it); openGroups(); fresh(maxOf(0, groups.indexOfFirst { g -> g.first == id })) } } })
        if (Core.anyMoved(d)) r.add("Alle verschobenen Sender zurücklegen" to { Core.resetPlaces(d); fresh(col.sel); a.playlist = a.groupItems(a.groupId); a.toast("Alle Sender stehen wieder in ihrem ursprünglichen Bouquet") })
        if (Core.list("order", s).isNotEmpty()) r.add("Reihenfolge vom Server wiederherstellen" to { Core.saveList("order", s, emptyList()); fresh(0) })
        if (!Skin.menuKey && !q.first.startsWith("*")) r.add("Mehrere Bouquets markieren" to { key(K.PLAY, false) })
        a.push(Choice(a, q.second, r.map { it.first }, 0) { r[it].second() }) }
    private fun own() = gid == "*fav" || (!gid.startsWith("*") && !gid.startsWith("?"))
    private fun hide(d: ServerData, l: Collection<String>) = Core.saveList("chide", d.server, (Core.list("chide", d.server) + l).distinct())
    /** Zielbouquet waehlen und die Sender dorthin verschieben oder kopieren. */
    private fun target(m: Set<String>, copy: Boolean, done: (String) -> Unit) { val d = Core.data ?: return; val from = gid; val gs = Core.visibleGroups(d).filter { it.id != from }
        fun go(id: String, name: String) { Core.put(d, m, from, id, copy); val w = if (m.size == 1) "„${d.byKey[m.first()]?.name}“" else "${m.size} Sender"; done("$w nach „$name“ " + if (copy) "kopiert" else "verschoben") }
        a.push(Choice(a, if (copy) "Wohin kopieren?" else "Wohin verschieben?", listOf("Neues Bouquet anlegen …") + gs.map { it.name }, if (gs.isEmpty()) 0 else 1) { i ->
            if (i > 0) go(gs[i - 1].id, gs[i - 1].name) else a.input("Name des neuen Bouquets", "") { if (it.isNotBlank()) { val id = Core.newGroup(d, it); go(id, a.groupName(id)) } } }) }
    private fun sortMenu(c: Channel) { val d = Core.data ?: return; val s = d.server; val r = ArrayList<Pair<String, () -> Unit>>(); val n = items.size
        if (own()) { r.add("Verschieben" to { moving = true }); r.add("Ganz nach oben" to { Core.moveChannel(d, gid, c.key, -n); again(c.key) }); r.add("Ganz nach unten" to { Core.moveChannel(d, gid, c.key, n); again(c.key) }) }
        if (gid != "*fav") r.add("In anderes Bouquet verschieben" to { val p = list.sel; target(setOf(c.key), false) { again(if (own()) null else c.key, p); a.toast(it, 4000) } })
        r.add("In anderes Bouquet kopieren" to { target(setOf(c.key), true) { again(c.key); a.toast(it, 4000) } })
        if (c.key in Core.added(d, gid)) { val p = list.sel; if (c.key in Core.moved(d)) r.add("Zurück nach „${a.groupName(c.group)}“" to { Core.takeOut(d, listOf(c.key), gid, true); again(null, p); a.toast("„${c.name}“ zurückgelegt") })
            else r.add("Aus diesem Bouquet entfernen" to { Core.takeOut(d, listOf(c.key), gid, false); again(null, p); a.toast("„${c.name}“ entfernt") }) }
        r.add("Mehrere markieren" to { cm = LinkedHashSet() })
        if (gid != "*fav" && !Core.isOwn(gid)) r.add("Ausblenden" to { val p = list.sel; hide(d, listOf(c.key)); if (gid.startsWith("?")) { items = items.filter { it.key != c.key }; list.size = items.size; list.clamp() } else again(null, p); a.toast("„${c.name}“ ausgeblendet") })
        val g = Core.group(d, gid).takeIf { !Core.isOwn(gid) }; val h = Core.list("chide", s)
        if (g != null) r.add("Sender auswählen (Liste mit Haken)" to { pick(d, Core.orderedChannels(d, g)) }) else if (h.any { it in d.byKey }) r.add("Ausgeblendete Sender wieder zeigen" to { pick(d, h.mapNotNull { d.byKey[it] }) })
        if (g != null && Core.sorted(s, gid)) r.add("Reihenfolge vom Server wiederherstellen" to { Core.resetSort(s, gid); again(c.key) })
        if (!own()) r.add("Zum Verschieben bitte ein Bouquet öffnen" to { openGroups() })
        a.push(Choice(a, c.name, r.map { it.first }, 0) { r[it].second() }) }
    private fun pick(d: ServerData, l: List<Channel>) { val k = l.map { it.key }.toHashSet(); val h = Core.list("chide", d.server)
        a.push(CheckScreen(a, "Sender auswählen", l.map { Triple(it.key, it.name, "") }, h.filter { it in k }) { n -> Core.saveList("chide", d.server, h.filter { it !in k } + n); a.playlist = a.groupItems(a.groupId) }) }
    private fun markMenu(m: Set<String>) { val d = Core.data ?: return; val r = ArrayList<Pair<String, () -> Unit>>(); val c = items.getOrNull(list.sel); val n = m.size
        fun done(t: String, key: String?) { cm = null; again(key); a.toast(t) }
        if (own()) { if (c != null && c.key !in m) r.add("Vor „${c.name}“ verschieben" to { Core.moveChannels(d, gid, m, c.key); done("$n verschoben", m.first()) })
            r.add("Ganz nach oben" to { Core.moveChannels(d, gid, m, items.firstOrNull { it.key !in m }?.key); done("$n verschoben", items.first { it.key in m }.key) })
            r.add("Ganz nach unten" to { Core.moveChannels(d, gid, m, null); done("$n verschoben", items.first { it.key in m }.key) }) }
        if (gid != "*fav") r.add("In anderes Bouquet verschieben" to { val nx = items.drop(list.sel).firstOrNull { it.key !in m }?.key; target(m, false) { done(it, nx) } })
        r.add("In anderes Bouquet kopieren" to { target(m, true) { done(it, c?.key) } })
        val ad = Core.added(d, gid); if (m.all { it in ad }) r.add((if (Core.isOwn(gid)) "Aus diesem Bouquet entfernen" else "Zurück ins ursprüngliche Bouquet") to { Core.takeOut(d, m, gid, true); done("$n entfernt", null) })
        if (gid != "*fav" && !Core.isOwn(gid)) r.add("Markierte ausblenden" to { val nx = items.drop(list.sel).firstOrNull { it.key !in m }?.key; hide(d, m); done("$n ausgeblendet", nx) })
        val f = Core.list("fav", d.server); if (gid != "*fav") r.add("Zu den Favoriten hinzufügen" to { Core.saveList("fav", d.server, (f + m).distinct()); favs = Core.list("fav", d.server).toHashSet(); done("$n zu den Favoriten hinzugefügt", c?.key) })
        else r.add("Aus den Favoriten entfernen" to { Core.saveList("fav", d.server, f.filter { it !in m }); favs = Core.list("fav", d.server).toHashSet(); done("$n aus den Favoriten entfernt", null) })
        r.add("Markierung aufheben" to { cm = null })
        a.push(Choice(a, if (n == 1) "1 Sender markiert" else "$n Sender markiert", r.map { it.first }, 0) { r[it].second() }) }
    private fun menu() {
        val d = Core.data ?: return; val c = items.getOrNull(list.sel); val r = ArrayList<Pair<String, () -> Unit>>()
        if (c != null) { r.add((if (c.key in favs) "Aus Favoriten entfernen" else "Zu Favoriten hinzufügen") to { fav(c) })
            r.add("Sender verschieben, markieren, ausblenden" to { sortMenu(c) })
            r.add((if (c.archiveDays > 0) "EPG und Archiv" else "EPG des Senders") to { a.push(EpgScreen(a, c)) }) }
        r.add("Multi-EPG" to { a.push(MultiEpg(a, gid.takeIf { !it.startsWith("?") }, c)) })
        r.add("Sender suchen" to { a.input("Sender suchen", "") { q -> if (q.isNotBlank()) { gid = "?$q"; title = "Suche: $q"; val ho = Core.list("chide", d.server).toHashSet(); items = d.channels.filter { it.name.contains(q, true) && it.key !in ho }; list.size = items.size; list.sel = 0 } } })
        r.add("Überall suchen (EPG, Filme, Serien)" to { a.push(SearchScreen(a)) })
        r.add("Hauptmenü" to { a.push(MainMenu(a)) })
        a.push(Choice(a, c?.name ?: "Kanalliste", r.map { it.first }, 0) { r[it].second() })
    }
    companion object { fun prime(now: Long): Long { val c = java.util.Calendar.getInstance(); c.timeInMillis = now * 1000; c.set(java.util.Calendar.HOUR_OF_DAY, 20); c.set(java.util.Calendar.MINUTE, 15); c.set(java.util.Calendar.SECOND, 0); return c.timeInMillis / 1000 } }
}

/** Zweite Infobar: Jetzt und Danach mit Beschreibung. */
class DetailScreen(a: MainActivity) : Screen(a) {
    private var off = 0f
    override fun draw(g: G) {
        g.rect(0f, 0f, 1280f, 720f, Skin.mix(0xFF000000.toInt(), 190)); val now = nowSec()
        if (a.mode == Mode.VOD) { val v = a.vod ?: return; g.text(v.title, 40f, 50f, 1200f, 44f, 32f, Skin.WHITE, G.A.C, true); g.text(v.info, 40f, 96f, 1200f, 30f, 20f, Skin.accent, G.A.C); g.para(v.plot, 90f, 145f, 1100f, 500f, 24f, Skin.WHITE, true, off); g.hints("P" to "Ton und Untertitel", "OK" to "Schließen"); return }
        val c = a.channel ?: return; val s = Core.data?.server ?: return
        val l = Core.epg.near(s, c); val e = a.archEvent ?: l?.firstOrNull { it.live(now) }; val n = l?.firstOrNull { it.start >= (e?.end ?: now) }
        g.text(c.name, 40f, 14f, 1200f, 34f, 22f, Skin.GREY, G.A.C)
        fun bl(v: Event, y: Float, h: Float, col: Int, o: Float) { g.text("${Skin.clock(v.start)} – ${Skin.clock(v.end)}   ${v.title}", 40f, y, 1200f, 42f, 29f, col, G.A.C, true); g.para(v.desc.ifBlank { "Keine Beschreibung" }, 60f, y + 46, 1160f, h, 23f, col, true, o) }
        if (e != null) bl(e, 52f, 260f, Skin.WHITE, off) else g.text("Keine EPG-Daten", 40f, 100f, 1200f, 42f, 26f, Skin.GREY, G.A.C)
        if (n != null) bl(n, 375f, 230f, Skin.accent, 0f)
        g.hints("R" to "EPG und Archiv", "P" to "Ton und Untertitel", "F" to "Multi-EPG", "M" to "Hauptmenü", "OK" to "Schließen")
    }
    override fun key(k: K, rep: Boolean): Boolean {
        when (k) { K.UP -> off = maxOf(0f, off - 60); K.DOWN -> off = minOf(900f, off + 60)
            K.OK, K.INFO -> a.pop(); K.OKLONG -> { a.pop(); if (!Skin.menuKey) { if (a.mode == Mode.VOD) a.tracks() else a.push(MainMenu(a)) } }; K.GREEN, K.PLAY -> { a.pop(); a.tracks() }
            K.RED, K.REW -> if (a.mode != Mode.VOD) { a.pop(); a.push(EpgScreen(a, a.channel!!)) }; K.YELLOW, K.FF -> if (a.mode != Mode.VOD) { a.pop(); a.push(MultiEpg(a)) }; K.BLUE, K.MENU -> { a.pop(); a.push(MainMenu(a)) }
            else -> return false }
        return true
    }
}

/** EPG eines Senders, Vergangenes laeuft aus dem Archiv. */
class EpgScreen(a: MainActivity, val c: Channel, private val at: Long = 0) : Screen(a) {
    override val pig = RectF(781f, 83f, 1237f, 339f)
    private val list = ListBox(36f, 77f, 700f, 35f, 16); private var ev: List<Event>? = null; private var busy = true
    init { val s = Core.data!!.server
        Core.epgPool.execute { val t = nowSec(); val r = try { Core.epg.query(s, c.epgKey, t - 8 * 86400, t + 5 * 86400) } catch (e: Exception) { emptyList() }
            Core.ui.post { set(r); if (!s.xtream || (r.isNotEmpty() && c.archiveDays <= 3)) busy = false; a.draw() }
            if (s.xtream && (r.isEmpty() || c.archiveDays > 3)) Core.io.execute { val sh = s.epgShift * 60L
                val o = try { Xtream(s).epg(c, true).map { Event(it.start + sh, it.end + sh, it.title, it.desc) } } catch (e: Exception) { emptyList() }
                Core.ui.post { busy = false; if (o.size > r.size) { val was = ev?.getOrNull(list.sel)?.start; set(o); if (was != null && moved) list.sel = maxOf(0, o.indexOfFirst { it.start >= was }) }; a.draw() } } } }
    private var moved = false
    private fun set(l: List<Event>) { ev = l; list.size = l.size; now(); if (at > 0) l.indexOfFirst { it.end > at }.let { if (it >= 0) list.sel = it } }
    private fun now() { val l = ev ?: return; val t = nowSec(); val i = l.indexOfFirst { it.end > t }; list.sel = if (i < 0) maxOf(0, l.size - 1) else i }
    private fun day(d: Int) { val l = ev ?: return; val x = l.getOrNull(list.sel) ?: return; val t = x.start + d * 86400; val i = l.indexOfFirst { it.end > t }; list.sel = if (i < 0) l.size - 1 else i }
    private fun arch(e: Event) = c.archiveDays > 0 && e.start < nowSec() && e.start > nowSec() - c.archiveDays * 86400L
    override fun draw(g: G) {
        g.window("EPG – ${c.name}", pig); val now = nowSec(); val l = ev
        if (l.isNullOrEmpty()) g.text(if (busy) "Wird geladen …" else "Keine EPG-Daten für diesen Sender", 36f, 300f, 700f, 40f, 24f, Skin.GREY, G.A.C)
        else list.draw(g) { i, y, sel -> val e = l[i]; val live = e.live(now); val col = if (sel) Skin.WHITE else if (live) Skin.PRIME else if (e.end < now) Skin.GREY else Skin.WHITE
            if (arch(e)) g.glyph(1, 44f, y + 12, Skin.KEYGREEN)
            g.text(Skin.short(e.start), 70f, y, 104f, 35f, 19f, if (sel) Skin.WHITE else Skin.accent); g.text(Skin.clock(e.start), 180f, y, 66f, 35f, 22f, col); g.text(e.title, 254f, y, 474f, 35f, 23f, col) }
        l?.getOrNull(list.sel)?.let { e -> g.para(e.title, 778f, 352f, 462f, 62f, 24f, Skin.accent); val y = 352f + minOf(62f, if (g.width(e.title, 24f) > 455) 66f else 33f)
            g.text("${Skin.short(e.start)}  ${Skin.clock(e.start)} – ${Skin.clock(e.end)}   ${(e.end - e.start) / 60} min", 778f, y, 462f, 28f, 18f, Skin.GREY); if (e.live(now)) g.progress(778f, y + 32, 462f, e.progress(now))
            g.para(e.desc.ifBlank { "Keine Beschreibung" }, 778f, y + 44, 462f, 655 - y - 44, 20f, Skin.WHITE)
            g.hints("<" to "Tag zurück", ">" to "Tag vor", "P" to "Jetzt", "M" to "Multi-EPG", "OK" to if (e.live(now)) (if (arch(e)) "Ab Beginn oder live" else "Umschalten") else if (arch(e)) "Aus dem Archiv ansehen" else "") } ?: g.hints("M" to "Multi-EPG")
    }
    override fun key(k: K, rep: Boolean): Boolean {
        moved = true
        when (k) { K.UP -> list.move(-1, rep); K.DOWN -> list.move(1, rep); K.REW, K.CHUP -> list.page(-1); K.FF, K.CHDN -> list.page(1)
            K.LEFT, K.RED -> day(-1); K.GREEN, K.PLAY -> now(); K.RIGHT, K.YELLOW -> day(1); K.BLUE, K.MENU, K.OKLONG -> { a.pop(); a.push(MultiEpg(a, null, c)) }
            K.OK -> { val e = ev?.getOrNull(list.sel) ?: return true
                fun zap() { a.closeAll(); a.zap(c, if (a.playlist.any { it.key == c.key }) a.groupId else Core.data?.let { Core.home(it, c) } ?: c.group) }
                if (e.live(nowSec())) { if (arch(e)) a.push(Choice(a, e.title, listOf("Von Anfang an", "Live ansehen"), 0) { if (it == 0) { a.closeAll(); a.playArchive(c, e) } else zap() }) else zap() }
                else if (arch(e)) { a.closeAll(); a.playArchive(c, e) } else if (e.start < nowSec()) a.toast(if (c.archiveDays > 0) "Schon aus dem Archiv gefallen" else "Dieser Sender hat kein Archiv") }
            else -> return false }
        return true
    }
}

/** Raster ueber mehrere Sender wie der Cool Multi Guide. */
class MultiEpg(a: MainActivity, gid0: String? = null, at: Channel? = null) : Screen(a) {
    override val pig = RectF(45f, 83f, 397f, 281f)
    private val gid = gid0 ?: a.groupId; private val ch = a.groupItems(gid); private val rows = 7; private val span = 9000L
    private var row = maxOf(0, ch.indexOfFirst { it.key == (at ?: a.channel)?.key }); private var from = half(nowSec()); private var cur = nowSec()
    private val got = HashMap<String, List<Event>>(); private var ask = ""
    private fun half(t: Long) = t - t % 1800
    private fun rowTop() = row / rows * rows
    private fun load() { val s = Core.data?.server ?: return; val t = rowTop(); val k = "$t|$from"; if (k == ask) return; ask = k; val l = ch.drop(t).take(rows); val f = from
        Core.epgPool.execute { val r = l.associate { it.key to try { Core.epg.query(s, it.epgKey, f - 7200, f + span + 7200) } catch (e: Exception) { emptyList() } }; Core.ui.post { if (ask == k) { got.clear(); got.putAll(r); a.draw() } } } }
    private fun sel(): Event? = ch.getOrNull(row)?.let { got[it.key] }?.firstOrNull { it.live(cur) }
    override fun draw(g: G) {
        load(); g.window("Multi-EPG – ${a.groupName(gid)}", pig); val now = nowSec(); val e = sel(); val c = ch.getOrNull(row)
        if (e != null) { g.text("${Skin.clock(e.start)} – ${Skin.clock(e.end)}", 425f, 78f, 150f, 34f, 21f, Skin.WHITE); g.text(e.title, 580f, 78f, 660f, 34f, 25f, Skin.accent, G.A.L, true); g.para(e.desc.ifBlank { "Keine Beschreibung" }, 425f, 118f, 815f, 166f, 20f, Skin.WHITE)
        } else g.text(c?.name ?: "Keine Sender", 425f, 78f, 800f, 34f, 25f, Skin.accent)
        val x0 = 200f; val w = 1040f; val y0 = 322f; val rh = 47f; fun px(t: Long) = x0 + w * (t - from) / span
        g.text(Skin.short(from), 42f, 292f, 150f, 28f, 18f, Skin.accent)
        for (k in 0..4) g.text(Skin.clock(from + k * 1800), px(from + k * 1800) + 4, 292f, 90f, 28f, 18f, Skin.WHITE)
        for (k in 0 until rows) { val i = rowTop() + k; val q = ch.getOrNull(i) ?: break; val y = y0 + k * rh; val me = i == row
            g.vgrad(42f, y, 154f, rh - 3, if (me) 0xFF1010A0.toInt() else 0xFF4A4A4A.toInt(), if (me) 0xFF000050.toInt() else 0xFF202020.toInt()); g.text(q.name, 50f, y, 140f, rh - 3, 17f, Skin.WHITE)
            val l = got[q.key]; if (l.isNullOrEmpty()) { g.rect(x0, y, w, rh - 3, 0xFF181818.toInt()); g.text(if (l == null) "…" else "Keine EPG-Daten", x0 + 10, y, 400f, rh - 3, 17f, Skin.GREY) }
            l?.forEach { v -> val l0 = maxOf(x0, px(v.start)); val r0 = minOf(x0 + w, px(v.end)); if (r0 - l0 > 1) { val s = me && v === e
                val (t, b) = if (s) Skin.sel to Skin.mix(Skin.sel, 170) else if (v.live(now)) 0xFF0A8A0A.toInt() to 0xFF045004.toInt() else if (me) 0xFF101090.toInt() to 0xFF000048.toInt() else 0xFF444444.toInt() to 0xFF1E1E1E.toInt()
                g.rect(l0, y, r0 - l0 - 2, rh - 3, 0xFF000000.toInt()); g.vgrad(l0, y, r0 - l0 - 2, rh - 3, t, b); g.text(v.title, l0 + 7, y, r0 - l0 - 14, rh - 3, 18f, Skin.WHITE) } } }
        if (now in from..(from + span)) g.rect(px(now), 316f, 2f, minOf(rows, ch.size - rowTop()) * rh + 5, Skin.WHITE)
        g.hints("R" to "2 Std. zurück", "F" to "2 Std. vor", "P" to (if (cur < ChannelScreen.prime(now) && now < ChannelScreen.prime(now)) "20:15" else "Jetzt"), "M" to "EPG des Senders", "OK" to "Umschalten")
    }
    private fun goto(t: Long) { cur = t; if (t < from || t >= from + span) from = half(t) - if (t < from) 3600 else 0 }
    override fun key(k: K, rep: Boolean): Boolean {
        val n = ch.size; if (n == 0 && k != K.BACK && k != K.BACKLONG) return true; val now = nowSec()
        when (k) { K.UP -> row = if (row == 0) (if (rep) 0 else n - 1) else row - 1; K.DOWN -> row = if (row == n - 1) (if (rep) row else 0) else row + 1
            K.CHUP -> row = maxOf(0, row - rows); K.CHDN -> row = minOf(n - 1, row + rows)
            K.LEFT -> { val e = sel(); goto(if (e != null) e.start - 60 else cur - 1800) }; K.RIGHT -> { val e = sel(); goto(if (e != null) e.end + 1 else cur + 1800) }
            K.RED, K.REW -> { from -= 7200; cur = from + 3600 }; K.YELLOW, K.FF -> { from += 7200; cur = from + 3600 }
            K.GREEN, K.PLAY -> { val p = ChannelScreen.prime(now); if (cur < p && now < p) { from = half(p - 900); cur = p + 60 } else { from = half(now); cur = now } }
            K.BLUE, K.MENU -> { a.pop(); a.push(EpgScreen(a, ch[row])) }
            K.OK -> { val c = ch[row]; val e = sel()
                if (e != null && e.end < now && c.archiveDays > 0) { a.closeAll(); a.playArchive(c, e) } else if (e == null || e.live(now)) { a.closeAll(); a.zap(c, gid) } else a.toast(if (e.start > now) "Beginnt erst um ${Skin.clock(e.start)}" else "Dieser Sender hat kein Archiv") }
            K.OKLONG -> a.push(EpgScreen(a, ch[row]))
            else -> return false }
        return true
    }
}
