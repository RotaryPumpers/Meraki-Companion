package com.rotarypumpers.meraki;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;

/** Light surfaces for app-owned dialogs; does not change the recording screens. */
final class LightDialogs {
    private static final int INK=0xff16201b, MUTED=0xff5b6860, GREEN=0xff2e7a52;
    static Context context(Context owner){return new ContextThemeWrapper(owner,R.style.CompanionLightDialog);}
    static AlertDialog.Builder builder(Context owner){return new Builder(owner);}
    private static final class Builder extends AlertDialog.Builder {
        Builder(Context owner){super(owner,R.style.CompanionLightDialog);}
        @Override public AlertDialog.Builder setTitle(CharSequence title){
            Context c=getContext();
            LinearLayout header=new LinearLayout(c);
            header.setGravity(android.view.Gravity.CENTER_VERTICAL);
            header.setPadding(dp(c,18),dp(c,14),dp(c,18),dp(c,6));
            TextView badge=new TextView(c);
            badge.setText("MC");badge.setTextSize(11);badge.setTextColor(GREEN);badge.setBackground(rowSurface());
            badge.setPadding(dp(c,6),dp(c,5),dp(c,6),dp(c,5));header.addView(badge);
            TextView heading=new TextView(c);heading.setTypeface(c.getResources().getFont(R.font.space_grotesk));
            heading.setText(title);heading.setTextColor(INK);heading.setTextSize(19);heading.setPadding(dp(c,8),0,0,0);
            header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
            return super.setCustomTitle(header);
        }
        @Override public AlertDialog.Builder setItems(CharSequence[] items,android.content.DialogInterface.OnClickListener listener){
            return super.setAdapter(new MenuRows(getContext(),items),listener);
        }
        @Override public AlertDialog create(){
            AlertDialog dialog=super.create();ListView list=dialog.getListView();
            if(list!=null){list.setDivider(null);list.setDividerHeight(0);
                list.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or_,ob)->{
                    for(int i=0;i<list.getChildCount();i++){
                        View row=list.getChildAt(i);
                        if(row instanceof CheckedTextView && !(row.getBackground() instanceof android.graphics.drawable.InsetDrawable)){
                            CheckedTextView checked=(CheckedTextView)row;checked.setTextColor(GREEN);checked.setTextSize(16);
                            checked.setBackground(new android.graphics.drawable.InsetDrawable(rowSurface(),dp(getContext(),12),dp(getContext(),3),dp(getContext(),12),dp(getContext(),3)));
                            checked.setMinHeight(dp(getContext(),52));
                        }
                    }
                });
            }
            dialog.getWindow().getDecorView().addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
                public void onViewAttachedToWindow(View v){
                    int id=getContext().getResources().getIdentifier("alertTitle","id","android");
                    TextView title=dialog.findViewById(id);
                    android.graphics.Typeface font=getContext().getResources().getFont(R.font.space_grotesk);
                    if(title!=null){title.setTypeface(font);title.setSingleLine(false);title.setTextSize(18);}
                    for(int which:new int[]{-1,-2,-3}){
                        Button b=dialog.getButton(which);
                        if(b!=null){b.setAllCaps(false);b.setTypeface(font);b.setSingleLine(false);b.setTextColor(GREEN);}
                    }
                    TextView message=dialog.findViewById(android.R.id.message);
                    if(message!=null)message.setTypeface(font);
                }
                public void onViewDetachedFromWindow(View v){}
            });
            return dialog;
        }
        @Override public AlertDialog.Builder setView(View view){
            prepare(view);
            if(view instanceof LinearLayout || view instanceof DatePicker || view instanceof TimePicker){
                ScrollView viewport=new ScrollView(getContext());
                viewport.addView(view);
                return super.setView(viewport);
            }
            return super.setView(view);
        }
    }
    private static int dp(Context c,int value){return Math.round(value*c.getResources().getDisplayMetrics().density);}
    private static GradientDrawable rowSurface(){GradientDrawable s=new GradientDrawable();s.setColor(0xffe7f2eb);s.setCornerRadius(12);return s;}
    private static final class MenuRows extends BaseAdapter {
        private final Context owner;private final CharSequence[] items;
        MenuRows(Context c,CharSequence[] values){owner=c;items=values.clone();}
        public int getCount(){return items.length;}
        public Object getItem(int i){return items[i];}
        public long getItemId(int i){return i;}
        public View getView(int i,View recycled,ViewGroup parent){
            FrameLayout frame=new FrameLayout(owner);frame.setPadding(dp(owner,16),dp(owner,3),dp(owner,16),dp(owner,3));
            TextView label=new TextView(owner);label.setTypeface(owner.getResources().getFont(R.font.space_grotesk));label.setText(items[i]);label.setTextColor(GREEN);label.setTextSize(16);
            label.setGravity(android.view.Gravity.CENTER_VERTICAL);label.setMinHeight(dp(owner,48));
            label.setPadding(dp(owner,16),dp(owner,10),dp(owner,16),dp(owner,10));label.setBackground(rowSurface());
            frame.addView(label,new FrameLayout.LayoutParams(-1,-2));return frame;
        }
    }
    private static void prepare(View view){
        restyle(view);
        // Some menus append their action buttons after create() and before show().
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){restyle(v);}
            public void onViewDetachedFromWindow(View v){}
        });
    }
    private static void restyle(View view){
        if(view instanceof LinearLayout || view instanceof ScrollView || view instanceof FrameLayout)
            view.setBackgroundColor(Color.TRANSPARENT);
        if(view instanceof TextView){
            TextView text=(TextView)view;text.setTextColor(INK);text.setHintTextColor(MUTED);text.setTypeface(view.getResources().getFont(R.font.space_grotesk));if(text instanceof Button)((Button)text).setAllCaps(false);
        }
        if(view instanceof EditText){view.setBackgroundTintList(ColorStateList.valueOf(GREEN));}
        if(view instanceof CompoundButton){((CompoundButton)view).setButtonTintList(ColorStateList.valueOf(GREEN));}
        if(view instanceof Button && !(view instanceof CompoundButton)){
            GradientDrawable surface=new GradientDrawable();surface.setColor(0xffe7f2eb);
            surface.setCornerRadius(12*view.getResources().getDisplayMetrics().density);
            view.setBackground(surface);((Button)view).setTextColor(GREEN);((Button)view).setTextSize(16);
            if(view.getLayoutParams() instanceof LinearLayout.LayoutParams){LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)view.getLayoutParams();lp.topMargin=dp(view.getContext(),3);lp.bottomMargin=dp(view.getContext(),3);view.setLayoutParams(lp);}
        }
        if(view instanceof NumberPicker && android.os.Build.VERSION.SDK_INT>=29)
            ((NumberPicker)view).setTextColor(INK);
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++)restyle(group.getChildAt(i));}
    }
    private LightDialogs(){}
}
