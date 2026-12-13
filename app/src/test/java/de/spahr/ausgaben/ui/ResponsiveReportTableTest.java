package de.spahr.ausgaben.ui;
import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class ResponsiveReportTableTest {
    @Test public void actualWidthSelectsReadableLayout(){
        Context c=ApplicationProvider.getApplicationContext();
        LinearLayout wide=new LinearLayout(c),narrow=new LinearLayout(c);
        ResponsiveReportTable table=new ResponsiveReportTable(c,wide,narrow,400);
        int height=View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED);
        table.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),height);
        assertEquals(View.GONE,wide.getVisibility());assertEquals(View.VISIBLE,narrow.getVisibility());
        table.measure(View.MeasureSpec.makeMeasureSpec(600,View.MeasureSpec.EXACTLY),height);
        assertEquals(View.VISIBLE,wide.getVisibility());assertEquals(View.GONE,narrow.getVisibility());
    }
}
