package de.spahr.ausgaben.reporting;

import java.util.*;

/** Presentation adapter only. Preserve all existing signed financial results.
 * A missing row is zero only when the snapshot has no unresolved balance issues.
 * An incomplete snapshot must never display a fabricated zero for an unknown value. */
public final class AccountTreePresentation {
    private AccountTreePresentation(){}
    public static Map<String,Long> displayBalances(Collection<String> imported,ReportTotals totals){
        Map<String,Long> values=new LinkedHashMap<>(totals.balanceRows());
        if(totals.balancesComplete())for(String name:imported)values.putIfAbsent(name,0L);
        return values;
    }
    public static Set<String> unavailableAccounts(Collection<String> imported,Map<String,Long> displayed){
        Set<String> missing=new LinkedHashSet<>(imported);
        missing.removeAll(displayed.keySet());
        return missing;
    }
}
