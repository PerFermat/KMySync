package de.spahr.ausgaben.reporting;
import de.spahr.ausgaben.db.Account;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class FixedDepositAccountLinkTest {
    private static Account account(long id,String name,int type){
        Account a=new Account(name);a.id=id;a.kmyType=type;return a;
    }
    @Test public void stableSourceIdSurvivesRenameButNotSourceChange(){
        Account a=account(1,"FD old",6);
        AccountHierarchy original=new AccountHierarchy(Collections.singletonMap(a.name,"A123"),Collections.emptyMap());
        FixedDepositAccountLink link=FixedDepositAccountLink.choose(a,original,"sourceA");
        Account renamed=account(8,"FD renamed",6);
        AccountHierarchy refreshed=new AccountHierarchy(Collections.singletonMap(renamed.name,"A123"),Collections.emptyMap());
        assertSame(renamed,link.resolve(Collections.singletonList(renamed),refreshed,"sourceA"));
        assertNull(link.resolve(Collections.singletonList(renamed),refreshed,"sourceB"));
        assertNull(link.resolve(Collections.singletonList(renamed),AccountHierarchy.empty(),"sourceA"));
        assertNull(link.resolve(Collections.emptyList(),refreshed,"sourceA"));
    }
    @Test public void legacyAndLocalReferencesNeverGuess(){
        Account a=account(1,"FD",6);
        AccountHierarchy empty=AccountHierarchy.empty();
        assertNull(new FixedDepositAccountLink("FD","","").resolve(Collections.singletonList(a),empty,"local"));
        FixedDepositAccountLink link=FixedDepositAccountLink.choose(a,empty,"local");
        assertSame(a,link.resolve(Collections.singletonList(a),empty,"local"));
        assertNull(link.resolve(Collections.singletonList(account(1,"Other",6)),empty,"local"));
        assertNull(link.resolve(Collections.singletonList(account(2,"FD",6)),empty,"local"));
        assertFalse(FixedDepositAccountLink.eligible(account(3,"Loan",5)));
        assertFalse(FixedDepositAccountLink.eligible(account(4,"Depot",7)));
    }
}
