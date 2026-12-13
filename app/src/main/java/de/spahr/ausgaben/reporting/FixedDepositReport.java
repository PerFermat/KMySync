package de.spahr.ausgaben.reporting;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

/** Read-only report on the supplementary FD register; no ledger balances or FX estimates. */
public final class FixedDepositReport {
    private FixedDepositReport(){}
    public static final class Totals {
        public final int count,missingMaturity;
        public final long principal,knownMaturity;
        Totals(int count,int missing,long principal,long maturity){
            this.count=count;this.missingMaturity=missing;this.principal=principal;this.knownMaturity=maturity;
        }
    }
    public static List<FixedDeposit> outstanding(Collection<FixedDeposit> rows){
        List<FixedDeposit> out=new ArrayList<>();
        for(FixedDeposit f:rows)if(!f.settled)out.add(f);
        out.sort(Comparator.comparing((FixedDeposit f)->f.maturity).thenComparing(f->f.bank,String.CASE_INSENSITIVE_ORDER).thenComparing(f->f.reference));
        return out;
    }
    public static List<FixedDeposit> between(Collection<FixedDeposit> rows,LocalDate from,LocalDate to){
        if(to.isBefore(from))throw new IllegalArgumentException("Reversed period");
        List<FixedDeposit> out=new ArrayList<>();
        for(FixedDeposit f:outstanding(rows))if(!f.maturity.isBefore(from)&&!f.maturity.isAfter(to))out.add(f);
        return out;
    }
    public static List<FixedDeposit> overdue(Collection<FixedDeposit> rows,LocalDate today){
        List<FixedDeposit> out=new ArrayList<>();
        for(FixedDeposit f:outstanding(rows))if(f.maturity.isBefore(today))out.add(f);
        return out;
    }
    public static Map<String,List<FixedDeposit>> byCurrency(Collection<FixedDeposit> rows){
        Map<String,List<FixedDeposit>> out=new TreeMap<>();
        for(FixedDeposit f:rows)out.computeIfAbsent(ReportCurrency.key(f.currency),k->new ArrayList<>()).add(f);
        return out;
    }
    public static Map<String,List<FixedDeposit>> byBank(Collection<FixedDeposit> rows){
        Map<String,List<FixedDeposit>> out=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for(FixedDeposit f:rows)out.computeIfAbsent(f.bank.trim(),k->new ArrayList<>()).add(f);
        return out;
    }
    public static Map<YearMonth,List<FixedDeposit>> byMonth(Collection<FixedDeposit> rows){
        Map<YearMonth,List<FixedDeposit>> out=new TreeMap<>();
        for(FixedDeposit f:rows)out.computeIfAbsent(YearMonth.from(f.maturity),k->new ArrayList<>()).add(f);
        return out;
    }
    /** Fail on mixed currencies; absent maturity amounts are never represented as zero totals. */
    public static Totals total(Collection<FixedDeposit> rows){
        long principal=0,known=0;int count=0,missing=0;String currency=null;
        for(FixedDeposit f:rows){
            String c=ReportCurrency.key(f.currency);
            if(currency==null)currency=c;else if(!currency.equals(c))throw new IllegalArgumentException("Mixed currencies");
            count++;principal=Math.addExact(principal,f.principal);
            if(f.maturityAmount==null)missing++;else known=Math.addExact(known,f.maturityAmount);
        }
        return new Totals(count,missing,principal,known);
    }
}
