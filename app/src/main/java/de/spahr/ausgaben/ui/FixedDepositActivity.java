package de.spahr.ausgaben.ui;

import android.Manifest;
import android.app.DatePickerDialog;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.text.Editable;
import android.text.TextWatcher;
import de.spahr.ausgaben.db.Account;
import de.spahr.ausgaben.db.Repository;
import de.spahr.ausgaben.reporting.AccountHierarchy;
import de.spahr.ausgaben.reporting.FixedDepositAccountLink;
import de.spahr.ausgaben.reporting.ReportCurrency;
import de.spahr.ausgaben.reporting.FixedDepositReport;
import android.view.ViewGroup;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.app.NotificationManagerCompat;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import de.spahr.ausgaben.R;
import de.spahr.ausgaben.notify.FixedDepositReminder;
import de.spahr.ausgaben.reporting.FixedDeposit;
import de.spahr.ausgaben.reporting.ReportFormat;
import de.spahr.ausgaben.settings.FixedDepositStore;
import de.spahr.ausgaben.settings.SettingsStore;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class FixedDepositActivity extends LocalizedActivity {
    private FixedDepositStore store;
    private SettingsStore settings;
    private LinearLayout container;
    public static final String EXTRA_ACCOUNT="fd_account";
    private boolean showSettled;
    private int fdTab=0,periodIndex=1;
    private LocalDate customFrom,customTo;
    private final Set<String> expandedGroups=new HashSet<>();
    private String accountFilter;
    private Repository repository;
    private AccountHierarchy hierarchy=AccountHierarchy.empty();
    private String accountSource="";
    private final List<Account> accounts=new ArrayList<>();
    private Map<String,Long> balances=Collections.emptyMap();
    private int loadGeneration;
    private final List<FixedDeposit> deposits=new ArrayList<>();

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        setContentView(R.layout.activity_financial_insights);
        MaterialToolbar toolbar=findViewById(R.id.toolbar);
        toolbar.setTitle(R.string.fd_title);
        toolbar.setNavigationOnClickListener(v->finish());
        container=findViewById(R.id.insights_container);
        store=new FixedDepositStore(this);settings=new SettingsStore(this);
        showSettled=saved!=null&&saved.getBoolean("showSettled");
        accountFilter=saved==null?getIntent().getStringExtra(EXTRA_ACCOUNT):saved.getString("accountFilter");
        repository=new Repository(this);
        fdTab=saved==null?(accountFilter==null?0:2):Math.max(0,Math.min(2,saved.getInt("fdTab")));
        periodIndex=saved==null?1:Math.max(0,Math.min(5,saved.getInt("periodIndex",1)));
        customFrom=saved==null?LocalDate.now():LocalDate.parse(saved.getString("customFrom",LocalDate.now().toString()));
        customTo=saved==null?LocalDate.now().plusDays(90):LocalDate.parse(saved.getString("customTo",LocalDate.now().plusDays(90).toString()));
    }
    @Override protected void onResume(){
        super.onResume();
        final int generation=++loadGeneration;
        container.removeAllViews();container.addView(text(getString(R.string.insights_loading),14,false));
        hierarchy=settings.getReportHierarchy();
        accountSource=FixedDepositAccountLink.sourceKey(settings.isKmySource(),settings.reportHierarchySource());
        repository.getAllAccountsWithStatus(rows->{
            if(isFinishing()||isDestroyed()||generation!=loadGeneration)return;
            accounts.clear();for(Account a:rows)if(FixedDepositAccountLink.eligible(a))accounts.add(a);
            repository.getAllAccountBalances(values->{
                if(isFinishing()||isDestroyed()||generation!=loadGeneration)return;
                balances=values;render();
            });
        });
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putBoolean("showSettled",showSettled);out.putString("accountFilter",accountFilter);
        out.putInt("fdTab",fdTab);out.putInt("periodIndex",periodIndex);out.putString("customFrom",customFrom.toString());out.putString("customTo",customTo.toString());
    }
    private Account accountByName(String name){
        if(name!=null)for(Account a:accounts)if(name.equals(a.name))return a;
        return null;
    }
    private Account linked(FixedDeposit f){return FixedDepositAccountLink.of(f).resolve(accounts,hierarchy,accountSource);}
    private String accountCurrency(Account a){
        if(!a.currency.isEmpty())return a.currency;
        String base=settings.isKmySource()?settings.getBaseCurrency():"";
        return base.isEmpty()?settings.getCurrency():base;
    }
    private void showAccountBalance(LinearLayout p,Account a){
        String currency=accountCurrency(a);
        ReportFormat fmt=format();
        p.addView(text(getString(R.string.fd_linked_account,a.name),13,true));
        p.addView(text(fmt.amountHeading(getString(R.string.fd_ledger_balance),ReportCurrency.label(currency),
                getString(R.string.insights_lakh),getString(R.string.insights_million)),12,false));
        TextView value=text(fmt.amount(balances.getOrDefault(a.name,0L)),16,true);
        value.setGravity(Gravity.END);value.setFontFeatureSettings("tnum");p.addView(value,new LinearLayout.LayoutParams(-1,-2));
        p.addView(text(getString(R.string.fd_ledger_balance_note),12,false));
    }
    private int dp(int n){return Ui.dp(this,n);}
    private TextView text(String s,int size,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);
        if(bold)v.setTypeface(v.getTypeface(),Typeface.BOLD);v.setPadding(0,dp(4),0,dp(4));return v;
    }
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private void button(LinearLayout parent,int label,Runnable action){
        MaterialButton b=new MaterialButton(this);b.setAllCaps(false);b.setText(label);b.setOnClickListener(v->action.run());
        parent.addView(b,new LinearLayout.LayoutParams(-1,-2));
    }
    private LinearLayout card(){
        MaterialCardView card=new MaterialCardView(this);card.setRadius(dp(12));card.setCardElevation(dp(1));
        LinearLayout l=vertical();l.setPadding(dp(14),dp(10),dp(14),dp(10));
        card.addView(l,new ViewGroup.LayoutParams(-1,-2));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);container.addView(card,lp);
        return l;
    }
    private ReportFormat format(){
        ReportFormat.Unit u;ReportFormat.NumberStyle n;
        try{u=ReportFormat.Unit.valueOf(settings.getReportUnit());}catch(RuntimeException e){u=ReportFormat.Unit.ACTUAL;}
        try{n=ReportFormat.NumberStyle.valueOf(settings.getReportNumberStyle());}catch(RuntimeException e){n=ReportFormat.NumberStyle.INTERNATIONAL;}
        return new ReportFormat(u,n);
    }
    private int statusLabel(FixedDeposit.Status status){
        switch(status){
            case SETTLED:return R.string.fd_settled;
            case UPCOMING:return R.string.fd_upcoming;
            case DUE:return R.string.fd_due;
            case OVERDUE:return R.string.fd_overdue;
            default:return R.string.fd_active;
        }
    }
    private void render(){
        container.removeAllViews();deposits.clear();
        try{deposits.addAll(store.read());}
        catch(RuntimeException e){container.addView(text(getString(R.string.fd_error),14,true));return;}
        if(accountFilter!=null){
            LinearLayout linkedCard=card();
            Account selected=accountByName(accountFilter);
            if(selected!=null)showAccountBalance(linkedCard,selected);
            else linkedCard.addView(text(getString(R.string.fd_link_unresolved,accountFilter),13,true));
            button(linkedCard,R.string.fd_all_deposits,()->{accountFilter=null;expandedGroups.clear();render();});
        }
        button(container,R.string.fd_add,()->edit(null));
        renderTabs();
        if(fdTab!=2){
            try{renderReport(fdTab==1);}catch(ArithmeticException e){container.addView(text(getString(R.string.fd_report_overflow),14,true));}
            container.addView(text(getString(R.string.fd_note),12,false));
            applyAccentColor();return;
        }
        CheckBox show=new CheckBox(this);show.setText(R.string.fd_show_settled);show.setChecked(showSettled);
        show.setOnCheckedChangeListener((v,b)->{showSettled=b;render();});container.addView(show);
        ReportFormat fmt=format();
        LocalDate today=LocalDate.now();
        int count=0;
        for(FixedDeposit f:scopedDeposits()){
            Account linked=linked(f);
            if(f.settled&&!showSettled)continue;count++;
            LinearLayout c=card();
            c.addView(text(f.bank,17,true));
            c.addView(text(f.holder+" · "+f.reference,13,false));
            if(linked!=null&&accountFilter==null)showAccountBalance(c,linked);
            else if(linked==null&&!f.account.isEmpty())c.addView(text(getString(R.string.fd_link_unresolved,f.account),13,true));
            c.addView(text(getString(statusLabel(f.status(today))),13,true));
            c.addView(text(getString(R.string.fd_maturity)+": "+f.maturity,14,false));
            String head=fmt.amountHeading(getString(R.string.fd_principal),f.currency,getString(R.string.insights_lakh),getString(R.string.insights_million));
            c.addView(text(head,12,false));
            TextView amount=text(fmt.amount(f.principal),22,true);amount.setGravity(Gravity.END);
            amount.setFontFeatureSettings("tnum");c.addView(amount,new LinearLayout.LayoutParams(-1,-2));
            if(f.rate!=null)c.addView(text(getString(R.string.fd_rate)+": "+f.rate.toPlainString()+"%",13,false));
            if(f.maturityAmount!=null)c.addView(text(fmt.amountHeading(getString(R.string.fd_maturity_amount),f.currency,getString(R.string.insights_lakh),getString(R.string.insights_million))+": "+fmt.amount(f.maturityAmount),13,false));
            button(c,R.string.fd_edit,()->edit(f));
        }
        if(count==0)container.addView(text(getString(R.string.fd_empty),14,false));
        container.addView(text(getString(R.string.fd_note),12,false));
        container.addView(text(getString(R.string.fd_backup_note),12,false));
        container.addView(text(getString(R.string.fd_reminder_note),12,false));
        applyAccentColor();
    }
    private List<FixedDeposit> scopedDeposits(){
        List<FixedDeposit> result=new ArrayList<>();
        for(FixedDeposit f:deposits){
            Account a=linked(f);
            if(accountFilter==null||(a!=null&&accountFilter.equals(a.name)))result.add(f);
        }
        return result;
    }
    private void renderTabs(){
        LinearLayout tabs=new ResponsiveMetricRow(this,getResources().getConfiguration().fontScale>1.3f);
        int[] titles={R.string.fd_bank_summary,R.string.fd_maturity_schedule,R.string.fd_register};
        for(int i=0;i<titles.length;i++){
            final int selected=i;
            MaterialButton b=new MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
            b.setAllCaps(false);b.setSingleLine(false);b.setTextSize(12);b.setText(getString(titles[i])+(fdTab==i?" ✓":""));
            b.setSelected(fdTab==i);b.setMinHeight(dp(48));b.setPadding(dp(3),0,dp(3),0);
            b.setOnClickListener(v->{fdTab=selected;expandedGroups.clear();render();});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(2),0,dp(2),dp(4));tabs.addView(b,lp);
        }
        container.addView(tabs,new LinearLayout.LayoutParams(-1,-2));
    }
    private String displayMonth(YearMonth month){
        return month.format(DateTimeFormatter.ofPattern("MMMM yyyy",Locale.getDefault()));
    }
    private String displayDate(LocalDate date){
        return date.format(DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM));
    }
    private void renderReport(boolean maturity){
        List<FixedDeposit> scoped=scopedDeposits();
        LocalDate today=LocalDate.now();
        Map<String,List<FixedDeposit>> currencies=FixedDepositReport.byCurrency(FixedDepositReport.outstanding(scoped));
        if(currencies.isEmpty()){
            container.addView(text(getString(R.string.fd_no_outstanding),14,false));return;
        }
        for(Map.Entry<String,List<FixedDeposit>> currency:currencies.entrySet()){
            List<FixedDeposit> outstanding=currency.getValue();
            LinearLayout summary=card();
            summary.addView(text(getString(R.string.fd_outstanding_summary),16,true));
            summary.addView(text(currencyHeading(currency.getKey()),12,false));
            FixedDepositReport.Totals all=FixedDepositReport.total(outstanding);
            metric(summary,getString(R.string.fd_total_principal),format().amount(all.principal),true);
            summary.addView(text(getString(R.string.fd_count,all.count),13,false));
            FixedDepositReport.Totals near=FixedDepositReport.total(FixedDepositReport.between(outstanding,today,today.plusDays(90)));
            FixedDepositReport.Totals overdue=FixedDepositReport.total(FixedDepositReport.overdue(outstanding,today));
            LinearLayout row=new ResponsiveMetricRow(this,false);
            LinearLayout n=vertical(),o=vertical();
            metric(n,getString(R.string.fd_due_90),format().amount(near.principal),true);
            metric(o,getString(R.string.fd_overdue_principal),format().amount(overdue.principal),true);
            row.addView(n,new LinearLayout.LayoutParams(0,-2,1));row.addView(o,new LinearLayout.LayoutParams(0,-2,1));
            summary.addView(row,new LinearLayout.LayoutParams(-1,-2));
        }
        if(maturity)periodSelector();
        for(Map.Entry<String,List<FixedDeposit>> currency:currencies.entrySet()){
            String key=currency.getKey();List<FixedDeposit> selected=currency.getValue();
            if(maturity)selected=periodIndex==5?FixedDepositReport.overdue(selected,today):
                    FixedDepositReport.between(selected,periodIndex==4?customFrom:today,periodIndex==4?customTo:today.plusDays(new int[]{30,90,180,365}[periodIndex]));
            LinearLayout report=card();
            report.addView(text(getString(maturity?R.string.fd_maturity_schedule:R.string.fd_bank_summary),16,true));
            report.addView(text(currencyHeading(key),12,false));
            if(selected.isEmpty()){report.addView(text(getString(R.string.fd_no_period_deposits),13,false));continue;}
            int[] widths=reportWidths(selected);
            reportHeader(report,widths);
            if(maturity){
                for(Map.Entry<YearMonth,List<FixedDeposit>> month:FixedDepositReport.byMonth(selected).entrySet()){
                    report.addView(text(displayMonth(month.getKey()),15,true));rule(report,true);
                    for(Map.Entry<String,List<FixedDeposit>> bank:FixedDepositReport.byBank(month.getValue()).entrySet())
                        reportGroup(report,key+"|"+month.getKey()+"|"+bank.getKey(),bank.getKey(),bank.getValue(),widths);
                    totalRow(report,getString(R.string.fd_month_subtotal),FixedDepositReport.total(month.getValue()),widths);
                }
            }else{
                for(Map.Entry<String,List<FixedDeposit>> bank:FixedDepositReport.byBank(selected).entrySet())
                    reportGroup(report,key+"|bank|"+bank.getKey(),bank.getKey(),bank.getValue(),widths);
            }
            totalRow(report,getString(R.string.fd_grand_total),FixedDepositReport.total(selected),widths);
            report.addView(text(getString(R.string.fd_report_basis),12,false));
        }
    }
    private String currencyHeading(String currency){
        return format().amountHeading(getString(R.string.insights_amount),ReportCurrency.label(currency),
                getString(R.string.insights_lakh),getString(R.string.insights_million));
    }
    private void metric(LinearLayout parent,String label,String amount,boolean bold){
        parent.addView(text(label,12,bold));
        TextView v=text(amount,bold?17:14,bold);v.setFontFeatureSettings("tnum");
        v.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
        v.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        parent.addView(v,new LinearLayout.LayoutParams(-1,-2));
    }
    private void rule(LinearLayout parent,boolean strong){
        View line=new View(this);line.setBackgroundColor(getColor(R.color.chart_text));line.setAlpha(strong?.4f:.15f);
        parent.addView(line,new LinearLayout.LayoutParams(-1,dp(strong?2:1)));
    }
    private void totalsValues(LinearLayout parent,FixedDepositReport.Totals t,boolean bold){
        LinearLayout values=new ResponsiveMetricRow(this,false);
        LinearLayout principal=vertical(),maturity=vertical();
        metric(principal,getString(R.string.fd_principal),format().amount(t.principal),bold);
        metric(maturity,getString(R.string.fd_maturity_value),maturityValue(t),bold);
        values.addView(principal,new LinearLayout.LayoutParams(0,-2,1));
        values.addView(maturity,new LinearLayout.LayoutParams(0,-2,1));
        parent.addView(values,new LinearLayout.LayoutParams(-1,-2));
        if(t.missingMaturity>0)parent.addView(text(getString(R.string.fd_missing_maturity,t.missingMaturity),11,false));
    }

    private String maturityValue(FixedDepositReport.Totals t){
        return t.missingMaturity==t.count?"—":format().amount(t.knownMaturity)+(t.missingMaturity>0?" *":"");
    }
    private int naturalWidth(String value){
        TextView v=text(value,14,true);v.setFontFeatureSettings("tnum");
        v.measure(View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        return v.getMeasuredWidth()+dp(12);
    }
    private int[] reportWidths(List<FixedDeposit> rows){
        int[] w={Math.max(dp(92),naturalWidth(getString(R.string.fd_bank_short))),
                naturalWidth(getString(R.string.fd_principal)),naturalWidth(getString(R.string.fd_maturity_value))};
        List<FixedDepositReport.Totals> amounts=new ArrayList<>();
        amounts.add(FixedDepositReport.total(rows));
        for(List<FixedDeposit> group:FixedDepositReport.byBank(rows).values())amounts.add(FixedDepositReport.total(group));
        for(List<FixedDeposit> month:FixedDepositReport.byMonth(rows).values()){
            amounts.add(FixedDepositReport.total(month));
            for(List<FixedDeposit> bank:FixedDepositReport.byBank(month).values())amounts.add(FixedDepositReport.total(bank));
        }
        for(FixedDepositReport.Totals t:amounts){
            w[1]=Math.max(w[1],naturalWidth(format().amount(t.principal)));
            w[2]=Math.max(w[2],naturalWidth(maturityValue(t)));
        }
        return w;
    }
    private LinearLayout wideRow(String label,String principal,String maturity,int[] w,boolean bold){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
        String[] values={label,principal,maturity};
        for(int i=0;i<3;i++){
            TextView v=text(values[i],14,bold);v.setPadding(dp(3),dp(7),dp(5),dp(7));
            v.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
            v.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
            if(i>0){v.setGravity(Gravity.END);v.setFontFeatureSettings("tnum");}
            row.addView(v,i==0?new LinearLayout.LayoutParams(w[0],-2,1):new LinearLayout.LayoutParams(w[i],-2));
        }
        return row;
    }
    private void reportHeader(LinearLayout parent,int[] w){
        LinearLayout wide=wideRow(getString(R.string.fd_bank_short),getString(R.string.fd_principal),getString(R.string.fd_maturity_value),w,true);
        parent.addView(new ResponsiveReportTable(this,wide,new View(this),w[0]+w[1]+w[2]),new LinearLayout.LayoutParams(-1,-2));
        rule(parent,true);
    }
    private void reportRow(LinearLayout parent,String label,FixedDepositReport.Totals t,int[] w,boolean bold){
        LinearLayout wide=wideRow(label,format().amount(t.principal),maturityValue(t),w,bold);
        LinearLayout narrow=vertical();narrow.addView(text(label,14,true));totalsValues(narrow,t,bold);
        if(t.missingMaturity>0)narrow.removeViewAt(narrow.getChildCount()-1);
        parent.addView(new ResponsiveReportTable(this,wide,narrow,w[0]+w[1]+w[2]),new LinearLayout.LayoutParams(-1,-2));
        if(t.missingMaturity>0)parent.addView(text(getString(R.string.fd_missing_maturity,t.missingMaturity),11,false));
    }
    private void totalRow(LinearLayout parent,String label,FixedDepositReport.Totals t,int[] w){
        rule(parent,true);reportRow(parent,label+" · "+getString(R.string.fd_count,t.count),t,w,true);rule(parent,true);
    }
    private void reportGroup(LinearLayout parent,String id,String bank,List<FixedDeposit> rows,int[] w){
        LinearLayout group=vertical();boolean open=expandedGroups.contains(id);
        reportRow(group,bank+" · "+getString(R.string.fd_count,rows.size())+(open?" ▾":" ›"),FixedDepositReport.total(rows),w,false);
        group.setMinimumHeight(dp(48));group.setFocusable(true);
        group.setOnClickListener(v->{if(!expandedGroups.add(id))expandedGroups.remove(id);render();});
        parent.addView(group,new LinearLayout.LayoutParams(-1,-2));rule(parent,false);
        if(open)for(FixedDeposit f:rows){
            LinearLayout detail=vertical();detail.setPadding(dp(12),dp(4),0,dp(4));
            detail.addView(text(f.reference+" · "+f.holder,13,true));
            detail.addView(text(getString(R.string.fd_maturity)+": "+displayDate(f.maturity)+" · "+getString(statusLabel(f.status(LocalDate.now()))),12,false));
            Account account=linked(f);
            if(account!=null)detail.addView(text(getString(R.string.fd_linked_account,account.name),12,false));
            totalsValues(detail,FixedDepositReport.total(Collections.singletonList(f)),false);
            button(detail,R.string.fd_edit,()->edit(f));parent.addView(detail,new LinearLayout.LayoutParams(-1,-2));rule(parent,false);
        }
    }
    private void periodSelector(){
        LinearLayout p=card();p.addView(text(getString(R.string.fd_period),14,true));
        int[] labels={R.string.fd_next_30,R.string.fd_next_90,R.string.fd_next_180,R.string.fd_next_365,R.string.fd_custom_period,R.string.fd_overdue};
        MaterialButton b=new MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        b.setAllCaps(false);b.setSingleLine(false);b.setText(getString(labels[periodIndex])+" ▾");
        b.setOnClickListener(v->{
            String[] names=new String[labels.length];for(int i=0;i<labels.length;i++)names[i]=getString(labels[i]);
            new MaterialAlertDialogBuilder(this).setTitle(R.string.fd_period).setSingleChoiceItems(names,periodIndex,(d,i)->{
                d.dismiss();if(i==4)chooseCustomPeriod();else{periodIndex=i;expandedGroups.clear();render();}
            }).setNegativeButton(android.R.string.cancel,null).show();
        });p.addView(b,new LinearLayout.LayoutParams(-1,-2));
        LocalDate today=LocalDate.now();
        if(periodIndex!=5){
            LocalDate from=periodIndex==4?customFrom:today,to=periodIndex==4?customTo:today.plusDays(new int[]{30,90,180,365}[periodIndex]);
            p.addView(text(displayDate(from)+" — "+displayDate(to),12,false));
            if(periodIndex==4)button(p,R.string.fd_change_dates,this::chooseCustomPeriod);
        }
    }
    private void chooseCustomPeriod(){
        LinearLayout p=vertical();p.setPadding(dp(16),dp(8),dp(16),dp(8));
        EditText from=date(p,R.string.fd_period_from,customFrom),to=date(p,R.string.fd_period_to,customTo);
        AlertDialog dialog=new MaterialAlertDialogBuilder(this).setTitle(R.string.fd_custom_period).setView(p)
                .setPositiveButton(android.R.string.ok,null).setNegativeButton(android.R.string.cancel,null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            LocalDate start=LocalDate.parse(val(from)),end=LocalDate.parse(val(to));
            if(end.isBefore(start)){Toast.makeText(this,R.string.fd_invalid_period,Toast.LENGTH_LONG).show();return;}
            customFrom=start;customTo=end;periodIndex=4;expandedGroups.clear();dialog.dismiss();render();
        }));dialog.show();
    }
    private EditText field(LinearLayout p,int label,String value,int type){
        p.addView(text(getString(label),13,true));
        EditText v=new EditText(this);v.setInputType(type);v.setSingleLine(true);v.setText(value);p.addView(v);return v;
    }
    private static String val(EditText v){return v.getText().toString().trim();}
    private EditText date(LinearLayout p,int label,LocalDate value){
        EditText v=field(p,label,value.toString(),android.text.InputType.TYPE_CLASS_TEXT);
        v.setFocusable(false);v.setOnClickListener(w->{
            LocalDate d=LocalDate.parse(val(v));
            new DatePickerDialog(this,(picker,y,m,day)->v.setText(LocalDate.of(y,m+1,day).toString()),
                    d.getYear(),d.getMonthValue()-1,d.getDayOfMonth()).show();
        });return v;
    }
    private static String monetary(Long cents){
        return cents==null?"":BigDecimal.valueOf(cents,2).toPlainString();
    }
    private String linkLabel(FixedDepositAccountLink link){
        Account a=link.resolve(accounts,hierarchy,accountSource);
        if(a!=null)return a.name+(a.closed?" · "+getString(R.string.fd_closed_account):"");
        return link.name.isEmpty()?getString(R.string.fd_not_linked):getString(R.string.fd_link_unresolved,link.name);
    }
    /** Searchable selection, not editable free-text account linkage. */
    private void chooseAccount(java.util.function.Consumer<Account> onChoice){
        LinearLayout body=vertical();body.setPadding(dp(16),dp(4),dp(16),dp(8));
        EditText search=new EditText(this);search.setSingleLine(true);search.setHint(R.string.fd_search_account);body.addView(search);
        ListView list=new ListView(this);body.addView(list,new LinearLayout.LayoutParams(-1,dp(250)));
        List<Account> filtered=new ArrayList<>();
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,new ArrayList<>());
        list.setAdapter(adapter);
        Runnable update=()->{
            String query=val(search).toLowerCase(Locale.ROOT);
            filtered.clear();adapter.clear();
            filtered.add(null);adapter.add(getString(R.string.fd_not_linked));
            for(Account a:accounts)if(a.name.toLowerCase(Locale.ROOT).contains(query)){
                filtered.add(a);adapter.add(a.name+(a.closed?" · "+getString(R.string.fd_closed_account):""));
            }
            adapter.notifyDataSetChanged();
        };
        search.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){update.run();}
            @Override public void afterTextChanged(Editable e){}
        });
        AlertDialog dialog=new MaterialAlertDialogBuilder(this).setTitle(R.string.fd_account)
                .setView(body).setNegativeButton(android.R.string.cancel,null).create();
        list.setOnItemClickListener((a,v,position,id)->{Account chosen=filtered.get(position);dialog.dismiss();onChoice.accept(chosen);});
        update.run();dialog.show();
    }
    private void edit(FixedDeposit old){
        LinearLayout p=vertical();p.setPadding(dp(20),dp(8),dp(20),dp(12));
        int txt=android.text.InputType.TYPE_CLASS_TEXT,num=android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL;
        String base=settings.isKmySource()?settings.getBaseCurrency():"";if(base.isEmpty())base=settings.getCurrency();
        EditText bank=field(p,R.string.fd_bank,old==null?"":old.bank,txt);
        EditText holder=field(p,R.string.fd_holder,old==null?"":old.holder,txt);
        EditText number=field(p,R.string.fd_number,old==null?"":old.reference,txt);
        Account preselected=old==null?accountByName(accountFilter):null;
        final FixedDepositAccountLink[] link={old==null?FixedDepositAccountLink.choose(preselected,hierarchy,accountSource):FixedDepositAccountLink.of(old)};
        p.addView(text(getString(R.string.fd_account),13,true));
        MaterialButton account=new MaterialButton(this,null,com.google.android.material.R.attr.materialButtonOutlinedStyle);
        account.setAllCaps(false);account.setSingleLine(false);account.setText(linkLabel(link[0])+" ▾");p.addView(account,new LinearLayout.LayoutParams(-1,-2));
        EditText currency=field(p,R.string.fd_currency,old==null?(preselected==null?base:accountCurrency(preselected)):old.currency,txt);
        account.setOnClickListener(v->chooseAccount(a->{
            link[0]=FixedDepositAccountLink.choose(a,hierarchy,accountSource);account.setText(linkLabel(link[0])+" ▾");
            if(old==null&&a!=null)currency.setText(accountCurrency(a));
        }));
        p.addView(text(getString(R.string.fd_link_note),12,false));
        EditText principal=field(p,R.string.fd_principal,old==null?"":monetary(old.principal),num);
        EditText start=date(p,R.string.fd_start,old==null?LocalDate.now():old.start);
        EditText maturity=date(p,R.string.fd_maturity,old==null?LocalDate.now().plusYears(1):old.maturity);
        EditText rate=field(p,R.string.fd_rate,old==null||old.rate==null?"":old.rate.toPlainString(),num);
        p.addView(text(getString(R.string.fd_method),13,true));
        Spinner method=new Spinner(this);
        int[] methodIds={R.string.fd_method_unknown,R.string.fd_method_simple,R.string.fd_method_monthly,
                R.string.fd_method_quarterly,R.string.fd_method_annual,R.string.fd_method_payout,R.string.fd_method_other};
        String[] methods=new String[methodIds.length];for(int i=0;i<methods.length;i++)methods[i]=getString(methodIds[i]);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,methods);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);method.setAdapter(adapter);
        method.setSelection(old==null?0:old.method.ordinal());p.addView(method);
        EditText amount=field(p,R.string.fd_maturity_amount,old==null?"":monetary(old.maturityAmount),num);
        EditText tax=field(p,R.string.fd_tds,old==null?"":monetary(old.taxWithheld),num);
        p.addView(text(getString(R.string.fd_interest_note),12,false));
        CheckBox reminder=new CheckBox(this);reminder.setText(R.string.fd_reminder);reminder.setChecked(old==null||old.reminder);p.addView(reminder);
        EditText lead=field(p,R.string.fd_remind_days,old==null?"7":Integer.toString(old.leadDays),android.text.InputType.TYPE_CLASS_NUMBER);
        CheckBox settled=new CheckBox(this);settled.setText(R.string.fd_settled);settled.setChecked(old!=null&&old.settled);p.addView(settled);
        ScrollView scroll=new ScrollView(this);scroll.addView(p);
        MaterialAlertDialogBuilder builder=new MaterialAlertDialogBuilder(this).setTitle(old==null?R.string.fd_add:R.string.fd_edit)
                .setView(scroll).setPositiveButton(R.string.fd_save,null).setNegativeButton(android.R.string.cancel,null);
        if(old!=null)builder.setNeutralButton(R.string.fd_delete,(d,w)->confirmDelete(old));
        AlertDialog dialog=builder.create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            FixedDeposit f;
            try{
                f=new FixedDeposit(old==null?UUID.randomUUID().toString():old.id,val(bank),val(holder),val(number),link[0].name,
                    val(currency),FixedDeposit.cents(val(principal)),LocalDate.parse(val(start)),LocalDate.parse(val(maturity)),
                    val(rate).isEmpty()?null:FixedDeposit.decimal(val(rate)),FixedDeposit.Method.values()[method.getSelectedItemPosition()],
                    val(amount).isEmpty()?null:FixedDeposit.cents(val(amount)),val(tax).isEmpty()?null:FixedDeposit.cents(val(tax)),
                    settled.isChecked(),reminder.isChecked(),Integer.parseInt(val(lead)),link[0].key,link[0].source);
            }catch(RuntimeException e){Toast.makeText(this,R.string.fd_invalid,Toast.LENGTH_LONG).show();return;}
            for(FixedDeposit x:deposits)if(!x.id.equals(f.id)&&x.sameReference(f)){
                Toast.makeText(this,R.string.fd_duplicate,Toast.LENGTH_LONG).show();return;
            }
            List<FixedDeposit> next=new ArrayList<>(deposits);next.removeIf(x->x.id.equals(f.id));next.add(f);
            try{store.save(next);}catch(RuntimeException e){Toast.makeText(this,R.string.fd_error,Toast.LENGTH_LONG).show();return;}
            dialog.dismiss();FixedDepositReminder.apply(this);render();
            if(f.reminder&&!f.settled)checkPermission();
        }));
        dialog.show();
    }
    private void confirmDelete(FixedDeposit old){
        new MaterialAlertDialogBuilder(this).setTitle(R.string.fd_delete).setMessage(R.string.fd_delete_confirm)
                .setPositiveButton(R.string.fd_delete,(d,w)->{
                    List<FixedDeposit> next=new ArrayList<>(deposits);next.removeIf(f->f.id.equals(old.id));
                    try{store.save(next);FixedDepositReminder.apply(this);render();}
                    catch(RuntimeException e){Toast.makeText(this,R.string.fd_error,Toast.LENGTH_LONG).show();}
                }).setNegativeButton(android.R.string.cancel,null).show();
    }
    private void checkPermission(){
        if(Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(this,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},8121);
        else if(!NotificationManagerCompat.from(this).areNotificationsEnabled())
            Toast.makeText(this,R.string.fd_notifications_off,Toast.LENGTH_LONG).show();
    }
}
