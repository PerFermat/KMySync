package de.spahr.ausgaben.export;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Wann die Meldung eines Exports gelesen werden muss: Der Toast nach einem gelungenen Export zeigt nur
 * zwei Zeilen. Hinweise auf Übersprungenes, Abgeglichenes, nicht Gefundenes oder nicht übertragene
 * Löschungen standen dahinter und waren nie zu sehen – sie gehören in einen Dialog.
 */
public class KmyExportHinweiseTest {

    @Test
    public void ohneHinweise_bleibtEsBeimToast() {
        assertFalse(KmyExportCoordinator.hinweise(new KmyExporter.Result()));
    }

    @Test
    public void jederHinweisVerlangtDenDialog() {
        KmyExporter.Result r = new KmyExporter.Result();
        r.skipped.add("Konto fehlt");
        assertTrue(KmyExportCoordinator.hinweise(r));

        r = new KmyExporter.Result();
        r.notFound.add(1L);
        assertTrue(KmyExportCoordinator.hinweise(r));

        r = new KmyExporter.Result();
        r.reconciledSkipped.add("Bäcker, 2026-01-05");
        assertTrue(KmyExportCoordinator.hinweise(r));

        r = new KmyExporter.Result();
        r.lockedSkipped.add("Girokonto, 2026-01-12");
        assertTrue(KmyExportCoordinator.hinweise(r));
    }
}
