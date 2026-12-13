package de.spahr.ausgaben.ui;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.data.*;
import com.github.mikephil.charting.interfaces.datasets.ILineDataSet;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.github.mikephil.charting.formatter.ValueFormatter;
import de.spahr.ausgaben.R;
import de.spahr.ausgaben.db.*;
import de.spahr.ausgaben.reporting.*;
import de.spahr.ausgaben.settings.SettingsStore;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.*;

public final class FinancialInsightsActivity extends LocalizedActivity {
    private Repository repository;
    private SettingsStore settings;
    private LinearLayout container;
    private long groupId;
    private long accountId;
    private int request;
    private String groupName;
    // Selections belong to report pages, not the navigation container.
    private final long[] scopeGroups=new long[7],scopeAccounts=new long[7];
    private final String[] scopeNames=new String[7];
    private FinancialInsightsData data;
    private FinancialInsightsData classifiedSnapshot;
    private AssetClassification classifier;
    private InvestmentInsightsData investments;
    private boolean includeSold = true;
    private int investmentTab = 0;
    private String detailDepot,detailSecurityId;
    private int investmentListScrollY;
    private boolean restoreInvestmentScroll;
    private int accountListTab = 0;
    private final Set<String> expandedAccounts=new HashSet<>();
    private final Set<String> expandedIncomeCategories=new HashSet<>(),expandedExpenseCategories=new HashSet<>();
    private final Set<String> expandedHoldings=new HashSet<>();
    private final Map<String,String> sessionXirrExclusions=new HashMap<>();
    private String sessionExclusionSource;
    private ReportFormat.Unit unit;
    private ReportFormat.NumberStyle style;
    private ReportFormat format;
    // Dashboard, net worth report, income and expenditure report.
    private int page = 0, periodMonths = 1, periodOffset = 0;
    private boolean customPeriod;
    private long customFromDay,customToDay;
    private int treePeriodMonths=12,treePeriodOffset;
    private boolean treeCustomPeriod;
    private long treeFromDay,treeToDay;
    private final Set<String> treeSections=new HashSet<>(Arrays.asList("assets","liabilities","income","expenses"));
    private final Set<String> treeAssets=new HashSet<>(),treeLiabilities=new HashSet<>(),treeIncome=new HashSet<>(),treeExpenses=new HashSet<>();
    private boolean showIncome = false;
    private String incomeCategoryKey,expenseCategoryKey,categorySelectionSource;
    private long flowFrom, flowTo, previousFrom, previousTo;
    private MaterialToolbar toolbar;
    private InsightsNavigation navigation;
    private InvestmentInsightsData homeInvestments;
    private boolean homeInvestmentFailed;
    private boolean startupChecked;
    private int homeHidden;
    private final HomeBlock[] homeBlocks = new HomeBlock[5];
    private TextView privacyLabel;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_financial_insights);
        toolbar = findViewById(R.id.toolbar);
        toolbar.setTitle(R.string.insights_home);
        toolbar.setNavigationOnClickListener(v -> back());
        toolbar.getMenu().add(R.string.insights_transactions)
                .setOnMenuItemClickListener(item -> { open(MainActivity.class); return true; });
        toolbar.getMenu().add(R.string.report_refresh)
                .setIcon(R.drawable.ic_refresh)
                .setOnMenuItemClickListener(item->{refresh();return true;})
                .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS);
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { back(); }
        });
        toolbar.getMenu().add(R.string.insights_preferences).setIcon(R.drawable.ic_settings)
                .setOnMenuItemClickListener(item -> {preferences();return true;})
                .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS);
        toolbar.getMenu().add(R.string.report_original_settings).setOnMenuItemClickListener(item->{
            open(SettingsActivity.class);return true;
        });
        repository = new Repository(this);
        settings = new SettingsStore(this);
        container = findViewById(R.id.insights_container);
        container.setPadding(dp(10),dp(10),dp(10),dp(10));
        startupChecked=state!=null&&state.getBoolean("startupChecked");
        if (state != null) {
            page = Math.max(0,Math.min(scopeGroups.length-1,state.getInt("reportPage")));
            long[] groups=state.getLongArray("scopeGroups"),accounts=state.getLongArray("scopeAccounts");
            String[] names=state.getStringArray("scopeNames");
            if(groups!=null&&accounts!=null&&names!=null&&groups.length==accounts.length&&groups.length==names.length){
                int count=Math.min(groups.length,scopeGroups.length);
                System.arraycopy(groups,0,scopeGroups,0,count);
                System.arraycopy(accounts,0,scopeAccounts,0,count);
                System.arraycopy(names,0,scopeNames,0,count);
            }
            periodMonths = state.getInt("periodMonths", 1);
            periodOffset = state.getInt("periodOffset");
            customPeriod=state.getBoolean("customPeriod");
            customFromDay=state.getLong("customFromDay");customToDay=state.getLong("customToDay");
            treePeriodMonths=state.getInt("treePeriodMonths",12);treePeriodOffset=state.getInt("treePeriodOffset");
            treeCustomPeriod=state.getBoolean("treeCustomPeriod");
            treeFromDay=state.getLong("treeFromDay");treeToDay=state.getLong("treeToDay");
            showIncome = state.getBoolean("showIncome");
            incomeCategoryKey=state.getString("incomeCategoryKey");expenseCategoryKey=state.getString("expenseCategoryKey");
            categorySelectionSource=state.getString("categorySelectionSource");
            includeSold = state.getBoolean("includeSold", true);
            investmentTab = Math.max(0,Math.min(2,state.getInt("investmentTab",0)));
            accountListTab = Math.max(0,Math.min(2,state.getInt("accountListTab",0)));
            if(page==3){detailDepot=state.getString("detailDepot");detailSecurityId=state.getString("detailSecurityId");investmentListScrollY=state.getInt("investmentListScrollY");restoreInvestmentScroll=detailSecurityId==null;}
        }
        restoreScope();
        readPreferences();
        homeHidden=settings.getHomeHiddenBlocks();
        LinearLayout footer=findViewById(R.id.insights_navigation_host);
        navigation=new InsightsNavigation(this, this::navigate);
        footer.addView(navigation,new LinearLayout.LayoutParams(-1,-2));
        footer.setVisibility(View.VISIBLE);
    }

    private void navigate(int tab) {
        switch(tab){
            case InsightsNavigation.HOME: showPage(0); break;
            case InsightsNavigation.ACCOUNTS: showPage(4); break;
            case InsightsNavigation.ADD:
                // Use the existing editor directly; saving or cancelling returns to Home.
                clearInvestmentDetail();rememberScope();page=0;restoreScope();
                navigation.select(InsightsNavigation.HOME);
                open(BookingEditActivity.class);
                break;
            case InsightsNavigation.INVESTMENTS: showPage(3); break;
            case InsightsNavigation.REPORTS: showPage(5); break;
            default: throw new IllegalArgumentException("Unknown destination");
        }
    }

    private void back() {
        if(page==3&&detailSecurityId!=null){returnToInvestmentList();return;}
        if (page == 0) finish();
        else if(page==1||page==2||page==6)showPage(5);
        else showPage(0);
    }

    private void showPage(int target) {
        if(page==3&&target==3&&detailSecurityId!=null){returnToInvestmentList();return;}
        if(target!=3||page!=3)clearInvestmentDetail();
        rememberScope();
        page = target;
        restoreScope();
        refresh();
    }

    private void rememberScope(){
        scopeGroups[page]=groupId;scopeAccounts[page]=accountId;scopeNames[page]=groupName;
    }
    private void restoreScope(){
        groupId=scopeGroups[page];accountId=scopeAccounts[page];
        groupName=scopeNames[page]==null?getString(R.string.account_all):scopeNames[page];
    }

    @Override protected void onResume() {
        super.onResume();
        // Home now replaces the former transaction launcher, not its startup maintenance.
        de.spahr.ausgaben.settings.Currencies.refresh(this);
        de.spahr.ausgaben.settings.MoneyFormat.refresh(this);
        de.spahr.ausgaben.settings.DateFormats.refresh(this);
        de.spahr.ausgaben.receipt.ReceiptSync.syncPending(this);
        de.spahr.ausgaben.receipt.ReceiptFolderMove.run(this);
        de.spahr.ausgaben.receipt.ReceiptGc.runOncePerStart(this);
        de.spahr.ausgaben.wear.BalanceSync.publish(this);
        de.spahr.ausgaben.wear.PayeeSync.publish(this);
        de.spahr.ausgaben.widget.AusgabenWidget.refreshAll(this);
        repository.renameFavoritesGroup(getString(R.string.accounts_group_favorites));
        if(!startupChecked){
            startupChecked=true;
            repository.getAllAccountNames(names->post(()->{
                if(isFinishing()||isDestroyed())return;
                if(names==null||names.isEmpty())open(OnboardingActivity.class);
                else WhatsNew.maybeShow(this);
            }));
        }
        refresh();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("startupChecked",startupChecked);
        rememberScope();
        state.putLongArray("scopeGroups",scopeGroups.clone());
        state.putLongArray("scopeAccounts",scopeAccounts.clone());
        state.putStringArray("scopeNames",scopeNames.clone());
        state.putInt("reportPage", page);
        state.putInt("periodMonths", periodMonths);
        state.putInt("periodOffset", periodOffset);
        state.putBoolean("customPeriod",customPeriod);
        state.putLong("customFromDay",customFromDay);state.putLong("customToDay",customToDay);
        state.putInt("treePeriodMonths",treePeriodMonths);state.putInt("treePeriodOffset",treePeriodOffset);
        state.putBoolean("treeCustomPeriod",treeCustomPeriod);
        state.putLong("treeFromDay",treeFromDay);state.putLong("treeToDay",treeToDay);
        state.putBoolean("showIncome", showIncome);
        state.putString("incomeCategoryKey",incomeCategoryKey);state.putString("expenseCategoryKey",expenseCategoryKey);
        state.putString("categorySelectionSource",categorySelectionSource);
        state.putBoolean("includeSold", includeSold);
        state.putInt("investmentTab",investmentTab);
        state.putString("detailDepot",detailDepot);state.putString("detailSecurityId",detailSecurityId);
        state.putInt("investmentListScrollY",page==3&&detailSecurityId==null?scrollY():investmentListScrollY);
        state.putInt("accountListTab",accountListTab);
    }

    private void readPreferences() {
        try { unit = ReportFormat.Unit.valueOf(settings.getReportUnit()); }
        catch (RuntimeException e) { unit = ReportFormat.Unit.ACTUAL; }
        try { style = ReportFormat.NumberStyle.valueOf(settings.getReportNumberStyle()); }
        catch (RuntimeException e) { style = ReportFormat.NumberStyle.INTERNATIONAL; }
        format = new ReportFormat(unit, style);
    }

    private void refresh() {
        final int seq = ++request;
        String currentSource=FixedDepositAccountLink.sourceKey(settings.isKmySource(),settings.reportHierarchySource());
        if(!Objects.equals(sessionExclusionSource,currentSource)){sessionXirrExclusions.clear();sessionExclusionSource=currentSource;}
        if(!Objects.equals(categorySelectionSource,currentSource)){
            incomeCategoryKey=null;expenseCategoryKey=null;categorySelectionSource=currentSource;
            expandedIncomeCategories.clear();expandedExpenseCategories.clear();
        }
        // Income/expense summary is always the complete period, not a legacy account filter.
        if(page==2||page==6){groupId=0;accountId=0;groupName=getString(R.string.account_all);}
        navigation.select(page==4?InsightsNavigation.ACCOUNTS:page==3?InsightsNavigation.INVESTMENTS:
                (page==1||page==2||page==5||page==6)?InsightsNavigation.REPORTS:InsightsNavigation.HOME);
        toolbar.setNavigationIcon(page == 0 && isTaskRoot() ? null : androidx.appcompat.content.res.AppCompatResources.getDrawable(this,R.drawable.ic_back));
        final long now = System.currentTimeMillis();
        if(page==5){
            data=null;investments=null;
            toolbar.setTitle(R.string.insights_reports);
            container.removeAllViews();
            renderReportDirectory();
            applyAccentColor();
            return;
        }
        if (page == 3) {
            data = null; investments = null;
            toolbar.setTitle(detailSecurityId==null?R.string.insights_investments:R.string.insights_investment_detail);
            container.removeAllViews(); if(detailSecurityId==null)filter();
            container.addView(text(getString(R.string.insights_loading),14,false));
            repository.loadInvestmentInsights(groupId,accountId,now,sessionXirrExclusions,result -> post(() -> {
                if (seq != request) return;
                investments = result; render();
            }),error -> post(() -> {
                if (seq != request) return;
                container.removeAllViews(); if(detailSecurityId==null)filter();
                container.addView(text(getString(R.string.insights_error),14,false));
                button(container,getString(R.string.insights_retry),this::refresh);
            }));
            return;
        }
        investments = null;
        homeInvestments=null;
        homeInvestmentFailed=false;
        Calendar month = Calendar.getInstance();
        month.setTimeInMillis(now);
        month.set(Calendar.DAY_OF_MONTH, 1);
        month.set(Calendar.HOUR_OF_DAY, 0);
        month.set(Calendar.MINUTE, 0);
        month.set(Calendar.SECOND, 0);
        month.set(Calendar.MILLISECOND, 0);
        long[] dates = new long[6];
        for (int i = 0; i < 5; i++) {
            Calendar c = (Calendar) month.clone();
            c.add(Calendar.MONTH, i - 4);
            dates[i] = c.getTimeInMillis() - 1;
        }
        dates[5] = now;
        ReportPeriod period = (page==2||page==6) ? selectedFlowPeriod(now) :
                ReportPeriod.of(now, java.time.ZoneId.systemDefault(),page==0?12:1,0,
                        settings.getReportYearStart());
        flowFrom = period.from; flowTo = period.to;
        previousFrom = period.previousFrom; previousTo = period.previousTo;
        toolbar.setTitle(page == 1 ? R.string.insights_net_worth :
                page == 2 ? R.string.insights_income_expenses :
                page == 4 ? R.string.insights_accounts : page==6 ? R.string.pilot_account_tree : R.string.insights_home);
        data = null;
        container.removeAllViews();
        filter();
        container.addView(text(getString(R.string.insights_loading), 14, false));
        repository.loadFinancialInsights(groupId, accountId, now, dates, flowFrom, flowTo, previousFrom, previousTo, result -> post(() -> {
            if (seq != request) return;
            data = result;
            render();
            if(page==0&&settings.isKmySource()){
                repository.loadInvestmentInsights(groupId,accountId,now,sessionXirrExclusions,investment -> post(()->{
                    if(seq!=request||page!=0)return;
                    homeInvestments=investment;updateHomeInvestment();
                }),failure -> post(()->{
                    if(seq!=request||page!=0)return;
                    homeInvestmentFailed=true;updateHomeInvestment();
                }));
            }
        }), error -> post(() -> {
            if (seq != request) return;
            container.removeAllViews();
            filter();
            container.addView(text(getString(R.string.insights_error), 14, false));
            button(container, getString(R.string.insights_retry), this::refresh);
        }));
    }

    private String categoryKey(){return showIncome?incomeCategoryKey:expenseCategoryKey;}
    private void filter() {
        if(page==6)return;
        if(page!=2){button(container,groupName+"  ▾",this::chooseGroup);return;}
        if(data==null)return;
        CategoryReport categories=new CategoryReport(data.hierarchy,data.current,showIncome);
        String key=categoryKey(),selected=categories.pathForKey(key);
        String label=key==null?getString(R.string.report_flow_all_categories):selected==null?
            getString(R.string.report_category_unavailable):selected;
        container.addView(text(getString(R.string.report_category_filter),12,false));
        button(container,label+"  ▾",()->chooseCategory(categories));
    }
    private void chooseCategory(CategoryReport categories){
        final int seq=request;
        final boolean income=showIncome;
        final FinancialInsightsData snapshot=data;
        List<String> choices=categories.choices();
        String[] labels=new String[choices.size()+1];labels[0]=getString(R.string.report_flow_all_categories);
        String key=categoryKey();int checked=key==null?0:-1;
        for(int i=0;i<choices.size();i++){
            String path=choices.get(i);labels[i+1]=path;
            if(categories.key(path).equals(key))checked=i+1;
        }
        new MaterialAlertDialogBuilder(this).setTitle(R.string.report_category_filter)
            .setSingleChoiceItems(labels,checked,(dialog,which)->{
                dialog.dismiss();
                if(seq!=request||page!=2||income!=showIncome||snapshot!=data)return;
                String selected=which==0?null:categories.key(choices.get(which-1));
                categorySelectionSource=FixedDepositAccountLink.sourceKey(settings.isKmySource(),settings.reportHierarchySource());
                if(income){incomeCategoryKey=selected;expandedIncomeCategories.clear();}
                else{expenseCategoryKey=selected;expandedExpenseCategories.clear();}
                render();
            }).setNegativeButton(android.R.string.cancel,null).show();
    }

    private void chooseGroup() {
        final int seq=request;
        repository.loadReportSelections(page==3,choices->post(()->{
            if(seq!=request)return;
            String[] labels=new String[choices.size()];
            int checked=-1;
            for(int i=0;i<choices.size();i++){
                ReportSelection choice=choices.get(i);
                labels[i]=choice.groupId>0?getString(R.string.insights_scope_group,choice.name):
                        choice.accountId>0?getString(choice.closed?R.string.insights_scope_closed:R.string.insights_scope_account,choice.name):
                        getString(R.string.account_all);
                if(choice.accountId>0){
                    StringBuilder prefix=new StringBuilder();
                    for(int d=0;d<choice.depth;d++)prefix.append("    ");
                    if(choice.parent)prefix.append("▸ ");
                    labels[i]=prefix+labels[i];
                }
                if(choice.groupId==groupId&&choice.accountId==accountId)checked=i;
            }
            new MaterialAlertDialogBuilder(this).setTitle(R.string.insights_account_filter)
                    .setSingleChoiceItems(labels,checked,(dialog,which)->{
                        if(seq!=request){dialog.dismiss();return;}
                        ReportSelection choice=choices.get(which);
                        groupId=choice.groupId;accountId=choice.accountId;
                        groupName=which==0?getString(R.string.account_all):choice.name;
                        dialog.dismiss();refresh();
                    }).setNegativeButton(android.R.string.cancel,null).show();
        }),error->post(()->{
            if(seq==request)Toast.makeText(this,R.string.insights_error,Toast.LENGTH_LONG).show();
        }));
    }

    private void preferences() {
        LinearLayout form = vertical();
        form.setPadding(dp(20), dp(8), dp(20), dp(8));
        form.addView(text(getString(R.string.insights_unit), 14, true));
        Spinner units = spinner(new String[]{getString(R.string.insights_actual),
                getString(R.string.insights_lakh), getString(R.string.insights_million)});
        units.setSelection(unit.ordinal()); form.addView(units);
        form.addView(text(getString(R.string.insights_number_style), 14, true));
        Spinner styles = spinner(new String[]{"1,234,567.89", "1.234.567,89", "12,34,567.89", "1234567.89", "1234567,89"});
        styles.setSelection(style.ordinal()); form.addView(styles);
        form.addView(text(getString(R.string.insights_fy_start),14,true));
        String[] months = java.util.Arrays.copyOf(new java.text.DateFormatSymbols().getMonths(),12);
        Spinner yearStart = spinner(months);
        yearStart.setSelection(settings.getReportYearStart()-1); form.addView(yearStart);
        new MaterialAlertDialogBuilder(this).setTitle(R.string.insights_preferences).setView(form)
                .setPositiveButton(R.string.insights_save, (dialog, which) -> {
                    settings.setReportDisplay(ReportFormat.Unit.values()[units.getSelectedItemPosition()].name(),
                            ReportFormat.NumberStyle.values()[styles.getSelectedItemPosition()].name());
                    boolean changed = settings.getReportYearStart() != yearStart.getSelectedItemPosition()+1;
                    settings.setReportYearStart(yearStart.getSelectedItemPosition()+1);
                    readPreferences();
                    if (changed && (page==2||page==0||page==6)) { periodOffset=0;treePeriodOffset=0; refresh(); }
                    else if (data != null || investments != null) render();
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private Spinner spinner(String[] values) {
        Spinner view = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        view.setAdapter(adapter); view.setMinimumHeight(dp(48)); return view;
    }

    private void render() {
        container.removeAllViews();
        if(page==3&&investments!=null){
            if(detailSecurityId!=null){
                for(InvestmentInsightsData.SecurityRow row:investments.securities)
                    if(Objects.equals(detailDepot,row.depot)&&Objects.equals(detailSecurityId,row.securityId)){
                        toolbar.setTitle(R.string.insights_investment_detail);
                        renderInvestmentDetail(row);applyAccentColor();return;
                    }
                detailDepot=null;detailSecurityId=null;restoreInvestmentScroll=true;
                Toast.makeText(this,R.string.insights_detail_unavailable,Toast.LENGTH_SHORT).show();
            }
            toolbar.setTitle(R.string.insights_investments);
            filter();renderInvestments();applyAccentColor();
            if(restoreInvestmentScroll){restoreInvestmentScroll=false;scrollToInvestment(investmentListScrollY);}
            return;
        }
        if(page!=2||data==null)filter();
        if (data == null) return;
        String qualifier = currencyQualifier(data.currency);
        ReportTotals t = data.current;
        if (page == 1) { renderWorth(qualifier); applyAccentColor(); return; }
        if (page == 2) { renderFlows(qualifier); applyAccentColor(); return; }
        if (page == 4) { renderAccountDirectory(qualifier); applyAccentColor(); return; }
        if (page == 6) { renderAccountTree(qualifier); applyAccentColor(); return; }
        renderHome(qualifier);
        applyAccentColor();
    }

    private void renderHome(String qualifier){
        // The five approved blocks are always in this order. Only their bodies can collapse.
        container.removeAllViews();
        Arrays.fill(homeBlocks,null);
        LinearLayout controls=new LinearLayout(this);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        MaterialButton accounts=reportButton(groupName+"  ▾",this::chooseGroup);
        accounts.setSingleLine(false);accounts.setEllipsize(null);
        accounts.setTextColor(getColor(R.color.home_text));
        controls.addView(accounts,new LinearLayout.LayoutParams(0,-2,1));
        privacyLabel=text("",12,true);
        privacyLabel.setGravity(Gravity.CENTER);privacyLabel.setMinimumHeight(dp(48));
        privacyLabel.setPadding(dp(10),0,dp(4),0);
        privacyLabel.setOnClickListener(v->setHomeHidden(homeHidden==31?0:31));
        controls.addView(privacyLabel,new LinearLayout.LayoutParams(-2,-2));
        container.addView(controls,new LinearLayout.LayoutParams(-1,-2));
        ReportTotals t=data.current;
        LinearLayout worth=homeBlock(0,getString(R.string.insights_net_worth));
        worth.addView(homeText(qualifier,12,false,R.color.home_secondary));
        worth.addView(homeNumber(format.amount(t.netWorth()),28,R.color.home_text));
        LinearLayout pair=new ResponsiveMetricRow(this,stack());
        homeMetric(pair,getString(R.string.insights_assets),format.amount(t.assets()),R.color.income_green,19);
        homeMetric(pair,getString(R.string.insights_liabilities),format.amount(t.liabilities()),R.color.expense_red,19);
        worth.addView(pair);
        if(!t.balancesComplete())worth.addView(homeText(getString(R.string.home_incomplete),12,false,R.color.expense_red));
        LinearLayout allocation=homeBlock(1,getString(R.string.insights_asset_allocation));
        allocation.addView(homeText(qualifier,11,false,R.color.home_secondary));
        renderHomeAllocation(allocation,t,qualifier);
        LinearLayout trend=homeBlock(2,getString(R.string.insights_trend));
        chart(trend,84,true);
        LinearLayout flows=homeBlock(3,getString(R.string.home_fytd_cash_flow));
        flows.addView(homeText(qualifier,11,false,R.color.home_secondary));
        LinearLayout flowRow=new ResponsiveMetricRow(this,stack());
        homeMetric(flowRow,getString(R.string.budget_income_header),format.amount(t.income()),R.color.income_green,16);
        homeMetric(flowRow,getString(R.string.budget_expense_header),format.amount(t.expenses()),R.color.expense_red,16);
        homeMetric(flowRow,getString(R.string.insights_surplus),format.amount(t.surplus()),t.surplus()>=0?R.color.income_green:R.color.expense_red,16);
        flows.addView(flowRow);
        if(!t.flowsComplete())flows.addView(homeText(getString(R.string.home_incomplete),12,false,R.color.expense_red));
        homeBlock(4,getString(R.string.insights_investments));
        updateHomeInvestment();
        setHomeHidden(homeHidden);
    }

    private LinearLayout homeBlock(int index,String title){
        HomeBlock block=new HomeBlock(this,title,(homeHidden&(1<<index))!=0,()->setHomeHidden(homeHidden^(1<<index)));
        homeBlocks[index]=block;
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.bottomMargin=dp(8);container.addView(block,lp);
        return block.body;
    }

    private void setHomeHidden(int mask){
        homeHidden=mask&31;settings.setHomeHiddenBlocks(homeHidden);
        for(int i=0;i<homeBlocks.length;i++)if(homeBlocks[i]!=null)homeBlocks[i].setCollapsed((homeHidden&(1<<i))!=0);
        if(privacyLabel!=null){
            privacyLabel.setText(homeHidden==31?R.string.home_show_all:R.string.home_hide_all);
            privacyLabel.setTextColor(getColor(R.color.home_accent));
            privacyLabel.setContentDescription(privacyLabel.getText());
        }
    }

    private void renderHomeAllocation(LinearLayout parent,ReportTotals t,String qualifier){
        long[] totals=new long[4];
        for(Map.Entry<String,Long> entry:t.balanceRows().entrySet())if(entry.getValue()>0)
            totals[assetClass(entry.getKey())]=Math.addExact(totals[assetClass(entry.getKey())],entry.getValue());
        int[] colors={0xff569fdc,0xff66bb8c,0xffdfb65a,0xffa0a9be};
        LinearLayout row=new LinearLayout(this);row.setOrientation(stack()?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ArrayList<PieEntry> entries=new ArrayList<>();ArrayList<Integer> palette=new ArrayList<>();
        for(int i=0;i<4;i++)if(totals[i]>0){entries.add(new PieEntry((float)(totals[i]/(double)t.assets()*100)));palette.add(colors[i]);}
        if(!entries.isEmpty()){
            com.github.mikephil.charting.charts.PieChart pie=new com.github.mikephil.charting.charts.PieChart(this);
            PieDataSet set=new PieDataSet(entries,"");set.setColors(palette);set.setDrawValues(false);
            pie.setData(new PieData(set));pie.getLegend().setEnabled(false);pie.getDescription().setEnabled(false);
            pie.setDrawEntryLabels(false);pie.setHoleRadius(64f);pie.setTransparentCircleRadius(64f);
            pie.setHoleColor(getColor(R.color.home_card));pie.setTouchEnabled(false);
            pie.setDrawCenterText(false);
            pie.setExtraOffsets(0,0,0,0);
            row.addView(pie,new LinearLayout.LayoutParams(stack()?-1:dp(116),dp(116)));
        }
        LinearLayout legend=vertical();String[] names=assetClasses();
        for(int i=0;i<4;i++){
            LinearLayout item=new LinearLayout(this);item.setGravity(Gravity.CENTER_VERTICAL);
            View dot=new View(this);android.graphics.drawable.GradientDrawable fill=new android.graphics.drawable.GradientDrawable();
            fill.setShape(android.graphics.drawable.GradientDrawable.OVAL);fill.setColor(colors[i]);dot.setBackground(fill);
            LinearLayout.LayoutParams marker=new LinearLayout.LayoutParams(dp(7),dp(7));marker.rightMargin=dp(5);item.addView(dot,marker);
            TextView label=homeText(names[i],11,false,R.color.home_text);
            item.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            TextView share=homeText(t.assets()>0?format.share(totals[i],t.assets())+"%":"—",11,true,R.color.home_text);
            share.setSingleLine(true);share.setGravity(Gravity.END);
            item.addView(share,new LinearLayout.LayoutParams(-2,-2));legend.addView(item);
        }
        row.addView(legend,row.getOrientation()==LinearLayout.HORIZONTAL?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2));
        parent.addView(homeText(getString(R.string.insights_assets)+": "+format.amount(t.assets()),13,true,R.color.home_text));
        parent.addView(row);
        if(!t.balancesComplete())parent.addView(homeText(getString(R.string.home_incomplete),12,false,R.color.expense_red));
    }

    private void updateHomeInvestment(){
        if(page!=0||homeBlocks[4]==null)return;
        LinearLayout body=homeBlocks[4].body;body.removeAllViews();
        if(homeInvestments==null){
            body.addView(homeText(getString(!settings.isKmySource()?R.string.insights_no_depots:
                    homeInvestmentFailed?R.string.insights_error:R.string.insights_loading),12,false,R.color.home_secondary));
            return;
        }
        InvestmentInsightsData.Metrics m=homeInvestments.portfolio;
        body.addView(homeText(currencyQualifier(homeInvestments.currency),11,false,R.color.home_secondary));
        LinearLayout row=new ResponsiveMetricRow(this,stack());
        homeMetric(row,getString(R.string.insights_investment_value),format.amount(m.value),R.color.home_text,19);
        boolean flagged=xirrFlagged(m);
        String rate=rateText(m,true);
        LinearLayout xirr=homeMetric(row,"XIRR",rate,flagged?R.color.home_accent:
                m.xirr.rate!=null&&m.xirr.rate<0?R.color.expense_red:R.color.income_green,flagged?14:19);
        if(flagged){
            xirr.setMinimumHeight(dp(48));xirr.setFocusable(true);
            xirr.setContentDescription(getString(R.string.xirr_open_reason));
            xirr.setOnClickListener(v->showXirrReason(m));
        }
        body.addView(row);
        if(!m.complete())body.addView(homeText(getString(R.string.home_incomplete),12,false,R.color.expense_red));
        addSelectedXirr(body,homeInvestments,false);
    }

    private LinearLayout homeMetric(LinearLayout parent,String label,String number,int color,int size){
        LinearLayout cell=vertical();
        cell.addView(homeText(label,11,false,R.color.home_secondary));
        cell.addView(homeNumber(number,size,color));
        LinearLayout.LayoutParams lp=parent.getOrientation()==LinearLayout.HORIZONTAL?
                new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2);
        lp.rightMargin=dp(3);parent.addView(cell,lp);
        return cell;
    }

    private TextView homeText(String value,int size,boolean bold,int color){
        TextView v=text(value,size,bold);v.setPadding(0,dp(2),0,dp(2));v.setTextColor(getColor(color));return v;
    }

    private TextView homeNumber(String value,int size,int color){
        TextView v=homeText(value,size,true,color);
        // Prefer a complete value; unusually long amounts may wrap, rather than clip.
        v.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
        v.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        v.setFontFeatureSettings("tnum");
        return v;
    }

    private void renderAccountDirectory(String qualifier){
        ReportTotals totals=data.current;
        LinearLayout summary=card();
        summary.addView(text(qualifier,12,false));
        pair(summary,getString(R.string.insights_assets),totals.assets(),
                getString(R.string.insights_liabilities),totals.liabilities());
        if(!totals.balancesComplete())warning(summary,R.string.insights_partial,totals.balanceIssues());
        buttonPair(summary,getString(R.string.insights_transactions),()->open(MainActivity.class),
                getString(R.string.insights_existing_accounts),()->open(BalanceActivity.class));
        String selectedFdAccount=null;
        if(accountId>0)for(Map.Entry<String,Long> e:data.accountIds.entrySet())
            if(e.getValue()==accountId&&fdEligible(e.getKey())){selectedFdAccount=e.getKey();break;}
        final String fdAccount=selectedFdAccount;
        button(summary,getString(fdAccount==null?R.string.fd_title:R.string.fd_manage_details),()->openFd(fdAccount));
        LinearLayout list=card();
        LinearLayout tabs=new LinearLayout(this);
        tabs.setOrientation(stack()?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        int[] names={R.string.account_all,R.string.report_assets_short,R.string.report_liabilities_short};
        for(int i=0;i<names.length;i++){
            final int selected=i;
            MaterialButton tab=reportButton(getString(names[i])+(i==accountListTab?" ✓":""),()->{accountListTab=selected;render();});
            tab.setTextSize(12);tab.setPadding(dp(2),0,dp(2),0);
            tab.setSelected(i==accountListTab);
            tabs.addView(tab,tabs.getOrientation()==LinearLayout.HORIZONTAL?
                    new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2));
        }
        list.addView(tabs);
        ArrayList<String[]> rows=new ArrayList<>();
        ArrayList<Runnable> actions=new ArrayList<>();
        if(!data.missingDescendants.isEmpty()){
            TextView warning=text(getString(R.string.insights_unimported_subaccounts,data.missingDescendants.size()),12,false);
            list.addView(warning);
        }
        for(AccountHierarchy.Row r:data.hierarchy.rows(data.scopedAccounts,totals.balanceRows(),expandedAccounts,accountListTab)){
            StringBuilder label=new StringBuilder();
            for(int d=0;d<r.depth;d++)label.append("    ");
            if(r.parent)label.append(r.expanded?"▾ ":"▸ ");
            label.append(r.name);
            boolean fdLeaf=!r.parent&&fdEligible(r.name)&&assetClass(r.name)==2;
            if(fdLeaf)label.append(" ›");
            rows.add(new String[]{label.toString(),format.amount(r.cents)});
            actions.add(r.parent?()->{if(!expandedAccounts.add(r.name))expandedAccounts.remove(r.name);render();}:fdLeaf?()->openFd(r.name):null);
            // Parent remains the subtotal. A nonzero own balance is a separate detail,
            // never another contribution to the atomic grand total.
            if(r.expanded&&r.ownCents!=0){
                StringBuilder ownLabel=new StringBuilder();
                for(int d=0;d<=r.depth;d++)ownLabel.append("    ");
                ownLabel.append(getString(R.string.insights_own_balance));
                rows.add(new String[]{ownLabel.toString(),format.amount(r.ownCents)});
                actions.add(null);
            }
        }
        long total=accountListTab==1?totals.assets():accountListTab==2?totals.liabilities():totals.netWorth();
        int title=accountListTab==1?R.string.insights_assets:accountListTab==2?R.string.insights_liabilities:R.string.insights_net_worth;
        table(list,new String[]{getString(R.string.insights_accounts),heading()},rows,actions,
                new String[]{getString(title),format.amount(total)},null);
        button(list,getString(R.string.report_classification),this::chooseAssetClassAccount);
    }

    private boolean fdEligible(String name){
        int type=data.accountTypes.getOrDefault(name,0);
        if(!data.accountIds.containsKey(name)||type==7||Account.isLiabilityType(type)
                ||assetClass(name)!=AssetClassification.FD)return false;
        // A parent remains a report group even when a child is outside the selected scope.
        for(String child:data.hierarchy.idsByLabel.keySet())
            if(data.hierarchy.isDescendant(child,name))return false;
        return true;
    }
    private void openFd(String account){
        Intent intent=new Intent(this,FixedDepositActivity.class);
        if(account!=null)intent.putExtra(FixedDepositActivity.EXTRA_ACCOUNT,account);
        startActivity(intent);
    }

    // Display-only: consume the existing reporting snapshot, never write or recalculate ledger values.
    private void renderAccountTree(String qualifier){
        ReportTotals totals=data.current;
        LinearLayout period=card();
        period.addView(text(getString(R.string.insights_as_of,DateFormat.getDateInstance()
                .format(new Date(data.dates[data.dates.length-1])),qualifier),12,false));
        period.addView(text(getString(R.string.pilot_tree_flow_period),14,true));
        addFlowPeriodSelector(period);
        LinearLayout list=card();
        CategoryReport income=new CategoryReport(data.hierarchy,totals,true);
        CategoryReport expenses=new CategoryReport(data.hierarchy,totals,false);
        Map<String,Long> balances=AccountTreePresentation.displayBalances(data.scopedAccounts,totals);
        Set<String> missing=AccountTreePresentation.unavailableAccounts(data.scopedAccounts,balances);
        buttonPair(list,getString(R.string.pilot_expand_all),()->{
            treeSections.addAll(Arrays.asList("assets","liabilities","income","expenses"));
            treeAssets.addAll(data.hierarchy.idsByLabel.keySet());treeAssets.addAll(balances.keySet());
            treeLiabilities.addAll(treeAssets);
            treeIncome.addAll(income.choices());treeExpenses.addAll(expenses.choices());render();
        },getString(R.string.pilot_collapse_all),()->{
            treeSections.clear();treeAssets.clear();treeLiabilities.clear();treeIncome.clear();treeExpenses.clear();render();
        });
        if(!totals.balancesComplete())warning(list,R.string.insights_partial,totals.balanceIssues());
        if(!totals.flowsComplete())warning(list,R.string.insights_flow_partial,totals.flowIssues());
        List<String[]> rows=new ArrayList<>();
        List<Runnable> actions=new ArrayList<>();
        List<Boolean> strong=new ArrayList<>();
        appendTreeSection(rows,actions,strong,"assets",getString(R.string.insights_assets),totals.assets(),
                data.hierarchy.rows(data.scopedAccounts,balances,treeAssets,1),treeAssets,null);
        appendTreeSection(rows,actions,strong,"liabilities",getString(R.string.insights_liabilities),totals.liabilities(),
                data.hierarchy.rows(data.scopedAccounts,balances,treeLiabilities,2),treeLiabilities,null);
        appendTreeSection(rows,actions,strong,"income",getString(R.string.budget_income_header),totals.income(),
                income.rows(treeIncome),treeIncome,income);
        appendTreeSection(rows,actions,strong,"expenses",getString(R.string.budget_expense_header),totals.expenses(),
                expenses.rows(treeExpenses),treeExpenses,expenses);
        if(!missing.isEmpty()){
            rows.add(new String[]{getString(R.string.pilot_unavailable_balances),"—"});actions.add(null);strong.add(true);
            for(String name:missing){rows.add(new String[]{"    "+name,"—"});actions.add(null);strong.add(false);}
        }
        // Measure all headings and cells at the actual font scale. Intentional horizontal
        // scrolling only when necessary; do not wrap, ellipsize or clip monetary values.
        String[] headers={getString(R.string.insights_accounts),heading()};
        int[] widths={Math.max(dp(90),numericCellWidth(headers[0],true)),Math.max(dp(50),numericCellWidth(headers[1],true))};
        for(int i=0;i<rows.size();i++)for(int c=0;c<2;c++)
            widths[c]=Math.max(widths[c],numericCellWidth(rows.get(i)[c],strong.get(i)));
        HorizontalScrollView scroll=new HorizontalScrollView(this);
        scroll.setFillViewport(true);scroll.setHorizontalScrollBarEnabled(true);
        LinearLayout grid=vertical();
        scroll.addView(grid,new android.widget.FrameLayout.LayoutParams(widths[0]+widths[1],-2));
        tableRow(grid,headers,widths,true,null,0);
        for(int i=0;i<rows.size();i++)tableRow(grid,rows.get(i),widths,strong.get(i),actions.get(i),0);
        list.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
    }

    private void appendTreeSection(List<String[]> rows,List<Runnable> actions,List<Boolean> strong,
                                   String key,String title,long total,List<AccountHierarchy.Row> children,
                                   Set<String> expanded,CategoryReport category){
        boolean open=treeSections.contains(key);
        rows.add(new String[]{(open?"▾ ":"▸ ")+title,format.amount(total)});
        actions.add(()->{if(!treeSections.add(key))treeSections.remove(key);render();});strong.add(true);
        if(!open)return;
        for(AccountHierarchy.Row r:children){
            StringBuilder prefix=new StringBuilder("    ");
            for(int d=0;d<r.depth;d++)prefix.append("    ");
            String name=category==null?r.name:category.label(r.name);
            rows.add(new String[]{prefix.toString()+(r.parent?(r.expanded?"▾ ":"▸ "):"")+name,format.amount(r.cents)});
            actions.add(r.parent?()->{if(!expanded.add(r.name))expanded.remove(r.name);render();}:null);
            strong.add(r.parent);
            if(r.expanded&&r.ownCents!=0){
                rows.add(new String[]{prefix+"    "+getString(R.string.insights_own_balance),format.amount(r.ownCents)});
                actions.add(null);strong.add(false);
            }
        }
    }

    private void renderReportDirectory(){
        LinearLayout financial=card();
        button(financial,getString(R.string.insights_net_worth),()->showPage(1));
        button(financial,getString(R.string.insights_income_expenses),()->showPage(2));
        button(financial,getString(R.string.pilot_account_tree),()->showPage(6));
        button(financial,getString(R.string.action_budget),()->open(BudgetActivity.class));
        if(settings.isKmySource())button(financial,getString(R.string.action_scheduled),()->open(ScheduledActivity.class));
        button(financial,getString(R.string.fd_title),()->open(FixedDepositActivity.class));
    }

    private String currencyQualifier(String currency){
        return ReportCurrency.label(currency)+(unit==ReportFormat.Unit.LAKH?" "+getString(R.string.insights_lakh):
                unit==ReportFormat.Unit.MILLION?" "+getString(R.string.insights_million):"");
    }
    private String heading() {
        String c = page == 3 && investments != null ? investments.currency : data.currency;
        return format.amountHeading(getString(R.string.insights_amount), ReportCurrency.label(c),
                getString(R.string.insights_lakh), getString(R.string.insights_million));
    }

    private String[] assetClasses() {
        return new String[]{getString(R.string.insights_bank_cash), getString(R.string.insights_investments),
                getString(R.string.insights_fixed_deposits), getString(R.string.insights_other_assets)};
    }

    private AssetClassification classifier(){
        if(classifier==null||classifiedSnapshot!=data){
            classifier=new AssetClassification(data.accountIds,data.accountTypes,data.hierarchy);
            classifiedSnapshot=data;
        }
        return classifier;
    }
    private int automaticAssetClass(String account){
        return classifier().resolve(account,id->settings.getReportAssetClass(id,-1),false);
    }
    private int assetClass(String account) {
        return classifier().resolve(account,id->settings.getReportAssetClass(id,-1),true);
    }

    private void renderWorth(String qualifier) {
        ReportTotals t = data.current;
        LinearLayout summary = card();
        summary.addView(text(getString(R.string.insights_as_of, DateFormat.getDateInstance()
                .format(new Date(data.dates[data.dates.length-1])), qualifier), 12, false));
        amount(summary, t.netWorth(), 28, true, Gravity.START);
        pair(summary, getString(R.string.insights_assets), t.assets(), getString(R.string.insights_liabilities), t.liabilities());
        if (!t.balancesComplete()) warning(summary, R.string.insights_partial, t.balanceIssues());
        LinearLayout allocation = card();
        allocation.addView(text(getString(R.string.insights_asset_allocation), 16, true));
        long[] totals = new long[4];
        Map<String, Long> rows = t.balanceRows();
        for (Map.Entry<String, Long> e : rows.entrySet()) if (e.getValue() > 0)
            totals[assetClass(e.getKey())] = Math.addExact(totals[assetClass(e.getKey())], e.getValue());
        int[] colors = {0xff569fdc,0xff66bb8c,0xffdfb65a,0xffa0a9be};
        ArrayList<PieEntry> entries = new ArrayList<>();
        ArrayList<Integer> palette = new ArrayList<>();
        for (int i=0;i<4;i++) if (totals[i]>0) {
            entries.add(new PieEntry((float)(totals[i]/(double)t.assets()*100))); palette.add(colors[i]);
        }
        if (!entries.isEmpty()) {
            com.github.mikephil.charting.charts.PieChart pie = new com.github.mikephil.charting.charts.PieChart(this);
            PieDataSet set = new PieDataSet(entries,""); set.setColors(palette); set.setDrawValues(false);
            pie.setData(new PieData(set)); pie.getLegend().setEnabled(false); pie.getDescription().setEnabled(false);
            pie.setDrawEntryLabels(false); pie.setHoleRadius(66f); pie.setTransparentCircleRadius(66f);
            android.util.TypedValue color = new android.util.TypedValue();
            getTheme().resolveAttribute(com.google.android.material.R.attr.colorSurface, color, true);
            pie.setHoleColor(color.data); pie.setTouchEnabled(false);
            parentChart(allocation, pie);
        }
        ArrayList<String[]> list = new ArrayList<>();
        ArrayList<Runnable> clicks = new ArrayList<>();
        String[] names = assetClasses();
        for (int i=0;i<4;i++) {
            final int cls=i;
            list.add(new String[]{names[i],format.amount(totals[i]),format.share(totals[i],t.assets())});
            clicks.add(() -> assetDetail(cls, rows));
        }
        table(allocation, new String[]{getString(R.string.insights_asset_class),heading(),getString(R.string.insights_share)},
                list, clicks, new String[]{getString(R.string.insights_assets),format.amount(t.assets()),format.share(t.assets(),t.assets())}, colors);
        button(allocation,getString(R.string.report_classification),this::chooseAssetClassAccount);
        LinearLayout liability = card();
        liability.addView(text(getString(R.string.insights_liabilities),16,true));
        ArrayList<String[]> debts = new ArrayList<>();
        for (Map.Entry<String,Long> e:rows.entrySet()) if(e.getValue()<0)
            debts.add(new String[]{e.getKey(),format.amount(Math.negateExact(e.getValue()))});
        table(liability,new String[]{getString(R.string.insights_accounts),heading()},debts,null,
                new String[]{getString(R.string.insights_liabilities),format.amount(t.liabilities())},null);
        LinearLayout trend=card();
        trend.addView(text(getString(R.string.insights_trend),16,true));
        trend.addView(text(qualifier,12,false)); chart(trend);
        trend.addView(text(getString(R.string.insights_price_note),12,false));
    }

    private void parentChart(LinearLayout parent, View chart) {
        parent.addView(chart,new LinearLayout.LayoutParams(-1,dp(132)));
        chart.invalidate();
    }

    private void assetDetail(int cls, Map<String,Long> rows) {
        LinearLayout content=vertical();
        content.setPadding(dp(16),dp(8),dp(16),dp(8));
        ArrayList<String[]> detail=new ArrayList<>();
        ArrayList<Runnable> clicks=new ArrayList<>();
        final AlertDialog[] dialogRef=new AlertDialog[1];
        for (Map.Entry<String,Long> e:rows.entrySet()) if(e.getValue()>0 && assetClass(e.getKey())==cls) {
            String account=e.getKey();
            detail.add(new String[]{account,format.amount(e.getValue())});
            clicks.add(() -> {if(dialogRef[0]!=null)dialogRef[0].dismiss();reclassify(account);});
        }
        content.addView(text(getString(R.string.insights_reclassify_hint),12,false));
        table(content,new String[]{getString(R.string.insights_accounts),heading()},detail,clicks,null,null);
        dialogRef[0]=showDetail(assetClasses()[cls],content);
    }

    private void chooseAssetClassAccount(){
        // Reporting preferences only. Include zero-balance accounts and accounts outside the current report filter.
        ArrayList<String> accounts=new ArrayList<>();
        for(String account:data.accountIds.keySet()){
            int type=data.accountTypes.getOrDefault(account,0);
            if(AssetClassification.canClassify(type))accounts.add(account);
        }
        accounts.sort(String.CASE_INSENSITIVE_ORDER);
        String[] labels=new String[accounts.size()];
        for(int i=0;i<labels.length;i++)labels[i]=accounts.get(i)+" — "+assetClasses()[assetClass(accounts.get(i))];
        new MaterialAlertDialogBuilder(this).setTitle(R.string.report_classification)
                .setItems(labels,(dialog,which)->reclassify(accounts.get(which)))
                .setNegativeButton(android.R.string.cancel,null).show();
    }

    private void reclassify(String account) {
        Long id=data.accountIds.get(account);
        if (id==null || id<=0 || !AssetClassification.canClassify(data.accountTypes.getOrDefault(account,0))) return;
        String[] names=assetClasses();
        String[] choices=Arrays.copyOf(names,names.length+1);
        choices[names.length]=getString(R.string.report_class_automatic,names[automaticAssetClass(account)]);
        int saved=settings.getReportAssetClass(id,-1);
        int selected=saved>=0&&saved<names.length?saved:names.length;
        new MaterialAlertDialogBuilder(this).setTitle(account).setSingleChoiceItems(choices,selected,
                (dialog,which)->{
                    if(which==names.length)settings.clearReportAssetClass(id);else settings.setReportAssetClass(id,which);
                    dialog.dismiss();render();
                }).setNegativeButton(android.R.string.cancel,null).show();
    }

    private ReportPeriod selectedFlowPeriod(long now){
        java.time.ZoneId zone=java.time.ZoneId.systemDefault();
        if(activeCustom()){
            java.time.LocalDate from=java.time.LocalDate.ofEpochDay(page==6?treeFromDay:customFromDay);
            java.time.LocalDate to=java.time.LocalDate.ofEpochDay(page==6?treeToDay:customToDay);
            java.time.LocalDate today=java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
            if(!from.isAfter(to)&&!to.isAfter(today))
                return ReportPeriod.custom(now,zone,from,to);
            // A restored selection may be invalid after the device date changes.
            if(page==6){treeCustomPeriod=false;treePeriodOffset=0;}else{customPeriod=false;periodOffset=0;}
        }
        return ReportPeriod.of(now,zone,activeMonths(),activeOffset(),settings.getReportYearStart());
    }

    private boolean activeCustom(){return page==6?treeCustomPeriod:customPeriod;}
    private int activeMonths(){return page==6?treePeriodMonths:periodMonths;}
    private int activeOffset(){return page==6?treePeriodOffset:periodOffset;}
    private void movePeriod(int delta){if(page==6)treePeriodOffset+=delta;else periodOffset+=delta;refresh();}

    private void addFlowPeriodSelector(LinearLayout period){
        Spinner span=spinner(new String[]{getString(R.string.insights_month),getString(R.string.insights_quarter),
                getString(R.string.insights_financial_year),getString(R.string.pilot_custom_date_range)});
        final int selected=activeCustom()?3:activeMonths()==1?0:activeMonths()==3?1:2;
        final int seq=request;
        span.setSelection(selected);
        span.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(android.widget.AdapterView<?> p){}
            public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){
                if(seq!=request||pos==selected||!span.isAttachedToWindow())return;
                if(pos==3){chooseCustomPeriod();return;}
                int m=pos==0?1:pos==1?3:12;
                if(page==6){treeCustomPeriod=false;treePeriodMonths=m;treePeriodOffset=0;}
                else{customPeriod=false;periodMonths=m;periodOffset=0;}
                refresh();
            }
        });
        period.addView(span);
        DateFormat df=DateFormat.getDateInstance(DateFormat.MEDIUM);
        if(activeCustom()){
            period.addView(text(getString(R.string.filter_date_from),12,false));
            period.addView(text(df.format(new Date(flowFrom)),14,true));
            period.addView(text(getString(R.string.filter_date_to),12,false));
            period.addView(text(df.format(new Date(flowTo)),14,true));
            period.addView(reportButton(getString(R.string.pilot_edit_date_range),this::chooseCustomPeriod));
        }else{
            period.addView(text(df.format(new Date(flowFrom))+" – "+df.format(new Date(flowTo)),14,true));
            LinearLayout nav=new LinearLayout(this);
            MaterialButton prev=reportButton("‹",()->movePeriod(-1));
            MaterialButton next=reportButton("›",()->{if(activeOffset()<0)movePeriod(1);});
            next.setEnabled(activeOffset()<0);
            nav.addView(prev,new LinearLayout.LayoutParams(0,-2,1));
            nav.addView(next,new LinearLayout.LayoutParams(0,-2,1));
            period.addView(nav);
        }
    }

    private void chooseCustomPeriod(){
        final int seq=request;
        final java.time.ZoneId zone=java.time.ZoneId.systemDefault();
        final java.time.LocalDate today=java.time.LocalDate.now(zone);
        final java.time.LocalDate[] dates={
                java.time.Instant.ofEpochMilli(flowFrom).atZone(zone).toLocalDate(),
                java.time.Instant.ofEpochMilli(flowTo).atZone(zone).toLocalDate()};
        final LinearLayout form=vertical();
        form.setPadding(dp(20),dp(8),dp(20),dp(8));
        final java.time.format.DateTimeFormatter fmt=java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM);
        MaterialButton from=reportButton(dates[0].format(fmt),()->{});
        MaterialButton to=reportButton(dates[1].format(fmt),()->{});
        form.addView(text(getString(R.string.filter_date_from),12,false));form.addView(from);
        form.addView(text(getString(R.string.filter_date_to),12,false));form.addView(to);
        final AlertDialog dialog=new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.pilot_custom_date_range).setView(form)
                .setPositiveButton(R.string.pilot_apply_date_range,null)
                .setNegativeButton(android.R.string.cancel,null).create();
        final Runnable validate=()->{
            from.setText(dates[0].format(fmt));to.setText(dates[1].format(fmt));
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!dates[0].isAfter(dates[1])&&!dates[1].isAfter(today));
        };
        from.setOnClickListener(v->pickReportDate(dates,0,today,zone,validate));
        to.setOnClickListener(v->pickReportDate(dates,1,today,zone,validate));
        dialog.setOnDismissListener(d->{if(seq==request&&!isFinishing()&&!isDestroyed())render();});
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(seq!=request||dates[0].isAfter(dates[1])||dates[1].isAfter(today))return;
            if(page==6){treeFromDay=dates[0].toEpochDay();treeToDay=dates[1].toEpochDay();treeCustomPeriod=true;treePeriodOffset=0;}
            else{customFromDay=dates[0].toEpochDay();customToDay=dates[1].toEpochDay();customPeriod=true;periodOffset=0;}
            refresh();dialog.dismiss();
        });
        validate.run();
    }

    private void pickReportDate(java.time.LocalDate[] dates,int index,java.time.LocalDate today,
                                java.time.ZoneId zone,Runnable changed){
        java.time.LocalDate selected=dates[index];
        android.app.DatePickerDialog picker=new android.app.DatePickerDialog(this,(view,y,m,d)->{
            dates[index]=java.time.LocalDate.of(y,m+1,d);changed.run();
        },selected.getYear(),selected.getMonthValue()-1,selected.getDayOfMonth());
        picker.getDatePicker().setMaxDate(today.atStartOfDay(zone).toInstant().toEpochMilli());
        picker.show();
    }

    private void renderFlows(String qualifier) {
        LinearLayout period=card();
        addFlowPeriodSelector(period);
        DateFormat df=DateFormat.getDateInstance(DateFormat.MEDIUM);
        ReportTotals t=data.current,p=data.previous;
        buttonPair(period,getString(R.string.budget_expense_header)+(showIncome?"":" ✓"),()->{showIncome=false;render();},
                getString(R.string.budget_income_header)+(showIncome?" ✓":""),()->{showIncome=true;render();});
        filter();
        CategoryReport available=new CategoryReport(data.hierarchy,t,showIncome);
        String key=categoryKey(),selected=available.pathForKey(key);
        LinearLayout selection=card();
        if(key!=null&&selected==null){
            selection.addView(text(getString(R.string.report_category_unavailable),14,true));
            renderOverallFlows(qualifier,df,t,p);
            return;
        }
        CategoryReport report=selected==null?available:new CategoryReport(data.hierarchy,t,showIncome,selected);
        CategoryReport prior=new CategoryReport(data.hierarchy,p,showIncome,selected);
        selection.addView(text(selected==null?getString(R.string.report_flow_all_categories)+" · "+
                getString(showIncome?R.string.budget_income_header:R.string.budget_expense_header):
                getString(R.string.report_flow_selected_category)+" · "+selected,14,true));
        selection.addView(text(getString(R.string.insights_current)+" · "+qualifier,12,false));
        amount(selection,report.total(),26,true,Gravity.START);
        selection.addView(text(df.format(new Date(previousFrom))+" – "+df.format(new Date(previousTo)),12,false));
        long change=Math.subtractExact(report.total(),prior.total());
        boolean comparisonComplete=t.flowsComplete()&&p.flowsComplete();
        if(comparisonComplete){
            pair(selection,getString(R.string.insights_previous),prior.total(),getString(R.string.insights_change),change);
            if(prior.total()>0)selection.addView(text(getString(R.string.report_flow_percentage_change,
                    format.percentage(change/(double)prior.total())),13,false));
        }else{
            pair(selection,getString(R.string.insights_previous),prior.total(),null,0);
            selection.addView(text(getString(R.string.insights_change)+": —",13,false));
            if(!t.flowsComplete())warning(selection,R.string.insights_flow_partial,t.flowIssues());
            if(!p.flowsComplete())warning(selection,R.string.insights_flow_partial,p.flowIssues());
        }
        selection.addView(text(getString(R.string.report_flow_overall_below),12,false));
        LinearLayout categories=card();
        categories.addView(text(getString(R.string.report_flow_category_breakdown),16,true));
        Set<String> expanded=showIncome?expandedIncomeCategories:expandedExpenseCategories;
        ArrayList<AccountHierarchy.Row> roots=new ArrayList<>(report.rows(Collections.emptySet()));
        roots.sort((a,b)->Long.compare(b.cents,a.cents));
        ArrayList<String[]> catRows=new ArrayList<>();
        ArrayList<Runnable> catClicks=new ArrayList<>();
        long total=report.total();
        // Charts show mutually exclusive root subtotals, not both parent and child.
        long chartMax=0;
        for(AccountHierarchy.Row root:roots)chartMax=Math.max(chartMax,root.cents);
        if(chartMax>0){
            int shown=0;
            for(AccountHierarchy.Row root:roots){
                if(root.cents<=0||shown++>=5)break;
                TextView label=text(report.label(root.name)+" · "+format.amount(root.cents),13,false);
                label.setOnClickListener(v->categoryDetail(report,root.name,true));categories.addView(label);
                ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
                bar.setMax(1000);bar.setProgress((int)Math.round(root.cents/(double)chartMax*1000));
                bar.setProgressTintList(android.content.res.ColorStateList.valueOf(getColor(showIncome?R.color.income_green:R.color.expense_red)));
                bar.setOnClickListener(v->categoryDetail(report,root.name,true));
                categories.addView(bar,new LinearLayout.LayoutParams(-1,dp(8)));
            }
            categories.addView(text(heading(),12,false));
        }
        for(AccountHierarchy.Row r:report.rows(expanded)){
            StringBuilder indent=new StringBuilder();
            for(int i=0;i<r.depth;i++)indent.append("    ");
            String label=indent.toString()+(r.parent?(r.expanded?"▾ ":"▸ "):"")+report.label(r.name);
            catRows.add(new String[]{label,format.amount(r.cents),format.share(r.cents,total)});
            catClicks.add(r.parent?()->{if(!expanded.add(r.name))expanded.remove(r.name);render();}
                :()->categoryDetail(report,r.name,false));
            if(r.expanded&&report.hasOwnTransactions(r.name)){
                catRows.add(new String[]{indent+"    "+getString(R.string.report_category_own_transactions),
                    format.amount(r.ownCents),format.share(r.ownCents,total)});
                catClicks.add(()->categoryDetail(report,r.name,false));
            }
        }
        table(categories,new String[]{getString(R.string.insights_category),heading(),getString(R.string.insights_share)},catRows,catClicks,
                new String[]{getString(selected!=null?R.string.report_category_selected_total:showIncome?R.string.budget_income_header:R.string.budget_expense_header),format.amount(total),format.share(total,total)},null);
        renderOverallFlows(qualifier,df,t,p);
    }

    private void renderOverallFlows(String qualifier,DateFormat df,ReportTotals t,ReportTotals p){
        LinearLayout summary=card();
        summary.addView(text(getString(R.string.report_flow_overall_summary),16,true));
        summary.addView(text(getString(R.string.report_flow_overall_scope),12,false));
        summary.addView(text(qualifier,12,false));
        pair(summary,getString(R.string.budget_income_header),t.income(),getString(R.string.budget_expense_header),t.expenses());
        pair(summary,getString(R.string.insights_surplus),t.surplus(),null,0);
        if(t.flowsComplete() && t.income()>0) summary.addView(text(getString(R.string.insights_savings_rate)+": "+format.share(t.surplus(),t.income())+"%",14,false));
        if(!t.flowsComplete())warning(summary,R.string.insights_flow_partial,t.flowIssues());
        LinearLayout compare=card();
        compare.addView(text(getString(R.string.report_flow_overall_comparison),16,true));
        compare.addView(text(df.format(new Date(previousFrom))+" – "+df.format(new Date(previousTo)),12,false));
        ArrayList<String[]> comparisons=new ArrayList<>();
        boolean complete=t.flowsComplete()&&p.flowsComplete();
        for (int i=0;i<3;i++){
            long a=i==0?t.income():i==1?t.expenses():t.surplus();
            long b=i==0?p.income():i==1?p.expenses():p.surplus();
            comparisons.add(new String[]{getString(i==0?R.string.budget_income_header:i==1?R.string.budget_expense_header:R.string.insights_surplus),
                    format.amount(a),format.amount(b),complete?format.amount(Math.subtractExact(a,b)):"—"});
        }
        compare.addView(text(heading(),12,false));
        table(compare,new String[]{getString(R.string.insights_category),getString(R.string.insights_current),
                getString(R.string.insights_previous),getString(R.string.insights_change)},comparisons,null,null,null);
        if(!p.flowsComplete())warning(compare,R.string.insights_flow_partial,p.flowIssues());
    }

    private void categoryDetail(CategoryReport report,String name,boolean descendants){
        List<ReportTotals.FlowRow> rows=report.transactions(name,descendants);
        rows.sort((a,b)->Long.compare(b.date,a.date));
        LinearLayout content=vertical();content.setPadding(dp(16),dp(8),dp(16),dp(8));
        ArrayList<String[]> entries=new ArrayList<>();
        long total=0;
        DateFormat df=DateFormat.getDateInstance();
        for(ReportTotals.FlowRow r:rows){
            total=Math.addExact(total,r.cents);
            entries.add(new String[]{df.format(new Date(r.date))+"\n"+r.account+(r.description.isEmpty()?"":"\n"+r.description),format.amount(r.cents)});
        }
        table(content,new String[]{getString(R.string.insights_transaction),heading()},entries,null,
                new String[]{getString(R.string.insights_total),format.amount(total)},null);
        showDetail(name,content);
    }

    private AlertDialog showDetail(String title,LinearLayout content){
        ScrollView scroll=new ScrollView(this);scroll.addView(content);
        return new MaterialAlertDialogBuilder(this).setTitle(title).setView(scroll)
                .setPositiveButton(android.R.string.ok,null).show();
    }

    /** Numeric columns use a measured, shared width and never wrap; the entire table scrolls
     * horizontally only when the measured columns cannot fit, e.g. extreme amounts or font scale. */
    private void table(LinearLayout parent,String[] headers,List<String[]> rows,List<Runnable> actions,String[] total,int[] colors){
        table(parent,headers,rows,actions,total,colors,null);
    }
    private void table(LinearLayout parent,String[] headers,List<String[]> rows,List<Runnable> actions,String[] total,int[] colors,List<Runnable> lastCellActions){
        int count=headers.length;
        int[] widths=new int[count];widths[0]=Math.max(dp(90),numericCellWidth(headers[0],true));
        for(int col=1;col<count;col++){
            widths[col]=Math.max(dp(50),numericCellWidth(headers[col],true));
            for(String[] row:rows)widths[col]=Math.max(widths[col],numericCellWidth(row[col],false));
            if(total!=null)widths[col]=Math.max(widths[col],numericCellWidth(total[col],true));
        }
        int required=0;for(int w:widths)required+=w;
        LinearLayout wide=vertical(),narrow=vertical();
        tableRow(wide,headers,widths,true,null,0);
        for(int i=0;i<rows.size();i++){
            Runnable action=actions==null?null:actions.get(i);
            Runnable warning=lastCellActions==null?null:lastCellActions.get(i);
            int color=colors==null?0:colors[i];
            tableRow(wide,rows.get(i),widths,false,action,color,warning);
            stackedReportRow(narrow,headers,rows.get(i),false,action,color,warning);
        }
        if(total!=null){
            tableRow(wide,total,widths,true,null,0);
            stackedReportRow(narrow,headers,total,true,null,0,null);
        }
        parent.addView(new ResponsiveReportTable(this,wide,narrow,required),new LinearLayout.LayoutParams(-1,-2));
    }

    private int numericCellWidth(String value,boolean bold){
        TextView cell=text(value,12,bold);
        cell.setPadding(dp(4),dp(9),dp(8),dp(9));
        cell.setFontFeatureSettings("tnum");
        cell.setSingleLine(true);
        int unconstrained=View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED);
        cell.measure(unconstrained,unconstrained);
        // Use the actual font metrics, tabular digits and padding; keep a safety margin.
        return cell.getMeasuredWidth()+dp(6);
    }

    private void stackedReportRow(LinearLayout table,String[] headers,String[] values,boolean bold,Runnable action,int color,Runnable warning){
        LinearLayout item=vertical();item.setPadding(dp(4),dp(7),dp(4),dp(7));
        TextView name=text(values[0],13,true);if(color!=0)name.setTextColor(color);
        item.addView(name);
        for(int i=1;i<values.length;i++){
            LinearLayout line=new LinearLayout(this);line.setGravity(Gravity.CENTER_VERTICAL);
            TextView label=text(headers[i],12,true);
            TextView value=text(values[i],13,bold);value.setGravity(Gravity.END);
            value.setFontFeatureSettings("tnum");
            // A stacked record gives even very large numbers the entire available width.
            line.setOrientation(LinearLayout.VERTICAL);
            label.setGravity(Gravity.START);
            line.addView(label,new LinearLayout.LayoutParams(-1,-2));
            line.addView(value,new LinearLayout.LayoutParams(-1,-2));
            if(i==values.length-1&&warning!=null){
                value.setTextColor(getColor(R.color.home_accent));value.setMinimumHeight(dp(48));
                value.setFocusable(true);value.setOnClickListener(v->warning.run());
                value.setContentDescription(values[i]+". "+getString(R.string.xirr_open_reason));
            }
            item.addView(line);
        }
        if(action!=null){item.setFocusable(true);item.setOnClickListener(v->action.run());}
        table.addView(item,new LinearLayout.LayoutParams(-1,-2));
        View divider=new View(this);divider.setBackgroundColor(getColor(R.color.chart_text));divider.setAlpha(.15f);
        table.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
    }

    private void tableRow(LinearLayout table,String[] values,int[] widths,boolean bold,Runnable action,int color){
        tableRow(table,values,widths,bold,action,color,null);
    }
    private void tableRow(LinearLayout table,String[] values,int[] widths,boolean bold,Runnable action,int color,Runnable lastCellAction){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
        for(int col=0;col<values.length;col++){
            TextView cell=text(values[col],12,bold);
            cell.setPadding(dp(4),dp(9),dp(8),dp(9));
            if(col==0){
                if(color!=0){android.graphics.drawable.GradientDrawable dot=new android.graphics.drawable.GradientDrawable();
                    dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);dot.setColor(color);dot.setBounds(0,0,dp(8),dp(8));
                    cell.setCompoundDrawables(dot,null,null,null);cell.setCompoundDrawablePadding(dp(5));}
                row.addView(cell,new LinearLayout.LayoutParams(widths[0],-2,1));
            }else{
                // Never enforce a single clipped line if Android substitutes a wider font.
                cell.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
                cell.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
                cell.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
                cell.setFontFeatureSettings("tnum");
                if(col==values.length-1&&lastCellAction!=null){
                    cell.setTextColor(getColor(R.color.home_accent));cell.setMinimumHeight(dp(48));
                    cell.setFocusable(true);cell.setOnClickListener(v->lastCellAction.run());
                    cell.setContentDescription(values[col]+". "+getString(R.string.xirr_open_reason));
                }
                row.addView(cell,new LinearLayout.LayoutParams(widths[col],-2));
            }
        }
        if(action!=null){row.setOnClickListener(v->action.run());row.setMinimumHeight(dp(48));}
        table.addView(row,new LinearLayout.LayoutParams(-1,-2));
        View divider=new View(this);divider.setBackgroundColor(getColor(R.color.chart_text));divider.setAlpha(bold?.40f:.15f);
        table.addView(divider,new LinearLayout.LayoutParams(-1,dp(bold?2:1)));
    }

    private boolean xirrFlagged(InvestmentInsightsData.Metrics m){
        return !m.complete()||m.xirr.status!=Xirr.Status.UNIQUE||m.assumedZeroMovements>0;
    }
    private String rateText(InvestmentInsightsData.Metrics m){return rateText(m,false);}
    private String rateText(InvestmentInsightsData.Metrics m,boolean percent){
        if(!m.complete())return getString(R.string.xirr_check_data)+" ⓘ";
        if(m.xirr.status==Xirr.Status.MULTIPLE_ROOTS)return getString(R.string.xirr_multiple_short)+" ⓘ";
        if(m.xirr.rate==null)return getString(R.string.xirr_na_short)+" ⓘ";
        return format.percentage(m.xirr.rate)+(percent?"%":"")+(xirrFlagged(m)?" ⓘ":"");
    }
    private int investmentIssueLabel(InvestmentInsightsData.Issue issue){
        switch(issue){
            case PRICE:return R.string.insights_investment_missing_price;
            case CURRENCY:return R.string.insights_investment_currency;
            case TRANSFER:return R.string.insights_investment_transfer;
            case CASH_FLOW:return R.string.insights_investment_cashflow;
            default:return R.string.insights_investment_unknown;
        }
    }
    private void showXirrReason(InvestmentInsightsData.Metrics m){
        StringBuilder message=new StringBuilder();
        if(!m.complete()){
            message.append(getString(R.string.insights_investment_incomplete));
            for(InvestmentInsightsData.Issue issue:m.issues)
                message.append("\n\n• ").append(getString(investmentIssueLabel(issue)));
        }else{
            switch(m.xirr.status){
                case MULTIPLE_ROOTS:message.append(getString(R.string.insights_xirr_multiple));break;
                case REVIEW:message.append(getString(R.string.xirr_review_explanation));break;
                case INSUFFICIENT_DATA:message.append(getString(R.string.xirr_insufficient_explanation));break;
                case NO_ROOT_IN_RANGE:message.append(getString(R.string.xirr_no_root_explanation));break;
                default:if(m.assumedZeroMovements==0)message.append(getString(R.string.insights_xirr_unavailable));
            }
            if(!m.xirr.candidates.isEmpty()){
                message.append("\n\n").append(getString(R.string.xirr_candidates));
                ArrayList<Double> candidates=new ArrayList<>(m.xirr.candidates);Collections.sort(candidates);
                for(double rate:candidates)message.append("\n• ").append(format.percentage(rate)).append("%");
            }
        }
        if(m.assumedZeroMovements>0)message.append("\n\n").append(getString(R.string.xirr_zero_assumption,m.assumedZeroMovements));
        new MaterialAlertDialogBuilder(this).setTitle(R.string.insights_xirr).setMessage(message.toString())
                .setPositiveButton(android.R.string.ok,null).show();
    }

    private String gainText(InvestmentInsightsData.Metrics m) {
        return m.complete() ? format.amount(m.gain()) : "—";
    }

    private void investmentMetrics(LinearLayout parent, InvestmentInsightsData.Metrics m) {
        ArrayList<String[]> rows = new ArrayList<>();
        rows.add(new String[]{getString(R.string.insights_investment_value),format.amount(m.value)});
        rows.add(new String[]{getString(R.string.insights_invested),format.amount(m.invested)});
        rows.add(new String[]{getString(R.string.insights_proceeds),format.amount(m.proceeds)});
        rows.add(new String[]{getString(R.string.insights_dividends_net),format.amount(m.dividends)});
        rows.add(new String[]{getString(R.string.insights_investment_gain),gainText(m)});
        table(parent,new String[]{getString(R.string.insights_measure),heading()},rows,null,null,null);
        ArrayList<String[]> returns = new ArrayList<>();
        returns.add(new String[]{getString(R.string.insights_absolute_return),m.complete() && m.invested > 0
                ? format.share(m.gain(),m.invested) : "—"});
        returns.add(new String[]{getString(R.string.insights_xirr),rateText(m)});
        List<Runnable> warnings=new ArrayList<>();
        warnings.add(null);
        warnings.add(xirrFlagged(m)?()->showXirrReason(m):null);
        table(parent,new String[]{getString(R.string.insights_measure),getString(R.string.insights_return_percent)},
                returns,null,null,null,warnings);
    }

    private void renderInvestments() {
        investmentTabs();
        if(investments.securities.isEmpty()){
            LinearLayout empty=card();
            empty.addView(text(getString(R.string.insights_no_depots),14,false));
            return;
        }
        switch(investmentTab){
            case 1:renderInvestmentHoldings(false);break;
            case 2:renderInvestmentReturns();break;
            default:renderInvestmentOverview();break;
        }
    }

    private void investmentTabs(){
        LinearLayout tabs=new ResponsiveMetricRow(this,getResources().getConfiguration().fontScale>1.4f);
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        int[] labels={R.string.invest_tab_overview,R.string.invest_tab_holdings,R.string.invest_tab_returns};
        for(int i=0;i<labels.length;i++){
            final int tab=i;
            MaterialButton button=reportButton(getString(labels[i]),()->{
                investmentTab=tab;render();
                container.post(()->{
                    if(container.getParent() instanceof ScrollView)
                        ((ScrollView)container.getParent()).scrollTo(0,0);
                });
            });
            button.setTextSize(12);button.setPadding(dp(3),0,dp(3),0);
            button.setInsetTop(0);button.setInsetBottom(0);
            button.setSingleLine(false);button.setEllipsize(null);
            button.setSelected(investmentTab==i);
            if(investmentTab==i){
                button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.home_accent)));
                button.setTextColor(getColor(R.color.home_card));
            }
            LinearLayout.LayoutParams lp=tabs.getOrientation()==LinearLayout.HORIZONTAL?
                    new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2);
            lp.setMargins(dp(2),dp(2),dp(2),dp(4));tabs.addView(button,lp);
        }
        container.addView(tabs,new LinearLayout.LayoutParams(-1,-2));
    }

    private void renderInvestmentOverview(){
        InvestmentInsightsData.Metrics m=investments.portfolio;
        LinearLayout summary=card();
        summary.addView(text(getString(R.string.insights_as_of,DateFormat.getDateInstance().format(
                new Date(investments.asOf)),currencyQualifier(investments.currency)),12,false));
        summary.addView(homeText(getString(R.string.insights_investment_value),13,false,R.color.home_secondary));
        summary.addView(homeNumber(format.amount(m.value),27,R.color.home_text));
        LinearLayout row=new ResponsiveMetricRow(this,stack());
        homeMetric(row,getString(R.string.insights_investment_gain),gainText(m),
                m.complete()&&m.gain()<0?R.color.expense_red:R.color.home_text,19);
        LinearLayout rate=homeMetric(row,"XIRR",rateText(m,true),
                xirrFlagged(m)?R.color.home_accent:m.xirr.rate!=null&&m.xirr.rate<0?
                        R.color.expense_red:R.color.income_green,xirrFlagged(m)?14:19);
        if(xirrFlagged(m)){
            rate.setMinimumHeight(dp(48));rate.setFocusable(true);
            rate.setContentDescription(getString(R.string.xirr_open_reason));
            rate.setOnClickListener(v->showXirrReason(m));
        }
        summary.addView(row);
        if(!m.complete())summary.addView(text(getString(R.string.insights_investment_incomplete),12,false));
        addSelectedXirr(summary,investments,true);
        addPartialPortfolio(summary,investments);
        LinearLayout capital=card();
        capital.addView(text(getString(R.string.insights_lifetime),14,true));
        pair(capital,getString(R.string.insights_invested),m.invested,
                getString(R.string.insights_proceeds),m.proceeds);
        pair(capital,getString(R.string.insights_dividends_net),m.dividends,null,0);
        button(capital,getString(R.string.insights_existing_depot),this::chooseInvestment);
    }

    private void renderInvestmentReturns(){
        LinearLayout summary=card();
        summary.addView(text(getString(R.string.insights_lifetime)+" · "+currencyQualifier(investments.currency),14,true));
        investmentMetrics(summary,investments.portfolio);
        addSelectedXirr(summary,investments,true);
        addPartialPortfolio(summary,investments);
        summary.addView(text(getString(R.string.insights_investment_method),12,false));
        renderInvestmentHoldings(true);
    }

    private String exclusionReason(String value){
        String reason=value==null?"":value.substring(value.indexOf(':')+1);
        switch(reason){
            case "segregated":return getString(R.string.xirr_reason_segregated);
            case "dividend":return getString(R.string.xirr_reason_dividend);
            case "data":return getString(R.string.xirr_reason_data);
            default:return getString(R.string.xirr_reason_other);
        }
    }
    private String exclusionLabel(String value){
        return getString(value.startsWith("saved:")?R.string.xirr_exclude_saved:R.string.xirr_exclude_session)+" · "+exclusionReason(value);
    }
    private void addSelectedXirr(LinearLayout parent,InvestmentInsightsData report,boolean controls){
        if(!report.selectedExcluded.isEmpty()){
            String value=report.selectedPortfolio==null?getString(R.string.xirr_na_short):rateText(report.selectedPortfolio,true);
            parent.addView(text(getString(R.string.xirr_selected_result,value),16,true));
            parent.addView(text(getString(R.string.xirr_selected_coverage,report.selectedIncluded,report.securities.size()),12,false));
            parent.addView(text(getString(R.string.xirr_selected_value,format.amount(report.selectedKnownValue),format.amount(report.excludedKnownValue)),12,false));
            if(report.selectedPortfolio!=null&&xirrFlagged(report.selectedPortfolio))
                button(parent,getString(R.string.xirr_open_reason),()->showXirrReason(report.selectedPortfolio));
            if(controls)button(parent,getString(R.string.xirr_exclusion_details),()->{
                StringBuilder b=new StringBuilder(getString(R.string.xirr_exclusion_warning));
                for(InvestmentInsightsData.SecurityRow row:report.securities)if(row.exclusion!=null)
                    b.append("\n\n• ").append(row.name).append(" · ").append(row.depot).append("\n").append(exclusionLabel(row.exclusion));
                new MaterialAlertDialogBuilder(this).setTitle(R.string.xirr_exclusion_details).setMessage(b.toString()).setPositiveButton(android.R.string.ok,null).show();
            });
        }
        if(controls)button(parent,getString(R.string.xirr_manage_exclusions),()->manageXirrExclusions(report));
    }
    private void manageXirrExclusions(InvestmentInsightsData report){
        Map<String,InvestmentInsightsData.SecurityRow> unique=new LinkedHashMap<>();
        for(InvestmentInsightsData.SecurityRow row:report.securities)if(!row.securityId.isEmpty())unique.putIfAbsent(row.securityId,row);
        List<InvestmentInsightsData.SecurityRow> rows=new ArrayList<>(unique.values());
        rows.sort(Comparator.comparing(x->x.name,String.CASE_INSENSITIVE_ORDER));
        String[] labels=new String[rows.size()];
        for(int i=0;i<rows.size();i++){InvestmentInsightsData.SecurityRow row=rows.get(i);labels[i]=row.name+(row.exclusion==null?"":" · "+exclusionLabel(row.exclusion));}
        new MaterialAlertDialogBuilder(this).setTitle(R.string.xirr_manage_exclusions)
                .setItems(labels,(dialog,which)->chooseXirrExclusion(rows.get(which)))
                .setNegativeButton(android.R.string.cancel,null).show();
    }
    private void chooseXirrExclusion(InvestmentInsightsData.SecurityRow row){
        if(row.securityId.isEmpty())return;
        String[] choices={getString(R.string.xirr_include_security),getString(R.string.xirr_exclude_session),getString(R.string.xirr_exclude_saved)};
        int current=row.exclusion==null?0:row.exclusion.startsWith("saved:")?2:1;
        LinearLayout body=vertical();body.setPadding(dp(20),dp(8),dp(20),dp(8));
        body.addView(text(getString(R.string.xirr_exclusion_warning),13,false));
        Spinner mode=spinner(choices);mode.setSelection(current);body.addView(mode);
        body.addView(text(getString(R.string.xirr_exclusion_reason),13,true));
        String[] codes={"segregated","dividend","data","other"};
        String[] reasons={getString(R.string.xirr_reason_segregated),getString(R.string.xirr_reason_dividend),getString(R.string.xirr_reason_data),getString(R.string.xirr_reason_other)};
        Spinner reason=spinner(reasons);
        if(row.exclusion!=null){int i=Arrays.asList(codes).indexOf(row.exclusion.substring(row.exclusion.indexOf(':')+1));if(i>=0)reason.setSelection(i);}
        body.addView(reason);
        new MaterialAlertDialogBuilder(this).setTitle(row.name).setView(body)
                .setPositiveButton(android.R.string.ok,(dialog,which)->{
                    int choice=mode.getSelectedItemPosition();String why=codes[reason.getSelectedItemPosition()];
                    sessionXirrExclusions.remove(row.securityId);
                    settings.setReportXirrExclusion(row.securityId,choice==2?why:null);
                    if(choice==1)sessionXirrExclusions.put(row.securityId,"session:"+why);
                    refresh();
                }).setNegativeButton(android.R.string.cancel,null).show();
    }

    private void addPartialPortfolio(LinearLayout parent,InvestmentInsightsData report){
        if(report.partialPortfolio==null||!report.selectedExcluded.isEmpty())return;
        InvestmentInsightsData.Metrics partial=report.partialPortfolio;
        parent.addView(text(getString(R.string.xirr_partial_label,rateText(partial,true)),14,true));
        parent.addView(text(getString(R.string.xirr_partial_coverage,report.partialIncluded,report.securities.size()),12,false));
        button(parent,getString(R.string.xirr_partial_details),()->{
            StringBuilder message=new StringBuilder(getString(R.string.xirr_partial_explanation));
            message.append("\n\n").append(getString(R.string.xirr_partial_coverage,report.partialIncluded,report.securities.size()));
            message.append("\n\n").append(getString(R.string.xirr_partial_excluded));
            for(String name:report.partialExcluded)message.append("\n• ").append(name);
            if(partial.assumedZeroMovements>0)message.append("\n\n").append(getString(R.string.xirr_zero_assumption,partial.assumedZeroMovements));
            if(partial.xirr.status==Xirr.Status.REVIEW)message.append("\n\n").append(getString(R.string.xirr_review_explanation));
            else if(partial.xirr.status==Xirr.Status.MULTIPLE_ROOTS)message.append("\n\n").append(getString(R.string.insights_xirr_multiple));
            else if(partial.xirr.rate==null)message.append("\n\n").append(getString(R.string.insights_xirr_unavailable));
            if(!partial.xirr.candidates.isEmpty()){
                message.append("\n\n").append(getString(R.string.xirr_candidates));
                for(double rate:partial.xirr.candidates)message.append("\n• ").append(format.percentage(rate)).append("%");
            }
            new MaterialAlertDialogBuilder(this).setTitle(R.string.xirr_partial_details).setMessage(message.toString())
                    .setPositiveButton(android.R.string.ok,null).show();
        });
    }

    private void renderInvestmentHoldings(boolean returns){
        LinearLayout list=card();
        list.addView(text(getString(returns?R.string.invest_tab_returns:R.string.insights_holdings)
                +" · "+currencyQualifier(investments.currency),14,true));
        CheckBox sold=new CheckBox(this);
        sold.setText(R.string.insights_include_sold);sold.setChecked(includeSold);
        sold.setOnCheckedChangeListener((v,checked)->{includeSold=checked;render();});
        list.addView(sold);
        ArrayList<InvestmentInsightsData.SecurityRow> ordered=new ArrayList<>(investments.securities);
        ordered.sort((a,b)->Long.compare(b.metrics.value,a.metrics.value));
        if(!returns){
            renderGroupedHoldings(list,ordered);return;
        }
        int shown=0;
        for(InvestmentInsightsData.SecurityRow row:ordered){
            if(!includeSold&&row.sold)continue;
            shown++;renderSecurityHolding(list,row,true,0);
        }
        if(shown==0)list.addView(text(getString(R.string.invest_no_holdings),13,false));
    }

    private void renderGroupedHoldings(LinearLayout list,List<InvestmentInsightsData.SecurityRow> securities){
        InvestmentHoldings h=investments.holdings;
        list.addView(text(getString(R.string.holdings_known_total),14,true));
        list.addView(homeNumber(format.amount(h.total),25,R.color.home_text));
        list.addView(text(getString(R.string.holdings_scope_note),12,false));
        if(h.hierarchyUnavailable)list.addView(text(getString(R.string.holdings_hierarchy_unavailable),13,true));
        if(!h.issues.isEmpty())warning(list,R.string.insights_partial,h.issues);
        Map<String,List<InvestmentInsightsData.SecurityRow>> byDepot=new LinkedHashMap<>();
        for(InvestmentInsightsData.SecurityRow security:securities)
            if(includeSold||!security.sold)byDepot.computeIfAbsent(security.depot,k->new ArrayList<>()).add(security);
        Map<String,Long> visible=new LinkedHashMap<>(h.balances);
        // Sold-only depots can still be opened for history, but never alter current value.
        for(String depot:byDepot.keySet())visible.putIfAbsent(depot,0L);
        List<AccountHierarchy.Row> rows=h.hierarchy.rows(h.accounts,visible,expandedHoldings,0);
        for(AccountHierarchy.Row row:rows){
            List<InvestmentInsightsData.SecurityRow> children=byDepot.getOrDefault(row.name,Collections.emptyList());
            boolean expandable=row.parent||!children.isEmpty();
            boolean open=expandable&&expandedHoldings.contains(row.name);
            LinearLayout item=vertical();item.setPadding(dp(Math.min(row.depth,5)*8),dp(6),0,dp(6));
            String label=(expandable?(open?"▾ ":"▸ "):"")+row.name;
            item.addView(text(label,14,true));
            item.addView(homeNumber(format.amount(row.totalCents),18,R.color.home_text));
            if(expandable){item.setFocusable(true);item.setOnClickListener(v->{
                int scroll=scrollY();if(!expandedHoldings.add(row.name))expandedHoldings.remove(row.name);render();scrollToInvestment(scroll);
            });}
            list.addView(item,new LinearLayout.LayoutParams(-1,-2));
            View line=new View(this);line.setBackgroundColor(getColor(R.color.chart_text));line.setAlpha(.2f);
            list.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
            if(open){
                if(row.parent&&children.isEmpty()&&h.balances.containsKey(row.name)&&row.ownCents!=0)
                    list.addView(text(getString(R.string.insights_own_balance)+" "+format.amount(row.ownCents),12,false));
                for(InvestmentInsightsData.SecurityRow security:children)renderSecurityHolding(list,security,false,row.depth+1);
            }
        }
        if(rows.isEmpty())list.addView(text(getString(R.string.invest_no_holdings),13,false));
    }

    private void renderSecurityHolding(LinearLayout list,InvestmentInsightsData.SecurityRow row,boolean returns,int depth){
            LinearLayout item=vertical();
            item.setPadding(dp(Math.min(depth,5)*8),dp(5),0,dp(5));
            LinearLayout title=new LinearLayout(this);title.setGravity(Gravity.CENTER_VERTICAL);
            TextView name=text(row.name,14,true);title.addView(name,new LinearLayout.LayoutParams(0,-2,1));
            TextView chevron=homeText("›",24,true,R.color.home_accent);title.addView(chevron,new LinearLayout.LayoutParams(-2,-2));
            item.addView(title);
            item.addView(homeText(row.depot+(row.sold?" · "+getString(R.string.invest_sold):""),11,false,R.color.home_secondary));
            LinearLayout values=new ResponsiveMetricRow(this,stack());
            homeMetric(values,getString(R.string.insights_invested),format.amount(row.metrics.invested),R.color.home_text,15);
            homeMetric(values,getString(R.string.insights_investment_value),format.amount(row.metrics.value),R.color.home_text,15);
            LinearLayout rate=homeMetric(values,"XIRR",rateText(row.metrics,true),
                    xirrFlagged(row.metrics)?R.color.home_accent:row.metrics.xirr.rate!=null&&row.metrics.xirr.rate<0?
                            R.color.expense_red:R.color.income_green,xirrFlagged(row.metrics)?13:16);
            if(xirrFlagged(row.metrics)){
                rate.setMinimumHeight(dp(48));rate.setFocusable(true);
                rate.setContentDescription(getString(R.string.xirr_open_reason));
                rate.setOnClickListener(v->showXirrReason(row.metrics));
            }
            item.addView(values);
            if(row.exclusion!=null)item.addView(text(exclusionLabel(row.exclusion),12,true));
            if(returns)item.addView(homeText(getString(R.string.insights_investment_gain)+": "+gainText(row.metrics),13,true,R.color.home_text));
            item.setFocusable(true);item.setOnClickListener(v->investmentDetail(row));
            list.addView(item,new LinearLayout.LayoutParams(-1,-2));
            View line=new View(this);line.setBackgroundColor(getColor(R.color.chart_text));line.setAlpha(.15f);
            list.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
    }

    private int scrollY(){return container.getParent() instanceof ScrollView?((ScrollView)container.getParent()).getScrollY():0;}
    private void scrollToInvestment(int y){
        final String expected=detailSecurityId;
        container.post(()->{if(page==3&&Objects.equals(expected,detailSecurityId)&&container.getParent() instanceof ScrollView)
            ((ScrollView)container.getParent()).scrollTo(0,y);});
    }
    private void clearInvestmentDetail(){
        detailDepot=null;detailSecurityId=null;investmentListScrollY=0;restoreInvestmentScroll=false;
    }
    private void returnToInvestmentList(){
        detailDepot=null;detailSecurityId=null;restoreInvestmentScroll=true;
        if(investments!=null)render();else refresh();
    }
    private void investmentDetail(InvestmentInsightsData.SecurityRow row) {
        investmentListScrollY=scrollY();detailDepot=row.depot;detailSecurityId=row.securityId;
        render();scrollToInvestment(0);
    }
    private void renderInvestmentDetail(InvestmentInsightsData.SecurityRow row){
        LinearLayout content=card();
        content.addView(text(row.name,18,true));
        content.addView(text(row.depot,13,false));
        content.addView(text(currencyQualifier(investments.currency),12,false));
        if(row.priceDate>0)content.addView(text(getString(R.string.insights_price_date,DateFormat.getDateInstance().format(new Date(row.priceDate))),12,false));
        content.addView(text(getString(R.string.insights_investment_summary),15,true));
        investmentMetrics(content,row.metrics);
        if(row.exclusion!=null)content.addView(text(exclusionLabel(row.exclusion),12,true));
        if(!row.securityId.isEmpty())button(content,getString(R.string.xirr_manage_exclusions),()->chooseXirrExclusion(row));
        if(!row.metrics.complete())content.addView(text(getString(R.string.insights_investment_incomplete),12,false));
        LinearLayout history=card();
        ArrayList<String[]> entries=new ArrayList<>();
        ArrayList<Runnable> movementActions=new ArrayList<>();
        for(InvestmentInsightsData.Movement m:row.movements) {
            int label=m.action.equals("buy")?R.string.insights_invested:m.action.equals("sell")?R.string.insights_proceeds:
                m.action.equals("dividend")?R.string.insights_dividends_net:m.action.equals("reinvest")?R.string.insights_reinvested:
                m.action.equals("split")?R.string.insights_stock_split:
                m.action.equals("bonus")?R.string.insights_bonus_shares:
                m.action.equals("corporate_action")?R.string.report_noncash_classified:
                m.action.equals("add")||m.action.equals("remove")?R.string.insights_in_kind:R.string.insights_investment_unknown;
            entries.add(new String[]{DateFormat.getDateInstance().format(new Date(m.date))+"\n"+getString(label)+(m.assumedZero?" · "+getString(R.string.xirr_zero_as_recorded):"")+(m.canClassify?" ›":""),
                    m.externalCents==null?"—":format.amount(m.externalCents)});
            movementActions.add(m.canClassify?()->classifyMovement(m):null);
        }
        LinearLayout transactions=vertical();
        if(row.movements.stream().anyMatch(m->m.canClassify))
            transactions.addView(text(getString(R.string.report_noncash_hint),12,false));
        table(transactions,new String[]{getString(R.string.insights_transaction),heading()},entries,movementActions,null,null);
        MaterialButton toggle=reportButton(getString(R.string.insights_external_flows)+" ("+entries.size()+") ▸",()->{});
        transactions.setVisibility(View.GONE);
        toggle.setOnClickListener(v->{boolean expand=transactions.getVisibility()!=View.VISIBLE;transactions.setVisibility(expand?View.VISIBLE:View.GONE);
            toggle.setText(getString(R.string.insights_external_flows)+" ("+entries.size()+") "+(expand?"▾":"▸"));});
        history.addView(toggle,new LinearLayout.LayoutParams(-1,-2));history.addView(transactions,new LinearLayout.LayoutParams(-1,-2));
    }

    private void classifyMovement(InvestmentInsightsData.Movement m){
        String details=DateFormat.getDateInstance().format(new Date(m.date))+" · "+m.originalAction+
                "\n"+getString(R.string.report_noncash_quantity,Double.toString(m.quantity))+
                (m.note.isEmpty()?"":"\n"+m.note)+"\n\n"+getString(R.string.report_noncash_warning);
        String[] modes={getString(R.string.report_noncash_original),getString(R.string.report_noncash_classified),
                getString(R.string.xirr_require_transfer_value)};
        int current="transfer".equals(m.classification)?2:m.manual?1:0;
        LinearLayout body=vertical();body.setPadding(dp(20),dp(8),dp(20),dp(8));
        body.addView(text(details,13,false));Spinner mode=spinner(modes);mode.setSelection(current);body.addView(mode);
        new MaterialAlertDialogBuilder(this).setTitle(R.string.report_noncash_title).setView(body)
                .setPositiveButton(android.R.string.ok,(dialog,which)->{
                    int chosen=mode.getSelectedItemPosition();
                    settings.setReportCorporateAction(m.classificationKey,chosen==1?"noncash":chosen==2?"transfer":null);refresh();
                }).setNegativeButton(android.R.string.cancel,null).show();
    }

    private void chooseInvestment() {
        repository.getDepots(depots -> post(() -> {
            if (depots.isEmpty()) {
                new MaterialAlertDialogBuilder(this).setMessage(R.string.insights_no_depots)
                        .setPositiveButton(android.R.string.ok, null).show(); return;
            }
            new MaterialAlertDialogBuilder(this).setTitle(R.string.insights_choose_investment)
                    .setItems(depots.toArray(new String[0]), (dialog, which) ->
                            startActivity(new Intent(this, DepotChartActivity.class)
                                    .putExtra(DepotChartActivity.EXTRA_DEPOT, depots.get(which)))).show();
        }));
    }

    private void open(Class<?> activity) { startActivity(new Intent(this, activity)); }

    private void chart(LinearLayout parent) { chart(parent,192,false); }

    private void chart(LinearLayout parent,int height,boolean compact) {
        ArrayList<LineDataSet> series = new ArrayList<>();
        ArrayList<Entry> entries = new ArrayList<>();
        String[] labels = new String[data.dates.length];
        SimpleDateFormat months = new SimpleDateFormat("MMM", Locale.getDefault());
        int count = 0;
        for (int i=0; i<data.dates.length; i++) {
            labels[i] = months.format(new Date(data.dates[i]));
            Long value = data.netWorth[i];
            if (value == null) {
                if (!entries.isEmpty()) { series.add(line(entries)); entries = new ArrayList<>(); }
            } else { entries.add(new Entry(i, (float)(value / divisor()))); count++; }
        }
        if (!entries.isEmpty()) series.add(line(entries));
        if (count < 2) { parent.addView(text(getString(R.string.insights_no_trend), 13, false)); return; }
        LineChart chart = new LineChart(this);
        ArrayList<ILineDataSet> sets = new ArrayList<>();
        sets.addAll(series);
        chart.setData(new LineData(sets));
        chart.getDescription().setEnabled(false);
        chart.getLegend().setEnabled(false);
        chart.getAxisRight().setEnabled(false);
        chart.getXAxis().setPosition(XAxis.XAxisPosition.BOTTOM);
        chart.getXAxis().setGranularity(1f);
        chart.getXAxis().setAxisMinimum(0);
        chart.getXAxis().setAxisMaximum(labels.length-1);
        chart.getXAxis().setLabelCount(labels.length, true);
        chart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        chart.getXAxis().setTextColor(getColor(R.color.chart_text));
        chart.getAxisLeft().setTextColor(getColor(R.color.chart_text));
        chart.getAxisLeft().setValueFormatter(new ValueFormatter() {
            @Override public String getFormattedValue(float value) {
                double cents = value * divisor();
                if (!Double.isFinite(cents) || Math.abs(cents) >= Long.MAX_VALUE) return "—";
                return format.amount(Math.round(cents));
            }
        });
        chart.setTouchEnabled(false);
        if(compact){
            chart.getAxisLeft().setDrawLabels(false);
            chart.getAxisLeft().setDrawAxisLine(false);
            chart.getXAxis().setDrawGridLines(false);
            chart.setExtraOffsets(0,0,0,0);
        }
        parent.addView(chart, new LinearLayout.LayoutParams(-1, dp(height)));
        chart.invalidate();
    }

    private LineDataSet line(ArrayList<Entry> entries) {
        LineDataSet set = new LineDataSet(entries, "");
        int color = getColor(R.color.income_green);
        set.setColor(color); set.setCircleColor(color);
        set.setLineWidth(2); set.setCircleRadius(3);
        set.setDrawValues(false); set.setDrawCircleHole(false);
        return set;
    }

    private double divisor() {
        return unit == ReportFormat.Unit.LAKH ? 10000000d : unit == ReportFormat.Unit.MILLION ? 100000000d : 100d;
    }

    private void warning(LinearLayout parent, int label, Set<String> issues) {
        TextView v = text(getString(label), 13, true);
        v.setTextColor(getColor(R.color.expense_red)); parent.addView(v);
        if (!issues.isEmpty()) parent.addView(text(android.text.TextUtils.join("\n", issues), 12, false));
    }

    private void flow(LinearLayout parent, String label, long value, long max, int color) {
        pair(parent, label, value, null, 0);
        if (max > 0 && value > 0) {
            ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(1000); bar.setProgress((int)Math.round(value / (double)max * 1000));
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(getColor(color)));
            parent.addView(bar, new LinearLayout.LayoutParams(-1, dp(9)));
        }
    }

    private boolean stack() {
        return getResources().getConfiguration().screenWidthDp < 340
                || getResources().getConfiguration().fontScale > 1.25f;
    }

    private void pair(LinearLayout parent, String left, long a, String right, long b) {
        LinearLayout row = new ResponsiveMetricRow(this,right==null||stack());
        LinearLayout first = vertical();
        first.addView(text(left, 13, false));
        amount(first, a, 19, true, Gravity.START);
        row.addView(first, row.getOrientation()==LinearLayout.HORIZONTAL
                ? new LinearLayout.LayoutParams(0,-2,1) : new LinearLayout.LayoutParams(-1,-2));
        if (right != null) {
            LinearLayout second = vertical();
            second.addView(text(right, 13, false));
            amount(second, b, 19, true, Gravity.START);
            row.addView(second, row.getOrientation()==LinearLayout.HORIZONTAL
                    ? new LinearLayout.LayoutParams(0,-2,1) : new LinearLayout.LayoutParams(-1,-2));
        }
        parent.addView(row);
    }

    private void amount(LinearLayout parent, long cents, int size, boolean bold, int gravity) {
        TextView number = text(format.amount(cents), size, bold);
        number.setGravity(gravity | Gravity.CENTER_VERTICAL);
        number.setFontFeatureSettings("tnum");
        number.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
        number.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        parent.addView(number,new LinearLayout.LayoutParams(-1,-2));
    }

    private void buttonPair(LinearLayout parent, String a, Runnable ra, String b, Runnable rb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(stack() ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        for (int i=0; i<2; i++) {
            MaterialButton btn = reportButton(i==0 ? a : b, i==0 ? ra : rb);
            LinearLayout.LayoutParams lp = row.getOrientation()==LinearLayout.HORIZONTAL
                    ? new LinearLayout.LayoutParams(0,-2,1) : new LinearLayout.LayoutParams(-1,-2);
            lp.setMargins(dp(2),0,dp(2),0);
            row.addView(btn, lp);
        }
        parent.addView(row);
    }

    private MaterialButton reportButton(String label, Runnable action) {
        MaterialButton button = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setText(label); button.setAllCaps(false);
        button.setMinHeight(dp(48)); button.setOnClickListener(v -> action.run());
        return button;
    }
    private void button(LinearLayout parent, String label, Runnable action) {
        parent.addView(reportButton(label,action), new LinearLayout.LayoutParams(-1,-2));
    }
    private LinearLayout card() {
        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dp(12)); card.setCardElevation(dp(1));
        LinearLayout content = vertical();
        content.setPadding(dp(14),dp(12),dp(14),dp(12));
        card.addView(content, new ViewGroup.LayoutParams(-1,-2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
        lp.bottomMargin=dp(12);
        container.addView(card,lp);
        return content;
    }
    private LinearLayout vertical() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL); return layout;
    }
    private TextView text(String value, int size, boolean bold) {
        TextView v = new TextView(this); v.setText(value); v.setTextSize(size);
        if (bold) v.setTypeface(v.getTypeface(), Typeface.BOLD);
        v.setPadding(0,dp(3),0,dp(3)); return v;
    }
    private int dp(int value) { return Ui.dp(this,value); }
}
