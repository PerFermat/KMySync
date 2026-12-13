package de.spahr.ausgaben.reporting;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class CategoryReportTest {
    private static AccountHierarchy.Row row(List<AccountHierarchy.Row> rows,String path){
        return rows.stream().filter(r->r.name.equals(path)).findFirst().orElseThrow(AssertionError::new);
    }
    private static long sum(List<ReportTotals.FlowRow> rows){
        long result=0;for(ReportTotals.FlowRow r:rows)result=Math.addExact(result,r.cents);return result;
    }
    @Test public void directAndDescendantTransactionsAndRefundsReconcileAcrossSides(){
        AccountHierarchy h=new AccountHierarchy(Map.of(),Map.of("E2","E1","E3","E2","I2","I1"),Map.of(),
            Map.of("Other","I1","Other:Interest","I2"),
            Map.of("Other","E1","Other:Food","E2","Other:Food:Fruit","E3"),
            Map.of("E1","Other","E2","Food","E3","Fruit","I1","Other","I2","Interest"));
        ReportTotals totals=new ReportTotals("INR",List.of(),null);
        totals.addFlow("Bank","Other","", -500L,false,false,"INR",1);
        totals.addFlow("Bank","Other:Food","", -1000L,false,false,"INR",1);
        totals.addFlow("Bank","Other:Food","", 200L,false,false,"INR",1);
        totals.addFlow("Bank","Other:Food:Fruit","", -300L,false,false,"INR",1);
        totals.addFlow("Bank","Other:Interest","", 4000L,true,false,"INR",1);
        totals.addFlow("Bank","Other","", -900L,false,true,"INR",1);
        CategoryReport expense=new CategoryReport(h,totals,false);
        assertEquals(1600L,totals.expenses());
        assertEquals(1600L,row(expense.rows(Set.of()),"Other").cents);
        List<AccountHierarchy.Row> expanded=expense.rows(Set.of("Other","Other:Food"));
        assertEquals(1600L,row(expanded,"Other").cents);
        assertEquals(500L,row(expanded,"Other").ownCents);
        assertEquals(1100L,row(expanded,"Other:Food").cents);
        assertEquals(800L,row(expanded,"Other:Food").ownCents);
        assertEquals(300L,row(expanded,"Other:Food:Fruit").cents);
        assertEquals(1600L,sum(expense.transactions("Other",true)));
        assertEquals(500L,sum(expense.transactions("Other",false)));
        assertEquals(800L,sum(expense.transactions("Other:Food",false)));
        assertEquals(1100L,sum(expense.transactions("Other:Food",true)));
        assertEquals("Fruit",expense.label("Other:Food:Fruit"));
        CategoryReport income=new CategoryReport(h,totals,true);
        assertEquals(4000L,row(income.rows(Set.of()),"Other").cents);
        assertEquals(4000L,sum(income.transactions("Other",true)));
        assertFalse(income.hasOwnTransactions("Other"));
    }
    @Test public void unknownPathsRemainFlatAndRefundOnlyCategoriesRemainVisible(){
        ReportTotals totals=new ReportTotals("INR",List.of(),null);
        totals.addFlow("Bank","Parent","",-100L,false,false,"INR",1);
        totals.addFlow("Bank","Parent:Child","",200L,false,false,"INR",1);
        CategoryReport r=new CategoryReport(AccountHierarchy.empty(),totals,false);
        assertEquals(2,r.rows(Set.of()).size());
        assertEquals(100L,row(r.rows(Set.of()),"Parent").cents);
        assertEquals(-200L,row(r.rows(Set.of()),"Parent:Child").cents);
        assertEquals("Parent:Child",r.label("Parent:Child"));
        assertEquals(100L,sum(r.transactions("Parent",true)));
        assertEquals(-100L,totals.expenses());
    }

    @Test public void selectedSubtreeAndZeroPostingCategoryDoNotBroadenScope(){
        AccountHierarchy h=new AccountHierarchy(Map.of(),Map.of("F","H","G","F","Z","H"),Map.of(),
            Map.of(),Map.of("Household","H","Household:Food","F","Household:Food:Fruit","G",
                "Household:Unused","Z","Travel","T"),Map.of("H","Household","F","Food","G","Fruit","Z","Unused","T","Travel"));
        ReportTotals t=new ReportTotals("INR",List.of(),null);
        t.addFlow("Bank","Household:Food","",-1000L,false,false,"INR",1);
        t.addFlow("Bank","Household:Food:Fruit","",-300L,false,false,"INR",1);
        t.addFlow("Bank","Travel","",-800L,false,false,"INR",1);
        CategoryReport all=new CategoryReport(h,t,false);
        assertEquals(2100L,all.total());
        assertTrue(all.choices().contains("Household:Unused"));
        CategoryReport food=new CategoryReport(h,t,false,"Household:Food");
        assertEquals(1300L,food.total());
        assertEquals(1,food.rows(Set.of()).size());
        assertEquals("Household:Food",food.rows(Set.of()).get(0).name);
        assertEquals(1300L,sum(food.transactions("Household:Food",true)));
        assertEquals(0L,sum(food.transactions("Travel",true)));
        assertEquals(2100L,t.expenses());
        CategoryReport unused=new CategoryReport(h,t,false,"Household:Unused");
        assertEquals(0L,unused.total());
        assertEquals("Household:Unused",unused.rows(Set.of()).get(0).name);
        String selectedKey=all.key("Household:Food");
        AccountHierarchy renamed=new AccountHierarchy(Map.of(),Map.of("F","H"),Map.of(),
            Map.of(),Map.of("Household","H","Household:Groceries","F"),Map.of("H","Household","F","Groceries"));
        assertEquals("Household:Groceries",new CategoryReport(renamed,t,false).pathForKey(selectedKey));
        assertNull(new CategoryReport(AccountHierarchy.empty(),t,false).pathForKey(selectedKey));
    }
}
