package de.spahr.ausgaben.db;

import de.spahr.ausgaben.reporting.AccountHierarchy;
import de.spahr.ausgaben.reporting.ReportTotals;
import java.util.*;

/** Current-value report, deliberately separate from securities-only performance cash flows. */
public final class InvestmentHoldings {
    public final AccountHierarchy hierarchy;
    public final Set<String> accounts,issues;
    public final Map<String,Long> balances;
    public final boolean hierarchyUnavailable;
    public final long total;
    private InvestmentHoldings(AccountHierarchy hierarchy,Set<String> accounts,Map<String,Long> balances,Set<String> issues,boolean unavailable){
        this.hierarchy=hierarchy;this.accounts=Collections.unmodifiableSet(new LinkedHashSet<>(accounts));
        this.balances=Collections.unmodifiableMap(new LinkedHashMap<>(balances));
        this.issues=Collections.unmodifiableSet(new LinkedHashSet<>(issues));this.hierarchyUnavailable=unavailable;
        long t=0;for(long v:balances.values())t=Math.addExact(t,v);total=t;
    }
    private static String key(String name){return name==null?"":name.trim().toLowerCase(Locale.ROOT);}
    /** A depot is intrinsically eligible; a generic asset may be explicitly classified as
     * an investment. Bank/cash, fixed deposits and liabilities belong to other reports.
     * Keep the supporting cash accounts in Input for XIRR reconciliation, not holdings.
     */
    static boolean eligibleLedgerInvestment(Account a,Map<Long,Integer> classes){
        if(a.isLiability()||a.isDepot()||a.kmyType==6||a.kmyType==8||
                (a.kmyType>=1&&a.kmyType<=3))return false;
        return classes.getOrDefault(a.id,0)==1;
    }
    static InvestmentHoldings compute(InvestmentInsightsData.Input in,List<InvestmentInsightsData.SecurityRow> securities,long now){
        Set<String> depots=new HashSet<>();
        for(Account a:in.accounts.values())if(a.isDepot())depots.add(key(a.name));
        for(Security s:in.securities)depots.add(key(s.depot));
        for(SecurityTx t:in.txs)depots.add(key(t.depot));
        List<ReportTotals.Rate> rates=new ArrayList<>();
        for(FxRate f:in.rates)rates.add(new ReportTotals.Rate(f.fromCur,f.toCur,f.date,f.rate));
        ReportTotals converted=new ReportTotals(in.base,rates,null);
        Map<String,Long> ledger=new LinkedHashMap<>();
        for(Booking b:in.bookingIds.values())
            if(b.createdAt<=now&&in.selected(b.account)&&!depots.contains(key(b.account)))
                ledger.merge(key(b.account),b.isIncome?b.amountCents:Math.negateExact(b.amountCents),Math::addExact);
        Set<String> accounts=new LinkedHashSet<>(),issues=new LinkedHashSet<>();
        Set<String> local=new LinkedHashSet<>();
        for(Account a:in.accounts.values()){
            local.add(a.name);
            if(!in.selected(a.name)||a.isLiability())continue;
            boolean depot=depots.contains(key(a.name));
            if(!depot&&!eligibleLedgerInvestment(a,in.assetClasses))continue;
            accounts.add(a.name);
            if(depot)continue;
            Long cents=ledger.get(key(a.name));
            if(cents!=null&&cents!=0)converted.addBalance(a.name,cents,key(a.currency).isEmpty()?in.base:a.currency,now);
        }
        Map<String,Long> balances=new LinkedHashMap<>(converted.balanceRows());
        issues.addAll(converted.balanceIssues());
        for(InvestmentInsightsData.SecurityRow s:securities){
            accounts.add(s.depot);local.add(s.depot);
            if(!s.sold||s.metrics.value!=0)balances.merge(s.depot,s.metrics.value,Math::addExact);
            if(!s.sold&&(s.metrics.issues.contains(InvestmentInsightsData.Issue.PRICE)||s.metrics.issues.contains(InvestmentInsightsData.Issue.UNSUPPORTED)))issues.add(s.depot+" / "+s.name);
        }
        // AccountHierarchy.rows supplies source ancestors as display-only structure.
        // The holdings scope must contain only eligible accounts, never parent ledger
        // balances, unselected siblings or unrelated account names.
        for(String a:accounts)for(String missing:in.hierarchy.missing(a,local))issues.add(missing+" (not imported)");
        boolean unavailable=in.hierarchyExpected&&(in.hierarchy.idsByLabel.isEmpty()||
                (in.scope!=null&&!accounts.isEmpty()&&accounts.stream().noneMatch(a->in.hierarchy.id(a)!=null)));
        return new InvestmentHoldings(in.hierarchy,accounts,balances,issues,unavailable);
    }
}
