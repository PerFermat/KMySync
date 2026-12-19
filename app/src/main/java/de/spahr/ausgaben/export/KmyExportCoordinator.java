package de.spahr.ausgaben.export;

import de.spahr.ausgaben.net.RemotePath;
import android.content.Context;
import android.text.TextUtils;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import de.spahr.ausgaben.db.Booking;
import de.spahr.ausgaben.db.Repository;
import de.spahr.ausgaben.net.RemoteStorage;
import de.spahr.ausgaben.settings.SettingsStore;

/**
 * Schreibt die noch nicht exportierten Buchungen direkt in eine KMyMoney-Datei auf Nextcloud:
 * herunterladen → entpacken → Transaktionen einfügen → Original sichern → gepackt zurückschreiben →
 * geschriebene Buchungen als exportiert markieren. Meldet den Fortschritt über {@link Listener}.
 */
public class KmyExportCoordinator {

    public interface Listener {
        /** Auf dem Main-Thread: Zwischenschritt (z. B. „Lade KMyMoney-Datei…"). */
        void onProgress(String stage);

        /** Auf dem Main-Thread: Endergebnis. */
        void onComplete(String message, boolean refreshNeeded);

        /**
         * Auf dem Main-Thread: Der Export ist abgebrochen, nichts wurde geschrieben. Eigener Weg, weil
         * diese Meldungen die wichtigsten sind und lang ausfallen – ein Toast zeigt seit Android 12
         * höchstens zwei Zeilen und ist nach Sekunden weg. Standard: wie ein gewöhnliches Ergebnis.
         */
        default void onFailed(String message) {
            onComplete(message, false);
        }
    }

    /** Unterordner neben der .kmy, in dem die Sicherungen vor jedem Export abgelegt werden. */
    public static final String BACKUP_DIR = "Backup";

    private final Repository repository;
    private final SettingsStore settings;
    private final Context appContext;
    private final SimpleDateFormat tsFormat = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.GERMANY);

    public KmyExportCoordinator(Context context, Repository repository, SettingsStore settings) {
        this.repository = repository;
        this.settings = settings;
        this.appContext = context.getApplicationContext();
    }

    /** Context in der aktuell gewählten Sprache für die Meldungen. */
    private Context res() {
        return de.spahr.ausgaben.i18n.LocaleManager.localizedContext(appContext);
    }

    /** Was ein Lauf hinterlässt – auch das, was die Schritte nach dem Schreiben brauchen. */
    public static final class Outcome {
        /** Meldung für den Nutzer. */
        public final String message;
        /** Abgebrochen: nichts wurde geschrieben. */
        public final boolean failed;
        /**
         * Die Meldung trägt Hinweise, die man lesen muss ({@link #hinweise}) – sie gehört in einen
         * Dialog, nicht in einen Toast, der nach zwei Zeilen abschneidet.
         */
        public boolean hinweise;
        /** Die Datei auf dem Server ist neu geschrieben. */
        public final boolean written;
        /** Der entpackte Stand vor dem Export; nur nach einem Schreiben. */
        public String oldXml;
        /** Die hochgeladenen Bytes; nur nach einem Schreiben. */
        public byte[] uploaded;
        /** Die Datei, wie sie vor dem Export auf dem Server lag; nur nach einem Schreiben. */
        public byte[] vorher;
        /**
         * Markiert lokal, was jetzt in der Datei steht (exportiert, Löschungen erledigt, Planungen
         * weitergestellt). Nur nach einem Schreiben, und genau einmal zu rufen – es sei denn, die Datei
         * wurde wieder auf {@link #vorher} gestellt: dann {@link #verwerfen}.
         */
        public Runnable nachziehen;
        /** Der alte Stand liegt wieder auf dem Server: nur den Vermerk des Laufs wegnehmen. */
        public Runnable verwerfen;
        /** Ordner und Name der Datei sowie der Name ihrer Sicherung; nur nach einem Schreiben. */
        public String folder;
        public String file;
        public String backupName;
        /** Wie viele Sicherungen und Vergleiche das Profil aufhebt (0 = dauerhaft). */
        public int keep = KmyBackups.DEFAULT_KEEP;

        private Outcome(String message, boolean failed, boolean written) {
            this.message = message;
            this.failed = failed;
            this.written = written;
        }

        static Outcome failed(String message) {
            return new Outcome(message, true, false);
        }

        static Outcome done(String message, boolean written) {
            return new Outcome(message, false, written);
        }
    }

    /** Empfänger der Zwischenstände eines Laufs; wird auf dem arbeitenden Thread gerufen. */
    public interface Fortschritt {
        void melde(String stage, int percent);
    }

    /**
     * Wie {@link #exportNow}, aber auf einem eigenen Thread und mit Rückmeldung auf dem Main-Thread.
     */
    public void exportUnexported(Listener listener) {
        new Thread(() -> {
            Outcome o = exportNow((stage, percent) ->
                    repository.mainHandler().post(() -> listener.onProgress(stage)));
            if (o.written) {
                o.nachziehen.run();
            }
            repository.mainHandler().post(() -> {
                if (o.failed) {
                    listener.onFailed(o.message);
                } else {
                    listener.onComplete(o.message, o.written);
                }
            });
        }, "kmy-export").start();
    }

    /**
     * Der Export selbst, vom Festhalten des Stands bis zum lokalen Markieren. Blockiert, bis er fertig
     * ist – also nie vom Main-Thread rufen. Läuft bewusst <b>nicht</b> auf dem Executor des
     * Repositorys: der ist einspurig, und solange hier das Netz arbeitet, stünde sonst jeder andere
     * Datenbankzugriff der App in der Schlange.
     *
     * <p>Was exportiert wird, steht mit den ersten Abfragen fest. Buchungen, die danach angelegt
     * werden, bleiben für den nächsten Lauf liegen.</p>
     */
    public Outcome exportNow(Fortschritt fortschritt) {
        Context r = res();
        if (!settings.hasRemoteConfig()) {
            return Outcome.failed(r.getString(de.spahr.ausgaben.R.string.export_no_config));
        }
        String path = settings.getKmyPath();
        if (path.isEmpty()) {
            return Outcome.failed(r.getString(de.spahr.ausgaben.R.string.kmy_path_missing));
        }
        String folder = RemotePath.folderOf(path);
        String file = RemotePath.fileOf(path);

        // Keine Buchung geht ohne die Seite ihrer Kategorie hinaus: Was sie aus alter Zeit noch nicht
        // trägt, bekommt sie jetzt – einmal, und gespeichert.
        repository.fillMissingCategorySides();

        List<Booking> bookings = repository.bookingDao().getUnexported();
        // Nach dem Export geänderte Buchungen: ihre Transaktion wird in der Datei geändert, nicht neu
        // angelegt (siehe KmyExporter.build).
        List<Booking> edited = repository.bookingDao().getEdited();
        List<de.spahr.ausgaben.db.KmyPendingDelete> pendingDeletes =
                repository.kmyPendingDeleteDao().getAll();
        // Erledigte/übersprungene geplante Buchungen: die zugehörige KMyMoney-Regel wird weitergestellt.
        List<de.spahr.ausgaben.db.ScheduledAdvance> advances =
                repository.scheduledAdvanceDao().getAll();
        // In der App erfasste Depot-Bewegungen: sie werden als eigene Transaktion geschrieben; ihre
        // Geldbuchung hängt daran und ist deshalb aus getUnexported() ausgenommen.
        List<de.spahr.ausgaben.db.SecurityTx> securityTx = repository.securityDao().getPendingTx();
        // Die Kategoriezeilen kommen mit: aus ihnen entstehen die Splits der Transaktion.
        for (de.spahr.ausgaben.db.SecurityTx tx : securityTx) {
            tx.parts = repository.securityDao().getSplits(tx.id);
        }
        // Auch ein in der App geschlossenes oder wieder geöffnetes Konto ist etwas zu exportieren.
        if (bookings.isEmpty() && edited.isEmpty() && pendingDeletes.isEmpty()
                && advances.isEmpty() && securityTx.isEmpty()
                && settings.getPendingAccountStatus().isEmpty()) {
            return Outcome.done(r.getString(de.spahr.ausgaben.R.string.export_none), false);
        }

        // Geht die App währenddessen in den Hintergrund, wartet der Lauf, statt am gedrosselten Netz
        // zu scheitern; das Band sagt es so lange und zeigt danach wieder den laufenden Schritt.
        final String[] schritt = {""};
        final Fortschritt aussen = fortschritt;
        fortschritt = (stage, percent) -> {
            schritt[0] = stage;
            aussen.melde(stage, percent);
        };
        final String wartet = r.getString(de.spahr.ausgaben.R.string.kmy_progress_waiting);
        RemoteStorage storage = RemoteStorage.waiting(settings,
                r.getString(de.spahr.ausgaben.R.string.kmy_result_background),
                ja -> aussen.melde(ja ? wartet : schritt[0], 0));
        try {
            fortschritt.melde(r.getString(de.spahr.ausgaben.R.string.progress_download), 5);
            byte[] raw = storage.downloadBytes(folder, file);
            // Stand der Datei merken: Schreibt KMyMoney am Rechner in der Zwischenzeit, bricht das
            // Rückschreiben unten ab, statt die fremden Änderungen still zu überschreiben.
            // Lässt sich der Stand nicht ermitteln (alter/eigenwilliger Server), wird ungeprüft
            // geschrieben wie bisher – der Export darf daran nicht scheitern.
            String version;
            try {
                version = storage.fileVersion(folder, file);
            } catch (Exception e) {
                version = "";
            }

            fortschritt.melde(r.getString(de.spahr.ausgaben.R.string.kmy_progress_processing), 20);
            KmyDocument doc = new KmyDocument(raw, appContext);
            // Eine KMyMoney-Datenbank trägt ihren Zustand in sich: Ist sie in KMyMoney geöffnet, mitten
            // in einem Schreibvorgang oder von einer anderen Schema-Version, wird nicht geschrieben.
            String hindernis = datenbankHindernis(r, doc, file);
            if (hindernis != null) {
                return Outcome.failed(hindernis);
            }
            // Der Export liest die Datei ohnehin – dabei bleibt die Stichwortliste frisch, auch für
            // Nutzer, die nie zurückimportieren.
            repository.replaceTags(doc.tagNames());
            KmyExporter exporter = new KmyExporter(doc, r);

            // Vermerk aus einem evtl. abgebrochenen vorherigen Lauf auflösen, bevor irgendetwas
            // neu geschrieben wird: stand die vorgemerkte Buchung (Absturz zwischen Schreiben und
            // lokalem Markieren) schon mit genau dieser Signatur in der Datei, wird sie nur
            // nachmarkiert statt ein zweites Mal angelegt. Siehe PendingExport.
            List<Long> recoveredIds = PendingExport.recover(settings, exporter, doc.xml(), bookings);
            if (!recoveredIds.isEmpty()) {
                repository.bookingDao().markExported(recoveredIds);
            }

            KmyExporter.Result res = exporter.build(bookings, edited, loadSplits());

            // Bereits vorhandene, lokal inzwischen gelöschte Buchungen aus der XML entfernen (nur im
            // kmy-Modus vorgemerkt, siehe Repository.queueKmyDeleteIfNeeded); Suche über Konto/Datum/
            // Betrag, da Transaktionen aus App-Sicht keine bekannte id haben.
            KmyExporter.DeleteResult delRes = exporter.removeTransactions(res.xml, pendingDeletes);
            res.xml = delRes.xml;
            res.reconciledSkipped.addAll(delRes.reconciledSkipped);
            res.lockedSkipped.addAll(delRes.lockedSkipped);

            // Geplante Buchungen weiterstellen (nur postdate/lastPayment – die Regel bleibt bestehen).
            KmyExporter.ScheduleResult schedRes = exporter.applyScheduleAdvances(res.xml, advances);
            res.xml = schedRes.xml;

            // Erfasste Depot-Bewegungen als vollständige Wertpapier-Transaktionen anhängen.
            KmyExporter.SecurityResult secRes =
                    exporter.buildSecurityTransactions(res.xml, securityTx);
            res.xml = secRes.xml;
            res.skipped.addAll(secRes.skipped);

            // In der App geschlossene oder wieder geöffnete Konten auch in KMyMoney so stellen.
            final java.util.Map<String, Boolean> kontoVormerkung = settings.getPendingAccountStatus();
            KmyExporter.AccountStatusResult kontoRes = exporter.applyAccountStatus(res.xml, kontoVormerkung);
            res.xml = kontoRes.xml;

            if (res.writtenIds.isEmpty() && delRes.resolvedIds.isEmpty()
                    && schedRes.resolvedIds.isEmpty() && secRes.writtenIds.isEmpty()
                    && kontoRes.writtenNames.isEmpty()) {
                // Was schon so in der Datei steht, ist erledigt.
                settings.clearPendingAccountStatus(erledigt(kontoVormerkung, kontoRes.resolvedNames));
                Outcome nichts = Outcome.done(r.getString(de.spahr.ausgaben.R.string.kmy_none_matched)
                        + "\n" + skippedText(r, res) + notFoundText(r, res)
                        + reconciledText(r, res), false);
                nichts.hinweise = hinweise(res);
                return nichts;
            }

            // Die neue Fassung einmal ganz durchlesen und gegen die alte halten, bevor irgendetwas
            // den Server erreicht. Gepackt wird schon hier, damit genau die Bytes geprüft sind,
            // die nachher hochgehen.
            KmyAenderungen aenderungen = KmyAenderungen.zusammen(
                    res.aenderungen, delRes.aenderungen, schedRes.aenderungen, secRes.aenderungen,
                    kontoRes.aenderungen);
            // Eine GPG-verschlüsselte Datei bekommt innen, was vorher darin stand: KMyMoney legt reines
            // XML hinein, kein gzip. Geprüft wird dieser Inhalt; verschlüsselt erst danach.
            byte[] packed = doc.gpg() != null && !doc.gpg().innenGzip
                    ? res.xml.getBytes(java.nio.charset.StandardCharsets.UTF_8) : KmyDocument.gzip(res.xml);
            KmyExportCheck.pruefen(doc.xml(), res.xml, packed, aenderungen);
            if (doc.gpg() != null) {
                packed = verschluesseln(appContext, packed, doc.gpg());
            }
            if (doc.istDatenbank()) {
                // Die geprüften Änderungen in die Tabellen übertragen. Hochgeladen wird die Datenbank,
                // nicht das XML – und nur, wenn sie abgebildet genau die geprüfte Fassung ergibt.
                packed = KmySqliteWriter.schreibe(appContext, doc.datenbankRoh(), res.xml, aenderungen);
                if (doc.sqlcipher() != null) {
                    packed = verschluesseln(packed, doc.sqlcipher());
                }
                if (KmyLock.hasJournal(storage, folder, file)) {
                    return Outcome.failed(r.getString(de.spahr.ausgaben.R.string.kmy_db_journal, file));
                }
            }

            // Hat KMyMoney die Datei gerade offen, überschriebe es beim Speichern diesen Export –
            // still, und die App schickte die Buchungen nie wieder. Also gar nicht erst schreiben.
            // So spät wie möglich geprüft, direkt vor dem ersten Schreibzugriff.
            if (KmyLock.isOpenInKmyMoney(storage, folder, file)) {
                return Outcome.failed(r.getString(de.spahr.ausgaben.R.string.kmy_locked, file));
            }

            // Sicherung in den Unterordner „Backup" neben der .kmy (wird bei Bedarf angelegt).
            fortschritt.melde(r.getString(de.spahr.ausgaben.R.string.kmy_progress_backup), 30);
            String backupFolder = folder.isEmpty() ? BACKUP_DIR : folder + "/" + BACKUP_DIR;
            String backupName = file + ".bak-" + tsFormat.format(new Date());
            String backup = BACKUP_DIR + "/" + backupName;
            storage.ensureFolder(backupFolder);
            storage.uploadBytes(backupFolder, backupName, raw);
            // Die erste Sicherung jedes Monats bleibt für immer – in einem eigenen Unterordner, dessen
            // Name sich übersetzen lässt. Dann erst aufräumen: Geht das Löschen der alten schief,
            // steht die frische schon da. Beides Beiwerk – Fehler dabei bleiben folgenlos.
            String monatsOrdner = backupFolder + "/"
                    + r.getString(de.spahr.ausgaben.R.string.kmy_backup_monthly_folder);
            int keep = settings.getKmyBackupKeep();
            KmyBackups.sichereMonat(storage, backupFolder, monatsOrdner, file, backupName, raw);
            KmyBackups.prune(storage, backupFolder, monatsOrdner, file, keep);

            fortschritt.melde(r.getString(de.spahr.ausgaben.R.string.kmy_progress_writing), 40);
            // Vermerken, mit welcher Signatur die gleich neu geschriebenen Buchungen in der Datei
            // stehen werden – bevor überhaupt geschrieben wird. Stirbt der Prozess gleich danach vor
            // dem lokalen Markieren weiter unten, löst der nächste Lauf das über PendingExport auf,
            // statt die Buchungen ein zweites Mal anzulegen.
            PendingExport.write(settings, PendingExport.entriesFor(bookings, res.writtenIds));

            // Nicht über die vorhandene Datei schreiben: erst vollständig in eine Zwischendatei,
            // dann auf dem Server umbenennen. Ein Abbruch mittendrin (Timeout, Funkloch) läßt sonst
            // einen unlesbaren Torso zurück – genau so ging schon einmal eine .kmy verloren.
            de.spahr.ausgaben.net.SafeReplace.cleanUp(storage, folder, file);
            try {
                de.spahr.ausgaben.net.SafeReplace.replace(storage, folder, file, packed, version,
                        tsFormat.format(new Date()));
            } catch (java.io.IOException | RuntimeException e) {
                // Nachweislich nicht geschrieben: Der Vermerk muss weg, sonst hielte der nächste
                // Lauf eine zufällig gleich signierte fremde Transaktion für diese Buchung und
                // markierte sie als exportiert, ohne sie je zu schreiben.
                if (!keepPendingAfter(e)) {
                    PendingExport.clear(settings);
                }
                throw e;
            }

            // Die Datei ist geschrieben. Der lokale Stand zieht erst nach, wenn der Aufrufer es sagt:
            // Der Hintergrundlauf liest die Datei vorher zurück und spielt den alten Stand wieder
            // ein, falls sie defekt ankam – dann darf nichts als exportiert gelten.
            Outcome ok = Outcome.done(buildMessage(r, res, secRes.writtenIds.size(),
                    delRes.resolvedIds.size(), schedRes.writtenIds.size(), file, backup)
                    + kontoText(r, kontoRes, kontoVormerkung), true);
            ok.hinweise = hinweise(res);
            final KmyExporter.Result geschrieben = res;
            ok.nachziehen = () -> {
                commitLocally(geschrieben, secRes, securityTx, delRes, schedRes, advances);
                settings.clearPendingAccountStatus(erledigt(kontoVormerkung, kontoRes.resolvedNames));
                // Lokal nachgezogen: der Vermerk von oben hat seinen Zweck erfüllt.
                PendingExport.clear(settings);
            };
            ok.verwerfen = () -> PendingExport.clear(settings);
            ok.oldXml = doc.xml();
            ok.vorher = raw;
            ok.uploaded = packed;
            ok.folder = folder;
            ok.file = file;
            ok.backupName = backupName;
            ok.keep = keep;
            return ok;
        } catch (de.spahr.ausgaben.net.RemoteConflictException e) {
            // Fremdänderung erkannt: nichts geschrieben, nichts als exportiert markiert.
            return Outcome.failed(r.getString(de.spahr.ausgaben.R.string.kmy_conflict));
        } catch (KmyExportCheck.Failed e) {
            // Die erzeugte Datei hat die Selbstprüfung nicht bestanden: nichts geschrieben.
            android.util.Log.e("KmyExport", "Selbstprüfung fehlgeschlagen", e);
            return Outcome.failed(r.getString(de.spahr.ausgaben.R.string.kmy_check_failed,
                    e.getMessage()));
        } catch (de.spahr.ausgaben.net.RemoteReplaceStuckException e) {
            // Weder neu noch alt an ihrem Platz. Nichts ist als exportiert markiert; die Meldung
            // sagt, welche Datei zurückbenannt werden muss.
            return Outcome.failed(r.getString(de.spahr.ausgaben.R.string.kmy_replace_stuck,
                    e.oldName, e.file));
        } catch (de.spahr.ausgaben.net.RemoteMoveException e) {
            // Übertragen hat geklappt, nur das Ersetzen nicht – ein anderer Sachverhalt als ein
            // Netzfehler, und die Datei ist nachweislich unberührt. Das soll die Meldung sagen.
            Throwable cause = e.getCause() == null ? e : e.getCause();
            String msg = cause.getMessage() == null ? cause.toString() : cause.getMessage();
            return Outcome.failed(r.getString(de.spahr.ausgaben.R.string.kmy_move_failed, msg));
        } catch (Exception e) {
            String msg = e.getMessage() == null ? e.toString() : e.getMessage();
            return Outcome.failed(r.getString(de.spahr.ausgaben.R.string.export_failed, msg));
        }
    }

    /** Welche Konten der Export in KMyMoney geschlossen bzw. wieder geöffnet hat; leer, wenn keine. */
    private static String kontoText(Context r, KmyExporter.AccountStatusResult res,
                                     java.util.Map<String, Boolean> vormerkung) {
        List<String> zu = new ArrayList<>();
        List<String> auf = new ArrayList<>();
        for (String n : res.writtenNames) {
            (Boolean.TRUE.equals(vormerkung.get(n)) ? zu : auf).add(n);
        }
        StringBuilder sb = new StringBuilder();
        if (!zu.isEmpty()) {
            sb.append('\n').append(r.getString(de.spahr.ausgaben.R.string.kmy_accounts_closed,
                    android.text.TextUtils.join(", ", zu)));
        }
        if (!auf.isEmpty()) {
            sb.append('\n').append(r.getString(de.spahr.ausgaben.R.string.kmy_accounts_reopened,
                    android.text.TextUtils.join(", ", auf)));
        }
        return sb.toString();
    }

    /** Die Vormerkungen zu den Namen, die die Datei kannte – sie stehen jetzt so in der Datei. */
    private static java.util.Map<String, Boolean> erledigt(java.util.Map<String, Boolean> vormerkung,
                                                           List<String> namen) {
        java.util.Map<String, Boolean> out = new java.util.HashMap<>();
        for (String n : namen) {
            out.put(n, vormerkung.get(n));
        }
        return out;
    }

    /**
     * Verschlüsselt den geprüften Inhalt in der Hülle der gelesenen Datei – und liest das Ergebnis
     * gleich wieder: Nur was sich mit dem hinterlegten Schlüssel genau zu diesem Inhalt entschlüsseln
     * lässt, geht auf den Server.
     */
    static byte[] verschluesseln(Context context, byte[] inhalt, KmyGpg.Huelle huelle)
            throws java.io.IOException, KmyExportCheck.Failed {
        KmyGpg.Schluessel s = KmyDocument.gpgSchluessel(context);
        byte[] verschluesselt;
        try {
            verschluesselt = KmyGpg.verschluesseln(inhalt, huelle, s);
        } catch (KmyGpg.Fehler e) {
            throw KmyDocument.gpgMeldung(context, e);
        }
        byte[] zurueck;
        try {
            zurueck = KmyGpg.entschluesseln(verschluesselt, s).klar;
        } catch (KmyGpg.Fehler e) {
            throw new KmyExportCheck.Failed("verschlüsselte Datei nicht wieder lesbar", e);
        }
        if (!java.util.Arrays.equals(inhalt, zurueck)) {
            throw new KmyExportCheck.Failed("verschlüsselte Datei weicht vom geprüften Inhalt ab");
        }
        return verschluesselt;
    }

    /**
     * Verschlüsselt die beschriebene Datenbank in der Hülle der gelesenen und entschlüsselt sie zur
     * Probe gleich wieder: Hochgeladen wird nur, was sich genau zu dieser Datenbank zurückwandeln lässt.
     */
    static byte[] verschluesseln(byte[] datenbank, KmySqlCipher.Huelle huelle)
            throws java.io.IOException, KmyExportCheck.Failed {
        byte[] verschluesselt = KmySqlCipher.verschluesseln(datenbank, huelle);
        byte[] zurueck;
        try {
            zurueck = KmySqlCipher.entschluesseln(verschluesselt, huelle);
        } catch (KmySqlCipher.Fehler e) {
            throw new KmyExportCheck.Failed("verschlüsselte Datenbank nicht wieder lesbar", e);
        }
        if (!java.util.Arrays.equals(KmySqlCipher.ohneReserve(datenbank, huelle), zurueck)) {
            throw new KmyExportCheck.Failed("verschlüsselte Datenbank weicht von der geschriebenen ab");
        }
        return verschluesselt;
    }

    /**
     * Was dagegen spricht, in diese KMyMoney-Datenbank zu schreiben – als Meldung, oder {@code null}:
     * nichts, oder die Quelle ist eine .kmy-Datei.
     */
    static String datenbankHindernis(Context r, KmyDocument doc, String file) {
        KmySqlite.Abbild db = doc.datenbank();
        if (db == null) {
            return null;
        }
        if (!KmySqlite.geprueft(db.version)) {
            return r.getString(de.spahr.ausgaben.R.string.kmy_db_version, db.version,
                    KmySqlite.geprueftAlsText());
        }
        if (db.updateInProgress) {
            return r.getString(de.spahr.ausgaben.R.string.kmy_db_busy, file);
        }
        if (!db.logonUser.isEmpty()) {
            return r.getString(de.spahr.ausgaben.R.string.kmy_db_open, file, db.logonUser);
        }
        return null;
    }

    /** Alle Kategorie-Teile (Splitbuchungen) nach Buchungs-ID gruppiert laden. */
    private java.util.Map<Long, List<de.spahr.ausgaben.db.BookingSplit>> loadSplits() {
        java.util.Map<Long, List<de.spahr.ausgaben.db.BookingSplit>> map = new java.util.HashMap<>();
        for (de.spahr.ausgaben.db.BookingSplit s : repository.bookingDao().getAllSplits()) {
            List<de.spahr.ausgaben.db.BookingSplit> list = map.get(s.bookingId);
            if (list == null) {
                list = new ArrayList<>();
                map.put(s.bookingId, list);
            }
            list.add(s);
        }
        return map;
    }

    /**
     * Was am Ende dasteht.
     *
     * <p>Die Depot-Bewegungen zählen mit. Sie stehen in einer eigenen Ergebnisliste, weil sie einen
     * anderen Weg durch den Exporter nehmen — gezählt wurden bis 1.13 aber nur die gewöhnlichen
     * Buchungen, und wer eine einzelne Wertpapierbuchung übertrug, bekam „0 Buchung(en) geschrieben"
     * zu lesen, während die Transaktion längst in der Datei stand.</p>
     */
    static String buildMessage(Context r, KmyExporter.Result res, int securityCount, int removedCount,
                               int advancedCount, String file, String backup) {
        StringBuilder sb = new StringBuilder();
        sb.append(r.getString(de.spahr.ausgaben.R.string.kmy_result_written,
                res.writtenIds.size() - res.updated + securityCount, file));
        if (res.updated > 0) {
            sb.append(r.getString(de.spahr.ausgaben.R.string.kmy_result_updated, res.updated));
        }
        if (res.newPayees > 0) {
            sb.append(r.getString(de.spahr.ausgaben.R.string.kmy_result_new_payees, res.newPayees));
        }
        if (removedCount > 0) {
            sb.append(r.getString(de.spahr.ausgaben.R.string.kmy_result_deleted, removedCount));
        }
        if (advancedCount > 0) {
            sb.append(r.getString(de.spahr.ausgaben.R.string.kmy_result_scheduled, advancedCount));
        }
        sb.append(".\n").append(r.getString(de.spahr.ausgaben.R.string.kmy_result_backup, backup));
        if (!res.skipped.isEmpty()) {
            sb.append("\n").append(skippedText(r, res));
        }
        sb.append(notFoundText(r, res));
        sb.append(reconciledText(r, res));
        return sb.toString();
    }

    /**
     * Hinweis auf Änderungen und Löschungen, die nicht übertragen wurden, weil die Transaktion in
     * KMyMoney inzwischen abgeglichen ist – und auf Löschungen, die an einer gesperrten Transaktion
     * scheiterten (Mischbuchung, Konto ohne Betrag). Die Buchungen bleiben lokal, wie sie sind; erst ein
     * Import bringt beide Seiten wieder in Einklang.
     */
    /**
     * Steht in der Meldung etwas, das man lesen muss? Übersprungene Buchungen, nicht gefundene, in
     * KMyMoney abgeglichene und Löschungen, die an einer gesperrten Transaktion scheiterten.
     */
    static boolean hinweise(KmyExporter.Result res) {
        return !res.skipped.isEmpty() || !res.notFound.isEmpty() || !res.reconciledSkipped.isEmpty()
                || !res.lockedSkipped.isEmpty();
    }

    private static String reconciledText(Context r, KmyExporter.Result res) {
        return liste(r, res.reconciledSkipped, de.spahr.ausgaben.R.string.kmy_reconciled_skipped)
                + liste(r, res.lockedSkipped, de.spahr.ausgaben.R.string.kmy_locked_delete_skipped);
    }

    /** Eine Meldung mit höchstens fünf Einträgen, oder leer. */
    private static String liste(Context r, List<String> eintraege, int text) {
        if (eintraege.isEmpty()) {
            return "";
        }
        List<String> show = eintraege;
        String more = "";
        if (show.size() > 5) {
            show = new ArrayList<>(eintraege.subList(0, 5));
            more = " … (+" + (eintraege.size() - 5) + ")";
        }
        return "\n" + r.getString(text, eintraege.size(), TextUtils.join("; ", show) + more);
    }

    /**
     * Hinweis auf bearbeitete Buchungen, deren Transaktion in der Datei fehlt (etwa weil sie am Rechner
     * gelöscht wurde). Sie bleiben „bearbeitet"; eingefügt wird nichts, damit keine Dublette entsteht.
     */
    private static String notFoundText(Context r, KmyExporter.Result res) {
        if (res.notFound.isEmpty()) {
            return "";
        }
        return "\n" + r.getString(de.spahr.ausgaben.R.string.kmy_edited_not_found, res.notFound.size());
    }

    private static String skippedText(Context r, KmyExporter.Result res) {
        if (res.skipped.isEmpty()) {
            return "";
        }
        List<String> show = res.skipped;
        String more = "";
        if (show.size() > 5) {
            show = new ArrayList<>(res.skipped.subList(0, 5));
            more = " … (+" + (res.skipped.size() - 5) + ")";
        }
        return r.getString(de.spahr.ausgaben.R.string.kmy_skipped, res.skipped.size(),
                TextUtils.join("; ", show) + more);
    }

    /**
     * Die Datei ist geschrieben; jetzt zieht der lokale Stand nach — und zwar als ein Vorgang. Vorher
     * waren das bis zu fünf einzelne Schreibzugriffe, und ein Abbruch dazwischen (Absturz, Speicher voll)
     * hinterließ eine halbe Wahrheit: eine Bewegung bliebe „Vormerkung" und käme beim nächsten Export ein
     * zweites Mal in die Datei, oder eine Buchung bliebe ungemarkt und käme über BookingDao nie wieder
     * durch. Läuft auf dem Executor-Thread.
     */
    private void commitLocally(KmyExporter.Result res, KmyExporter.SecurityResult secRes,
                               List<de.spahr.ausgaben.db.SecurityTx> securityTx,
                               KmyExporter.DeleteResult delRes, KmyExporter.ScheduleResult schedRes,
                               List<de.spahr.ausgaben.db.ScheduledAdvance> advances) {
        repository.inTransaction(() -> {
            repository.bookingDao().markExported(res.writtenIds);
            if (!secRes.writtenIds.isEmpty()) {
                // Bewegung und ihre Geldbuchung stehen jetzt gemeinsam in der Datei: beide sind
                // keine Vormerkung mehr. Beim nächsten Depot-Import wird die Bewegung von dort
                // ersetzt.
                repository.securityDao().markTxExported(secRes.writtenIds);
                List<Long> bookingIds = new java.util.ArrayList<>();
                for (de.spahr.ausgaben.db.SecurityTx tx : securityTx) {
                    if (tx.bookingId > 0 && secRes.writtenIds.contains(tx.id)) {
                        bookingIds.add(tx.bookingId);
                    }
                }
                if (!bookingIds.isEmpty()) {
                    repository.bookingDao().markExported(bookingIds);
                }
            }
            if (!delRes.resolvedIds.isEmpty()) {
                repository.kmyPendingDeleteDao().deleteByIds(delRes.resolvedIds);
            }
            if (!schedRes.resolvedIds.isEmpty()) {
                // Nur wirklich geschriebene Regeln lokal nachziehen, damit die Liste bis zum
                // nächsten Import denselben Stand zeigt wie die Datei.
                for (de.spahr.ausgaben.db.ScheduledAdvance a : advances) {
                    if (schedRes.writtenIds.contains(a.id)) {
                        repository.scheduledTransactionDao().updateNextDue(a.kmyId, a.nextDueMs);
                    }
                }
                repository.scheduledAdvanceDao().deleteByIds(schedRes.resolvedIds);
            }
        });
    }

    /**
     * Bleibt der {@link PendingExport}-Vermerk nach einem gescheiterten {@code SafeReplace.replace}
     * stehen? Nur, wenn offen ist, ob die neue Datei an ihrem Platz steht – das meldet allein
     * {@link de.spahr.ausgaben.net.RemoteReplaceStuckException}. Bei jedem anderen Fehler garantiert
     * {@code SafeReplace}, dass unter dem Dateinamen nicht die neue Fassung liegt.
     */
    static boolean keepPendingAfter(Throwable e) {
        return e instanceof de.spahr.ausgaben.net.RemoteReplaceStuckException;
    }
}
