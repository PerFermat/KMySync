package de.spahr.ausgaben.reporting;
import java.time.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class FixedDepositReportTest {
    private static final LocalDate TODAY=LocalDate.of(2026,12,11);
    private static FixedDeposit fd(String id,String bank,String currency,int days,long principal,Long maturity,boolean settled){
        return new FixedDeposit(id,bank,"Holder",id,"",currency,principal,TODAY.minusYears(2),TODAY.plusDays(days),null,FixedDeposit.Method.UNSPECIFIED,maturity,null,settled,false,7);
    }
    @Test public void inclusivePeriodsExcludeSettledAndSeparateOverdue(){
        List<FixedDeposit> rows=Arrays.asList(fd("1","HDFC","INR",0,100L,110L,false),fd("2","HDFC","INR",90,200L,230L,false),
                fd("3","BOB","INR",91,300L,null,false),fd("4","BOB","INR",-1,400L,440L,false),fd("5","BOB","INR",15,500L,550L,true));
        List<FixedDeposit> selected=FixedDepositReport.between(rows,TODAY,TODAY.plusDays(90));
        assertEquals(2,selected.size());assertEquals(300L,FixedDepositReport.total(selected).principal);
        assertEquals(340L,FixedDepositReport.total(selected).knownMaturity);
        assertEquals(400L,FixedDepositReport.total(FixedDepositReport.overdue(rows,TODAY)).principal);
        assertEquals(4,FixedDepositReport.outstanding(rows).size());
        assertEquals(1,FixedDepositReport.between(rows,TODAY,TODAY).size());
    }
    @Test public void monthBankSubtotalsReconcileAndUnknownMaturityNotZero(){
        List<FixedDeposit> rows=Arrays.asList(fd("1","HDFC","INR",5,100L,110L,false),fd("2","hdfc","₹",10,200L,null,false),
                fd("3","BOB","INR",12,300L,330L,false),fd("4","HDFC","INR",40,400L,450L,false));
        assertEquals(1,FixedDepositReport.byCurrency(rows).size());
        Map<YearMonth,List<FixedDeposit>> months=FixedDepositReport.byMonth(rows);
        assertEquals(2,months.size());long sum=0;
        for(List<FixedDeposit> month:months.values())for(List<FixedDeposit> bank:FixedDepositReport.byBank(month).values())sum+=FixedDepositReport.total(bank).principal;
        assertEquals(FixedDepositReport.total(rows).principal,sum);
        FixedDepositReport.Totals decHdfc=FixedDepositReport.total(FixedDepositReport.byBank(months.get(YearMonth.of(2026,12))).get("HDFC"));
        assertEquals(2,decHdfc.count);assertEquals(1,decHdfc.missingMaturity);assertEquals(110L,decHdfc.knownMaturity);
    }
    @Test public void foreignCurrencyNeverAddedToLocalCurrency(){
        List<FixedDeposit> rows=Arrays.asList(fd("1","Bank","INR",3,100L,null,false),fd("2","Bank","USD",3,100L,110L,false));
        assertEquals(2,FixedDepositReport.byCurrency(rows).size());
        try{FixedDepositReport.total(rows);fail("Mixed currencies");}catch(IllegalArgumentException expected){}
        assertEquals(1,FixedDepositReport.total(FixedDepositReport.byCurrency(rows).get("INR")).missingMaturity);
    }
}
