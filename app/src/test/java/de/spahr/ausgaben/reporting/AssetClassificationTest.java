package de.spahr.ausgaben.reporting;

import de.spahr.ausgaben.db.Account;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class AssetClassificationTest {
    private static Account a(String name,long id,int type){
        Account a=new Account(name);a.id=id;a.kmyType=type;return a;
    }
    private static Map<Long,Integer> classes(List<Account> accounts,AccountHierarchy h,Map<Long,Integer> explicit){
        return AssetClassification.forAccounts(accounts,h,id->explicit.getOrDefault(id,-1));
    }
    @Test public void nearestExplicitAncestorAndOwnOverrideWithoutNameInference(){
        List<Account> accounts=Arrays.asList(a("Root",1,9),a("Branch",2,9),a("Leaf",3,9),
            a("Future",4,9),a("Root:Unrelated",5,9),a("Bank",6,2),
            a("Depot",7,7),a("Native FD",8,6),a("Loan",9,5));
        AccountHierarchy h=new AccountHierarchy(Map.of("Root","R","Branch","B","Leaf","L",
            "Future","F","Root:Unrelated","U","Bank","K","Depot","D","Native FD","C","Loan","Q"),
            Map.of("B","R","L","B","F","B","K","R","D","R","C","R","Q","R"));
        Map<Long,Integer> explicit=new HashMap<>();
        explicit.put(1L,2);
        // Native types remain authoritative even with incompatible manual settings.
        explicit.put(6L,1);explicit.put(7L,2);explicit.put(8L,1);explicit.put(9L,2);
        assertEquals(Map.of(1L,2,2L,2,3L,2,4L,2,5L,3,6L,0,7L,1,8L,2,9L,3),
            classes(accounts,h,explicit));
        explicit.put(2L,1);explicit.put(3L,3);
        assertEquals(Map.of(1L,2,2L,1,3L,3,4L,1,5L,3,6L,0,7L,1,8L,2,9L,3),
            classes(accounts,h,explicit));
        explicit.remove(3L);explicit.remove(2L);
        assertEquals(Integer.valueOf(2),classes(accounts,h,explicit).get(3L));
        assertEquals(Integer.valueOf(2),classes(accounts,h,explicit).get(4L));
    }
    @Test public void absentIntermediateDoesNotBreakSourceIdInheritance(){
        List<Account> accounts=Arrays.asList(a("Parent",1,9),a("New child",2,9));
        AccountHierarchy h=new AccountHierarchy(Map.of("Parent","P","Missing middle","M","New child","C"),
            Map.of("M","P","C","M"));
        assertEquals(Map.of(1L,2,2L,2),classes(accounts,h,Map.of(1L,2)));
        assertEquals(Map.of(1L,2,2L,3),classes(accounts,AccountHierarchy.empty(),Map.of(1L,2)));
    }
    @Test public void cyclesAndAmbiguousSourceIdsNeverPropagateManualClass(){
        List<Account> accounts=Arrays.asList(a("Parent",1,9),a("Child",2,9),a("Alias",3,9));
        AccountHierarchy cycle=new AccountHierarchy(Map.of("Parent","P","Child","C","Alias","A"),
            Map.of("P","C","C","P"));
        assertEquals(Integer.valueOf(3),classes(accounts,cycle,Map.of(1L,2)).get(2L));
        AccountHierarchy ambiguous=new AccountHierarchy(Map.of("Parent","P","Child","C","Alias","P"),
            Map.of("C","P"));
        assertEquals(Integer.valueOf(3),classes(accounts,ambiguous,Map.of(1L,2)).get(2L));
    }
    @Test public void nativeFdAncestorAndReparentingAreDynamic(){
        List<Account> accounts=Arrays.asList(a("Certificate",1,6),a("Other parent",2,9),a("Child",3,9));
        Map<String,String> ids=Map.of("Certificate","P","Other parent","Q","Child","C");
        assertEquals(Integer.valueOf(2),classes(accounts,new AccountHierarchy(ids,Map.of("C","P")),Map.of()).get(3L));
        assertEquals(Integer.valueOf(3),classes(accounts,new AccountHierarchy(ids,Map.of("C","Q")),Map.of()).get(3L));
    }
}
