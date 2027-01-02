package de.pepesus.streamview

import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import java.text.SimpleDateFormat
import java.util.*

/** Farben und Zeichenhilfen. Alle Masse in 1280x720 wie bei den Enigma2-Skins. */
object Skin {
    /** Fire TV hat immer eine Menue-Taste; bei anderen Geraeten gilt sie als vorhanden, sobald sie einmal gedrueckt wurde. */
    var menuKey = true
    val menuName get() = if (menuKey) "☰" else "OK lang"
    const val WHITE = Color.WHITE
    const val KEYRED = 0xFFE02020.toInt(); const val KEYGREEN = 0xFF20C020.toInt(); const val KEYYELLOW = 0xFFE8D800.toInt(); const val KEYBLUE = 0xFF2070F0.toInt()
    const val GREY = 0xFFA0A0A0.toInt(); const val PRIME = 0xFF70AD11.toInt(); const val BORDER = 0xFF3F3F3F.toInt()
    val accents = linkedMapOf("Orange" to 0xFFF5871F.toInt(), "Orange kräftig" to 0xFFFF6A14.toInt(), "Gold (Kraven-Standard)" to 0xFFF0A30A.toInt(), "Gelb" to 0xFFFFE040.toInt(), "Hellblau" to 0xFF6AB7FF.toInt(), "Grün" to 0xFF8BD450.toInt(), "Weiß" to 0xFFE0E0E0.toInt(), "Rosa" to 0xFFF472D0.toInt())
    val selections = linkedMapOf("Blau (Kraven)" to 0xFF0050EF.toInt(), "Rot" to 0xFFA20025.toInt(), "Grün" to 0xFF1F7A1F.toInt(), "Violett" to 0xFF6A00FF.toInt(), "Petrol" to 0xFF007A87.toInt(), "Braun" to 0xFF7A4B1A.toInt(), "Grau" to 0xFF505050.toInt())
    val bars = linkedMapOf("Schwarz" to 0xFF000000.toInt(), "Dunkelblau (Kraven)" to 0xFF00004B.toInt(), "Dunkelrot" to 0xFF3C0000.toInt(), "Dunkelgrün" to 0xFF002A00.toInt(), "Violett" to 0xFF26003C.toInt(), "Grau" to 0xFF242424.toInt())
    val progs = linkedMapOf("Orange-Rot (Kraven)" to 0xFFC3461B.toInt(), "Bunt" to 0, "Grün" to 0xFF70AD11.toInt(), "Blau" to 0xFF1BA1E2.toInt(), "Grau" to 0xFF999999.toInt())
    var prog = 0
    val transs = linkedMapOf("Deckend" to 255, "Leicht" to 225, "Mittel (Kraven)" to 205, "Stark" to 160)
    var accent = 0; var sel = 0; var bar = 0; var alpha = 205; var fade = false
    lateinit var regular: Typeface; lateinit var bold: Typeface

    fun load() { menuKey = android.os.Build.MANUFACTURER.equals("Amazon", true) || Core.on("menukey", false);
        accent = accents[Core.str("accent")] ?: accents.values.first(); sel = selections[Core.str("sel")] ?: selections.values.first()
        bar = bars[Core.str("bar")] ?: bars.values.first(); alpha = transs[Core.str("trans")] ?: 205
        prog = progs[Core.str("prog")] ?: progs.values.first()
        fade = Core.on("fade", false)
        regular = Typeface.createFromAsset(Core.ctx.assets, "regular.ttf"); bold = Typeface.createFromAsset(Core.ctx.assets, "bold.ttf")
    }
    fun mix(c: Int, a: Int) = (c and 0xFFFFFF) or (a shl 24)
    private val hm = SimpleDateFormat("HH:mm", Locale.GERMANY); private val hms = SimpleDateFormat("ss", Locale.GERMANY)
    private val dl = SimpleDateFormat("EEEE", Locale.GERMANY); private val dd = SimpleDateFormat("d. MMMM", Locale.GERMANY); private val ds = SimpleDateFormat("EE dd.MM.", Locale.GERMANY)
    fun clock(t: Long): String = hm.format(Date(t * 1000)); fun secs(t: Long): String = hms.format(Date(t * 1000))
    fun weekday(t: Long): String = dl.format(Date(t * 1000)); fun day(t: Long): String = dd.format(Date(t * 1000)); fun short(t: Long): String = ds.format(Date(t * 1000))
    fun dur(ms: Long): String { val s = maxOf(0, ms / 1000); return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60) }
}

class G {
    lateinit var c: Canvas
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG); private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val layouts = LruCache<String, StaticLayout>(12); private val r = RectF()
    enum class A { L, C, R }

    fun width(s: String, size: Float, bold: Boolean = false): Float { tp.typeface = if (bold) Skin.bold else Skin.regular; tp.textSize = size; return tp.measureText(s) }

    /** Einzeilig, senkrecht mittig im Kasten, bei Bedarf mit Auslassungspunkten. Gibt die Breite zurueck. */
    fun text(s: String, x: Float, y: Float, w: Float, h: Float, size: Float, color: Int, a: A = A.L, bold: Boolean = false): Float {
        if (w <= 0 || s.isEmpty()) return 0f
        tp.typeface = if (bold) Skin.bold else Skin.regular; tp.textSize = size; tp.color = color
        var t = if (s.length > 300) s.substring(0, 300) else s
        if (t.indexOf('\n') >= 0) t = t.replace('\n', ' ')
        var m = tp.measureText(t)
        if (m > w) { val n = tp.breakText(t, true, w - tp.measureText("…"), null); if (n <= 0) return 0f; t = t.substring(0, n).trimEnd() + "…"; m = tp.measureText(t) }
        val fm = tp.fontMetrics; val by = y + h / 2 - (fm.ascent + fm.descent) / 2
        c.drawText(t, when (a) { A.L -> x; A.C -> x + (w - m) / 2; A.R -> x + w - m }, by, tp); return m
    }

    /** Mehrzeiliger Text, auf die Kastenhoehe gekuerzt. Gibt die Hoehe zurueck. */
    fun para(s: String, x: Float, y: Float, w: Float, h: Float, size: Float, color: Int, center: Boolean = false, scroll: Float = 0f): Float {
        if (s.isEmpty()) return 0f
        val k = "$w|$size|$center|$s"
        var l = layouts.get(k)
        if (l == null) {
            val q = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG); q.typeface = Skin.regular; q.textSize = size
            @Suppress("DEPRECATION")
            l = StaticLayout(s, q, w.toInt(), if (center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL, 1.05f, 0f, false); layouts.put(k, l)
        }
        l.paint.color = color
        var ch = 0; for (i in 0 until l.lineCount) if (l.getLineBottom(i) - scroll <= h) ch = l.getLineBottom(i)
        c.save(); c.clipRect(x - 2, y, x + w + 2, y + minOf(h, ch - scroll)); c.translate(x, y - scroll); l.draw(c); c.restore(); return l.height.toFloat()
    }

    fun rect(x: Float, y: Float, w: Float, h: Float, color: Int) { p.shader = null; p.style = Paint.Style.FILL; p.color = color; c.drawRect(x, y, x + w, y + h, p) }
    fun frame(x: Float, y: Float, w: Float, h: Float, t: Float, color: Int) { rect(x, y, w, t, color); rect(x, y + h - t, w, t, color); rect(x, y, t, h, color); rect(x + w - t, y, t, h, color) }
    fun vgrad(x: Float, y: Float, w: Float, h: Float, a: Int, b: Int) { p.style = Paint.Style.FILL; p.color = -1; p.shader = LinearGradient(0f, y, 0f, y + h, a, b, Shader.TileMode.CLAMP); c.drawRect(x, y, x + w, y + h, p); p.shader = null }
    fun hgrad(x: Float, y: Float, w: Float, h: Float, a: Int, b: Int) { p.style = Paint.Style.FILL; p.color = -1; p.shader = LinearGradient(x, 0f, x + w, 0f, a, b, Shader.TileMode.CLAMP); c.drawRect(x, y, x + w, y + h, p); p.shader = null }

    /** Kraven-Fortschritt: duenne Linie, darauf Verlauf gruen-gelb-rot. */
    fun progress(x: Float, y: Float, w: Float, f: Float, h: Float = 5f, line: Int = Skin.WHITE) {
        rect(x, y + h / 2 - .5f, w, 1f, line); if (f <= 0) return; if (Skin.prog != 0) { rect(x, y, w * f.coerceAtMost(1f), h, Skin.prog); return }
        p.style = Paint.Style.FILL; p.color = -1
        p.shader = LinearGradient(x, 0f, x + w, 0f, intArrayOf(0xFF20B020.toInt(), 0xFFE8D820.toInt(), 0xFFE01818.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRect(x, y, x + w * f, y + h, p); p.shader = null
    }
    /** Gefuellter Balken in den Kraven-Farben, der Verlauf gilt fuer die volle Breite. */
    fun progressFill(x: Float, y: Float, w: Float, h: Float, f: Float) { if (f <= 0) return; if (Skin.prog != 0) { rect(x, y, w * f, h, Skin.prog); return }; p.style = Paint.Style.FILL; p.color = -1
        p.shader = LinearGradient(x, 0f, x + w, 0f, intArrayOf(0xFF20B020.toInt(), 0xFFE8D820.toInt(), 0xFFE01818.toInt()), null, Shader.TileMode.CLAMP); c.drawRect(x, y, x + w * f, y + h, p); p.shader = null }
    fun image(b: Bitmap, x: Float, y: Float, w: Float, h: Float) {
        val s = minOf(w / b.width, h / b.height); val dw = b.width * s; val dh = b.height * s
        r.set(x + (w - dw) / 2, y + (h - dh) / 2, x + (w + dw) / 2, y + (h + dh) / 2); p.shader = null; p.color = -1; c.drawBitmap(b, null, r, p)
    }
    fun check(x: Float, y: Float, on: Boolean) { frame(x, y, 19f, 19f, 1.5f, if (on) Skin.WHITE else 0xFF909090.toInt()); if (!on) return
        p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = Skin.KEYGREEN; val q = Path(); q.moveTo(x + 4, y + 10); q.lineTo(x + 8, y + 14); q.lineTo(x + 15, y + 5); c.drawPath(q, p); p.style = Paint.Style.FILL }
    fun box(s: String, x: Float, y: Float, color: Int = 0xFFC8C8C8.toInt()): Float { val w = width(s, 14f) + 12; frame(x, y, w, 20f, 1f, color); text(s, x + 6, y, w, 20f, 14f, color); return w + 6 }

    // --- Tastensymbole der Fire-Fernbedienung
    fun glyph(i: Int, x: Float, y: Float, color: Int) {
        p.shader = null; p.style = Paint.Style.FILL; p.color = color
        fun tri(ax: Float, bx: Float) { val q = Path(); q.moveTo(ax, y); q.lineTo(ax, y + 12); q.lineTo(bx, y + 6); q.close(); c.drawPath(q, p) }
        when (i) {
            0 -> { tri(x + 8, x); tri(x + 16, x + 8) }
            1 -> { tri(x, x + 9); rect(x + 11, y, 2.5f, 12f, color); rect(x + 15.5f, y, 2.5f, 12f, color) }
            2 -> { tri(x, x + 8); tri(x + 8, x + 16) }
            3 -> { for (k in 0..2) rect(x, y + k * 5, 16f, 2.4f, color) }
        }
    }
    /** Tastenhinweise unten. Tasten: < > = Pfeile, R P F M = Zurueckspulen, Pause, Vorspulen, Menue, sonst Text. */
    fun hints(vararg l0: Pair<String, String>) {
        // Fernbedienung ohne Menue-Taste: statt des Symbols "OK lang" anzeigen
        val l = if (Skin.menuKey) l0.toList() else l0.map { if (it.first == "M") "OK lang" to it.second else it }
        var x = 42f; val col = 0xFFD8D8D8.toInt()
        for ((k, s) in l) { if (s.isEmpty()) continue
            val gi = "RPFM".indexOf(k); val w = if (k == "<" || k == ">") 26f else if (gi >= 0 && k.length == 1) 32f else width(k, 15f) + 14
            frame(x, 676f, w, 23f, 1f, 0xFF808080.toInt())
            if (k == "<" || k == ">") { p.shader = null; p.style = Paint.Style.FILL; p.color = col; val q = Path(); val a = x + (if (k == "<") 17f else 9f); val b = x + (if (k == "<") 8f else 18f); q.moveTo(a, 681f); q.lineTo(a, 694f); q.lineTo(b, 687.5f); q.close(); c.drawPath(q, p) }
            else if (gi >= 0 && k.length == 1) glyph(gi, x + 7, 681.5f, col) else text(k, x + 7, 676f, w, 23f, 15f, col)
            if (s.isBlank()) { x += w + 5; continue }; x += w + 8; x += text(s, x, 672f, 300f, 31f, 18f, Skin.WHITE) + 26 }
    }
    /** Hintergrund mit ausgespartem Mini-TV plus Kopfzeile. */
    fun window(title: String, pig: RectF?) {
        val bg = Skin.mix(0xFF000000.toInt(), if (pig != null) 255 else Skin.alpha)
        if (pig == null) rect(0f, 0f, 1280f, 720f, bg) else {
            rect(0f, 0f, 1280f, pig.top, bg); rect(0f, pig.bottom, 1280f, 720 - pig.bottom, bg); rect(0f, pig.top, pig.left, pig.height(), bg); rect(pig.right, pig.top, 1280 - pig.right, pig.height(), bg)
            frame(pig.left - 3, pig.top - 3, pig.width() + 6, pig.height() + 6, 3f, Skin.BORDER)
        }
        if (Skin.fade) { vgrad(0f, 0f, 1280f, 95f, Skin.bar, Skin.mix(Skin.bar, 0)); vgrad(0f, 600f, 1280f, 120f, Skin.mix(Skin.bar, 0), Skin.bar) }
        text(title, 42f, 12f, 1000f, 46f, 32f, Skin.accent, A.L, true); text(Skin.clock(nowSec()), 1138f, 20f, 100f, 30f, 25f, Skin.WHITE, A.R)
    }
    fun selection(x: Float, y: Float, w: Float, h: Float) { rect(x, y, w, h, Skin.sel); frame(x, y, w, h, 1f, 0xB0FFFFFF.toInt()) }
}

/** Listenfeld mit seitenweisem Blaettern wie bei Enigma2. */
class ListBox(var x: Float, val y: Float, var w: Float, val rowH: Float, val rows: Int) {
    var sel = 0; var size = 0
    fun clamp() { sel = if (size == 0) 0 else sel.coerceIn(0, size - 1) }
    val top get() = if (size == 0) 0 else sel / rows * rows
    fun move(d: Int, repeat: Boolean = false) { if (size == 0) return; val n = sel + d
        sel = if (n < 0) (if (repeat) 0 else size - 1) else if (n >= size) (if (repeat) size - 1 else 0) else n }
    fun page(d: Int) { if (size == 0) return; sel = (sel + d * rows).coerceIn(0, size - 1) }
    inline fun draw(g: G, row: (Int, Float, Boolean) -> Unit) {
        clamp(); val t = top
        for (k in 0 until rows) { val i = t + k; if (i >= size) break; val yy = y + k * rowH; val s = i == sel; if (s) g.selection(x, yy, w, rowH); row(i, yy, s) }
        if (size > rows) { val h = rows * rowH; val pages = (size + rows - 1) / rows; val bh = maxOf(24f, h / pages); val by = y + (h - bh) * (t / rows) / maxOf(1, pages - 1)
            g.frame(x + w + 4, y, 8f, h, 1f, 0xFFC8C8C8.toInt()); g.rect(x + w + 4, by, 8f, bh, 0xFFC8C8C8.toInt()) }
    }
}
