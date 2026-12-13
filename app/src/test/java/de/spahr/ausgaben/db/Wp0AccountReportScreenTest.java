package de.spahr.ausgaben.db;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import de.spahr.ausgaben.R;
import de.spahr.ausgaben.export.KmyDocument;
import de.spahr.ausgaben.export.KmyImporter;
import de.spahr.ausgaben.reporting.ReportFormat;
import de.spahr.ausgaben.ui.FinancialInsightsActivity;
import de.spahr.ausgaben.ui.ResponsiveReportTable;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.*;
import static org.junit.Assert.*;

/** Imported source -> actual report computation -> actual Activity view and click handlers.
 * Repository/Room lifecycle, sync and physical-device rendering are separate acceptance gates.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="en-rUS")
public class Wp0AccountReportScreenTest {
    private FinancialInsightsData snapshot() throws Exception {
        Context context=ApplicationProvider.getApplicationContext();
        KmyDocument doc;
        try(InputStream stream=getClass().getResourceAsStream("/kmy/qc/QCF-01A-balance.xml")){
            assertNotNull(stream);doc=new KmyDocument(stream.readAllBytes(),context);
        }
        KmyImporter importer=new KmyImporter(doc,context);
        List<String> names=new ArrayList<>(importer.accountNames());
        // Deliberately omit local intermediate accounts; retain source hierarchy.
        names.remove("HDFC Deposits");names.remove("SBI Deposits");
        List<Account> accounts=new ArrayList<>();List<Booking> bookings=new ArrayList<>();
        long id=1;
        for(String name:names){
            Account a=new Account(name);a.id=id++;a.currency="INR";
            a.kmyType=name.equals("Bank")?2:name.equals("Loan")?5:9;
            accounts.add(a);bookings.addAll(importer.bookingsForAccount(name));
        }
        Account depotAccount=new Account("Investment depot");
        depotAccount.id=id;depotAccount.currency="INR";depotAccount.kmyType=7;accounts.add(depotAccount);
        id=1;for(Booking b:bookings)b.id=id++;
        KmyImporter.DepotData depot=importer.importDepot("Investment depot");
        List<SecurityDao.TxPoint> txs=new ArrayList<>();
        for(SecurityTx t:depot.transactions){
            SecurityDao.TxPoint p=new SecurityDao.TxPoint();p.depot=t.depot;p.kmyId=t.securityKmyId;
            p.date=t.date;p.shares=t.shares;txs.add(p);
        }
        long now=Instant.parse("2026-12-12T12:00:00Z").toEpochMilli();
        FinancialInsightsData.Input input=new FinancialInsightsData.Input("INR",accounts,null,
            bookings,Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),
            Collections.emptyList(),depot.securities,txs,Collections.emptyList(),importer.reportHierarchy());
        FinancialInsightsData result=FinancialInsightsData.compute(input,now,new long[]{now},now,now,1,0);
        assertEquals(160000000L,result.current.netWorth());
        assertEquals(170000000L,result.current.assets());
        assertEquals(10000000L,result.current.liabilities());
        return result;
    }
    private static void set(Object o,String name,Object value)throws Exception{
        Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);f.set(o,value);
    }
    private static void render(FinancialInsightsActivity a)throws Exception{
        Method m=a.getClass().getDeclaredMethod("render");m.setAccessible(true);m.invoke(a);
    }
    private static ResponsiveReportTable findTable(View v){
        if(v instanceof ResponsiveReportTable)return (ResponsiveReportTable)v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){
                ResponsiveReportTable found=findTable(g.getChildAt(i));if(found!=null)return found;
            }
        }return null;
    }
    private static List<String> texts(View v){
        List<String> out=new ArrayList<>();
        if(v instanceof TextView)out.add(((TextView)v).getText().toString().trim());
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++)out.addAll(texts(g.getChildAt(i)));
        }return out;
    }
    private static ViewGroup table(FinancialInsightsActivity a,int width,boolean compact){
        ResponsiveReportTable t=findTable(a.findViewById(R.id.insights_container));assertNotNull(t);
        t.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        View child=t.getChildAt(compact?1:0);
        assertEquals(View.VISIBLE,child.getVisibility());
        assertEquals(View.GONE,t.getChildAt(compact?0:1).getVisibility());
        return (ViewGroup)child;
    }
    private static View row(ViewGroup table,String name,String amount){
        for(int i=0;i<table.getChildCount();i++){
            View child=table.getChildAt(i);List<String> t=texts(child);
            if(t.isEmpty())continue;
            String label=t.get(0).replaceFirst("^[▸▾]\\s*","").replaceFirst("\\s*›$","").trim();
            if(label.equals(name)){assertTrue("Expected "+amount+" on "+name+": "+t,t.contains(amount));return child;}
        }
        throw new AssertionError("Missing row: "+name+"; "+texts(table));
    }
    private void exercise(int width,boolean compact)throws Exception{
        FinancialInsightsData data=snapshot();
        ActivityController<FinancialInsightsActivity> controller=Robolectric.buildActivity(FinancialInsightsActivity.class).create();
        try{
            FinancialInsightsActivity a=controller.get();
            set(a,"page",4);set(a,"data",data);set(a,"unit",ReportFormat.Unit.ACTUAL);
            set(a,"style",ReportFormat.NumberStyle.INDIAN);
            set(a,"format",new ReportFormat(ReportFormat.Unit.ACTUAL,ReportFormat.NumberStyle.INDIAN));
            render(a);
            ViewGroup t=table(a,width,compact);
            String total=a.getString(R.string.insights_net_worth);
            row(t,total,"16,00,000.00");
            assertTrue(row(t,"Fixed Deposits","10,00,000.00").performClick());
            t=table(a,width,compact);
            row(t,"Fixed Deposits","10,00,000.00");
            assertTrue(row(t,"HDFC Deposits","7,50,000.00").performClick());
            t=table(a,width,compact);
            row(t,"Fixed Deposits","10,00,000.00");row(t,"HDFC Deposits","7,50,000.00");
            row(t,"Deposit 123","2,50,000.00");row(t,"Deposit 456","5,00,000.00");
            assertTrue(row(t,"SBI Deposits","2,50,000.00").performClick());
            t=table(a,width,compact);
            row(t,"Deposit 789","2,50,000.00");row(t,total,"16,00,000.00");
            assertTrue(row(t,"Fixed Deposits","10,00,000.00").performClick());
            t=table(a,width,compact);
            row(t,"Fixed Deposits","10,00,000.00");row(t,total,"16,00,000.00");
            assertFalse(texts(t).stream().anyMatch(s->s.contains("Deposit 123")));
            assertEquals(160000000L,data.current.netWorth());
        }finally{controller.destroy();}
    }
    @Test public void expandedAndCollapsedWideReport()throws Exception{exercise(1600,false);}
    @Test public void expandedAndCollapsedCompactReport()throws Exception{exercise(120,true);}
}
