package de.spahr.ausgaben.export;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.spahr.ausgaben.db.Booking;

/**
 * Mischbuchungen aus KMyMoney (Issue #22): Kategorien und eine Umbuchung in einer Transaktion.
 * Grundlage ist {@code src/test/resources/kmy/mixed-split.xml}.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class KmyMischbuchungTest {

    private static final String T1 = "T000000000000000001";

    private final Context ctx = ApplicationProvider.getApplicationContext();

    private KmyDocument doc() throws Exception {
        return new KmyDocument(KmyRobustnessTest.fixture("mixed-split.xml"), ctx);
    }

    private static Booking am(List<Booking> liste, String datum) {
        for (Booking b : liste) {
            if (b.createdAt == KmyDocument.parseKmyDate(datum)) {
                return b;
            }
        }
        throw new AssertionError("keine Buchung am " + datum);
    }

    private static String blockOf(String xml, String txId) {
        int start = xml.lastIndexOf("<TRANSACTION", xml.indexOf("id=\"" + txId + "\""));
        return xml.substring(start, xml.indexOf("</TRANSACTION>", start));
    }

    /** Konto und Betrag jedes Splits, in der Reihenfolge der Datei. */
    private static String splits(String block) {
        StringBuilder sb = new StringBuilder();
        Matcher sp = Pattern.compile("<SPLIT [^>]*>").matcher(block);
        while (sp.find()) {
            Matcher a = Pattern.compile(" account=\"([^\"]+)\"").matcher(sp.group());
            Matcher v = Pattern.compile(" value=\"([^\"]+)\"").matcher(sp.group());
            assertTrue(a.find());
            assertTrue(v.find());
            sb.append(a.group(1)).append('=').append(v.group(1)).append(' ');
        }
        return sb.toString().trim();
    }

    // ---- Import ----

    /** Das Konto mit dem größten Anteil trägt die Kategorien – mit ihren echten Beträgen. */
    @Test
    public void besitzerSiehtDieKategorienMitIhrenEchtenBetraegen() throws Exception {
        Booking b = am(new KmyImporter(doc(), ctx).bookingsForAccount("Girokonto"), "2026-01-05");
        assertTrue(b.mixedSplit);
        assertFalse(b.isTransfer);
        assertFalse(b.isIncome);
        assertEquals(38500, b.amountCents);
        assertEquals(2, b.parts.size());
        assertEquals("Miete", b.parts.get(0).category);
        assertEquals(35000, b.parts.get(0).amountCents);
        assertEquals("Strom", b.parts.get(1).category);
        assertEquals(4000, b.parts.get(1).amountCents);
        assertEquals("Miete", b.category);
        assertEquals("Vermieter", b.payee);
    }

    /** Das andere Konto sieht nur die Umbuchung – keine Kategorie, also auch keine Doppelzählung. */
    @Test
    public void dasAndereKontoSiehtNurDieUmbuchung() throws Exception {
        Booking b = am(new KmyImporter(doc(), ctx).bookingsForAccount("Bargeld"), "2026-01-05");
        assertTrue(b.mixedSplit);
        assertTrue(b.isTransfer);
        assertFalse(b.isIncome);
        assertEquals(500, b.amountCents);
        assertEquals("Girokonto", b.transferAccount);
        assertEquals("", b.category);
        assertNull(b.parts);
    }

    /** Mit nur einer Kategorie: ein Teil mit dem vollen Kategoriebetrag, nicht dem Kontobetrag. */
    @Test
    public void eineKategorie_bleibtMitIhremVollenBetrag() throws Exception {
        KmyImporter imp = new KmyImporter(doc(), ctx);
        Booking giro = am(imp.bookingsForAccount("Girokonto"), "2026-01-06");
        assertTrue(giro.mixedSplit);
        assertEquals(9500, giro.amountCents);
        assertEquals(1, giro.parts.size());
        assertEquals("Miete", giro.parts.get(0).category);
        assertEquals(10000, giro.parts.get(0).amountCents);
        Booking bar = am(imp.bookingsForAccount("Bargeld"), "2026-01-06");
        assertTrue(bar.isTransfer);
        assertEquals("Girokonto", bar.transferAccount);
    }

    @Test
    public void gewoehnlicheSplitbuchung_bleibtWieSieWar() throws Exception {
        Booking b = am(new KmyImporter(doc(), ctx).bookingsForAccount("Girokonto"), "2026-01-07");
        assertFalse(b.mixedSplit);
        assertEquals(3000, b.amountCents);
        assertEquals(2, b.parts.size());
    }

    // ---- Export ----

    private static Booking bearbeitet(String konto, long signiert, String notiz) {
        Booking b = new Booking();
        b.id = 7;
        b.account = konto;
        b.payee = "Vermieter";
        b.amountCents = Math.abs(signiert) + 100; // geändert: darf nicht in der Datei landen
        b.createdAt = KmyDocument.parseKmyDate("2026-01-05");
        b.note = notiz;
        b.mixedSplit = true;
        b.edited = true;
        b.origAccount = konto;
        b.origSignedCents = signiert;
        b.origCreatedAt = b.createdAt;
        b.origPayee = "Vermieter";
        return b;
    }

    private void exportBehaeltAlleSplits(Booking b) throws Exception {
        KmyDocument d = doc();
        KmyExporter.Result r = new KmyExporter(d, ctx).build(Collections.emptyList(),
                Collections.singletonList(b), new HashMap<>());
        assertEquals(Collections.singletonList(7L), r.writtenIds);
        String vorher = blockOf(d.xml(), T1);
        String nachher = blockOf(r.xml, T1);
        assertEquals(splits(vorher), splits(nachher));
        assertTrue(nachher, nachher.contains("memo=\"neue Notiz\""));
        KmyExportCheck.pruefen(d.xml(), r.xml, KmyDocument.gzip(r.xml), r.aenderungen);
    }

    /** Die Seite mit den Kategorien: neu gebaut fehlte der Bargeld-Split. */
    @Test
    public void exportAendertNurDieNotiz_vonDerKategorieSeite() throws Exception {
        Booking b = bearbeitet("Girokonto", -38500, "neue Notiz");
        b.category = "Miete";
        exportBehaeltAlleSplits(b);
    }

    /** Die Umbuchungs-Seite: neu gebaut wäre daraus eine nackte Umbuchung geworden. */
    @Test
    public void exportAendertNurDieNotiz_vonDerUmbuchungsSeite() throws Exception {
        Booking b = bearbeitet("Bargeld", -500, "neue Notiz");
        b.isTransfer = true;
        b.transferAccount = "Girokonto";
        exportBehaeltAlleSplits(b);
    }

    // ---- Die Regel ----

    @Test
    public void regel_erkenntNurEchteMischungen() {
        // Konto, Konto, Kategorie → gemischt.
        assertTrue(KmyMischbuchung.gemischt(ids("G", "B", "M"), new int[]{1, 3, 13}, new long[]{-95, -5, 100}));
        // Gewöhnliche Splitbuchung und gewöhnliche Umbuchung nicht.
        assertFalse(KmyMischbuchung.gemischt(ids("G", "M", "S"), new int[]{1, 13, 13}, new long[]{-30, 20, 10}));
        assertFalse(KmyMischbuchung.gemischt(ids("G", "B"), new int[]{1, 3}, new long[]{-10, 10}));
        // Dividende: Wertpapier-Split ohne Betrag zählt nicht als Konto.
        assertFalse(KmyMischbuchung.gemischt(ids("G", "W", "E"), new int[]{1, 15, 12}, new long[]{50, 0, -50}));
        // Wertpapierkauf mit Gebühr hat seine eigene Regel.
        assertFalse(KmyMischbuchung.gemischt(ids("G", "W", "M"), new int[]{1, 15, 13}, new long[]{-1010, 1000, 10}));
        // Ein Konto-Split ohne Betrag macht noch keine Umbuchung.
        assertFalse(KmyMischbuchung.gemischt(ids("G", "B", "M"), new int[]{1, 3, 13}, new long[]{-10, 0, 10}));
        // Zwei Splits auf dasselbe Konto sind ein Konto, keine Umbuchung.
        assertFalse(KmyMischbuchung.gemischt(ids("G", "G", "M"), new int[]{1, 1, 13}, new long[]{-60, -40, 100}));
    }

    @Test
    public void regel_besitzerIstDasErsteKontoDerDatei() {
        // Kategorien dazwischen zählen nicht; das erste Konto gewinnt, auch mit dem kleineren Betrag.
        assertEquals("B", KmyMischbuchung.besitzer(ids("M", "B", "U"), new int[]{13, 3, 10},
                new long[]{-50, -450, 500}));
        // Ein Konto ohne Betrag – oder dessen Splits sich aufheben – bewegt nichts.
        assertEquals("B", KmyMischbuchung.besitzer(ids("G", "M", "B"), new int[]{1, 13, 3}, new long[]{0, 10, -10}));
        assertEquals("B", KmyMischbuchung.besitzer(ids("G", "G", "B", "M"), new int[]{1, 1, 3, 13},
                new long[]{-5, 5, -10, 10}));
        assertNull(KmyMischbuchung.besitzer(ids("M", "E"), new int[]{13, 12}, new long[]{10, -10}));
    }

    @Test
    public void regel_umbuchungAufMehrereKonten() {
        assertTrue(KmyMischbuchung.mehrkontoUmbuchung(ids("G", "B", "S"), new int[]{1, 3, 1},
                new long[]{-100, 30, 70}));
        assertFalse(KmyMischbuchung.mehrkontoUmbuchung(ids("G", "B"), new int[]{1, 3}, new long[]{-100, 100}));
        // Zwei Splits aufs selbe Konto: weiterhin nur zwei Konten.
        assertFalse(KmyMischbuchung.mehrkontoUmbuchung(ids("G", "G", "B"), new int[]{1, 1, 3},
                new long[]{-60, -40, 100}));
        // Mit Kategorie ist es eine Mischbuchung, keine reine Umbuchung.
        assertFalse(KmyMischbuchung.mehrkontoUmbuchung(ids("G", "B", "S", "M"), new int[]{1, 3, 1, 13},
                new long[]{-100, 30, 50, 20}));
        assertTrue(KmyMischbuchung.geschuetzt(ids("G", "B", "S", "M"), new int[]{1, 3, 1, 13},
                new long[]{-100, 30, 50, 20}));
    }

    private static String[] ids(String... ids) {
        return ids;
    }

    /**
     * Die Testbuchung aus der Praxis: im Kontoblatt Bargeld erfasst, Umbuchung auf ein Konto mit
     * größerem Betrag. Die Kategorie bleibt bei Bargeld, das Gegenkonto sieht nur die Umbuchung.
     */
    @Test
    public void erfasstImBargeld_kategorieBleibtBeimBargeld() throws Exception {
        KmyImporter imp = new KmyImporter(doc(), ctx);
        Booking bar = am(imp.bookingsForAccount("Bargeld"), "2026-01-08");
        assertTrue(bar.mixedSplit);
        assertFalse(bar.isTransfer);
        assertFalse(bar.isIncome);
        assertEquals(45000, bar.amountCents);
        assertEquals(1, bar.parts.size());
        assertEquals("Strom", bar.parts.get(0).category);
        assertEquals(-5000, bar.parts.get(0).amountCents); // Erstattung auf der Ausgabekategorie
        assertEquals(Boolean.FALSE, bar.parts.get(0).categoryIsIncome);

        Booking umlauf = am(imp.bookingsForAccount("Umlaufvermögen"), "2026-01-08");
        assertTrue(umlauf.mixedSplit);
        assertTrue(umlauf.isTransfer);
        assertTrue(umlauf.isIncome);
        assertEquals(50000, umlauf.amountCents);
        assertEquals("Bargeld", umlauf.transferAccount);
        assertNull(umlauf.parts);
    }

    // ---- Fälle aus dem Vergleichstest zu PR #18 ----

    /** Zwei Splits aufs selbe Konto zählen zusammen; die Mischbuchung bleibt beim Girokonto. */
    @Test
    public void mehrereSplitsAufsSelbeKonto_inEinerMischbuchung() throws Exception {
        KmyImporter imp = new KmyImporter(doc(), ctx);
        Booking giro = am(imp.bookingsForAccount("Girokonto"), "2026-01-09");
        assertTrue(giro.mixedSplit);
        assertFalse(giro.isTransfer);
        assertEquals(100000, giro.amountCents);
        assertEquals(1, giro.parts.size());
        assertEquals("Miete", giro.parts.get(0).category);
        assertEquals(20000, giro.parts.get(0).amountCents);
        Booking umlauf = am(imp.bookingsForAccount("Umlaufvermögen"), "2026-01-09");
        assertTrue(umlauf.isTransfer);
        assertEquals(80000, umlauf.amountCents);
        assertEquals("Girokonto", umlauf.transferAccount);
    }

    /** Zwei Splits aufs selbe Konto ohne weiteres Konto: gewöhnliche Ausgabe, nicht gesperrt. */
    @Test
    public void mehrereSplitsAufsSelbeKonto_ohneUmbuchung() throws Exception {
        Booking b = am(new KmyImporter(doc(), ctx).bookingsForAccount("Girokonto"), "2026-01-10");
        assertFalse(b.mixedSplit);
        assertFalse(b.isTransfer);
        assertFalse(b.isIncome);
        assertEquals(10000, b.amountCents);
        assertEquals("Miete", b.category);
    }

    /** Umbuchung auf drei Konten: jede Seite eine gesperrte Umbuchung mit ihrem eigenen Betrag. */
    @Test
    public void umbuchungAufDreiKonten() throws Exception {
        KmyImporter imp = new KmyImporter(doc(), ctx);
        Booking giro = am(imp.bookingsForAccount("Girokonto"), "2026-01-11");
        assertTrue(giro.mixedSplit);
        assertTrue(giro.isTransfer);
        assertFalse(giro.isIncome);
        assertEquals(10000, giro.amountCents);
        assertEquals("Bargeld, Sparbuch", giro.transferAccount);
        assertEquals("", giro.category);
        Booking bar = am(imp.bookingsForAccount("Bargeld"), "2026-01-11");
        assertTrue(bar.mixedSplit);
        assertTrue(bar.isTransfer);
        assertTrue(bar.isIncome);
        assertEquals(3000, bar.amountCents);
        assertEquals("Girokonto, Sparbuch", bar.transferAccount);
    }

    /** Ein Konto ohne Betrag ist keine Gegenbuchung: die Kategorie bleibt erhalten. */
    @Test
    public void kontoOhneBetrag_verdecktDieKategorieNicht() throws Exception {
        Booking b = am(new KmyImporter(doc(), ctx).bookingsForAccount("Girokonto"), "2026-01-12");
        assertFalse(b.mixedSplit);
        assertFalse(b.isTransfer);
        assertEquals(10000, b.amountCents);
        assertEquals("Miete", b.category);
        assertEquals(Boolean.FALSE, b.categoryIsIncome);
    }

    /** Die Umbuchung auf drei Konten wird beim Export nicht neu gebaut, nur die Notiz kommt dazu. */
    @Test
    public void exportAendertNurDieNotiz_beiUmbuchungAufDreiKonten() throws Exception {
        KmyDocument d = doc();
        Booking b = bearbeitet("Girokonto", -10000, "neue Notiz");
        b.createdAt = KmyDocument.parseKmyDate("2026-01-11");
        b.origCreatedAt = b.createdAt;
        b.origPayee = "";
        b.payee = "";
        b.isTransfer = true;
        b.transferAccount = "Bargeld, Sparbuch";
        KmyExporter.Result r = new KmyExporter(d, ctx).build(Collections.emptyList(),
                Collections.singletonList(b), new HashMap<>());
        String t7 = "T000000000000000007";
        assertEquals(Collections.singletonList(7L), r.writtenIds);
        assertEquals(splits(blockOf(d.xml(), t7)), splits(blockOf(r.xml, t7)));
        assertTrue(blockOf(r.xml, t7).contains("memo=\"neue Notiz\""));
        KmyExportCheck.pruefen(d.xml(), r.xml, KmyDocument.gzip(r.xml), r.aenderungen);
    }
    // ---- Konto ohne Betrag: die andere Seite ----

    /**
     * Die Seite des Kontos, das in der Transaktion 0 € bewegt (Girokonto −100, Bargeld 0, Miete +100):
     * früher eine bearbeitbare „Ausgabe" über 0,00 mit „Girokonto" als Kategorie. Neu gebaut hätte sie
     * die Transaktion auf Bargeld 0 zusammengeschrumpft. Jetzt eine gesperrte Umbuchung zum Girokonto.
     */
    @Test
    public void kontoOhneBetrag_eigeneSeiteIstGesperrteUmbuchung() throws Exception {
        Booking b = am(new KmyImporter(doc(), ctx).bookingsForAccount("Bargeld"), "2026-01-12");
        assertTrue(b.mixedSplit);
        assertTrue(b.isTransfer);
        assertEquals(0, b.amountCents);
        assertEquals("Girokonto", b.transferAccount);
        assertEquals("", b.category);
        assertNull(b.parts);
    }

    /** Eine schon vor der Sperre eingelesene 0-€-Seite: der Export entscheidet an der Datei. */
    @Test
    public void exportAendertNurDieNotiz_beiKontoOhneBetrag() throws Exception {
        KmyDocument d = doc();
        Booking b = bearbeitet("Bargeld", 0, "neue Notiz");
        b.mixedSplit = false; // so lag sie vor der Sperre in der App
        b.amountCents = 0;
        b.createdAt = KmyDocument.parseKmyDate("2026-01-12");
        b.origCreatedAt = b.createdAt;
        b.origPayee = "";
        b.payee = "Girokonto";
        b.category = "Girokonto";
        KmyExporter.Result r = new KmyExporter(d, ctx).build(Collections.emptyList(),
                Collections.singletonList(b), new HashMap<>());
        String t8 = "T000000000000000008";
        assertEquals(Collections.singletonList(7L), r.writtenIds);
        assertEquals(splits(blockOf(d.xml(), t8)), splits(blockOf(r.xml, t8)));
        assertTrue(blockOf(r.xml, t8).contains("memo=\"neue Notiz\""));
        KmyExportCheck.pruefen(d.xml(), r.xml, KmyDocument.gzip(r.xml), r.aenderungen);
    }

    /** Die Seite mit Betrag bleibt frei: das Girokonto darf seine Buchung weiter ändern. */
    @Test
    public void kontoOhneBetrag_dieSeiteMitBetragBleibtFrei() {
        assertFalse(KmyMischbuchung.ohneBetrag("G", ids("G", "B", "M"), new int[]{1, 3, 13},
                new long[]{-100, 0, 100}));
        assertTrue(KmyMischbuchung.ohneBetrag("B", ids("G", "B", "M"), new int[]{1, 3, 13},
                new long[]{-100, 0, 100}));
        // Splits, die sich aufheben, zählen wie 0.
        assertTrue(KmyMischbuchung.ohneBetrag("B", ids("G", "B", "B", "M"), new int[]{1, 3, 3, 13},
                new long[]{-100, -5, 5, 100}));
        // Bewegt sonst niemand etwas, ist es eine gewöhnliche Buchung über 0 €.
        assertFalse(KmyMischbuchung.ohneBetrag("B", ids("B", "M"), new int[]{3, 13}, new long[]{0, 0}));
        // Ein Konto, das gar nicht vorkommt.
        assertFalse(KmyMischbuchung.ohneBetrag("X", ids("G", "M"), new int[]{1, 13}, new long[]{-1, 1}));
    }

    // ---- Löschen ----

    private KmyExporter.DeleteResult loesche(KmyDocument d, String konto, long signiert, String datum,
                                             String empfaenger) {
        de.spahr.ausgaben.db.KmyPendingDelete v = new de.spahr.ausgaben.db.KmyPendingDelete(konto, signiert,
                KmyDocument.parseKmyDate(datum), empfaenger, 0);
        v.id = 3;
        return new KmyExporter(d, ctx).removeTransactions(d.xml(), Collections.singletonList(v));
    }

    /** Löschen träfe die ganze Transaktion, also auch Girokonto und Miete: bleibt stehen. */
    @Test
    public void loeschenLaesstDieTransaktionStehen_beiKontoOhneBetrag() throws Exception {
        KmyDocument d = doc();
        KmyExporter.DeleteResult r = loesche(d, "Bargeld", 0, "2026-01-12", "");
        assertTrue(r.resolvedIds.isEmpty());
        assertEquals(Collections.singletonList(3L), r.lockedIds);
        assertEquals(d.xml(), r.xml);
    }

    /** Ebenso eine Mischbuchung, die noch vor der Sperre eingelesen wurde. */
    @Test
    public void loeschenLaesstDieTransaktionStehen_beiMischbuchung() throws Exception {
        KmyDocument d = doc();
        KmyExporter.DeleteResult r = loesche(d, "Bargeld", -500, "2026-01-05", "Vermieter");
        assertTrue(r.resolvedIds.isEmpty());
        assertEquals(Collections.singletonList(3L), r.lockedIds);
        assertEquals(1, r.lockedSkipped.size());
        assertEquals(d.xml(), r.xml);
    }

    /** Eine gewöhnliche Splitbuchung löscht der Export weiterhin. */
    @Test
    public void loeschenWirktWeiter_beiGewoehnlicherSplitbuchung() throws Exception {
        KmyDocument d = doc();
        KmyExporter.DeleteResult r = loesche(d, "Girokonto", -3000, "2026-01-07", "Vermieter");
        assertEquals(Collections.singletonList(3L), r.resolvedIds);
        assertTrue(r.lockedIds.isEmpty());
        assertFalse(r.xml.contains("T000000000000000003"));
    }
}
