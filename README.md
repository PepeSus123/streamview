# StreamView by PepeSus

IPTV-Player für Fire TV Cube und Fire TV Stick, zum Bedienen wie ein Enigma2-Receiver. Optisch angelehnt an den Skin KravenHD.

> **StreamView enthält keine Sender, Filme oder Zugangsdaten.** Du brauchst einen eigenen, legalen Zugang (Xtream oder M3U).

![Kanalliste](docs/kanalliste.png)

## Was die App kann

- **Mehrere Server** (Xtream-Zugang oder M3U-Link), umschaltbar in der Kanalliste
- **Kanalliste** mit Mini-TV, laufender Sendung, Restzeit und Picons
- **Bouquets** einzeln oder gemeinsam ausblenden und sortieren, eigene **Favoriten**
- **EPG** je Sender und als Multi-EPG
- **Archiv**, wenn der Anbieter es unterstützt
- **Filme und Serien** mit Cover, Suche und Weiterschauen
- **Suche über alles:** Sender, EPG, Filme und Serien
- **Ausweichquelle:** Hängt ein Sender, läuft er in anderer Qualität oder von einem anderen deiner Server weiter
- **Sichern und übertragen**, auch direkt von einem Fire TV zum nächsten
- **Einrichtung am Handy** über QR-Code
- **Updates** direkt in der App

## Läuft auf

- Fire TV Cube und Fire TV Sticks mit **Fire OS**
- anderen Android-TV-Geräten ab Android 5.1 (nicht getestet)

**Nicht** auf Sticks mit **Vega OS**, zum Beispiel dem Fire TV Stick 4K Select. Dort lassen sich keine Android-Apps installieren.

## Installieren

1. Auf dem Fire TV die kostenlose App **Downloader** aus dem Amazon-Appstore installieren.
2. Dem Downloader erlauben, Apps zu installieren: **Einstellungen → Mein Fire TV → Entwickleroptionen → Unbekannte Apps installieren → Downloader**.
   Fehlen die Entwickleroptionen? Unter **Mein Fire TV → Info** siebenmal auf den Gerätenamen drücken.
3. Im Downloader diese Adresse eingeben:

   ```
   github.com/PepeSus123/streamview/releases/latest
   ```

4. Die Datei `StreamView-….apk` auswählen, laden und **Installieren** drücken.

## Einrichten

Beim ersten Start zeigt StreamView einen QR-Code. Mit dem Handy scannen (gleiches WLAN), Zugangsdaten eintippen, fertig. Alternativ geht es direkt am Fernseher.

Weitere Server: **☰ → Server verwalten**.

## Bedienung

### Beim Fernsehen

| Taste | Funktion |
|---|---|
| OK, hoch, runter | Kanalliste |
| Links, rechts | Umschalten |
| OK lang | Infobar, nochmal für Details |
| ⏪ | EPG und Archiv |
| ⏩ | Multi-EPG |
| ⏯ | Pause |
| ☰ | Hauptmenü |
| Zurück lang | Vorheriger Sender |

### In der Kanalliste

| Taste | Funktion |
|---|---|
| Links | Bouquets, nochmal links: Server |
| Rechts | EPG des Senders |
| OK | Umschalten |
| ⏯ | Favorit hinzufügen oder entfernen |
| ⏪ ⏩ | Seitenweise blättern |
| ☰ | Menü: Suche, Multi-EPG und mehr |

Bei den Bouquets markiert **⏯** mehrere (gedrückt halten markiert fortlaufend), **☰** öffnet dann das Menü zum Ausblenden und Verschieben. Unten am Bildschirm steht immer, welche Taste was macht.

### Im Archiv und bei Filmen

Links und rechts spulen 10 Sekunden zurück und 30 Sekunden vor, ⏪ ⏩ je eine Minute. Gedrückt halten spult schneller.

## Updates

StreamView sucht einmal am Tag beim Start nach neuen Versionen und fragt, bevor etwas installiert wird. Von Hand: **☰ → Nach Updates suchen**. Beim ersten Mal möchte Fire OS wissen, ob StreamView Apps installieren darf.

## Suche

**☰ → Überall suchen** findet einen Begriff in Sendern, EPG, Filmen und Serien. Links und rechts wechseln den Bereich. Gesucht wird auf dem aktiven Server, Ausgeblendetes bleibt außen vor.

## Wenn ein Sender hängt

Kommt etwa 15 Sekunden lang kein Bild oder meldet der Server einen Fehler, sucht StreamView denselben Sender in anderer Qualität oder auf deinen anderen Servern. In den Einstellungen lässt sich das auf „Nachfragen“ oder „Aus“ stellen. Von Hand geht es über **☰ → Andere Quelle für diesen Sender**.

## Sichern und übertragen

**☰ → Sichern und übertragen** zeigt einen QR-Code. Damit lädst du am Handy oder PC eine Sicherung herunter oder spielst sie ein. Enthalten sind Server, Favoriten, Bouquets und Einstellungen.

**Auf ein zweites Fire TV:** Am ersten Gerät diese Seite offen lassen. Am zweiten „Alles von einem anderen Fire TV holen“ wählen und die Adresse und PIN vom ersten Gerät eingeben.

Die Sicherung enthält deine Zugangsdaten. Gib sie nicht weiter.

## Sender aktuell halten

Unter **Einstellungen** legst du getrennt fest, wie oft Sender und EPG geladen werden: von „Bei jedem Start“ bis „Nur von Hand“. Favoriten, Reihenfolge und ausgeblendete Bouquets bleiben dabei erhalten. Neue Bouquets kommen dazu oder bleiben auf Wunsch gleich ausgeblendet.

## Häufige Fragen

**Laufschriften ruckeln.** Einstellungen → Bildrate → 50 Hz.

**Der Stream stockt.** Einstellungen → Puffer → Groß. Beim Xtream-Zugang hilft manchmal das Stream-Format HLS: Server verwalten → Bearbeiten.

**Umschalten dauert zu lange.** Einstellungen → Puffer → Klein.

**Das EPG ist um Stunden verschoben.** Server verwalten → Bearbeiten → EPG-Zeitversatz.

**„Zugriff verweigert“.** Meist sind zu viele Geräte gleichzeitig mit dem Zugang verbunden.

## Datenschutz

Zugangsdaten bleiben auf dem Gerät. StreamView verbindet sich nur mit deinen eingetragenen Servern, den dort verlinkten Bildern und EPG-Adressen sowie mit GitHub für Updates. Keine Werbung, keine Statistik.

## Bilder

| Bouquets | Multi-EPG |
|---|---|
| ![Bouquets](docs/bouquets.png) | ![Multi-EPG](docs/multi-epg.png) |

| EPG und Archiv | Filme |
|---|---|
| ![EPG](docs/epg.png) | ![Filme](docs/filme.png) |

Alle Sender und Filme auf den Bildern sind erfunden.

## Selbst bauen

JDK 17 oder neuer, Gradle 8.14 und Android SDK 35, dann:

```
gradle :app:assembleRelease
```

Ohne eigene `keystore.properties` wird mit dem Debug-Schlüssel signiert. So gebaute Versionen lassen sich nicht über die offizielle installieren.

## Lizenz

StreamView steht unter der [GNU GPL Version 3](LICENSE).

Verwendet werden unter anderem AndroidX Media3 (Apache 2.0), der FFmpeg-Decoder von [Jellyfin](https://github.com/jellyfin/jellyfin-androidx-media) (GPL 3.0), ZXing (Apache 2.0) und die Schrift Open Sans (SIL Open Font License 1.1).

StreamView ist ein privates Projekt und hat keine Verbindung zu Amazon, TiviMate, OpenATV oder den Entwicklern von KravenHD.
