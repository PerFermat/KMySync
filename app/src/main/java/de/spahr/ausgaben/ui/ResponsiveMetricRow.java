package de.spahr.ausgaben.ui;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

/** Equal columns only when every child fits its measured natural width.
 * Otherwise all values receive the full available width. */
public final class ResponsiveMetricRow extends LinearLayout {
    private final boolean forceVertical;
    public ResponsiveMetricRow(Context context,boolean forceVertical){
        super(context);this.forceVertical=forceVertical;
        setOrientation(forceVertical?VERTICAL:HORIZONTAL);
    }
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int available=MeasureSpec.getSize(widthSpec)-getPaddingLeft()-getPaddingRight();
        // Even a short label needs a practical minimum column width on a phone.
        int widest=Ui.dp(getContext(),80),count=0,margins=0;
        int natural=MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED);
        for(int i=0;i<getChildCount();i++){
            View child=getChildAt(i);if(child.getVisibility()==GONE)continue;
            child.measure(natural,natural);
            LayoutParams lp=(LayoutParams)child.getLayoutParams();
            widest=Math.max(widest,child.getMeasuredWidth());
            margins+=lp.leftMargin+lp.rightMargin;count++;
        }
        boolean vertical=forceVertical||(MeasureSpec.getMode(widthSpec)!=MeasureSpec.UNSPECIFIED&&
                (long)widest*count+margins>available);
        int desired=vertical?VERTICAL:HORIZONTAL;
        if(getOrientation()!=desired)setOrientation(desired);
        for(int i=0;i<getChildCount();i++){
            LayoutParams lp=(LayoutParams)getChildAt(i).getLayoutParams();
            lp.width=vertical?LayoutParams.MATCH_PARENT:0;lp.weight=vertical?0:1;
        }
        super.onMeasure(widthSpec,heightSpec);
    }
}
