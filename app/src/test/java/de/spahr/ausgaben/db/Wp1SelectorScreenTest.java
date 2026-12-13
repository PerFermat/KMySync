package de.spahr.ausgaben.db;

import android.app.Dialog;
import android.content.Context;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;
import de.spahr.ausgaben.R;
import de.spahr.ausgaben.ui.FinancialInsightsActivity;
import de.spahr.ausgaben.ui.InsightsNavigation;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowDialog;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import static org.junit.Assert.*;

/** F01/F02 baseline: real Room account/group choices through the real Activity dialog,
 * actual navigation callbacks, and independently expected report filter state.
 * No personal data, transport, source writes, or production code changes.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="en-rUS")
@LooperMode(LooperMode.Mode.PAUSED)
public class Wp1SelectorScreenTest {
    private void seed() throws Exception {
        Context c=ApplicationProvider.getApplicationContext();
        ExecutorService worker=Executors.newSingleThreadExecutor();
        try {
            worker.submit(()->{
                AppDatabase db=AppDatabase.getInstance(c);
                AccountDao accounts=db.accountDao();
                AccountGroupDao groups=db.accountGroupDao();
                assertTrue("Test must use an empty disposable database",accounts.getAllOrdered().isEmpty());
                String[] names={"QC Bank","QC Deposit","QC Loan","QC Depot"};
                int[] types={2,6,5,7};
                for(int i=0;i<names.length;i++){
                    Account a=new Account(names[i]);a.currency="INR";a.kmyType=types[i];
                    accounts.insertRaw(a);
                }
                long mixed=groups.insert(new AccountGroup("QC Mixed",false));
                long bank=groups.insert(new AccountGroup("QC Bank only",false));
                for(String name:names)groups.addMember(new AccountGroupMember(mixed,accounts.getIdByName(name)));
                groups.addMember(new AccountGroupMember(bank,accounts.getIdByName("QC Bank")));
            }).get(15,TimeUnit.SECONDS);
        }finally{worker.shutdownNow();}
    }
    private static void until(BooleanSupplier condition,String message)throws Exception{
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(15);
        while(System.nanoTime()<end){
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            if(condition.getAsBoolean())return;
            Thread.sleep(20);
        }
        fail(message);
    }
    private static View findText(View view,String exact){
        if(view instanceof TextView && exact.equals(((TextView)view).getText().toString()))return view;
        if(view instanceof ViewGroup){
            ViewGroup g=(ViewGroup)view;
            for(int i=0;i<g.getChildCount();i++){
                View result=findText(g.getChildAt(i),exact);
                if(result!=null)return result;
            }
        }
        return null;
    }
    private static void navigate(FinancialInsightsActivity a,int tab){
        ViewGroup host=a.findViewById(R.id.insights_navigation_host);
        InsightsNavigation nav=(InsightsNavigation)host.getChildAt(0);
        assertTrue(nav.getChildAt(tab).performClick());
    }
    private static View filter(FinancialInsightsActivity a,String label){
        return findText(a.findViewById(R.id.insights_container),label+"  ▾");
    }
    private static AlertDialog openChoices(FinancialInsightsActivity a,String current)throws Exception{
        until(()->filter(a,current)!=null,"Missing filter: "+current);
        Dialog previous=ShadowDialog.getLatestDialog();
        assertTrue(filter(a,current).performClick());
        until(()->{
            Dialog d=ShadowDialog.getLatestDialog();
            return d!=null&&d!=previous&&d.isShowing()&&d instanceof AlertDialog;
        },"Account selector failed to open");
        AlertDialog dialog=(AlertDialog)ShadowDialog.getLatestDialog();
        assertNotNull(dialog.getListView());
        return dialog;
    }
    private static List<String> labels(AlertDialog dialog){
        ListView list=dialog.getListView();List<String> result=new ArrayList<>();
        for(int i=0;i<list.getAdapter().getCount();i++)result.add(String.valueOf(list.getAdapter().getItem(i)).trim());
        return result;
    }
    private static void select(AlertDialog dialog,String expected){
        ListView list=dialog.getListView();List<String> labels=labels(dialog);
        int index=labels.indexOf(expected);
        assertTrue("Missing option "+expected+" in "+labels,index>=0);
        assertTrue(list.performItemClick(list.getAdapter().getView(index,null,list),index,list.getAdapter().getItemId(index)));
    }
    @Test public void investmentDropdownContainsOnlyEligibleAccountsAndGroups()throws Exception{
        seed();
        ActivityController<FinancialInsightsActivity> c=Robolectric.buildActivity(FinancialInsightsActivity.class).create();
        try{
            FinancialInsightsActivity a=c.get();navigate(a,InsightsNavigation.INVESTMENTS);
            AlertDialog dialog=openChoices(a,a.getString(R.string.account_all));
            try{
                Set<String> expected=new HashSet<>(Arrays.asList(a.getString(R.string.account_all),
                    a.getString(R.string.insights_scope_group,"QC Mixed").trim(),
                    a.getString(R.string.insights_scope_account,"QC Depot").trim()));
                assertEquals("Investment selector must exclude unrelated accounts and bank-only groups",expected,new HashSet<>(labels(dialog)));
            }finally{dialog.dismiss();}
        }finally{c.destroy();}
    }
    @Test public void bankSelectionDoesNotCarryToInvestmentsAndReturnsIndependently()throws Exception{
        seed();
        ActivityController<FinancialInsightsActivity> c=Robolectric.buildActivity(FinancialInsightsActivity.class).create();
        try{
            FinancialInsightsActivity a=c.get();String all=a.getString(R.string.account_all);
            navigate(a,InsightsNavigation.ACCOUNTS);
            AlertDialog bank=openChoices(a,all);
            select(bank,a.getString(R.string.insights_scope_account,"QC Bank").trim());
            until(()->filter(a,"QC Bank")!=null,"Bank selection not displayed");
            navigate(a,InsightsNavigation.INVESTMENTS);
            assertNotNull("Investments must start independently at All, not selected bank",filter(a,all));
            AlertDialog depot=openChoices(a,all);
            select(depot,a.getString(R.string.insights_scope_account,"QC Depot").trim());
            until(()->filter(a,"QC Depot")!=null,"Depot selection not displayed");
            navigate(a,InsightsNavigation.ACCOUNTS);
            assertNotNull("Accounts must retain its own bank selection",filter(a,"QC Bank"));
            navigate(a,InsightsNavigation.INVESTMENTS);
            assertNotNull("Investments must retain its own depot selection",filter(a,"QC Depot"));
        }finally{c.destroy();}
    }

    @Test public void independentSelectionsSurviveActivityRecreation()throws Exception{
        seed();
        android.os.Bundle saved=new android.os.Bundle();
        ActivityController<FinancialInsightsActivity> first=Robolectric.buildActivity(FinancialInsightsActivity.class).create();
        try{
            FinancialInsightsActivity a=first.get();String all=a.getString(R.string.account_all);
            navigate(a,InsightsNavigation.ACCOUNTS);
            select(openChoices(a,all),a.getString(R.string.insights_scope_account,"QC Bank").trim());
            until(()->filter(a,"QC Bank")!=null,"Bank not selected");
            navigate(a,InsightsNavigation.INVESTMENTS);
            select(openChoices(a,all),a.getString(R.string.insights_scope_account,"QC Depot").trim());
            until(()->filter(a,"QC Depot")!=null,"Depot not selected");
            first.saveInstanceState(saved);
        }finally{first.destroy();}
        ActivityController<FinancialInsightsActivity> restored=Robolectric.buildActivity(FinancialInsightsActivity.class).create(saved);
        try{
            FinancialInsightsActivity a=restored.get();
            // Navigate through actual view callbacks to re-render the saved scopes.
            navigate(a,InsightsNavigation.ACCOUNTS);
            assertNotNull("Restored Accounts selection",filter(a,"QC Bank"));
            navigate(a,InsightsNavigation.INVESTMENTS);
            assertNotNull("Restored Investments selection",filter(a,"QC Depot"));
        }finally{restored.destroy();}
    }
}
