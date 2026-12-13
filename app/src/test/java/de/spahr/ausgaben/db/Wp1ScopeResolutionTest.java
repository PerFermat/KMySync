package de.spahr.ausgaben.db;

import android.content.Context;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import de.spahr.ausgaben.reporting.AccountHierarchy;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.util.*;
import static org.junit.Assert.*;

/** Actual Room membership and source-ID relationships; no mocked resolver or expected implementation. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class Wp1ScopeResolutionTest {
    private static Account a(String name,long id,int type){
        Account a=new Account(name);a.id=id;a.kmyType=type;a.currency="INR";return a;
    }
    private static Set<String> names(List<ReportSelection> options){
        Set<String> names=new HashSet<>();
        for(ReportSelection option:options)names.add(option.name);
        return names;
    }
    @Test public void sameEligibilityGovernsMixedGroupParentAndSingleAccount(){
        Context ctx=ApplicationProvider.getApplicationContext();
        AppDatabase db=Room.inMemoryDatabaseBuilder(ctx,AppDatabase.class).allowMainThreadQueries().build();
        try{
            AccountDao accounts=db.accountDao();AccountGroupDao groups=db.accountGroupDao();
            for(Account a:Arrays.asList(a("Parent",1,9),a("Depot",2,7),a("Bank child",3,2),
                a("Deposit",4,6),a("Loan",5,5),a("Designated investment",6,9),a("Other",7,9)))accounts.insertRaw(a);
            AccountGroup mixed=new AccountGroup("Mixed",false);mixed.id=11;groups.insert(mixed);
            AccountGroup bank=new AccountGroup("Bank only",false);bank.id=12;groups.insert(bank);
            for(long id:new long[]{2,3,4,5,6})groups.addMember(new AccountGroupMember(11,id));
            groups.addMember(new AccountGroupMember(12,3));
            AccountHierarchy h=new AccountHierarchy(Map.of("Parent","P","Depot","D","Bank child","B",
                "Deposit","F","Loan","L","Designated investment","I","Other","O"),
                Map.of("D","P","B","P","P","root","F","root","L","root","I","root","O","root"));
            Map<Long,Integer> classes=Map.of(3L,1,4L,1,5L,1,6L,1);
            assertEquals(Set.of("","Mixed","Parent","Depot","Designated investment"),
                names(ReportSelection.options(accounts,groups,h,true,classes)));
            assertEquals(Set.of("Depot","Designated investment"),
                new HashSet<>(ReportSelection.resolveInvestment(accounts,11,0,h,classes)));
            assertEquals(List.of("Depot"),ReportSelection.resolveInvestment(accounts,0,1,h,classes));
            assertEquals(List.of("Depot"),ReportSelection.resolveInvestment(accounts,0,2,h,classes));
            assertTrue(ReportSelection.resolveInvestment(accounts,12,0,h,classes).isEmpty());
            assertTrue(ReportSelection.resolveInvestment(accounts,0,3,h,classes).isEmpty());
            assertNull(ReportSelection.resolveInvestment(accounts,0,0,h,classes));
            assertEquals(Set.of("Parent","Depot","Bank child"),new HashSet<>(ReportSelection.resolve(accounts,0,1,h)));
            assertEquals(Set.of("","Mixed","Bank only","Parent","Depot","Bank child","Deposit","Loan",
                "Designated investment","Other"),names(ReportSelection.options(accounts,groups,h)));
        }finally{db.close();}
    }
}
