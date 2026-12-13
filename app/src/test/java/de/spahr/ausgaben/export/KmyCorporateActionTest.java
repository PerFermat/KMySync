package de.spahr.ausgaben.export;

import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import de.spahr.ausgaben.db.SecurityTx;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class KmyCorporateActionTest {
    private String movement(String id,String date,String action,String shares,String memo){
        return "<TRANSACTION id=\""+id+"\" postdate=\""+date+"\" entrydate=\""+date+"\" commodity=\"EUR\">"
                +"<SPLITS><SPLIT id=\"S0001\" account=\"A000003\" action=\""+action
                +"\" value=\"0/1\" shares=\""+shares+"\" price=\"0/1\" memo=\""+memo+"\"/></SPLITS></TRANSACTION>";
    }
    @Test public void importsBonusAndSplitDeltasInChronologicalOrder() throws Exception {
        Context c=ApplicationProvider.getApplicationContext();
        String xml=new String(KmyRobustnessTest.fixture("security-tx.xml"),StandardCharsets.UTF_8)
                .replace("</TRANSACTIONS>",movement("T000000000000000004","2026-06-10","Split","1/2","Reverse split")
                        +movement("T000000000000000003","2026-05-10","Split","5/1","Split")
                        +movement("T000000000000000002","2026-04-10","Add","20/1","Bonus shares")
                        +movement("T000000000000000005","2026-07-10","Add","2/1","External transfer")
                        +"</TRANSACTIONS>");
        List<SecurityTx> rows=new KmyImporter(new KmyDocument(xml.getBytes(StandardCharsets.UTF_8),c),c)
                .importDepot("Depot").transactions;
        assertEquals(5,rows.size());
        assertEquals(-100,rows.get(1).shares,1e-9);
        assertEquals("split",rows.get(1).action);
        assertEquals(160,rows.get(2).shares,1e-9);
        assertEquals("bonus",rows.get(3).action);
        assertEquals("add",rows.get(4).action);
        assertEquals(102,rows.stream().mapToDouble(tx->tx.shares).sum(),1e-9);
    }
}
