package de.spahr.ausgaben.db;

import java.util.*;
import de.spahr.ausgaben.reporting.AccountHierarchy;

/** Read-only reporting scope; individual account and group IDs are separate namespaces. */
public final class ReportSelection {
    public final long groupId,accountId;
    public final String name;
    public final boolean closed,parent;
    public final int depth;
    private ReportSelection(long groupId,long accountId,String name,boolean closed,boolean parent,int depth){
        this.groupId=groupId;this.accountId=accountId;this.name=name;this.closed=closed;
        this.parent=parent;this.depth=depth;
    }
    static List<ReportSelection> options(AccountDao accounts,AccountGroupDao groups){
        return options(accounts,groups,AccountHierarchy.empty());
    }
    static List<ReportSelection> options(AccountDao accounts,AccountGroupDao groups,AccountHierarchy hierarchy){
        return options(accounts,groups,hierarchy,false,Collections.emptyMap());
    }

    private static Set<String> eligibleInvestments(List<Account> accounts,Map<Long,Integer> classes){
        Set<String> eligible=new LinkedHashSet<>();
        for(Account a:accounts)if(a.isDepot()||InvestmentHoldings.eligibleLedgerInvestment(a,classes))
            eligible.add(a.name);
        return eligible;
    }

    static List<ReportSelection> options(AccountDao accounts,AccountGroupDao groups,AccountHierarchy hierarchy,
                                         boolean investmentOnly,Map<Long,Integer> classes){
        List<Account> all=accounts.getAllOrdered();
        Set<String> eligible=investmentOnly?eligibleInvestments(all,classes):null;
        List<ReportSelection> out=new ArrayList<>();
        out.add(new ReportSelection(0,0,"",false,false,0));
        for(AccountGroup group:groups.getAll()){
            List<String> members=accounts.getNamesInGroupForReports(group.id);
            if(eligible==null?!members.isEmpty():members.stream().anyMatch(eligible::contains))
                out.add(new ReportSelection(group.id,0,group.name,false,false,0));
        }
        Map<String,Account> byName=new LinkedHashMap<>();
        Map<String,Long> balances=new LinkedHashMap<>();
        for(Account a:all){
            // A locally available parent can select its eligible descendants, but its own
            // unrelated balance cannot enter an investment report.
            if(eligible!=null&&!eligible.contains(a.name)&&
                    eligible.stream().noneMatch(child->hierarchy.isDescendant(child,a.name)))continue;
            byName.put(a.name,a);balances.put(a.name,0L);
        }
        for(AccountHierarchy.Row row:hierarchy.rows(byName.keySet(),balances,byName.keySet(),0,false)){
            Account a=byName.get(row.name);
            out.add(new ReportSelection(0,a.id,a.name,a.closed,row.parent,row.depth));
        }
        return out;
    }
    /** Explicit selection is narrowed to eligible accounts. All retains the established
     * engine's all-investment behavior, including source security records.
     * Supporting cash bookings are not removed from the reporting input.
     */
    static List<String> resolveInvestment(AccountDao accounts,long groupId,long accountId,
                                           AccountHierarchy hierarchy,Map<Long,Integer> classes){
        List<String> selected=resolve(accounts,groupId,accountId,hierarchy);
        if(selected==null)return null;
        Set<String> eligible=eligibleInvestments(accounts.getAllOrdered(),classes);
        List<String> narrowed=new ArrayList<>();
        for(String name:selected)if(eligible.contains(name))narrowed.add(name);
        return narrowed;
    }
    static List<String> resolve(AccountDao accounts,long groupId,long accountId){
        return resolve(accounts,groupId,accountId,AccountHierarchy.empty());
    }
    static List<String> resolve(AccountDao accounts,long groupId,long accountId,AccountHierarchy hierarchy){
        if(groupId>0&&accountId>0)throw new IllegalArgumentException("Ambiguous report scope");
        if(accountId>0){
            String name=accounts.getReportAccountName(accountId);
            if(name==null)throw new IllegalArgumentException("Account no longer available");
            List<String> local=new ArrayList<>();
            for(Account a:accounts.getAllOrdered())local.add(a.name);
            return hierarchy.scope(name,local);
        }
        if(groupId>0){
            List<String> names=accounts.getNamesInGroupForReports(groupId);
            if(names.isEmpty())throw new IllegalArgumentException("Group no longer available");
            return names;
        }
        return null;
    }
}
