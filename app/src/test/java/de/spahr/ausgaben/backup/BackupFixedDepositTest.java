package de.spahr.ausgaben.backup;
import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import de.spahr.ausgaben.settings.FixedDepositStore;
import de.spahr.ausgaben.settings.ProfileManager;
import de.spahr.ausgaben.reporting.FixedDeposit;
import java.time.LocalDate;
import java.util.Collections;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class BackupFixedDepositTest {
    @Test public void registerSurvivesBackupAndIsProfileScoped() throws Exception {
        Context ctx=ApplicationProvider.getApplicationContext();
        FixedDepositStore store=new FixedDepositStore(ctx);
        FixedDeposit f=new FixedDeposit("test","Bank","Holder","Ref","Account","INR",123456,
            LocalDate.of(2026,1,1),LocalDate.of(2027,1,1),null,FixedDeposit.Method.UNSPECIFIED,
            130000L,500L,false,true,7);
        store.save(Collections.singletonList(f));
        String other="other-test-profile";
        assertTrue(new FixedDepositStore(ctx,other).read().isEmpty());
        BackupArchive.Content content=BackupArchive.read(BackupStore.createProfile(ctx,false,""));
        assertNotNull(content.prefs("ausgaben_fd"));
        store.save(Collections.emptyList());
        BackupStore.restoreProfileSettings(ctx,content);
        assertEquals(1,store.read().size());
        assertEquals(123456,store.read().get(0).principal);
        assertEquals(Long.valueOf(500),store.read().get(0).taxWithheld);
        assertTrue(new FixedDepositStore(ctx,other).read().isEmpty());
    }
}
