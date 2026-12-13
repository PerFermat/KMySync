package de.spahr.ausgaben.reporting;

import java.util.*;

/** Read-only view over reconciled signed flows. Source IDs establish ancestry,
 * not punctuation in a category label. Unknown/local categories remain flat.
 */
public final class CategoryReport {
    private final AccountHierarchy tree;
    private final Map<String,String> names;
    private final Map<String,Long> amounts=new LinkedHashMap<>();
    private final List<ReportTotals.FlowRow> flows=new ArrayList<>();
    private final Set<String> available=new LinkedHashSet<>();
    private final String selection;
    public CategoryReport(AccountHierarchy source,ReportTotals totals,boolean income){
        this(source,totals,income,null);
    }
    public CategoryReport(AccountHierarchy source,ReportTotals totals,boolean income,String selected){
        tree=new AccountHierarchy(income?source.incomeCategoryIds:source.expenseCategoryIds,source.parentsById);
        names=source.categoryNamesById;
        available.addAll(tree.idsByLabel.keySet());
        selection=selected;
        for(ReportTotals.FlowRow flow:totals.flowRows())if(flow.income==income){
            available.add(flow.category);
            if(selected!=null&&!selected.equals(flow.category)&&!tree.isDescendant(flow.category,selected))continue;
            flows.add(flow);
            amounts.merge(flow.category,flow.cents,Math::addExact);
        }
    }
    /** All known categories, including categories without postings in this period. */
    public List<String> choices(){
        List<String> out=new ArrayList<>(available);
        out.sort(Comparator.naturalOrder());
        return out;
    }
    public String key(String path){
        String id=tree.id(path);
        return id==null?"path:"+path:"id:"+id;
    }
    public String pathForKey(String key){
        if(key==null)return null;
        for(String path:available)if(key.equals(key(path)))return path;
        return null;
    }
    public long total(){
        long total=0;for(long amount:amounts.values())total=Math.addExact(total,amount);return total;
    }
    public List<AccountHierarchy.Row> rows(Set<String> expanded){
        if(selection==null)return tree.rows(amounts.keySet(),amounts,expanded,0);
        // Include only nodes inside the selected subtree. Do not add its ancestors.
        Set<String> local=new LinkedHashSet<>();
        local.add(selection);
        for(String path:available)if(tree.isDescendant(path,selection))local.add(path);
        Map<String,Long> values=new LinkedHashMap<>(amounts);
        if(available.contains(selection))values.putIfAbsent(selection,0L);
        return tree.rows(local,values,expanded,0,false);
    }
    public String label(String path){
        String id=tree.id(path);
        return id==null?path:names.getOrDefault(id,path);
    }
    public boolean hasOwnTransactions(String path){return amounts.containsKey(path);}
    public List<ReportTotals.FlowRow> transactions(String path,boolean descendants){
        List<ReportTotals.FlowRow> result=new ArrayList<>();
        for(ReportTotals.FlowRow flow:flows)
            if(path.equals(flow.category)||(descendants&&tree.isDescendant(flow.category,path)))result.add(flow);
        return result;
    }
}
