package de.spahr.ausgaben.ui;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

/** Selects a fully readable record layout when the actual available width cannot fit the table. */
public final class ResponsiveReportTable extends LinearLayout {
    private final View wide,narrow;
    private final int minimumWidth;
    public ResponsiveReportTable(Context context,View wide,View narrow,int minimumWidth){
        super(context);setOrientation(VERTICAL);
        this.wide=wide;this.narrow=narrow;this.minimumWidth=minimumWidth;
        addView(wide,new LayoutParams(-1,-2));addView(narrow,new LayoutParams(-1,-2));
        narrow.setVisibility(GONE);
    }
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int width=MeasureSpec.getSize(widthSpec)-getPaddingLeft()-getPaddingRight();
        boolean compact=MeasureSpec.getMode(widthSpec)!=MeasureSpec.UNSPECIFIED&&width<minimumWidth;
        wide.setVisibility(compact?GONE:VISIBLE);
        narrow.setVisibility(compact?VISIBLE:GONE);
        super.onMeasure(widthSpec,heightSpec);
    }
}
