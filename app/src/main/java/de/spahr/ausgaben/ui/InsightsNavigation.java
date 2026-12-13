package de.spahr.ausgaben.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import de.spahr.ausgaben.R;

/** Fixed five-position navigation, with an action (not a destination) in the centre. */
public final class InsightsNavigation extends LinearLayout {
    public static final int HOME=0, ACCOUNTS=1, ADD=2, INVESTMENTS=3, REPORTS=4;
    public interface Listener { void onNavigate(int destination); }
    private final LinearLayout[] tiles=new LinearLayout[5];
    private final ImageView[] icons=new ImageView[5];
    private final TextView[] labels=new TextView[5];

    public InsightsNavigation(Context context,Listener listener){
        super(context);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(0,dp(3),0,dp(3));
        setBackgroundColor(context.getColor(R.color.insights_nav_background));
        setElevation(dp(3));
        int[] names={R.string.insights_home,R.string.insights_accounts,R.string.insights_nav_add,
                R.string.insights_investments,R.string.insights_reports};
        int[] images={R.drawable.ic_insights_home,R.drawable.ic_wallet,R.drawable.ic_add,R.drawable.ic_chart,R.drawable.ic_pie};
        for(int i=0;i<5;i++){
            final int destination=i;
            LinearLayout tile=new LinearLayout(context);tile.setOrientation(VERTICAL);tile.setGravity(Gravity.CENTER);
            tile.setMinimumHeight(dp(64));tile.setFocusable(true);tile.setClickable(true);
            TypedValue selectable=new TypedValue();
            if(context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground,selectable,true))
                tile.setForeground(context.getDrawable(selectable.resourceId));
            tile.setContentDescription(context.getString(i==ADD?R.string.insights_nav_add_description:names[i]));
            tile.setOnClickListener(v->listener.onNavigate(destination));
            ImageView image=new ImageView(context);image.setImageResource(images[i]);
            image.setScaleType(ImageView.ScaleType.CENTER);image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams iconLp=new LinearLayout.LayoutParams(dp(40),dp(40));
            tile.addView(image,iconLp);
            TextView label=new TextView(context);label.setText(names[i]);label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);label.setHorizontallyScrolling(false);label.setMaxLines(1);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setTextSize(12);label.setIncludeFontPadding(false);
            label.setAutoSizeTextTypeUniformWithConfiguration(10,12,1,TypedValue.COMPLEX_UNIT_SP);
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams labelLp=new LinearLayout.LayoutParams(-1,-2);labelLp.topMargin=dp(2);
            tile.addView(label,labelLp);
            addView(tile,new LinearLayout.LayoutParams(0,-1,1));
            tiles[i]=tile;icons[i]=image;labels[i]=label;
        }
        compactLabels(getResources().getConfiguration().screenWidthDp);
        select(HOME);
    }

    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);
        if(w>0)compactLabels(Math.round(w/getResources().getDisplayMetrics().density));
    }

    private void compactLabels(int widthDp){
        boolean narrow=widthDp<360||getResources().getConfiguration().fontScale>1.15f;
        labels[INVESTMENTS].setText(narrow?R.string.insights_nav_invest_short:R.string.insights_investments);
    }

    public void select(int selected){
        for(int i=0;i<5;i++){
            boolean active=i==selected&&i!=ADD;
            int color=getContext().getColor(active?R.color.insights_nav_selected:R.color.insights_nav_text);
            tiles[i].setSelected(active);
            labels[i].setTextColor(color);
            labels[i].setTypeface(null,active?Typeface.BOLD:Typeface.NORMAL);
            icons[i].setColorFilter(i==ADD?Color.WHITE:color);
            if(i==ADD){
                GradientDrawable circle=new GradientDrawable();circle.setShape(GradientDrawable.OVAL);
                circle.setColor(getContext().getColor(R.color.insights_nav_add));icons[i].setBackground(circle);
            }else icons[i].setBackground(null);
        }
    }

    private int dp(int value){return Ui.dp(getContext(),value);}
}
