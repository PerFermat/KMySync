package de.spahr.ausgaben.ui;
import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class ResponsiveMetricRowTest {
    @Test public void columnsAdaptToAvailableWidth(){
        Context c=ApplicationProvider.getApplicationContext();
        ResponsiveMetricRow row=new ResponsiveMetricRow(c,false);
        for(String value:new String[]{"12,34,56,789.00","-1,23,45,678.00","13.83%"}){
            TextView t=new TextView(c);t.setText(value);t.setTextSize(18);
            row.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        }
        row.measure(View.MeasureSpec.makeMeasureSpec(Ui.dp(c,200),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        assertEquals(LinearLayout.VERTICAL,row.getOrientation());
        row.measure(View.MeasureSpec.makeMeasureSpec(Ui.dp(c,1000),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        assertEquals(LinearLayout.HORIZONTAL,row.getOrientation());
    }
    @Test public void measuredNaturalWidthAlsoForcesStacking(){
        Context c=ApplicationProvider.getApplicationContext();
        ResponsiveMetricRow row=new ResponsiveMetricRow(c,false);
        for(int i=0;i<2;i++){
            View child=new View(c){
                @Override protected void onMeasure(int w,int h){
                    setMeasuredDimension(resolveSize(Ui.dp(c,230),w),resolveSize(Ui.dp(c,48),h));
                }
            };
            row.addView(child,new LinearLayout.LayoutParams(0,-2,1));
        }
        row.measure(View.MeasureSpec.makeMeasureSpec(Ui.dp(c,400),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        assertEquals(LinearLayout.VERTICAL,row.getOrientation());
        row.measure(View.MeasureSpec.makeMeasureSpec(Ui.dp(c,600),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        assertEquals(LinearLayout.HORIZONTAL,row.getOrientation());
    }
}
