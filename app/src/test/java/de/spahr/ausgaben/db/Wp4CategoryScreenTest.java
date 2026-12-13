package de.spahr.ausgaben.db;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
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
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import static org.junit.Assert.*;

/** Gate K: actual source parsing, calculation, and Income/Expense report table.
 * New source snapshot models later import, not transport or actual repeated sync.
 * All expected amounts are independent of report implementation.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="en-rUS")
public class Wp4CategoryScreenTest {
    private static long date(String iso){return Instant.parse(iso).toEpochMilli();}
    private FinancialInsightsData snapshot(boolean future)throws Exception{
        Context ctx=ApplicationProvider.getApplicationContext();
        String xml;
        try(InputStream stream=getClass().getResourceAsStream("/kmy/qc/QCF-01B-categories.xml")){
            assertNotNull(stream);xml=new String(stream.readAllBytes(),StandardCharsets.UTF_8);
        }
        if(future){
            xml=xml.replace("<ACCOUNTS count=\"15\">","<ACCOUNTS count=\"17\">")
                .replace("<SUBACCOUNT id=\"A000026\"/></SUBACCOUNTS>","<SUBACCOUNT id=\"A000026\"/><SUBACCOUNT id=\"A000028\"/></SUBACCOUNTS>")
                .replace("id=\"A000025\" name=\"Food\" type=\"13\" parentaccount=\"A000024\" currency=\"INR\" openingdate=\"2025-12-11\" institution=\"\" number=\"\" description=\"\" lastmodified=\"2026-12-11\" lastreconciled=\"\"><SUBACCOUNTS></SUBACCOUNTS>","id=\"A000025\" name=\"Food\" type=\"13\" parentaccount=\"A000024\" currency=\"INR\" openingdate=\"2025-12-11\" institution=\"\" number=\"\" description=\"\" lastmodified=\"2026-12-11\" lastreconciled=\"\"><SUBACCOUNTS><SUBACCOUNT id=\"A000029\"/></SUBACCOUNTS>")
                .replace("</ACCOUNTS>","<ACCOUNT id=\"A000028\" name=\"Personal care\" type=\"13\" parentaccount=\"A000024\" currency=\"INR\" openingdate=\"2027-03-11\"><SUBACCOUNTS/></ACCOUNT><ACCOUNT id=\"A000029\" name=\"Fruit\" type=\"13\" parentaccount=\"A000025\" currency=\"INR\" openingdate=\"2027-03-11\"><SUBACCOUNTS/></ACCOUNT></ACCOUNTS>")
                .replace("<TRANSACTIONS count=\"7\">","<TRANSACTIONS count=\"9\">")
                .replace("</TRANSACTIONS>",transaction("8","A000028",2000)+transaction("9","A000029",1000)+"</TRANSACTIONS>");
        }
        KmyDocument doc=new KmyDocument(xml.getBytes(StandardCharsets.UTF_8),ctx);
        KmyImporter imp=new KmyImporter(doc,ctx);
        List<Account> accounts=new ArrayList<>();List<Booking> bookings=new ArrayList<>();
        long id=1;
        for(String name:imp.accountNames()){
            Account a=new Account(name);a.id=id++;a.kmyType=doc.accountTypeOf(doc.accountId(name));a.currency="INR";
            accounts.add(a);bookings.addAll(imp.bookingsForAccount(name));
        }
        id=1;for(Booking b:bookings)b.id=id++;
        long from=date("2026-12-01T00:00:00Z"),now=date(future?"2027-03-12T12:00:00Z":"2026-12-12T12:00:00Z");
        FinancialInsightsData d=FinancialInsightsData.compute(new FinancialInsightsData.Input("INR",accounts,null,bookings,
            Collections.emptyList(),Collections.emptyList(),imp.categoryTypes(),Collections.emptyList(),
            Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),imp.reportHierarchy()),
            now,new long[]{now},from,now,1,0);
        assertTrue(d.current.flowsComplete());
        assertEquals(10500000L,d.current.income());
        assertEquals(future?2500000L:2200000L,d.current.expenses());
        assertEquals(future?8000000L:8300000L,d.current.surplus());
        if(future){
            assertEquals("Household:Personal care",doc.categoryPath("A000028"));
            assertEquals("Household:Food:Fruit",doc.categoryPath("A000029"));
            assertTrue(d.current.flowRows().stream().anyMatch(r->!r.income&&r.category.equals("Household:Food:Fruit")&&r.cents==100000L));
        }
        return d;
    }
    private static String transaction(String suffix,String cat,int amount){
        return "<TRANSACTION id=\"T00000000000000000"+suffix+"\" postdate=\"2027-03-11\" entrydate=\"2027-03-11\" commodity=\"INR\"><SPLITS>"+
            "<SPLIT id=\"S0001\" account=\"A000007\" value=\"-"+amount+"/1\" shares=\"-"+amount+"/1\" action=\"\"/>"+
            "<SPLIT id=\"S0002\" account=\""+cat+"\" value=\""+amount+"/1\" shares=\""+amount+"/1\" action=\"\"/></SPLITS></TRANSACTION>";
    }
    private static void set(Object o,String name,Object value)throws Exception{
        Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);f.set(o,value);
    }
    private static void render(FinancialInsightsActivity a)throws Exception{
        Method m=a.getClass().getDeclaredMethod("render");m.setAccessible(true);m.invoke(a);
    }
    private static void tables(View v,List<ResponsiveReportTable> out){
        if(v instanceof ResponsiveReportTable){out.add((ResponsiveReportTable)v);return;}
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)tables(g.getChildAt(i),out);}
    }
    private static List<String> texts(View v){
        List<String> out=new ArrayList<>();
        if(v instanceof TextView)out.add(((TextView)v).getText().toString().trim());
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)out.addAll(texts(g.getChildAt(i)));}
        return out;
    }
    private static ViewGroup table(FinancialInsightsActivity a,boolean compact){
        List<ResponsiveReportTable> all=new ArrayList<>();tables(a.findViewById(R.id.insights_container),all);
        assertTrue("Comparison and category tables must be present",all.size()>=2);
        // Locate the category breakdown by its heading, not the old screen position.
        List<ResponsiveReportTable> matching=new ArrayList<>();
        for(ResponsiveReportTable candidate:all){
            if(candidate.getParent() instanceof View &&
                texts((View)candidate.getParent()).contains(a.getString(R.string.report_flow_category_breakdown)))
                matching.add(candidate);
        }
        assertEquals("Exactly one category breakdown table expected",1,matching.size());
        ResponsiveReportTable t=matching.get(0);
        t.measure(View.MeasureSpec.makeMeasureSpec(compact?120:1600,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        View child=t.getChildAt(compact?1:0);assertEquals(View.VISIBLE,child.getVisibility());
        return (ViewGroup)child;
    }
    private static View row(ViewGroup table,String name,String amount){
        for(int i=0;i<table.getChildCount();i++){
            View child=table.getChildAt(i);List<String> t=texts(child);if(t.isEmpty())continue;
            String label=t.get(0).replaceFirst("^[▸▾]\\s*","").replaceFirst("\\s*›$","").trim();
            if(label.equals(name)){assertTrue("Expected "+amount+" on "+name+": "+t,t.contains(amount));return child;}
        }
        throw new AssertionError("Missing category row: "+name+"; "+texts(table));
    }
    private static void setup(FinancialInsightsActivity a,FinancialInsightsData d,boolean income)throws Exception{
        set(a,"page",2);set(a,"data",d);set(a,"showIncome",income);
        set(a,"flowFrom",date("2026-12-01T00:00:00Z"));set(a,"flowTo",d.dates[0]);
        set(a,"unit",ReportFormat.Unit.ACTUAL);set(a,"style",ReportFormat.NumberStyle.INDIAN);
        set(a,"format",new ReportFormat(ReportFormat.Unit.ACTUAL,ReportFormat.NumberStyle.INDIAN));
        render(a);
    }
    @Test public void expenseParentSubtotalAndRefundRemainCorrectOnExpansion()throws Exception{
        FinancialInsightsData d=snapshot(false);
        ActivityController<FinancialInsightsActivity> c=Robolectric.buildActivity(FinancialInsightsActivity.class).create();
        try{
            FinancialInsightsActivity a=c.get();setup(a,d,false);
            ViewGroup t=table(a,false);
            String total=a.getString(R.string.budget_expense_header);
            row(t,total,"22,000.00");row(t,"Travel","4,000.00");
            assertTrue(row(t,"Household","18,000.00").performClick());
            t=table(a,false);row(t,"Household","18,000.00");row(t,"Food","10,000.00");row(t,"Utilities","8,000.00");
            row(t,total,"22,000.00");
            assertTrue(row(t,"Household","18,000.00").performClick());
            t=table(a,false);row(t,"Household","18,000.00");row(t,total,"22,000.00");
            assertFalse(texts(t).contains("Food"));
        }finally{c.destroy();}
    }
    @Test public void incomeParentsRemainSeparateFromExpenseTree()throws Exception{
        FinancialInsightsData d=snapshot(false);
        ActivityController<FinancialInsightsActivity> c=Robolectric.buildActivity(FinancialInsightsActivity.class).create();
        try{
            FinancialInsightsActivity a=c.get();setup(a,d,true);
            ViewGroup t=table(a,false);
            String total=a.getString(R.string.budget_income_header);
            row(t,total,"1,05,000.00");row(t,"Salary","1,00,000.00");
            assertTrue(row(t,"Other","5,000.00").performClick());
            t=table(a,false);row(t,"Other","5,000.00");row(t,"Interest","5,000.00");
            row(t,total,"1,05,000.00");assertFalse(texts(t).contains("Household"));
        }finally{c.destroy();}
    }
    @Test public void futureCategoriesAndGrandchildrenAppearWithoutManualMapping()throws Exception{
        FinancialInsightsData before=snapshot(false),after=snapshot(true);
        ActivityController<FinancialInsightsActivity> c=Robolectric.buildActivity(FinancialInsightsActivity.class).create();
        try{
            FinancialInsightsActivity a=c.get();setup(a,before,false);
            // Replace the report snapshot on the same screen; no manual category configuration.
            setup(a,after,false);ViewGroup t=table(a,true);
            String total=a.getString(R.string.budget_expense_header);
            row(t,total,"25,000.00");
            assertTrue(row(t,"Household","21,000.00").performClick());
            t=table(a,true);row(t,"Household","21,000.00");row(t,"Personal care","2,000.00");
            assertTrue(row(t,"Food","11,000.00").performClick());
            t=table(a,true);row(t,"Household","21,000.00");row(t,"Food","11,000.00");row(t,"Fruit","1,000.00");
            row(t,total,"25,000.00");
        }finally{c.destroy();}
    }
}
