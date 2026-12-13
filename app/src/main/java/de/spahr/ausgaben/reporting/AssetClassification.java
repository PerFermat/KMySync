package de.spahr.ausgaben.reporting;

import de.spahr.ausgaben.db.Account;
import java.util.*;
import java.util.function.LongToIntFunction;

/** Read-only effective reporting classes. Source IDs, not account labels, determine ancestry.
 * Native monetary/depot/FD types remain authoritative. Generic assets use an explicit
 * classification first, then the nearest classified ancestor, then Other assets.
 * No changes to accounting, source file, or persisted preferences are made here.
 */
public final class AssetClassification {
    public static final int BANK=0, INVESTMENT=1, FD=2, OTHER=3;
    private final Map<String,Long> ids;
    private final Map<String,Integer> types;
    private final AccountHierarchy hierarchy;
    private final Map<String,String> localBySourceId=new HashMap<>();
    public AssetClassification(Map<String,Long> ids,Map<String,Integer> types,AccountHierarchy hierarchy){
        this.ids=ids;this.types=types;this.hierarchy=hierarchy;
        Set<String> duplicates=new HashSet<>();
        for(String label:ids.keySet()){
            String sourceId=hierarchy.id(label);
            if(sourceId!=null&&localBySourceId.putIfAbsent(sourceId,label)!=null)duplicates.add(sourceId);
        }
        for(String sourceId:duplicates)localBySourceId.remove(sourceId);
    }
    private static int nativeClass(int type){
        if((type>=1&&type<=3)||type==8)return BANK;
        if(type==7)return INVESTMENT;
        if(type==6)return FD;
        return -1;
    }
    public static boolean canClassify(int type){
        return nativeClass(type)<0&&!Account.isLiabilityType(type)
            &&type!=12&&type!=13&&type!=15&&type!=16;
    }
    private static boolean valid(int cls){return cls>=BANK&&cls<=OTHER;}
    private int explicit(String label,LongToIntFunction preferences){
        Long id=ids.get(label);
        return id==null||id<=0?-1:preferences.applyAsInt(id);
    }
    /** With includeOwn=false the result is the automatic (possibly inherited) choice. */
    public int resolve(String label,LongToIntFunction preferences,boolean includeOwn){
        int type=types.getOrDefault(label,0);
        int nativeValue=nativeClass(type);
        if(nativeValue>=0)return nativeValue;
        if(!canClassify(type))return OTHER;
        int own=includeOwn?explicit(label,preferences):-1;
        if(valid(own))return own;
        String start=hierarchy.id(label);
        if(start==null||!label.equals(localBySourceId.get(start)))return OTHER;
        List<String> chain=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        seen.add(start);
        String parent=hierarchy.parentsById.get(start);
        while(parent!=null&&!parent.isEmpty()){
            // A malformed cyclic hierarchy must not confer an inherited classification.
            if(!seen.add(parent))return OTHER;
            chain.add(parent);
            parent=hierarchy.parentsById.get(parent);
        }
        for(String sourceId:chain){
            String ancestor=localBySourceId.get(sourceId);
            if(ancestor==null)continue;
            int ancestorType=types.getOrDefault(ancestor,0);
            int inherited=nativeClass(ancestorType);
            if(inherited>=0)return inherited;
            if(!canClassify(ancestorType))return OTHER;
            inherited=explicit(ancestor,preferences);
            if(valid(inherited))return inherited;
        }
        return OTHER;
    }
    /** Repository selectors and investment calculations consume the same effective classes. */
    public static Map<Long,Integer> forAccounts(List<Account> accounts,AccountHierarchy hierarchy,LongToIntFunction preferences){
        Map<String,Long> ids=new LinkedHashMap<>();
        Map<String,Integer> types=new LinkedHashMap<>();
        for(Account a:accounts){ids.put(a.name,a.id);types.put(a.name,a.kmyType);}
        AssetClassification classifier=new AssetClassification(ids,types,hierarchy);
        Map<Long,Integer> result=new HashMap<>();
        for(Account a:accounts)result.put(a.id,classifier.resolve(a.name,preferences,true));
        return result;
    }
}
