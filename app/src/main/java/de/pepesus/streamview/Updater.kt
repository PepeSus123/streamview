package de.pepesus.streamview

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Sucht neue Versionen auf GitHub, laedt die APK und uebergibt sie an die Android-Installation. */
object Updater {
    class Release(val version: String, val url: String, val notes: String, val size: Long)
    var api = BuildConfig.UPDATE_URL
    private var busy = false

    /** true, wenn a neuer ist als b ("0.10.0" > "0.9.1"). */
    fun newer(a: String, b: String): Boolean { fun p(s: String) = s.trim().trimStart('v', 'V').split('.', '-').map { x -> x.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
        val x = p(a); val y = p(b); for (i in 0 until maxOf(x.size, y.size)) { val d = (x.getOrNull(i) ?: 0) - (y.getOrNull(i) ?: 0); if (d != 0) return d > 0 }; return false }

    fun fetch(): Release? {
        val o = JSONObject(Net.text(api)); val v = o.optString("tag_name").ifBlank { return null }; val l = o.optJSONArray("assets") ?: return null
        val f = (0 until l.length()).map { l.getJSONObject(it) }.filter { it.optString("name").endsWith(".apk", true) }.let { q -> q.firstOrNull { it.optString("name") == "StreamView.apk" } ?: q.firstOrNull() }
        // url bleibt leer, wenn im Release die Datei fehlt
        return Release(v.trimStart('v', 'V'), f?.getString("browser_download_url") ?: "", o.optString("body").trim(), f?.optLong("size") ?: 0)
    }

    /** quiet = Pruefung beim Start: hoechstens einmal am Tag und nur melden, wenn es etwas Neues gibt. */
    fun check(a: MainActivity, quiet: Boolean) {
        if (quiet && (!Core.on("autoupdate", true) || nowSec() - (Core.str("updcheck", "0").toLongOrNull() ?: 0) < 20 * 3600)) return
        if (busy) return; busy = true; if (!quiet) a.toast("Suche nach Updates …")
        Core.io.execute {
            var err = ""; val r = try { fetch() } catch (e: Throwable) { err = if (e is NetException && e.message!!.contains("404")) "Auf GitHub gibt es noch keine Version." else Net.msg(e); null }
            Core.ui.post { busy = false; if (a.isFinishing) return@post
                val new = r != null && newer(r.version, BuildConfig.VERSION_NAME); val later = new && quiet && (r!!.url.isEmpty() || (r.version != Core.str("updskip") && a.stack.isNotEmpty()))
                // Konnte die Meldung gerade nicht gezeigt werden, beim naechsten Mal wieder nachsehen
                if (err.isEmpty() && !later) Core.set("updcheck", "${nowSec()}")
                if (later) return@post
                if (new && r!!.url.isEmpty()) a.toast("Version ${r.version} gibt es, die Datei fehlt aber noch. Bitte später versuchen.", 7000)
                else if (new) { if (!quiet || r!!.version != Core.str("updskip")) offer(a, r!!, quiet) }
                else if (!quiet) a.toast(err.ifEmpty { "Du hast die neueste Version (${BuildConfig.VERSION_NAME})" }, 5000) } }
    }
    private fun offer(a: MainActivity, r: Release, quiet: Boolean) = a.push(UpdateScreen(a, r, quiet))

    fun install(a: MainActivity, r: Release, state: (String) -> Unit) {
        if (Build.VERSION.SDK_INT >= 26 && !a.packageManager.canRequestPackageInstalls()) {
            state("StreamView braucht einmalig die Erlaubnis, Apps zu installieren. Danach hier noch einmal OK drücken.")
            try { a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.packageName))) }
            catch (e: ActivityNotFoundException) { state("Bitte einschalten: Einstellungen → Mein Fire TV → Entwickleroptionen → Unbekannte Apps installieren → StreamView. Danach hier noch einmal OK drücken.") }
            return }
        if (busy) return; busy = true; state("Wird geladen …")
        Core.io.execute {
            val f = File(File(a.externalCacheDir ?: a.cacheDir, "update").apply { mkdirs() }, "StreamView.apk")
            val err = try {
                var n = 0L; var shown = -1
                Net.open(r.url).use { i -> f.outputStream().use { o -> val b = ByteArray(65536); while (true) { val k = i.read(b); if (k < 0) break; o.write(b, 0, k); n += k
                    if (r.size > 0) { val p = (n * 100 / r.size).toInt(); if (p != shown) { shown = p; Core.ui.post { state("Wird geladen … $p %") } } } } } }
                if (r.size > 0 && n != r.size) throw IOException()
                val p = a.packageManager.getPackageArchiveInfo(f.path, 0) ?: throw NetException("Die Datei ist beschädigt.")
                if (p.packageName != a.packageName) throw NetException("Die Datei ist keine StreamView-Version.")
                @Suppress("DEPRECATION") if (p.versionCode <= BuildConfig.VERSION_CODE) throw NetException("Die Datei auf GitHub ist nicht neuer als deine Version.")
                null } catch (e: Throwable) { Net.msg(e) }
            Core.ui.post { busy = false; if (err != null) { state(err); return@post }
                state("Bereit – bitte die Installation bestätigen.")
                val i = Intent(Intent.ACTION_VIEW).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val u = if (Build.VERSION.SDK_INT >= 24) FileProvider.getUriForFile(a, "de.pepesus.streamview.files", f) else Uri.fromFile(f)
                try { a.startActivity(i.setDataAndType(u, "application/vnd.android.package-archive")) } catch (e: Exception) { state("Die Installation ließ sich nicht starten.") } } }
    }
}

class UpdateScreen(a: MainActivity, private val r: Updater.Release, private val quiet: Boolean) : RowScreen(a, "Neue Version ${r.version}") {
    private var msg = ""
    override fun build() = listOf(Row("Jetzt installieren") { Updater.install(a, r) { msg = it; a.draw() } }, Row("Später") { a.pop() }) + (if (quiet) listOf(Row("Diese Version überspringen") { Core.set("updskip", r.version); a.pop() }) else emptyList())
    override fun side(g: G, r0: Row) {
        g.text("Installiert ist ${BuildConfig.VERSION_NAME}", 788f, 352f, 452f, 34f, 21f, Skin.GREY); if (msg.isNotEmpty()) g.para(msg, 788f, 396f, 452f, 240f, 22f, Skin.accent)
        g.text("Was ist neu?", 56f, 225f, 690f, 36f, 24f, Skin.accent); g.para(r.notes.replace(Regex("[#*`]"), "").lines().joinToString("\n") { it.trim() }.ifBlank { "Keine Angaben" }, 56f, 268f, 690f, 390f, 20f, Skin.WHITE) }
}
