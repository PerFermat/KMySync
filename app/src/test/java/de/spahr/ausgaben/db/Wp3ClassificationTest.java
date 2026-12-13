package de.spahr.ausgaben.db;

import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import de.spahr.ausgaben.export.KmyDocument;
import de.spahr.ausgaben.export.KmyImporter;
import de.spahr.ausgaben.settings.SettingsStore;
import de.spahr.ausgaben.ui.FinancialInsightsActivity;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import static org.junit.Assert.*;

/** Gate J: source IDs, real imported account types and amounts, actual reporting Activity
 * classification and profile preferences. New snapshot is not a transport/Room sync test.
 * Expected values are independent of the reporting implementation.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="en-rUS")
public class Wp3ClassificationTest {
    private FinancialInsightsData snapshot(boolean future)throws Exception{
        Context ctx=ApplicationProvider.getApplicationContext();
        String xml;
        try(InputStream in=getClass().getResourceAsStream("/kmy/qc/QCF-01A-balance.xml")){
            assertNotNull(in);xml=new String(in.readAllBytes(),StandardCharsets.UTF_8);
        }
        if(future){
            xml=xml.replace("<ACCOUNTS count=\"16\">","<ACCOUNTS count=\"17\">")
                .replace("<SUBACCOUNT id=\"A000004\"/></SUBACCOUNTS>","<SUBACCOUNT id=\"A000004\"/><SUBACCOUNT id=\"A000011\"/></SUBACCOUNTS>")
                .replace("</ACCOUNTS>","<ACCOUNT id=\"A000011\" name=\"Future deposit\" type=\"9\" parentaccount=\"A000002\" currency=\"INR\" openingdate=\"2027-03-11\"><SUBACCOUNTS/></ACCOUNT></ACCOUNTS>")
                .replace("<TRANSACTIONS count=\"6\">","<TRANSACTIONS count=\"7\">")
                .replace("</TRANSACTIONS>","<TRANSACTION id=\"T000000000000000007\" postdate=\"2027-03-11\" entrydate=\"2027-03-11\" commodity=\"INR\"><SPLITS><SPLIT id=\"S0001\" account=\"A000011\" value=\"100000/1\" shares=\"100000/1\" action=\"\"/><SPLIT id=\"S0002\" account=\"A000099\" value=\"-100000/1\" shares=\"-100000/1\" action=\"\"/></SPLITS></TRANSACTION></TRANSACTIONS>");
        }
        KmyDocument doc=new KmyDocument(xml.getBytes(StandardCharsets.UTF_8),ctx);
        KmyImporter imp=new KmyImporter(doc,ctx);
        List<Account> accounts=new ArrayList<>();
        List<Booking> bookings=new ArrayList<>();
        // Use stable synthetic local IDs across source snapshots, independent of display order.
        for(String name:imp.accountNames()){
            Account a=new Account(name);a.id=Long.parseLong(doc.accountId(name).substring(1));
            a.kmyType=doc.accountTypeOf(doc.accountId(name));a.currency="INR";
            accounts.add(a);bookings.addAll(imp.bookingsForAccount(name));
        }
        Account depot=new Account("Investment depot");depot.id=8;depot.kmyType=7;depot.currency="INR";
        accounts.add(depot);
        long id=1;for(Booking b:bookings)b.id=id++;
        KmyImporter.DepotData d=imp.importDepot(depot.name);
        List<SecurityDao.TxPoint> txs=new ArrayList<>();
        for(SecurityTx t:d.transactions){
            SecurityDao.TxPoint p=new SecurityDao.TxPoint();p.depot=t.depot;p.kmyId=t.securityKmyId;p.date=t.date;p.shares=t.shares;txs.add(p);
        }
        long now=Instant.parse(future?"2027-03-12T12:00:00Z":"2026-12-12T12:00:00Z").toEpochMilli();
        return FinancialInsightsData.compute(new FinancialInsightsData.Input("INR",accounts,null,bookings,
            Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),
            d.securities,txs,Collections.emptyList(),imp.reportHierarchy()),now,new long[]{now},now,now,1,0);
    }
    private static void data(FinancialInsightsActivity a,FinancialInsightsData snapshot)throws Exception{
        Field f=a.getClass().getDeclaredField("data");f.setAccessible(true);f.set(a,snapshot);
    }
    private static int cls(FinancialInsightsActivity a,String account)throws Exception{
        Method m=a.getClass().getDeclaredMethod("assetClass",String.class);m.setAccessible(true);
        return (Integer)m.invoke(a,account);
    }
    private static long[] allocation(FinancialInsightsActivity a,FinancialInsightsData data)throws Exception{
        long[] totals=new long[4];
        for(Map.Entry<String,Long> e:data.current.balanceRows().entrySet())
            if(e.getValue()>0)totals[cls(a,e.getKey())]+=e.getValue();
        return totals;
    }
    @Test public void parentClassificationConsolidatesOrdinaryAssetDescendants()throws Exception{
        FinancialInsightsData d=snapshot(false);
        assertEquals(160000000L,d.current.netWorth());
        assertEquals(Integer.valueOf(9),d.accountTypes.get("Deposit 123"));
        assertTrue(d.hierarchy.isDescendant("Deposit 123","Fixed Deposits"));
        ActivityController<FinancialInsightsActivity> c=Robolectric.buildActivity(FinancialInsightsActivity.class).create();
        try{
            FinancialInsightsActivity a=c.get();data(a,d);
            SettingsStore settings=new SettingsStore(a);
            settings.setReportAssetClass(d.accountIds.get("Fixed Deposits"),2);
            assertEquals(2,cls(a,"Fixed Deposits"));
            assertEquals("Ordinary asset must inherit FD classification",2,cls(a,"Deposit 123"));
            assertEquals(2,cls(a,"Deposit 456"));assertEquals(2,cls(a,"Deposit 789"));
            assertEquals(0,cls(a,"Bank"));assertEquals(1,cls(a,"Investment depot"));
            assertArrayEquals(new long[]{30000000L,40000000L,100000000L,0L},allocation(a,d));
        }finally{c.destroy();}
    }
    @Test public void newDescendantAutomaticallyInheritsExistingPreference()throws Exception{
        FinancialInsightsData before=snapshot(false),after=snapshot(true);
        assertEquals(160000000L,before.current.netWorth());
        assertEquals(170000000L,after.current.netWorth());
        assertFalse(before.accountIds.containsKey("Future deposit"));
        assertTrue(after.hierarchy.isDescendant("Future deposit","Fixed Deposits"));
        assertEquals(Long.valueOf(10000000L),after.current.balanceRows().get("Future deposit"));
        ActivityController<FinancialInsightsActivity> c=Robolectric.buildActivity(FinancialInsightsActivity.class).create();
        try{
            FinancialInsightsActivity a=c.get();data(a,before);
            SettingsStore settings=new SettingsStore(a);
            settings.setReportAssetClass(before.accountIds.get("Fixed Deposits"),2);
            data(a,after);
            assertEquals("Future FD has no manual classification",-1,settings.getReportAssetClass(after.accountIds.get("Future deposit"),-1));
            assertEquals("Future FD inherits existing parent preference",2,cls(a,"Future deposit"));
            assertArrayEquals(new long[]{30000000L,40000000L,110000000L,0L},allocation(a,after));
        }finally{c.destroy();}
    }

    private static boolean fdEligible(FinancialInsightsActivity a,String account)throws Exception{
        Method m=a.getClass().getDeclaredMethod("fdEligible",String.class);m.setAccessible(true);
        return (Boolean)m.invoke(a,account);
    }
    @Test public void inheritedFdEligibilityAppliesOnlyToLeafAccounts()throws Exception{
        FinancialInsightsData d=snapshot(true);
        ActivityController<FinancialInsightsActivity> c=Robolectric.buildActivity(FinancialInsightsActivity.class).create();
        try{
            FinancialInsightsActivity a=c.get();data(a,d);
            SettingsStore settings=new SettingsStore(a);
            settings.setReportAssetClass(d.accountIds.get("Fixed Deposits"),2);
            for(String name:Arrays.asList("Deposit 123","Deposit 456","Deposit 789","Future deposit"))
                assertTrue("FD action eligibility: "+name,fdEligible(a,name));
            for(String name:Arrays.asList("Fixed Deposits","HDFC Deposits","SBI Deposits","Bank","Loan","Investment depot"))
                assertFalse("Not an FD leaf: "+name,fdEligible(a,name));
        }finally{c.destroy();}
    }
}
