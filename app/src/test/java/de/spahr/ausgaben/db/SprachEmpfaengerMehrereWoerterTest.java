package de.spahr.ausgaben.db;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import de.spahr.ausgaben.settings.SettingsStore;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * „Stuttgarter Weihnachtsmarkt" von der Uhr kam als „Stuttgarter Versicherung" an: Ein gemeinsames Wort
 * genügte der unscharfen Suche. Jetzt muss jedes längere Wort passen – außer man steht keine 100 m von
 * einer Buchung des Empfängers entfernt, dann gewinnt der Ort.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SprachEmpfaengerMehrereWoerterTest {

    private static final String KONTO = "Girokonto";
    private static final String VERSICHERUNG = "48.780000, 9.180000";
    /** Gut 50 m daneben. */
    private static final String VOR_DER_TUER = "48.780450, 9.180000";
    /** Etwa 2 km entfernt. */
    private static final String MARKT = "48.775000, 9.205000";

    private Context ctx;
    private AppDatabase db;
    private Repository repo;
    private ExecutorService executor;

    @Before
    public void setUp() throws Exception {
        ctx = ApplicationProvider.getApplicationContext();
        new SettingsStore(ctx).setGpsEnabled(true);
        executor = Executors.newSingleThreadExecutor();
        db = AppDatabase.getInstance(ctx);
        imHintergrund(() -> {
            db.clearAllTables();
            return null;
        });
        repo = new Repository(ctx);
        assertTrue(imHintergrund(() -> repo.createVoiceBookingBlocking(
                "Stuttgarter Versicherung 80", KONTO, "", Repository.VOICE_TYPE_EXPENSE, VERSICHERUNG)));
    }

    @After
    public void tearDown() throws Exception {
        new SettingsStore(ctx).setGpsEnabled(true);
        imHintergrund(() -> {
            db.clearAllTables();
            return null;
        });
        executor.shutdownNow();
    }

    private <T> T imHintergrund(Callable<T> arbeit) throws Exception {
        return executor.submit(arbeit).get(10, TimeUnit.SECONDS);
    }

    private Booking letzte() throws Exception {
        List<Booking> alle = imHintergrund(() -> db.bookingDao().getAllBookings());
        Booking neueste = null;
        for (Booking b : alle) {
            if (neueste == null || b.id > neueste.id) {
                neueste = b;
            }
        }
        return neueste;
    }

    private String gesprochen(String ort) throws Exception {
        assertTrue(imHintergrund(() -> repo.createVoiceBookingBlocking(
                "Stuttgarter Weihnachtsmarkt 12", KONTO, "", Repository.VOICE_TYPE_EXPENSE, ort)));
        return letzte().payee;
    }

    @Test
    public void anderswoBleibtDerGesprocheneName() throws Exception {
        assertEquals("Stuttgarter Weihnachtsmarkt", gesprochen(MARKT));
    }

    @Test
    public void vorDerTuerGewinntDerOrt() throws Exception {
        assertEquals("Stuttgarter Versicherung", gesprochen(VOR_DER_TUER));
    }

    @Test
    public void ohneGpsBleibtDerGesprocheneName() throws Exception {
        new SettingsStore(ctx).setGpsEnabled(false);
        assertEquals("Stuttgarter Weihnachtsmarkt", gesprochen(VOR_DER_TUER));
    }
}
