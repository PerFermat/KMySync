package de.spahr.ausgaben.export;

/**
 * Erkennt eine KMyMoney-Transaktion, die Kategorien <b>und</b> eine Umbuchung zwischen Konten in sich
 * vereint (Issue #22) – zum Beispiel: Konto A1 −385, Konto A2 −5, Kategorie C1 +350, Kategorie C2 +40.
 * Die App kennt je Buchung nur Ausgabe, Einnahme oder Umbuchung; so eine Transaktion lässt sich in ihr
 * weder anlegen noch verlustfrei neu bauen.
 *
 * <p>Deshalb gilt für sie: Beim Einlesen gehören die Kategorien genau <b>einem</b> Konto, dem
 * {@linkplain #besitzer Besitzer} – dort erscheinen sie als Teile, mit ihren echten Beträgen. Jedes
 * andere beteiligte Konto sieht eine reine Umbuchung zum Besitzer; so zählt keine Kategorie doppelt,
 * und jeder Kontostand stimmt. In der App sind solche Buchungen bis auf Notiz und Stichwörter gesperrt,
 * und der Export ändert an der Transaktion nie mehr als diese beiden Angaben.</p>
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

    /**
     * Zählt dieser Split als Konto-Seite einer Umbuchung? Kategorien nicht, Wertpapiere (Typ 15) nicht –
     * die haben ihre eigene Behandlung –, und ein Split ohne Betrag auch nicht.
     */
    static boolean istKontoSeite(int type, long cents) {
        return !istKategorie(type) && type != 15 && cents != 0;
    }

    /**
     * Ist die Transaktion eine Mischbuchung? Wenigstens eine Kategorie mit Betrag und wenigstens zwei
     * Konto-Seiten mit Betrag, kein Wertpapier mit Betrag.
     *
     * @param types die Kontotypen aller Splits der Transaktion
     * @param cents die Beträge ({@code value}) derselben Splits, in Cent
     */
    public static boolean gemischt(int[] types, long[] cents) {
        boolean kategorie = false;
        int konten = 0;
        for (int i = 0; i < types.length; i++) {
            if (types[i] == 15 && cents[i] != 0) {
                return false; // Wertpapierkauf/-verkauf: eigene Regel im Import
            }
            if (istKategorie(types[i]) && cents[i] != 0) {
                kategorie = true;
            } else if (istKontoSeite(types[i], cents[i])) {
                konten++;
            }
        }
        return kategorie && konten >= 2;
    }

    /**
     * Index des Splits, dem die Kategorien zugeschlagen werden: die <b>erste</b> Konto-Seite in der
     * Reihenfolge der Datei. KMyMoney schreibt den Split des Kontoblatts, in dem die Buchung erfasst
     * wurde, zuerst – also das Konto, bei dem der Nutzer die Kategorien auch erwartet („Bargeld:
     * Büroartikel 50 und Umbuchung 500 auf Umlaufvermögen"). Nach dem größten Betrag zu gehen, landeten
     * sie dort beim Gegenkonto, das womöglich gar nicht in die App eingelesen wird. Für jedes beteiligte
     * Konto ergibt die Regel dasselbe – darauf kommt es an, sonst zählte eine Kategorie doppelt oder gar
     * nicht.
     *
     * @param types die Kontotypen aller Splits, in der Reihenfolge der Datei
     * @param cents die Beträge derselben Splits
     * @return {@code -1}, wenn es keine Konto-Seite gibt
     */
    public static int besitzer(int[] types, long[] cents) {
        for (int i = 0; i < types.length; i++) {
            if (istKontoSeite(types[i], cents[i])) {
                return i;
            }
        }
        return -1;
    }
}
