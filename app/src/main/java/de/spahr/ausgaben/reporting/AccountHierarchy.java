package de.spahr.ausgaben.reporting;

import java.util.*;

/**
 * Source account IDs are the only hierarchy keys. Labels bridge the existing
 * name-keyed local ledger to source IDs; never infer ancestry from a label.
 * Known source ancestors may appear as structural display nodes; no ledger balances are fabricated.
 */
public final class AccountHierarchy {
    public final Map<String,String> idsByLabel, parentsById, currenciesById;
    public final Map<String,String> incomeCategoryIds, expenseCategoryIds, categoryNamesById;
    private final Map<String,String> normalized = new HashMap<>();
    private final Set<String> ambiguous = new HashSet<>();
    public AccountHierarchy(Map<String,String> ids, Map<String,String> parents) {
        this(ids,parents,Collections.emptyMap());
    }
    public AccountHierarchy(Map<String,String> ids, Map<String,String> parents,Map<String,String> currencies) {
        this(ids,parents,currencies,Collections.emptyMap(),Collections.emptyMap(),Collections.emptyMap());
    }
    public AccountHierarchy(Map<String,String> ids,Map<String,String> parents,Map<String,String> currencies,
                            Map<String,String> incomeCategories,Map<String,String> expenseCategories,Map<String,String> categoryNames){
        incomeCategoryIds=Collections.unmodifiableMap(new LinkedHashMap<>(incomeCategories));
        expenseCategoryIds=Collections.unmodifiableMap(new LinkedHashMap<>(expenseCategories));
        categoryNamesById=Collections.unmodifiableMap(new LinkedHashMap<>(categoryNames));
        currenciesById=Collections.unmodifiableMap(new LinkedHashMap<>(currencies));
        idsByLabel = Collections.unmodifiableMap(new LinkedHashMap<>(ids));
        parentsById = Collections.unmodifiableMap(new LinkedHashMap<>(parents));
        for (Map.Entry<String,String> e : ids.entrySet()) {
            String k = key(e.getKey());
            String prior = normalized.putIfAbsent(k,e.getValue());
            if (prior != null && !prior.equals(e.getValue())) ambiguous.add(k);
        }
    }
    public static AccountHierarchy empty() {
        return new AccountHierarchy(Collections.emptyMap(),Collections.emptyMap());
    }
    private static String key(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }
    public String id(String label) {
        String k=key(label);
        return ambiguous.contains(k)?null:normalized.get(k);
    }
    public String currency(String label){String sourceId=id(label);return sourceId==null?"":currenciesById.getOrDefault(sourceId,"");}
    /** Cyclic source paths are not grouped, even if they contain a target. */
    private List<String> ancestors(String id) {
        List<String> result=new ArrayList<>();
        if(id==null)return result;
        Set<String> visited=new HashSet<>();
        visited.add(id);
        String p=parentsById.get(id);
        while(p!=null&&!p.isEmpty()){
            if(!visited.add(p))return Collections.emptyList();
            result.add(p);
            p=parentsById.get(p);
        }
        return result;
    }
    public boolean isDescendant(String child,String parent) {
        String p=id(parent);
        return p!=null&&ancestors(id(child)).contains(p);
    }
    public List<String> scope(String parent,Collection<String> local) {
        LinkedHashSet<String> result=new LinkedHashSet<>();
        result.add(parent);
        for(String name:local)if(isDescendant(name,parent))result.add(name);
        return new ArrayList<>(result);
    }
    /** Known source descendants that are absent from the locally imported accounts. */
    public List<String> missing(String parent,Collection<String> local) {
        Set<String> available=new HashSet<>();
        for(String name:local){String id=id(name);if(id!=null)available.add(id);}
        List<String> out=new ArrayList<>();
        for(String name:idsByLabel.keySet())
            if(isDescendant(name,parent)&&!available.contains(id(name)))out.add(name);
        return out;
    }
    public static final class Row {
        public final String name;
        public final int depth;
        public final long cents,ownCents,totalCents;
        public final boolean parent,expanded;
        Row(String name,int depth,long cents,long ownCents,long totalCents,boolean parent,boolean expanded){
            this.name=name;this.depth=depth;this.cents=cents;this.ownCents=ownCents;this.totalCents=totalCents;this.parent=parent;this.expanded=expanded;
        }
    }
    private static final class Node {
        final String name;
        final List<Node> children=new ArrayList<>();
        long own,total;
        boolean visible;
        Node(String name){this.name=name;}
    }
    /** A display-only tree: consolidated subtotals in both expansion states.
     * Filter 0 = signed net, 1 = positive balances, 2 = absolute negative balances.
     * Totals are never fed back into the ledger or investment calculations.
     */
    public List<Row> rows(Collection<String> local,Map<String,Long> balances,
                          Set<String> expanded,int filter) {
        return rows(local,balances,expanded,filter,true);
    }
    /** Selector callers use includeStructuralParents=false: a display-only parent has no local account ID. */
    public List<Row> rows(Collection<String> local,Map<String,Long> balances,
                          Set<String> expanded,int filter,boolean includeStructuralParents) {
        Map<String,Node> nodes=new LinkedHashMap<>();
        for(String name:local)nodes.putIfAbsent(name,new Node(name));
        for(String name:balances.keySet())nodes.putIfAbsent(name,new Node(name));
        if(includeStructuralParents){
            Map<String,String> knownLabels=new LinkedHashMap<>();
            Set<String> ambiguousIds=new HashSet<>();
            for(String label:idsByLabel.keySet()){
                String source=id(label);
                if(source==null)continue;
                String prior=knownLabels.putIfAbsent(source,label);
                if(prior!=null&&!prior.equals(label))ambiguousIds.add(source);
            }
            Set<String> present=new HashSet<>();
            for(String name:nodes.keySet()){
                String source=id(name);
                if(source!=null)present.add(source);
            }
            // Only ancestors of in-scope local rows are added. Do not import siblings,
            // infer names, or assign balances to missing ledger accounts.
            for(String name:new ArrayList<>(nodes.keySet())){
                for(String ancestor:ancestors(id(name))){
                    String label=knownLabels.get(ancestor);
                    if(label!=null&&!ambiguousIds.contains(ancestor)&&present.add(ancestor))
                        nodes.putIfAbsent(label,new Node(label));
                }
            }
        }
        Map<String,Node> byId=new HashMap<>();
        Set<String> duplicate=new HashSet<>();
        for(Node n:nodes.values()){
            String id=id(n.name);
            if(id!=null&&byId.putIfAbsent(id,n)!=null)duplicate.add(id);
        }
        List<Node> roots=new ArrayList<>();
        for(Node n:nodes.values()){
            Node parent=null;
            if(!duplicate.contains(id(n.name))){
                for(String a:ancestors(id(n.name))){
                    if(byId.containsKey(a)&&!duplicate.contains(a)){parent=byId.get(a);break;}
                }
            }
            if(parent==null)roots.add(n);else parent.children.add(n);
            Long balance=balances.get(n.name);
            if(balance!=null&&(filter==0||(filter==1&&balance>=0)||(filter==2&&balance<0))){
                n.own=filter==2?Math.negateExact(balance):balance;
                n.visible=true;
            }
        }
        List<Row> out=new ArrayList<>();
        for(Node root:roots){sum(root);emit(root,0,expanded,out);}
        return out;
    }
    private static void sum(Node n){
        n.total=n.own;
        for(Node child:n.children){sum(child);n.visible|=child.visible;n.total=Math.addExact(n.total,child.total);}
    }
    private static void emit(Node n,int depth,Set<String> expanded,List<Row> out){
        if(!n.visible)return;
        boolean parent=false;
        for(Node c:n.children)parent|=c.visible;
        boolean open=parent&&expanded.contains(n.name);
        out.add(new Row(n.name,depth,n.total,n.own,n.total,parent,open));
        if(open)for(Node c:n.children)emit(c,depth+1,expanded,out);
    }
}
