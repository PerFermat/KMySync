# KMySync

[English](README.md) · **Deutsch**

Eine mobile Ergänzung zu **[KMyMoney](https://kmymoney.org/)** (Android, Java). Erfasse Bargeld-Ausgaben,
-Einnahmen und Umbuchungen unterwegs direkt auf dem Smartphone oder einer Wear-OS-Uhr – und exportiere sie
nach KMyMoney, statt alles später von Hand nachzutragen.

> Offline-first · kein Konto, keine Werbung, kein Tracking · Open Source.

📖 Das vollständige Benutzerhandbuch beschreibt jede Funktion im Detail, mit Bildschirmfotos –
**[online lesen: kmysync.michaelspahr.de](https://kmysync.michaelspahr.de/)** oder als
**[PDF (Deutsch)](docs/Handbuch-KMySync-de.pdf)**.

<p>
  <img src="screenshots/de/Promo-Datenschutz.png" width="220">
  <img src="screenshots/de/Promo-Syncronisation.png" width="220">
  <img src="screenshots/de/Promo-Alias.png" width="220">
  <img src="screenshots/de/Promo-UhranlagemitAlias.png" width="220">
</p>

## Warum die App für KMyMoney-Nutzer interessant ist

- 📲 **Mobile Erweiterung für KMyMoney** – Bargeldausgaben unterwegs sofort erfassen
- 🔌 **Nahtlose KMyMoney-Integration** über `.kmy`-Dateien oder CSV-Import
- 🗂️ **Sync über einen gemeinsamen WebDAV- oder SMB-Ordner oder einen Ordner auf dem Gerät** – eigener Server, eigene Daten
- 🔒 **Ihr Server, Ihre Daten** – keine zusätzliche Cloud, kein Herstellerkonto
- ⌚ **Wear-OS-App mit Spracheingabe** – Ausgabe direkt vom Handgelenk sprechen
- ➗ **Splitbuchungen und Umbuchungen**, Kategorien, Orte/Bestände und Depot-Import
- 📈 **Auswertungen**: Verlauf je Konto, Kategorien-Kreisdiagramm, Budget (Ist/Soll), Depot-Rendite
- 🌍 **Mehrsprachig** – Deutsch, Englisch und Spanisch eingebaut, weitere Sprachen per Übersetzungs-Upload
- 👆 **Biometrische Sperre**, verschlüsselte Zugangsdaten, Backup & Wiederherstellung
- 🆓 **Keine Werbung. Open Source.**

## Screenshots

<p>
  <img src="screenshots/de/Kontobuchungen.png" width="140">
  <img src="screenshots/de/Kontenmenü.png" width="140">
  <img src="screenshots/de/Buchung Empfänger.png" width="140">
  <img src="screenshots/de/Buchungen Auswertung.png" width="140">
  <img src="screenshots/de/Kategorien Auswertung.png" width="140">
  <img src="screenshots/de/Budget.png" width="140">
  <img src="screenshots/de/Depot Auswertung.png" width="140">
  <img src="screenshots/de/Einstellungen_1.png" width="140">
</p>

## Download

Die aktuellen APKs findest du auf der **[Releases-Seite](../../releases/latest)**:

- **app-full-release.apk** – die Handy-App mit Wear-OS-Anbindung (Android 8 / API 26 und neuer)
- **app-foss-release.apk** – dieselbe Handy-App ohne Google Play Services (F-Droid-Variante)
- **wear-release.apk** – die Wear-OS-Uhren-App (gesprochene Ausgaben an die Handy-App). Nur nötig,
  wenn die Uhr die App nicht automatisch mit der Handy-Installation erhält; sonst separat auf die Uhr
  sideloaden.

Beide sind mit demselben Schlüssel signiert (Voraussetzung für die Wear-Data-Layer-Kopplung). Zum
Installieren „Unbekannte Quellen zulassen".

### Build-Flavors / F-Droid

Die Handy-App baut in zwei Varianten:

- **`full`** – mit der Wear-OS-Anbindung über Google Play Services (`./gradlew :app:assembleFullRelease`).
- **`foss`** – dieselbe App **ohne jegliches Google Play Services**
  (`./gradlew :app:assembleFossRelease`), gedacht für **F-Droid**. Alle Funktionen bleiben, nur die
  Wear-OS-Brücke fehlt.

Die Wear-OS-App (`:wear`) benötigt den Google Wear Data Layer und bleibt daher **GitHub-only**. Hinweise
zur F-Droid-Paketierung in [`fdroid/`](fdroid/).

## Funktionen im Überblick

Diese Liste nennt nur die Hauptfunktionen. Die genaue Bedienung, alle Feinheiten und Bildschirmfotos
stehen im **[Benutzerhandbuch](docs/Handbuch-KMySync-de.pdf)**.

- **Buchungen erfassen** – Ausgabe, Einnahme, Umbuchung, Splitbuchungen; eigene Rechentastatur im
  Betragsfeld.
- **Unterwegs ohne Tippen** – Spracheingabe („Frisör 20 €“) und stille Betrag-only-Erfassung: aus
  Standort und Betrag schlägt die App den Empfänger vor und füllt seine Kategorie vor. Empfänger lernt
  sie über Alias-Namen dazu.
- **Belege** – Foto oder PDF-Dokument je Buchung, mehrseitig, auch an einer Umbuchung. Fotos lassen
  sich zuschneiden und begradigen; alles wird in den Sync-Ordner hochgeladen. Die Belege einer
  gefilterten Auswahl lassen sich als ZIP-Datei mit sprechenden Namen ausgeben.
- **Liste & Filter** – Suche über Empfänger, Notiz und Kategorie, dazu Betrags-, Zeitraum- und
  Umkreisfilter; Rückgängig nach dem Löschen.
- **Konten ordnen** – Gliederung nach Kontenart, dazu frei vergebene Kontengruppen (auch aus der `.kmy`
  übernommene), freie Sortierung und Kontensuche.
- **Auswertungen** – Verlauf je Konto/Ort/gesamt, Kategorien-Kreisdiagramm, Budget (Ist/Soll) und
  geplante Buchungen als Vorschau.
- **Bestände & Depot** – mehrere Bargeld-Orte je Konto mit Kassensturz; Depot-Import mit Kurshistorie,
  Käufen, Verkäufen, Dividenden und Gewinn/Verlust.
- **Geplante Buchungen** – aus KMyMoney übernommen, einzeln buchbar oder überspringbar; die Regel
  wandert beim nächsten Export eine Periode weiter.
- **Synchronisierung** – Nextcloud/WebDAV/SMB oder ein lokaler Ordner, `.kmy`-Modus (direktes Lesen und Schreiben der
  KMyMoney-Datei) oder CSV; automatische Sicherung vor jedem Export. Nachträglich geänderte Buchungen
  werden in der Datei geändert statt doppelt angelegt. Die **Stichwörter** aus KMyMoney werden gelesen,
  bearbeitet, gefiltert und zurückgeschrieben. Eine von KMyMoney **mit GPG verschlüsselte** `.kmy` wird mit
  einem im Profil hinterlegten Schlüssel gelesen und an dieselben Empfänger zurückgeschrieben, eine mit
  **SQLCipher** verschlüsselte KMyMoney-Datenbank mit ihrem Passwort.
- **Wear OS** – gesprochene Ausgabe direkt vom Handgelenk, auch offline; die Uhr nimmt nur den Text auf,
  gebucht wird auf dem Handy. Offline erfaßtes wird nachgereicht, ohne Verlust und ohne Dopplung.
- **Sicherheit & Sicherung** – optionale biometrische Sperre, GPS standardmäßig aus, verschlüsselte
  Zugangsdaten; Sicherung von Daten und Einstellungen in eine (auf Wunsch verschlüsselte) Datei.
  Androids eigene Sicherung bleibt dabei außen vor: Buchungen, Belege und Zugangsdaten verlassen das
  Gerät nur dorthin, wohin der Nutzer sie selbst schickt. Beim Gerätewechsel ist deshalb die
  App-eigene Sicherung der Weg.
- **Darstellung & Sprache** – helles und dunkles Design, app-weite Schriftgröße, Deutsch, Englisch und
  Spanisch eingebaut, weitere Sprachen per Übersetzungsdatei. Das Datumsformat folgt der gewählten
  Sprache und, wenn diese zur Gerätesprache passt, dessen Land (`en-US` → `MM/dd/yyyy`, `en-GB` →
  `dd/MM/yyyy`); der CSV-Export bleibt davon unberührt.

## CSV-Format (Export)

Spaltentrenner (`;` oder `,`) und Dezimaltrennzeichen (Komma oder Punkt) folgen den Einstellungen, Datum
`TT.MM.JJJJ`, UTF-8, CRLF. Eine Kategorie je Zeile – Splitbuchungen gibt es nur im .kmy-Modus; im CSV-Weg lassen sie sich nicht anlegen. Der Import ist
sprachunabhängig: Er liest KMyMoney-Ledger-Exporte in jeder Sprache (Deutsch, Englisch, …) und
re-importiert den App-eigenen Export.

```
Datum;Empfänger;Konto;Typ;Betrag;Notiz;Kategorie
29.06.2026;Metzgerei;Bargeld;Ausgabe;-7,30;Mittagessen;Lebensmittel
```

## Technik

**Rahmen.** Reines Java 17, kein Kotlin. Gradle 8.9 / AGP 8.7.3, `compileSdk` und `targetSdk` 34,
`minSdk 26` (`:app`) bzw. `minSdk 30` (`:wear`). Zwei Module: `:app` (Handy, rund 180 Quelldateien) und
`:wear` (Uhr, rund 15). Kein Dependency-Injection-Rahmenwerk, keine Reflexion auf App-Code, keine
Analyse-, Absturz- oder Werbe-Bibliothek.

**Aufbau.** Die Pakete unter `de.spahr.ausgaben` schneiden nach Aufgabe: `db` (Room und Rechenlogik),
`export` (KMyMoney und CSV), `net` (WebDAV/SMB/lokaler Ordner), `receipt` (Belege), `voice` (Sprach-Erfassung),
`location`, `security`, `settings`, `backup`, `i18n`, `notify`, `widget`, `wear` und `ui`.

**Datenhaltung.** [Room](https://developer.android.com/training/data-storage/room) über SQLite,
Datenbankfassung 59 mit lückenloser Migrationskette – ein Update behält den Bestand, ein
Neuinstallieren ist nie nötig. Das Schema liegt unter `app/schemas/` im Quelltext, und ein Test spielt
die gesamte Kette gegen Rooms eigene Prüfung durch. Beträge liegen durchgehend als `long` in Cent, nie
als Fließkommazahl, jeweils in der Währung ihres Kontos; Summen über mehrere Konten rechnen
Fremdwährungskonten zum Kurs des Buchungstags um.

**Hintergrundarbeit.** Datenbankzugriffe laufen über den Executor von `Repository`; Netz-, Datei- und
Importarbeit bewusst daneben in eigenen Fäden, damit ein hängender Server nicht jede Abfrage der App
mitblockiert. Der Rückweg auf den Bedienfaden führt in beiden Fällen über **eine** Stelle – `Ui.post`
bzw. `LocalizedActivity.post` –, die vorher prüft, ob es die Maske überhaupt noch gibt. Ein Test
verhindert, dass irgendwo wieder roh `runOnUiThread` geschrieben wird.

**KMyMoney.** Die `.kmy`-Datei ist gzip-gepacktes XML und wird direkt gelesen **und geschrieben** –
samt Splits, Umbuchungen, Depot und geplanten Buchungen. Geschrieben wird in den vorhandenen Baum
hinein (gleiche Transaktions-Kennungen an gleicher Stelle), damit KMyMoney die Datei unverändert
weiterverwendet; vor jedem Schreiben legt die App eine Sicherung an. Wird eine bereits uebertragene
Buchung geaendert, bleiben die dateiseitigen Angaben stehen, die die App nicht fuehrt (Abgleich-Status,
Aktion, Bankimport). Zurückgeschrieben wird nie über die
vorhandene Datei: `SafeReplace` legt den neuen Stand vollständig als Zwischendatei ab und läßt ihn den
Server anschließend an deren Stelle setzen (WebDAV `MOVE` bzw. SMB-`rename`, serverseitig unteilbar) –
bricht die Übertragung ab, bleibt die `.kmy` unverändert lesbar.

**Prüfbarkeit.** Alles, was rechnet oder entscheidet, steckt in reinen Klassen **ohne Android** –
`PayeeAmounts`, `PayeeCategories`, `AccountScope`, `BudgetMath`, `RadiusFilter`, `EditStatus`,
`NoteReceipt` und andere. Sie sind mit JUnit 4 ohne Emulator und ohne Mocks prüfbar; derzeit laufen
**1.947 Unit-Tests**, darunter Prüfungen gegen echte `.kmy`-Dateien (dafür Robolectric, das im APK nicht
landet).

**Belege.** Fotos und PDFs liegen app-privat und werden im Hintergrund nach `Belege/<Jahr>/` neben der
KMyMoney-Datei hochgeladen. Der Verweis darauf steht als Kürzel in der Buchungsnotiz und übersteht
damit Export und Neu-Import; ein PDF reicht die App über einen `FileProvider` an den Betrachter des
Geräts weiter. Wird ein Beleg geöffnet, der nicht auf dem Handy liegt, zeigt die App *„Wird geladen –
bitte warten"* und lädt ihn im Hintergrund nach (`Net.isOnline` plus gedeckelter Wiederholung in
`ReceiptSync.ensureLocalWaiting`); eine Fehlermeldung kommt nur ohne Verbindung. Bleibt er trotz
Verbindung unauffindbar, bietet die App an, den verwaisten Verweis zu entfernen, und setzt die Buchung
dabei auf „bearbeitet".

**Server-Passwort.** Es liegt in einer app-privaten Datei, jeder Wert als `Base64(IV ‖ Chiffrat)` mit
AES-256/GCM; der Schlüssel entsteht im Android-Keystore und verlässt ihn nie (`SecretStore`). Kommt
der Keystore nicht zustande, fällt die App hörbar zurück statt still zu scheitern – die betroffene
Maske sagt es.

**Größe.** Der Release-Build läuft durch R8 mit `shrinkResources`; das foss-APK ist dadurch rund
6,5 statt 13,3 MB. Die Keep-Regeln in `app/proguard-rules.pro` sind einzeln begründet, und jede
stammt aus einem echten Fehlschlag, nicht aus Vorsicht.

**Varianten.** Google Play Services stecken ausschließlich im `full`-Flavor unter `app/src/full/`; der
`foss`-Flavor enthält davon keine einzige Zeile. Handy- und Uhren-App brauchen dieselbe
`applicationId` **und** dieselbe Signatur, sonst findet der Data Layer sie nicht.

**Fremde Bibliotheken.** [Room](https://developer.android.com/training/data-storage/room), OkHttp
(WebDAV), [smbj](https://github.com/hierynomus/smbj) mit BouncyCastle (SMB2/3),
[MPAndroidChart](https://github.com/PhilJay/MPAndroidChart) – als Quellcode-Submodul, weil F-Droid
JitPack nicht zuläßt –, [osmdroid](https://github.com/osmdroid/osmdroid) (Karten-Auswahl ohne
API-Schlüssel; lädt ihre Kacheln von OpenStreetMap, nur wenn die Karte geöffnet wird),
[androidx.biometric](https://developer.android.com/jetpack/androidx/releases/biometric) sowie
[play-services-wearable](https://developer.android.com/training/wearables/data/data-layer) und
[androidx.wear.tiles](https://developer.android.com/training/wearables/tiles) – die letzten beiden nur
in `full` bzw. `:wear`.

## Bauen

```bash
./gradlew assembleDebug
```

Das Android-SDK wird über `local.properties` (`sdk.dir=…`) gefunden – diese Datei ist nicht
eingecheckt und muss lokal vorhanden sein (legt Android Studio automatisch an). Für einen signierten
Release-Build wird `keystore.properties` benötigt (ebenfalls nicht eingecheckt); fehlt sie, entsteht
ein unsigniertes Release.

## Sync-Ziel einrichten (Nextcloud / WebDAV / SMB / lokaler Ordner)

In den Einstellungen den **Server-Typ** wählen, dann Basis-URL/Freigabe, Benutzername und Passwort
eintragen; ein Button **„Verbindung testen"** prüft die Verbindung. Im CSV-Modus wird ohne Sync-Ziel
lokal in einen selbst gewählten Ordner exportiert; der `.kmy`-Modus braucht immer ein Sync-Ziel – dafür
genügt auch ein lokaler Ordner.

- **Nextcloud**: Basis-URL des Servers + ein **App-Passwort** (Nextcloud → Sicherheit → App-Passwort).
- **WebDAV (generisch)**: vollständige DAV-Wurzel-URL, Auth per HTTP-Basic.
- **SMB/Samba**: ein **Einrichtungsassistent** sucht die Server im lokalen Netz, danach Freigabe und
  Zielordner durchklicken. SMB2/3, auch verschlüsselte, anonyme und DFS-Freigaben.
- **Lokaler Ordner**: kein Server – die Ordnerauswahl von Android (Storage Access Framework) gibt einen
  Ordner dauerhaft frei, etwa den einer Sync-App wie Syncthing. Export, Sicherungen und Belege laufen
  dort genauso; die Diagnose prüft Freigabe, Lesen und Schreiben.
- **Diagnose**: „Verbindung testen" geht die ganze Kette bis zum Schreib-, Umbenenn- und Löschrecht
  durch und zeigt je Schritt Ergebnis, Dauer und Fehlercode. Der Bericht läßt sich kopieren und enthält
  weder Passwort noch Benutzernamen.

Alle Feinheiten – Ports, Gast-Zugänge, Domänen, Fehlerbilder – stehen im
**[Benutzerhandbuch](docs/Handbuch-KMySync-de.pdf)**.

## Lizenz

Veröffentlicht unter der **GNU General Public License v3.0** – siehe [LICENSE](LICENSE).

## Haftungsausschluss / Hinweis zum Entwicklungsprozess

Dieses Projekt wurde ursprünglich mit umfangreicher Unterstützung durch KI entwickelt.

Ich arbeite seit etwa 25 Jahren als Softwareentwickler, allerdings überwiegend in Technologien außerhalb des modernen Mobile-App-Umfelds. Obwohl ich Erfahrung mit Java habe und Teile des Quellcodes geprüft habe, kann ich nicht behaupten, jedes während der Entwicklung erzeugte Implementierungsdetail vollständig zu verstehen.

Die Anwendung wurde getestet und wird aktiv genutzt. Dennoch können Fehler, architektonische Schwächen oder Codebereiche vorhanden sein, die von Entwicklern mit mehr Android-spezifischer Erfahrung verbessert werden könnten.

Ich überprüfe den erzeugten Code kontinuierlich, erweitere mein Verständnis der Implementierung und entwickle das Projekt fortlaufend weiter. Code-Reviews, Fehlermeldungen, Verbesserungsvorschläge und Beiträge aus der Community sind daher ausdrücklich willkommen.
