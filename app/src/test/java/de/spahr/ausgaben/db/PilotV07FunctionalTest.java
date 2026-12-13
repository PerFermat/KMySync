package de.spahr.ausgaben.db;

import de.spahr.ausgaben.reporting.*;
import org.junit.Test;
import java.time.*;
import java.util.*;
import static org.junit.Assert.*;

/** Feature-level reconciliation using the actual reporting engine, not a duplicate calculator. */
public class PilotV07FunctionalTest {
    private final ZoneId zone=ZoneId.of("Asia/Kolkata");
    private long day(int y,int m,int d){return LocalDate.of(y,m,d).atStartOfDay(zone).toInstant().toEpochMilli();}
    private final long now=day(2026,12,13)+12*3600000L;
    private Booking booking(long id,String account,long amount,boolean income,String category,boolean transfer,long date){
        Booking b=new Booking();b.id=id;b.account=account;b.amountCents=amount;b.isIncome=income;
        b.category=category;b.isTransfer=transfer;b.createdAt=date;b.categoryIsIncome=income;return b;
    }
    private FinancialInsightsData.Input fixture(){
        List<Account> accounts=new ArrayList<>();
        for(String n:Arrays.asList("Bank","FD","Matured","Overdraft")){
            Account a=new Account(n);a.currency="INR";accounts.add(a);
        }
        List<Booking> b=Arrays.asList(
            booking(1,"Bank",100000,true,"Historical",false,day(1995,1,1)),
            booking(2,"FD",50000,true,"",true,day(2024,10,1)),
            booking(3,"Matured",10000,true,"",true,day(2025,1,1)),
            booking(4,"Matured",10000,false,"",true,day(2025,12,1)),
            booking(5,"Overdraft",3000,false,"",true,day(2026,1,1)),
            booking(6,"Bank",7000,true,"Salary",false,day(2026,3,29)),
            booking(7,"Bank",10000,true,"Salary",false,day(2026,4,1)),
            booking(8,"Bank",2000,false,"Food",false,day(2026,4,2)),
            booking(9,"Bank",500,true,"Interest",false,day(2026,4,4)-1),
            booking(10,"Bank",800,true,"Late",false,day(2026,4,4)),
            booking(11,"Bank",1000,false,"",true,day(2026,4,2)),
            booking(12,"Bank",3000,true,"Salary",false,day(2026,12,1))
        );
        AccountHierarchy h=new AccountHierarchy(
            Map.of("FD Group","p","FD","f","Matured","m","Bank","b","Overdraft","o"),
            Map.of("f","p","m","p","food","house","unused","house"),
            Map.of(),Map.of("Salary","salary","Interest","interest","Historical","hist","Late","late"),
            Map.of("Household","house","Food","food","Unused","unused"),
            Map.of("house","Household","food","Food","unused","Unused"));
        return new FinancialInsightsData.Input("INR",accounts,null,b,
            Arrays.asList(new BookingSplit(8,"Food",2500,false),new BookingSplit(8,"Salary",-500,true)),
            Collections.singletonList(new AnalysisExtra("Bank","Fees",100,false,day(2026,4,3))),
            Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),h);
    }
    private FinancialInsightsData compute(FinancialInsightsData.Input i,ReportPeriod p){
        return FinancialInsightsData.compute(i,now,new long[]{now},p.from,p.to,p.previousFrom,p.previousTo);
    }
    @Test public void customRangeReconcilesBoundariesSplitsTransfersAndPrior(){
        FinancialInsightsData d=compute(fixture(),ReportPeriod.custom(now,zone,LocalDate.of(2026,4,1),LocalDate.of(2026,4,3)));
        assertEquals(11000,d.current.income());
        assertEquals(2600,d.current.expenses());
        assertEquals(8400,d.current.surplus());
        assertEquals(7000,d.previous.income());assertEquals(0,d.previous.expenses());
        assertTrue(d.current.flowsComplete());assertTrue(d.current.balancesComplete());
        CategoryReport income=new CategoryReport(d.hierarchy,d.current,true);
        assertEquals(d.current.income(),income.total());
        assertFalse(income.rows(income.choices().stream().collect(java.util.stream.Collectors.toSet())).stream().anyMatch(r->r.name.equals("Historical")||r.name.equals("Late")));
        CategoryReport expenses=new CategoryReport(d.hierarchy,d.current,false);
        assertEquals(d.current.expenses(),expenses.total());
        assertFalse(expenses.rows(new HashSet<>(expenses.choices())).stream().anyMatch(r->r.name.equals("Unused")));
    }
    @Test public void accountTreeUsesSameCurrentValuesForEveryPeriod(){
        FinancialInsightsData.Input i=fixture();
        List<ReportPeriod> periods=Arrays.asList(ReportPeriod.of(now,zone,1,0,4),
            ReportPeriod.of(now,zone,3,0,4),ReportPeriod.of(now,zone,12,0,4),
            ReportPeriod.custom(now,zone,LocalDate.of(1995,1,1),LocalDate.of(1995,1,1)));
        FinancialInsightsData baseline=compute(i,periods.get(0));
        for(ReportPeriod p:periods){
            FinancialInsightsData d=compute(i,p);
            assertEquals(baseline.current.balanceRows(),d.current.balanceRows());
            assertEquals(baseline.current.assets(),d.current.assets());
            assertEquals(baseline.current.liabilities(),d.current.liabilities());
            assertEquals(baseline.current.netWorth(),d.current.netWorth());
            Map<String,Long> display=AccountTreePresentation.displayBalances(d.scopedAccounts,d.current);
            assertEquals(Long.valueOf(0),display.get("Matured"));
            List<AccountHierarchy.Row> assets=d.hierarchy.rows(d.scopedAccounts,display,Collections.singleton("FD Group"),1);
            assertEquals(d.current.assets(),assets.stream().mapToLong(r->r.expanded?r.ownCents:r.totalCents).sum());
            assertEquals(d.current.liabilities(),d.hierarchy.rows(d.scopedAccounts,display,Collections.emptySet(),2).stream().mapToLong(r->r.cents).sum());
            assertEquals(50000,assets.stream().filter(r->r.name.equals("FD Group")).findFirst().get().cents);
        }
        FinancialInsightsData historical=compute(i,periods.get(3));
        assertEquals(100000,historical.current.income());
        FinancialInsightsData fiscal=compute(i,periods.get(2));
        assertEquals(14800,fiscal.current.income());
    }
}
