package de.spahr.ausgaben.settings;

/** Für Tests außerhalb dieses Pakets: {@link DateFormats#apply} ist paketintern. */
public final class DateFormatsTestHilfe {

    private DateFormatsTestHilfe() {
    }

    /** Deutsch ohne Gerätesprache – der Zustand, den die übrigen Tests erwarten. */
    public static void deutsch() {
        DateFormats.apply("de", null);
    }

    /** Deutsch mit fest gewähltem Muster aus {@link SettingsStore#DATE_FORMATS_FIXED}. */
    public static void mitFormat(String muster) {
        DateFormats.apply("de", null, muster);
    }
}
