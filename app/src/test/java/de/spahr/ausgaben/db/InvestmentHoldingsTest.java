package de.spahr.ausgaben.db;
import de.spahr.ausgaben.reporting.AccountHierarchy;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class InvestmentHoldingsTest {
    private static final long START=1704067200000L,END=START+365*86400000L;
    private Account account(long id,String name,int type){
        Account a=new Account(name);a.id=id;a.kmyType=type;a.currency="INR";return a;
    }
    private Booking opening(long id,String name,long cents){
        Booking b=new Booking();b.id=id;b.account=name;b.createdAt=START;b.amountCents=cents;b.isIncome=true;return b;
    }
    @Test public void zeroParentAndNestedInvestmentScopeConsolidateExactly(){
        List<Account> accounts=Arrays.asList(account(1,"Parent",0),account(2,"Investment A",9),account(3,"Intermediate",0),account(4,"Investment B",9),account(5,"Other",1));
        Map<String,String> ids=new LinkedHashMap<>(),parents=new LinkedHashMap<>();
        for(Account a:accounts)ids.put(a.name,"A"+a.id);
        parents.put("A2","A1");parents.put("A3","A1");parents.put("A4","A3");
        AccountHierarchy h=new AccountHierarchy(ids,parents);
        List<String> scope=h.scope("Parent",ids.keySet());
        InvestmentInsightsData r=InvestmentInsightsData.compute(new InvestmentInsightsData.Input("INR",accounts,scope,
                Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),
                Arrays.asList(opening(1,"Investment A",10000000L),opening(2,"Investment B",20000000L),opening(3,"Other",99999999L)),
                Collections.emptyList(),h,Map.of(2L,1,4L,1),true),END);
        assertEquals(30000000L,r.holdings.total);
        assertEquals(0L,r.portfolio.value);
        assertFalse(r.holdings.hierarchyUnavailable);
        List<AccountHierarchy.Row> collapsed=h.rows(r.holdings.accounts,r.holdings.balances,Collections.emptySet(),0);
        assertEquals(1,collapsed.size());assertEquals("Parent",collapsed.get(0).name);assertEquals(30000000L,collapsed.get(0).totalCents);
        List<AccountHierarchy.Row> expanded=h.rows(r.holdings.accounts,r.holdings.balances,new HashSet<>(Arrays.asList("Parent","Intermediate")),0);
        assertEquals(4,expanded.size());assertEquals(30000000L,expanded.get(0).totalCents);
        assertEquals(30000000L,expanded.stream().mapToLong(x->x.expanded?x.ownCents:x.totalCents).sum());
    }
    @Test public void depositsExcludedAndSecuritiesIncludedOnceWithoutChangingXirr(){
        Account bank=account(1,"Bank",1),parent=account(2,"Parent",0),fd=account(3,"Deposit",6),depot=account(4,"Depot",7);
        List<Account> accounts=Arrays.asList(bank,parent,fd,depot);
        Map<String,String> ids=new LinkedHashMap<>(),parents=new LinkedHashMap<>();
        for(Account a:accounts)ids.put(a.name,"A"+a.id);
        parents.put("A3","A2");parents.put("A4","A2");
        AccountHierarchy h=new AccountHierarchy(ids,parents);
        Security s=new Security("Depot","s","Fund","F","INR",12,END);
        SecurityTx t=new SecurityTx("Depot","s","Fund",START,"buy",10,10000,10000);t.moneyAccount="Bank";
        InvestmentInsightsData r=InvestmentInsightsData.compute(new InvestmentInsightsData.Input("INR",accounts,h.scope("Parent",ids.keySet()),
                Collections.singletonList(s),Collections.singletonList(t),Collections.emptyList(),Collections.emptyList(),
                Arrays.asList(opening(1,"Deposit",50000),opening(2,"Depot",10000),opening(3,"Bank",99000)),Collections.emptyList(),
                h,Collections.emptyMap(),true),END);
        assertEquals(12000L,r.holdings.total);assertEquals(12000L,r.portfolio.value);
        assertTrue(r.portfolio.complete());assertEquals(.20,r.portfolio.xirr.rate,1e-8);
        assertEquals(12000L,h.rows(r.holdings.accounts,r.holdings.balances,Collections.emptySet(),0).get(0).totalCents);
    }
    @Test public void nonInvestmentBalancesExcludedAcrossAllScopes(){
        Account bank=account(1,"Bank",2),fd=account(2,"Deposit",6),
                loan=account(3,"Loan",5),generic=account(4,"Designated investment",9),
                other=account(5,"Other asset",9);
        List<Account> accounts=Arrays.asList(bank,fd,loan,generic,other);
        List<Booking> bookings=Arrays.asList(opening(1,"Bank",100000),opening(2,"Deposit",200000),
                opening(3,"Loan",300000),opening(4,"Designated investment",400000),
                opening(5,"Other asset",500000));
        // A bank, FD or liability cannot become a holdings balance through a conflicting override.
        Map<Long,Integer> classes=Map.of(1L,1,2L,1,3L,1,4L,1,5L,3);
        for(List<String> scope:Arrays.asList(null,Arrays.asList("Bank","Deposit","Loan","Designated investment"),
                Collections.singletonList("Designated investment"))){
            InvestmentInsightsData r=InvestmentInsightsData.compute(new InvestmentInsightsData.Input(
                "INR",accounts,scope,Collections.emptyList(),Collections.emptyList(),
                Collections.emptyList(),Collections.emptyList(),bookings,Collections.emptyList(),
                AccountHierarchy.empty(),classes,false),END);
            assertEquals(400000L,r.holdings.total);
            assertEquals(Set.of("Designated investment"),r.holdings.accounts);
            assertEquals(Set.of("Designated investment"),r.holdings.balances.keySet());
            assertEquals(0L,r.portfolio.value);
        }
        for(String name:Arrays.asList("Bank","Deposit","Loan","Other asset")){
            InvestmentInsightsData r=InvestmentInsightsData.compute(new InvestmentInsightsData.Input(
                "INR",accounts,Collections.singletonList(name),Collections.emptyList(),Collections.emptyList(),
                Collections.emptyList(),Collections.emptyList(),bookings,Collections.emptyList(),
                AccountHierarchy.empty(),classes,false),END);
            assertEquals(0L,r.holdings.total);
            assertTrue(r.holdings.accounts.isEmpty());assertTrue(r.holdings.balances.isEmpty());
        }
    }
    @Test public void noHierarchyWarnsInsteadOfPretendingConsolidation(){
        Account parent=account(1,"Parent",0);
        InvestmentInsightsData r=InvestmentInsightsData.compute(new InvestmentInsightsData.Input("INR",Collections.singletonList(parent),
                Collections.singletonList("Parent"),Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),
                Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),AccountHierarchy.empty(),Collections.emptyMap(),true),END);
        assertTrue(r.holdings.hierarchyUnavailable);
    }
}
