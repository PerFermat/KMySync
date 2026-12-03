package de.spahr.ausgaben.net;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Nextcloud mit LDAP (Issue #14): Angemeldet wird mit dem Anmeldenamen, im Pfad
 * {@code /remote.php/dav/files/<…>} steht aber die interne Kennung. Die App fragt sie per
 * {@code current-user-principal} ab.
 */
public class NextcloudKennungTest {

    private static final String ANMELDENAME = "marec";
    private static final String KENNUNG = "3f2a9c1e-7b4d-4e8a-9f00-1234567890ab";

    private ServerSocket server;
    private String base;
    private final List<String> pfade = Collections.synchronizedList(new ArrayList<>());

    @Before
    public void start() throws IOException {
        server = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
        Thread t = new Thread(() -> {
            while (!server.isClosed()) {
                try (Socket s = server.accept()) {
                    antworte(s);
                } catch (IOException e) {
                    // Server geschlossen oder Verbindung abgebrochen – nächster Versuch.
                }
            }
        });
        t.setDaemon(true);
        t.start();
        base = "http://127.0.0.1:" + server.getLocalPort();
    }

    @After
    public void stop() throws IOException {
        server.close();
    }

    /** Wie Nextcloud mit LDAP: Anmeldung nur mit dem Anmeldenamen, Dateien nur unter der Kennung. */
    private void antworte(Socket s) throws IOException {
        BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
        String[] zeile = in.readLine().split(" ");
        String methode = zeile[0];
        String pfad = zeile[1];
        Map<String, String> kopf = new HashMap<>();
        String l;
        while ((l = in.readLine()) != null && !l.isEmpty()) {
            int i = l.indexOf(':');
            kopf.put(l.substring(0, i).trim().toLowerCase(Locale.ROOT), l.substring(i + 1).trim());
        }
        int laenge = Integer.parseInt(kopf.getOrDefault("content-length", "0"));
        for (int i = 0; i < laenge; i++) {
            in.read();
        }
        pfade.add(methode + " " + pfad);
        String erwartet = "Basic " + Base64.getEncoder().encodeToString(
                (ANMELDENAME + ":geheim").getBytes(StandardCharsets.UTF_8));
        if (!erwartet.equals(kopf.get("authorization"))) {
            senden(s, 401, "");
        } else if (pfad.equals("/remote.php/dav/") && "PROPFIND".equals(methode)) {
            senden(s, 207, "<?xml version=\"1.0\"?><d:multistatus xmlns:d=\"DAV:\"><d:response>"
                    + "<d:href>/remote.php/dav/</d:href><d:propstat><d:prop><d:current-user-principal>"
                    + "<d:href>/remote.php/dav/principals/users/" + KENNUNG + "/</d:href>"
                    + "</d:current-user-principal></d:prop><d:status>HTTP/1.1 200 OK</d:status>"
                    + "</d:propstat></d:response></d:multistatus>");
        } else if (pfad.startsWith("/remote.php/dav/files/" + KENNUNG + "/")) {
            senden(s, 207, "<?xml version=\"1.0\"?><d:multistatus xmlns:d=\"DAV:\"><d:response>"
                    + "<d:href>" + pfad + "</d:href><d:propstat><d:prop><d:resourcetype><d:collection/>"
                    + "</d:resourcetype></d:prop></d:propstat></d:response><d:response>"
                    + "<d:href>" + pfad + "a.kmy</d:href><d:propstat><d:prop><d:resourcetype/>"
                    + "</d:prop></d:propstat></d:response></d:multistatus>");
        } else {
            senden(s, 404, "");
        }
    }

    private static void senden(Socket s, int code, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        OutputStream out = s.getOutputStream();
        out.write(("HTTP/1.1 " + code + " X\r\nContent-Type: application/xml\r\nContent-Length: "
                + b.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        out.write(b);
        out.flush();
    }

    @Test
    public void kennungAusDerPrincipalAntwort() {
        String xml = "<d:multistatus xmlns:d=\"DAV:\"><d:response><d:href>/remote.php/dav/</d:href>"
                + "<d:propstat><d:prop><d:current-user-principal><d:href>"
                + "/remote.php/dav/principals/users/max%40example.com/</d:href>"
                + "</d:current-user-principal></d:prop></d:propstat></d:response></d:multistatus>";
        assertEquals("max@example.com", NextcloudUploader.principalKennung(xml));
    }

    @Test
    public void ohnePrincipalKeineKennung() {
        assertNull(NextcloudUploader.principalKennung(
                "<d:multistatus xmlns:d=\"DAV:\"><d:response><d:href>/</d:href></d:response></d:multistatus>"));
        assertNull(NextcloudUploader.principalKennung(""));
    }

    @Test
    public void pfadNutztDieKennungAnmeldungDenNamen() throws Exception {
        new NextcloudUploader(true).createFolder(base, ANMELDENAME, "geheim", "Finanzen");
        boolean mitKennung = false;
        for (String p : pfade) {
            mitKennung |= p.startsWith("MKCOL /remote.php/dav/files/" + KENNUNG + "/Finanzen");
        }
        assertTrue(pfade.toString(), mitKennung);
    }

    @Test
    public void generischesWebDavFragtNicht() {
        NextcloudUploader webdav = new NextcloudUploader(false);
        assertEquals(ANMELDENAME, webdav.pfadName(base, ANMELDENAME, "geheim"));
        assertTrue(pfade.isEmpty());
    }

    /** Antwortet der Server nicht mit einem Principal, bleibt es beim eingetragenen Namen. */
    @Test
    public void rueckfallAufDenEingetragenenNamen() {
        assertEquals("anderer", new NextcloudUploader(true).pfadName(base, "anderer", "falsch"));
    }
}
