package de.spahr.ausgaben.db;

import de.spahr.ausgaben.reporting.AccountHierarchy;
import java.util.*;
import java.nio.charset.StandardCharsets;

/** Reporting only. No edits to source movements or share quantities. */
public final class CorporateActionPolicy {
    private CorporateActionPolicy(){}
    public static String movementKey(SecurityTx t,AccountHierarchy hierarchy){
        String depotId=hierarchy.id(t.depot);
        String depot=depotId==null?"label:"+t.depot.trim().toLowerCase(Locale.ROOT):"id:"+depotId;
        String raw=Arrays.asList(depot,t.securityKmyId,Long.toString(t.date),t.action,Double.toHexString(t.shares),
                Long.toString(t.amountCents),Long.toString(t.netCents),Long.toString(t.feeCents),t.note).toString();
        return UUID.nameUUIDFromBytes(raw.getBytes(StandardCharsets.UTF_8)).toString();
    }
    public static boolean eligible(SecurityTx t){
        return ("add".equals(t.action)||"remove".equals(t.action)||"buy".equals(t.action)||"sell".equals(t.action))
                &&!t.pending&&t.bookingId==0&&t.moneyAccount.trim().isEmpty()
                &&Double.isFinite(t.shares)&&t.shares!=0&&t.amountCents==0&&t.netCents==0&&t.feeCents==0;
    }
    public static boolean explicitBonus(SecurityTx t){
        if(!eligible(t)||t.shares<=0||!"add".equals(t.action))return false;
        return explicitBonusNote(t.note);
    }
    public static boolean explicitBonusNote(String note){
        String n=note==null?"":note.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");
        // Conservative explicit descriptors, not a word appearing anywhere in a note.
        return n.matches("(?:bonus|bonus shares?|bonus issue|stock bonus|free shares|capitalisation issue|capitalization issue)(?:[ :()0-9/.-]*)");
    }
    static String classify(SecurityTx t,boolean unique,Long transferValue,Map<String,String> choices,AccountHierarchy hierarchy){
        if(!eligible(t)||transferValue!=null)return t.action;
        String choice=unique?choices.get(movementKey(t,hierarchy)):null;
        if("noncash".equals(choice))return "corporate_action";
        if("transfer".equals(choice))return t.action;
        return explicitBonus(t)?"bonus":t.action;
    }
    /** Preserve the source's zero recorded cash flow, without asserting that every
     * quantity addition/removal was economically a bonus or an internal transfer. */
    static boolean recordedZero(SecurityTx t,Long value,String choice){
        if(!eligible(t)||value!=null||"transfer".equals(choice))return false;
        if(!("add".equals(t.action)&&t.shares>0||"remove".equals(t.action)&&t.shares<0))return false;
        String note=t.note==null?"":t.note.trim().toLowerCase(Locale.ROOT);
        // Explicit opening holdings and external transfers require a valuation.
        return !note.matches("(?s).*(?:external transfer|opening balance|opening holdings|initial holdings|transfer from outside|transfer to outside).*");
    }
}
