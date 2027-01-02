package de.pepesus.streamview

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import java.io.*
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.GZIPInputStream

/** M3U-Listen, die auf dem Geraet liegen: file:// = Speicherort, content:// = Datei-Dialog des Systems, upload: = per Handy hochgeladen. */
object Local {
    fun isLocal(url: String) = url.startsWith("file://") || url.startsWith("content://") || url.startsWith("upload:")
    fun uploadFile(id: String) = File(Core.ctx.filesDir, "m3u-${id.filter { it.isLetterOrDigit() || it == '-' }}.m3u")
    private fun file(s: Server): File? = when { s.url.startsWith("upload:") -> uploadFile(s.id); s.url.startsWith("file://") -> File(s.url.removePrefix("file://")); else -> null }

    /** Aendert sich dieser Wert, wird die Datei neu eingelesen. Leer = gerade nicht feststellbar. */
    fun stamp(s: Server): String = try { val f = file(s)
        if (f != null) { if (f.isFile && f.canRead()) "${f.lastModified()}-${f.length()}" else "" }
        else Core.ctx.contentResolver.query(Uri.parse(s.url), arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED, DocumentsContract.Document.COLUMN_SIZE), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) "${it.getLong(0)}-${it.getLong(1)}" else "" } ?: ""
    } catch (e: Exception) { "" }
    fun changed(s: Server): Boolean { if (!isLocal(s.url)) return false; val n = stamp(s); return n.isNotEmpty() && n != Core.str("fsig.${s.id}") }

    fun open(s: Server): InputStream {
        val f = file(s)
        if (f != null && !f.exists()) throw NetException(if (s.url.startsWith("upload:")) "Die hochgeladene Liste fehlt auf diesem Gerät. Bitte noch einmal per Handy hochladen." else if (!granted(Core.ctx)) "StreamView darf nicht auf die Datei zugreifen. Bitte die Datei neu auswählen." else "Die Datei ${f.name} wurde nicht gefunden. Ist der USB-Stick angesteckt?")
        val b = try { (if (f != null) FileInputStream(f) else Core.ctx.contentResolver.openInputStream(Uri.parse(s.url)) ?: throw IOException()).use { read(it) } } catch (e: NetException) { throw e } catch (e: Exception) { throw NetException("Die Datei lässt sich nicht lesen. Bitte neu auswählen.") }
        return ByteArrayInputStream(decode(b).toByteArray())
    }
    const val MAX = 80_000_000
    private fun read(i: InputStream): ByteArray { val o = ByteArrayOutputStream(); val b = ByteArray(65536); while (true) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); if (o.size() > MAX) throw NetException("Die Datei ist zu groß.") }; return o.toByteArray() }
    /** Von Hand bearbeitete Listen sind nicht immer UTF-8: erst streng versuchen, sonst Windows-Zeichensatz. */
    fun decode(b0: ByteArray): String {
        val b = if (b0.size > 2 && b0[0] == 0x1f.toByte() && b0[1] == 0x8b.toByte()) GZIPInputStream(ByteArrayInputStream(b0)).use { read(it) } else b0
        if (b.size > 1 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte()) return String(b, 2, b.size - 2, Charsets.UTF_16LE)
        if (b.size > 1 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte()) return String(b, 2, b.size - 2, Charsets.UTF_16BE)
        return try { Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString() } catch (e: CharacterCodingException) { String(b, Charset.forName("windows-1252")) }
    }

    // --- Zugriff auf den Speicher
    /** Seit Android 11 sieht eine App mit der normalen Freigabe nur Mediendateien. M3U-Listen zaehlen als Wiedergabelisten dazu. */
    private val perm = if (Build.VERSION.SDK_INT >= 33) "android.permission.READ_MEDIA_AUDIO" else Manifest.permission.READ_EXTERNAL_STORAGE
    private fun all() = Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()
    fun granted(c: android.content.Context) = Build.VERSION.SDK_INT < 23 || (Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()) || c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED

    /** Liste aussuchen; done bekommt Adresse und Vorschlag fuer den Namen. */
    fun choose(a: MainActivity, done: (String, String) -> Unit) {
        fun browse() { a.push(FileScreen(a, if (all()) null else { { more(a, { browse2(a, done) }, done) } }) { f -> done("file://" + f.path, f.name.substringBeforeLast(".")) }) }
        if (granted(a)) { browse(); return }
        if (Build.VERSION.SDK_INT >= 23) a.ask({ a.requestPermissions(arrayOf(perm), 7) }) { _, _ -> if (granted(a)) browse() else a.toast("Ohne Freigabe geht es per Handy: QR-Code unter „Server hinzufügen“ scannen", 8000) }
    }
    private fun browse2(a: MainActivity, done: (String, String) -> Unit) = choose(a, done)
    /** Zeigt das Geraet eine Datei nicht an: voller Zugriff, Datei-Dialog oder Handy. */
    private fun more(a: MainActivity, again: () -> Unit, done: (String, String) -> Unit) = a.push(Choice(a, "Meine Datei fehlt hier", listOf("Zugriff auf alle Dateien erlauben", "Datei-Dialog des Geräts verwenden", "Per Handy hochladen", "Zurück"), 0) { i -> when (i) {
        0 -> { val p = Uri.parse("package:" + a.packageName); val l = listOf(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, p), Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            if (l.none { x -> start(a, x) { _, _ -> if (all()) { a.pop(); again() } } }) a.toast("Dieses Gerät bietet diese Einstellung nicht an. Bitte per Handy hochladen.", 8000) }
        1 -> if (!start(a, Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")) { code, d -> val u = d?.data
                if (code == Activity.RESULT_OK && u != null) { try { a.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: Exception) { }; a.pop(); done(u.toString(), nameOf(a, u)) } })
            a.toast("Dieses Gerät hat keinen Datei-Dialog. Bitte per Handy hochladen.", 8000)
        2 -> { a.closeAll(); a.push(SetupScreen(a, Core.servers.isEmpty())); a.toast("QR-Code scannen, dann „M3U-Datei hochladen“", 8000) }
        else -> {} } })
    private fun start(a: MainActivity, i: Intent, done: (Int, Intent?) -> Unit): Boolean = try { a.ask({ @Suppress("DEPRECATION") a.startActivityForResult(i, 7) }, done); true } catch (e: ActivityNotFoundException) { false } catch (e: SecurityException) { false }
    private fun nameOf(a: MainActivity, u: Uri): String = try { a.contentResolver.query(u, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } } catch (e: Exception) { null }?.substringBeforeLast(".") ?: "Meine Liste"

    /** Interner Speicher, USB-Sticks und SD-Karten. */
    fun roots(c: android.content.Context): List<Pair<String, File>> { val l = LinkedHashMap<String, Pair<String, File>>()
        fun add(n: String, f: File?) { if (f != null && f.isDirectory && f.canRead()) { val k = try { f.canonicalPath } catch (e: IOException) { f.path }; if (k !in l) l[k] = n to f } }
        @Suppress("DEPRECATION") add("Interner Speicher", Environment.getExternalStorageDirectory())
        c.getExternalFilesDirs(null).filterNotNull().forEach { d -> val i = d.path.indexOf("/Android/"); if (i > 0) add("USB oder SD-Karte (${File(d.path.substring(0, i)).name})", File(d.path.substring(0, i))) }
        File("/storage").listFiles()?.filter { it.name != "self" && it.name != "emulated" }?.forEach { add("USB oder SD-Karte (${it.name})", it) }
        return l.values.toList() }
    fun isList(f: File) = f.isFile && Regex("\\.(m3u8?|m3u8?\\.gz|m3u8?\\.txt|txt)$", RegexOption.IGNORE_CASE).containsMatchIn(f.name)
    /** Sucht Listen in den ersten Ebenen, damit man sich selten durch Ordner klicken muss. */
    fun find(r: List<File>): List<File> { val out = ArrayList<File>(); val q = ArrayDeque(r.map { it to 0 }); var n = 0
        while (q.isNotEmpty() && n++ < 3000 && out.size < 50) { val (d, k) = q.removeFirst(); d.listFiles()?.forEach { f -> if (f.isDirectory) { if (k < 4 && !f.name.startsWith(".") && f.name != "Android") q.addLast(f to k + 1) } else if (isList(f) && !f.name.endsWith(".txt", true)) out.add(f) } }
        return out.sortedByDescending { it.lastModified() } }
}

class FileScreen(a: MainActivity, private val missing: (() -> Unit)?, private val pick: (File) -> Unit) : Screen(a) {
    private class E(val name: String, val info: String, val f: File?, val dir: Boolean)
    private val list = ListBox(36f, 77f, 1190f, 35f, 16); private var rows: List<E> = emptyList(); private var dir: File? = null; private val way = ArrayList<Pair<File?, Int>>()
    private val roots = Local.roots(a); private var found: List<File>? = null
    init { top(); Core.io.execute { val r = try { Local.find(roots.map { it.second }) } catch (e: Exception) { emptyList() }; Core.ui.post { found = r; if (dir == null) { val s = list.sel; top(); list.sel = if (s == 0) 0 else s + r.size; list.clamp() }; a.draw() } } }
    private fun day(f: File) = java.text.SimpleDateFormat("dd.MM.yyyy  HH:mm", java.util.Locale.GERMANY).format(java.util.Date(f.lastModified()))
    private fun short(f: File) = roots.firstOrNull { f.path.startsWith(it.second.path + "/") }?.let { it.first + f.parent!!.removePrefix(it.second.path) } ?: f.parent ?: ""
    private fun top() { dir = null; rows = (found ?: emptyList()).map { E(it.name, short(it) + "   " + day(it), it, false) } + roots.map { E(it.first, "Ordner öffnen", it.second, true) } + (if (missing != null) listOf(E("Meine Datei fehlt hier …", "", null, false)) else emptyList()); list.size = rows.size; list.sel = 0 }
    private fun open(d: File) { way.add(dir to list.sel); show(d) }
    private fun show(d: File) { dir = d; val l = d.listFiles()?.toList() ?: emptyList()
        rows = l.filter { it.isDirectory && !it.name.startsWith(".") }.sortedBy { it.name.lowercase() }.map { E(it.name, "Ordner", it, true) } + l.filter { Local.isList(it) }.sortedBy { it.name.lowercase() }.map { E(it.name, "${(it.length() + 1023) / 1024} KB   " + day(it), it, false) }; list.size = rows.size; list.sel = 0 }
    private fun back(): Boolean { val (d, s) = way.removeLastOrNull() ?: return false; if (d == null) top() else show(d); list.sel = s; list.clamp(); return true }
    override fun draw(g: G) { val d = dir; g.window(if (d == null) "M3U-Datei auswählen" else roots.firstOrNull { d.path == it.second.path || d.path.startsWith(it.second.path + "/") }?.let { it.first + d.path.removePrefix(it.second.path) } ?: d.path, null)
        list.draw(g) { i, y, sel -> val r = rows[i]; val w = g.text(r.info, 620f, y, 596f, 35f, 18f, if (sel) Skin.WHITE else Skin.GREY, G.A.R); g.text(r.name, 50f, y, 1150 - w, 35f, 23f, if (r.dir && !sel) Skin.accent else Skin.WHITE) }
        if (rows.isEmpty()) g.text(if (d == null) "Kein Speicher gefunden" else "Hier liegen keine M3U-Dateien", 36f, 300f, 1190f, 40f, 24f, Skin.GREY, G.A.C)
        if (d == null && found == null) g.text("Listen werden gesucht …", 740f, 672f, 498f, 31f, 18f, Skin.GREY, G.A.R) else if (d == null && found!!.isEmpty()) g.text("Keine Liste automatisch gefunden, bitte Ordner öffnen", 640f, 672f, 598f, 31f, 18f, Skin.GREY, G.A.R)
        g.hints("OK" to if (rows.getOrNull(list.sel)?.let { !it.dir && it.f != null } == true) "Diese Liste verwenden" else "Öffnen", "Zurück" to if (d == null) "Abbrechen" else "Ordner zurück") }
    override fun key(k: K, rep: Boolean): Boolean { when (k) { K.UP -> list.move(-1, rep); K.DOWN -> list.move(1, rep); K.REW, K.CHUP -> list.page(-1); K.FF, K.CHDN -> list.page(1)
        K.OK, K.RIGHT -> rows.getOrNull(list.sel)?.let { r -> if (r.f == null) { if (k == K.OK) missing?.invoke() } else if (r.dir) open(r.f) else if (k == K.OK) { a.pop(); pick(r.f) } }
        K.LEFT -> if (!rep) back(); K.BACK -> return back(); else -> return false }; return true }
}
