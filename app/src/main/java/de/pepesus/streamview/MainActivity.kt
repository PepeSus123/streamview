package de.pepesus.streamview

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.os.Bundle
import android.text.InputType
import android.view.*
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import androidx.media3.common.C

enum class K { UP, DOWN, LEFT, RIGHT, OK, OKLONG, BACK, BACKLONG, MENU, PLAY, REW, FF, CHUP, CHDN, INFO, GUIDE, RED, GREEN, YELLOW, BLUE, DIGIT }
enum class Mode { LIVE, ARCHIVE, VOD }

abstract class Screen(val a: MainActivity) {
    open val pig: RectF? = null
    open val full = true
    /** true: gedrueckt gehaltene Pause-Taste wirkt fortlaufend */
    open val repeatPlay get() = false
    abstract fun draw(g: G)
    abstract fun key(k: K, rep: Boolean): Boolean
    open fun shown() {}
    open fun hidden() {}
}

class MainActivity : Activity() {
    lateinit var stage: Stage; lateinit var player: Player; lateinit var surface: SurfaceView; private lateinit var subs: androidx.media3.ui.SubtitleView
    val stack = ArrayList<Screen>()
    var mode = Mode.LIVE
    var channel: Channel? = null; var previous: Pair<String, Channel>? = null
    var groupId = "*all"; var playlist: List<Channel> = emptyList()
    var archEvent: Event? = null; var archBase = 0L
    var vodList: List<Vod> = emptyList(); var vodIdx = 0
    val vod get() = vodList.getOrNull(vodIdx)
    var barUntil = 0L; private var toast = ""; private var toastUntil = 0L; private var digits = ""

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Core.init(this); Skin.load(); Core.trimImages()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root = FrameLayout(this); root.setBackgroundColor(Color.BLACK)
        surface = SurfaceView(this); stage = Stage(this); subs = androidx.media3.ui.SubtitleView(this)
        root.addView(surface, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER)); root.addView(subs, FrameLayout.LayoutParams(-1, -1)); root.addView(stage, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        @Suppress("DEPRECATION") run { window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY }
        player = Player(this, surface, { place(); draw() }, { vodEnded() }, { subs.setCues(it) })
        player.onStuck = { stuck() }
        Core.onRedraw = { draw() }
        Core.onData = { n -> sync(); (stack.lastOrNull() as? ChannelScreen)?.shown()
            if (n > 0) toast((if (n == 1) "1 neues Bouquet" else "$n neue Bouquets") + " vom Anbieter" + (if (Core.str("newgrp", "Anzeigen") == "Ausblenden") " (ausgeblendet)" else ""), 5000) }
        root.addOnLayoutChangeListener { _, l, t, r, bt, ol, ot, or, ob -> if (r - l != or - ol || bt - t != ob - ot) root.post { place() } }
        applyRate()
        val s = Core.active
        if (s == null) push(SetupScreen(this, true)) else startServer(s)
        stage.post(tick); stage.postDelayed({ if (!isFinishing) Updater.check(this, true) }, 6000)
    }

    private var ticks = 0
    private val tick = object : Runnable { override fun run() { draw(); if (mode == Mode.VOD && player.playing) saveVod(); if (++ticks % 60 == 0) Core.autoRefresh()
        // laenger als 15 Sekunden kein Bild: Ausweichquelle suchen
        waiting = if (mode == Mode.LIVE && player.buffering && player.playing && player.url.isNotEmpty()) waiting + 1 else 0; if (waiting == 15) stuck()
        stage.postDelayed(this, 1000 - System.currentTimeMillis() % 1000) } }

    // --- Server und Sender
    fun startServer(s: Server, force: Boolean = false, then: (() -> Unit)? = null) {
        if (Core.data?.server !== s) { if (mode == Mode.LIVE) player.stop(); channel = null; playlist = emptyList(); Core.data = null; previous = null }
        Core.activate(s, force) { err ->
            if (err != null) { toast(err, 8000); if (Core.data == null && stack.isEmpty()) push(ServerScreen(this)) }
            else { sync(); then?.invoke() }
            draw()
        }
    }
    /** Nach dem (Neu-)Laden: Bouquet und Sender anhand der gespeicherten Schluessel wiederfinden. */
    fun sync() {
        val d = Core.data ?: return
        val last = Core.str("last.${d.server.id}").split("\u0001")
        if (channel == null) groupId = last.getOrNull(0)?.ifBlank { null } ?: Core.visibleGroups(d).firstOrNull()?.id ?: "*all"
        playlist = groupItems(groupId).ifEmpty { groupId = Core.visibleGroups(d).firstOrNull()?.id ?: "*all"; groupItems(groupId) }
        val key = channel?.key ?: last.getOrNull(1) ?: ""
        if (channel != null && key !in d.byKey) return
        val c = d.byKey[key] ?: playlist.firstOrNull() ?: return
        if (channel == null) { if (mode == Mode.LIVE) zap(c, groupId) else channel = c } else channel = c
    }
    fun groupItems(id: String): List<Channel> { val d = Core.data ?: return emptyList()
        return when (id) { "*fav" -> Core.favs(d); "*all" -> Core.allChannels(d); else -> Core.group(d, id)?.let { Core.groupChannels(d, it) } ?: emptyList() } }
    fun groupName(id: String) = when (id) { "*fav" -> "Favoriten"; "*all" -> "Alle Sender"; else -> Core.data?.let { Core.group(it, id)?.name } ?: "" }

    private val startLive = Runnable {
        val c = channel ?: return@Runnable; val s = Core.data?.server ?: return@Runnable
        other = null; sources = null; tried.clear(); gaveUp = false; stream(s, c)
    }
    private fun stream(s: Server, c: Channel) { waiting = 0
        if (s.xtream) { val x = Xtream(s); player.play(x.liveUrl(c), true, s.ua, 0, x.liveUrl(c, if (s.format == "ts") "m3u8" else "ts")) } else player.play(c.url, true, c.ua.ifBlank { s.ua }) }

    // --- Ausweichquelle: gleicher Sender in anderer Qualitaet oder von einem anderen Server
    var other: Similar.Source? = null; private var sources: List<Similar.Source>? = null; private val tried = HashSet<String>(); private var gaveUp = false; private var waiting = 0
    private fun withSources(f: (List<Similar.Source>) -> Unit) { val c = channel ?: return; val d = Core.data ?: return; sources?.let { f(it); return }
        Core.io.execute { val l = try { Similar.find(d, c) } catch (e: Throwable) { emptyList() }; Core.ui.post { if (channel === c && mode == Mode.LIVE) { sources = l; f(l) } } } }
    fun useSource(q: Similar.Source) { other = q; tried.add(q.server.id + q.ch.key); stream(q.server, q.ch); showBar(6000); toast("Ausweichquelle: ${q.ch.name}" + (if (q.server !== Core.data?.server) " (${q.server.name})" else ""), 4000) }
    fun stuck() {
        val m = Core.str("altsrc", "Automatisch"); if (mode != Mode.LIVE || m == "Aus" || gaveUp) return
        withSources { l -> val n = l.firstOrNull { it.server.id + it.ch.key !in tried }
            if (n == null) { gaveUp = true; if (l.isNotEmpty()) { toast("Auch die Ausweichquellen laufen nicht", 5000); val c = channel; val s = Core.data?.server; if (c != null && s != null) { other = null; stream(s, c) } } }
            else if (m == "Automatisch") useSource(n)
            else if (stack.isEmpty()) { gaveUp = true; push(Choice(this, "Der Sender hängt. Ausweichen?", l.map { label(it) } + "Weiter versuchen", 0) { i -> l.getOrNull(i)?.let { useSource(it) } }) } }
    }
    private fun label(q: Similar.Source) = q.ch.name + (if (q.server !== Core.data?.server) "  ·  ${q.server.name}" else "")
    fun pickSource() { if (mode != Mode.LIVE || channel == null) { toast("Nur beim Live-Fernsehen möglich"); return }
        withSources { l -> if (l.isEmpty()) toast("Für diesen Sender gibt es keine andere Quelle", 4500)
            else push(Choice(this, "Quelle für ${channel!!.name}", listOf("Original") + l.map { label(it) }, 1 + l.indexOfFirst { it === other }) { i -> if (i == 0) { startLive.run(); showBar() } else useSource(l[i - 1]) }) } }

    /** Gepruefte Sicherung nach Rueckfrage einspielen. */
    fun offerRestore(b: Core.BackupInfo) { val n = b.servers
        push(Choice(this, "Sicherung vom ${Skin.short(b.at)} ${Skin.clock(b.at)} einspielen?", listOf("Ja, alles hier ersetzen  (${n.size} Server: ${n.take(3).joinToString()})", "Nein"), 0) { if (it == 0) {
            player.stop(); mode = Mode.LIVE; channel = null; previous = null; playlist = emptyList(); MovieScreen.last = null; Core.restore(b); Skin.load(); applyRate(); closeAll()
            val s = Core.active; if (s == null) push(SetupScreen(this, true)) else { toast("Sicherung eingespielt", 4000); startServer(s, true) } } }) }
    fun zap(c: Channel, group: String, delay: Long = 0) {
        val d = Core.data ?: return
        channel?.let { if (it.key != c.key) previous = groupId to it }
        leaveVod(); mode = Mode.LIVE; archEvent = null
        channel = c; groupId = group; playlist = groupItems(group)
        Core.set("last.${d.server.id}", "$group\u0001${c.key}")
        stage.removeCallbacks(startLive); if (delay > 0) stage.postDelayed(startLive, delay) else startLive.run()
        showBar(); stage.removeCallbacks(fallback); stage.postDelayed(fallback, 1500)
    }
    private val fallback = Runnable { val s = Core.data?.server; val c = channel; if (s != null && c != null) Core.epg.fallback(s, c) }
    fun step(d: Int) { val c = channel ?: return; if (playlist.isEmpty()) return
        val i = playlist.indexOfFirst { it.key == c.key }; zap(playlist[Math.floorMod(i + d, playlist.size)], groupId, 350) }
    fun recall() { previous?.let { zap(it.second, it.first) } ?: toast("Noch kein vorheriger Sender") }
    fun backToLive() { leaveVod(); mode = Mode.LIVE; archEvent = null; if (channel != null) { startLive.run(); showBar() } else player.stop() }

    // --- Archiv
    fun playArchive(c: Channel, e: Event, from: Long = e.start) {
        val s = Core.data?.server ?: return
        if (c.archiveDays <= 0) { toast("Für diesen Sender gibt es kein Archiv"); return }
        leaveVod(); stage.removeCallbacks(startLive); mode = Mode.ARCHIVE; channel = c; archEvent = e
        val st = from - from % 60; archBase = st
        val sh = s.epgShift * 60L; val now = nowSec(); val end = minOf(e.end, now)
        if (s.xtream) player.play(Xtream(s).archiveUrl(c, st - sh, maxOf(1, ((end - st + 59) / 60).toInt())), false, s.ua)
        else player.play(M3u.archiveUrl(c, st - sh, end - sh, now), false, c.ua.ifBlank { s.ua })
        showBar()
    }
    val archPos get() = archBase + player.position / 1000

    // --- Filme und Serien
    fun playVod(l: List<Vod>, i: Int, from: Long) {
        leaveVod(); stage.removeCallbacks(startLive); mode = Mode.VOD; archEvent = null; vodList = l; vodIdx = i
        player.play(l[i].url, false, Core.data?.server?.ua ?: "", from); showBar()
    }
    private var lastSave = 0L
    private fun saveVod(force: Boolean = false) { val v = vod ?: return; val s = Core.data?.server ?: return
        if (player.duration <= 0 || (!force && System.currentTimeMillis() - lastSave < 10000)) return
        lastSave = System.currentTimeMillis(); Core.setResume(s, v, player.position, player.duration) }
    private fun leaveVod() { if (mode == Mode.VOD) saveVod(true) }
    private fun vodEnded() {
        if (mode == Mode.VOD) { saveVod(true); val n = vodList.getOrNull(vodIdx + 1)
            if (n != null && n.label.isNotEmpty() && vod!!.label.isNotEmpty()) playVod(vodList, vodIdx + 1, 0) else { mode = Mode.LIVE; if (stack.isEmpty()) push(MovieScreen.last ?: MovieScreen(this, false)) ; backToLive() } }
        else if (mode == Mode.ARCHIVE) { val e = archEvent; val c = channel; if (e != null && c != null && e.end < nowSec() - 120 && archPos >= e.end - 90) { toast("Sendung zu Ende – zurück zu Live"); backToLive() } else backToLive() }
    }
    private var pendingSeek = -1L; private var seekRep = 0; private var seekAt = 0L
    fun seekBy(sec: Int) {
        val t = System.currentTimeMillis(); seekRep = if (t - seekAt < 500) seekRep + 1 else 0; seekAt = t
        val st = sec * (if (seekRep > 20) 12 else if (seekRep > 8) 4 else 1) * 1000L; showBar()
        if (mode == Mode.ARCHIVE) { val e = archEvent ?: return
            val cur = if (pendingSeek >= 0) pendingSeek else archPos * 1000
            pendingSeek = (cur + st).coerceIn(e.start * 1000, minOf(e.end - 30, nowSec() - 90) * 1000)
        } else { if (!player.seekable) { toast("Spulen ist hier nicht möglich"); return }
            pendingSeek = ((if (pendingSeek >= 0) pendingSeek else player.position) + st).coerceIn(0, player.duration - 5000) }
        stage.removeCallbacks(doSeek); stage.postDelayed(doSeek, 600); draw()
    }
    private val doSeek = Runnable { val p = pendingSeek; pendingSeek = -1; if (p < 0) return@Runnable
        if (mode == Mode.ARCHIVE) { val rel = p - archBase * 1000
            if (player.seekable && rel in 0 until player.duration) player.seek(rel) else playArchive(channel!!, archEvent!!, p / 1000)
        } else player.seek(p); draw() }

    // --- Anzeige
    fun showBar(ms: Long = -1) { barUntil = System.currentTimeMillis() + if (ms >= 0) ms else Core.str("bartime", "5 s").substringBefore(" ").toLong() * 1000; draw() }
    val barVisible get() = System.currentTimeMillis() < barUntil || (mode != Mode.LIVE && !player.playing && player.url.isNotEmpty())
    fun toast(t: String, ms: Long = 3500) { toast = t; toastUntil = System.currentTimeMillis() + ms; stage.postDelayed({ draw() }, ms + 50); draw() }
    fun push(s: Screen) { stack.add(s); s.shown(); place(); draw() }
    fun pop() { if (stack.isNotEmpty()) stack.removeAt(stack.size - 1).hidden(); stack.lastOrNull()?.shown(); place(); draw() }
    fun closeAll() { while (stack.isNotEmpty()) stack.removeAt(stack.size - 1).hidden(); place(); draw() }
    fun draw() { stage.invalidate() }

    private val placed = intArrayOf(-1, 0, 0, 0)
    fun place() {
        val w = stage.width; val h = stage.height; if (w == 0) return
        val pig = stack.lastOrNull { it.full }?.pig; val f = w / 1280f
        val bx = if (pig != null) (pig.left * f).toInt() else 0; val by = if (pig != null) (pig.top * f).toInt() else 0
        val bw = if (pig != null) (pig.width() * f).toInt() else w; val bh = if (pig != null) (pig.height() * f).toInt() else h
        val v = player.size; var vw = bw; var vh = bh; val m = Core.str("aspect", "Original")
        if (v.width > 0 && v.height > 0 && (m != "Strecken")) {
            val ar = v.width * v.pixelWidthHeightRatio / v.height; val box = bw.toFloat() / bh
            val zoom = m == "Zoom" && pig == null
            if ((ar > box) != zoom) { vw = bw; vh = (bw / ar).toInt() } else { vh = bh; vw = (bh * ar).toInt() }
            if (kotlin.math.abs(vw - bw) < 4) vw = bw; if (kotlin.math.abs(vh - bh) < 4) vh = bh
        }
        val x = bx + (bw - vw) / 2; val y = by + (bh - vh) / 2
        if (placed[0] == x && placed[1] == y && placed[2] == vw && placed[3] == vh) return
        placed[0] = x; placed[1] = y; placed[2] = vw; placed[3] = vh
        surface.layoutParams = FrameLayout.LayoutParams(vw, vh, Gravity.TOP or Gravity.START).apply { leftMargin = x; topMargin = y }
        subs.visibility = if (pig != null) View.GONE else View.VISIBLE
    }
    fun applyRate() {
        if (android.os.Build.VERSION.SDK_INT < 23) return
        val want = Core.str("rate", "Automatisch").substringBefore(" ").toFloatOrNull()
        @Suppress("DEPRECATION") val d = windowManager.defaultDisplay ?: return; val cur = d.mode ?: return
        val id = if (want == null) 0 else d.supportedModes.filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }.minByOrNull { kotlin.math.abs(it.refreshRate - want) }?.takeIf { kotlin.math.abs(it.refreshRate - want) < 1.5f }?.modeId ?: 0
        if (want != null && id == 0) toast("Der Fernseher bietet diese Bildrate nicht an")
        window.attributes = window.attributes.apply { preferredDisplayModeId = id }
    }

    fun render(g: G) {
        val i = stack.indexOfLast { it.full }; val now = System.currentTimeMillis()
        if (i < 0) {
            if (channel == null && mode == Mode.LIVE) { g.window("", null); g.text("StreamView", 0f, 235f, 1280f, 70f, 54f, Skin.WHITE, G.A.C, true); g.text("by PepeSus", 0f, 295f, 1280f, 36f, 24f, Skin.accent, G.A.C); g.text(Core.status.ifBlank { "Kein Sender gewählt" }, 0f, 380f, 1280f, 50f, 24f, Skin.WHITE, G.A.C) }
            else if (barVisible && stack.isEmpty()) InfoBar.draw(this, g, pendingSeek)
            if (player.error.isNotEmpty()) note(g, player.error, 330f) else if (player.buffering && player.url.isNotEmpty() && !barVisible && stack.isEmpty()) { g.rect(1180f, 40f, 60f, 26f, 0x90000000.toInt()); val n = (now / 300 % 4).toInt(); g.text("•••".take(n), 1192f, 40f, 48f, 26f, 26f, Skin.accent); stage.postInvalidateDelayed(300) }
        }
        for (k in maxOf(0, i) until stack.size) stack[k].draw(g)
        if (digits.isNotEmpty()) { val c = playlist.getOrNull(digits.toInt() - 1); g.rect(840f, 60f, 400f, 92f, Skin.mix(Skin.bar, 235)); g.frame(840f, 60f, 400f, 92f, 2f, Skin.BORDER)
            g.text(digits, 840f, 66f, 400f, 46f, 38f, Skin.WHITE, G.A.C, true); g.text(c?.name ?: "–", 850f, 112f, 380f, 32f, 22f, Skin.accent, G.A.C) }
        if (now < toastUntil) note(g, toast, if (i < 0) 490f else 600f)
        if (Core.status.isNotEmpty() && !(channel == null && i < 0)) { val w = g.width(Core.status, 15f) + 20; val y = if (i >= 0) 54f else 14f; g.rect(1240 - w, y, w, 22f, 0xB0000000.toInt()); g.text(Core.status, 1250 - w, y, w, 22f, 15f, Skin.accent) }
    }
    private fun note(g: G, t: String, y: Float) { val w = minOf(1100f, g.width(t, 23f) + 60); g.rect(640 - w / 2, y, w, 54f, Skin.mix(Skin.bar, 240)); g.frame(640 - w / 2, y, w, 54f, 2f, Skin.accent); g.text(t, 640 - w / 2 + 20, y, w - 40, 54f, 23f, Skin.WHITE, G.A.C) }

    // --- Tasten
    private var downAt = 0L; private var longDone = false
    private fun map(c: Int): K? = when (c) {
        KeyEvent.KEYCODE_DPAD_UP -> K.UP; KeyEvent.KEYCODE_DPAD_DOWN -> K.DOWN; KeyEvent.KEYCODE_DPAD_LEFT -> K.LEFT; KeyEvent.KEYCODE_DPAD_RIGHT -> K.RIGHT
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A -> K.OK
        KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> K.BACK; KeyEvent.KEYCODE_MENU -> K.MENU
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_SPACE -> K.PLAY
        KeyEvent.KEYCODE_MEDIA_REWIND -> K.REW; KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> K.FF
        KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> K.CHUP; KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> K.CHDN
        KeyEvent.KEYCODE_INFO -> K.INFO; KeyEvent.KEYCODE_GUIDE -> K.GUIDE
        KeyEvent.KEYCODE_PROG_RED, KeyEvent.KEYCODE_F1 -> K.RED; KeyEvent.KEYCODE_PROG_GREEN, KeyEvent.KEYCODE_F2 -> K.GREEN; KeyEvent.KEYCODE_PROG_YELLOW, KeyEvent.KEYCODE_F3 -> K.YELLOW; KeyEvent.KEYCODE_PROG_BLUE, KeyEvent.KEYCODE_F4 -> K.BLUE
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> K.DIGIT
        else -> null
    }
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val k = map(e.keyCode) ?: return super.dispatchKeyEvent(e)
        val long = when (k) { K.OK -> K.OKLONG; K.BACK -> K.BACKLONG; else -> null }
        if (k == K.MENU && !Skin.menuKey) { Skin.menuKey = true; Core.set("menukey", true) }
        if (e.action == KeyEvent.ACTION_DOWN) {
            if (long == null) { if (k == K.DIGIT) { if (e.repeatCount == 0) digit(e.keyCode - KeyEvent.KEYCODE_0) } else handle(k, e.repeatCount > 0) }
            else if (e.repeatCount == 0) { downAt = e.eventTime; longDone = false; pressed = k }
            else if (!longDone && pressed == k && e.eventTime - downAt > 500) { longDone = true; handle(long, false) }
        } else if (e.action == KeyEvent.ACTION_UP && long != null) { if (!longDone && pressed == k) handle(k, false); pressed = null }
        return true
    }
    private var pressed: K? = null
    // --- Antwort auf Berechtigungen und fremde Dialoge
    private var answer: ((Int, android.content.Intent?) -> Unit)? = null
    fun ask(go: () -> Unit, done: (Int, android.content.Intent?) -> Unit) { answer = done; try { go() } catch (e: RuntimeException) { answer = null; throw e } }
    @Deprecated("Deprecated in Java") override fun onActivityResult(r: Int, code: Int, d: android.content.Intent?) { @Suppress("DEPRECATION") super.onActivityResult(r, code, d); if (r == 7) { val f = answer; answer = null; stage.post { f?.invoke(code, d); draw() } } }
    override fun onRequestPermissionsResult(r: Int, p: Array<out String>, g: IntArray) { super.onRequestPermissionsResult(r, p, g); if (r == 7) { val f = answer; answer = null; stage.post { f?.invoke(0, null); draw() } } }

    fun handle(k0: K, rep: Boolean) {
        val top = stack.lastOrNull()
        if (top != null) {
            val k = k0
            if (rep && k == K.PLAY && !top.repeatPlay) return
            if (rep && k in listOf(K.MENU, K.RED, K.GREEN, K.YELLOW, K.BLUE)) return
            if (!top.key(k, rep)) when (k) { K.BACK -> pop(); K.BACKLONG -> closeAll(); else -> {} }
            draw(); return
        }
        if (mode == Mode.LIVE) live(k0, rep) else playback(k0, rep)
        draw()
    }
    private fun live(k: K, rep: Boolean) {
        val c = channel
        when (k) {
            K.OK -> if (digits.isNotEmpty()) numberZap.run() else push(ChannelScreen(this))
            K.UP -> { push(ChannelScreen(this).also { it.move(-1) }) }; K.DOWN -> { push(ChannelScreen(this).also { it.move(1) }) }
            K.LEFT, K.CHDN -> step(-1); K.RIGHT, K.CHUP -> step(1)
            K.OKLONG, K.INFO -> if (barVisible && c != null) push(DetailScreen(this)) else showBar(12000)
            K.MENU -> if (!rep) push(MainMenu(this))
            K.PLAY -> if (!rep) { player.toggle(); showBar(if (player.playing) 2000 else 3600_000) }
            K.REW, K.RED -> if (!rep && c != null) push(EpgScreen(this, c))
            K.FF, K.GUIDE -> if (!rep) push(MultiEpg(this))
            K.GREEN -> tracks(); K.YELLOW -> if (c != null) push(EpgScreen(this, c)); K.BLUE -> openMovies(false)
            K.BACK -> if (digits.isNotEmpty()) digits = "" else if (barVisible) barUntil = 0 else push(Choice(this, "StreamView", listOf("Beenden", "Hauptmenü", "Weiter fernsehen"), 0) { if (it == 0) finish() else if (it == 1) push(MainMenu(this)) })
            K.BACKLONG -> recall()
            else -> {}
        }
    }
    private fun playback(k: K, rep: Boolean) {
        when (k) {
            K.OK, K.PLAY -> if (!rep) { player.toggle(); showBar() }
            K.LEFT -> seekBy(-10); K.RIGHT -> seekBy(30); K.REW -> seekBy(-60); K.FF -> seekBy(60)
            K.UP, K.DOWN, K.INFO -> showBar(8000); K.OKLONG -> push(DetailScreen(this))
            K.MENU, K.GREEN -> if (!rep) tracks()
            K.CHUP -> if (mode == Mode.VOD && vodIdx + 1 < vodList.size) playVod(vodList, vodIdx + 1, 0)
            K.CHDN -> if (mode == Mode.VOD && vodIdx > 0) playVod(vodList, vodIdx - 1, 0)
            K.BACK, K.BACKLONG -> if (player.playing && System.currentTimeMillis() < barUntil && k == K.BACK) barUntil = 0 else {
                val m = mode; backToLive(); if (m == Mode.VOD) { barUntil = 0; push(MovieScreen.last ?: MovieScreen(this, false)) } }
            else -> {}
        }
    }
    private val numberZap = Runnable { val n = digits.toIntOrNull() ?: 0; digits = ""; if (n == 0) recall() else playlist.getOrNull(n - 1)?.let { zap(it, groupId) } ?: toast("Sender $n gibt es in diesem Bouquet nicht"); draw() }
    private fun digit(n: Int) { if (stack.isNotEmpty() || mode != Mode.LIVE || digits.length >= 5) return; digits += n; stage.removeCallbacks(numberZap); stage.postDelayed(numberZap, 2000); draw() }

    fun openMovies(series: Boolean) { if (Core.data == null) toast("Kein Server aktiv") else push(MovieScreen(this, series)) }
    fun confirm(q: String, sel: Int = 0, yes: () -> Unit) = push(Choice(this, q, listOf("Ja", "Nein"), sel) { if (it == 0) yes() })
    fun tracks() {
        val au = player.tracks(C.TRACK_TYPE_AUDIO); val tx = player.tracks(C.TRACK_TYPE_TEXT)
        val rows = au.map { "Ton: ${it.name}" } + (if (tx.isNotEmpty()) listOf("Untertitel: aus") + tx.map { "Untertitel: ${it.name}" } else emptyList()) + listOf("Bildformat: ${Core.str("aspect", "Original")}")
        val on = au.indexOfFirst { it.on }
        push(Choice(this, "Ton, Untertitel und Bild", rows, maxOf(0, on)) { i -> when {
            i < au.size -> au[i].pick()
            i == rows.size - 1 -> { val o = listOf("Original", "Zoom", "Strecken"); Core.set("aspect", o[(o.indexOf(Core.str("aspect", "Original")) + 1) % 3]); place(); toast("Bildformat: " + Core.str("aspect")) }
            i == au.size -> player.subsOff()
            else -> tx[i - au.size - 1].pick() } })
    }
    @SuppressLint("SetTextI18n")
    fun input(title: String, value: String, secret: Boolean = false, uri: Boolean = false, done: (String) -> Unit) {
        val e = EditText(this); e.setText(value); e.setSelection(value.length); e.setSingleLine()
        e.inputType = InputType.TYPE_CLASS_TEXT or (if (secret) InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD else if (uri) InputType.TYPE_TEXT_VARIATION_URI else 0) or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        e.imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        val f = FrameLayout(this); f.setPadding(50, 20, 50, 0); f.addView(e)
        val d = AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert).setTitle(title).setView(f).setPositiveButton("OK") { _, _ -> done(e.text.toString().trim()); draw() }.setNegativeButton("Abbrechen", null).create()
        e.setOnEditorActionListener { _, a, _ -> if (a == EditorInfo.IME_ACTION_DONE) { done(e.text.toString().trim()); d.dismiss(); draw(); true } else false }
        d.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE); d.show(); e.requestFocus()
    }

    // --- Lebenszyklus
    private var resumePos = 0L
    override fun onStop() { super.onStop(); if (mode == Mode.VOD) { saveVod(true); resumePos = player.position }; if (mode == Mode.ARCHIVE) resumePos = archPos; stage.removeCallbacks(startLive); player.release(); stack.forEach { it.hidden() }; stopped = true }
    private var stopped = false
    override fun onStart() { super.onStart(); if (!stopped) return; stopped = false; stack.lastOrNull()?.shown(); stage.postDelayed({ if (!isFinishing && !stopped) { Core.autoRefresh(); Updater.check(this, true) } }, 8000)
        when (mode) { Mode.LIVE -> if (channel != null) startLive.run(); Mode.VOD -> vod?.let { player.play(it.url, false, Core.data?.server?.ua ?: "", resumePos) }; Mode.ARCHIVE -> if (archEvent != null) playArchive(channel!!, archEvent!!, resumePos) } }
    override fun onDestroy() { stage.removeCallbacks(tick); Core.onRedraw = {}; Core.onData = {}; MovieScreen.last = null; player.release(); super.onDestroy() }
}

@SuppressLint("ViewConstructor")
class Stage(private val a: MainActivity) : View(a) {
    private val g = G()
    override fun onDraw(c: Canvas) { val f = width / 1280f; c.save(); c.scale(f, f); g.c = c; a.render(g); c.restore() }
}
