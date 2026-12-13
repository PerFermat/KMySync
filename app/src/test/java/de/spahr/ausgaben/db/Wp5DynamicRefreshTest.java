package de.spahr.ausgaben.db;

import android.content.Context;
import android.os.Looper;
import androidx.test.core.app.ApplicationProvider;
import de.spahr.ausgaben.export.KmyAccountImport;
import de.spahr.ausgaben.reporting.AccountHierarchy;
import de.spahr.ausgaben.reporting.CategoryReport;
import de.spahr.ausgaben.settings.SettingsStore;
import de.spahr.ausgaben.util.ProgressListener;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

/** Gate M: actual post-download refresh entry point, Repository, Room and report calculations.
 * No network, source writes or user data. A pre-existing excluded descendant and a new
 * unrelated root must not be silently imported. Two consecutive refreshes must be idempotent.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
@LooperMode(LooperMode.Mode.PAUSED)
public class Wp5DynamicRefreshTest {
    private final Context ctx=ApplicationProvider.getApplicationContext();
    private static final long BEFORE=Instant.parse("2026-12-12T12:00:00Z").toEpochMilli();
    private static final long AFTER=Instant.parse("2027-03-12T12:00:00Z").toEpochMilli();
    private static final long FROM=Instant.parse("2026-12-01T00:00:00Z").toEpochMilli();
    private static final Set<String> INITIAL=Set.of("Bank","Second bank");
    private static final String CHILD="New bank child",OLD="Excluded old child",ROOT="Unrelated new root";
    private static final String CAT="Household:New expense";
    private byte[] source(boolean future)throws Exception{
        String xml;
        try(InputStream in=getClass().getResourceAsStream("/kmy/qc/QCF-01B-categories.xml")){
            assertNotNull(in);xml=new String(in.readAllBytes(),StandardCharsets.UTF_8);
        }
        xml=xml.replace("<ACCOUNTS count=\"15\">",future?"<ACCOUNTS count=\"19\">":"<ACCOUNTS count=\"16\">");
        xml=xml.replace("</ACCOUNTS>",account("A000030",OLD,2,"A000007","2025-12-11")
            +(future?account("A000031",CHILD,2,"A000007","2027-03-11")
                    +account("A000032",ROOT,2,"AStd::Asset","2027-03-11")
                    +account("A000033","New expense",13,"A000024","2027-03-11"):"")+"</ACCOUNTS>");
        // Explicit parentaccount references are authoritative. Also keep source SUBACCOUNTS consistent.
        String bankEnd="id=\"A000007\" name=\"Bank\" type=\"2\" parentaccount=\"AStd::Asset\" currency=\"INR\" openingdate=\"2025-12-11\" institution=\"\" number=\"\" description=\"\" lastmodified=\"2026-12-11\" lastreconciled=\"\"><SUBACCOUNTS></SUBACCOUNTS>";
        assertTrue(xml.contains(bankEnd));
        xml=xml.replace(bankEnd,bankEnd.replace("<SUBACCOUNTS></SUBACCOUNTS>","<SUBACCOUNTS><SUBACCOUNT id=\"A000030\"/>"+(future?"<SUBACCOUNT id=\"A000031\"/>":"")+"</SUBACCOUNTS>"));
        if(future){
            xml=xml.replace("<SUBACCOUNT id=\"A000011\"/></SUBACCOUNTS>","<SUBACCOUNT id=\"A000011\"/><SUBACCOUNT id=\"A000032\"/></SUBACCOUNTS>")
                .replace("<SUBACCOUNT id=\"A000026\"/></SUBACCOUNTS>","<SUBACCOUNT id=\"A000026\"/><SUBACCOUNT id=\"A000033\"/></SUBACCOUNTS>")
                .replace("<TRANSACTIONS count=\"7\">","<TRANSACTIONS count=\"9\">")
                .replace("</TRANSACTIONS>",tx("8","A000031",100000,"A000099")+tx("9","A000007",-3000,"A000033")+"</TRANSACTIONS>");
        }
        return xml.getBytes(StandardCharsets.UTF_8);
    }
    private static String account(String id,String name,int type,String parent,String date){
        return "<ACCOUNT id=\""+id+"\" name=\""+name+"\" type=\""+type+"\" parentaccount=\""+parent+"\" currency=\"INR\" openingdate=\""+date+"\"><SUBACCOUNTS/></ACCOUNT>";
    }
    private static String tx(String suffix,String account,long amount,String contra){
        return "<TRANSACTION id=\"T00000000000000000"+suffix+"\" postdate=\"2027-03-11\" entrydate=\"2027-03-11\" commodity=\"INR\"><SPLITS>"+
            "<SPLIT id=\"S0001\" account=\""+account+"\" value=\""+amount+"/1\" shares=\""+amount+"/1\" action=\"\"/>"+
            "<SPLIT id=\"S0002\" account=\""+contra+"\" value=\""+(-amount)+"/1\" shares=\""+(-amount)+"/1\" action=\"\"/></SPLITS></TRANSACTION>";
    }
    private static <T> T await(AtomicReference<T> result,AtomicReference<Throwable> error)throws Exception{
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(30);
        while(System.nanoTime()<deadline){
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            if(error.get()!=null)throw new AssertionError("Repository/refresh failed",error.get());
            if(result.get()!=null)return result.get();
            Thread.sleep(20);
        }
        throw new AssertionError("Repository/refresh completion timeout");
    }
    private void refresh(Repository repo,byte[] raw,List<String> known)throws Exception{
        AtomicReference<Boolean> done=new AtomicReference<>();
        AtomicReference<Throwable> error=new AtomicReference<>();
        KmyAccountImport.startWithBytes(ctx,repo,raw,known,Collections.emptyList(),false,new KmyAccountImport.Ui(){
            public ProgressListener phase(String label,int from,int to){return (a,b)->{};}
            public void noMatchingAccount(){error.set(new AssertionError("No matching accounts"));}
            public void failed(Exception e){error.set(e);}
            public void finished(){done.set(true);}
        });
        await(done,error);
    }
    private List<String> known(Repository repo)throws Exception{
        AtomicReference<List<String>> result=new AtomicReference<>();
        repo.getAllAccountNames(result::set);
        return await(result,new AtomicReference<>());
    }
    private FinancialInsightsData report(Repository repo,long at)throws Exception{
        AtomicReference<FinancialInsightsData> result=new AtomicReference<>();
        AtomicReference<Throwable> error=new AtomicReference<>();
        repo.loadFinancialInsights(0,0,at,new long[]{at},FROM,at,1,0,result::set,error::set);
        return await(result,error);
    }
    private Repository initial()throws Exception{
        SettingsStore settings=new SettingsStore(ctx);
        settings.setExportMode(SettingsStore.MODE_KMY_CSV);
        settings.setCurrency("INR");
        settings.setBaseCurrency("INR");
        Repository repo=new Repository(ctx);
        assertTrue("Disposable test database must start empty",known(repo).isEmpty());
        refresh(repo,source(false),new ArrayList<>(INITIAL));
        assertEquals(INITIAL,new HashSet<>(known(repo)));
        FinancialInsightsData baseline=report(repo,BEFORE);
        assertEquals(8300000L,baseline.current.netWorth());
        assertEquals(2200000L,baseline.current.expenses());
        assertTrue(baseline.hierarchy.isDescendant(OLD,"Bank"));
        assertFalse(baseline.accountIds.containsKey(OLD));
        return repo;
    }
    @Test public void newCategoryRefreshesAndHistoricalPeriodIsInvariant()throws Exception{
        Repository repo=initial();
        byte[] after=source(true);
        refresh(repo,after,known(repo));
        FinancialInsightsData later=report(repo,AFTER);
        assertEquals(10500000L,later.current.income());
        assertEquals(2500000L,later.current.expenses());
        assertEquals(8000000L,later.current.surplus());
        assertTrue(later.hierarchy.expenseCategoryIds.containsKey(CAT));
        CategoryReport category=new CategoryReport(later.hierarchy,later.current,false,"Household");
        assertEquals(2100000L,category.total());
        assertTrue(category.choices().contains(CAT));
        assertEquals(2200000L,report(repo,BEFORE).current.expenses());
        assertEquals(8300000L,report(repo,BEFORE).current.netWorth());
        refresh(repo,after,known(repo));
        assertEquals(2500000L,report(repo,AFTER).current.expenses());
        // Reopen the actual Room file and metadata; no reimport or manual mapping.
        AppDatabase.closeInstance();
        Repository reopened=new Repository(ctx);
        assertEquals(2500000L,report(reopened,AFTER).current.expenses());
        assertTrue(new SettingsStore(ctx).getReportHierarchy().expenseCategoryIds.containsKey(CAT));
    }
    @Test public void newChildAutomaticallyImportsWithoutExpandingExcludedScope()throws Exception{
        Repository repo=initial();
        byte[] after=source(true);
        refresh(repo,after,known(repo));
        FinancialInsightsData later=report(repo,AFTER);
        assertFalse("Old intentionally excluded account",later.accountIds.containsKey(OLD));
        assertFalse("Unrelated new root must not be imported",later.accountIds.containsKey(ROOT));
        assertTrue(later.hierarchy.isDescendant(CHILD,"Bank"));
        assertTrue("New descendant must be automatically imported",later.accountIds.containsKey(CHILD));
        assertEquals(Integer.valueOf(2),later.accountTypes.get(CHILD));
        assertEquals(Long.valueOf(10000000L),later.current.balanceRows().get(CHILD));
        assertEquals(18000000L,later.current.netWorth());
        long childId=later.accountIds.get(CHILD);
        refresh(repo,after,known(repo));
        FinancialInsightsData repeated=report(repo,AFTER);
        assertEquals(Long.valueOf(childId),repeated.accountIds.get(CHILD));
        assertEquals(18000000L,repeated.current.netWorth());
        assertEquals(8300000L,report(repo,BEFORE).current.netWorth());
        AppDatabase.closeInstance();
        FinancialInsightsData reopened=report(new Repository(ctx),AFTER);
        assertEquals(Long.valueOf(childId),reopened.accountIds.get(CHILD));
        assertEquals(18000000L,reopened.current.netWorth());
    }

    /** Combined acceptance: one database, one changed source, actual refresh and report rendering. */
    @Test public void integratedRefreshBalancesCategoriesAndScreen()throws Exception{
        Repository repo=initial();
        refresh(repo,source(true),known(repo));
        FinancialInsightsData d=report(repo,AFTER);
        assertEquals(18000000L,d.current.netWorth());
        assertEquals(10500000L,d.current.income());
        assertEquals(2500000L,d.current.expenses());
        assertEquals(8000000L,d.current.surplus());
        assertEquals(Long.valueOf(10000000L),d.current.balanceRows().get(CHILD));
        assertFalse(d.accountIds.containsKey(OLD));
        assertFalse(d.accountIds.containsKey(ROOT));
        assertEquals(2100000L,new CategoryReport(d.hierarchy,d.current,false,"Household").total());
        org.robolectric.android.controller.ActivityController<de.spahr.ausgaben.ui.FinancialInsightsActivity> controller=
            org.robolectric.Robolectric.buildActivity(de.spahr.ausgaben.ui.FinancialInsightsActivity.class).create();
        try{
            de.spahr.ausgaben.ui.FinancialInsightsActivity a=controller.get();
            setField(a,"data",d);
            setField(a,"unit",de.spahr.ausgaben.reporting.ReportFormat.Unit.ACTUAL);
            setField(a,"style",de.spahr.ausgaben.reporting.ReportFormat.NumberStyle.INDIAN);
            setField(a,"format",new de.spahr.ausgaben.reporting.ReportFormat(
                de.spahr.ausgaben.reporting.ReportFormat.Unit.ACTUAL,de.spahr.ausgaben.reporting.ReportFormat.NumberStyle.INDIAN));
            setField(a,"page",4);
            renderScreen(a);
            android.view.View root=a.findViewById(de.spahr.ausgaben.R.id.insights_container);
            assertTrue("Net worth screen must reconcile to refreshed database",screenTexts(root).contains("1,80,000.00"));
            setField(a,"page",2);
            setField(a,"showIncome",false);
            setField(a,"flowFrom",FROM);
            setField(a,"flowTo",AFTER);
            renderScreen(a);
            assertTrue("Updated expense category must be selectable from refreshed hierarchy",d.hierarchy.expenseCategoryIds.containsKey(CAT));
            assertTrue("Income/expense screen must show refreshed expense amount",screenTexts(root).stream().anyMatch(s->s.contains("25,000.00")));
            assertEquals(18000000L,d.current.netWorth());
        }finally{controller.destroy();}
        refresh(repo,source(true),known(repo));
        assertEquals(18000000L,report(repo,AFTER).current.netWorth());
        assertEquals(8300000L,report(repo,BEFORE).current.netWorth());
    }
    private static void setField(Object o,String name,Object value)throws Exception{
        java.lang.reflect.Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);f.set(o,value);
    }
    private static void renderScreen(Object o)throws Exception{
        java.lang.reflect.Method m=o.getClass().getDeclaredMethod("render");m.setAccessible(true);m.invoke(o);
    }
    private static List<String> screenTexts(android.view.View v){
        List<String> out=new ArrayList<>();
        if(v instanceof android.widget.TextView)out.add(((android.widget.TextView)v).getText().toString().trim());
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup g=(android.view.ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++)out.addAll(screenTexts(g.getChildAt(i)));
        }
        return out;
    }

    @Test public void integratedInvestmentRefreshAndReturnScreens()throws Exception{
        SettingsStore settings=new SettingsStore(ctx);
        settings.setExportMode(SettingsStore.MODE_KMY_CSV);
        settings.setCurrency("INR");settings.setBaseCurrency("INR");
        Repository repo=new Repository(ctx);
        byte[] raw;
        try(InputStream in=getClass().getResourceAsStream("/kmy/qc/QCF-01C-investment.xml")){
            assertNotNull(in);raw=in.readAllBytes();
        }
        long asOf=java.time.LocalDate.of(2026,12,11).atTime(12,0)
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        for(int pass=0;pass<2;pass++){
            AtomicReference<Boolean> done=new AtomicReference<>();
            AtomicReference<Throwable> error=new AtomicReference<>();
            KmyAccountImport.startWithBytes(ctx,repo,raw,Collections.singletonList("Bank"),
                Collections.singletonList("Investment depot"),false,new KmyAccountImport.Ui(){
                public ProgressListener phase(String label,int from,int to){return (a,b)->{};}
                public void noMatchingAccount(){error.set(new AssertionError("No matching account"));}
                public void failed(Exception e){error.set(e);}
                public void finished(){done.set(true);}
            });
            await(done,error);
            AtomicReference<InvestmentInsightsData> result=new AtomicReference<>();
            repo.loadInvestmentInsights(0,0,asOf,result::set,error::set);
            InvestmentInsightsData d=await(result,error);
            assertEquals(1,d.securities.size());
            assertEquals(10000000L,d.portfolio.invested);
            assertEquals(12000000L,d.portfolio.value);
            assertEquals(12000000L,d.holdings.total);
            assertEquals(2000000L,d.portfolio.gain());
            assertTrue(d.portfolio.complete());
            assertEquals(.20,d.portfolio.xirr.rate,.0001);
            assertEquals(Set.of("Investment depot"),d.holdings.accounts);
            if(pass==0){
                org.robolectric.android.controller.ActivityController<de.spahr.ausgaben.ui.FinancialInsightsActivity> controller=
                    org.robolectric.Robolectric.buildActivity(de.spahr.ausgaben.ui.FinancialInsightsActivity.class).create();
                try{
                    de.spahr.ausgaben.ui.FinancialInsightsActivity a=controller.get();
                    setField(a,"page",3);setField(a,"investments",d);
                    setField(a,"unit",de.spahr.ausgaben.reporting.ReportFormat.Unit.ACTUAL);
                    setField(a,"style",de.spahr.ausgaben.reporting.ReportFormat.NumberStyle.INDIAN);
                    setField(a,"format",new de.spahr.ausgaben.reporting.ReportFormat(
                        de.spahr.ausgaben.reporting.ReportFormat.Unit.ACTUAL,de.spahr.ausgaben.reporting.ReportFormat.NumberStyle.INDIAN));
                    for(int tab=0;tab<3;tab++){
                        setField(a,"investmentTab",tab);renderScreen(a);
                        List<String> labels=screenTexts(a.findViewById(de.spahr.ausgaben.R.id.insights_container));
                        assertTrue("Valuation missing on tab "+tab+": "+labels,
                            labels.stream().anyMatch(s->s.contains("1,20,000.00")));
                        if(tab!=1)assertTrue("XIRR missing on tab "+tab+": "+labels,
                            labels.stream().anyMatch(s->s.contains("20.00%")||s.contains("20.0%")));
                    }
                }finally{controller.destroy();}
            }
        }
    }

    // Gate N: independent accounting oracle, synthetic amounts; no user financial data.
    private byte[] integritySource(String transactions,int count)throws Exception{
        String xml;
        try(InputStream in=getClass().getResourceAsStream("/kmy/qc/QCF-01C-investment.xml")){
            assertNotNull(in);xml=new String(in.readAllBytes(),StandardCharsets.UTF_8);
        }
        xml=xml.replace("<ACCOUNTS count=\"9\">","<ACCOUNTS count=\"16\">")
            .replace("</ACCOUNTS>",account("A000040","FD parent",9,"AStd::Asset","2025-12-11")
                +account("A000041","Old FD",9,"A000040","2025-12-11")
                +account("A000042","New FD",9,"A000040","2025-12-11")
                +account("A000043","Loan",5,"AStd::Liability","2025-12-11")
                +account("A000044","TDS receivable",9,"AStd::Asset","2025-12-11")
                +account("A000045","FD interest",12,"AStd::Income","2025-12-11")
                +account("A000046","Loan interest",13,"AStd::Expense","2025-12-11")+"</ACCOUNTS>")
            .replaceAll("(?s)<TRANSACTIONS count=\"3\">.*?</TRANSACTIONS>",
                java.util.regex.Matcher.quoteReplacement("<TRANSACTIONS count=\""+count+"\">"+transactions+"</TRANSACTIONS>"));
        return xml.getBytes(StandardCharsets.UTF_8);
    }
    private static String ledgerTx(int number,String... pairs){
        StringBuilder x=new StringBuilder("<TRANSACTION id=\"QC"+number+"\" postdate=\"2026-12-11\" entrydate=\"2026-12-11\" commodity=\"INR\"><SPLITS>");
        long check=0;
        for(int i=0;i<pairs.length;i+=2){
            check+=Long.parseLong(pairs[i+1]);
            x.append("<SPLIT id=\"S"+i+"\" account=\""+pairs[i]+"\" value=\""+pairs[i+1]+"/1\" shares=\""+pairs[i+1]+"/1\" action=\"\"/>");
        }
        assertEquals("Fixture must balance",0L,check);
        return x.append("</SPLITS></TRANSACTION>").toString();
    }
    private Repository integrityRepo(){
        SettingsStore s=new SettingsStore(ctx);s.setExportMode(SettingsStore.MODE_KMY_CSV);
        s.setCurrency("INR");s.setBaseCurrency("INR");return new Repository(ctx);
    }
    private static long balance(FinancialInsightsData d,String account){
        return d.current.balanceRows().getOrDefault(account,0L);
    }
    @Test public void gateN_assetSelfTransferHasZeroNetEffect()throws Exception{
        Repository repo=integrityRepo();
        byte[] raw=integritySource(ledgerTx(1,"A000040","1000","A000040","-1000"),1);
        refresh(repo,raw,Collections.singletonList("FD parent"));
        assertEquals(0L,balance(report(repo,BEFORE),"FD parent"));
        assertEquals(0L,report(repo,BEFORE).current.netWorth());
    }
    @Test public void gateN_liabilityMultipleSplitsReduceOutstandingPrincipal()throws Exception{
        Repository repo=integrityRepo();
        byte[] raw=integritySource(
            ledgerTx(1,"A000043","-600","A000099","600")
            +ledgerTx(2,"A000043","40","A000043","60","A000007","-100")
            +ledgerTx(3,"A000043","-25","A000043","25"),3);
        refresh(repo,raw,Arrays.asList("Loan","Bank"));
        assertEquals(-50000L,balance(report(repo,BEFORE),"Loan"));
        assertEquals(50000L,report(repo,BEFORE).current.liabilities()-10000L);
    }
    @Test public void gateN_fdRenewalLoanInterestAndTdsReconcileWithoutDuplication()throws Exception{
        Repository repo=integrityRepo();
        byte[] raw=integritySource(
            ledgerTx(1,"A000007","1000","A000099","-1000")
            +ledgerTx(2,"A000040","50","A000099","-50")
            +ledgerTx(3,"A000041","500","A000099","-500")
            +ledgerTx(4,"A000043","-600","A000099","600")
            +ledgerTx(5,"A000041","90","A000045","-100","A000044","10")
            +ledgerTx(6,"A000041","-590","A000042","590")
            +ledgerTx(7,"A000007","-110","A000043","100","A000046","10"),7);
        List<String> selected=Arrays.asList("Bank","FD parent","Old FD","New FD","Loan","TDS receivable");
        for(int pass=0;pass<2;pass++){
            refresh(repo,raw,selected);
            FinancialInsightsData d=report(repo,BEFORE);
            assertEquals(89000L,balance(d,"Bank"));
            assertEquals(5000L,balance(d,"FD parent"));
            assertEquals(0L,balance(d,"Old FD"));
            assertEquals(59000L,balance(d,"New FD"));
            assertEquals(1000L,balance(d,"TDS receivable"));
            assertEquals(-50000L,balance(d,"Loan"));
            assertEquals(104000L,d.current.netWorth());
            assertEquals(10000L,d.current.income());
            assertEquals(1000L,d.current.expenses());
        }
    }

    // Gate O: split ordering, mixed refunds, pure internal transfers and FX principal.
    @Test public void gateO_repeatedOwnSplitsDoNotBecomeCategories()throws Exception{
        Repository repo=integrityRepo();
        byte[] raw=integritySource(
            ledgerTx(1,"A000007","40","A000007","60","A000045","-100")
            +ledgerTx(2,"A000007","-20","A000046","20"),2);
        refresh(repo,raw,Collections.singletonList("Bank"));
        FinancialInsightsData d=report(repo,BEFORE);
        assertEquals(8000L,balance(d,"Bank"));
        assertEquals(10000L,d.current.income());
        assertEquals(2000L,d.current.expenses());
        assertTrue(d.current.flowsComplete());
    }
    @Test public void gateO_threeAccountTransferDoesNotCreateIncome()throws Exception{
        Repository repo=integrityRepo();
        byte[] raw=integritySource(
            ledgerTx(1,"A000007","300","A000099","-300")
            +ledgerTx(2,"A000007","-300","A000040","100","A000041","200"),2);
        refresh(repo,raw,Arrays.asList("Bank","FD parent","Old FD"));
        FinancialInsightsData d=report(repo,BEFORE);
        assertEquals(0L,balance(d,"Bank"));
        assertEquals(10000L,balance(d,"FD parent"));
        assertEquals(20000L,balance(d,"Old FD"));
        assertEquals(30000L,d.current.netWorth());
        assertEquals(0L,d.current.income());assertEquals(0L,d.current.expenses());
        assertTrue(d.current.flowsComplete());
    }
    @Test public void gateO_mixedCategoryRefundPreservesCategoryType()throws Exception{
        Repository repo=integrityRepo();
        byte[] raw=integritySource(
            ledgerTx(1,"A000007","110","A000043","-100","A000046","-10")
            +ledgerTx(2,"A000007","-105","A000043","100","A000045","5"),2);
        refresh(repo,raw,Arrays.asList("Bank","Loan"));
        FinancialInsightsData d=report(repo,BEFORE);
        assertEquals(500L,balance(d,"Bank"));
        assertEquals(0L,balance(d,"Loan"));
        assertEquals(-500L,d.current.income()); // reversal of income, not an expense
        assertEquals(-1000L,d.current.expenses()); // expense refund, not income
        assertTrue(d.current.flowsComplete());
    }
    @Test public void gateO_foreignAccountRepeatedSplitsUseAccountCurrency()throws Exception{
        String xml=new String(integritySource(
            ledgerTx(1,"A000007","40","A000007","60","A000099","-100"),1),StandardCharsets.UTF_8);
        xml=xml.replace("id=\"A000007\" name=\"Bank\" type=\"2\" parentaccount=\"AStd::Asset\" currency=\"INR\"",
            "id=\"A000007\" name=\"Bank\" type=\"2\" parentaccount=\"AStd::Asset\" currency=\"USD\"")
            .replace("account=\"A000007\" value=\"40/1\" shares=\"40/1\"",
                "account=\"A000007\" value=\"40/1\" shares=\"1/2\"")
            .replace("account=\"A000007\" value=\"60/1\" shares=\"60/1\"",
                "account=\"A000007\" value=\"60/1\" shares=\"3/4\"")
            .replace("<CURRENCIES count=\"1\">","<CURRENCIES count=\"2\">")
            .replace("</CURRENCIES>","<CURRENCY id=\"USD\" name=\"US Dollar\" symbol=\"USD\" type=\"3\" saf=\"100\" scf=\"100\" pp=\"4\"/></CURRENCIES>");
        de.spahr.ausgaben.export.KmyImporter imp=new de.spahr.ausgaben.export.KmyImporter(
            new de.spahr.ausgaben.export.KmyDocument(xml.getBytes(StandardCharsets.UTF_8),ctx),ctx);
        assertEquals("USD",imp.currencyOf("Bank"));
        List<Booking> rows=imp.bookingsForAccount("Bank");
        assertEquals(1,rows.size());assertTrue(rows.get(0).isIncome);
        assertEquals(125L,rows.get(0).amountCents);
        List<Booking> bulk=imp.bookingsForAccounts(Collections.singletonList("Bank"),null).get("Bank");
        assertEquals(1,bulk.size());assertEquals(125L,bulk.get(0).amountCents);
    }

    // Gate P: actual onboarding/profile post-download batch import; no network or source writes.
    private <T extends android.app.Activity> void checkInitialImport(Class<T> type,boolean depotOnly)throws Exception{
        Repository repo=integrityRepo();
        assertTrue(known(repo).isEmpty());
        byte[] raw;
        if(depotOnly){
            try(InputStream in=getClass().getResourceAsStream("/kmy/qc/QCF-01C-investment.xml")){
                assertNotNull(in);raw=in.readAllBytes();
            }
        }else raw=source(false);
        de.spahr.ausgaben.export.KmyImporter importer=new de.spahr.ausgaben.export.KmyImporter(
            new de.spahr.ausgaben.export.KmyDocument(raw,ctx),ctx);
        org.robolectric.android.controller.ActivityController<T> controller=
            org.robolectric.Robolectric.buildActivity(type);
        try{
            T activity=controller.get();
            // Attach only the minimal status widgets. No XML inflation or account-picker UI.
            // The real activity's batch import and completion callbacks still run.
            setField(activity,"repository",repo);
            setField(activity,"settings",new SettingsStore(ctx));
            setField(activity,"importStatus",new android.widget.LinearLayout(ctx));
            setField(activity,"importProgress",new android.view.View(ctx));
            setField(activity,"importStatusText",new android.widget.TextView(ctx));
            if(type==de.spahr.ausgaben.ui.ProfileSettingsActivity.class)
                setField(activity,"placesAccount","Bank");
            java.lang.reflect.Field running=type.getDeclaredField("importRunning");running.setAccessible(true);
            java.lang.reflect.Method batch=type.getDeclaredMethod("startBatchImport",
                de.spahr.ausgaben.export.KmyImporter.class,List.class,List.class);
            batch.setAccessible(true);
            List<String> accounts=depotOnly?Collections.emptyList():Arrays.asList("Bank","Second bank");
            List<String> depots=depotOnly?Collections.singletonList("Investment depot"):Collections.emptyList();
            batch.invoke(activity,importer,accounts,depots);
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(30);
            while(running.getBoolean(activity)&&System.nanoTime()<deadline){
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                Thread.sleep(20);
            }
            assertFalse("Initial batch import did not finish",running.getBoolean(activity));
            java.lang.reflect.Field status=type.getDeclaredField("importStatusText");status.setAccessible(true);
            assertEquals(activity.getString(de.spahr.ausgaben.R.string.onboarding_import_done,accounts.size()+depots.size()),
                ((android.widget.TextView)status.get(activity)).getText().toString());
            FinancialInsightsData before=report(repo,BEFORE);
            if(depotOnly){
                assertTrue("Depot must exist after fresh import",known(repo).contains("Investment depot"));
                assertEquals("Missing initial depot hierarchy",importer.reportHierarchy().id("Investment depot"),
                    before.hierarchy.id("Investment depot"));
            }else{
                assertEquals(Set.of("Bank","Second bank"),new HashSet<>(known(repo)));
                assertEquals(8300000L,before.current.netWorth());
                assertEquals(2200000L,before.current.expenses());
                assertTrue("Initial import must include account hierarchy",before.hierarchy.isDescendant(OLD,"Bank"));
                assertTrue("Initial import must include category hierarchy",before.hierarchy.expenseCategoryIds.containsKey("Household:Food"));
                refresh(repo,raw,known(repo));
                FinancialInsightsData after=report(repo,BEFORE);
                assertEquals(before.current.netWorth(),after.current.netWorth());
                assertEquals(before.current.expenses(),after.current.expenses());
                assertEquals(before.hierarchy.idsByLabel,after.hierarchy.idsByLabel);
                assertEquals(before.hierarchy.expenseCategoryIds,after.hierarchy.expenseCategoryIds);
            }
        }finally{Shadows.shadowOf(Looper.getMainLooper()).idle();}
    }
    @Test public void gateP_onboardingImportCompleteBeforeSync()throws Exception{
        checkInitialImport(de.spahr.ausgaben.ui.OnboardingActivity.class,false);
    }
    @Test public void gateP_profileImportCompleteBeforeSync()throws Exception{
        checkInitialImport(de.spahr.ausgaben.ui.ProfileSettingsActivity.class,false);
    }
    @Test public void gateP_depotOnlyImportSavesHierarchy()throws Exception{
        checkInitialImport(de.spahr.ausgaben.ui.OnboardingActivity.class,true);
    }

    // Gate Q: a category selection changes its visible comparison, not the global totals.
    @Test public void gateQ_selectedCategoryComparisonAndGlobalSummary()throws Exception{
        Repository repo=initial();refresh(repo,source(true),known(repo));
        long from=Instant.parse("2027-01-01T00:00:00Z").toEpochMilli();
        long priorFrom=Instant.parse("2026-10-01T00:00:00Z").toEpochMilli();
        long priorTo=from-1;
        AtomicReference<FinancialInsightsData> result=new AtomicReference<>();
        AtomicReference<Throwable> error=new AtomicReference<>();
        repo.loadFinancialInsights(0,0,AFTER,new long[]{AFTER},from,AFTER,priorFrom,priorTo,result::set,error::set);
        FinancialInsightsData d=await(result,error);
        assertEquals(300000L,d.current.expenses());
        assertEquals(2200000L,d.previous.expenses());
        assertEquals(300000L,new CategoryReport(d.hierarchy,d.current,false,"Household").total());
        assertEquals(1800000L,new CategoryReport(d.hierarchy,d.previous,false,"Household").total());
        org.robolectric.android.controller.ActivityController<de.spahr.ausgaben.ui.FinancialInsightsActivity> controller=
            org.robolectric.Robolectric.buildActivity(de.spahr.ausgaben.ui.FinancialInsightsActivity.class).create();
        try{
            de.spahr.ausgaben.ui.FinancialInsightsActivity a=controller.get();
            setField(a,"data",d);setField(a,"page",2);setField(a,"showIncome",false);
            setField(a,"flowFrom",from);setField(a,"flowTo",AFTER);
            setField(a,"previousFrom",priorFrom);setField(a,"previousTo",priorTo);
            setField(a,"unit",de.spahr.ausgaben.reporting.ReportFormat.Unit.ACTUAL);
            setField(a,"style",de.spahr.ausgaben.reporting.ReportFormat.NumberStyle.INDIAN);
            setField(a,"format",new de.spahr.ausgaben.reporting.ReportFormat(
                de.spahr.ausgaben.reporting.ReportFormat.Unit.ACTUAL,de.spahr.ausgaben.reporting.ReportFormat.NumberStyle.INDIAN));
            setField(a,"expenseCategoryKey",new CategoryReport(d.hierarchy,d.current,false).key("Household"));
            renderScreen(a);
            android.view.View root=a.findViewById(de.spahr.ausgaben.R.id.insights_container);
            List<String> labels=screenTexts(root);
            assertTrue("Preserve global prior-period expenses",labels.contains("22,000.00"));
            assertTrue("Selected category current total missing",labels.contains("3,000.00"));
            assertTrue("Selected category prior total missing",labels.contains("18,000.00"));
            assertTrue("Selected category variance missing",labels.stream().anyMatch(s->s.contains("-15,000.00")||s.contains("−15,000.00")));
            String title=a.getString(de.spahr.ausgaben.R.string.report_flow_selected_category)+" · Household";
            String breakdown=a.getString(de.spahr.ausgaben.R.string.report_flow_category_breakdown);
            String overall=a.getString(de.spahr.ausgaben.R.string.report_flow_overall_summary);
            String note=a.getString(de.spahr.ausgaben.R.string.report_flow_overall_below);
            String comparison=a.getString(de.spahr.ausgaben.R.string.report_flow_overall_comparison);
            assertTrue("Selected total must appear before breakdown and fixed overall totals",
                labels.indexOf(title)>=0&&labels.indexOf(title)<labels.indexOf("3,000.00")&&
                labels.indexOf("18,000.00")<labels.indexOf(breakdown)&&labels.indexOf(breakdown)<labels.indexOf(overall)&&
                labels.indexOf(overall)<labels.indexOf(comparison));
            assertTrue("Overall summary location indicator missing",labels.indexOf(note)>=0&&labels.indexOf(note)<labels.indexOf(breakdown));
            assertTrue("Overall scope must be explicit",labels.contains(a.getString(de.spahr.ausgaben.R.string.report_flow_overall_scope)));
            assertTrue("Category percentage change missing",labels.contains(a.getString(
                de.spahr.ausgaben.R.string.report_flow_percentage_change,"-83.33")));
            // A different category with no current postings still has a prior comparison.
            setField(a,"expenseCategoryKey",new CategoryReport(d.hierarchy,d.current,false).key("Travel"));
            renderScreen(a);labels=screenTexts(root);
            assertTrue("Travel prior total missing",labels.contains("4,000.00"));
            assertTrue("Travel variance missing",labels.stream().anyMatch(s->s.contains("-4,000.00")||s.contains("−4,000.00")));
            assertFalse("Previous selection leaked",labels.contains("18,000.00"));
            assertTrue("Global comparison lost on selection",labels.contains("22,000.00"));
            setField(a,"expenseCategoryKey",null);renderScreen(a);
            assertFalse("Category selector must not say all accounts",
                screenTexts(root).contains(a.getString(de.spahr.ausgaben.R.string.account_all)+"  ▾"));
            assertTrue("All categories selector missing",screenTexts(root).contains(a.getString(
                de.spahr.ausgaben.R.string.report_flow_all_categories)+"  ▾"));
            setField(a,"showIncome",true);
            setField(a,"incomeCategoryKey",new CategoryReport(d.hierarchy,d.current,true).key("Other:Interest"));
            renderScreen(a);labels=screenTexts(root);
            assertTrue("Income category prior total missing",labels.contains("5,000.00"));
            assertTrue("Income category variance missing",labels.contains("-5,000.00"));
            assertTrue("Overall prior income must remain independent",labels.contains("1,05,000.00"));
            assertTrue("Income category must precede overall summary",labels.indexOf(
                a.getString(de.spahr.ausgaben.R.string.report_flow_selected_category)+" · Other:Interest")>=0&&
                labels.indexOf(a.getString(de.spahr.ausgaben.R.string.report_flow_selected_category)+" · Other:Interest")<labels.indexOf(overall));

        }finally{controller.destroy();}
    }

    // Gate R: selective imports must not silently certify a missing category flow.
    @Test public void gateR_selectiveImportCannotSilentlyOmitInterest()throws Exception{
        Repository repo=integrityRepo();
        byte[] raw=integritySource(
            ledgerTx(1,"A000007","1000","A000099","-1000")
            +ledgerTx(2,"A000043","-600","A000099","600")
            +ledgerTx(3,"A000007","-110","A000043","100","A000046","10"),3);
        refresh(repo,raw,Collections.singletonList("Loan"));
        FinancialInsightsData partial=report(repo,BEFORE);
        assertEquals(-50000L,balance(partial,"Loan"));
        assertTrue("Interest must be represented or explicitly marked incomplete when the reporting owner is not imported",
            partial.current.expenses()==1000L||!partial.current.flowsComplete());
        // Import just the missing owner, then refresh just the peer. Neither operation may duplicate interest.
        refresh(repo,raw,Collections.singletonList("Bank"));
        FinancialInsightsData ownerAdded=report(repo,BEFORE);
        assertEquals(1000L,ownerAdded.current.expenses());
        assertTrue(ownerAdded.current.flowsComplete());
        refresh(repo,raw,Collections.singletonList("Loan"));
        FinancialInsightsData peerRefreshed=report(repo,BEFORE);
        assertEquals(1000L,peerRefreshed.current.expenses());
        assertTrue(peerRefreshed.current.flowsComplete());
        // Later full import must reconcile and never duplicate the category.
        for(int pass=0;pass<2;pass++){
            refresh(repo,raw,Arrays.asList("Loan","Bank"));
            FinancialInsightsData complete=report(repo,BEFORE);
            assertEquals(-50000L,balance(complete,"Loan"));
            assertEquals(89000L,balance(complete,"Bank"));
            assertEquals(1000L,complete.current.expenses());
            assertEquals(0L,complete.current.income());
            assertTrue(complete.current.flowsComplete());
        }
    }
    @Test public void gateR_foreignLiabilityRepaymentRecognisesActualInterest()throws Exception{
        String xml=new String(integritySource(
            ledgerTx(1,"A000007","10000","A000099","-10000")
            +ledgerTx(2,"A000043","-8000","A000099","8000")
            +ledgerTx(3,"A000007","-8100","A000043","8000","A000046","100"),3),StandardCharsets.UTF_8);
        xml=xml.replace("id=\"A000043\" name=\"Loan\" type=\"5\" parentaccount=\"AStd::Liability\" currency=\"INR\"",
            "id=\"A000043\" name=\"Loan\" type=\"5\" parentaccount=\"AStd::Liability\" currency=\"USD\"")
            .replace("account=\"A000043\" value=\"-8000/1\" shares=\"-8000/1\"",
                "account=\"A000043\" value=\"-8000/1\" shares=\"-100/1\"")
            .replace("account=\"A000043\" value=\"8000/1\" shares=\"8000/1\"",
                "account=\"A000043\" value=\"8000/1\" shares=\"100/1\"")
            .replace("<CURRENCIES count=\"1\">","<CURRENCIES count=\"2\">")
            .replace("</CURRENCIES>","<CURRENCY id=\"USD\" name=\"US Dollar\" symbol=\"USD\" type=\"3\" saf=\"100\" scf=\"100\" pp=\"4\"/></CURRENCIES>");
        byte[] raw=xml.getBytes(StandardCharsets.UTF_8);
        de.spahr.ausgaben.export.KmyImporter imp=new de.spahr.ausgaben.export.KmyImporter(
            new de.spahr.ausgaben.export.KmyDocument(raw,ctx),ctx);
        assertEquals("USD",imp.currencyOf("Loan"));
        List<Booking> loan=imp.bookingsForAccount("Loan");
        assertEquals(2,loan.size());
        assertEquals(10000L,loan.get(0).amountCents);assertFalse(loan.get(0).isIncome);
        assertEquals(10000L,loan.get(1).amountCents);assertTrue(loan.get(1).isIncome);
        Repository repo=integrityRepo();
        for(int pass=0;pass<2;pass++){
            refresh(repo,raw,Arrays.asList("Bank","Loan"));
            FinancialInsightsData d=report(repo,BEFORE);
            assertEquals(190000L,balance(d,"Bank"));
            assertEquals(0L,balance(d,"Loan"));
            assertEquals(190000L,d.current.netWorth());
            assertEquals(10000L,d.current.expenses());
            assertEquals(0L,d.current.income());
            assertTrue(d.current.flowsComplete());
        }
    }

    // Gate S: real archive writer/reader, profile switching, database restoration and reporting
    // without contacting the source again. Only synthetic data is used.
    @Test public void gateS_profileArchiveRestoresReportsAndIsolatesProfiles()throws Exception{
        Repository repo=initial();
        de.spahr.ausgaben.settings.ProfileManager pm=new de.spahr.ausgaben.settings.ProfileManager(ctx);
        String original=pm.getActiveProfileId();
        FinancialInsightsData originalReport=report(repo,BEFORE);
        long bank=originalReport.accountIds.get("Bank");
        SettingsStore sourceSettings=new SettingsStore(ctx);
        sourceSettings.setReportDisplay("LAKH","INDIAN");
        sourceSettings.setReportYearStart(4);
        sourceSettings.setReportAssetClass(bank,2);
        byte[] archive=de.spahr.ausgaben.backup.BackupStore.createProfile(ctx,false,"");
        de.spahr.ausgaben.backup.BackupArchive.Content content=
            de.spahr.ausgaben.backup.BackupArchive.read(archive);
        assertNotNull(content.db);
        String destination=pm.createProfile("QC restored profile").id;
        try{
            pm.switchTo(ctx,destination);
            assertTrue(known(new Repository(ctx)).isEmpty());
            de.spahr.ausgaben.backup.BackupStore.restoreProfileData(ctx,content.db);
            de.spahr.ausgaben.backup.BackupStore.restoreProfileSettings(ctx,content);
            SettingsStore restoredSettings=new SettingsStore(ctx);
            FinancialInsightsData restored=report(new Repository(ctx),BEFORE);
            assertEquals(8300000L,restored.current.netWorth());
            assertEquals(10500000L,restored.current.income());
            assertEquals(2200000L,restored.current.expenses());
            assertEquals(8300000L,restored.current.surplus());
            assertTrue(restored.hierarchy.isDescendant(OLD,"Bank"));
            assertTrue(restored.hierarchy.expenseCategoryIds.containsKey("Household:Food"));
            assertEquals(originalReport.hierarchy.idsByLabel,restored.hierarchy.idsByLabel);
            assertEquals(originalReport.hierarchy.parentsById,restored.hierarchy.parentsById);
            assertEquals(1800000L,new CategoryReport(restored.hierarchy,restored.current,false,"Household").total());
            assertEquals(Long.valueOf(bank),restored.accountIds.get("Bank"));
            assertEquals("LAKH",restoredSettings.getReportUnit());
            assertEquals("INDIAN",restoredSettings.getReportNumberStyle());
            assertEquals(4,restoredSettings.getReportYearStart());
            assertEquals(2,restoredSettings.getReportAssetClass(bank,-1));
            // Changing the restored profile must not change the source profile.
            restoredSettings.setReportAssetClass(bank,1);
            restoredSettings.setReportYearStart(1);
            restoredSettings.setReportDisplay("ACTUAL","INTERNATIONAL");
            restoredSettings.setUrl("https://different.invalid");
            assertTrue("Old source hierarchy must not leak after source change",restoredSettings.getReportHierarchy().idsByLabel.isEmpty());
            pm.switchTo(ctx,original);
            SettingsStore originalSettings=new SettingsStore(ctx);
            assertEquals(2,originalSettings.getReportAssetClass(bank,-1));
            assertEquals(4,originalSettings.getReportYearStart());
            assertEquals("LAKH",originalSettings.getReportUnit());
            assertEquals(8300000L,report(new Repository(ctx),BEFORE).current.netWorth());
            assertTrue(originalSettings.getReportHierarchy().isDescendant(OLD,"Bank"));
        }finally{pm.switchTo(ctx,original);}
    }
    @Test public void gateS_archiveWithoutReportingHierarchyPreservesBalancesAndRefreshRecovers()throws Exception{
        Repository repo=initial();
        de.spahr.ausgaben.settings.ProfileManager pm=new de.spahr.ausgaben.settings.ProfileManager(ctx);
        String original=pm.getActiveProfileId();
        de.spahr.ausgaben.backup.BackupArchive.Content content=
            de.spahr.ausgaben.backup.BackupArchive.read(
                de.spahr.ausgaben.backup.BackupStore.createProfile(ctx,false,""));
        // Model a prior archive that has the ledger but predates the reporting hierarchy key.
        java.util.LinkedHashMap<String,String> prefs=new java.util.LinkedHashMap<>(content.prefs);
        org.json.JSONObject saved=new org.json.JSONObject(prefs.get("ausgaben_settings"));
        assertTrue("Current backup must actually contain hierarchy",saved.has("report_account_hierarchy"));
        saved.remove("report_account_hierarchy");
        prefs.put("ausgaben_settings",saved.toString());
        byte[] legacy=de.spahr.ausgaben.backup.BackupArchive.write(
            de.spahr.ausgaben.backup.BackupArchive.SCOPE_PROFILE,Collections.singletonMap(original,content.db),prefs,25);
        de.spahr.ausgaben.backup.BackupArchive.Content old=
            de.spahr.ausgaben.backup.BackupArchive.read(legacy);
        assertNotNull("Simulated older archive must retain its database",old.db);
        String destination=pm.createProfile("QC older archive").id;
        try{
            pm.switchTo(ctx,destination);
            de.spahr.ausgaben.backup.BackupStore.restoreProfileData(ctx,old.db);
            de.spahr.ausgaben.backup.BackupStore.restoreProfileSettings(ctx,old);
            Repository restoredRepo=new Repository(ctx);
            FinancialInsightsData restored=report(restoredRepo,BEFORE);
            assertEquals(8300000L,restored.current.netWorth());
            assertEquals(2200000L,restored.current.expenses());
            assertTrue(restored.hierarchy.idsByLabel.isEmpty());
            refresh(restoredRepo,source(false),known(restoredRepo));
            FinancialInsightsData refreshed=report(restoredRepo,BEFORE);
            assertEquals(8300000L,refreshed.current.netWorth());
            assertEquals(2200000L,refreshed.current.expenses());
            assertTrue(refreshed.hierarchy.isDescendant(OLD,"Bank"));
            assertTrue(refreshed.hierarchy.expenseCategoryIds.containsKey("Household:Food"));
        }finally{pm.switchTo(ctx,original);}
    }
}
