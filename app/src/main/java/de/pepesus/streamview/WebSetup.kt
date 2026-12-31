package de.pepesus.streamview

import java.net.*
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Kleiner Webserver, der nur laeuft, solange die Einrichtungsseite offen ist. */
class WebSetup(private val add: (Server, (String?) -> Unit) -> Unit) {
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
        val req = line().split(" "); if (req.size < 2) return; var len = 0; var n = 0
        while (n++ < 100) { val h = line(); if (h.isEmpty()) break; if (h.startsWith("content-length:", true)) len = h.substringAfter(":").trim().toIntOrNull() ?: 0 }
        val u = req[1]
        if (req[0] == "POST" && u.startsWith("/add")) {
            if (len !in 1..65536) return; val b = ByteArray(len); var p = 0; while (p < len) { val r = i.read(b, p, len - p); if (r < 0) break; p += r }
            val f = form(String(b, 0, p)); fun v(k: String) = f[k]?.trim() ?: ""
            if (wrong >= 10) { send(c, page("Zu viele falsche PINs. Bitte die Seite am Fernseher schließen und neu öffnen.", f)); return }
            if (v("pin") != pin) { wrong++; send(c, page("Die PIN stimmt nicht. Sie steht am Fernseher.", f)); return }
            if (v("url").isEmpty()) { send(c, page("Die Adresse fehlt.", f)); return }
            val s = Server(UUID.randomUUID().toString().take(8), v("name"), if (v("type") == "m3u") "m3u" else "xtream", v("url"), v("user"), v("pass"), v("epg"), v("ua"))
            var e: String? = "Zeitüberschreitung bei der Prüfung."; val l = CountDownLatch(1); add(s) { e = it; l.countDown() }; l.await(60, TimeUnit.SECONDS)
            send(c, if (e == null) page(null, f, true) else page(e, f)) }
        else if (req[0] == "GET" && (u == "/" || u.startsWith("/?"))) send(c, page(null, form(u.substringAfter("?", ""))))
        else c.getOutputStream().write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
    }
    private fun form(t: String) = t.split("&").filter { it.contains("=") }.associate { try { URLDecoder.decode(it.substringBefore("="), "UTF-8") to URLDecoder.decode(it.substringAfter("="), "UTF-8") } catch (e: Exception) { "" to "" } }
    private fun send(c: Socket, h: String) { val b = h.toByteArray(); c.getOutputStream().run { write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(b); flush() } }
    private fun esc(s: String?) = (s ?: "").replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;")
    private fun page(err: String?, f: Map<String, String>, ok: Boolean = false): String {
        val m = f["type"] == "m3u"; fun inp(l: String, n: String, ph: String = "", t: String = "text", cls: String = "") = "<label class=\"$cls\">$l<input name=\"$n\" type=\"$t\" placeholder=\"$ph\" value=\"${esc(if (n == "pass") "" else f[n])}\" autocapitalize=\"off\" autocorrect=\"off\" autocomplete=\"off\"></label>"
        return """<!DOCTYPE html><html lang="de"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>StreamView einrichten</title><style>
*{box-sizing:border-box}body{margin:0;background:linear-gradient(#00004b,#000 160px) no-repeat #000;color:#fff;font:17px/1.45 system-ui,sans-serif}main{max-width:520px;margin:auto;padding:22px 18px 50px}h1{color:#f0a30a;font-size:26px;margin:0 0 14px}
label{display:block;margin:14px 0 0;color:#ccc;font-size:15px}input{display:block;width:100%;margin-top:4px;padding:12px;font-size:17px;color:#fff;background:#141420;border:1px solid #444;border-radius:4px}input:focus{outline:2px solid #0050ef}
.t{display:flex;gap:8px}.t label{flex:1;margin:0;text-align:center;border:1px solid #444;border-radius:4px;padding:11px;color:#fff}.t input{display:none}.t label:has(:checked){background:#0050ef;border-color:#0050ef}form:has([value=m3u]:checked) .x{display:none}
button{width:100%;margin-top:22px;padding:14px;font-size:18px;color:#fff;background:#0050ef;border:0;border-radius:4px}.e{border-left:4px solid #e02020;padding:8px 12px;background:#200}.o{border-left:4px solid #20c020;padding:8px 12px;background:#020}</style><main><h1>StreamView einrichten</h1><p style="margin:-12px 0 18px;color:#999">by PepeSus</p>""" +
            (if (ok) "<p class=o>Fertig! Der Server ist am Fernseher eingerichtet. Diese Seite kannst du schließen.</p>" else (if (err != null) "<p class=e>${esc(err)}</p>" else "") +
            "<form method=post action=/add><div class=t><label><input type=radio name=type value=xtream ${if (!m) "checked" else ""}>Xtream-Zugang</label><label><input type=radio name=type value=m3u ${if (m) "checked" else ""}>M3U-Link</label></div>" +
            inp("Name", "name", "z. B. Wohnzimmer") + inp("Adresse", "url", "http://beispiel.de:8080") + inp("Benutzername", "user", cls = "x") + inp("Passwort", "pass", t = "password", cls = "x") + inp("EPG-Adresse (optional)", "epg") + inp("User-Agent (optional)", "ua") + inp("PIN vom Fernseher", "pin", t = "tel") +
            "<button>Prüfen und speichern</button></form>") + "</main></html>"
    }
}
