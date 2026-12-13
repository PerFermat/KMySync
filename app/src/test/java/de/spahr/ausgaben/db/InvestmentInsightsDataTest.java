package de.spahr.ausgaben.db;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import de.spahr.ausgaben.reporting.Xirr;

public class InvestmentInsightsDataTest {
    private static final long DAY=86400000L,START=1704067200000L,END=START+365*DAY;
    private SecurityTx tx(String action,double shares,long net,long date){
        SecurityTx t=new SecurityTx("Depot","s","Fund",date,action,shares,net,net);
        t.moneyAccount="Bank";return t;
    }
    private InvestmentInsightsData report(List<SecurityTx> txs,String currency,double price,List<Booking> bookings){
        Account a=new Account("Bank");a.currency="USD";
        Security s=new Security("Depot","s","Fund","F",currency,price,END);
        return InvestmentInsightsData.compute(new InvestmentInsightsData.Input("USD",Arrays.asList(a),null,
                Arrays.asList(s),txs,Collections.emptyList(),Collections.emptyList(),bookings,Collections.emptyList()),END);
    }
    @Test public void feesNetDividendsReinvestmentAndClosingValue(){
        InvestmentInsightsData r=report(Arrays.asList(tx("buy",10,10000,START),
                tx("dividend",0,1000,END),tx("reinvest",1,900,END)), "USD",10,Collections.emptyList());
        // Reinvestments without an external cash account are internal; this row has one,
        // so the first result must withhold return.
        assertFalse(r.portfolio.complete());
        SecurityTx reinvest=tx("reinvest",1,900,END);reinvest.moneyAccount="";
        r=report(Arrays.asList(tx("buy",10,10000,START),reinvest), "USD",10,Collections.emptyList());
        assertTrue(r.portfolio.complete());assertEquals(11000,r.portfolio.value);
        assertEquals(10000,r.portfolio.invested);assertEquals(1000,r.portfolio.gain());
        assertEquals(Xirr.Status.UNIQUE,r.portfolio.xirr.status);
        assertEquals(.10,r.portfolio.xirr.rate,1e-8);
    }
    @Test public void fullySoldAndForeignUnverified(){
        InvestmentInsightsData r=report(Arrays.asList(tx("buy",10,10000,START),tx("sell",-10,12000,END),
                tx("dividend",0,1000,END)), "USD",0,Collections.emptyList());
        assertTrue(r.portfolio.complete());assertTrue(r.securities.get(0).sold);
        assertEquals(3000,r.portfolio.gain());assertEquals(.30,r.portfolio.xirr.rate,1e-8);
        r=report(Arrays.asList(tx("buy",10,10000,START)), "EUR",10,Collections.emptyList());
        assertFalse(r.portfolio.complete());assertNull(r.portfolio.xirr.rate);
    }
    @Test public void inKindMovementRequiresValue(){
        InvestmentInsightsData r=report(Arrays.asList(tx("add",10,0,START)), "USD",12,Collections.emptyList());
        assertTrue(r.portfolio.issues.contains(InvestmentInsightsData.Issue.TRANSFER));
        assertNull(r.portfolio.xirr.rate);
    }
    @Test public void unrelatedBankActivityDoesNotSuppressImportedReturn(){
        Booking unrelated=new Booking();
        unrelated.id=1;unrelated.account="Bank";unrelated.createdAt=START;
        unrelated.amountCents=2000;unrelated.isIncome=false;unrelated.category="Food";
        InvestmentInsightsData r=report(Arrays.asList(tx("buy",10,10000,START)),
                "USD",12,Collections.singletonList(unrelated));
        assertTrue(r.portfolio.complete());
        assertEquals(10000,r.portfolio.invested);
        assertEquals(12000,r.portfolio.value);
        assertEquals(.20,r.securities.get(0).metrics.xirr.rate,1e-8);
        assertEquals(.20,r.portfolio.xirr.rate,1e-8);
    }
    @Test public void identicalImportedMovementsRemainIndependent(){
        Booking cash=new Booking();
        cash.id=1;cash.account="Bank";cash.createdAt=START;
        cash.amountCents=10000;cash.isIncome=false;cash.isTransfer=true;cash.transferAccount="Fund";
        InvestmentInsightsData r=report(Arrays.asList(tx("buy",10,10000,START),tx("buy",10,10000,START)),
                "USD",12,Collections.singletonList(cash));
        assertTrue(r.portfolio.complete());
        assertEquals(20000,r.portfolio.invested);
        assertEquals(24000,r.portfolio.value);
        assertEquals(.20,r.portfolio.xirr.rate,1e-8);
    }
    @Test public void pendingUnlinkedCashStillRequiresVerification(){
        SecurityTx pending=tx("buy",10,10000,START);pending.pending=true;
        InvestmentInsightsData r=report(Collections.singletonList(pending),"USD",12,Collections.emptyList());
        assertFalse(r.portfolio.complete());assertNull(r.portfolio.xirr.rate);
    }

    @Test public void internalReinvestmentWithFeeDoesNotSuppressReturn(){
        SecurityTx reinvest=tx("reinvest",1,900,END);
        reinvest.moneyAccount="";reinvest.feeCents=100;
        InvestmentInsightsData r=report(Arrays.asList(tx("buy",10,10000,START),reinvest),
                "USD",10,Collections.emptyList());
        assertTrue(r.portfolio.complete());assertEquals(10000,r.portfolio.invested);
        assertEquals(.10,r.portfolio.xirr.rate,1e-8);
    }
    @Test public void explicitValuedTransferCancelsInPortfolio(){
        long moved=START+180*DAY;
        SecurityTx buy=tx("buy",10,10000,START);
        SecurityTx remove=tx("remove",-10,0,moved);remove.moneyAccount="";
        SecurityTx add=tx("add",10,0,moved);add.depot="Second";add.moneyAccount="";
        Account bank=new Account("Bank");bank.currency="USD";
        List<Security> securities=Arrays.asList(
                new Security("Depot","s","Fund","F","USD",12,END),
                new Security("Second","s","Fund","F","USD",12,END));
        List<SecurityTxValueOverride> values=Arrays.asList(
                new SecurityTxValueOverride("Depot","s",moved,"remove",-10,11000),
                new SecurityTxValueOverride("Second","s",moved,"add",10,11000));
        InvestmentInsightsData r=InvestmentInsightsData.compute(new InvestmentInsightsData.Input(
                "USD",Collections.singletonList(bank),null,securities,Arrays.asList(buy,remove,add),
                Collections.emptyList(),values,Collections.emptyList(),Collections.emptyList()),END);
        assertTrue(r.portfolio.complete());
        assertEquals(10000,r.portfolio.invested);assertEquals(0,r.portfolio.proceeds);
        assertEquals(12000,r.portfolio.value);assertEquals(.20,r.portfolio.xirr.rate,1e-8);
        assertNotNull(r.securities.get(0).metrics.xirr.rate);
        assertNotNull(r.securities.get(1).metrics.xirr.rate);
        values.get(1).amountCents=11100;
        r=InvestmentInsightsData.compute(new InvestmentInsightsData.Input(
                "USD",Collections.singletonList(bank),null,securities,Arrays.asList(buy,remove,add),
                Collections.emptyList(),values,Collections.emptyList(),Collections.emptyList()),END);
        assertTrue(r.portfolio.issues.contains(InvestmentInsightsData.Issue.TRANSFER));
        assertNull(r.portfolio.xirr.rate);
    }

    @Test public void bonusAndSplitDoNotCreateInvestmentCashFlows(){
        SecurityTx buy=tx("buy",100,10000000,START);
        SecurityTx bonus=tx("bonus",100,0,START+60*DAY);bonus.moneyAccount="";
        SecurityTx split=tx("split",800,0,START+120*DAY);split.moneyAccount="";
        SecurityTx reverse=tx("split",-500,0,START+180*DAY);reverse.moneyAccount="";
        InvestmentInsightsData r=report(Arrays.asList(buy,bonus,split,reverse),"USD",240,Collections.emptyList());
        assertTrue(r.portfolio.complete());
        assertEquals(10000000,r.portfolio.invested);
        assertEquals(12000000,r.portfolio.value);
        assertEquals(.20,r.portfolio.xirr.rate,1e-8);
        assertEquals(.20,r.securities.get(0).metrics.xirr.rate,1e-8);
    }

    @Test public void partialPortfolioExcludesUnresolvedInputsButNotIndividualMathFailures(){
        Account bank=new Account("Bank");bank.currency="USD";
        SecurityTx buy=tx("buy",10,10000,START);
        SecurityTx invalid=tx("add",5,0,START);invalid.securityKmyId="other";
        SecurityTx sameDay=tx("buy",1,1000,END);sameDay.securityKmyId="third";
        List<Security> securities=Arrays.asList(
                new Security("Depot","s","Fund","F","USD",12,END),
                new Security("Depot","other","Unvalued transfer","X","USD",10,END),
                new Security("Depot","third","Same day","Y","USD",10,END));
        InvestmentInsightsData r=InvestmentInsightsData.compute(new InvestmentInsightsData.Input(
                "USD",Collections.singletonList(bank),null,securities,Arrays.asList(buy,invalid,sameDay),
                Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),Collections.emptyList()),END);
        assertFalse(r.portfolio.complete());assertNull(r.portfolio.xirr.rate);
        assertNotNull(r.partialPortfolio);assertEquals(2,r.partialIncluded);
        assertEquals(1,r.partialExcluded.size());assertTrue(r.partialExcluded.get(0).contains("Unvalued transfer"));
        assertEquals(.20,r.partialPortfolio.xirr.rate,1e-8);
    }

}
