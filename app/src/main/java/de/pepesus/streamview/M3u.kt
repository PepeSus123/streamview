package de.pepesus.streamview

import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.*

object M3u {
    class Result(val channels: List<Channel>, val groups: List<Category>, val vod: List<Vod>, val epg: String)
    private val attr = Regex("([A-Za-z0-9_-]+)=\"([^\"]*)\"")
    private val vodExt = Regex("\\.(mp4|mkv|avi|mov|m4v|wmv|flv|mpg|mpeg)(\\?.*)?$", RegexOption.IGNORE_CASE)
    private val epi = Regex("[Ss](\\d{1,2})\\s*[Ee](\\d{1,3})")

    fun parse(ins: InputStream): Result {
        val ch = ArrayList<Channel>(); val vod = ArrayList<Vod>(); val groups = LinkedHashMap<String, Category>()
        val seen = HashSet<String>()
        var epg = ""; var info: String? = null; var grp = ""; var ua = ""; var any = false
        var hdrCu = ""; var hdrSrc = ""; var hdrDays = ""
        ins.bufferedReader().forEachLine { raw ->
            val l = raw.trim().removePrefix("\uFEFF")
            when {
                l.isEmpty() -> {}
                l.startsWith("#EXTM3U", true) -> {
                    any = true
                    val a = attr.findAll(l).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    epg = (a["url-tvg"] ?: a["x-tvg-url"] ?: a["tvg-url"] ?: "").split(",").first().trim()
                    hdrCu = a["catchup"] ?: ""; hdrSrc = a["catchup-source"] ?: ""; hdrDays = a["catchup-days"] ?: ""
                }
                l.startsWith("#EXTINF", true) -> { info = l; grp = ""; ua = ""; any = true }
                l.startsWith("#EXTGRP:", true) -> grp = l.substring(8).trim()
                l.startsWith("#EXTVLCOPT:http-user-agent=", true) -> ua = l.substringAfter("=").trim()
                l.startsWith("#") -> {}
                info != null -> {
                    val i = info!!; info = null
                    val a = attr.findAll(i).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    // Name steht hinter dem ersten Komma ausserhalb von Anfuehrungszeichen
                    var q = false; var cut = -1
                    for (k in i.indices) { if (i[k] == '"') q = !q else if (i[k] == ',' && !q) { cut = k; break } }
                    val name = (if (cut >= 0) i.substring(cut + 1) else a["tvg-name"] ?: "?").trim().ifBlank { a["tvg-name"] ?: "?" }
                    val g = (a["group-title"] ?: grp).ifBlank { "Ohne Gruppe" }
                    val url = l.substringBefore("|")
                    if (l.contains("|")) Regex("[Uu]ser-[Aa]gent=([^&]+)").find(l.substringAfter("|"))?.let { ua = java.net.URLDecoder.decode(it.groupValues[1], "UTF-8") }
                    if (url.contains("/movie/") || url.contains("/series/") || vodExt.containsMatchIn(url)) {
                        val e = epi.find(name)
                        vod.add(Vod("u" + Integer.toHexString(name.hashCode()) + Integer.toHexString(g.hashCode()), "", name, a["tvg-logo"] ?: "", g, url, detailed = true, added = vod.size.toLong(),
                            season = e?.groupValues?.get(1)?.toInt() ?: 0, label = e?.value ?: ""))
                    } else {
                        groups.getOrPut(g) { Category(g, g) }
                        var key = "u" + Integer.toHexString(name.hashCode()) + Integer.toHexString(g.hashCode())
                        while (!seen.add(key)) key += "_"
                        val cu = (a["catchup"] ?: a["catchup-type"] ?: if (a["timeshift"].orEmpty().toIntOrNull() ?: 0 > 0) "shift" else hdrCu).lowercase()
                        val days = (a["catchup-days"] ?: a["timeshift"] ?: a["tvg-rec"] ?: hdrDays).toDoubleOrNull()?.toInt() ?: 0
                        ch.add(Channel(key, a["tvg-chno"]?.toIntOrNull() ?: (ch.size + 1), name, a["tvg-logo"] ?: "", g, a["tvg-id"] ?: "", url, "",
                            if (cu.isNotBlank() && cu != "none") maxOf(days, 1) else 0, cu, a["catchup-source"] ?: hdrSrc, ua))
                    }
                }
            }
        }
        if (!any) throw NetException("Das ist keine M3U-Liste.")
        return Result(ch, groups.values.toList(), vod, epg)
    }

    fun archiveUrl(c: Channel, start: Long, end: Long, now: Long): String {
        val dur = end - start
        fun fill(t: String): String {
            val cal = Calendar.getInstance().apply { timeInMillis = start * 1000 }
            var r = t
            fun d(f: String) = SimpleDateFormat(f, Locale.US).format(cal.time)
            val m = mapOf("start" to start, "utc" to start, "timestamp" to now, "lutc" to now, "now" to now, "end" to end, "utcend" to end, "duration" to dur, "offset" to (now - start))
            r = Regex("\\$?\\{(duration|offset):(\\d+)\\}").replace(r) { (m[it.groupValues[1]]!! / maxOf(1, it.groupValues[2].toLong())).toString() }
            for ((k, v) in m) r = r.replace("\${$k}", "$v").replace("{$k}", "$v")
            r = Regex("\\$?\\{(start|utc|end|utcend):([^}]+)\\}").replace(r) { g ->
                SimpleDateFormat(dateFmt(g.groupValues[2]), Locale.US).format(Date((if (g.groupValues[1].endsWith("end")) end else start) * 1000)) }
            return r.replace("{Y}", d("yyyy")).replace("{m}", d("MM")).replace("{d}", d("dd")).replace("{H}", d("HH")).replace("{M}", d("mm")).replace("{S}", d("ss"))
        }
        return when (c.cuType) {
            "append" -> c.url + fill(c.cuSource)
            "shift", "timeshift" -> c.url + (if (c.url.contains("?")) "&" else "?") + "utc=$start&lutc=$now"
            "flussonic", "flussonic-hls", "flussonic-ts", "fs" -> {
                val b = c.url.substringBefore("?"); val q = c.url.substringAfter("?", "").let { if (it.isEmpty()) "" else "?$it" }
                val dir = b.substringBeforeLast("/"); val f = b.substringAfterLast("/")
                if (f.endsWith(".m3u8")) "$dir/${f.removeSuffix(".m3u8")}-$start-$dur.m3u8$q" else "$dir/timeshift_abs-$start.ts$q"
            }
            "xc" -> {
                val m = Regex("^(https?://[^/]+)/(?:live/)?([^/]+)/([^/]+)/([^/.]+)(\\.[a-z0-9]+)?$").find(c.url)
                if (m == null) fill(c.cuSource) else { val (h, u, p, id, x) = m.destructured
                    "$h/timeshift/$u/$p/${(dur + 59) / 60}/${SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.US).format(Date(start * 1000))}/$id${x.ifBlank { ".ts" }}" }
            }
            else -> if (c.cuSource.isBlank()) c.url + (if (c.url.contains("?")) "&" else "?") + "utc=$start&lutc=$now" else if (c.cuSource.startsWith("http")) fill(c.cuSource) else c.url + fill(c.cuSource)
        }
    }
    /** Kodi-Schreibweise (YmdHMS) in Java-Schreibweise. */
    private fun dateFmt(s: String) = buildString { for (x in s) append(when (x) { 'Y' -> "yyyy"; 'm' -> "MM"; 'd' -> "dd"; 'H' -> "HH"; 'M' -> "mm"; 'S' -> "ss"; else -> if (x.isLetter()) "'$x'" else "$x" }) }
}
