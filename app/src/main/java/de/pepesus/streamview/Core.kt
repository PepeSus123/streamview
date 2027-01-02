package de.pepesus.streamview

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.util.concurrent.*

/** Gemeinsamer Zustand: Server, Einstellungen, Favoriten, Zwischenspeicher. */
object Core {
    lateinit var ctx: Context
    lateinit var sp: SharedPreferences
    lateinit var epg: Epg
    val ui = Handler(Looper.getMainLooper())
    val io: ExecutorService = Executors.newFixedThreadPool(4)
    val epgPool: ExecutorService = Executors.newSingleThreadExecutor()
    private val loader: ExecutorService = Executors.newSingleThreadExecutor()
    var onRedraw: () -> Unit = {}
    private var queued = false
    fun redraw() { synchronized(this) { if (queued) return; queued = true }; ui.postDelayed({ synchronized(this) { queued = false }; onRedraw() }, 30) }

    val servers = ArrayList<Server>()
    var data: ServerData? = null
    /** Laufende Hintergrundarbeit als Text, leer wenn nichts laeuft. */
    @Volatile var status = ""

    fun init(c: Context) {
        ctx = c.applicationContext; sp = ctx.getSharedPreferences("sv", 0); epg = Epg(ctx)
        servers.clear()
        val a = JSONArray(sp.getString("servers", "[]")); for (i in 0 until a.length()) servers.add(Server.of(a.getJSONObject(i)))
    }
    fun saveServers() = sp.edit().putString("servers", JSONArray().also { a -> servers.forEach { a.put(it.json()) } }.toString()).apply()

    fun str(k: String, d: String = ""): String = sp.getString(k, d)!!
    fun set(k: String, v: String) = sp.edit().putString(k, v).apply()
    fun on(k: String, d: Boolean) = sp.getBoolean(k, d)
    fun set(k: String, v: Boolean) = sp.edit().putBoolean(k, v).apply()

    val active: Server? get() = servers.firstOrNull { it.id == str("active") } ?: servers.firstOrNull()

    // --- Listen je Server: Favoriten (geordnet), ausgeblendete Bouquets
    fun list(k: String, s: Server): MutableList<String> = JSONArray(sp.getString("$k.${s.id}", "[]")).let { a -> MutableList(a.length()) { a.getString(it) } }
    fun saveList(k: String, s: Server, l: Collection<String>) = sp.edit().putString("$k.${s.id}", JSONArray(l).toString()).apply()
    fun favs(d: ServerData) = list("fav", d.server).mapNotNull { d.byKey[it] }
    /** Alle Bouquets in eigener Reihenfolge; neue vom Server kommen ans Ende. */
    fun orderedGroups(d: ServerData): List<Group> { val o = HashMap<String, Int>(); list("order", d.server).forEachIndexed { i, k -> o[k] = i }; val g = groups(d); return if (o.isEmpty()) g else g.sortedBy { o[it.id] ?: Int.MAX_VALUE } }
    fun visibleGroups(d: ServerData): List<Group> { val h = list("hide", d.server).toHashSet(); return orderedGroups(d).filter { it.id !in h } }
    /** Setzt ein Bouquet um n sichtbare Plaetze weiter; ausgeblendete behalten ihre Nachbarn. */
    fun moveGroup(d: ServerData, id: String, n: Int) {
        val v = visibleGroups(d).map { it.id }; val i = v.indexOf(id); if (i < 0) return; val to = (i + n).coerceIn(0, v.size - 1); if (to == i) return
        val all = orderedGroups(d).map { it.id }.toMutableList(); all.remove(id); all.add(all.indexOf(v[to]) + (if (to > i) 1 else 0), id); saveList("order", d.server, all) }
    /** Mehrere Bouquets gemeinsam versetzen: vor ein anderes, oder mit null ganz nach unten. */
    fun moveGroups(d: ServerData, ids: Set<String>, before: String?) {
        val all = orderedGroups(d).map { it.id }; val m = all.filter { it in ids }; val rest = all.filter { it !in ids }.toMutableList()
        val i = if (before == null) rest.size else rest.indexOf(before).let { if (it < 0) 0 else it }; rest.addAll(i, m); saveList("order", d.server, rest) }

    // --- Einzelne Sender: eigene Reihenfolge je Bouquet ("cord": Bouquet, dann Sender, getrennt durch \u0001) und ausgeblendete ("chide")
    private fun sorts(s: Server, n: String = "cord"): LinkedHashMap<String, List<String>> { val m = LinkedHashMap<String, List<String>>(); list(n, s).forEach { val p = it.split('\u0001'); m[p[0]] = p.drop(1) }; return m }
    private fun saveSorts(s: Server, m: Map<String, List<String>>, n: String = "cord") = saveList(n, s, m.map { (k, v) -> (listOf(k) + v).joinToString("\u0001") })
    fun sorted(s: Server, gid: String) = sorts(s).containsKey(gid)
    fun resetSort(s: Server, gid: String) = saveSorts(s, sorts(s) - gid)
    /** Alle Sender eines Bouquets in eigener Reihenfolge, auch ausgeblendete; neue vom Server kommen ans Ende. */
    fun orderedChannels(d: ServerData, g: Group): List<Channel> { val l = sorts(d.server)[g.id] ?: return g.items; val o = HashMap<String, Int>(); l.forEachIndexed { i, k -> o[k] = i }; return g.items.sortedBy { o[it.key] ?: Int.MAX_VALUE } }
    fun groupChannels(d: ServerData, g: Group): List<Channel> { val h = list("chide", d.server).toHashSet(); val l = orderedChannels(d, g); return if (h.isEmpty()) l else l.filter { it.key !in h } }
    private fun keys(d: ServerData, gid: String): List<String> = if (gid == "*fav") list("fav", d.server) else group(d, gid)?.let { g -> orderedChannels(d, g).map { it.key } } ?: emptyList()
    private fun saveKeys(d: ServerData, gid: String, l: List<String>) { if (gid == "*fav") saveList("fav", d.server, l) else saveSorts(d.server, sorts(d.server).also { it[gid] = l }) }
    /** Setzt einen Sender um n sichtbare Plaetze weiter, in den Favoriten oder in einem Bouquet. */
    fun moveChannel(d: ServerData, gid: String, key: String, n: Int) { val v = (if (gid == "*fav") favs(d) else groupChannels(d, group(d, gid) ?: return)).map { it.key }
        val i = v.indexOf(key); if (i < 0) return; val to = (i + n).coerceIn(0, v.size - 1); if (to == i) return
        val all = keys(d, gid).toMutableList(); all.remove(key); all.add(all.indexOf(v[to]) + (if (to > i) 1 else 0), key); saveKeys(d, gid, all) }
    /** Mehrere Sender gemeinsam versetzen: vor einen anderen, oder mit null ganz nach unten. */
    fun moveChannels(d: ServerData, gid: String, ids: Set<String>, before: String?) { val all = keys(d, gid); val rest = all.filter { it !in ids }.toMutableList()
        val i = if (before == null) rest.size else maxOf(0, rest.indexOf(before)); rest.addAll(i, all.filter { it in ids }); saveKeys(d, gid, rest) }

    // --- Eigene Bouquets ("own": Kennung und Name) und Sender in anderen Bouquets: "cin" = zusaetzlich drin, "cout" = aus dem Bouquet vom Server herausgenommen
    private class Custom(val d: ServerData, val sig: String, val groups: List<Group>, val moved: Set<String>, val cin: Map<String, List<String>>)
    @Volatile private var cust: Custom? = null
    private fun custom(d: ServerData): Custom { val id = d.server.id; val sig = str("own.$id") + "|" + str("cin.$id") + "|" + str("cout.$id"); cust?.let { if (it.d === d && it.sig == sig) return it }
        val own = ownGroups(d.server); val cin = sorts(d.server, "cin"); val all = own + d.groups; val there = HashSet<String>(); all.forEach { g -> cin[g.id]?.let { there.addAll(it) } }
        // Ein herausgenommener Sender muss woanders stehen, sonst ist er wieder in seinem urspruenglichen Bouquet
        val moved = list("cout", d.server).filter { it in there }.toHashSet()
        val gs = all.map { g -> val add = cin[g.id]?.mapNotNull { d.byKey[it] }?.filter { it.group != g.id } ?: emptyList(); if (add.isEmpty() && g.items.none { it.key in moved }) g else Group(g.id, g.name, g.items.filter { it.key !in moved } + add) }
        return Custom(d, sig, gs, moved, cin).also { cust = it } }
    private fun ownGroups(s: Server) = list("own", s).map { Group(it.substringBefore('\u0001'), it.substringAfter('\u0001'), emptyList()) }
    /** Alle Bouquets mit ihrem tatsaechlichen Inhalt, eigene zuerst. */
    fun groups(d: ServerData): List<Group> = custom(d).groups
    fun group(d: ServerData, id: String) = groups(d).firstOrNull { it.id == id }
    fun isOwn(id: String) = id.startsWith("~")
    fun moved(d: ServerData): Set<String> = custom(d).moved
    fun added(d: ServerData, gid: String): Set<String> = custom(d).cin[gid]?.toHashSet() ?: emptySet()
    /** Bouquet, in dem ein Sender jetzt steht. */
    fun home(d: ServerData, c: Channel): String { val u = custom(d); return if (c.key !in u.moved) c.group else u.groups.firstOrNull { c.key in (u.cin[it.id] ?: emptyList()) }?.id ?: c.group }
    /** Steht ein Sender in mindestens einem nicht ausgeblendeten Bouquet? */
    private fun seen(d: ServerData): (Channel) -> Boolean { val h = list("hide", d.server).toHashSet(); val u = custom(d); val x = HashSet<String>(); u.groups.forEach { if (it.id !in h) u.cin[it.id]?.let { l -> x.addAll(l) } }
        return { (it.group !in h && it.key !in u.moved) || it.key in x } }
    private fun savePlaces(d: ServerData, cin: Map<String, Collection<String>>, out: Collection<String>) { val m = cin.filter { it.value.isNotEmpty() }.mapValues { it.value.toList() }; val there = HashSet<String>(); m.values.forEach { there.addAll(it) }
        saveSorts(d.server, m, "cin"); saveList("cout", d.server, out.filter { it in there }) }
    /** Sender in ein anderes Bouquet verschieben oder kopieren. from darf auch "*all", "*fav" oder eine Suche sein. */
    fun put(d: ServerData, ids: Collection<String>, from: String, to: String, copy: Boolean) {
        val cin = LinkedHashMap<String, LinkedHashSet<String>>(); sorts(d.server, "cin").forEach { (k, v) -> cin[k] = LinkedHashSet(v) }; val out = LinkedHashSet(moved(d))
        for (k in ids) { val c = d.byKey[k] ?: continue; val src = if (from.startsWith("*") || from.startsWith("?")) home(d, c) else from
            if (src != to && !copy) { if (src == c.group) out.add(k) else cin[src]?.remove(k) }
            if (c.group == to) out.remove(k) else cin.getOrPut(to) { LinkedHashSet() }.add(k) }
        savePlaces(d, cin, out); val h = list("hide", d.server); if (h.isNotEmpty() && ids.any { d.byKey[it]?.group in h }) refreshEpgAsync(d) }
    /** Nimmt hinzugefuegte Sender wieder aus einem Bouquet; back legt verschobene zurueck in das vom Server. */
    fun takeOut(d: ServerData, ids: Collection<String>, gid: String, back: Boolean) { val s = ids.toHashSet(); val cin = sorts(d.server, "cin"); cin[gid]?.let { cin[gid] = it.filter { k -> k !in s } }; savePlaces(d, cin, moved(d).filter { !back || it !in s }) }
    fun anyMoved(d: ServerData) = moved(d).isNotEmpty() || custom(d).cin.keys.any { !isOwn(it) }
    /** Alles wieder wie vom Server; eigene Bouquets behalten ihre Sender als Kopie. */
    fun resetPlaces(d: ServerData) = savePlaces(d, sorts(d.server, "cin").filter { isOwn(it.key) }, emptyList())
    fun newGroup(d: ServerData, name: String): String { val n = name.replace('\u0001', ' ').trim(); val l = ownGroups(d.server); l.firstOrNull { it.name.equals(n, true) }?.let { return it.id }
        val id = "~" + ((l.maxOfOrNull { it.id.drop(1).toIntOrNull() ?: 0 } ?: 0) + 1); saveList("own", d.server, list("own", d.server) + (id + "\u0001" + n))
        val o = list("order", d.server); if (o.isNotEmpty()) { o.add(o.indexOfLast { isOwn(it) } + 1, id); saveList("order", d.server, o) }; return id }
    fun renameGroup(d: ServerData, id: String, name: String) = saveList("own", d.server, list("own", d.server).map { if (it.substringBefore('\u0001') == id) id + "\u0001" + name.replace('\u0001', ' ').trim() else it })
    fun deleteGroup(d: ServerData, id: String) { val s = d.server; savePlaces(d, sorts(s, "cin") - id, moved(d)); saveList("own", s, list("own", s).filter { it.substringBefore('\u0001') != id }); resetSort(s, id); for (k in listOf("hide", "order")) saveList(k, s, list(k, s).filter { it != id }) }

    // --- Wie oft wird nachgeladen
    val every = linkedMapOf("Bei jedem Start" to 0L, "Alle 6 Stunden" to 6L, "Alle 12 Stunden" to 12L, "Einmal am Tag" to 24L, "Alle 3 Tage" to 72L, "Einmal pro Woche" to 168L, "Nur von Hand" to -1L)
    private fun due(key: String, last: Long, start: Boolean): Boolean { val h = every[str(key, "Alle 12 Stunden")] ?: 12L
        return if (h < 0) false else if (h == 0L) start || nowSec() - last > 24 * 3600 else nowSec() - last > h * 3600 }
    @Volatile private var lastTry = 0L
    /** Wird im laufenden Betrieb regelmaessig aufgerufen und holt faellige Daten still im Hintergrund. */
    fun autoRefresh() { val d = data ?: return; if (status.isNotEmpty()) return
        if (Local.changed(d.server)) { lastTry = nowSec(); activate(d.server, quiet = true) { }; return }
        if (nowSec() - lastTry < 1800) return
        if (due("evch", d.loaded, false)) { lastTry = nowSec(); activate(d.server, quiet = true) { } }
        else { lastTry = nowSec(); loader.execute { try { refreshEpg(d, false) } catch (e: Exception) { } } } }
    var onData: (Int) -> Unit = {}

    /** Gleicht eigene Anpassungen mit einer frischen Liste ab. Aendert der Anbieter nur die internen Nummern, wird ueber den Namen zugeordnet. Gibt die Zahl neuer Bouquets zurueck. */
    fun merge(old: ServerData?, n: ServerData): Int {
        val s = n.server; val known = LinkedHashMap<String, String>(); list("known", s).forEach { known[it.substringBefore('\u0001')] = it.substringAfter('\u0001') }
        if (known.isEmpty()) old?.groups?.forEach { known[it.id] = it.name }
        val ids = n.groups.map { it.id }.toHashSet(); var fresh = n.groups.filter { it.id !in known }
        if (known.isNotEmpty()) {
            val gone = known.filter { it.key !in ids }; val map = HashMap<String, String>()
            for (g in fresh) gone.entries.firstOrNull { it.value == g.name && it.key !in map }?.let { map[it.key] = g.id }
            if (map.isNotEmpty()) { for (k in listOf("hide", "order")) saveList(k, s, list(k, s).map { map[it] ?: it }.distinct()); val so = sorts(s); if (so.isNotEmpty()) saveSorts(s, so.mapKeys { map[it.key] ?: it.key }); val ci = sorts(s, "cin"); if (ci.isNotEmpty()) saveSorts(s, ci.mapKeys { map[it.key] ?: it.key }, "cin"); fresh = fresh.filter { it.id !in map.values } }
            if (fresh.isNotEmpty() && str("newgrp", "Anzeigen") == "Ausblenden") saveList("hide", s, (list("hide", s) + fresh.map { it.id }).distinct())
        } else fresh = emptyList()
        saveList("known", s, n.groups.map { it.id + "\u0001" + it.name })
        if (old != null) { val f = list("fav", s); val ch = list("chide", s); val so = sorts(s); val ci = sorts(s, "cin"); val co = list("cout", s); val lost = (f + ch + co + so.values.flatten() + ci.values.flatten()).distinct().filter { it !in n.byKey && it in old.byKey }
            if (lost.isNotEmpty()) { val by = HashMap<String, Channel>(); val gn = n.groups.associate { it.id to it.name }; val go = old.groups.associate { it.id to it.name }
                // Gleichnamige Sender gibt es oft mehrfach, deshalb zuerst im gleichnamigen Bouquet suchen
                n.channels.forEach { if (it.name !in by) by[it.name] = it; val k = it.name + "\u0001" + gn[it.group]; if (k !in by) by[k] = it }
                val m = lost.mapNotNull { k -> val c = old.byKey[k]!!; (by[c.name + "\u0001" + go[c.group]] ?: by[c.name])?.let { k to it.key } }.toMap(); if (m.isNotEmpty()) { fun t(l: List<String>) = l.map { m[it] ?: it }.distinct()
                    saveList("fav", s, t(f)); if (ch.isNotEmpty()) saveList("chide", s, t(ch)); if (so.isNotEmpty()) saveSorts(s, so.mapValues { t(it.value) }); if (ci.isNotEmpty()) saveSorts(s, ci.mapValues { t(it.value) }, "cin"); if (co.isNotEmpty()) saveList("cout", s, t(co)) } } }
        return fresh.size
    }
    /** Neue Ausblendliste speichern; kommen Bouquets zurueck, fehlt deren EPG und wird geholt. */
    fun setHidden(d: ServerData, h: Collection<String>) { val old = list("hide", d.server); if (old.toSet() == h.toSet()) return
        saveList("hide", d.server, h); if (old.any { it !in h }) refreshEpgAsync(d) }
    /** "Alle Sender" ohne ausgeblendete Bouquets und Sender. */
    fun allChannels(d: ServerData): List<Channel> { val c = list("chide", d.server).toHashSet(); if (c.isEmpty() && list("hide", d.server).isEmpty()) return d.channels; val v = seen(d); return d.channels.filter { it.key !in c && v(it) } }

    // --- Fortsetzen
    fun resume(key: String): LongArray? = sp.getString("res.$key", null)?.split(",")?.let { longArrayOf(it[0].toLong(), it[1].toLong()) }
    fun setResume(s: Server, v: Vod, pos: Long, dur: Long) {
        val k = s.id + v.key; val done = dur > 0 && pos > dur * 95 / 100
        val e = sp.edit()
        if (pos < 30000 && !done) return
        e.putString("res.$k", "${if (done) -1 else pos},$dur")
        val l = JSONArray(sp.getString("cont.${s.id}", "[]")); val n = JSONArray()
        if (!done) n.put(JSONObject().put("key", v.key).put("id", v.id).put("title", v.title).put("cover", v.cover).put("url", v.url).put("plot", v.plot).put("info", v.info).put("label", v.label).put("cat", v.cat).put("season", v.season))
        for (i in 0 until minOf(l.length(), 60)) if (l.getJSONObject(i).optString("key") != v.key) n.put(l.get(i))
        e.putString("cont.${s.id}", n.toString()).apply()
    }
    fun continueList(s: Server): List<Vod> { val l = JSONArray(sp.getString("cont.${s.id}", "[]"))
        return (0 until l.length()).map { l.getJSONObject(it) }.map { o -> Vod(o.optString("key"), o.optString("id"), o.optString("title"), o.optString("cover"), o.optString("cat"), o.optString("url"),
            plot = o.optString("plot"), info = o.optString("info"), detailed = true, season = o.optInt("season"), label = o.optString("label")) } }

    // --- Laden
    private fun cacheFile(s: Server) = File(ctx.filesDir, "ch-${s.id}.bin")

    fun readCache(s: Server): ServerData? = try {
        DataInputStream(BufferedInputStream(FileInputStream(cacheFile(s)), 65536)).use { i ->
            if (i.readInt() != 3) return null
            val t = i.readLong(); val epgUrl = i.readUTF()
            val cats = List(i.readInt()) { Category(i.readUTF(), i.readUTF()) }
            val ch = List(i.readInt()) { Channel(i.readUTF(), i.readInt(), i.readUTF(), i.readUTF(), i.readUTF(), i.readUTF(), i.readUTF(), i.readUTF(), i.readInt(), i.readUTF(), i.readUTF(), i.readUTF()) }
            val v = List(i.readInt()) { Vod(i.readUTF(), "", i.readUTF(), i.readUTF(), i.readUTF(), i.readUTF(), detailed = true, added = it.toLong(), season = i.readInt(), label = i.readUTF()) }
            ServerData.build(s, ch, cats, v, epgUrl, t)
        }
    } catch (e: Exception) { null }

    private fun writeCache(d: ServerData) {
        fun u(x: String) = if (x.length > 8000) "" else x
        val tmp = File(ctx.filesDir, "ch-${d.server.id}.tmp")
        DataOutputStream(BufferedOutputStream(FileOutputStream(tmp), 65536)).use { o ->
            o.writeInt(3); o.writeLong(d.loaded); o.writeUTF(u(d.epgUrl))
            o.writeInt(d.groups.size); d.groups.forEach { o.writeUTF(u(it.id)); o.writeUTF(u(it.name)) }
            o.writeInt(d.channels.size); d.channels.forEach { c -> o.writeUTF(c.key); o.writeInt(c.num); for (x in arrayOf(c.name, c.logo, c.group, c.epgId, c.url, c.streamId)) o.writeUTF(u(x)); o.writeInt(c.archiveDays); for (x in arrayOf(c.cuType, c.cuSource, c.ua)) o.writeUTF(u(x)) }
            o.writeInt(d.vodM3u.size); d.vodM3u.forEach { v -> for (x in arrayOf(v.key, v.title, v.cover, v.cat, v.url)) o.writeUTF(u(x)); o.writeInt(v.season); o.writeUTF(u(v.label)) }
        }
        tmp.renameTo(cacheFile(d.server))
    }

    /** Synchron: holt Sender und Bouquets vom Server. */
    fun fetch(s: Server): ServerData {
        val d = if (s.xtream) {
            val x = Xtream(s); x.login()
            val cats = x.categories("live"); val ch = x.live()
            ServerData.build(s, ch, cats, emptyList(), s.epgUrl.ifBlank { x.xmltv() }, nowSec())
        } else {
            val sig = if (Local.isLocal(s.url)) Local.stamp(s) else ""
            val r = (if (Local.isLocal(s.url)) Local.open(s) else Net.open(s.url, s.ua, 120000)).use { M3u.parse(it) }; if (sig.isNotEmpty()) set("fsig.${s.id}", sig)
            ServerData.build(s, r.channels, r.groups, r.vod, s.epgUrl.ifBlank { r.epg }, nowSec())
        }
        if (d.channels.isEmpty() && d.vodM3u.isEmpty()) throw NetException("Die Liste enthält keine Sender.")
        return d
    }

    /** Aktiviert einen Server: erst Zwischenspeicher, dann bei Bedarf frisch vom Netz. */
    fun activate(s: Server, force: Boolean = false, quiet: Boolean = false, done: (String?) -> Unit) {
        set("active", s.id)
        loader.execute {
            val c = if (data?.server === s) data else readCache(s)
            if (c != null) ui.post { if (active === s) { data = c; if (!force) done(null) } }
            if (c == null || force || quiet || due("evch", c.loaded, true) || Local.changed(s)) {
                status = "Senderliste wird geladen …"; redraw()
                try {
                    val d = fetch(s); val neu = merge(c, d); writeCache(d)
                    ui.post { saveServers(); if (active === s) { data = d; if (c == null || force) done(null); onData(neu) }; redraw() }
                    status = ""; refreshEpg(d, force)
                } catch (e: Throwable) { status = ""; val m = Net.msg(e); if (c == null || force) ui.post { done(m) } }
            } else refreshEpg(c, false)
            status = ""; redraw()
        }
    }

    // --- Sicherung: alles ausser Zeitstempeln der Update-Suche. Enthaelt Zugangsdaten.
    fun backup(): String { val o = JSONObject(); for ((k, v) in sp.all) if (k != "updcheck" && k != "updskip" && k != "menukey" && !k.startsWith("fsig.") && (v is String || v is Boolean)) o.put(k, v)
        return JSONObject().put("app", "streamview").put("format", 1).put("version", BuildConfig.VERSION_NAME).put("at", nowSec()).put("data", o).toString() }
    class BackupInfo(val text: String, val at: Long, val servers: List<String>)
    fun inspect(t: String): BackupInfo { val o = try { JSONObject(t) } catch (e: Exception) { throw NetException("Das ist keine StreamView-Sicherung.") }
        if (o.optString("app") != "streamview") throw NetException("Das ist keine StreamView-Sicherung.")
        if (o.optInt("format") > 1) throw NetException("Die Sicherung stammt aus einer neueren Version. Bitte erst StreamView aktualisieren.")
        val a = try { JSONArray(o.getJSONObject("data").optString("servers", "[]")) } catch (e: Exception) { throw NetException("Die Sicherung ist beschädigt.") }
        return BackupInfo(t, o.optLong("at"), List(a.length()) { Server.of(a.getJSONObject(it)).name }) }
    fun restore(b: BackupInfo) {
        val d = JSONObject(b.text).getJSONObject("data"); val old = servers.toList(); val mk = on("menukey", false); val e = sp.edit().clear().putBoolean("menukey", mk)
        for (k in d.keys()) when (val v = d.get(k)) { is Boolean -> e.putBoolean(k, v); is String -> e.putString(k, v) }
        e.commit(); data = null; servers.clear()
        val a = JSONArray(sp.getString("servers", "[]")); for (i in 0 until a.length()) servers.add(Server.of(a.getJSONObject(i)))
        old.forEach { s -> cacheFile(s).delete(); if (servers.none { it.id == s.id }) loader.execute { try { epg.clear(s) } catch (x: Exception) { } } }
    }
    private val epgStart = HashSet<String>()
    @Volatile var epgError = ""
    fun refreshEpg(d: ServerData, force: Boolean) {
        if (d.epgUrl.isBlank() || (!force && !due("evepg", epg.loadedAt(d.server), epgStart.add(d.server.id)))) return
        try {
            status = "EPG wird geladen …"; redraw()
            val v = seen(d)
            val n = Net.open(d.epgUrl, d.server.ua, 120000).use { epg.import(d.server, it, d.channels.filter(v)) { k -> status = "EPG wird geladen … $k Sendungen"; redraw() } }
            epgError = if (n == 0) "Keine passenden EPG-Daten gefunden." else ""
        } catch (e: Throwable) { epgError = "EPG: " + Net.msg(e) }
        status = ""; redraw()
    }
    fun refreshEpgAsync(d: ServerData) = loader.execute { refreshEpg(d, true) }

    fun delete(s: Server) {
        val was = active === s
        servers.remove(s); saveServers(); cacheFile(s).delete(); loader.execute { try { epg.clear(s) } catch (e: Exception) { } }
        Local.uploadFile(s.id).delete(); sp.edit().remove("fsig.${s.id}").remove("fav.${s.id}").remove("hide.${s.id}").remove("order.${s.id}").remove("hidem.${s.id}").remove("known.${s.id}").remove("cord.${s.id}").remove("chide.${s.id}").remove("own.${s.id}").remove("cin.${s.id}").remove("cout.${s.id}").remove("hides.${s.id}").remove("cont.${s.id}").remove("last.${s.id}").apply()
        if (was) data = null
    }

    // --- Bilder (Picons, Cover)
    private val mem = object : LruCache<String, Bitmap>(24 * 1024 * 1024) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount }
    private val wait = HashSet<String>(); private val bad = HashSet<String>()
    private val imgPool = ThreadPoolExecutor(3, 3, 1, TimeUnit.MINUTES, object : LinkedBlockingDeque<Runnable>(60) {
        override fun offer(e: Runnable) = offerFirst(e)
        override fun poll(): Runnable? = pollFirst()
    }, ThreadPoolExecutor.DiscardPolicy())

    fun image(url: String, px: Int): Bitmap? {
        if (!url.startsWith("http")) return null
        val k = "$px|$url"; mem.get(k)?.let { return it }
        synchronized(wait) { if (k in bad || !wait.add(k)) return null }
        val before = imgPool.queue.size
        imgPool.execute {
            var b: Bitmap? = null
            try {
                val dir = File(ctx.cacheDir, "img").apply { mkdirs() }
                val f = File(dir, Integer.toHexString(url.hashCode()) + "-" + url.length)
                if (!f.exists()) { val by = Net.open(url, "", 15000).use { i -> val o = ByteArrayOutputStream(); val buf = ByteArray(16384); while (true) { val n = i.read(buf); if (n < 0) break; o.write(buf, 0, n); if (o.size() > 6_000_000) throw IOException() }; o.toByteArray() }
                    val t = File(dir, f.name + ".t${Thread.currentThread().id}"); t.writeBytes(by); t.renameTo(f) }
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
                var q = 1; while (maxOf(o.outWidth, o.outHeight) / (q * 2) >= px) q *= 2
                b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = q })
            } catch (e: Throwable) { }
            synchronized(wait) { wait.remove(k); if (b == null) bad.add(k) }
            if (b != null) { mem.put(k, b); redraw() }
        }
        if (before >= 58) synchronized(wait) { wait.clear() }
        return null
    }
    fun trimImages() = io.execute { val f = File(ctx.cacheDir, "img").listFiles() ?: return@execute
        var sum = f.sumOf { it.length() }; if (sum > 120_000_000) f.sortedBy { it.lastModified() }.forEach { if (sum > 80_000_000) { sum -= it.length(); it.delete() } } }
}
