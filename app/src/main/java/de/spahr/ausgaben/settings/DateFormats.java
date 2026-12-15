package de.spahr.ausgaben.settings;

import android.content.Context;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import de.spahr.ausgaben.i18n.LocaleManager;

/**
 * Zentrale Datumsanzeige für die gesamte App – das Gegenstück zu {@link MoneyFormat} und nach demselben
 * Muster gebaut: statischer Zustand, {@link #refresh(Context)} lädt ihn aus den Einstellungen.
 *
 * <p>Bis 2.0 stand in zwölf Masken ein eigenes {@code new SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY)}.
 * Wer die App auf Englisch oder Spanisch stellte, bekam den Text übersetzt, das Datum daneben aber
 * weiter deutsch – in Buchungsliste, Depot, Budget und Kontoauszug gleichermaßen.</p>
 *
 * <h2>Was hier <b>nicht</b> hingehört</h2>
 *
 * <p>Nicht jedes feste Datumsmuster im Quelltext ist ein Fehler, und die folgenden drei sind bewusst
 * fest. Wer sie „vereinheitlicht", macht etwas kaputt:</p>
 *
 * <ul>
 *   <li>{@code CsvExporter} – das CSV-Format ist im Handbuch als deutsch festgeschrieben
 *       (Spaltentrenner «;», Datum TT.MM.JJJJ). Es folgt der Datei, nicht der Anzeige.</li>
 *   <li>{@code TextValues} – dort ist {@code dd.MM.yyyy} ein Eintrag in einer <i>Kandidatenliste</i>
 *       neben {@code MM/dd/yyyy} und {@code dd/MM/yyyy}, mit der eingelesene Texte gedeutet werden.</li>
 *   <li>Zeitstempel wie {@code yyyyMMdd-HHmmss} in Dateinamen – die sollen sortierbar sein, nicht
 *       hübsch.</li>
 * </ul>
 *
 * <p>Ein Wächter in {@code DateFormatsTest} meldet, wenn im {@code ui}-Paket ein neues festes
 * Tagesmuster auftaucht – oder ein {@code DateFormat.getDateInstance}, das an dieser Klasse vorbei
 * das Systemformat nimmt.</p>
 *
 * <h2>Eigenes Format je Profil</h2>
 *
 * <p>Seit Issue #20 kann man das Muster in den Profil-Einstellungen fest wählen. Anlass: Wer die App
 * auf Englisch nutzt, aber ein Gerät in einer anderen Sprache hat, fiel in die Tabelle unten und
 * bekam das amerikanische {@code MM/dd/yyyy} – ohne Ausweg. „Automatisch" bleibt die Vorgabe.</p>
 */
public final class DateFormats {

    /** Datum wie es der deutsche Nutzer kennt – hier unverändert, damit sich für ihn nichts ändert. */
    private static final String PATTERN_DE = "dd.MM.yyyy";
    /** Nur der Rückfall ohne Landeskennung; wer ein englisches Gerät hat, erbt dessen Land. */
    private static final String PATTERN_EN = "MM/dd/yyyy";
    private static final String PATTERN_ES = "dd/MM/yyyy";

    private static volatile String pattern = PATTERN_DE;
    private static volatile Locale locale = Locale.GERMANY;

    private DateFormats() {
    }

    /**
     * Lädt das Muster zur eingestellten Sprache bzw. das im Profil fest gewählte (synchron, nur
     * SharedPreferences).
     */
    public static void refresh(Context context) {
        SettingsStore s = new SettingsStore(context.getApplicationContext());
        apply(s.getLanguage(), systemLocale(), s.getDateFormat());
    }

    static void apply(String lang) {
        apply(lang, systemLocale());
    }

    /**
     * Die Sprache des Geräts, <b>mit Land</b> – und ausdrücklich die des Systems, nicht die der App:
     * Stellt der Nutzer die App auf Englisch, wird {@code Locale.getDefault()} zu einem blanken
     * {@code en} ohne Land (siehe {@link LocaleManager#toLocale}), und genau das Land brauchen wir hier.
     */
    private static Locale systemLocale() {
        try {
            return android.content.res.Resources.getSystem().getConfiguration().getLocales().get(0);
        } catch (Exception keinSystemContext) {
            return null;
        }
    }

    /**
     * <h3>Warum das Land mitzählt</h3>
     *
     * <p>Die Sprache allein legt das Zahlendatum nicht fest. Englisch schreibt sich in den USA
     * {@code MM/dd/yyyy}, in Großbritannien, Irland, Australien, Neuseeland, Indien und Südafrika
     * dagegen {@code dd/MM/yyyy}. Die USA sind der Sonderfall, nicht die Regel — und die feste Tabelle
     * traf ausgerechnet ihn. Ein Brite hätte amerikanische Daten gesehen, ohne es zu merken: Der 3.
     * Februar steht in beiden Schreibweisen als {@code 03/02} bzw. {@code 02/03} da, beides ist ein
     * gültiges Datum, nur ein anderes. Ein falsches Format, das nicht auffällt, ist schlimmer als eines,
     * das auffällt.</p>
     *
     * <p>Deshalb: Passt die gewählte Sprache zur Sprache des Geräts, erbt das Datum dessen <b>Land</b>
     * und wir fragen Android nach dem dort üblichen Muster. Der Brite bekommt {@code dd/MM/yyyy}, der
     * Amerikaner {@code MM/dd/yyyy}, ohne dass einer von beiden etwas einstellt. Passt sie nicht (ein
     * Deutscher stellt die App auf Englisch), gibt es kein Land, aus dem sich etwas ableiten ließe —
     * dann greift die Tabelle.</p>
     *
     * <p>Die Tabelle bleibt also stehen, und zwar als Tabelle statt durchgängig abgeleitet: So ist
     * belegbar, dass sich am gewohnten deutschen {@code dd.MM.yyyy} nichts ändert. Im
     * deutschsprachigen Raum tut es das auch über den Geräteweg nicht — Deutschland, Österreich, die
     * Schweiz und Liechtenstein schreiben alle {@code dd.MM.yyyy}; {@code DateFormatsTest} nagelt das
     * fest.</p>
     *
     * @param device Sprache und Land des Geräts, oder {@code null} im Test
     */
    static void apply(String lang, Locale device) {
        apply(lang, device, SettingsStore.DATE_FORMAT_AUTO);
    }

    /**
     * Wie {@link #apply(String, Locale)}, aber ein fest gewähltes Muster aus
     * {@link SettingsStore#DATE_FORMATS_FIXED} geht vor. Die Sprache zählt dann nur noch für die
     * Monatsnamen; im Zahlendatum kommen keine vor.
     *
     * @param format Muster des Profils oder {@link SettingsStore#DATE_FORMAT_AUTO}
     */
    static void apply(String lang, Locale device, String format) {
        waehle(lang, device);
        if (format != null && java.util.Arrays.asList(SettingsStore.DATE_FORMATS_FIXED).contains(format)) {
            pattern = format;
        }
        // Nach jeder Änderung sind die zwischengespeicherten Formatierer ungültig – siehe cached().
        generation++;
    }

    private static void waehle(String lang, Locale device) {
        locale = LocaleManager.toLocale(lang);
        if (device != null && !device.getCountry().isEmpty()
                && device.getLanguage().equals(locale.getLanguage())) {
            String best = bestPattern(device);
            if (best != null) {
                locale = device;
                pattern = best;
                return;
            }
        }
        switch (lang == null ? "" : lang) {
            case LocaleManager.LANG_EN:
                pattern = PATTERN_EN;
                break;
            case LocaleManager.LANG_ES:
                pattern = PATTERN_ES;
                break;
            case LocaleManager.LANG_DE:
                pattern = PATTERN_DE;
                break;
            default:
                String best = bestPattern(locale);
                pattern = best == null ? PATTERN_DE : best;
                break;
        }
    }

    /** Das ortsübliche Zahlendatum; {@code null}, wenn Android nichts hergibt. */
    private static String bestPattern(Locale l) {
        String best = android.text.format.DateFormat.getBestDateTimePattern(l, "ddMMyyyy");
        return best == null || best.isEmpty() ? null : best;
    }

    /** Das gültige Muster – für Feldhinweise und für alles, was selbst formatieren muss. */
    public static String pattern() {
        return pattern;
    }

    /**
     * Die Formatierer, je Faden einmal gebaut statt bei jedem Aufruf.
     *
     * <p>{@link SimpleDateFormat} ist nicht fadensicher, sein Bau aber auch nicht umsonst: Muster
     * zerlegen und {@code DateFormatSymbols} laden. Aufgefallen ist das in der Buchungsliste – dort
     * ruft {@code BookingAdapter} die Formatierung in <i>jedem</i> {@code onBindViewHolder}, also für
     * jede Zeile beim Scrollen. Vorher hielt der Adapter einen eigenen Formatierer; mit dem Umzug
     * hierher entstand er plötzlich je Zeile neu.</p>
     *
     * <p>Ein {@link ThreadLocal} löst beides: geteilt wird nichts, gebaut wird trotzdem nur, wenn sich
     * Sprache oder Muster geändert haben. Der Zähler wird <b>vor</b> dem Bauen gelesen – ändert sich
     * die Sprache genau dazwischen, bleibt der Merker auf dem alten Stand und der nächste Aufruf baut
     * neu, statt den neuen Stand fälschlich als aktuell zu führen.</p>
     */
    private static final class Cached {
        int generation = -1;
        SimpleDateFormat date;
        SimpleDateFormat dateTime;
        SimpleDateFormat shortDate;
    }

    /** Zählt jede Änderung von Muster oder Sprache. */
    private static volatile int generation;

    private static final ThreadLocal<Cached> CACHE = ThreadLocal.withInitial(Cached::new);

    private static Cached cached() {
        Cached c = CACHE.get();
        int g = generation;
        if (c.generation != g) {
            String p = pattern;
            Locale l = locale;
            c.date = new SimpleDateFormat(p, l);
            c.dateTime = new SimpleDateFormat(p + " HH:mm", l);
            c.shortDate = new SimpleDateFormat(p.replaceAll("y+", "yy"), l);
            c.generation = g;
        }
        return c;
    }

    /** Ein Datum in der eingestellten Sprache. */
    public static String date(long millis) {
        return cached().date.format(new Date(millis));
    }

    /** Datum mit Uhrzeit; die Uhrzeit bleibt 24-stündig, wie überall sonst in der App. */
    public static String dateTime(long millis) {
        return cached().dateTime.format(new Date(millis));
    }

    /**
     * Kurzform mit zweistelligem Jahr, für Achsenbeschriftungen in den Diagrammen – dort stehen die
     * Beschriftungen dicht an dicht, und ein vierstelliges Jahr verdrängt die Nachbarn.
     *
     * <p>Die Jahresstellen werden aus dem gültigen Muster abgeleitet statt eigens hinterlegt, damit
     * Kurz- und Langform gar nicht erst auseinanderlaufen können.</p>
     */
    public static String shortDate(long millis) {
        return cached().shortDate.format(new Date(millis));
    }

    /**
     * Die Gegenrichtung zu {@link #date(long)} – aus <b>derselben</b> Quelle, damit ein Feld, das ein
     * Datum anzeigt, auch wieder lesen kann, was darin steht. Der Datumsfilter der Buchungsliste hängt
     * daran: Zeigte er englisch an und läse deutsch, wäre der Bereich falsch.
     */
    public static Date parse(String text) throws ParseException {
        return new SimpleDateFormat(pattern, locale).parse(text);
    }
}
