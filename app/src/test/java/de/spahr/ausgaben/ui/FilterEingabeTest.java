package de.spahr.ausgaben.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.widget.EditText;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.slider.RangeSlider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Calendar;

import de.spahr.ausgaben.R;
import de.spahr.ausgaben.settings.DateFormatsTestHilfe;

/**
 * Eingaben in den Filterfeldern (Issues #17 und #19).
 *
 * <p>#17: Ein getippter Betrag galt nur, wenn das Feld vorher den Fokus verlor – „Übernehmen" nimmt ihn
 * ihm nicht. Hier wird deshalb nie der Fokus gewechselt: Der Filter muss den Wert trotzdem sehen.</p>
 *
 * <p>#19: Die Rücktaste löschte im Datumsfeld auch die Trennzeichen.</p>
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class FilterEingabeTest {

    /** Leere Maske im App-Theme, damit der Material-Regler gebaut werden kann. */
    public static class Maske extends AppCompatActivity {
        @Override
        protected void onCreate(android.os.Bundle savedInstanceState) {
            setTheme(R.style.Theme_Ausgaben);
            super.onCreate(savedInstanceState);
        }
    }

    private Maske maske;

    @Before
    public void auf() {
        DateFormatsTestHilfe.deutsch();
        maske = Robolectric.buildActivity(Maske.class).setup().get();
    }

    @After
    public void zu() {
        DateFormatsTestHilfe.deutsch();
    }

    // ---- #17 Betrag ----

    private AmountRange betraege(EditText von, EditText bis) {
        ZeroMarkSlider regler = new ZeroMarkSlider(maske);
        return AmountRange.attach(regler, von, bis, new long[]{-50000, -2000, -500, 1000, 250000},
                null, null, c -> String.valueOf(c));
    }

    @Test
    public void getippterBetragGiltOhneFokuswechsel() {
        EditText von = new EditText(maske);
        EditText bis = new EditText(maske);
        AmountRange r = betraege(von, bis);
        assertTrue("unberührt = kein Filter", r.isFullRange());

        von.setText("-30");
        bis.setText("12,50");

        assertFalse(r.isFullRange());
        assertEquals(-3000, r.getFromCents());
        assertEquals(1250, r.getToCents());
    }

    @Test
    public void unveraenderteAnzeigeBleibtOhneFilter() {
        EditText von = new EditText(maske);
        EditText bis = new EditText(maske);
        AmountRange r = betraege(von, bis);
        assertTrue(r.isFullRange());
        assertEquals(-50000, r.getFromCents());
        assertEquals(250000, r.getToCents());
    }

    @Test
    public void unlesbarerBetragFaelltAufDieAnzeigeZurueck() {
        EditText von = new EditText(maske);
        EditText bis = new EditText(maske);
        AmountRange r = betraege(von, bis);
        von.setText("abc");
        assertEquals(-50000, r.getFromCents());
        assertTrue(r.isFullRange());
    }

    // ---- #17 dasselbe beim Datum ----

    private static long tag(int jahr, int monat, int tag) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(jahr, monat - 1, tag, 12, 0, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void getipptesDatumGiltOhneFokuswechsel() {
        EditText von = new EditText(maske);
        EditText bis = new EditText(maske);
        MonthRange r = MonthRange.attach(new RangeSlider(maske), von, bis,
                tag(2026, 1, 1), tag(2026, 12, 31), null, null);

        von.setText("15.03.2026");

        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(r.getFromMillis());
        assertEquals(15, c.get(Calendar.DAY_OF_MONTH));
        assertEquals(Calendar.MARCH, c.get(Calendar.MONTH));
    }

    // ---- #19 Trennzeichen ----

    private EditText datumsfeld(String text) {
        EditText f = new EditText(maske);
        f.setText(text);
        DateFieldSeparators.attach(f);
        return f;
    }

    /** Wie die Rücktaste: Cursor hinter dem Zeichen, ein Zeichen davor löschen. */
    private static void ruecktaste(EditText f) {
        int pos = f.getSelectionStart();
        f.getText().delete(pos - 1, pos);
    }

    @Test
    public void ruecktasteSpringtUeberDasTrennzeichen() {
        EditText f = datumsfeld("19.12.2026");
        f.setSelection(3);                       // hinter dem ersten Punkt

        ruecktaste(f);
        assertEquals("19.12.2026", f.getText().toString());
        assertEquals(2, f.getSelectionStart());

        ruecktaste(f);                            // jetzt die Ziffer davor
        assertEquals("1.12.2026", f.getText().toString());
        assertEquals(1, f.getSelectionStart());
    }

    @Test
    public void tagNeuEintippenBehaeltDasFormat() {
        EditText f = datumsfeld("12/19/2026");
        f.setSelection(6);                        // hinter dem zweiten „/"
        ruecktaste(f);
        ruecktaste(f);
        ruecktaste(f);
        assertEquals("12//2026", f.getText().toString());
        f.getText().insert(f.getSelectionStart(), "05");
        assertEquals("12/05/2026", f.getText().toString());
    }

    @Test
    public void entfernenNachVornSpringtAuchDarueber() {
        EditText f = datumsfeld("2026-12-19");
        f.setSelection(4);                        // vor dem ersten „-"
        f.getText().delete(4, 5);
        assertEquals("2026-12-19", f.getText().toString());
        assertEquals(5, f.getSelectionStart());
    }

    @Test
    public void markiertesUndLeerenBleibtMoeglich() {
        EditText f = datumsfeld("19.12.2026");
        f.getText().delete(0, 6);
        assertEquals("2026", f.getText().toString());
        f.getText().clear();
        assertEquals("", f.getText().toString());
    }

    /**
     * Alles mit der Rücktaste gelöscht: Früher blieb „--" stehen, der Cursor ganz vorn, und das neu
     * getippte Datum landete davor („2026-06-01--", ungültig, still auf den alten Wert zurückgesetzt).
     * Mit der letzten Ziffer gehen jetzt auch die Trennzeichen – das Feld ist leer wie zu Beginn.
     */
    @Test
    public void letzteZifferGeloescht_feldIstLeer() {
        EditText f = datumsfeld("2026-12-19");
        f.setSelection(10);
        for (int i = 0; i < 20 && f.getSelectionStart() > 0; i++) {
            ruecktaste(f);
        }
        assertEquals("", f.getText().toString());
        f.getText().insert(f.getSelectionStart(), "2026-06-01");
        assertEquals("2026-06-01", f.getText().toString());
    }

    /** Solange noch eine Ziffer steht, bleiben die Trennzeichen wie bisher. */
    @Test
    public void mitEinerZifferBleibenDieTrennzeichen() {
        EditText f = datumsfeld("1.12.2026");
        f.setSelection(9);
        for (int i = 0; i < 7; i++) {
            ruecktaste(f);                        // „2026", über den Punkt, „12" – bis „1.."
        }
        assertEquals("1..", f.getText().toString());
    }
}
