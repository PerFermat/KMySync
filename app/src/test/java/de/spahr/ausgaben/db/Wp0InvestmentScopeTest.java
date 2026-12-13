package de.spahr.ausgaben.db;

import android.content.Context;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import de.spahr.ausgaben.export.KmyDocument;
import de.spahr.ausgaben.export.KmyImporter;
import de.spahr.ausgaben.reporting.Xirr;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import static org.junit.Assert.*;

/** Independent source-to-investment and selected-scope baseline. No personal data.
 * Gate G protects the return calculation; Gate H reproduces scope defects before repair.
 * Local accounts/groups use actual Room DAOs; reporting inputs use actual imported rows,
 * not the full repository import/persistence lifecycle or production screen.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class Wp0InvestmentScopeTest {
    private final Context ctx=ApplicationProvider.getApplicationContext();
    private static final long NOW=LocalDate.of(2026,12,11).atTime(12,0)
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();

    private final class Fixture implements AutoCloseable {
        final KmyDocument doc;
        final KmyImporter importer;
        final AppDatabase db;
        final List<Booking> bookings=new ArrayList<>();
        final List<Security> securities=new ArrayList<>();
        final List<SecurityTx> txs=new ArrayList<>();
        final Map<Long,Integer> classes=new HashMap<>();
        Fixture(String file)throws Exception{
            try(InputStream in=getClass().getResourceAsStream("/kmy/qc/"+file)){
                assertNotNull("Missing fixture: "+file,in);
                doc=new KmyDocument(in.readAllBytes(),ctx);
            }
            importer=new KmyImporter(doc,ctx);
            db=Room.inMemoryDatabaseBuilder(ctx,AppDatabase.class).allowMainThreadQueries().build();
            long id=1;
            for(String name:importer.accountNames()){
                Account a=new Account(name);a.id=id++;a.currency=doc.reportHierarchy().currency(name);
                a.kmyType=doc.accountTypeOf(doc.accountId(name));db.accountDao().insertRaw(a);
                if(name.equals("Fixed Deposits")||doc.reportHierarchy().isDescendant(name,"Fixed Deposits"))
                    classes.put(a.id,2);
                bookings.addAll(importer.bookingsForAccount(name));
            }
            for(String name:importer.depotNames()){
                Account a=new Account(name);a.id=id++;a.currency=doc.reportHierarchy().currency(name);
                a.kmyType=7;db.accountDao().insertRaw(a);classes.put(a.id,1);
                KmyImporter.DepotData d=importer.importDepot(name);
                securities.addAll(d.securities);txs.addAll(d.transactions);
            }
            id=1;for(Booking b:bookings)b.id=id++;
        }
        long account(String name){
            Long id=db.accountDao().getIdByName(name);assertNotNull("Missing account: "+name,id);return id;
        }
        long group(String name,String... members){
            long id=db.accountGroupDao().insert(new AccountGroup(name,false));
            assertTrue(id>0);
            for(String member:members)db.accountGroupDao().addMember(new AccountGroupMember(id,account(member)));
            return id;
        }
        InvestmentInsightsData report(List<String> scope){
            return InvestmentInsightsData.compute(new InvestmentInsightsData.Input(doc.baseCurrency(),
                db.accountDao().getAllOrdered(),scope,securities,txs,Collections.emptyList(),
                Collections.emptyList(),bookings,Collections.emptyList(),importer.reportHierarchy(),classes,true),NOW);
        }
        List<String> resolve(long group,long account){
            return ReportSelection.resolve(db.accountDao(),group,account,importer.reportHierarchy());
        }
        @Override public void close(){db.close();}
    }

    @Test public void gateG_sourceZeroCashAdditionAndXirr()throws Exception{
        try(Fixture f=new Fixture("QCF-01C-investment.xml")){
            assertEquals(2,f.txs.size());
            assertEquals(200.0,f.txs.stream().mapToDouble(t->t.shares).sum(),1e-9);
            InvestmentInsightsData d=f.report(f.resolve(0,f.account("Investment depot")));
            assertEquals(1,d.securities.size());
            assertEquals(10000000L,d.portfolio.invested);
            assertEquals(12000000L,d.portfolio.value);
            assertEquals(2000000L,d.portfolio.gain());
            assertTrue("Portfolio issues: "+d.portfolio.issues,d.portfolio.complete());
            assertEquals(Xirr.Status.UNIQUE,d.portfolio.xirr.status);
            assertNotNull(d.portfolio.xirr.rate);
            assertEquals(0.20,d.portfolio.xirr.rate,0.0001);
            assertTrue(d.securities.get(0).movements.stream().anyMatch(m->
                m.originalAction.equals("add")&&m.quantity==100.0&&Long.valueOf(0L).equals(m.externalCents)));
            assertEquals(12000000L,d.holdings.total);
        }
    }

    private static void investmentOnly(InvestmentInsightsData d){
        assertEquals("Eligible investment valuation, excluding bank, FD and loan",40000000L,d.holdings.total);
        assertEquals(Set.of("Investment depot"),d.holdings.accounts);
        assertEquals(Set.of("Investment depot"),d.holdings.balances.keySet());
        assertEquals(1,d.securities.size());
        assertEquals(40000000L,d.portfolio.value);
    }
    @Test public void gateH_allInvestmentScope()throws Exception{
        try(Fixture f=new Fixture("QCF-01A-balance.xml")){
            investmentOnly(f.report(f.resolve(0,0)));
        }
    }
    @Test public void gateH_mixedGroupCannotContaminateInvestmentScope()throws Exception{
        try(Fixture f=new Fixture("QCF-01A-balance.xml")){
            long group=f.group("Mixed","Bank","Deposit 123","Investment depot","Loan");
            investmentOnly(f.report(f.resolve(group,0)));
        }
    }
    @Test public void gateH_singleInvestmentControl()throws Exception{
        try(Fixture f=new Fixture("QCF-01A-balance.xml")){
            investmentOnly(f.report(f.resolve(0,f.account("Investment depot"))));
        }
    }
}
