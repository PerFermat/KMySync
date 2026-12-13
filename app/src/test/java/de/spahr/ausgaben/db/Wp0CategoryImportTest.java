package de.spahr.ausgaben.db;

import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import de.spahr.ausgaben.export.KmyDocument;
import de.spahr.ausgaben.export.KmyImporter;
import de.spahr.ausgaben.reporting.ReportTotals;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.io.InputStream;
import java.time.Instant;
import java.util.*;
import static org.junit.Assert.*;

/** Independent category oracle: actual source parser and existing reporting engine only.
 * Hierarchical category selector, drill-down, periods and screen acceptance are later gates.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class Wp0CategoryImportTest {
    @Test public void sourceCategoryIdentityAndReportTotals() throws Exception {
        Context context=ApplicationProvider.getApplicationContext();
        KmyDocument doc;
        try(InputStream in=getClass().getResourceAsStream("/kmy/qc/QCF-01B-categories.xml")){
            assertNotNull(in);doc=new KmyDocument(in.readAllBytes(),context);
        }
        KmyImporter imp=new KmyImporter(doc,context);
        Set<String> income=new HashSet<>(),expense=new HashSet<>();
        for(CategoryType type:imp.categoryTypes())(type.isIncome?income:expense).add(type.category);
        assertEquals(new HashSet<>(Arrays.asList("Salary","Other","Other:Interest")),income);
        assertEquals(new HashSet<>(Arrays.asList("Household","Household:Food","Household:Utilities","Travel")),expense);
        List<Account> accounts=new ArrayList<>();
        List<Booking> bookings=new ArrayList<>();
        long id=1;
        for(String name:imp.accountNames()){
            Account a=new Account(name);a.id=id++;a.currency="INR";a.kmyType=2;accounts.add(a);
            bookings.addAll(imp.bookingsForAccount(name));
        }
        assertEquals(2,accounts.size());
        assertEquals(8,bookings.size());
        assertEquals(2L,bookings.stream().filter(b->b.isTransfer).count());
        id=1;for(Booking b:bookings)b.id=id++;
        long from=Instant.parse("2026-12-01T00:00:00Z").toEpochMilli();
        long now=Instant.parse("2026-12-12T12:00:00Z").toEpochMilli();
        FinancialInsightsData.Input input=new FinancialInsightsData.Input("INR",accounts,null,bookings,
            Collections.emptyList(),Collections.emptyList(),imp.categoryTypes(),Collections.emptyList(),
            Collections.emptyList(),Collections.emptyList(),Collections.emptyList(),imp.reportHierarchy());
        FinancialInsightsData data=FinancialInsightsData.compute(input,now,new long[]{now},from,now,1,0);
        ReportTotals t=data.current;
        assertTrue("Incomplete flow values: "+t.flowIssues(),t.flowsComplete());
        assertEquals(10500000L,t.income());
        assertEquals(2200000L,t.expenses());
        assertEquals(8300000L,t.surplus());
        assertEquals(8300000L,t.netWorth());
        Map<String,Long> actual=new HashMap<>();
        for(ReportTotals.FlowRow r:t.flowRows())actual.merge((r.income?"I:":"E:")+r.category,r.cents,Math::addExact);
        Map<String,Long> expected=new HashMap<>();
        expected.put("I:Salary",10000000L);expected.put("I:Other:Interest",500000L);
        expected.put("E:Household:Food",1000000L);expected.put("E:Household:Utilities",800000L);
        expected.put("E:Travel",400000L);
        assertEquals(expected,actual);
        assertTrue(t.flowRows().stream().anyMatch(r->!r.income&&r.category.equals("Household:Food")&&r.cents==-200000L));
    }
}
