package de.spahr.ausgaben.export;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Erkennt KMyMoney-Transaktionen, die die App nicht als eine einfache Buchung abbilden kann – und die
 * sie deshalb nie neu bauen darf:
 * <ul>
 *   <li><b>Mischbuchung</b> (Issue #22): Kategorien <b>und</b> eine Umbuchung zwischen Konten, zum
 *       Beispiel Konto A1 −385, Konto A2 −5, Kategorie C1 +350, Kategorie C2 +40.</li>
 *   <li><b>Umbuchung auf mehrere Konten</b>: drei oder mehr Konten, keine Kategorie, zum Beispiel
 *       Bank −100, Bargeld +30, Sparbuch +70.</li>
 * </ul>
 *
 * <p>Gezählt werden <b>Konten</b>, nicht Split-Zeilen: Zwei Splits auf dasselbe Konto (Bank −60 und
 * Bank −40) sind ein Konto mit −100. Ein Konto, dessen Splits sich zu 0 aufheben, zählt nicht mit.</p>
 *
 * <p>Für eine Mischbuchung gilt beim Einlesen: Die Kategorien gehören genau <b>einem</b> Konto, dem
 * {@linkplain #besitzer Besitzer} – dort erscheinen sie als Teile, mit ihren echten Beträgen. Jedes
 * andere beteiligte Konto sieht eine reine Umbuchung zum Besitzer; so zählt keine Kategorie doppelt,
 * und jeder Kontostand stimmt. In der App sind beide Arten bis auf Notiz und Stichwörter gesperrt, und
 * der Export ändert an der Transaktion nie mehr als diese beiden Angaben.</p>
 *
 * <p>Bewusst ohne Android und ohne Datei: die eine Regel, die Import und Export teilen.</p>
 */
public final class KmyMischbuchung {

    private KmyMischbuchung() {
    }

    /** Kategorie (12 = Einnahme, 13 = Ausgabe)? */
    static boolean istKategorie(int type) {
        return type == 12 || type == 13;
    }

    /** Konto im Sinne einer Umbuchung: keine Kategorie und kein Wertpapier (Typ 15, eigene Regel). */
    static boolean istKonto(int type) {
        return !istKategorie(type) && type != 15;
    }

    /**
     * Die Konten der Transaktion mit ihrem Saldo, in der Reihenfolge, in der sie zuerst in der Datei
     * stehen. Mehrere Splits auf dasselbe Konto werden zusammengezählt.
     */
    static Map<String, Long> kontoSalden(String[] ids, int[] types, long[] cents) {
        Map<String, Long> out = new LinkedHashMap<>();
        for (int i = 0; i < types.length; i++) {
            if (istKonto(types[i])) {
                out.merge(ids[i], cents[i], Long::sum);
            }
        }
        return out;
    }

    /** Wie viele Konten bewegen wirklich Geld (Saldo ≠ 0)? */
    private static int bewegteKonten(String[] ids, int[] types, long[] cents) {
        int n = 0;
        for (long saldo : kontoSalden(ids, types, cents).values()) {
            if (saldo != 0) {
                n++;
            }
        }
        return n;
    }

    /** Ein Wertpapier mit Betrag (Kauf/Verkauf) – dafür hat der Import seine eigene Regel. */
    private static boolean wertpapierMitBetrag(int[] types, long[] cents) {
        for (int i = 0; i < types.length; i++) {
            if (types[i] == 15 && cents[i] != 0) {
                return true;
            }
        }
        return false;
    }

    private static boolean kategorieMitBetrag(int[] types, long[] cents) {
        for (int i = 0; i < types.length; i++) {
            if (istKategorie(types[i]) && cents[i] != 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * Ist die Transaktion eine Mischbuchung? Wenigstens eine Kategorie mit Betrag und wenigstens zwei
     * Konten, die Geld bewegen; kein Wertpapier mit Betrag.
     *
     * @param ids   die Konto-ids aller Splits der Transaktion
     * @param types die Kontotypen derselben Splits
     * @param cents die Beträge ({@code value}) derselben Splits, in Cent
     */
    public static boolean gemischt(String[] ids, int[] types, long[] cents) {
        return !wertpapierMitBetrag(types, cents) && kategorieMitBetrag(types, cents)
                && bewegteKonten(ids, types, cents) >= 2;
    }

    /**
     * Ist die Transaktion eine Umbuchung auf mehrere Konten? Keine Kategorie und kein Wertpapier mit
     * Betrag, aber drei oder mehr Konten, die Geld bewegen. Die App kennt je Umbuchung nur ein
     * Gegenkonto.
     */
    public static boolean mehrkontoUmbuchung(String[] ids, int[] types, long[] cents) {
        return !wertpapierMitBetrag(types, cents) && !kategorieMitBetrag(types, cents)
                && bewegteKonten(ids, types, cents) >= 3;
    }

    /** Darf die App diese Transaktion nur an Notiz und Stichwörtern ändern, nie neu bauen? */
    public static boolean geschuetzt(String[] ids, int[] types, long[] cents) {
        return gemischt(ids, types, cents) || mehrkontoUmbuchung(ids, types, cents);
    }

    /**
     * Steht {@code konto} in der Transaktion, ohne Geld zu bewegen, während andere Splits es tun? Etwa
     * Girokonto −100, <b>Bargeld 0</b>, Miete +100. Für die Transaktion selbst ist das keine Mischbuchung:
     * Das Girokonto darf seine Buchung ändern, neu gebaut fällt nur der leere Bargeld-Split weg. Die
     * Seite des Bargelds dagegen kennt weder das Girokonto noch die Miete – neu gebaut, gelöscht oder
     * bearbeitet von dort aus ginge die ganze Transaktion verloren. Diese Seite ist darum gesperrt wie
     * eine Mischbuchung. Splits auf dasselbe Konto, die sich aufheben, zählen wie 0.
     *
     * @param konto die Konto-id, von der aus die Transaktion betrachtet wird
     */
    public static boolean ohneBetrag(String konto, String[] ids, int[] types, long[] cents) {
        Long saldo = kontoSalden(ids, types, cents).get(konto);
        if (saldo == null || saldo != 0) {
            return false;
        }
        for (int i = 0; i < ids.length; i++) {
            if (!konto.equals(ids[i]) && cents[i] != 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * Das Konto, dem die Kategorien einer Mischbuchung zugeschlagen werden: das <b>erste</b> Konto in
     * der Reihenfolge der Datei, das Geld bewegt. KMyMoney schreibt den Split des Kontoblatts, in dem
     * die Buchung erfasst wurde, zuerst – also das Konto, bei dem der Nutzer die Kategorien auch erwartet
     * („Bargeld: Büroartikel 50 und Umbuchung 500 auf Umlaufvermögen"). Nach dem größten Betrag zu
     * gehen, landeten sie dort beim Gegenkonto, das womöglich gar nicht in die App eingelesen wird. Für
     * jedes beteiligte Konto ergibt die Regel dasselbe – darauf kommt es an, sonst zählte eine Kategorie
     * doppelt oder gar nicht.
     *
     * @return die Konto-id, oder {@code null}, wenn kein Konto Geld bewegt
     */
    public static String besitzer(String[] ids, int[] types, long[] cents) {
        for (Map.Entry<String, Long> e : kontoSalden(ids, types, cents).entrySet()) {
            if (e.getValue() != 0) {
                return e.getKey();
            }
        }
        return null;
    }
}
