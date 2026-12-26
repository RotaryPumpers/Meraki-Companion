package com.rotarypumpers.meraki;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import android.content.*;import android.graphics.Color;import android.graphics.Typeface;import android.graphics.drawable.GradientDrawable;import org.json.*;import java.util.*;import java.util.concurrent.*;import java.time.YearMonth;import java.time.ZoneId;import java.time.format.DateTimeFormatter;import java.io.*;import com.rotarypumpers.meraki.core.*;


/** Extracted Build 149 activity operations; activity remains the state and lock owner. */
final class ActivityUi {
    private ActivityUi() {}
    static int dp(MainActivity __activity, int n) {return (int)(n*__activity.getResources().getDisplayMetrics().density);}

    static TextView text(MainActivity __activity, String s, int size, int color) {TextView v=new TextView(__activity);v.setText(s);v.setTextSize(size);v.setTypeface(__activity.face);v.setTextColor(color);v.setPadding(0,__activity.dp(7),0,__activity.dp(7));return v;}

    static Button button(MainActivity __activity, String s, Runnable action) {
        Button b=new Button(__activity);b.setText(s);b.setTypeface(__activity.face);b.setTextSize(14);b.setAllCaps(false);b.setSingleLine(false);b.setHorizontallyScrolling(false);b.setGravity(Gravity.CENTER);b.setTextColor(new android.content.res.ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{0xff7a8980,com.rotarypumpers.meraki.MainActivity.GOLD}));b.setMinHeight(__activity.dp(48));b.setMinimumHeight(__activity.dp(48));b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(__activity.dp(12),__activity.dp(8),__activity.dp(12),__activity.dp(8));
        GradientDrawable shape=new GradientDrawable();shape.setColor(CompanionPalette.SURFACE);shape.setCornerRadius(__activity.dp(24));
        b.setBackgroundTintList(null);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x332e7d55),shape,null));
        b.setOnClickListener(v->{if(!__activity.blockDuringRecipe())action.run();});return b;
    }

    static void actions(MainActivity __activity, LinearLayout parent, Button... buttons) {
        // Keep one container child so recipe navigation can safely replace page content.
        LinearLayout group=new LinearLayout(__activity);group.setOrientation(LinearLayout.VERTICAL);
        float available=__activity.getResources().getConfiguration().screenWidthDp-36;
        int columns=(__activity.getResources().getConfiguration().fontScale>1.15f||available/buttons.length<80)?2:buttons.length;
        for(int start=0;start<buttons.length;start+=columns){LinearLayout row=new LinearLayout(__activity);row.setGravity(Gravity.CENTER_VERTICAL);
            for(int i=start;i<Math.min(start+columns,buttons.length);i++){LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-2,1);if(i>start)bp.leftMargin=__activity.dp(8);row.addView(buttons[i],bp);}
            LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=__activity.dp(4);rp.bottomMargin=__activity.dp(4);group.addView(row,rp);
        }
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=__activity.dp(4);lp.bottomMargin=__activity.dp(4);parent.addView(group,lp);
    }

    static void showPage(MainActivity __activity, int page) {
        __activity.closeDetailPage();final int restoreJournalY=__activity.journalScrollY;__activity.currentPage=page;
        LinearLayout shell=new LinearLayout(__activity);shell.setOrientation(LinearLayout.VERTICAL);shell.setBackgroundColor(com.rotarypumpers.meraki.MainActivity.BG);
        shell.setOnApplyWindowInsetsListener((v,insets)->{shell.setPadding(0,insets.getSystemWindowInsetTop(),0,insets.getSystemWindowInsetBottom());return insets;});
        __activity.body=new LinearLayout(__activity);__activity.body.setOrientation(LinearLayout.VERTICAL);
        __activity.plusLive=null;__activity.dashboard=null;__activity.recordNav=null;__activity.recordTabs=null;if(page!=0)__activity.dashboardSaved=null;
        ScrollView scroll;
        if(page==0){
            shell.addView(__activity.body,new LinearLayout.LayoutParams(-1,0,1));__activity.setContentView(shell);
            LinearLayout visible=__activity.body;__activity.body=new LinearLayout(__activity);__activity.body.setOrientation(LinearLayout.VERTICAL);
            __activity.compactRecord();__activity.body=visible;
            __activity.dashboard=new RecordDashboard(__activity,__activity.body,new RecordDashboard.Actions(){
                public View cover(JSONObject r){return __activity.recipeCover(r);}
                public void action(String name,int index,JSONObject item){__activity.dashboardAction(name,index,item);}
            });
            __activity.dashboardRefresh();__activity.recordNav=shell;__activity.dashboardHandler.removeCallbacks(__activity.dashboardTick);__activity.dashboardHandler.post(__activity.dashboardTick);
        }else{
            scroll=new ScrollView(__activity);scroll.setVerticalScrollBarEnabled(false);scroll.setFillViewport(true);
            if(page==1)scroll.setOnScrollChangeListener((View v,int x,int y,int oldX,int oldY)->__activity.journalScrollY=y);
            scroll.addView(__activity.body);
            if(page==1){
                FrameLayout frame=new FrameLayout(__activity);frame.addView(scroll,new FrameLayout.LayoutParams(-1,-1));shell.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
                // Keep the journal viewport clear of the floating button at every scroll position.
                scroll.setPadding(0,0,0,__activity.dp(88));scroll.setClipToPadding(true);
                TextView add=new TextView(__activity);add.setText("+");add.setTextSize(32);add.setTextColor(Color.WHITE);add.setGravity(Gravity.CENTER);add.setContentDescription("Add shot");add.setTag("add-shot-fab");add.setBackground(new RedesignUi(__activity).shape(CompanionPalette.DARK_GREEN,0,28));add.setOnClickListener(v->ManualShotsScreen.edit(__activity,null));add.setFocusable(true);
                FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(__activity.dp(56),__activity.dp(56),Gravity.BOTTOM|Gravity.END);pos.setMargins(0,0,__activity.dp(16),__activity.dp(16));frame.addView(add,pos);
            }else shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
            __activity.setContentView(shell);
            ApprovedPages pages=__activity.approvedPages();
            if(page==1){
                RecapScreen.addInvitation(__activity,__activity.body);
                DesignBoard board=pages.shots(__activity.shots,__activity.selectedRecipe,__activity.journalFilter,__activity.journalOldest,__activity.journalQuery,__activity.journalLimit);__activity.body.addView(board,-1,board.hasFlow()?-2:__activity.dp(board.end-40));
                if(JournalBrowse.select(__activity.shots,__activity.journalQuery,__activity.journalFilter,__activity.journalOldest).length()>__activity.journalLimit){
                    LinearLayout more=new LinearLayout(__activity);more.setOrientation(LinearLayout.VERTICAL);more.setPadding(__activity.dp(14),0,__activity.dp(14),__activity.dp(12));__activity.body.addView(more);
                    more.addView(new RedesignUi(__activity).button("Show 30 more",false,()->{__activity.journalLimit+=30;__activity.show(true);}));
                }
                scroll.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener(){public void onGlobalLayout(){if(scroll.getViewTreeObserver().isAlive())scroll.getViewTreeObserver().removeOnGlobalLayoutListener(this);scroll.scrollTo(0,restoreJournalY);}});
            }else if(page==2){
                try{
                    JSONArray all=__activity.recipes.load();List<JSONObject> list=new ArrayList<>();JSONObject featured=null;
                    for(int i=0;i<all.length();i++){JSONObject r=all.getJSONObject(i);
                        if(!(r.optString("name")+" "+r.optString("notes")+" "+r.optString("group")+" "+RecipeOrganization.tags(r)).toLowerCase(Locale.ROOT).contains(__activity.recipeQuery.toLowerCase(Locale.ROOT)))continue;
                        list.add(r);if(r.optString("id").equals(__activity.viewingRecipe))featured=r;}
                    if(featured==null&&__activity.selectedRecipe!=null)for(JSONObject r:list)if(r.optString("id").equals(__activity.selectedRecipe.optString("id")))featured=r;
                    if(featured==null&&!list.isEmpty())featured=list.get(0);
                    JSONObject shot=DialInScreen.latestForRecipe(__activity.shots,featured);
                    DialIn.Advice advice=shot==null?null:__activity.dialAdvice(shot);
                    DesignBoard board=pages.recipes(list,featured,__activity.selectedRecipe,shot,advice,DialInScreen.isCurrentHint(__activity,shot));__activity.body.addView(board,-1,board.hasFlow()?-2:__activity.dp(board.end-40));new RecipeOrganizationUi(__activity).add(__activity.body,list,featured,__activity.selectedRecipe);
                }catch(Exception e){__activity.toast("Recipes could not be read");}
            }else if(page==4){
                __activity.healthPage=new MaintenancePage(__activity,__activity.maintenance,__activity.usage,__activity::showMaintenance,()->{try{__activity.showUsageTotals(__activity.usage.summary());}catch(Exception e){__activity.toast("Totals unavailable");}});
                __activity.healthPage.showApproved(__activity.body,__activity::toolsMenu);__activity.updateBoiler();
            }
        }
        __activity.addTabBar(shell,page);
    }

    static ImageButton settingsButton(MainActivity __activity) {
        ImageButton gear=new ImageButton(__activity);
        gear.setImageResource(R.drawable.menu_gear);
        gear.setColorFilter(com.rotarypumpers.meraki.MainActivity.GOLD);
        gear.setBackgroundColor(Color.TRANSPARENT);
        gear.setContentDescription("App tools and settings");
        gear.setOnClickListener(v->__activity.toolsMenu());
        return gear;
    }

    static LinearLayout pageHeader(MainActivity __activity, String title, boolean back) {
        LinearLayout header=new LinearLayout(__activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading=__activity.text(title,22,com.rotarypumpers.meraki.MainActivity.FG);
        if(back){ImageButton arrow=new ImageButton(__activity);arrow.setImageResource(R.drawable.back_arrow);arrow.setBackgroundColor(Color.TRANSPARENT);arrow.setColorFilter(CompanionPalette.ACCENT);arrow.setContentDescription("Back to shots");arrow.setOnClickListener(v->__activity.show(true));header.addView(arrow,new LinearLayout.LayoutParams(__activity.dp(48),__activity.dp(48)));}
        heading.setTypeface(__activity.serifFace);
        if(back){
            heading.setContentDescription("Shot details, back to Shots");
            heading.setOnClickListener(v->__activity.show(true));
        }
        header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        header.addView(__activity.settingsButton(),new LinearLayout.LayoutParams(__activity.dp(48),__activity.dp(48)));
        return header;
    }

    static void addTabBar(MainActivity __activity, LinearLayout shell, int page) {
        LinearLayout nav=new LinearLayout(__activity);nav.setPadding(__activity.dp(4),__activity.dp(6),__activity.dp(4),0);nav.setBackgroundColor(com.rotarypumpers.meraki.MainActivity.BG);nav.setTag("approved:tabs");
        String[] labels={"Record","Shots","Recipes","Care"};int[] pages={0,1,2,4};int[] icons={R.drawable.nav_record,R.drawable.nav_cup,R.drawable.nav_book,R.drawable.nav_tools};
        Runnable[] callbacks={()->__activity.show(false),()->__activity.show(true),__activity::showRecipes,()->__activity.showMaintenance()};
        for(int n=0;n<4;n++){
            boolean selected=pages[n]==page;LinearLayout tab=new LinearLayout(__activity);tab.setOrientation(LinearLayout.VERTICAL);tab.setGravity(Gravity.CENTER);
            tab.setBackground(new RedesignUi(__activity).shape(selected?0xffdcece3:Color.TRANSPARENT,0,12));
            ImageView icon=new ImageView(__activity);icon.setImageResource(icons[n]);icon.setColorFilter(selected?CompanionPalette.DARK_GREEN:CompanionPalette.MUTED);
            if(n==3)tab.addView(new CareTabBadge(__activity,tab,icon),__activity.dp(20),__activity.dp(20));
            else tab.addView(icon,__activity.dp(20),__activity.dp(20));
            tab.addView(new DesignBoard.Fit(__activity,labels[n],17,selected?CompanionPalette.DARK_GREEN:CompanionPalette.MUTED,selected,Gravity.CENTER),-1,__activity.dp(25));
            final Runnable action=callbacks[n];tab.setOnClickListener(v->action.run());tab.setSelected(selected);
            nav.addView(tab,new LinearLayout.LayoutParams(0,-1,1));
        }
        shell.addView(nav,new LinearLayout.LayoutParams(-1,__activity.dp(64)));if(page==0)__activity.recordTabs=nav;
    }

    static void usageSummary(MainActivity __activity, LinearLayout parent) {
        try{UsageTotals.Summary t=__activity.usage.summary();LinearLayout card=__activity.insightCard(parent);card.addView(__activity.text(t.shotCount+" shots · "+t.grindCount+" measured grinds",14,com.rotarypumpers.meraki.MainActivity.FG));for(String period:__activity.usage.previousMachines())card.addView(__activity.text(period,11,com.rotarypumpers.meraki.MainActivity.MUTED));card.addView(__activity.text(t.groundWeight+" coffee ground · tracking details ›",11,com.rotarypumpers.meraki.MainActivity.MUTED));
            card.setOnClickListener(v->__activity.showUsageTotals(t));
        }catch(Exception e){parent.addView(__activity.text("Totals unavailable",12,com.rotarypumpers.meraki.MainActivity.MUTED));}
    }

    static void showUsageTotals(MainActivity __activity, UsageTotals.Summary totals) {
        LinearLayout panel=new LinearLayout(__activity);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(__activity.dp(18),__activity.dp(8),__activity.dp(18),__activity.dp(12));
        panel.addView(__activity.text("Shots recorded",12,com.rotarypumpers.meraki.MainActivity.MUTED));panel.addView(__activity.text(totals.shotCount,24,com.rotarypumpers.meraki.MainActivity.FG));
        panel.addView(__activity.text(totals.shotsSinceUTC.isEmpty()?"No shots recorded yet":"Since "+JournalBrowse.localTime(totals.shotsSinceUTC).replace(" AM","\u00a0AM").replace(" PM","\u00a0PM"),12,com.rotarypumpers.meraki.MainActivity.MUTED));
        TextView grindTitle=__activity.text("Measured grinds",12,com.rotarypumpers.meraki.MainActivity.MUTED);grindTitle.setPadding(0,__activity.dp(20),0,__activity.dp(4));panel.addView(grindTitle);panel.addView(__activity.text(totals.grindCount,24,com.rotarypumpers.meraki.MainActivity.FG));
        panel.addView(__activity.text(totals.groundWeight.replace(" g","\u00a0g")+" coffee ground",16,com.rotarypumpers.meraki.MainActivity.FG));
        panel.addView(__activity.text(totals.grindsSinceUTC.isEmpty()?"No measured grinds recorded yet":"Since "+JournalBrowse.localTime(totals.grindsSinceUTC).replace(" AM","\u00a0AM").replace(" PM","\u00a0PM"),12,com.rotarypumpers.meraki.MainActivity.MUTED));
        if(totals.estimatedWaterMl>0)panel.addView(__activity.text(String.format(Locale.US,"%.1f ml estimated water from hand-entered shot yields (not tank refills or measured inlet flow)",totals.estimatedWaterMl),14,MainActivity.MUTED));
        Button monthly=__activity.button("Monthly totals…",()->__activity.showMonthlyTotals(YearMonth.now()));
        panel.addView(monthly);
        ScrollView scroll=new ScrollView(__activity);scroll.addView(panel);LightDialogs.builder(__activity).setTitle("Recorded totals").setView(scroll).setPositiveButton("Close",null).show();
    }

    static BrandAssignmentController brandAssignments(MainActivity __activity) {return new BrandAssignmentController(__activity,__activity.usage,()->__activity.shots,()->!__activity.pairingAllowed(),__activity.worker);}

    static void showMonthlyTotals(MainActivity __activity, YearMonth month) {
        LinearLayout panel=new LinearLayout(__activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(__activity.dp(18),__activity.dp(8),__activity.dp(18),__activity.dp(12));
        try{
            UsageTotals.Monthly totals=__activity.usage.monthly(month,ZoneId.systemDefault());
            panel.addView(__activity.text(totals.totals.label(),20,com.rotarypumpers.meraki.MainActivity.FG));
            for(Map.Entry<String,UsageTotals.Counts> entry:totals.brands.entrySet()){
                String brand=entry.getKey().isEmpty()?"Unknown brand":entry.getKey();
                panel.addView(__activity.text(brand+" · "+entry.getValue().label(),14,com.rotarypumpers.meraki.MainActivity.FG));
            }
        }catch(Exception e){panel.addView(__activity.text("Monthly totals unavailable",14,com.rotarypumpers.meraki.MainActivity.FG));}
        Button assign=__activity.button("Assign brand…",()->{});panel.addView(assign);
        ScrollView scroll=new ScrollView(__activity);
        scroll.addView(panel);
        AlertDialog monthlyDialog=LightDialogs.builder(__activity).setTitle(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")))
            .setView(scroll)
            .setNeutralButton("Previous",(dialog,which)->__activity.showMonthlyTotals(month.minusMonths(1)))
            .setNegativeButton("Next",(dialog,which)->__activity.showMonthlyTotals(month.plusMonths(1)))
            .setPositiveButton("Close",null).create();
        assign.setOnClickListener(v->{monthlyDialog.dismiss();__activity.brandAssignments().month(month,()->__activity.showMonthlyTotals(month));});
        monthlyDialog.show();
    }

    static void usageMetric(MainActivity __activity, LinearLayout card, String label, String value) {
        LinearLayout row=new LinearLayout(__activity);row.setGravity(Gravity.CENTER_VERTICAL);row.setBaselineAligned(false);row.setPadding(0,__activity.dp(8),0,__activity.dp(8));
        TextView name=__activity.text(label,14,com.rotarypumpers.meraki.MainActivity.MUTED);name.setPadding(0,0,__activity.dp(12),0);name.setGravity(Gravity.CENTER_VERTICAL);row.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        TextView number=__activity.text(value,20,com.rotarypumpers.meraki.MainActivity.FG);number.setPadding(0,0,0,0);number.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);number.setSingleLine();number.setMaxWidth(__activity.dp(160));number.setAutoSizeTextTypeUniformWithConfiguration(14,20,1,android.util.TypedValue.COMPLEX_UNIT_SP);row.addView(number,new LinearLayout.LayoutParams(__activity.dp(140),-2));
        card.addView(row);
    }

    static TextView settingValue(MainActivity __activity, LinearLayout row, String heading) {LinearLayout cell=new LinearLayout(__activity);cell.setOrientation(LinearLayout.VERTICAL);cell.setPadding(__activity.dp(4),0,__activity.dp(4),0);TextView title=__activity.text(heading,12,com.rotarypumpers.meraki.MainActivity.MUTED);title.setSingleLine();cell.addView(title,new LinearLayout.LayoutParams(-1,__activity.dp(Math.round(36*Math.max(1f,__activity.getResources().getConfiguration().fontScale)))));TextView value=__activity.text("",18,com.rotarypumpers.meraki.MainActivity.MUTED);value.setTypeface(Typeface.MONOSPACE);value.setSingleLine();value.setAutoSizeTextTypeUniformWithConfiguration(13,18,1,android.util.TypedValue.COMPLEX_UNIT_SP);cell.addView(value,new LinearLayout.LayoutParams(-1,__activity.dp(Math.round(48*Math.max(1f,__activity.getResources().getConfiguration().fontScale)))));row.addView(cell,new LinearLayout.LayoutParams(0,-2,1));return value;}

    static String fontAsset(MainActivity __activity, String name) throws IOException {try(InputStream in=__activity.getAssets().open(name)){return java.util.Base64.getEncoder().encodeToString(com.rotarypumpers.meraki.MainActivity.readBounded(in,1024*1024));}}

    static void redButton(MainActivity __activity, Button b) {GradientDrawable shape=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xfffaecea,0xfff3dfdc});shape.setCornerRadius(__activity.dp(9));shape.setStroke(__activity.dp(1),0xffb6524b);b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22b6524b),shape,null));b.setTextColor(0xffb6524b);}

    static void greenButton(MainActivity __activity, Button b) {GradientDrawable shape=new GradientDrawable();shape.setColor(CompanionPalette.DARK_GREEN);shape.setCornerRadius(__activity.dp(24));b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33a9cdb3),shape,null));b.setTextColor(0xffffffff);}

    static ApprovedPages approvedPages(MainActivity __activity) {
        return new ApprovedPages(__activity,new ApprovedPages.Actions(){
            public View cover(JSONObject r){return __activity.recipeCover(r);}
            public View thumbnail(JSONObject r){return __activity.recipeThumbnail(r);}
            public String bag(JSONObject r){return __activity.bagAge(r);}
            public void run(String action,JSONObject r){
                switch(action){
                    case "settings":__activity.toolsMenu();break;
                    case "shots":__activity.show(true);break;
                    case "shot-search":__activity.shotSearchDialog();break;
                    case "add-shot":ManualShotsScreen.edit(__activity,null);break;
                    case "filter-0":case "filter-1":case "filter-2":
                        __activity.journalFilter=action.charAt(7)-'0';__activity.journalLimit=30;__activity.journalScrollY=0;__activity.show(true);break;
                    case "details":__activity.showShotDetails(r);break;

                    case "replay":__activity.openReplay(r);break;
                    case "favourite":__activity.detailFavourite(r.optString("start_utc"));break;
                    case "compare":__activity.chooseComparison(r);break;
                    case "share":LightDialogs.builder(__activity).setTitle("Share shot").setItems(new String[]{"Visualizer","Beanconqueror"},(d,w)->{if(w==0)__activity.visualizer().share(r);else __activity.sendBeanconqueror(r);}).show();break;
                    case "more":__activity.shotOptions(r);break;
                    case "new":__activity.editRecipe(null);break;
                    case "library":__activity.recipeLibraryOptions();break;
                    case "feature":__activity.viewingRecipe=r.optString("id");__activity.showRecipes();break;
                    case "recipe-options":__activity.recipeOptions(r);break;
                    case "apply":__activity.viewingRecipe="";__activity.applyRecipe(r);break;
                    case "edit":__activity.editRecipe(r);break;
                }
            }
        });
    }

}
