package de.spahr.ausgaben.ui;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Wächter für die X-Achse der Balkendiagramme: {@code setAvoidFirstLastClipping(true)} schiebt in
 * MPAndroidChart die erste sichtbare Beschriftung immer um ihre halbe Breite nach rechts – bei
 * Tagesdaten („26-12-21") lag sie damit auf der zweiten. Die Beschriftungen stehen deshalb mittig unter
 * ihrem Balken; den Platz für die letzte schafft ein Rand rechts.
 */
public class ChartAchseTest {

    @Test
    public void keineVerschobeneErsteBeschriftung() throws Exception {
        Path wurzel = Paths.get("src/main/java/de/spahr/ausgaben");
        assertTrue("Pfad " + wurzel.toAbsolutePath() + " nicht gefunden", Files.isDirectory(wurzel));
        List<String> treffer = new ArrayList<>();
        try (Stream<Path> dateien = Files.walk(wurzel)) {
            for (Path f : (Iterable<Path>) dateien.filter(p -> p.toString().endsWith(".java"))::iterator) {
                String quelle = new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
                if (quelle.replaceAll("\\s", "").contains("setAvoidFirstLastClipping(true)")) {
                    treffer.add(f.getFileName().toString());
                }
            }
        }
        assertTrue("setAvoidFirstLastClipping(true) in " + treffer, treffer.isEmpty());
    }
}
