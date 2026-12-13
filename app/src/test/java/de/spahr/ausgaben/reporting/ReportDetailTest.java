package de.spahr.ausgaben.reporting;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class ReportDetailTest {
    @Test public void detailsReconcileAndRespectScopeAndRefunds() {
        ReportTotals t=new ReportTotals("USD",Collections.singletonList(new ReportTotals.Rate("EUR","USD",1,2)),Arrays.asList("bank","loan"));
        t.addBalance("bank",1500,"EUR",2);
        t.addBalance("loan",-500,"USD",2);
        t.addBalance("excluded",900,"USD",2);
        assertEquals(Long.valueOf(3000),t.balanceRows().get("bank"));
        assertEquals(2500,t.balanceRows().values().stream().mapToLong(Long::longValue).sum());
        t.addFlow("bank","Food","Shop",-250,false,false,"EUR",2);
        t.addFlow("bank","Food","Refund",50,false,false,"EUR",2);
        t.addFlow("bank","Salary","Employer",1000,true,false,"USD",2);
        t.addFlow("bank","Transfer","",999,true,true,"USD",2);
        t.addFlow("excluded","Other","",999,true,false,"USD",2);
        assertEquals(3,t.flowRows().size());
        assertEquals(400,t.expenses());
        assertEquals(1000,t.income());
        assertEquals(t.expenses(),t.flowRows().stream().filter(r->!r.income).mapToLong(r->r.cents).sum());
        assertEquals(t.income(),t.flowRows().stream().filter(r->r.income).mapToLong(r->r.cents).sum());
    }
}
