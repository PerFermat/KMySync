package de.spahr.ausgaben.db;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class FinancialInsightsDataTest {
    private Booking booking(long id, String account, long amount, boolean income, String category, boolean transfer) {
        Booking b = new Booking();
        b.id=id; b.account=account; b.amountCents=amount; b.isIncome=income;
        b.category=category; b.isTransfer=transfer; b.createdAt=20;
        b.categoryIsIncome=income;
        return b;
    }

    @Test public void importedLedgerSplitsFeesAndDatedSecurityValues() {
        Account cash = new Account("Cash"); cash.currency="USD";
        Account loan = new Account("Loan"); loan.currency="USD"; loan.kmyType=5;
        Account depot = new Account("Depot"); depot.currency="USD"; depot.kmyType=7;
        Account foreign = new Account("Foreign"); foreign.currency="EUR";
        Booking income=booking(1,"Cash",10000,true,"Salary",false);
        Booking expense=booking(2,"Cash",2000,false,"Food",false);
        Booking transfer=booking(3,"Cash",3000,false,"",true);
        Booking loanBalance=booking(4,"Loan",4000,false,"",true);
        Booking other=booking(5,"Foreign",5000,true,"",true);
        Booking depotLedger=booking(6,"Depot",99999,true,"",true);
        Booking future=booking(7,"Cash",100000,true,"Salary",false); future.createdAt=40;
        Security security=new Security("Depot","s","Fund","F","USD",30,15);
        SecurityDao.TxPoint tx=new SecurityDao.TxPoint();
        tx.depot="Depot"; tx.kmyId="s"; tx.date=10; tx.shares=2;
        FxRate rate=new FxRate("EUR","USD",10,1.2);
        FinancialInsightsData.Input input=new FinancialInsightsData.Input("USD",
                Arrays.asList(cash,loan,depot,foreign),null,
                Arrays.asList(income,expense,transfer,loanBalance,other,depotLedger,future),
                Arrays.asList(new BookingSplit(2,"Food",2500,false),new BookingSplit(2,"Salary",-500,true)),
                Collections.singletonList(new AnalysisExtra("Cash","Fees",100,false,20)),
                Collections.emptyList(),Collections.singletonList(rate),Collections.singletonList(security),
                Collections.singletonList(tx),Collections.emptyList());
        FinancialInsightsData result=FinancialInsightsData.compute(input,30,new long[]{5,12,30},0);
        assertEquals(17000,result.current.assets());
        assertEquals(4000,result.current.liabilities());
        assertEquals(13000,result.current.netWorth());
        assertEquals(10500,result.current.income());
        assertEquals(2600,result.current.expenses());
        assertEquals(7900,result.current.surplus());
        assertTrue(result.current.balancesComplete());
        assertTrue(result.current.flowsComplete());
        assertNull(result.netWorth[0]);
        assertNull(result.netWorth[1]); // held security before first price
        assertEquals(Long.valueOf(13000),result.netWorth[2]);
    }

    @Test public void groupScopeAndUnavailableExchangeRate() {
        Account a=new Account("A"); a.currency="USD";
        Account b=new Account("B"); b.currency="ABC";
        List<Booking> bookings=Arrays.asList(booking(1,"A",100,true,"Income",false),
                booking(2,"B",900,true,"Income",false));
        FinancialInsightsData.Input input=new FinancialInsightsData.Input("USD",Arrays.asList(a,b),
                Arrays.asList("A","a","B"),bookings,Collections.emptyList(),Collections.emptyList(),
                Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),
                Collections.emptyList(),Collections.emptyList());
        FinancialInsightsData result=FinancialInsightsData.compute(input,30,new long[]{30},0);
        assertEquals(100,result.current.netWorth());
        assertEquals(100,result.current.income());
        assertFalse(result.current.balancesComplete());
        assertFalse(result.current.flowsComplete());
        assertNull(result.netWorth[0]);
    }
}
