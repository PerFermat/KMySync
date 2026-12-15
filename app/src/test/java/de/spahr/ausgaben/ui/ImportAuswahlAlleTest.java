package de.spahr.ausgaben.ui;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.os.Looper;
import android.widget.Button;
import android.widget.ListView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import de.spahr.ausgaben.R;

/**
 * Kontoauswahl beim Import mit der Taste „Alle"/„Keine" (Issue #23): Mit vielen Konten war jedes
 * einzeln anzuhaken. Der Dialog ist derselbe für Ersteinrichtung, Profil anlegen und „Konto
 * hinzufügen" ({@link ImportAuswahl#zeige}).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ImportAuswahlAlleTest {

    /** Leere Maske im App-Theme, damit {@link AppDialog} seine Farben findet. */
    public static class Maske extends AppCompatActivity {
        @Override
        protected void onCreate(android.os.Bundle savedInstanceState) {
            setTheme(R.style.Theme_Ausgaben);
            super.onCreate(savedInstanceState);
        }
    }

    private Maske maske;
    private boolean[] checked;
    private boolean[] beimImport;
    private AlertDialog dlg;

    @Before
    public void oeffnen() {
        maske = Robolectric.buildActivity(Maske.class).setup().get();
        checked = new boolean[3];
        beimImport = null;
        dlg = ImportAuswahl.zeige(maske, new String[]{"Girokonto", "Bargeld", "Sparbuch"}, checked,
                (d, w) -> beimImport = checked.clone());
        shadowOf(Looper.getMainLooper()).idle();
    }

    private Button alle() {
        return dlg.getButton(AlertDialog.BUTTON_NEUTRAL);
    }

    private void tippe(Button b) {
        b.performClick();
        shadowOf(Looper.getMainLooper()).idle();
    }

    @Test
    public void alleHaktJedeZeileAnUndDerDialogBleibtOffen() {
        assertEquals(maske.getString(R.string.kmy_select_all), alle().getText().toString());

        tippe(alle());

        assertArrayEquals(new boolean[]{true, true, true}, checked);
        ListView liste = dlg.getListView();
        for (int i = 0; i < 3; i++) {
            assertTrue("Zeile " + i + " sichtbar angehakt", liste.isItemChecked(i));
        }
        assertTrue("Dialog bleibt offen, damit man einzelne wieder abwählen kann", dlg.isShowing());
        assertEquals(maske.getString(R.string.kmy_select_none), alle().getText().toString());
    }

    @Test
    public void keineNimmtAlleHakenWeg() {
        tippe(alle());
        tippe(alle());

        assertArrayEquals(new boolean[]{false, false, false}, checked);
        for (int i = 0; i < 3; i++) {
            assertEquals(false, dlg.getListView().isItemChecked(i));
        }
        assertEquals(maske.getString(R.string.kmy_select_all), alle().getText().toString());
    }

    @Test
    public void einzelneAbwaehlenNachAlleUndImportierenSiehtDieAuswahl() {
        tippe(alle());
        // Bargeld wieder abwählen – wie ein Tipp auf die Zeile.
        ListView liste = dlg.getListView();
        liste.performItemClick(liste.getAdapter().getView(1, null, liste), 1, 1);
        shadowOf(Looper.getMainLooper()).idle();

        assertArrayEquals(new boolean[]{true, false, true}, checked);
        assertEquals("nicht mehr alle angehakt → Taste heißt wieder „Alle\"",
                maske.getString(R.string.kmy_select_all), alle().getText().toString());

        tippe(dlg.getButton(AlertDialog.BUTTON_POSITIVE));
        assertArrayEquals(new boolean[]{true, false, true}, beimImport);
    }

    @Test
    public void reineHilfsfunktionen() {
        assertTrue(ImportAuswahl.alleGewaehlt(new boolean[0]));
        assertEquals(false, ImportAuswahl.alleGewaehlt(new boolean[]{true, false}));
        boolean[] b = new boolean[2];
        ImportAuswahl.setzeAlle(null, b, true);
        assertArrayEquals(new boolean[]{true, true}, b);
    }
}
