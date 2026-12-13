package de.spahr.ausgaben.reporting;

import java.util.Locale;

/** No currency shortlist: normalize unambiguous aliases, preserve arbitrary other identifiers.
 * Ambiguous dollar, yen/yuan and pound symbols remain distinct unless explicitly configured. */
public final class ReportCurrency {
    private ReportCurrency(){}
    public static String key(String value){
        String c=value==null?"":value.trim().toUpperCase(Locale.ROOT);
        if("€".equals(c))return "EUR";
        if("₹".equals(c))return "INR";
        return c;
    }
    /** Use the imported base when available. Never infer a currency from a display symbol or account count. */
    public static String reportingBase(boolean kmySource,String imported,String configured){
        String base=key(imported);
        return kmySource&&!base.isEmpty()?base:key(configured);
    }
    /** One label convention for every consolidated report, retaining arbitrary currency identifiers. */
    public static String label(String value){
        String c=key(value);
        if("INR".equals(c))return "₹";
        if("EUR".equals(c))return "EUR";
        return c;
    }
    public static boolean same(String a,String b){String k=key(a);return !k.isEmpty()&&k.equals(key(b));}
}
