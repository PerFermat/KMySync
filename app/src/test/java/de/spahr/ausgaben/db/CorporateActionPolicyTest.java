package de.spahr.ausgaben.db;
import de.spahr.ausgaben.reporting.AccountHierarchy;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class CorporateActionPolicyTest {
    private static final long START=1704067200000L,END=START+365*86400000L;
    private SecurityTx movement(String action,double shares,long net,long date){
        return new SecurityTx("Depot","S","Fund",date,action,shares,net,net);
    }
    private InvestmentInsightsData compute(List<SecurityTx> txs,Map<String,String> policy){
        Account bank=new Account("Bank");bank.currency="INR";
        Security s=new Security("Depot","S","Fund","F","INR",60,END);
        return InvestmentInsightsData.compute(new InvestmentInsightsData.Input("INR",Collections.singletonList(bank),null,
            Collections.singletonList(s),txs,Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),
            Collections.emptyList(),AccountHierarchy.empty(),Collections.emptyMap(),false,policy),END);
    }
    @Test public void ambiguousBonusCanBeConfirmedWithoutChangingQuantityOrSource(){
        SecurityTx buy=movement("buy",100,1000000,START);buy.moneyAccount="Bank";
        SecurityTx add=movement("add",100,0,START+100*86400000L);
        List<SecurityTx> txs=Arrays.asList(buy,add);
        InvestmentInsightsData asRecorded=compute(txs,Collections.emptyMap());
        assertTrue(asRecorded.portfolio.complete());assertEquals(.20,asRecorded.portfolio.xirr.rate,1e-8);
        assertEquals(1,asRecorded.portfolio.assumedZeroMovements);
        Map<String,String> policy=Collections.singletonMap(CorporateActionPolicy.movementKey(add,AccountHierarchy.empty()),"noncash");
        InvestmentInsightsData r=compute(txs,policy);
        assertTrue(r.portfolio.complete());assertEquals(1200000,r.portfolio.value);
        assertEquals(1000000,r.portfolio.invested);assertEquals(.20,r.portfolio.xirr.rate,1e-8);
        assertEquals("add",add.action);assertEquals(100,add.shares,0);
        assertEquals(0,r.portfolio.assumedZeroMovements);
        assertEquals(1,compute(txs,Collections.emptyMap()).portfolio.assumedZeroMovements);
        assertFalse(compute(txs,Collections.singletonMap(CorporateActionPolicy.movementKey(add,AccountHierarchy.empty()),"transfer")).portfolio.complete());
    }
    @Test public void moneyAndDuplicateMovementsCannotBeSilentlyReclassified(){
        SecurityTx t=movement("buy",10,500,START);
        assertFalse(CorporateActionPolicy.eligible(t));
        SecurityTx a=movement("add",10,0,START);
        Map<String,String> p=Collections.singletonMap(CorporateActionPolicy.movementKey(a,AccountHierarchy.empty()),"noncash");
        assertEquals("add",CorporateActionPolicy.classify(a,false,null,p,AccountHierarchy.empty()));
        assertEquals("add",CorporateActionPolicy.classify(a,true,100L,p,AccountHierarchy.empty()));
        InvestmentInsightsData duplicates=compute(Arrays.asList(a,movement("add",10,0,START)),p);
        assertEquals(2,duplicates.portfolio.assumedZeroMovements);assertNull(duplicates.portfolio.xirr.rate);
    }
    @Test public void explicitBonusDescriptorIsRecognisedButNotAnArbitraryNote(){
        SecurityTx a=movement("add",100,0,START);a.note="Bonus shares 1:1";
        assertTrue(CorporateActionPolicy.explicitBonus(a));
        a.note="Transfer, not bonus shares";assertFalse(CorporateActionPolicy.explicitBonus(a));
        a.note="Bonus shares";a.moneyAccount="Bank";assertFalse(CorporateActionPolicy.explicitBonus(a));
    }
}
