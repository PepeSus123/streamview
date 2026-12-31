package de.pepesus.streamview

import org.json.JSONObject

class Server(
    val id: String, var name: String, var type: String, var url: String,
    var user: String = "", var pass: String = "", var epgUrl: String = "", var ua: String = "",
    var format: String = "ts", var epgShift: Int = 0,
    var expires: Long = 0, var maxCon: String = "", var tz: String = ""
) {
    val xtream get() = type == "xtream"
    fun json() = JSONObject().put("id", id).put("name", name).put("type", type).put("url", url).put("user", user)
        .put("pass", pass).put("epgUrl", epgUrl).put("ua", ua).put("format", format).put("epgShift", epgShift)
        .put("expires", expires).put("maxCon", maxCon).put("tz", tz)!!
    companion object {
        fun of(o: JSONObject) = Server(o.getString("id"), o.optString("name"), o.optString("type"), o.optString("url"),
            o.optString("user"), o.optString("pass"), o.optString("epgUrl"), o.optString("ua"), o.optString("format", "ts"),
            o.optInt("epgShift"), o.optLong("expires"), o.optString("maxCon"), o.optString("tz"))
    }
}

class Channel(
    val key: String, val num: Int, val name: String, val logo: String, val group: String,
    val epgId: String, val url: String, val streamId: String,
    val archiveDays: Int = 0, val cuType: String = "", val cuSource: String = "", val ua: String = ""
) {
    /** Schluessel fuer den EPG-Speicher; Sender ohne EPG-Kennung bekommen einen eigenen. */
    @Transient var epgKey: String = if (epgId.isNotBlank()) epgId.trim().lowercase() else "#$key"
}

class Group(val id: String, val name: String, val items: List<Channel>)

class Event(val start: Long, val end: Long, val title: String, val desc: String) {
    fun live(t: Long) = t in start until end
    fun progress(t: Long) = if (end <= start) 0f else ((t - start).toFloat() / (end - start)).coerceIn(0f, 1f)
}

class Category(val id: String, val name: String)

/** Film, Serie oder Folge. */
class Vod(
    val key: String, val id: String, val title: String, val cover: String, val cat: String, val url: String,
    val series: Boolean = false, val added: Long = 0, val rating: String = "", var plot: String = "",
    var info: String = "", var detailed: Boolean = false, val season: Int = 0, val label: String = ""
)

class ServerData(val server: Server, val channels: List<Channel>, val groups: List<Group>, val vodM3u: List<Vod>, val epgUrl: String, val loaded: Long) {
    val byKey: Map<String, Channel> = HashMap<String, Channel>(channels.size * 2).also { m -> channels.forEach { c -> m[c.key] = c } }
    companion object {
        fun build(s: Server, ch: List<Channel>, order: List<Category>, vod: List<Vod>, epg: String, t: Long): ServerData {
            val m = LinkedHashMap<String, ArrayList<Channel>>()
            order.forEach { m[it.id] = ArrayList() }
            ch.forEach { m.getOrPut(it.group) { ArrayList() }.add(it) }
            val names = order.associate { it.id to it.name }
            return ServerData(s, ch, m.filter { it.value.isNotEmpty() }.map { Group(it.key, names[it.key] ?: it.key.ifBlank { "Ohne Gruppe" }, it.value) }, vod, epg, t)
        }
    }
}
