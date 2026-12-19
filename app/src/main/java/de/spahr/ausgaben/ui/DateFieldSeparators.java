package de.spahr.ausgaben.ui;

import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;

/**
 * Hält in einem Datumsfeld die Trennzeichen fest (Issue #19).
 *
 * <p>Wer im Filter einen Teil des Datums korrigieren wollte – etwa nur den Tag –, löschte mit der
 * Rücktaste nach den Ziffern auch das „/" (oder „." bzw. „-") dahinter und musste es von Hand wieder
 * eintippen. Jetzt bleibt ein einzeln gelöschtes Trennzeichen stehen, und der Cursor springt nur
 * darüber hinweg: Der nächste Druck auf die Rücktaste löscht die Ziffer davor. Mit der
 * Entfernen-Taste nach vorn geht es genauso, nur in die andere Richtung.</p>
 *
 * <p>Ziffern werden ganz normal gelöscht und getippt. Wer mehrere Zeichen markiert und löscht, oder
 * das Feld leert, bekommt, was er gelöscht hat – das ist eine bewusste Handlung, kein Versehen.</p>
 *
 * <p>Ist mit einer Löschung die letzte Ziffer fort, gehen auch die Trennzeichen: Sonst blieb „--"
 * stehen, der Cursor ganz vorn, und das neu getippte Datum landete davor („2026-06-01--") – ungültig
 * und beim Übernehmen still auf den alten Wert zurückgesetzt. Leer tippt man es wie zu Beginn.</p>
 */
final class DateFieldSeparators implements TextWatcher {

    private final EditText field;
    /** Stelle des gerade einzeln gelöschten Trennzeichens, sonst -1. */
    private int deletedAt = -1;
    private char deleted;
    /** true, wenn die Rücktaste löschte (Cursor stand hinter dem Zeichen). */
    private boolean backwards;
    private boolean restoring;
    /** true, wenn die laufende Änderung etwas gelöscht hat. */
    private boolean deleting;

    private DateFieldSeparators(EditText field) {
        this.field = field;
    }

    static void attach(EditText field) {
        field.addTextChangedListener(new DateFieldSeparators(field));
    }

    @Override
    public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        deletedAt = -1;
        deleting = !restoring && count > 0 && after == 0;
        if (restoring || count != 1 || after != 0 || start >= s.length()) {
            return;
        }
        char c = s.charAt(start);
        if (Character.isDigit(c) || Character.isWhitespace(c)) {
            return;
        }
        deletedAt = start;
        deleted = c;
        backwards = field.getSelectionStart() == start + 1;
    }

    @Override
    public void onTextChanged(CharSequence s, int start, int before, int count) {
    }

    @Override
    public void afterTextChanged(Editable e) {
        if (restoring) {
            return;
        }
        if (deleting && e.length() > 0 && !hasDigit(e)) {
            deleting = false;
            deletedAt = -1;
            restoring = true;
            try {
                e.clear();
            } finally {
                restoring = false;
            }
            return;
        }
        deleting = false;
        if (deletedAt < 0 || deletedAt > e.length()) {
            deletedAt = -1;
            return;
        }
        int pos = deletedAt;
        deletedAt = -1;
        restoring = true;
        try {
            e.insert(pos, String.valueOf(deleted));
        } finally {
            restoring = false;
        }
        field.setSelection(backwards ? pos : Math.min(pos + 1, e.length()));
    }

    private static boolean hasDigit(CharSequence s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isDigit(s.charAt(i))) {
                return true;
            }
        }
        return false;
    }
}
