package de.spahr.ausgaben.export;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.os.Looper;

import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import de.spahr.ausgaben.db.AppDatabase;
import de.spahr.ausgaben.db.Repository;

/**
 * Ersteinrichtung, „Konten importieren" und „Konto hinzufügen" lasen die geplanten Buchungen nicht mit;
 * ein neues Profil hatte keine Planungen und keine Erinnerung, bis man alles importierte. Sie übernehmen
 * die Planungen jetzt aus der schon geladenen Datei ({@link KmyAccountImport#planungenUebernehmen}).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class PlanungenUebernehmenTest {

    private final Context ctx = ApplicationProvider.getApplicationContext();
    private AppDatabase db;
    private Repository repo;

    @Before
    public void setUp() throws Exception {
        db = AppDatabase.getInstance(ctx);
        repo = new Repository(ctx);
        imHintergrund(() -> {
            db.clearAllTables();
            return null;
        });
    }

    @After
    public void tearDown() throws Exception {
        imHintergrund(() -> {
            db.clearAllTables();
            return null;
        });
    }

    private <T> T imHintergrund(Callable<T> arbeit) throws Exception {
        return repo.executor().submit(arbeit).get(10, TimeUnit.SECONDS);
    }

    /** Bis der Rückruf auf dem Hauptfaden angekommen ist. */
    private void abwarten(AtomicBoolean fertig) throws Exception {
        for (int i = 0; i < 200 && !fertig.get(); i++) {
            imHintergrund(() -> null);
            shadowOf(Looper.getMainLooper()).idle();
            if (!fertig.get()) {
                Thread.sleep(10);
            }
        }
        assertTrue("der Rückruf kam nicht", fertig.get());
    }

    @Test
    public void planungenAusDerGeladenenDatei() throws Exception {
        KmyImporter importer = new KmyImporter(new KmyDocument(
                KmyRobustnessTest.fixture("corpus/test-general-information.xml"), ctx), ctx);
        int erwartet = importer.scheduledTransactions().size();
        assertTrue("die Testdatei muss Planungen enthalten", erwartet > 0);

        AtomicBoolean fertig = new AtomicBoolean();
        KmyAccountImport.planungenUebernehmen(repo, importer, () -> fertig.set(true));
        abwarten(fertig);

        assertEquals(erwartet,
                (int) imHintergrund(() -> db.scheduledTransactionDao().getAllByDue().size()));
    }

    /** Eine unlesbare Planung hält den Import nicht auf: der Rückruf kommt trotzdem. */
    @Test
    public void fehlerHaeltDenImportNichtAuf() throws Exception {
        KmyImporter kaputt = new KmyImporter(new KmyDocument(
                KmyRobustnessTest.fixture("mixed-split.xml"), ctx), ctx) {
            @Override
            public java.util.List<de.spahr.ausgaben.db.ScheduledTransaction> scheduledTransactions()
                    throws java.io.IOException {
                throw new java.io.IOException("kaputt");
            }
        };
        AtomicBoolean fertig = new AtomicBoolean();
        KmyAccountImport.planungenUebernehmen(repo, kaputt, () -> fertig.set(true));
        abwarten(fertig);
    }
}
