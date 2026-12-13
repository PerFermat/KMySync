package de.spahr.ausgaben.reporting;

import java.util.*;
import java.nio.charset.StandardCharsets;
import de.spahr.ausgaben.db.Account;

/** Supplementary reference only; never creates or updates an accounting account. */
public final class FixedDepositAccountLink {
    public final String name,key,source;
    public FixedDepositAccountLink(String name,String key,String source){
        this.name=name;this.key=key;this.source=source;
    }
    public static FixedDepositAccountLink none(){return new FixedDepositAccountLink("","","");}
    public static FixedDepositAccountLink of(FixedDeposit deposit){
        return new FixedDepositAccountLink(deposit.account,deposit.accountKey,deposit.accountSource);
    }
    public static boolean eligible(Account a){return !a.isDepot()&&!a.isLiability()&&a.id>0;}
    /** Opaque source binding, with no credentials or URL stored in the deposit record. */
    public static String sourceKey(boolean kmy,String source){
        return kmy?UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8)).toString():"local";
    }
    public static FixedDepositAccountLink choose(Account a,AccountHierarchy hierarchy,String source){
        if(a==null)return none();
        if(!eligible(a))throw new IllegalArgumentException("Not a deposit account");
        String id=hierarchy.id(a.name);
        return new FixedDepositAccountLink(a.name,id!=null?"kmy:"+id:"local:"+a.id,source);
    }
    /** A legacy free-text name is not evidence of a verified link.
     * KMyMoney links survive renames once the renamed account is imported.
     * Local fallback requires both local ID and exact name, so renames are not guessed.
     */
    public Account resolve(List<Account> accounts,AccountHierarchy hierarchy,String currentSource){
        if(key.isEmpty()||!source.equals(currentSource))return null;
        Account match=null;
        for(Account a:accounts){
            if(!eligible(a))continue;
            boolean matches=key.startsWith("kmy:")?key.equals("kmy:"+hierarchy.id(a.name)):
                    key.equals("local:"+a.id)&&name.equals(a.name);
            if(matches){if(match!=null)return null;match=a;}
        }
        return match;
    }
}
