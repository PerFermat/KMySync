package de.spahr.ausgaben.ui;

import android.content.Context;
import android.content.DialogInterface;
import android.widget.Button;
import android.widget.ListView;

import androidx.appcompat.app.AlertDialog;

import java.util.ArrayList;
import java.util.List;

import de.spahr.ausgaben.R;
import de.spahr.ausgaben.export.KmyImporter;

/**
 * Konten in der Auswahl beim Import: In KMyMoney geschlossene stehen am Ende und tragen den Zusatz
 * „(geschlossen)". Gewählt werden dürfen sie trotzdem – sie kommen dann als geschlossen in die App.
 *
 * <p>Der Auswahl-Dialog selbst steht ebenfalls hier ({@link #zeige}), weil ihn drei Stellen
 * brauchen: die Ersteinrichtung, das Anlegen eines Profils und „Konto hinzufügen".</p>
 */
final class ImportAuswahl {

    private ImportAuswahl() {
    }

    /** Dieselben Namen, die offenen zuerst, jeweils in der Reihenfolge der Datei. */
    static List<String> offeneZuerst(KmyImporter importer, List<String> namen) {
        List<String> offen = new ArrayList<>();
        List<String> zu = new ArrayList<>();
        for (String n : namen) {
            (importer.isClosed(n) ? zu : offen).add(n);
        }
        offen.addAll(zu);
        return offen;
    }

    /** Die Zeile für einen Namen; {@code zeile} ist, was sonst dastünde (etwa „Depot: …"). */
    static String zeile(Context c, KmyImporter importer, String name, String zeile) {
        return importer.isClosed(name) ? c.getString(R.string.account_closed_suffix, zeile) : zeile;
    }

    /**
     * Zeigt die Kontoauswahl beim Import, mit der Taste „Alle"/„Keine" (Issue #23).
     *
     * <p>Mit vielen Konten war jedes einzeln anzuhaken; meist will man aber alle oder fast alle. Die
     * Taste hakt alles an und heißt dann „Keine"; der Dialog bleibt dabei offen, damit man danach
     * einzelne Konten wieder abwählen kann.</p>
     *
     * <p>Die Taste wird erst nach {@code show()} verdrahtet und nicht über einen eigenen
     * {@code OnShowListener}: den belegt {@link AppDialog} schon zum Einfärben der Tasten.</p>
     *
     * @param checked     Zustand je Zeile; wird laufend mitgeführt und ist beim Klick auf
     *                    „Importieren" aktuell
     * @param importieren läuft bei „Importieren" und liest {@code checked}
     */
    static AlertDialog zeige(Context c, String[] items, boolean[] checked,
                             DialogInterface.OnClickListener importieren) {
        final Button[] alle = new Button[1];
        AlertDialog dlg = new AppDialog(c)
                .setTitle(R.string.kmy_choose_account)
                .setMultiChoiceItems(items, checked, (d, which, isChecked) -> {
                    checked[which] = isChecked;
                    beschrifte(alle[0], checked);
                })
                .setNeutralButton(R.string.kmy_select_all, null)
                .setPositiveButton(R.string.kmy_import_selected, importieren)
                .create();
        dlg.show();
        alle[0] = dlg.getButton(AlertDialog.BUTTON_NEUTRAL);
        beschrifte(alle[0], checked);
        alle[0].setOnClickListener(v -> {
            setzeAlle(dlg.getListView(), checked, !alleGewaehlt(checked));
            beschrifte(alle[0], checked);
        });
        return dlg;
    }

    /** true, wenn jede Zeile angehakt ist (bei leerer Liste ebenfalls). */
    static boolean alleGewaehlt(boolean[] checked) {
        for (boolean b : checked) {
            if (!b) {
                return false;
            }
        }
        return true;
    }

    /** Hakt alle Zeilen an oder ab – im Zustand und sichtbar in der Liste. */
    static void setzeAlle(ListView liste, boolean[] checked, boolean an) {
        for (int i = 0; i < checked.length; i++) {
            checked[i] = an;
            if (liste != null) {
                liste.setItemChecked(i, an);
            }
        }
    }

    private static void beschrifte(Button taste, boolean[] checked) {
        if (taste != null) {
            taste.setText(alleGewaehlt(checked) ? R.string.kmy_select_none : R.string.kmy_select_all);
        }
    }
}
