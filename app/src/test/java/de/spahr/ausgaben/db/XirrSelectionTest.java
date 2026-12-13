package de.spahr.ausgaben.db;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import de.spahr.ausgaben.reporting.AccountHierarchy;

public class XirrSelectionTest {
    private static final long DAY=86400000L,START=1704067200000L,END=START+365*DAY;
    private SecurityTx tx(String depot,String id,String action,double shares,long net,long date){
        SecurityTx t=new SecurityTx(depot,id,id,date,action,shares,net,net);t.moneyAccount="Bank";return t;
    }
    private InvestmentInsightsData report(Map<String,String> excluded){
        Account bank=new Account("Bank");bank.currency="INR";
        // At 10% annual growth: first 10000 cents grows to 11000; a second
        // purchase 182 days later grows from 20000 to round(20000*1.1^(183/365)).
        double secondPrice=Math.round(20000*Math.pow(1.1,183d/365))/100d;
        List<Security> securities=Arrays.asList(new Security("Depot","A","A","A","INR",110,END),
            new Security("Depot","B","B","B","INR",secondPrice,END),
            new Security("Depot","C","C","C","INR",0,END));
        List<SecurityTx> txs=Arrays.asList(tx("Depot","A","buy",1,10000,START),
            tx("Depot","B","buy",1,20000,START+182*DAY),tx("Depot","C","buy",1,30000,START));
        return InvestmentInsightsData.compute(new InvestmentInsightsData.Input("INR",Collections.singletonList(bank),null,
            securities,txs,Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),
            AccountHierarchy.empty(),Collections.emptyMap(),false,Collections.emptyMap(),excluded),END);
    }
    @Test public void selectedCashFlowsReconcileWithoutChangingFullPortfolio(){
        InvestmentInsightsData baseline=report(Collections.emptyMap());
        InvestmentInsightsData selected=report(Collections.singletonMap("C","saved:data"));
        assertFalse(selected.portfolio.complete());assertNull(selected.portfolio.xirr.rate);
        assertEquals(baseline.portfolio.value,selected.portfolio.value);
        assertEquals(baseline.portfolio.invested,selected.portfolio.invested);
        assertEquals(baseline.holdings.total,selected.holdings.total);
        assertEquals(2,selected.selectedIncluded);assertEquals(1,selected.selectedExcluded.size());
        assertTrue(selected.selectedPortfolio.complete());assertEquals(.10,selected.selectedPortfolio.xirr.rate,0.00005);
        assertEquals(30000,selected.selectedPortfolio.invested);
        assertNull(selected.securities.get(2).metrics.xirr.rate);
    }
    @Test public void selectingAcrossDepotsCancelsBothInternalTransferLegs(){
        Account bank=new Account("Bank");bank.currency="INR";
        long moved=START+180*DAY;
        SecurityTx buy=tx("Depot","A","buy",10,10000,START);
        SecurityTx remove=tx("Depot","A","remove",-10,0,moved);remove.moneyAccount="";
        SecurityTx add=tx("Second","A","add",10,0,moved);add.moneyAccount="";
        SecurityTx other=tx("Depot","B","buy",10,10000,START);
        List<Security> securities=Arrays.asList(new Security("Depot","A","A","A","INR",12,END),
            new Security("Second","A","A","A","INR",12,END),
            new Security("Depot","B","B","B","INR",8,END));
        List<SecurityTxValueOverride> overrides=Arrays.asList(
            new SecurityTxValueOverride("Depot","A",moved,"remove",-10,11000),
            new SecurityTxValueOverride("Second","A",moved,"add",10,11000));
        List<SecurityTx> txs=Arrays.asList(buy,remove,add,other);
        InvestmentInsightsData included=InvestmentInsightsData.compute(new InvestmentInsightsData.Input("INR",
            Collections.singletonList(bank),null,securities,txs,Collections.emptyList(),overrides,
            Collections.emptyList(),Collections.emptyList(),AccountHierarchy.empty(),Collections.emptyMap(),false,
            Collections.emptyMap(),Collections.singletonMap("B","session:other")),END);
        assertTrue(included.portfolio.complete());assertEquals(0d,included.portfolio.xirr.rate,1e-8);
        assertTrue(included.selectedPortfolio.complete());assertEquals(.20,included.selectedPortfolio.xirr.rate,1e-8);
        assertEquals(10000,included.selectedPortfolio.invested);assertEquals(0,included.selectedPortfolio.proceeds);
        assertEquals(2,included.selectedIncluded);
        InvestmentInsightsData excluded=InvestmentInsightsData.compute(new InvestmentInsightsData.Input("INR",
            Collections.singletonList(bank),null,securities,txs,Collections.emptyList(),overrides,
            Collections.emptyList(),Collections.emptyList(),AccountHierarchy.empty(),Collections.emptyMap(),false,
            Collections.emptyMap(),Collections.singletonMap("A","saved:other")),END);
        assertEquals(2,excluded.selectedExcluded.size());assertEquals(1,excluded.selectedIncluded);
        assertEquals(-.20,excluded.selectedPortfolio.xirr.rate,1e-8);
        assertEquals(included.holdings.total,excluded.holdings.total);
    }

    @Test public void includedUnknownStillBlocksAndAllExcludedHasNoReturn(){
        InvestmentInsightsData incomplete=report(Collections.singletonMap("A","session:other"));
        assertFalse(incomplete.selectedPortfolio.complete());assertNull(incomplete.selectedPortfolio.xirr.rate);
        Map<String,String> all=new HashMap<>();for(String id:Arrays.asList("A","B","C"))all.put(id,"saved:other");
        InvestmentInsightsData empty=report(all);assertEquals(0,empty.selectedIncluded);assertNull(empty.selectedPortfolio);
        assertEquals(3,empty.securities.size());assertEquals(3,empty.selectedExcluded.size());
    }
}
