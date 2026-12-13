package de.spahr.ausgaben.ui;

import android.content.Context;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w320dp-h640dp")
public class InsightsNavigationTest {
    @Test public void fiveDestinationsAndSingleLineLabels(){
        Context c=ApplicationProvider.getApplicationContext();
        int[] called={-1};
        InsightsNavigation nav=new InsightsNavigation(c,value->called[0]=value);
        assertEquals(5,nav.getChildCount());
        for(int i=0;i<5;i++){
            LinearLayout tile=(LinearLayout)nav.getChildAt(i);
            TextView label=(TextView)tile.getChildAt(1);
            assertEquals(1,label.getMaxLines());
            tile.performClick();assertEquals(i,called[0]);
        }
        TextView investments=(TextView)((LinearLayout)nav.getChildAt(3)).getChildAt(1);
        assertEquals(c.getString(de.spahr.ausgaben.R.string.insights_nav_invest_short),investments.getText().toString());
        nav.select(InsightsNavigation.INVESTMENTS);
        assertTrue(nav.getChildAt(3).isSelected());
        assertFalse(nav.getChildAt(2).isSelected());
    }
}
