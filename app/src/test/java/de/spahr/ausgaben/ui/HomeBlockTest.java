package de.spahr.ausgaben.ui;

import android.content.Context;
import android.view.View;
import android.view.ContextThemeWrapper;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import de.spahr.ausgaben.settings.SettingsStore;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class HomeBlockTest {
    @Test public void visibilityPreferencesPersist(){
        Context c=ApplicationProvider.getApplicationContext();
        SettingsStore settings=new SettingsStore(c);
        int old=settings.getHomeHiddenBlocks();
        try{
            settings.setHomeHiddenBlocks(21);
            assertEquals(21,new SettingsStore(c).getHomeHiddenBlocks());
            settings.setHomeHiddenBlocks(255);
            assertEquals(31,new SettingsStore(c).getHomeHiddenBlocks());
        }finally{settings.setHomeHiddenBlocks(old);}
    }
    @Test public void collapsedBodyIsNotDisplayedOrAccessible(){
        Context c=new ContextThemeWrapper(ApplicationProvider.getApplicationContext(),com.google.android.material.R.style.Theme_Material3_DayNight_NoActionBar);
        HomeBlock block=new HomeBlock(c,"Net worth",true,()->{});
        TextView figure=new TextView(c);figure.setText("12345");block.body.addView(figure);
        assertEquals(View.GONE,block.body.getVisibility());
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,block.body.getImportantForAccessibility());
        block.setCollapsed(false);
        assertEquals(View.VISIBLE,block.body.getVisibility());
        block.setCollapsed(true);
        assertEquals(View.GONE,block.body.getVisibility());
    }
}
