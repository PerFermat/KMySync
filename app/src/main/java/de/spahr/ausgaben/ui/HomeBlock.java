package de.spahr.ausgaben.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.android.material.card.MaterialCardView;
import de.spahr.ausgaben.R;

/** Header is always visible. The entire financial content is removed from layout and accessibility when collapsed. */
public final class HomeBlock extends MaterialCardView {
    public final LinearLayout body;
    private final LinearLayout header;
    private final ImageView chevron;
    private final String title;
    public HomeBlock(Context c,String title,boolean collapsed,Runnable toggle){
        super(c);this.title=title;
        setCardBackgroundColor(c.getColor(R.color.home_card));
        setRadius(dp(12));setCardElevation(dp(1));setStrokeWidth(0);
        LinearLayout content=new LinearLayout(c);content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12),dp(4),dp(12),dp(6));
        header=new LinearLayout(c);header.setGravity(Gravity.CENTER_VERTICAL);header.setMinimumHeight(dp(40));
        TextView label=new TextView(c);label.setText(title);label.setTextSize(14);label.setTypeface(null,Typeface.BOLD);
        label.setTextColor(c.getColor(R.color.home_text));header.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        chevron=new ImageView(c);chevron.setImageResource(R.drawable.ic_home_chevron);
        chevron.setColorFilter(c.getColor(R.color.home_secondary));
        header.addView(chevron,new LinearLayout.LayoutParams(dp(24),dp(24)));
        header.setFocusable(true);header.setOnClickListener(v->toggle.run());
        content.addView(header);
        body=new LinearLayout(c);body.setOrientation(LinearLayout.VERTICAL);
        content.addView(body,new LinearLayout.LayoutParams(-1,-2));addView(content);
        setCollapsed(collapsed);
    }
    public void setCollapsed(boolean collapsed){
        body.setVisibility(collapsed?View.GONE:View.VISIBLE);
        body.setImportantForAccessibility(collapsed?View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS:View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        chevron.setRotation(collapsed?0:180);
        header.setContentDescription(getContext().getString(collapsed?R.string.home_expand:R.string.home_collapse,title));
    }
    private int dp(int value){return Ui.dp(getContext(),value);}
}
