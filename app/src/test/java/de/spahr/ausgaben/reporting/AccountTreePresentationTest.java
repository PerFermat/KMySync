package de.spahr.ausgaben.reporting;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class AccountTreePresentationTest {
    @Test public void preservesSignedValuesAndImportedZero(){
        ReportTotals t=new ReportTotals("INR",Collections.emptyList(),null);
        t.addBalance("FD",10000,"INR",1);
        t.addBalance("Bank",-500,"INR",1);
        Map<String,Long> m=AccountTreePresentation.displayBalances(Arrays.asList("FD","Bank","Matured"),t);
        assertEquals(Long.valueOf(10000),m.get("FD"));
        assertEquals(Long.valueOf(-500),m.get("Bank"));
        assertEquals(Long.valueOf(0),m.get("Matured"));
        assertFalse(m.containsKey("Not imported"));
        assertEquals(10000,t.assets());assertEquals(500,t.liabilities());
        assertEquals(2,t.balanceRows().size());
    }
    @Test public void incompleteSnapshotDoesNotInventZero(){
        ReportTotals t=new ReportTotals("INR",Collections.emptyList(),null);
        t.addBalance("Known",120,"INR",1);
        t.missingBalance("Unknown");
        Map<String,Long> m=AccountTreePresentation.displayBalances(Arrays.asList("Known","Unknown"),t);
        assertFalse(m.containsKey("Unknown"));
        assertEquals(Collections.singleton("Unknown"),AccountTreePresentation.unavailableAccounts(Arrays.asList("Known","Unknown"),m));
    }
    @Test public void expandedHierarchyPreservesExistingSubtotals(){
        ReportTotals t=new ReportTotals("INR",Collections.emptyList(),null);
        t.addBalance("FD",10000,"INR",1);t.addBalance("Bank",-500,"INR",1);
        Map<String,String> ids=new LinkedHashMap<>();ids.put("Parent","p");ids.put("FD","f");ids.put("Matured","m");ids.put("Bank","b");
        Map<String,String> parents=new LinkedHashMap<>();parents.put("f","p");parents.put("m","p");
        AccountHierarchy h=new AccountHierarchy(ids,parents);
        List<String> imported=Arrays.asList("FD","Matured","Bank");
        Map<String,Long> values=AccountTreePresentation.displayBalances(imported,t);
        List<AccountHierarchy.Row> closed=h.rows(imported,values,Collections.emptySet(),1);
        List<AccountHierarchy.Row> open=h.rows(imported,values,Collections.singleton("Parent"),1);
        assertEquals(1,closed.size());assertEquals(10000,closed.get(0).cents);
        assertEquals(3,open.size());assertEquals(closed.get(0).cents,open.get(0).cents);
        assertEquals(0,open.stream().filter(x->x.name.equals("Matured")).findFirst().get().cents);
        assertEquals(500,h.rows(imported,values,Collections.emptySet(),2).get(0).cents);
    }
}
