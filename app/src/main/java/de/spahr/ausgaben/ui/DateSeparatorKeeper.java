package de.spahr.ausgaben.ui;

import android.text.Editable;
import android.text.Selection;
import android.text.TextWatcher;
import android.widget.EditText;

/**
 * Hält beim Löschen in einem Datumsfeld die Trennzeichen ({@code .}, {@code /}, {@code -} – je nach
 * Datumsformat) fest, damit man einen Teil des Datums korrigieren kann, ohne das Format zu zerstören
 * (Issue #19).
 *
 * <ul>
 *   <li>Rücktaste direkt hinter einem Trennzeichen: Das Trennzeichen bleibt, gelöscht wird die Ziffer
 *       davor – der Cursor „springt" also über das Trennzeichen. Vorwärts-Entf entsprechend nach
 *       rechts.</li>
 *   <li>Eine Markierung wird gelöscht: nur ihre Ziffern verschwinden, die Trennzeichen bleiben stehen.</li>
 * </ul>
 *
 * <p>Als Trennzeichen gilt alles, was keine Ziffer ist – so passt es zu jedem der Formate aus
 * {@link de.spahr.ausgaben.settings.DateFormats}, ohne das Muster zu kennen. Ein komplett geleertes
 * Feld bleibt leer: Wer alles markiert und löscht, will neu tippen.</p>
 */
final class DateSeparatorKeeper implements TextWatcher {

    private boolean busy;
    /** Beim Löschen entfernte Zeichen samt Position; {@code null}, wenn nichts zu reparieren ist. */
    private String removed;
    private int removedAt;
    private boolean wholeText;
    /** Cursor stand vor dem gelöschten Zeichen: Vorwärts-Entf statt Rücktaste. */
    private boolean forward;

    static void attach(EditText field) {
        field.addTextChangedListener(new DateSeparatorKeeper());
    }

    private DateSeparatorKeeper() {
    }

    @Override
    public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        removed = null;
        if (busy || count == 0 || after != 0) {
            return;
        }
        String gone = s.subSequence(start, start + count).toString();
        if (separatorsOf(gone).isEmpty()) {
            return;
        }
        removed = gone;
        removedAt = start;
        wholeText = count == s.length();
        forward = Selection.getSelectionEnd(s) == start && Selection.getSelectionStart(s) == start;
    }

    @Override
    public void onTextChanged(CharSequence s, int start, int before, int count) {
    }

    @Override
    public void afterTextChanged(Editable e) {
        if (busy || removed == null || wholeText) {
            removed = null;
            return;
        }
        String gone = removed;
        int at = removedAt;
        removed = null;
        busy = true;
        try {
            String seps = separatorsOf(gone);
            e.insert(at, seps);
            int cursor = at;
            if (gone.length() == 1) {
                if (forward) {
                    // Vorwärts-Entf vor einem Trennzeichen: stattdessen die Ziffer dahinter löschen.
                    cursor = at + 1;
                    if (cursor < e.length() && Character.isDigit(e.charAt(cursor))) {
                        e.delete(cursor, cursor + 1);
                    }
                } else if (at > 0 && Character.isDigit(e.charAt(at - 1))) {
                    // Einzelnes Trennzeichen per Rücktaste: stattdessen die Ziffer davor löschen.
                    e.delete(at - 1, at);
                    cursor = at - 1;
                }
            }
            Selection.setSelection(e, cursor);
        } finally {
            busy = false;
        }
    }

    private static String separatorsOf(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!Character.isDigit(c)) {
                b.append(c);
            }
        }
        return b.toString();
    }
}
