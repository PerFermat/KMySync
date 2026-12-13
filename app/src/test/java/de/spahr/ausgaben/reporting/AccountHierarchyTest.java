package de.spahr.ausgaben.reporting;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class AccountHierarchyTest {
    private static Map<String,String> map(String... pairs){
        Map<String,String> out=new LinkedHashMap<>();
        for(int i=0;i<pairs.length;i+=2)out.put(pairs[i],pairs[i+1]);
        return out;
    }
    @Test public void explicitIdsDriveEveryLevelNotNames(){
        AccountHierarchy h=new AccountHierarchy(
            map("Savings","A11","Unrelated name","A12","Depot","A13","Savings:fake","A99","Other","A14"),
            map("A11","root","A12","unimported","unimported","A11","A13","A12","A99","root","A14","A11"));
        List<String> local=Arrays.asList("Savings","Unrelated name","Depot","Savings:fake");
        assertEquals(Arrays.asList("Savings","Unrelated name","Depot"),h.scope("Savings",local));
        assertEquals(Collections.singletonList("Depot"),h.scope("Depot",local));
        assertEquals(Collections.singletonList("Other"),h.missing("Savings",local));
        Map<String,Long> balances=new LinkedHashMap<>();
        balances.put("Savings",200L);balances.put("Unrelated name",300L);balances.put("Depot",-100L);balances.put("Savings:fake",900L);
        List<AccountHierarchy.Row> collapsed=h.rows(local,balances,Collections.emptySet(),0);
        assertEquals(2,collapsed.size());assertEquals(400L,collapsed.get(0).cents);assertTrue(collapsed.get(0).parent);
        List<AccountHierarchy.Row> expanded=h.rows(local,balances,new HashSet<>(Arrays.asList("Savings","Unrelated name")),0);
        assertEquals(4,expanded.size());assertEquals(400L,expanded.get(0).cents);
        assertEquals(200L,expanded.get(0).ownCents);
        assertEquals(2,expanded.get(2).depth);
        // Expanded subtotal rows overlap; reconcile from atomic own amounts and collapsed totals.
        assertEquals(1300L,expanded.stream().mapToLong(r->r.expanded?r.ownCents:r.totalCents).sum());
        assertEquals(1400L,h.rows(local,balances,Collections.emptySet(),1).stream().mapToLong(r->r.cents).sum());
        assertEquals(100L,h.rows(local,balances,Collections.emptySet(),2).stream().mapToLong(r->r.cents).sum());
    }
    @Test public void absentIntermediateAndZeroOwnBalance(){
        AccountHierarchy h=new AccountHierarchy(map("Parent","p","Child","c"),map("p","root","c","middle","middle","p"));
        Map<String,Long> balances=Collections.singletonMap("Child",123L);
        List<AccountHierarchy.Row> rows=h.rows(Arrays.asList("Parent","Child"),balances,Collections.emptySet(),0);
        assertEquals(1,rows.size());assertEquals("Parent",rows.get(0).name);assertEquals(123L,rows.get(0).cents);
        assertEquals("Parent",h.rows(Collections.singletonList("Child"),balances,Collections.emptySet(),0).get(0).name);
        assertEquals("Child",h.rows(Collections.singletonList("Child"),balances,Collections.emptySet(),0,false).get(0).name);
    }
    @Test public void cyclesAndAmbiguousLabelsNeverGuess(){
        AccountHierarchy h=new AccountHierarchy(map("a","1","b","2","C","3","c","4"),map("1","2","2","1","3","1","4","1"));
        assertFalse(h.isDescendant("a","b"));assertFalse(h.isDescendant("b","a"));assertNull(h.id("C"));
        Map<String,Long> balances=new LinkedHashMap<>();balances.put("a",100L);balances.put("b",200L);
        assertEquals(2,h.rows(balances.keySet(),balances,Collections.emptySet(),0).size());
    }

    @Test public void displaySubtotalsDoNotChangeLedgerOrSelectorScope(){
        AccountHierarchy h=new AccountHierarchy(map("Parent","p","Branch","b","Leaf","l","Sibling","s","Unrelated","u"),
            map("p","root","b","p","l","b","s","b","u","root"));
        Map<String,Long> balances=new LinkedHashMap<>();
        balances.put("Parent",100L);balances.put("Leaf",250L);balances.put("Sibling",-50L);balances.put("Unrelated",500L);
        List<AccountHierarchy.Row> rows=h.rows(balances.keySet(),balances,new HashSet<>(Arrays.asList("Parent","Branch")),0);
        assertEquals(300L,rows.stream().filter(r->r.name.equals("Parent")).findFirst().get().cents);
        assertEquals(200L,rows.stream().filter(r->r.name.equals("Branch")).findFirst().get().cents);
        assertEquals(800L,rows.stream().mapToLong(r->r.expanded?r.ownCents:r.totalCents).sum());
        assertEquals(850L,h.rows(balances.keySet(),balances,new HashSet<>(Arrays.asList("Parent","Branch")),1)
            .stream().mapToLong(r->r.expanded?r.ownCents:r.totalCents).sum());
        assertEquals(50L,h.rows(balances.keySet(),balances,new HashSet<>(Arrays.asList("Parent","Branch")),2)
            .stream().mapToLong(r->r.expanded?r.ownCents:r.totalCents).sum());
        Set<String> selectorNames=new HashSet<>();
        for(AccountHierarchy.Row r:h.rows(balances.keySet(),balances,balances.keySet(),0,false))selectorNames.add(r.name);
        assertEquals(balances.keySet(),selectorNames);
        List<AccountHierarchy.Row> scoped=h.rows(Collections.singleton("Leaf"),Collections.singletonMap("Leaf",250L),
            new HashSet<>(Arrays.asList("Parent","Branch")),0);
        assertEquals(250L,scoped.get(0).totalCents);
        assertFalse(scoped.stream().anyMatch(r->r.name.equals("Sibling")||r.name.equals("Unrelated")));
        assertEquals(4,balances.size());
        assertEquals(Long.valueOf(100),balances.get("Parent"));
    }
    @Test public void structuralParentsDoNotGuessAmbiguousSourceLabels(){
        AccountHierarchy h=new AccountHierarchy(map("A","a","a","b","Child","c"),
            map("a","root","b","root","c","a"));
        List<AccountHierarchy.Row> rows=h.rows(Collections.singleton("Child"),Collections.singletonMap("Child",100L),
            Collections.emptySet(),0);
        assertEquals(1,rows.size());
        assertEquals("Child",rows.get(0).name);
    }
}
