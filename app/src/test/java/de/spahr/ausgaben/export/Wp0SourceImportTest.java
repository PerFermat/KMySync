package de.spahr.ausgaben.export;

import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import de.spahr.ausgaben.db.Booking;
import de.spahr.ausgaben.reporting.AccountHierarchy;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.io.InputStream;
import java.util.*;
import static org.junit.Assert.*;

/** WP0 baseline checks. Expectations are independent of C17 output. No user financial data. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class Wp0SourceImportTest {
    private final Context context = ApplicationProvider.getApplicationContext();

    private KmyDocument read() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/kmy/qc/QCF-01A-balance.xml")) {
            assertNotNull("QCF-01A source fixture absent", in);
            return new KmyDocument(in.readAllBytes(), context);
        }
    }

    private static Map<String,Long> signedBalances(Map<String,List<Booking>> bookings) {
        Map<String,Long> out = new LinkedHashMap<>();
        bookings.forEach((name,rows)->out.put(name,rows.stream()
            .mapToLong(b->b.isIncome?b.amountCents:-b.amountCents).sum()));
        return out;
    }

    @Test public void sourceIdentityAndHierarchy() throws Exception {
        KmyDocument doc=read();
        KmyImporter imp=new KmyImporter(doc,context);
        AccountHierarchy h=imp.reportHierarchy();
        assertEquals("INR",doc.baseCurrency());
        assertEquals("A000001",h.id("Fixed Deposits"));
        assertEquals("A000002",h.id("HDFC Deposits"));
        assertEquals("A000003",h.id("Deposit 123"));
        assertEquals("A000004",h.id("Deposit 456"));
        assertEquals("A000005",h.id("SBI Deposits"));
        assertEquals("A000006",h.id("Deposit 789"));
        assertEquals("INR",h.currency("Deposit 123"));
        assertTrue(h.isDescendant("Deposit 123","Fixed Deposits"));
        assertFalse(h.isDescendant("Bank","Fixed Deposits"));
        assertEquals(Set.of("HDFC Deposits","Deposit 123","Deposit 456"),
            new HashSet<>(h.scope("HDFC Deposits",imp.accountNames())));
        assertTrue(imp.depotNames().contains("Investment depot"));
    }

    @Test public void sourceCashAndDepotImport() throws Exception {
        KmyImporter imp=new KmyImporter(read(),context);
        Map<String,Long> b=signedBalances(imp.bookingsForAccounts(imp.accountNames(),null));
        assertEquals(Long.valueOf(25000000),b.get("Deposit 123"));
        assertEquals(Long.valueOf(50000000),b.get("Deposit 456"));
        assertEquals(Long.valueOf(25000000),b.get("Deposit 789"));
        assertEquals(Long.valueOf(30000000),b.get("Bank"));
        assertEquals(Long.valueOf(-10000000),b.get("Loan"));
        KmyImporter.DepotData depot=imp.importDepot("Investment depot");
        assertEquals(1,depot.securities.size());
        assertEquals(400.0,depot.transactions.stream().mapToDouble(t->t.shares).sum(),1e-9);
        assertEquals(1000.0,depot.securities.get(0).price,1e-9);
        long equity=Math.round(depot.transactions.stream().mapToDouble(t->t.shares).sum()
            *depot.securities.get(0).price*100);
        assertEquals(40000000L,equity);
        assertEquals(160000000L,b.values().stream().mapToLong(Long::longValue).sum()+equity);
    }

    private static long shown(List<AccountHierarchy.Row> rows,String name) {
        return rows.stream().filter(r->r.name.equals(name)).mapToLong(r->r.cents).findFirst()
            .orElseThrow(()->new AssertionError("Missing row: "+name));
    }

    @Test public void sourceToHierarchyCollapsedSubtotal() throws Exception {
        KmyImporter imp=new KmyImporter(read(),context);
        Map<String,Long> b=signedBalances(imp.bookingsForAccounts(imp.accountNames(),null));
        assertEquals(100000000L,shown(imp.reportHierarchy().rows(b.keySet(),b,Set.of(),0),"Fixed Deposits"));
    }

    @Test public void sourceToHierarchyExpandedSubtotal() throws Exception {
        KmyImporter imp=new KmyImporter(read(),context);
        Map<String,Long> b=signedBalances(imp.bookingsForAccounts(imp.accountNames(),null));
        List<AccountHierarchy.Row> rows=imp.reportHierarchy().rows(b.keySet(),b,Set.of("Fixed Deposits","HDFC Deposits","SBI Deposits"),0);
        assertEquals("FD expanded consolidated subtotal",100000000L,shown(rows,"Fixed Deposits"));
        assertEquals("HDFC expanded consolidated subtotal",75000000L,shown(rows,"HDFC Deposits"));
        assertEquals("SBI expanded consolidated subtotal",25000000L,shown(rows,"SBI Deposits"));
    }

    @Test public void sourceToHierarchyStructuralParents() throws Exception {
        KmyImporter imp=new KmyImporter(read(),context);
        Map<String,Long> b=signedBalances(imp.bookingsForAccounts(imp.accountNames(),null));
        b.remove("HDFC Deposits");b.remove("SBI Deposits");
        List<AccountHierarchy.Row> rows=imp.reportHierarchy().rows(b.keySet(),b,Set.of("Fixed Deposits","HDFC Deposits","SBI Deposits"),0);
        assertEquals("Known structural HDFC subtotal",75000000L,shown(rows,"HDFC Deposits"));
        assertEquals("Known structural SBI subtotal",25000000L,shown(rows,"SBI Deposits"));
    }
}
