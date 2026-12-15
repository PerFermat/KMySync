package de.spahr.ausgaben.ui;

import static org.junit.Assert.assertEquals;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.text.SimpleDateFormat;
import java.util.Locale;

import de.spahr.ausgaben.settings.DateFormatsTestHilfe;

/** Die Depot-Zeile nennt das Datum des Kurses, damit ein veralteter Kurs auffällt (GitHub-Issue #12). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class DepotPriceDateTest {

    @After
    public void zurueck() {
        DateFormatsTestHilfe.deutsch();
    }

    private static long der6November() throws Exception {
        return new SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).parse("06.11.2026").getTime();
    }

    @Test
    public void kursMitDatum() throws Exception {
        DateFormatsTestHilfe.deutsch();
        assertEquals("31,50 (06.11.26)", DepotActivity.priceWithDate("31,50", der6November()));
    }

    @Test
    public void kursDatumFolgtDemGewaehltenFormat() throws Exception {
        DateFormatsTestHilfe.mitFormat("yyyy-MM-dd");
        assertEquals("31,50 (26-11-06)", DepotActivity.priceWithDate("31,50", der6November()));
    }

    @Test
    public void ohneDatumNurDerKurs() {
        assertEquals("31,50", DepotActivity.priceWithDate("31,50", 0));
    }
}
