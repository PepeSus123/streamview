package de.pepesus.streamview

import java.net.*
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Kleiner Webserver, der nur laeuft, solange die Einrichtungsseite offen ist. */
class WebSetup(private val backup: Boolean, private val add: (Server, (String?) -> Unit) -> Unit, private val restore: (Core.BackupInfo) -> Unit) {
    val pin = "%06d".format(SecureRandom().nextInt(1_000_000)); var port = 0; private set
    private var ss: ServerSocket? = null; private var wrong = 0

    /** WLAN/LAN zuerst, damit kein VPN-Tunnel angezeigt wird. */
    fun ip(): String? = try { NetworkInterface.getNetworkInterfaces().asSequence().filter { it.isUp && !it.isLoopback }.sortedBy { if (it.name.startsWith("wlan") || it.name.startsWith("eth")) 0 else 1 }
        .flatMap { it.inetAddresses.asSequence() }.filterIsInstance<Inet4Address>().toList().let { l -> (l.firstOrNull { it.isSiteLocalAddress } ?: l.firstOrNull())?.hostAddress } } catch (e: Exception) { null }
    fun start(): String? { val ip = ip() ?: return null
        val s = try { ServerSocket(8765) } catch (e: Exception) { try { ServerSocket(0) } catch (x: Exception) { return null } }; ss = s; port = s.localPort
        Thread { while (!s.isClosed) try { val c = s.accept(); Thread { try { c.use { serve(it) } } catch (e: Exception) { } }.start() } catch (e: Exception) { break } }.apply { isDaemon = true }.start(); return ip }
    fun stop() { try { ss?.close() } catch (e: Exception) { }; ss = null }

    private fun serve(c: Socket) {
        c.soTimeout = 10000; val i = c.getInputStream().buffered()
        fun line(): String { val b = StringBuilder(); while (b.length < 8000) { val x = i.read(); if (x < 0 || x == 10) break; if (x != 13) b.append(x.toChar()) }; return b.toString() }
        val req = line().split(" "); if (req.size < 2) return; var len = 0; var n = 0; var hp = ""; var hn = ""
        while (n++ < 100) { val h = line(); if (h.isEmpty()) break; if (h.startsWith("content-length:", true)) len = h.substringAfter(":").trim().toIntOrNull() ?: 0; if (h.startsWith("x-pin:", true)) hp = h.substringAfter(":").trim(); if (h.startsWith("x-name:", true)) hn = h.substringAfter(":").trim() }
        val u = req[1]
        fun bytes(max: Int): ByteArray? { if (len !in 1..max) return null; val b = ByteArray(len); var p = 0; while (p < len) { val r = i.read(b, p, len - p); if (r < 0) break; p += r }; return if (p == len) b else b.copyOf(p) }
        fun body(max: Int): String? = bytes(max)?.let { String(it) }
        /** null = erlaubt, sonst Fehlertext */
        fun denied(x: String): String? = synchronized(this) { if (wrong >= 10) "Zu viele falsche PINs. Bitte die Seite am Fernseher schließen und neu öffnen." else if (x != pin) { wrong++; "Die PIN stimmt nicht. Sie steht am Fernseher." } else null }
        if (req[0] == "POST" && u == "/backup" && backup) {
            val f = if (hp.isEmpty()) form(body(4096) ?: "") else emptyMap(); val e = denied(hp.ifEmpty { f["pin"]?.trim() ?: "" })
            if (e != null) { if (hp.isEmpty()) send(c, page(e, f)) else raw(c, "403 Forbidden", "text/plain", e.toByteArray()) }
            else raw(c, "200 OK", "application/json", Core.backup().toByteArray(), "Content-Disposition: attachment; filename=\"StreamView-Sicherung-${java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())}.json\"\r\n") }
        else if (req[0] == "POST" && u == "/restore") {
            val e = denied(hp) ?: try { val t = body(20_000_000) ?: throw NetException("Die Datei ist leer oder zu groß."); val o = Core.inspect(t); restore(o); null } catch (x: Throwable) { Net.msg(x) }
            raw(c, if (e == null) "200 OK" else "400 Bad Request", "text/plain", (e ?: "Angekommen. Bitte jetzt am Fernseher bestätigen.").toByteArray()) }
        else if (req[0] == "POST" && u == "/list" && !backup) {
            var e = denied(hp); if (e != null && len < Local.MAX) { val b = ByteArray(65536); var p = 0; while (p < len) { val r = i.read(b, 0, minOf(b.size, len - p)); if (r < 0) break; p += r } }
            if (e == null) try { val b = bytes(Local.MAX) ?: throw NetException("Die Datei ist leer oder zu groß."); if (b.size < len) throw NetException("Die Übertragung wurde unterbrochen.")
                val t = Local.decode(b); val r = M3u.parse(t.byteInputStream()); if (r.channels.isEmpty() && r.vod.isEmpty()) throw NetException("In der Datei stehen keine Sender.")
                val name = try { URLDecoder.decode(hn, "UTF-8") } catch (x: Exception) { "" }.trim().take(60).ifEmpty { "Meine Liste" }
                // Gleicher Name ersetzt die vorhandene hochgeladene Liste, Favoriten und Bouquets bleiben
                val old = Core.servers.toList().firstOrNull { it.url.startsWith("upload:") && it.name.equals(name, true) }
                val s = if (old != null) Server.of(old.json()) else Server(UUID.randomUUID().toString().take(8), name, "m3u", "upload:$name")
                val f = Local.uploadFile(s.id); val tmp = java.io.File(f.path + ".tmp"); tmp.writeText(t); if (!tmp.renameTo(f)) throw NetException("Der Speicher auf dem Gerät ist voll.")
                e = "Zeitüberschreitung bei der Prüfung."; val l = CountDownLatch(1); add(s) { x -> e = x; l.countDown() }; l.await(60, TimeUnit.SECONDS)
                if (e == null) hn = "${r.channels.size} Sender" + (if (r.vod.isNotEmpty()) " und ${r.vod.size} Filme/Folgen" else "") + (if (old != null) " ersetzt" else " eingerichtet")
            } catch (x: Throwable) { e = Net.msg(x) }
            raw(c, if (e == null) "200 OK" else "400 Bad Request", "text/plain", (e ?: "Fertig! $hn. Diese Seite kannst du schließen.").toByteArray()) }
        else if (req[0] == "POST" && u.startsWith("/add") && !backup) {
            val f = form(body(65536) ?: return); fun v(k: String) = f[k]?.trim() ?: ""
            denied(v("pin"))?.let { send(c, page(it, f)); return }
            if (v("url").isEmpty()) { send(c, page("Die Adresse fehlt.", f)); return }
            val s = Server(UUID.randomUUID().toString().take(8), v("name"), if (v("type") == "m3u") "m3u" else "xtream", v("url"), v("user"), v("pass"), v("epg"), v("ua"))
            var e: String? = "Zeitüberschreitung bei der Prüfung."; val l = CountDownLatch(1); add(s) { e = it; l.countDown() }; l.await(60, TimeUnit.SECONDS)
            send(c, if (e == null) page(null, f, true) else page(e, f)) }
        else if (req[0] == "GET" && (u == "/" || u.startsWith("/?"))) send(c, page(null, form(u.substringAfter("?", ""))))
        else c.getOutputStream().write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
    }
    private fun form(t: String) = t.split("&").filter { it.contains("=") }.associate { try { URLDecoder.decode(it.substringBefore("="), "UTF-8") to URLDecoder.decode(it.substringAfter("="), "UTF-8") } catch (e: Exception) { "" to "" } }
    private fun raw(c: Socket, st: String, type: String, b: ByteArray, extra: String = "") = c.getOutputStream().run { write("HTTP/1.1 $st\r\nContent-Type: $type; charset=utf-8\r\nCache-Control: no-store\r\n${extra}Content-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(b); flush() }
    private fun send(c: Socket, h: String) { val b = h.toByteArray(); c.getOutputStream().run { write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(b); flush() } }
    private fun esc(s: String?) = (s ?: "").replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;")
    private fun page(err: String?, f: Map<String, String>, ok: Boolean = false): String {
        val m = f["type"] == "m3u"; fun inp(l: String, n: String, ph: String = "", t: String = "text", cls: String = "") = "<label class=\"$cls\">$l<input name=\"$n\" type=\"$t\" placeholder=\"$ph\" value=\"${esc(if (n == "pass") "" else f[n])}\" autocapitalize=\"off\" autocorrect=\"off\" autocomplete=\"off\"></label>"
        return """<!DOCTYPE html><html lang="de"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>StreamView einrichten</title><style>
*{box-sizing:border-box}body{margin:0;background:linear-gradient(#00004b,#000 160px) no-repeat #000;color:#fff;font:17px/1.45 system-ui,sans-serif}main{max-width:520px;margin:auto;padding:22px 18px 50px}h1{color:#f0a30a;font-size:26px;margin:0 0 14px}
label{display:block;margin:14px 0 0;color:#ccc;font-size:15px}input{display:block;width:100%;margin-top:4px;padding:12px;font-size:17px;color:#fff;background:#141420;border:1px solid #444;border-radius:4px}input:focus{outline:2px solid #0050ef}
.t{display:flex;gap:8px}.t label{flex:1;margin:0;text-align:center;border:1px solid #444;border-radius:4px;padding:11px;color:#fff}.t input{display:none}.t label:has(:checked){background:#0050ef;border-color:#0050ef}form:has([value=m3u]:checked) .x{display:none}
button{width:100%;margin-top:22px;padding:14px;font-size:18px;color:#fff;background:#0050ef;border:0;border-radius:4px}.e{border-left:4px solid #e02020;padding:8px 12px;background:#200}.o{border-left:4px solid #20c020;padding:8px 12px;background:#020}</style><main><h1>${if (backup) "StreamView sichern" else "StreamView einrichten"}</h1><p style="margin:-12px 0 18px;color:#999">by PepeSus</p>""" +
            (if (ok) "<p class=o>Fertig! Der Server ist am Fernseher eingerichtet. Diese Seite kannst du schließen.</p>" else (if (err != null) "<p class=e>${esc(err)}</p>" else "") +
            (if (backup) "<p>Die Datei enthält Server mit Zugangsdaten, Favoriten, Bouquets und Einstellungen. Bitte nicht weitergeben.</p><form method=post action=/backup>" + inp("PIN vom Fernseher", "pin", t = "tel") + "<button>Sicherung herunterladen</button></form>" else "<form method=post action=/add><div class=t><label><input type=radio name=type value=xtream ${if (!m) "checked" else ""}>Xtream-Zugang</label><label><input type=radio name=type value=m3u ${if (m) "checked" else ""}>M3U-Link</label></div>" +
            inp("Name", "name", "z. B. Wohnzimmer") + inp("Adresse", "url", "http://beispiel.de:8080") + inp("Benutzername", "user", cls = "x") + inp("Passwort", "pass", t = "password", cls = "x") + inp("EPG-Adresse (optional)", "epg") + inp("User-Agent (optional)", "ua") + inp("PIN vom Fernseher", "pin", t = "tel") +
            "<button>Prüfen und speichern</button></form>" + list(f)) + upload(f)) + "</main></html>"
    }
    private fun list(f: Map<String, String>) = """<hr style="margin:34px 0 20px;border:0;border-top:1px solid #333"><h2 style="font-size:20px;color:#f0a30a;margin:0">M3U-Datei hochladen</h2>
<p style="color:#999;font-size:15px;margin:6px 0 0">Für eine eigene Liste, die hier auf dem Handy oder PC liegt. Mit demselben Namen ersetzt du später eine hochgeladene Liste, Favoriten und Bouquets bleiben erhalten.</p>
<label>Datei<input type=file id=lf></label><label>Name<input id=ln autocomplete=off placeholder="Meine Liste"></label><label>PIN vom Fernseher<input id=lp type=tel value="${esc(f["pin"])}" autocomplete=off></label><button type=button id=lb>Hochladen</button><p id=lm></p>
<script>lf.onchange=()=>{if(lf.files[0]&&!ln.value)ln.value=lf.files[0].name.replace(/(\.(m3u8?|txt|gz))+$/i,'')};lb.onclick=async()=>{const d=lf.files[0];lm.className='';if(!d){lm.className='e';lm.textContent='Bitte erst eine Datei wählen.';return}
lm.textContent='Wird übertragen …';try{const x=await fetch('/list',{method:'POST',headers:{'X-Pin':lp.value.trim(),'X-Name':encodeURIComponent(ln.value.trim())},body:d});lm.className=x.ok?'o':'e';lm.textContent=await x.text()}catch(e){lm.className='e';lm.textContent='Keine Verbindung zum Fernseher.'}}</script>"""
    private fun upload(f: Map<String, String>) = """<hr style="margin:34px 0 20px;border:0;border-top:1px solid #333"><h2 style="font-size:20px;color:#f0a30a;margin:0">Sicherung einspielen</h2>
<label>Datei<input type=file id=b accept=".json,application/json,text/plain"></label>${if (backup) "" else "<label>PIN vom Fernseher<input id=q type=tel value=\"${esc(f["pin"])}\" autocomplete=off></label>"}<button type=button id=r>Einspielen</button><p id=m></p>
<script>r.onclick=async()=>{const d=b.files[0],p=document.getElementById('q')||document.querySelector('[name=pin]');m.className='';if(!d){m.className='e';m.textContent='Bitte erst eine Datei wählen.';return}
m.textContent='Wird übertragen …';try{const x=await fetch('/restore',{method:'POST',headers:{'X-Pin':p.value.trim()},body:await d.text()});m.className=x.ok?'o':'e';m.textContent=await x.text()}catch(e){m.className='e';m.textContent='Keine Verbindung zum Fernseher.'}}</script>"""

    companion object {
        /** Gegenstueck fuer die Uebertragung von Geraet zu Geraet. */
        fun fetch(address: String, pin: String): Core.BackupInfo {
            val h = address.trim().removePrefix("http://").trimEnd('/').let { if (it.contains(":")) it else "$it:8765" }
            val c = try { URL("http://$h/backup").openConnection(Proxy.NO_PROXY) as HttpURLConnection } catch (e: Exception) { throw NetException("Die Adresse ist ungültig.") }
            c.connectTimeout = 6000; c.readTimeout = 20000; c.requestMethod = "POST"; c.setRequestProperty("X-Pin", pin.trim()); c.doOutput = true; c.setFixedLengthStreamingMode(1)
            try { c.outputStream.use { it.write(32) }; val k = c.responseCode
                if (k == 403) throw NetException(c.errorStream?.reader()?.readText()?.take(200) ?: "Die PIN stimmt nicht.")
                if (k != 200) throw NetException("Am anderen Gerät muss „Sichern und übertragen“ geöffnet sein.")
                return Core.inspect(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
            } catch (e: NetException) { throw e } catch (e: Exception) { throw NetException("Das andere Gerät antwortet nicht. Ist dort „Sichern und übertragen“ geöffnet?") } finally { c.disconnect() }
        }
    }
}
