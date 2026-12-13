package de.spahr.ausgaben.db;
import de.spahr.ausgaben.reporting.AccountHierarchy;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class DemergerXirrTest {
    private static final long DAY=86400000L,START=1704067200000L,END=START+365*DAY;
    private SecurityTx tx(String id,String action,double quantity,long amount,long date,String account){
        SecurityTx t=new SecurityTx("Depot",id,id,date,action,quantity,amount,amount);t.moneyAccount=account;return t;
    }
    private InvestmentInsightsData compute(List<SecurityTx> txs,List<Security> securities,Map<String,String> policy){
        Account bank=new Account("Bank");bank.currency="INR";
        AccountHierarchy h=new AccountHierarchy(Collections.singletonMap("Adjustment","ADJ"),Collections.emptyMap(),Collections.singletonMap("ADJ","INR"));
        return InvestmentInsightsData.compute(new InvestmentInsightsData.Input("INR",Collections.singletonList(bank),null,
            securities,txs,Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),
            h,Collections.emptyMap(),true,policy),END);
    }
    @Test public void demergerNotionalSaleRestorationAndPurchaseDoNotChangeCombinedReturn(){
        long date=START+180*DAY;
        // Original 62 parent shares, 111220.46 cost. Temporary 5205.12
        // sale/purchase allocation, equal same-day cash flows. Restore parent quantity.
        SecurityTx initial=tx("RIL","buy",62,11122046,START,"Bank");
        SecurityTx sale=tx("RIL","sell",-2.901601,520512,date,"Adjustment");
        SecurityTx restore=tx("RIL","add",2.901601,0,date,"");
        SecurityTx purchase=tx("JIO","buy",62,520512,date,"Adjustment");
        List<Security> securities=Arrays.asList(new Security("Depot","RIL","RIL","RIL","INR",2000,END),
            new Security("Depot","JIO","JIO","JIO","INR",240,END));
        InvestmentInsightsData r=compute(Arrays.asList(initial,sale,restore,purchase),securities,Collections.emptyMap());
        assertTrue(r.portfolio.complete());assertEquals(1,r.portfolio.assumedZeroMovements);
        assertEquals(13888000,r.portfolio.value);
        assertEquals(13888000d/11122046d-1,r.portfolio.xirr.rate,1e-8);
        assertEquals(12400000,r.securities.get(0).metrics.value);
        assertEquals(1488000,r.securities.get(1).metrics.value);
    }
    @Test public void removalWithoutCashIsNotSaleAndExplicitTransferStillRequiresValue(){
        SecurityTx buy=tx("RIL","buy",100,1000000,START,"Bank");
        SecurityTx remove=tx("RIL","remove",-20,0,START+DAY,"");
        List<Security> securities=Collections.singletonList(new Security("Depot","RIL","RIL","RIL","INR",150,END));
        InvestmentInsightsData r=compute(Arrays.asList(buy,remove),securities,Collections.emptyMap());
        assertTrue(r.portfolio.complete());assertEquals(0,r.portfolio.proceeds);
        assertEquals(1200000,r.portfolio.value);assertEquals(.20,r.portfolio.xirr.rate,1e-8);
        remove.note="External transfer";r=compute(Arrays.asList(buy,remove),securities,Collections.emptyMap());
        assertFalse(r.portfolio.complete());assertNull(r.portfolio.xirr.rate);
    }
}
