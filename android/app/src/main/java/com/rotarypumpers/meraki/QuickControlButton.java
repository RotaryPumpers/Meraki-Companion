package com.rotarypumpers.meraki;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Two independently measured lines inside a single accessible button. */
final class QuickControlButton extends LinearLayout {
    private TextView label;
    private TextView value;
    private final int stroke;
    private Boolean changed;

    QuickControlButton(Context context, String name, Typeface face) {
        super(context);
        float density = getResources().getDisplayMetrics().density;
        int padding = Math.round(4 * density);
        stroke = Math.max(1, Math.round(density));
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        setMinimumHeight(Math.round(44 * density));
        setPadding(padding, padding, padding, padding);
        setFocusable(true);
        label = line(name, 11, face);
        value = line("—", 13, Typeface.create("sans-serif-medium", Typeface.NORMAL));
        display("—", false);
    }

    void design(float labelSize,float valueSize) {
        String name=label.getText().toString(), current=value.getText().toString();
        removeAllViews();
        android.app.Activity activity=(android.app.Activity)getContext();
        label=new DesignBoard.Fit(activity,name,labelSize,CompanionPalette.MUTED,false,Gravity.CENTER);
        value=new DesignBoard.Fit(activity,current,valueSize,CompanionPalette.TEXT,true,Gravity.CENTER);
        label.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        value.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(label,new LayoutParams(LayoutParams.MATCH_PARENT,0,1));
        addView(value,new LayoutParams(LayoutParams.MATCH_PARENT,0,1));
        setPadding(Math.round(getResources().getDisplayMetrics().density*4),0,Math.round(getResources().getDisplayMetrics().density*4),0);
    }

    private TextView line(String text, int size, Typeface typeface) {
        TextView line = new TextView(getContext());
        line.setAllCaps(false);
        line.setMinHeight(0);
        line.setMinimumHeight(0);
        line.setIncludeFontPadding(false);
        line.setPadding(0, 0, 0, 0);
        line.setSingleLine(true);
        line.setGravity(Gravity.CENTER);
        line.setTypeface(typeface);
        line.setTextSize(size);
        line.setText(text);
        line.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(line, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        return line;
    }

    void display(String text, boolean isChanged) {
        if (!text.contentEquals(value.getText()) || changed == null) {
            value.setText(text);
            setContentDescription(label.getText() + ", " + text);
        }
        if (Boolean.valueOf(isChanged).equals(changed)) return;
        changed = isChanged;
        label.setTextColor(isChanged ? Color.WHITE : CompanionPalette.MUTED);
        value.setTextColor(isChanged ? Color.WHITE : CompanionPalette.TEXT);
        GradientDrawable outline = new GradientDrawable();
        outline.setCornerRadius(getResources().getDisplayMetrics().density * 24);
        outline.setStroke(stroke, CompanionPalette.SAGE);
        outline.setColor(isChanged ? CompanionPalette.SAGE : CompanionPalette.CARD);
        setBackground(outline);
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        if (!(label instanceof DesignBoard.Fit) && MeasureSpec.getMode(widthSpec) == MeasureSpec.EXACTLY) {
            int available = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
            if (available > 0) {
                fitWidth(label, available);
                fitWidth(value, available);
            }
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    // Preserve sp height on narrow displays. Condense only a line that would overflow.
    private static void fitWidth(TextView line, int available) {
        float width = line.getPaint().measureText(line.getText().toString()) / line.getTextScaleX();
        float scale = width > available ? (available - 1f) / width : 1f;
        if (scale > 0 && Math.abs(scale - line.getTextScaleX()) > .001f) line.setTextScaleX(scale);
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(Button.class.getName());
    }
}
