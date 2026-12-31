package de.pepesus.streamview

import java.io.*
import java.net.*
import java.util.zip.GZIPInputStream

class NetException(msg: String) : IOException(msg)

object Net {
    const val UA = "StreamView/0.1 (Fire TV)"

    fun open(url: String, ua: String = "", readTimeout: Int = 60000): InputStream {
        var u = try { URL(url.trim()) } catch (e: Exception) { throw NetException("Die Adresse ist ungültig.") }
        repeat(7) {
            if (u.protocol != "http" && u.protocol != "https") throw NetException("Nur http- und https-Adressen sind möglich.")
            val c = u.openConnection() as HttpURLConnection
            c.connectTimeout = 15000; c.readTimeout = readTimeout; c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", ua.ifBlank { UA })
            val code = try { c.responseCode } catch (e: UnknownHostException) { throw NetException("Server nicht gefunden (Adresse oder Internet prüfen).")
            } catch (e: SocketTimeoutException) { throw NetException("Der Server antwortet nicht.")
            } catch (e: ConnectException) { throw NetException("Keine Verbindung zum Server (Port richtig?).") }
            if (code in 300..399) {
                val l = c.getHeaderField("Location") ?: throw NetException("Fehlerhafte Weiterleitung vom Server.")
                u = URL(u, l); c.disconnect(); return@repeat
            }
            if (code == 401 || code == 403) throw NetException("Zugriff verweigert (HTTP $code). Zugangsdaten prüfen.")
            if (code !in 200..299) throw NetException("Der Server meldet Fehler $code.")
            val b = BufferedInputStream(c.inputStream, 65536)
            b.mark(4); val a = b.read(); val z = b.read(); b.reset()
            return if (a == 0x1f && z == 0x8b) BufferedInputStream(GZIPInputStream(b, 65536), 65536) else b
        }
        throw NetException("Zu viele Weiterleitungen.")
    }

    fun text(url: String, ua: String = "") = open(url, ua).use { it.readBytes().toString(Charsets.UTF_8) }

    /** Fehlertext fuer den Bildschirm; enthaelt nie Adressen oder Zugangsdaten. */
    fun msg(e: Throwable): String = when (e) {
        is NetException -> e.message!!
        is SocketTimeoutException -> "Der Server antwortet zu langsam."
        is IOException -> "Verbindung abgebrochen."
        is OutOfMemoryError -> "Die Liste ist zu groß für den Speicher."
        else -> "Die Antwort des Servers konnte nicht gelesen werden."
    }
}
