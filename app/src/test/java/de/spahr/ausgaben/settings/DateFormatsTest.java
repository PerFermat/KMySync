package de.spahr.ausgaben.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Das Datum muss der eingestellten Sprache folgen – und Deutsch dabei unverändert bleiben.
 *
 * <p>Bis 2.0 stand in zwölf Masken ein festes {@code dd.MM.yyyy}. Wer die App auf Englisch stellte,
 * bekam die Texte übersetzt und das Datum daneben weiter deutsch.</p>
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class DateFormatsTest {

    /**
     * Der Zustand ist statisch und überlebt die Testklasse – beim ersten Lauf hat das prompt
     * {@code SecurityTxRotationTest} umgeworfen, der ein deutsches Datum erwartet und nach diesen
     * Tests auf Englisch stand. Wer hier {@link DateFormats#apply} ruft, räumt hinterher auf.
     */
    @After
    public void zurueckAufDeutsch() {
        DateFormats.apply("de", null);
    }

    /** 3. Februar 2026 – Tag und Monat verschieden, sonst verriete die Reihenfolge nichts. */
    private static long derDritteFebruar() {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(2026, Calendar.FEBRUARY, 3, 12, 0, 0);
        return c.getTimeInMillis();
    }

    /**
     * Die Tabelle greift, wenn das Gerät nichts beisteuern kann – deshalb hier überall {@code null} als
     * Gerätesprache. Ohne diesen zweiten Parameter hinge der Test an der Sprache der Testumgebung.
     */
    @Test
    public void deutschBleibtWieGehabt() {
        DateFormats.apply("de", null);
        assertEquals("dd.MM.yyyy", DateFormats.pattern());
        assertEquals("03.02.2026", DateFormats.date(derDritteFebruar()));
    }

    @Test
    public void englischStelltDenMonatNachVorn() {
        DateFormats.apply("en", null);
        assertEquals("MM/dd/yyyy", DateFormats.pattern());
        assertEquals("02/03/2026", DateFormats.date(derDritteFebruar()));
    }

    @Test
    public void spanischSchreibtTagZuerstMitSchraegstrich() {
        DateFormats.apply("es", null);
        assertEquals("dd/MM/yyyy", DateFormats.pattern());
        assertEquals("03/02/2026", DateFormats.date(derDritteFebruar()));
    }

    /**
     * Der Grund für den ganzen Geräteweg: Englisch ist nicht gleich Englisch. Nur die USA schreiben den
     * Monat zuerst, alle übrigen englischsprachigen Länder den Tag. Der Fehler wäre still geblieben —
     * {@code 03/02} und {@code 02/03} sind beide gültige Daten, nur verschiedene.
     */
    @Test
    public void englischErbtDasLandDesGeraets() {
        DateFormats.apply("en", Locale.US);
        assertEquals("US: Monat zuerst", "02/03/2026", DateFormats.date(derDritteFebruar()));

        DateFormats.apply("en", Locale.UK);
        assertEquals("GB: Tag zuerst", "03/02/2026", DateFormats.date(derDritteFebruar()));
    }

    /** Im ganzen deutschen Sprachraum steht der Punkt – über den Geräteweg ändert sich nichts. */
    @Test
    public void deutschBleibtAuchUeberDasGeraetGleich() {
        for (String land : new String[]{"DE", "AT", "CH", "LI"}) {
            DateFormats.apply("de", new Locale("de", land));
            assertEquals("de-" + land, "03.02.2026", DateFormats.date(derDritteFebruar()));
        }
    }

    /**
     * Passt die gewählte Sprache nicht zum Gerät, gibt es kein Land, aus dem sich etwas ableiten ließe:
     * Ein Deutscher, der die App auf Englisch stellt, darf kein {@code dd.MM.yyyy} bekommen.
     */
    @Test
    public void fremdesGeraetelandWirdNichtVermischt() {
        DateFormats.apply("en", Locale.GERMANY);
        assertEquals("MM/dd/yyyy", DateFormats.pattern());
    }

    /** Die Uhrzeit bleibt 24-stündig, sonst stünde im Englischen plötzlich „AM". */
    @Test
    public void uhrzeitBleibtVierundzwanzigStuendig() {
        DateFormats.apply("en", null);
        assertTrue(DateFormats.dateTime(derDritteFebruar()).endsWith(" 12:00"));
    }

    /**
     * Die Zusicherung für den Datumsfilter: Was angezeigt wird, muss auch wieder lesbar sein. Liefen
     * Anzeige und Eingabe auseinander, wäre der gewählte Zeitraum still falsch.
     */
    @Test
    public void hinUndZurueckErgibtDenselbenTag() throws Exception {
        for (String lang : new String[]{"de", "en", "es", "fr"}) {
            DateFormats.apply(lang, null);
            long t = derDritteFebruar();
            Calendar zurueck = Calendar.getInstance();
            zurueck.setTime(DateFormats.parse(DateFormats.date(t)));
            assertEquals(lang + ": Jahr", 2026, zurueck.get(Calendar.YEAR));
            assertEquals(lang + ": Monat", Calendar.FEBRUARY, zurueck.get(Calendar.MONTH));
            assertEquals(lang + ": Tag", 3, zurueck.get(Calendar.DAY_OF_MONTH));
        }
    }

    /** Nachgeladene Sprachen gibt es auch – für die fragen wir Android nach dem ortsüblichen Muster. */
    @Test
    public void unbekannteSpracheBekommtEinMuster() {
        DateFormats.apply("fr", null);
        assertFalse("Rückfall lieferte kein Muster", DateFormats.pattern().isEmpty());
    }

    // ---- Fest gewähltes Format je Profil (Issue #20) ----

    @Test
    public void festesFormatGehtVorDieSprache() {
        DateFormats.apply("en", null, "dd/MM/yyyy");
        assertEquals("03/02/2026", DateFormats.date(derDritteFebruar()));
        DateFormats.apply("de", null, "MM/dd/yyyy");
        assertEquals("02/03/2026", DateFormats.date(derDritteFebruar()));
        DateFormats.apply("es", null, "yyyy-MM-dd");
        assertEquals("2026-02-03", DateFormats.date(derDritteFebruar()));
        assertEquals("26-02-03", DateFormats.shortDate(derDritteFebruar()));
        DateFormats.apply("en", null, "dd.MM.yyyy");
        assertEquals("03.02.2026 12:00", DateFormats.dateTime(derDritteFebruar()));
    }

    @Test
    public void festesFormatGehtAuchVorDasGeraeteland() {
        DateFormats.apply("en", Locale.US, "dd/MM/yyyy");
        assertEquals("03/02/2026", DateFormats.date(derDritteFebruar()));
    }

    @Test
    public void automatischUndUnbekanntesBleibenBeiDerSprache() {
        DateFormats.apply("en", null, SettingsStore.DATE_FORMAT_AUTO);
        assertEquals("02/03/2026", DateFormats.date(derDritteFebruar()));
        DateFormats.apply("de", null, "d-M-y");   // nicht in der Liste
        assertEquals("03.02.2026", DateFormats.date(derDritteFebruar()));
        DateFormats.apply("de", null, null);
        assertEquals("03.02.2026", DateFormats.date(derDritteFebruar()));
    }

    @Test
    public void eingabeLiestDasGewaehlteFormat() throws Exception {
        for (String muster : SettingsStore.DATE_FORMATS_FIXED) {
            DateFormats.apply("en", null, muster);
            String text = DateFormats.date(derDritteFebruar());
            Calendar c = Calendar.getInstance();
            c.setTime(DateFormats.parse(text));
            assertEquals(muster, 3, c.get(Calendar.DAY_OF_MONTH));
            assertEquals(muster, Calendar.FEBRUARY, c.get(Calendar.MONTH));
        }
    }

    @Test
    public void einstellungWirdJeProfilGespeichertUndGeprueft() {
        android.content.Context ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext();
        SettingsStore s = new SettingsStore(ctx);
        assertEquals(SettingsStore.DATE_FORMAT_AUTO, s.getDateFormat());
        s.setDateFormat("yyyy-MM-dd");
        assertEquals("yyyy-MM-dd", s.getDateFormat());
        DateFormats.refresh(ctx);
        assertEquals("yyyy-MM-dd", DateFormats.pattern());
        s.setDateFormat("Unsinn");
        assertEquals(SettingsStore.DATE_FORMAT_AUTO, s.getDateFormat());
    }

    /**
     * Wächter gegen den Rückfall ins Alte.
     *
     * <p>Die umgestellten Stellen sind das eine, aber nichts hindert die nächste Maske daran, wieder
     * ein eigenes {@code new SimpleDateFormat("dd.MM.yyyy", …)} anzulegen – und aufgefallen wäre das
     * erst einem spanischen Nutzer. Beim ersten Lauf hat diese Prüfung prompt zwei Stellen gefunden,
     * die vorher niemand gesehen hatte: die Achsenbeschriftungen in {@code AnalysisActivity} und
     * {@code ScheduledChartActivity} mit {@code dd.MM.yy}. Wer nur nach {@code dd.MM.yyyy} sucht,
     * übersieht sie.</p>
     *
     * <p>Durchsucht wird das <b>ganze</b> Paket, nicht nur {@code ui}. Anfangs war es nur {@code ui},
     * und genau dort lag die Lücke: {@code WidgetLarge} hielt ein {@code static SimpleDateFormat} mit
     * {@code "dd.MM."} — fest deutsch, und weil es statisch ist, teilen sich zwei gleichzeitig
     * auffrischende Widgets ein Objekt, das nicht fadensicher ist. Der Wächter hätte es gefunden,
     * wenn er dort hingesehen hätte.</p>
     *
     * <p>Ausgenommen wird jetzt <b>ausdrücklich</b> statt über den Suchpfad — eine Liste, die man
     * liest, statt einer Auslassung, die man übersieht:</p>
     *
     * <ul>
     *   <li>Die Pakete {@code export} und {@code util}: Das CSV-Format ist im Handbuch als deutsch
     *       festgeschrieben, und in {@code TextValues} steht {@code dd.MM.yyyy} in einer
     *       <i>Kandidatenliste</i> zum Deuten eingelesener Texte — das Gegenteil eines Fehlers.</li>
     *   <li>Maschinenformate: {@code yyyyMMdd-HHmmss} für sortierbare Dateinamen und das ISO-Datum
     *       {@code yyyy-MM-dd}, in dem KMyMoney seine Dateien schreibt. Beide enthalten „dd", sollen
     *       aber gerade <b>nicht</b> der Anzeigesprache folgen: Sie gehören der Datei, nicht dem
     *       Leser.</li>
     * </ul>
     *
     * <p>Kommentare fallen vorher heraus — sonst schlüge der Wächter am Javadoc von
     * {@link DateFormats} an, das die alte Schreibweise erklärt.</p>
     */
    @Test
    public void keineNeueMaskeFormatiertDasDatumSelbst() throws IOException {
        Path wurzel = Paths.get("src/main/java/de/spahr/ausgaben");
        assertTrue("Pfad " + wurzel.toAbsolutePath() + " nicht gefunden", Files.isDirectory(wurzel));

        List<String> treffer = new ArrayList<>();
        try (Stream<Path> dateien = Files.walk(wurzel)) {
            for (Path f : (Iterable<Path>) dateien.filter(p -> p.toString().endsWith(".java"))::iterator) {
                String pfad = f.toString().replace('\\', '/');
                if (pfad.contains("/export/") || pfad.contains("/util/")) {
                    continue;
                }
                String quelle = new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
                String code = quelle.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("SimpleDateFormat\\(\\s*\"([^\"]*)\"")
                        .matcher(code);
                // Das Systemformat an DateFormats vorbei: folgt weder der Sprache der App noch dem im
                // Profil gewählten Format (Issue #20 fand vier solche Stellen und zwei mit Uhrzeit).
                java.util.regex.Matcher sys = java.util.regex.Pattern
                        .compile("DateFormat\\s*\\.\\s*get(Date|DateTime)Instance\\s*\\(")
                        .matcher(code);
                while (sys.find()) {
                    treffer.add(f.getFileName() + ": " + sys.group());
                }
                while (m.find()) {
                    String muster = m.group(1);
                    if (muster.contains("dd")
                            && !muster.contains("yyyyMMdd")
                            && !muster.contains("yyyy-MM-dd")) {
                        treffer.add(f.getFileName() + ": \"" + muster + "\"");
                    }
                }
            }
        }
        assertEquals("Datum bitte über DateFormats formatieren, nicht je Maske neu",
                "[]", treffer.toString());
    }
}
