package de.pepesus.streamview

import android.graphics.Bitmap
import android.graphics.RectF
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.util.UUID

/** Auswahlfenster ueber dem Bild. */
open class Choice(a: MainActivity, val title: String, val rows: List<String>, sel: Int, val done: (Int) -> Unit) : Screen(a) {
    override val full = false
    private val n = minOf(rows.size, 12); private val w = 640f; private val h = 70f + n * 40; private val y = (720 - h) / 2
    private val list = ListBox(320f + 12, y + 56, w - 34, 40f, n).also { it.size = rows.size; it.sel = sel }
    override fun draw(g: G) { g.rect(0f, 0f, 1280f, 720f, 0x70000000); g.rect(320f, y, w, h, 0xF4000000.toInt()); g.vgrad(320f, y, w, 60f, Skin.bar, Skin.mix(Skin.bar, 0)); g.frame(320f, y, w, h, 2f, Skin.BORDER)
        g.text(title, 340f, y + 8, w - 40, 40f, 24f, Skin.accent, G.A.L, true); list.draw(g) { i, yy, _ -> g.text(rows[i], list.x + 14, yy, list.w - 28, 40f, 23f, Skin.WHITE) } }
    override fun key(k: K, rep: Boolean): Boolean { when (k) { K.UP -> list.move(-1, rep); K.DOWN -> list.move(1, rep); K.OK -> { a.pop(); done(list.sel) }; K.BACK, K.MENU -> a.pop(); K.BACKLONG -> return false; else -> {} }; return true }
}

/** Liste mit Haken zum Ein- und Ausblenden vieler Eintraege auf einmal. Gespeichert wird beim Verlassen. */
class CheckScreen(a: MainActivity, private val title: String, private val all: List<Triple<String, String, String>>, hidden: Collection<String>, private val save: (List<String>) -> Unit) : Screen(a) {
    override val pig: RectF? = RectF(791f, 83f, 1237f, 334f)
    private val off = HashSet(hidden); private val list = ListBox(36f, 77f, 710f, 35f, 16); private var filter = ""; private var rows = all; private var from = -1
    init { list.size = rows.size }
    private fun find(q: String) { filter = q; rows = if (q.isBlank()) all else all.filter { it.second.contains(q, true) }; list.size = rows.size; list.sel = 0; from = -1 }
    private fun range() { rows.getOrNull(if (from in rows.indices) from else list.sel)?.let { r -> val hide = r.first in off; val x = if (from in rows.indices) from else list.sel; for (i in minOf(x, list.sel)..maxOf(x, list.sel)) if (hide) off.add(rows[i].first) else off.remove(rows[i].first) } }
    override fun hidden() = save(all.map { it.first }.filter { it in off })
    override fun draw(g: G) {
        g.window(title, pig); if (rows.isEmpty()) g.text("Kein Treffer", 36f, 200f, 710f, 40f, 22f, Skin.GREY, G.A.C)
        list.draw(g) { i, y, sel -> val r = rows[i]; val on = r.first !in off; g.check(46f, y + 8, on); g.text(r.second, 80f, y, 590f, 35f, 23f, if (on || sel) Skin.WHITE else Skin.GREY); g.text(r.third, 676f, y, 62f, 35f, 18f, if (sel) Skin.WHITE else Skin.GREY, G.A.R) }
        g.text("${all.count { it.first !in off }} von ${all.size} sichtbar", 788f, 352f, 452f, 36f, 25f, Skin.accent)
        if (filter.isNotBlank()) g.text("Suche: „$filter“ (${rows.size} Treffer)", 788f, 392f, 452f, 30f, 20f, Skin.WHITE)
        g.para(if (filter.isBlank()) "Einträge ohne Haken werden ausgeblendet. Mit der Suche kannst du zum Beispiel alle Einträge mit „DE“ in einem Schritt ein- oder ausschalten." else "Die Pause-Taste schaltet jetzt nur die Treffer um. Zurück beendet die Suche.", 788f, 432f, 452f, 200f, 20f, Skin.GREY)
        if (!Skin.menuKey) { g.hints("OK" to "Haken", "OK lang" to "Suchen, alle ein/aus, bis hierher", "Zurück" to if (filter.isBlank()) "Speichern" else "Suche beenden"); return }
        g.hints("OK" to "Haken", "OK lang" to "Bis hierher", "P" to if (filter.isBlank()) "Alle ein/aus" else "Treffer ein/aus", "M" to "Suchen", "R" to " ", "F" to "Seite", "Zurück" to if (filter.isBlank()) "Speichern" else "Suche beenden")
    }
    override fun key(k: K, rep: Boolean): Boolean {
        when (k) { K.UP -> list.move(-1, rep); K.DOWN -> list.move(1, rep); K.REW, K.LEFT, K.CHUP -> list.page(-1); K.FF, K.RIGHT, K.CHDN -> list.page(1)
            K.OK -> rows.getOrNull(list.sel)?.let { if (!off.remove(it.first)) off.add(it.first); from = list.sel }
            // Bereich: alles zwischen dem letzten Haken und hier gleich setzen
            K.OKLONG -> if (!Skin.menuKey) a.push(object : Choice(a, title, listOf("Suchen", if (filter.isBlank()) "Alle ein/aus" else "Treffer ein/aus", "Vom letzten Haken bis hierher"), 0, { when (it) { 0 -> key(K.MENU, false); 1 -> key(K.PLAY, false); else -> range() } }) {}) else range()
            K.PLAY -> { val ids = rows.map { it.first }; if (ids.any { it !in off }) off.addAll(ids) else off.removeAll(ids.toSet()) }
            K.MENU -> a.input("Suchen", filter) { find(it) }
            K.BACK -> if (filter.isNotBlank()) find("") else return false
            else -> return false }
        return true
    }
}

class Row(val label: String, val value: () -> String = { "" }, val help: String = "", val act: (Int) -> Unit)

abstract class RowScreen(a: MainActivity, private val title: String) : Screen(a) {
    override val pig: RectF? = RectF(791f, 83f, 1237f, 334f)
    protected val list = ListBox(36f, 80f, 710f, 36f, 16); protected var rows: List<Row> = emptyList()
    abstract fun build(): List<Row>
    fun rebuild() { rows = build(); list.size = rows.size; list.clamp() }
    override fun shown() = rebuild()
    override fun draw(g: G) { g.window(title, pig)
        list.draw(g) { i, y, sel -> val r = rows[i]; val v = r.value(); val vw = if (v.isEmpty()) 0f else minOf(340f, g.width(v, 21f) + 4); g.text(r.label, 56f, y, 660 - vw, 36f, 23f, Skin.WHITE); if (v.isNotEmpty()) g.text(v, 736 - vw, y, vw, 36f, 20f, if (sel) Skin.WHITE else Skin.accent, G.A.R) }
        rows.getOrNull(list.sel)?.let { side(g, it) }; foot(g) }
    open fun side(g: G, r: Row) { g.text(r.label, 788f, 352f, 452f, 36f, 25f, Skin.accent); g.para(r.help, 788f, 396f, 452f, 260f, 21f, Skin.WHITE) }
    open fun foot(g: G) {}
    override fun key(k: K, rep: Boolean): Boolean { when (k) { K.UP -> list.move(-1, rep); K.DOWN -> list.move(1, rep); K.OK -> rows.getOrNull(list.sel)?.act?.invoke(0)
        K.LEFT, K.RIGHT -> rows.getOrNull(list.sel)?.let { if (it.value().isNotEmpty()) it.act(if (k == K.LEFT) -1 else 1) }; K.MENU -> a.pop(); else -> return false }; return true }
}

class MainMenu(a: MainActivity) : RowScreen(a, "Hauptmenü") {
    override fun build() = listOf(
        Row("Kanalliste", help = "Sender, Bouquets, Favoriten und Server.") { a.pop(); a.push(ChannelScreen(a)) },
        Row("EPG und Archiv", help = "Programm des laufenden Senders. Vergangene Sendungen mit grünem Zeichen lassen sich nachträglich ansehen, wenn der Anbieter ein Archiv hat.") { a.channel?.let { a.push(EpgScreen(a, it)) } },
        Row("Multi-EPG", help = "Programmraster für das aktuelle Bouquet.") { if (a.channel != null) a.push(MultiEpg(a)) },
        Row("Filme", help = "Filme des Servers mit Cover, Suche und Weiterschauen.") { a.openMovies(false) },
        Row("Serien", help = "Serien mit allen Folgen; die nächste Folge startet automatisch.") { a.openMovies(true) },
        Row("Überall suchen", help = "Ein Begriff, Treffer aus Sendern, EPG, Filmen und Serien.") { if (Core.data == null) a.toast("Kein Server aktiv") else a.push(SearchScreen(a)) },
        Row("Andere Quelle für diesen Sender", help = "Derselbe Sender in anderer Qualität oder von einem deiner anderen Server.") { a.closeAll(); a.pickSource() },
        Row("Ton, Untertitel und Bild", help = "Tonspur, Untertitel und Bildformat.") { a.closeAll(); a.tracks() },
        Row("Vorheriger Sender", help = "Zurück zum zuletzt gesehenen Sender. Schneller: Zurück-Taste lange drücken.") { a.closeAll(); a.recall() },
        Row("Server verwalten", help = "Server hinzufügen, ändern, löschen oder umschalten.") { a.push(ServerScreen(a)) },
        Row("Sichern und übertragen", help = "Server, Favoriten, Reihenfolge und Einstellungen sichern, einspielen oder auf ein anderes Gerät übertragen.") { a.push(BackupScreen(a)) },
        Row("Einstellungen", help = "Farben, Bedienung, Bildrate und Puffer.") { a.push(SettingsScreen(a)) },
        Row("Sender und EPG neu laden", help = "Holt Senderliste und EPG sofort neu. Automatisch passiert das alle 12 Stunden.") { val s = Core.active; if (s != null) { a.closeAll(); a.toast("Wird neu geladen …"); a.startServer(s, true) { a.toast("Senderliste ist aktuell") } } },
        Row("Nach Updates suchen", { BuildConfig.VERSION_NAME }, "Holt neue Versionen von GitHub und installiert sie direkt.") { if (it == 0) Updater.check(a, false) },
        Row("Beenden", help = "StreamView schließen.") { a.finish() })
    override fun foot(g: G) = g.text("StreamView ${BuildConfig.VERSION_NAME} by PepeSus", 840f, 672f, 400f, 31f, 17f, Skin.GREY, G.A.R).let { }
}

class SettingsScreen(a: MainActivity) : RowScreen(a, "Einstellungen") {
    private fun pick(label: String, key: String, opts: List<String>, def: String, help: String, after: () -> Unit = {}) = Row(label, { Core.str(key, def) }, help) { d ->
        val i = maxOf(0, opts.indexOf(Core.str(key, def))); fun set(n: Int) { Core.set(key, opts[n]); after() }
        if (d == 0) a.push(Choice(a, label, opts, i) { set(it) }) else set(Math.floorMod(i + d, opts.size)) }
    private fun sw(label: String, key: String, def: Boolean, help: String, after: () -> Unit = {}) = Row(label, { if (Core.on(key, def)) "ein" else "aus" }, help) { Core.set(key, !Core.on(key, def)); after() }
    override fun build() = listOf(
        pick("Mini-TV steht", "tvside", listOf("Rechts", "Links"), "Rechts", "Auf welcher Seite das kleine Bild in der Kanalliste sitzt. Die Senderliste steht auf der anderen Seite.") { a.place() },
        pick("Farbe der Infobar", "bar", Skin.bars.keys.toList(), Skin.bars.keys.first(), "Grundfarbe von Infobar und Fenstertiteln.") { Skin.load() },
        sw("Farbverlauf oben und unten", "fade", false, "Der weiche Übergang in der Farbe der Infobar, wie beim Kraven-Skin.") { Skin.load() },
        pick("Farbe der Auswahl", "sel", Skin.selections.keys.toList(), Skin.selections.keys.first(), "Balken in allen Listen.") { Skin.load() },
        pick("Zweite Schriftfarbe", "accent", Skin.accents.keys.toList(), Skin.accents.keys.first(), "Überschriften, laufende Sendungen in Klammern und die nächste Sendung.") { Skin.load() },
        pick("Farbe der Balken", "prog", Skin.progs.keys.toList(), Skin.progs.keys.first(), "Fortschritt der Sendung in Kanalliste, EPG und Infobar.") { Skin.load() },
        pick("Hintergrund", "trans", Skin.transs.keys.toList(), "Mittel (Kraven)", "Wie stark das Fernsehbild durch Listen ohne Mini-TV scheint.") { Skin.load() },
        sw("Mini-TV in der Kanalliste", "minitv", true, "Das laufende Bild verkleinert neben der Liste. Ohne Mini-TV läuft es im Hintergrund weiter.") { a.place() },
        sw("Erst Vorschau, dann Vollbild", "preview", false, "Ein: Das erste OK schaltet im Mini-TV um, das zweite OK schließt die Liste."),
        sw("Picons in der Kanalliste", "picons", true, "Senderlogos vom Server."),
        sw("Restzeit mit Balken", "listprogress", true, "Restminuten und Fortschritt je Sender in der Kanalliste."),
        sw("Technikdaten in der Infobar", "tech", true, "Auflösung, Bild- und Tonformat oben rechts."),
        pick("Infobar anzeigen für", "bartime", listOf("3 s", "5 s", "8 s", "12 s"), "5 s", "Anzeigedauer nach dem Umschalten."),
        pick("Bildrate", "rate", listOf("Automatisch", "50 Hz", "60 Hz"), "Automatisch", "Deutsches Fernsehen sendet mit 50 Bildern. Mit „50 Hz“ laufen Schwenks und Laufschriften ruhiger.") { a.applyRate() },
        pick("Bildformat", "aspect", listOf("Original", "Zoom", "Strecken"), "Original", "Original zeigt das ganze Bild, Zoom füllt den Schirm.") { a.place() },
        pick("Ausweichquelle bei Hängern", "altsrc", listOf("Automatisch", "Nachfragen", "Aus"), "Automatisch", "Läuft ein Sender nicht, nimmt StreamView denselben in anderer Qualität oder von einem deiner anderen Server. Dort zählt das als Verbindung."),
        pick("Sender vom Server laden", "evch", Core.every.keys.toList(), "Alle 12 Stunden", "Läuft still im Hintergrund, auch während du schaust. Favoriten, Reihenfolge und ausgeblendete Bouquets bleiben erhalten. Filme und Serien werden immer frisch geladen."),
        pick("EPG laden", "evepg", Core.every.keys.toList(), "Alle 12 Stunden", "Bei großen Anbietern dauert das EPG am längsten. Es reicht etwa drei Tage voraus."),
        pick("Neue Bouquets vom Anbieter", "newgrp", listOf("Anzeigen", "Ausblenden"), "Anzeigen", "Was passieren soll, wenn der Anbieter neue Bouquets hinzufügt. „Ausblenden“ hält deine Liste, wie sie ist."),
        sw("Automatisch nach Updates suchen", "autoupdate", true, "Einmal am Tag beim Start. Installiert wird nur, wenn du zustimmst."),
        pick("Puffer", "buffer", listOf("Klein (schnelles Zappen)", "Normal", "Groß (wackelige Leitung)"), "Normal", "Gilt ab dem nächsten Umschalten."))
}

class ServerScreen(a: MainActivity) : RowScreen(a, "Server verwalten") {
    companion object { fun about(s: Server): String { val l = ArrayList<String>(); l.add(if (s.xtream) "Xtream-Codes" else "M3U-Liste" + (if (Local.isLocal(s.url)) if (s.url.startsWith("upload:")) ", per Handy hochgeladen" else ", Datei auf dem Gerät" else ""))
        if (Core.active === s) { l.add("Aktiv"); Core.data?.let { d -> l.add("${d.channels.size} Sender in ${d.groups.size} Bouquets"); l.add("Sender geladen: ${Skin.short(d.loaded)} ${Skin.clock(d.loaded)}"); Core.epg.loadedAt(s).let { if (it > 0) l.add("EPG geladen: ${Skin.short(it)} ${Skin.clock(it)}") }; if (Core.epgError.isNotEmpty()) l.add(Core.epgError) } }
        if (s.expires > 0) l.add("Läuft ab: " + java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.GERMANY).format(java.util.Date(s.expires * 1000)) + (if (s.expires < nowSec()) " (abgelaufen)" else "")); if (s.maxCon.isNotBlank()) l.add("Gleichzeitige Verbindungen: ${s.maxCon}"); return l.joinToString("\n") } }
    override fun build() = Core.servers.map { s -> Row(s.name, { if (Core.active === s) "aktiv" else if (s.xtream) "Xtream" else "M3U" }, about(s)) { d -> if (d == 0) a.push(Choice(a, s.name, listOf("Aktivieren", "Bearbeiten", "Löschen"), 0) { when (it) {
        0 -> { a.closeAll(); a.startServer(s) }; 1 -> a.push(ServerEdit(a, s))
        2 -> a.confirm("„${s.name}“ wirklich löschen?", 1) { val was = Core.active === s; Core.delete(s); if (was) { a.player.stop(); a.channel = null; a.mode = Mode.LIVE; a.playlist = emptyList(); a.previous = null; Core.active?.let { n -> a.startServer(n) } }; if (Core.servers.isEmpty()) { a.closeAll(); a.push(SetupScreen(a, true)) } else rebuild() } } }) } } +
        Row("Server hinzufügen", help = "Am Handy, am PC oder direkt hier eintragen.") { a.push(SetupScreen(a, false)) }
}

class ServerEdit(a: MainActivity, private val old: Server?, type: String = "xtream") : RowScreen(a, if (old == null) "Neuer Server" else "Server bearbeiten") {
    private val s = if (old != null) Server.of(old.json()) else Server(UUID.randomUUID().toString().take(8), "", type, "")
    private var busy = false; private var msg = ""
    private fun t(label: String, get: () -> String, help: String, secret: Boolean = false, uri: Boolean = false, set: (String) -> Unit) = Row(label, { get().let { if (it.isEmpty()) "–" else if (secret) "••••••" else it } }, help) { d -> if (d == 0) a.input(label, get(), secret, uri) { set(it); rebuild() } }
    override fun build(): List<Row> = listOf(
        t("Name", { s.name }, "Frei wählbar, zum Beispiel „Wohnzimmer“.") { s.name = it },
        t(if (s.xtream) "Server-Adresse" else "M3U-Adresse", { s.url }, if (s.xtream) "Mit Port, zum Beispiel http://beispiel.de:8080" else "Der komplette Link zur Liste. Bei einer Datei vom Gerät steht hier der Speicherort.", uri = true) { s.url = it }) +
        (if (s.xtream) emptyList() else listOf(Row("Datei vom Gerät wählen", { if (s.url.startsWith("file://") || s.url.startsWith("content://")) "gewählt" else "" }, "M3U-Datei vom internen Speicher oder USB-Stick. StreamView liest sie neu ein, sobald sie sich ändert. Favoriten und eigene Bouquets bleiben erhalten.") { d -> if (d == 0) Local.choose(a) { u, n -> s.url = u; if (s.name.isBlank()) s.name = n; rebuild() } })) +
        (if (s.xtream) listOf(t("Benutzername", { s.user }, "") { s.user = it }, t("Passwort", { s.pass }, "", true) { s.pass = it }) else emptyList()) + listOf(
        t("EPG-Adresse", { s.epgUrl }, if (s.xtream) "Leer lassen, dann kommt das EPG vom Server." else "XMLTV-Link, auch als .gz. Leer lassen, wenn er in der M3U steht.", uri = true) { s.epgUrl = it },
        Row("EPG-Zeitversatz", { (if (s.epgShift > 0) "+" else "") + "${s.epgShift} min" }, "Links und rechts in 30-Minuten-Schritten, falls das EPG verschoben ist.") { d -> if (d != 0) s.epgShift = (s.epgShift + d * 30).coerceIn(-720, 720) }) +
        (if (s.xtream) listOf(Row("Stream-Format", { if (s.format == "ts") "MPEG-TS" else "HLS" }, "MPEG-TS schaltet meist schneller um. HLS hilft bei wackeligen Verbindungen.") { s.format = if (s.format == "ts") "m3u8" else "ts" }) else emptyList()) + listOf(
        t("User-Agent", { s.ua }, "Nur nötig, wenn der Anbieter einen bestimmten verlangt.") { s.ua = it },
        Row(if (busy) "Wird geprüft …" else "Prüfen und speichern", help = msg.ifEmpty { "Testet die Zugangsdaten und lädt die Sender." }) { if (!busy) save() })
    private fun save() { if (s.url.isBlank()) { a.toast("Die Adresse fehlt"); return }
        busy = true; rebuild(); add(a, s, old) { e -> busy = false; if (e == null) { a.closeAll() } else { msg = e; a.toast(e, 6000) }; rebuild() } }
    override fun side(g: G, r: Row) { super.side(g, r); if (msg.isNotEmpty() && r.label != "Prüfen und speichern") g.para(msg, 788f, 560f, 452f, 90f, 20f, Skin.KEYYELLOW) }
    companion object {
        /** Prueft und speichert einen Server; erkennt M3U-Links von Xtream-Servern. done(null) = Erfolg. */
        fun add(a: MainActivity, s: Server, old: Server?, done: (String?) -> Unit) = Core.io.execute {
            val err = try {
                val m = if (!s.xtream) Regex("^(https?://[^/]+)/get\\.php\\?(.*)$").find(s.url) else null
                if (m != null) { val q = m.groupValues[2].split("&").associate { it.substringBefore("=") to java.net.URLDecoder.decode(it.substringAfter("=", ""), "UTF-8") }
                    val x = Server(s.id, s.name, "xtream", m.groupValues[1], q["username"] ?: "", q["password"] ?: "", s.epgUrl, s.ua, "ts", s.epgShift)
                    try { Xtream(x).login(); s.type = "xtream"; s.url = x.url; s.user = x.user; s.pass = x.pass; s.format = "ts"; s.expires = x.expires; s.maxCon = x.maxCon; s.tz = x.tz } catch (e: Exception) { } }
                if (s.xtream) Xtream(s).login() else (if (Local.isLocal(s.url)) Local.open(s) else Net.open(s.url, s.ua)).use { i -> val b = ByteArray(512); val n = i.read(b); if (n <= 0 || !String(b, 0, n).contains("#EXT", true)) throw NetException(if (Local.isLocal(s.url)) "Diese Datei ist keine M3U-Liste." else "Unter dieser Adresse liegt keine M3U-Liste.") }
                null } catch (e: Throwable) { Net.msg(e) }
            Core.ui.post { if (err == null) { if (s.name.isBlank()) s.name = "Server ${Core.servers.size + 1}"; val i = Core.servers.indexOfFirst { it.id == s.id }; if (i >= 0) Core.servers[i] = s else Core.servers.add(s); Core.saveServers(); a.startServer(s, true) }; done(err); a.draw() } }
    }
}

/** Gemeinsame Grundlage fuer Einrichtung und Sicherung per Handy/PC im gleichen Netz. */
abstract class WebScreen(a: MainActivity, title: String, private val backup: Boolean) : RowScreen(a, title) {
    override val pig: RectF? = null
    private var web: WebSetup? = null; private var qr: Bitmap? = null; private var url = ""; protected var note = ""
    override fun shown() { super.shown(); if (web == null) {
        val w = WebSetup(backup, { s, res -> Core.ui.post { note = "Zugangsdaten werden geprüft …"; a.draw(); ServerEdit.add(a, s, null) { e -> note = e ?: ""; res(e); if (e == null) { a.closeAll(); a.toast("„${s.name}“ ist eingerichtet") } } } }, { b -> Core.ui.post { if (a.stack.lastOrNull() === this) a.offerRestore(b) } })
        val ip = w.start(); if (ip != null) { web = w; url = "http://$ip:${w.port}"; qr = code("$url/?pin=${w.pin}") } else note = "Kein Netzwerk gefunden." } }
    override fun hidden() { web?.stop(); web = null }
    private fun code(t: String): Bitmap { val m = QRCodeWriter().encode(t, BarcodeFormat.QR_CODE, 0, 0); return Bitmap.createBitmap(m.width, m.height, Bitmap.Config.ARGB_8888).also { b -> for (y in 0 until m.height) for (x in 0 until m.width) b.setPixel(x, y, if (m.get(x, y)) 0xFF000000.toInt() else -1) }.let { Bitmap.createScaledBitmap(it, it.width * 8, it.height * 8, false) } }
    override fun side(g: G, r: Row) {
        g.text("Am bequemsten mit Handy oder PC", 788f, 84f, 452f, 36f, 24f, Skin.accent)
        qr?.let { g.image(it, 874f, 132f, 280f, 280f) }
        if (url.isNotEmpty()) { g.para("QR-Code scannen oder im Browser öffnen (gleiches WLAN):", 788f, 428f, 452f, 60f, 20f, Skin.WHITE); g.text(url, 788f, 488f, 452f, 38f, 27f, Skin.WHITE, G.A.L, true); g.text("PIN: ${web?.pin ?: ""}", 788f, 526f, 452f, 38f, 27f, Skin.accent, G.A.L, true) }
        if (note.isNotEmpty()) g.para(note, 788f, 575f, 452f, 80f, 21f, Skin.KEYYELLOW)
        val ty = 80f + rows.size * 36 + 40; g.para(text, 56f, ty, 660f, 655 - ty, 21f, Skin.GREY)
    }
    abstract val text: String
    /** Holt die Sicherung direkt von einem anderen Geraet, auf dem "Sichern und uebertragen" offen ist. */
    protected fun fetchOther() = a.input("Adresse am anderen Gerät (z. B. 192.168.2.50)", Core.str("otherip"), uri = true) { ip -> if (ip.isNotBlank()) a.input("PIN am anderen Gerät", "") { pin ->
        Core.set("otherip", ip); note = "Sicherung wird geholt …"; a.draw()
        Core.io.execute { val r = try { WebSetup.fetch(ip, pin) to "" } catch (e: Throwable) { null to Net.msg(e) }; Core.ui.post { note = r.second; if (r.first != null && a.stack.lastOrNull() === this) a.offerRestore(r.first!!); a.draw() } } } }
}

class SetupScreen(a: MainActivity, private val first: Boolean) : WebScreen(a, if (first) "StreamView by PepeSus" else "Server hinzufügen", false) {
    override fun build() = listOf(Row("Xtream-Zugang hier eintragen") { a.push(ServerEdit(a, null, "xtream")) }, Row("M3U-Link hier eintragen") { a.push(ServerEdit(a, null, "m3u")) }, Row("M3U-Datei vom Gerät oder USB-Stick wählen") { Local.choose(a) { u, n -> note = "Datei wird gelesen …"; a.draw(); ServerEdit.add(a, Server(UUID.randomUUID().toString().take(8), n, "m3u", u), null) { e -> note = e ?: ""; if (e == null) { a.closeAll(); a.toast("„$n“ ist eingerichtet") } } } }, Row("Alles von einem anderen Gerät holen") { fetchOther() }) + (if (first) emptyList() else listOf(Row("Zurück") { a.pop() }))
    override val text = "Hast du StreamView schon auf einem anderen Gerät? Dort Menü → „Sichern und übertragen“ öffnen und hier die Adresse und PIN eingeben, die dort stehen.\n\nWeitere Server kannst du später jederzeit ergänzen und in der Kanalliste umschalten: zweimal nach links."
}

class BackupScreen(a: MainActivity) : WebScreen(a, "Sichern und übertragen", true) {
    override fun build() = listOf(Row("Alles von einem anderen Gerät holen") { fetchOther() }, Row("Zurück") { a.pop() })
    override val text = "Sichern oder einspielen: QR-Code mit dem Handy scannen.\n\nAuf ein anderes Gerät übertragen: Diese Seite offen lassen, am anderen Gerät „Alles von einem anderen Gerät holen“ wählen und Adresse und PIN von hier eingeben.\n\nDie Sicherung enthält deine Zugangsdaten. Bitte nicht weitergeben."
}
