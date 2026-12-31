package de.pepesus.streamview

import android.net.Uri
import android.util.Base64
import android.util.JsonReader
import android.util.JsonToken
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

/** Liest nur die einfachen Felder eines Objekts, Verschachteltes wird uebersprungen. */
fun JsonReader.flat(): HashMap<String, String> {
    val m = HashMap<String, String>(24)
    beginObject()
    while (hasNext()) {
        val n = nextName()
        when (peek()) {
            JsonToken.STRING, JsonToken.NUMBER -> m[n] = nextString()
            JsonToken.BOOLEAN -> m[n] = nextBoolean().toString()
            else -> skipValue()
        }
    }
    endObject(); return m
}

class Xtream(val s: Server) {
    val base: String = run {
        var u = s.url.trim().trimEnd('/')
        if (!u.contains("://")) u = "http://$u"
        u.substringBefore("/player_api.php").substringBefore("/get.php").substringBefore("/c/").trimEnd('/')
    }
    private val u = Uri.encode(s.user); private val p = Uri.encode(s.pass)
    private fun api(q: String = "") = "$base/player_api.php?username=$u&password=$p$q"

    fun login() {
        val t = Net.text(api(), s.ua)
        val o = try { JSONObject(t) } catch (e: Exception) { throw NetException("Der Server antwortet nicht wie ein Xtream-Server.") }
        val i = o.optJSONObject("user_info") ?: throw NetException("Der Server antwortet nicht wie ein Xtream-Server.")
        if (i.optString("auth", "1") == "0") throw NetException("Benutzername oder Passwort stimmt nicht.")
        val st = i.optString("status", "Active")
        s.expires = i.optString("exp_date").toLongOrNull() ?: 0
        if (st.isNotBlank() && !st.equals("Active", true) && !st.equals("Trial", true) && st != "null")
            throw NetException("Das Konto ist nicht aktiv (Status: $st).")
        s.maxCon = i.optString("max_connections").let { if (it == "null") "" else it }
        s.tz = o.optJSONObject("server_info")?.optString("timezone") ?: ""
    }

    private inline fun each(q: String, f: (HashMap<String, String>) -> Unit) {
        Net.open(api(q), s.ua, 120000).use { ins ->
            val r = JsonReader(ins.reader()); r.isLenient = true
            when (r.peek()) {
                JsonToken.BEGIN_ARRAY -> { r.beginArray(); while (r.hasNext()) if (r.peek() == JsonToken.BEGIN_OBJECT) f(r.flat()) else r.skipValue() }
                JsonToken.BEGIN_OBJECT -> { r.beginObject(); while (r.hasNext()) { r.nextName(); if (r.peek() == JsonToken.BEGIN_OBJECT) f(r.flat()) else r.skipValue() } }
                else -> {}
            }
        }
    }

    fun categories(kind: String): List<Category> {
        val l = ArrayList<Category>()
        each("&action=get_${kind}_categories") { l.add(Category(it["category_id"] ?: "", it["category_name"] ?: "?")) }
        return l
    }

    fun live(): List<Channel> {
        val l = ArrayList<Channel>()
        each("&action=get_live_streams") {
            val id = it["stream_id"] ?: return@each
            val arch = if (it["tv_archive"] == "1") maxOf(1, it["tv_archive_duration"]?.toIntOrNull() ?: 1) else 0
            l.add(Channel("x$id", l.size + 1, (it["name"] ?: "?").trim(), it["stream_icon"] ?: "", it["category_id"] ?: "", it["epg_channel_id"] ?: "", "", id, arch, if (arch > 0) "xc" else ""))
        }
        return l
    }

    fun vod(cat: String?): List<Vod> {
        val l = ArrayList<Vod>()
        each("&action=get_vod_streams" + if (cat != null) "&category_id=${Uri.encode(cat)}" else "") {
            val id = it["stream_id"] ?: return@each
            l.add(Vod("m$id", id, it["name"] ?: "?", it["stream_icon"] ?: "", it["category_id"] ?: "", "$base/movie/$u/$p/$id.${it["container_extension"] ?: "mp4"}",
                added = it["added"]?.toLongOrNull() ?: 0, rating = it["rating"] ?: ""))
        }
        return l
    }

    fun series(cat: String?): List<Vod> {
        val l = ArrayList<Vod>()
        each("&action=get_series" + if (cat != null) "&category_id=${Uri.encode(cat)}" else "") {
            val id = it["series_id"] ?: return@each
            l.add(Vod("s$id", id, it["name"] ?: "?", it["cover"] ?: "", it["category_id"] ?: "", "", true,
                it["last_modified"]?.toLongOrNull() ?: 0, it["rating"] ?: "", it["plot"] ?: "",
                listOfNotNull(it["genre"], (it["releaseDate"] ?: it["release_date"])?.take(4)).filter { x -> x.isNotBlank() }.joinToString(" · ")))
        }
        return l
    }

    private fun JSONObject.s(k: String): String { val v = opt(k); return if (v == null || v == JSONObject.NULL || v is JSONArray || v is JSONObject) "" else v.toString().trim() }

    fun movieInfo(v: Vod) {
        val i = JSONObject(Net.text(api("&action=get_vod_info&vod_id=${v.id}"), s.ua)).optJSONObject("info")
        if (i != null) {
            v.plot = i.s("plot").ifBlank { i.s("description") }
            val sec = i.s("duration_secs").toIntOrNull() ?: 0
            v.info = listOf(i.s("genre"), i.s("releasedate").ifBlank { i.s("release_date") }.take(4), if (sec > 0) "${sec / 60} min" else "").filter { it.isNotBlank() }.joinToString(" · ")
            val cast = i.s("cast").ifBlank { i.s("actors") }
            if (cast.isNotBlank()) v.plot += "\n\nMit " + cast
        }
        v.detailed = true
    }

    fun episodes(sv: Vod): List<Vod> {
        val o = JSONObject(Net.text(api("&action=get_series_info&series_id=${sv.id}"), s.ua))
        val l = ArrayList<Vod>()
        fun season(n: Int, a: JSONArray) {
            for (k in 0 until a.length()) {
                val e = a.optJSONObject(k) ?: continue
                val id = e.s("id"); if (id.isEmpty()) continue
                val i = e.optJSONObject("info") ?: JSONObject()
                val sn = e.s("season").toIntOrNull() ?: n
                val lab = "S%02dE%02d".format(sn, e.s("episode_num").toIntOrNull() ?: (k + 1))
                val sec = i.s("duration_secs").toIntOrNull() ?: 0
                l.add(Vod("e$id", id, e.s("title").ifBlank { lab }, i.s("movie_image").ifBlank { sv.cover }, sv.id, "$base/series/$u/$p/$id.${e.s("container_extension").ifBlank { "mp4" }}",
                    plot = i.s("plot"), info = if (sec > 0) "${sec / 60} min" else "", detailed = true, season = sn, label = lab))
            }
        }
        when (val e = o.opt("episodes")) {
            is JSONObject -> e.keys().asSequence().toList().sortedBy { it.toIntOrNull() ?: 0 }.forEach { k -> e.optJSONArray(k)?.let { season(k.toIntOrNull() ?: 0, it) } }
            is JSONArray -> for (k in 0 until e.length()) e.optJSONArray(k)?.let { season(k + 1, it) }
        }
        return l
    }

    private fun b64(t: String) = try { String(Base64.decode(t, Base64.DEFAULT), Charsets.UTF_8).trim() } catch (e: Exception) { t }

    fun epg(ch: Channel, full: Boolean): List<Event> {
        val o = JSONObject(Net.text(api("&action=${if (full) "get_simple_data_table" else "get_short_epg&limit=8"}&stream_id=${ch.streamId}"), s.ua))
        val a = o.optJSONArray("epg_listings") ?: return emptyList()
        val f = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = zone() }
        return (0 until a.length()).mapNotNull { k ->
            val e = a.optJSONObject(k) ?: return@mapNotNull null
            fun t(ts: String, vararg txt: String): Long = e.s(ts).toLongOrNull() ?: txt.firstNotNullOfOrNull { n -> try { f.parse(e.s(n))!!.time / 1000 } catch (x: Exception) { null } } ?: 0
            val st = t("start_timestamp", "start"); val en = t("stop_timestamp", "end", "stop")
            if (st == 0L || en <= st) null else Event(st, en, b64(e.s("title")), b64(e.s("description")))
        }.sortedBy { it.start }.distinctBy { it.start }
    }

    fun zone(): TimeZone = if (s.tz.isBlank()) TimeZone.getDefault() else TimeZone.getTimeZone(s.tz)
    fun liveUrl(c: Channel, fmt: String = s.format) = "$base/live/$u/$p/${c.streamId}.$fmt"
    fun archiveUrl(c: Channel, start: Long, durMin: Int): String {
        val f = SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.US).apply { timeZone = zone() }
        return "$base/timeshift/$u/$p/$durMin/${f.format(Date(start * 1000))}/${c.streamId}.${s.format}"
    }
    fun xmltv() = "$base/xmltv.php?username=$u&password=$p"
}
