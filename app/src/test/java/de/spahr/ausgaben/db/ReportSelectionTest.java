package de.spahr.ausgaben.db;

import android.content.Context;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class ReportSelectionTest {
    @Test public void individualAccountsAvailableEvenWithoutGroups(){
        Context c=ApplicationProvider.getApplicationContext();
        AppDatabase db=Room.inMemoryDatabaseBuilder(c,AppDatabase.class).allowMainThreadQueries().build();
        try{
            AccountDao a=db.accountDao();AccountGroupDao g=db.accountGroupDao();
            a.insertIfAbsent(new Account("Bank"));
            Account depot=new Account("Investments");depot.kmyType=7;a.insertIfAbsent(depot);
            Account closed=new Account("Old deposit");closed.closed=true;a.insertIfAbsent(closed);
            List<ReportSelection> choices=ReportSelection.options(a,g);
            assertEquals(4,choices.size());
            assertNull(ReportSelection.resolve(a,0,0));
            long bank=a.getIdByName("Bank");
            assertEquals(Collections.singletonList("Bank"),ReportSelection.resolve(a,0,bank));
            long group=g.insert(new AccountGroup("Personal",false));
            g.addMember(new AccountGroupMember(group,bank));
            g.addMember(new AccountGroupMember(group,a.getIdByName("Old deposit")));
            assertEquals(5,ReportSelection.options(a,g).size());
            assertEquals(Arrays.asList("Bank","Old deposit"),ReportSelection.resolve(a,group,0));
            try{ReportSelection.resolve(a,0,99999);fail("Missing scope must never return All");}catch(IllegalArgumentException expected){}
        }finally{db.close();}
    }
}
