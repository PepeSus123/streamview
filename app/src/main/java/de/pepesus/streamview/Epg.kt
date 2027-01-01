package de.pepesus.streamview

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.LruCache
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream

fun nowSec() = System.currentTimeMillis() / 1000

class Epg(ctx: Context) : SQLiteOpenHelper(ctx, "epg.db", null, 1) {
    init { setWriteAheadLoggingEnabled(true) }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE ev(s TEXT, g INTEGER, ch TEXT, st INTEGER, en INTEGER, t TEXT, d TEXT)")
        db.execSQL("CREATE INDEX ix ON ev(s,g,ch,st)")
        db.execSQL("CREATE TABLE gen(s TEXT PRIMARY KEY, g INTEGER, t INTEGER)")
    }
    override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) { db.execSQL("DROP TABLE ev"); db.execSQL("DROP TABLE gen"); onCreate(db) }

    val cache = LruCache<String, List<Event>>(300)
    private val readAt = LruCache<String, Long>(600)
    private val pending = HashSet<String>()

    fun loadedAt(s: Server): Long = gen(s).second
    private fun gen(s: Server): Pair<Long, Long> = readableDatabase.rawQuery("SELECT g,t FROM gen WHERE s=?", arrayOf(s.id)).use { if (it.moveToFirst()) it.getLong(0) to it.getLong(1) else 0L to 0L }

    fun query(s: Server, key: String, from: Long, to: Long): List<Event> {
        val sh = s.epgShift * 60L; val l = ArrayList<Event>()
        readableDatabase.rawQuery("SELECT st,en,t,d FROM ev WHERE s=? AND g=? AND ch=? AND st<? AND st>? ORDER BY st",
            arrayOf(s.id, "${gen(s).first}", key, "${to - sh}", "${from - sh - 43200}")).use {
            while (it.moveToNext()) { val en = it.getLong(1) + sh; if (en > from) l.add(Event(it.getLong(0) + sh, en, it.getString(2), it.getString(3))) } }
        return l
    }

    fun search(s: Server, q: String, from: Long): List<Pair<String, Event>> {
        val sh = s.epgShift * 60L; val l = ArrayList<Pair<String, Event>>(); fun p(x: String) = "%" + x.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        // LIKE kennt bei Umlauten keine Gross-/Kleinschreibung, deshalb mehrere Schreibweisen
        readableDatabase.rawQuery("SELECT ch,st,en,t,d FROM ev WHERE s=? AND g=? AND en>? AND (t LIKE ? ESCAPE '\\' OR t LIKE ? ESCAPE '\\' OR t LIKE ? ESCAPE '\\') LIMIT 3000",
            arrayOf(s.id, "${gen(s).first}", "${from - sh}", p(q), p(q.lowercase()), p(q.lowercase().replaceFirstChar { it.uppercase() }))).use {
            while (it.moveToNext()) l.add(it.getString(0) to Event(it.getLong(1) + sh, it.getLong(2) + sh, it.getString(3), it.getString(4))) }
        return l
    }
    /** Sofort aus dem Speicher, sonst im Hintergrund nachladen und danach neu zeichnen. */
    fun near(s: Server, c: Channel): List<Event>? {
        val k = s.id + c.epgKey
        val hit = cache.get(k)
        val t = nowSec()
        if (hit != null && t - (readAt.get(k) ?: 0L) < 1800) return hit
        if (synchronized(pending) { pending.add(k) }) Core.epgPool.execute {
            val r = try { query(s, c.epgKey, t - 3600, t + 86400) } catch (e: Exception) { emptyList() }
            readAt.put(k, t)
            if (r.isNotEmpty() || hit == null) cache.put(k, r)
            synchronized(pending) { pending.remove(k) }
            Core.redraw()
        }
        return hit
    }
    fun now(s: Server, c: Channel): Event? { val t = nowSec(); return near(s, c)?.firstOrNull { it.live(t) } }

    private val online = HashSet<String>()
    /** Kurz-EPG direkt vom Xtream-Server, wenn XMLTV fuer den Sender nichts hat. */
    fun fallback(s: Server, c: Channel) {
        if (!s.xtream || cache.get(s.id + c.epgKey)?.isEmpty() != true) return
        val k = s.id + c.key
        if (!synchronized(online) { online.add(k) }) return
        Core.io.execute {
            try { val sh = s.epgShift * 60L
                val r = Xtream(s).epg(c, false).map { Event(it.start + sh, it.end + sh, it.title, it.desc) }
                if (r.isNotEmpty()) { cache.put(s.id + c.epgKey, r); Core.redraw() } } catch (e: Exception) { }
        }
    }

    fun clear(s: Server) { writableDatabase.delete("ev", "s=?", arrayOf(s.id)); writableDatabase.delete("gen", "s=?", arrayOf(s.id)); cache.evictAll() }

    fun import(s: Server, ins: InputStream, channels: List<Channel>, status: (Int) -> Unit): Int {
        val db = writableDatabase; val g = System.currentTimeMillis(); val now = nowSec()
        val past = HashMap<String, Long>(); val byName = HashMap<String, String>()
        for (c in channels) {
            val p = now - if (c.archiveDays > 0) minOf(c.archiveDays, 3) * 86400L else 3 * 3600L
            past[c.epgKey] = minOf(past[c.epgKey] ?: Long.MAX_VALUE, p)
            norm(c.name).let { k -> if (k !in byName) byName[k] = c.epgKey }
        }
        val alias = HashMap<String, String>()
        val until = now + 3 * 86400L; val cap = 700_000
        val st = db.compileStatement("INSERT INTO ev VALUES(?,?,?,?,?,?,?)")
        val x = Xml.newPullParser(); x.setInput(ins, null)
        var n = 0
        db.beginTransactionNonExclusive()
        try {
            var e = x.eventType
            while (e != XmlPullParser.END_DOCUMENT && n < cap) {
                if (e == XmlPullParser.START_TAG && x.name == "channel") {
                    val id = (x.getAttributeValue(null, "id") ?: "").trim().lowercase(); val d = x.depth
                    while (!(x.next() == XmlPullParser.END_TAG && x.depth == d)) {
                        if (x.eventType == XmlPullParser.END_DOCUMENT) break
                        if (x.eventType == XmlPullParser.START_TAG && x.name == "display-name") {
                            val k = byName[norm(x.nextText())]
                            if (k != null && k.startsWith("#") && id !in past) alias[id] = k
                        }
                    }
                } else if (e == XmlPullParser.START_TAG && x.name == "programme") {
                    val raw = (x.getAttributeValue(null, "channel") ?: "").trim().lowercase()
                    val id = if (raw in past) raw else alias[raw]
                    val a = time(x.getAttributeValue(null, "start")); val b = time(x.getAttributeValue(null, "stop"))
                    if (id != null && a > 0 && b > a && b > past[id]!! && a < until) {
                        var t = ""; var sub = ""; var ds = ""; val d = x.depth
                        while (!(x.next() == XmlPullParser.END_TAG && x.depth == d)) {
                            if (x.eventType == XmlPullParser.END_DOCUMENT) break
                            if (x.eventType == XmlPullParser.START_TAG) when (x.name) {
                                "title" -> if (t.isEmpty()) t = x.nextText().trim()
                                "sub-title" -> if (sub.isEmpty()) sub = x.nextText().trim()
                                "desc" -> if (ds.isEmpty()) ds = x.nextText().trim()
                            }
                        }
                        st.bindString(1, s.id); st.bindLong(2, g); st.bindString(3, id); st.bindLong(4, a); st.bindLong(5, b)
                        st.bindString(6, t.ifBlank { "Ohne Titel" }); st.bindString(7, (if (sub.isNotEmpty()) "$sub\n$ds" else ds).trim().take(900)); st.executeInsert()
                        if (++n % 3000 == 0) { db.setTransactionSuccessful(); db.endTransaction(); db.beginTransactionNonExclusive(); status(n) }
                    }
                }
                e = x.next()
            }
        } catch (ex: org.xmlpull.v1.XmlPullParserException) {
            if (n == 0) { throw NetException("Die EPG-Datei ist kein gültiges XMLTV.") }
        } finally { db.setTransactionSuccessful(); db.endTransaction(); st.close() }
        if (n > 0) {
            db.execSQL("INSERT OR REPLACE INTO gen VALUES(?,?,?)", arrayOf<Any>(s.id, g, now))
            db.delete("ev", "s=? AND g<>?", arrayOf(s.id, "$g")); cache.evictAll(); synchronized(online) { online.clear() }
        }
        return n
    }

    companion object {
        fun norm(n: String): String {
            val t = n.lowercase().replace(Regex("^[a-z]{2}\\s*[:|-]\\s*"), "").replace(Regex("\\b(uhd|fhd|hd|sd|4k|hevc|h265|raw|\\d+p|50fps)\\b"), "")
            return t.filter { it.isLetterOrDigit() || it == '+' }
        }
        /** "20261231203000 +0100" -> Sekunden seit 1970 */
        fun time(v: String?): Long {
            if (v == null) return 0
            val z = v.trim(); if (z.length < 12) return 0
            fun i(a: Int, b: Int) = if (z.length >= b) z.substring(a, b).toIntOrNull() ?: 0 else 0
            val y = i(0, 4); val m = i(4, 6); val d = i(6, 8); if (y < 1990 || m !in 1..12) return 0
            val yy = if (m <= 2) y - 1 else y; val era = yy / 400; val yoe = yy - era * 400
            val doy = (153 * (m + (if (m > 2) -3 else 9)) + 2) / 5 + d - 1; val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
            val days = era * 146097L + doe - 719468
            var t = days * 86400 + i(8, 10) * 3600L + i(10, 12) * 60 + (if (z.length >= 14 && z[12].isDigit()) i(12, 14) else 0)
            val o = z.indexOfFirst { it == '+' || it == '-' }
            if (o > 0 && z.length >= o + 5) { val h = z.substring(o + 1, o + 3).toIntOrNull() ?: 0; val mi = z.substring(o + 3, o + 5).toIntOrNull() ?: 0
                t -= (if (z[o] == '-') -1 else 1) * (h * 3600L + mi * 60) }
            return t
        }
    }
}
