# StreamView by PepeSus

IPTV-Player für Fire TV Cube, Fire TV Stick, Android-TV-Boxen und Samsung-Fernseher, zum Bedienen wie ein Enigma2-Receiver. Optisch angelehnt an den Skin KravenHD.

> **StreamView enthält keine Sender, Filme oder Zugangsdaten.** Du brauchst einen eigenen, legalen Zugang (Xtream oder M3U).

![Kanalliste](docs/kanalliste.png)

## Was die App kann

- **Mehrere Server** (Xtream-Zugang, M3U-Link oder M3U-Datei), umschaltbar in der Kanalliste
- **Kanalliste** mit Mini-TV, laufender Sendung, Restzeit und Picons
- **Bouquets** und einzelne **Sender** verschieben und ausblenden, auch mehrere auf einmal, dazu eigene **Favoriten** und **eigene Bouquets**
- **EPG** je Sender und als Multi-EPG
- **Archiv**, wenn der Anbieter es unterstützt
- **Filme und Serien** mit Cover, Suche und Weiterschauen
- **Suche über alles:** Sender, EPG, Filme und Serien
- **Ausweichquelle:** Hängt ein Sender, läuft er in anderer Qualität oder von einem anderen deiner Server weiter
- **Sichern und übertragen**, auch direkt von einem Fire TV zum nächsten
- **Einrichtung am Handy** über QR-Code
- **Updates** direkt in der App

Die Samsung-Version kann noch nicht alles davon, siehe [Samsung-Fernseher](#samsung-fernseher).

## Läuft auf

- Fire TV Cube und Fire TV Sticks mit **Fire OS**
- Samsung-Fernsehern mit Tizen ab Baujahr 2017, getestet auf dem UE55MU7079
- anderen Android-TV-Geräten ab Android 5.1, getestet auf einer G1-Box

**Nicht** auf Sticks mit **Vega OS**, zum Beispiel dem Fire TV Stick 4K Select. Dort lassen sich keine Android-Apps installieren.

## Installieren auf Fire TV und Android TV

1. Auf dem Fire TV die kostenlose App **Downloader** aus dem Amazon-Appstore installieren.
2. Dem Downloader erlauben, Apps zu installieren: **Einstellungen → Mein Fire TV → Entwickleroptionen → Unbekannte Apps installieren → Downloader**.
   Fehlen die Entwickleroptionen? Unter **Mein Fire TV → Info** siebenmal auf den Gerätenamen drücken.
3. Im Downloader den Code **1758767** eingeben. Er lädt immer die neueste Version.
4. **Installieren** drücken.

Ohne Code geht es auch über `github.com/PepeSus123/streamview/releases/latest`. Dort die Datei `StreamView.apk` auswählen.

## Einrichten

Beim ersten Start zeigt StreamView einen QR-Code. Mit dem Handy scannen (gleiches WLAN), Zugangsdaten eintippen, fertig. Alternativ geht es direkt am Fernseher.

Weitere Server: **☰ → Server verwalten**.

### Eigene M3U-Datei

- **Vom Gerät oder USB-Stick:** „M3U-Datei vom Gerät oder USB-Stick wählen“ und den Zugriff einmal erlauben. StreamView findet Listen meist von selbst und liest die Datei neu ein, sobald sie sich ändert.
- **Per Handy oder PC:** QR-Code scannen und „M3U-Datei hochladen“. Mit demselben Namen ersetzt du die Liste später.

Favoriten, Reihenfolge und eigene Bouquets bleiben dabei erhalten. Ab Android 11 zeigen manche Geräte nur Dateien mit der Endung `.m3u` oder `.m3u8` an.

## Bedienung

**Fernbedienung ohne ☰-Taste?** Dann übernimmt in Listen langes Drücken auf OK. Das Hauptmenü kommt beim Fernsehen mit Zurück.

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
| ☰ | Menü: Sender verschieben und ausblenden, Suche, Multi-EPG |

**Sender ordnen:** ☰ → „Sender verschieben, markieren, ausblenden“. Das geht in jedem Bouquet und in den Favoriten. Die Programmnummern richten sich nach deiner Reihenfolge, neue Sender kommen ans Ende.

**Eigene Bouquets:** In der Bouquet-Spalte ☰ → „Neues Bouquet anlegen“. Sender kommen über „In anderes Bouquet kopieren“ oder „… verschieben“ hinein, einzeln oder mehrere markiert. Die Bouquets vom Anbieter kannst du danach ausblenden, deine eigenen Sender bleiben sichtbar. Verschobene Sender lassen sich jederzeit zurücklegen.

Bei den Bouquets markiert **⏯** mehrere (gedrückt halten markiert fortlaufend), **☰** öffnet dann das Menü zum Ausblenden und Verschieben. Unten am Bildschirm steht immer, welche Taste was macht.

### Im Archiv und bei Filmen

Links und rechts spulen 10 Sekunden zurück und 30 Sekunden vor, ⏪ ⏩ je eine Minute. Gedrückt halten spult schneller.

## Updates

StreamView sucht einmal am Tag beim Start oder beim Zurückkehren in die App nach neuen Versionen und fragt, bevor etwas installiert wird. Von Hand: **☰ → Nach Updates suchen**. Beim ersten Mal möchte Fire OS wissen, ob StreamView Apps installieren darf.

## Suche

**☰ → Überall suchen** findet einen Begriff in Sendern, EPG, Filmen und Serien. Links und rechts wechseln den Bereich. Gesucht wird auf dem aktiven Server, Ausgeblendetes bleibt außen vor.

## Wenn ein Sender hängt

Kommt etwa 15 Sekunden lang kein Bild oder meldet der Server einen Fehler, sucht StreamView denselben Sender in anderer Qualität oder auf deinen anderen Servern. In den Einstellungen lässt sich das auf „Nachfragen“ oder „Aus“ stellen. Von Hand geht es über **☰ → Andere Quelle für diesen Sender**.

## Sichern und übertragen

**☰ → Sichern und übertragen** zeigt einen QR-Code. Damit lädst du am Handy oder PC eine Sicherung herunter oder spielst sie ein. Enthalten sind Server, Favoriten, Bouquets und Einstellungen.

**Auf ein zweites Fire TV:** Am ersten Gerät diese Seite offen lassen. Am zweiten „Alles von einem anderen Fire TV holen“ wählen und die Adresse und PIN vom ersten Gerät eingeben.

Die Sicherung enthält deine Zugangsdaten. Gib sie nicht weiter.

## Sender aktuell halten

Unter **Einstellungen** legst du getrennt fest, wie oft Sender und EPG geladen werden: von „Bei jedem Start“ bis „Nur von Hand“. Favoriten, Reihenfolge und Ausgeblendetes bleiben dabei erhalten. Neue Bouquets kommen dazu oder bleiben auf Wunsch gleich ausgeblendet.

## Samsung-Fernseher

Die Datei heißt `StreamView-Samsung.wgt` und liegt bei den [Releases](https://github.com/PepeSus123/streamview/releases/latest). Per USB-Stick lässt sie sich nicht installieren, du brauchst einmal einen PC im selben Netz.

1. Am PC [Apps2Samsung](https://github.com/Apps2Samsung/Apps2Samsung/releases) installieren.
2. Am Fernseher **Apps** öffnen und `12345` eingeben. Ohne Zifferntasten erst `123` drücken, dann am Bildschirm tippen.
3. **Developer Mode** einschalten, die IP-Adresse des PCs eintragen und den Fernseher neu starten.
4. In Apps2Samsung den Fernseher und dann die `.wgt`-Datei auswählen und installieren. Je nach Modell ist einmal eine Anmeldung mit einem Samsung-Konto nötig.

**Kann:** Xtream-Zugang, M3U-Link (ohne EPG), mehrere Server, Bouquets, eigene Bouquets, Favoriten, Sender verschieben und ausblenden, Mini-TV, EPG je Sender, Filme und Serien mit Weiterschauen.

**Kann noch nicht:** EPG bei M3U, lokale M3U-Dateien, Archiv, Multi-EPG, Ausweichquelle, Suche über alles, Sichern und Übertragen.

| Taste | Funktion |
|---|---|
| OK, hoch, runter | Kanalliste |
| CH | Umschalten |
| OK lang | Infobar, in Listen das Menü |
| ⏯ | Pause, in der Liste Favorit |
| Zurück | Hauptmenü |

**Updates:** Die App meldet neue Versionen. Installiert werden sie wieder mit Apps2Samsung, am besten vom selben PC und mit demselben Samsung-Konto.

**Störbild im Mini-TV?** Hauptmenü → Mini-TV und eine andere Variante wählen. Bei anderen Problemen hilft ein Foto von Hauptmenü → Testprotokoll. Zugangsdaten stehen dort nicht.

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

Die Samsung-Datei baut `sh samsung/paket.sh`.

Ohne eigene `keystore.properties` wird mit dem Debug-Schlüssel signiert. So gebaute Versionen lassen sich nicht über die offizielle installieren.

## Lizenz

StreamView steht unter der [GNU GPL Version 3](LICENSE).

Verwendet werden unter anderem AndroidX Media3 (Apache 2.0), der FFmpeg-Decoder von [Jellyfin](https://github.com/jellyfin/jellyfin-androidx-media) (GPL 3.0), ZXing (Apache 2.0) und die Schrift Open Sans (SIL Open Font License 1.1).

StreamView ist ein privates Projekt und hat keine Verbindung zu Amazon, Samsung, Apps2Samsung, TiviMate, OpenATV oder den Entwicklern von KravenHD.
