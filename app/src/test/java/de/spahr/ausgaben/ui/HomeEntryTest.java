package de.spahr.ausgaben.ui;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class HomeEntryTest {
    @Test public void launcherResolvesOnlyToHome() {
        Context context=ApplicationProvider.getApplicationContext();
        Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setPackage(context.getPackageName());
        java.util.List<ResolveInfo> matches=context.getPackageManager().queryIntentActivities(launcher,0);
        assertEquals(1,matches.size());
        assertEquals(FinancialInsightsActivity.class.getName(),matches.get(0).activityInfo.name);
    }
    @Test public void explicitTransactionEntryRemainsAvailable() {
        Context context=ApplicationProvider.getApplicationContext();
        Intent transactions=new Intent(context,MainActivity.class);
        assertNotNull(context.getPackageManager().resolveActivity(transactions,0));
    }
}
