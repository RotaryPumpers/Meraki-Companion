package com.rotarypumpers.meraki;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import android.content.*;import android.graphics.Color;import android.graphics.Typeface;import android.graphics.drawable.GradientDrawable;import org.json.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.AtomicBoolean;import java.time.Instant;import java.time.YearMonth;import java.time.ZoneId;import java.time.format.DateTimeFormatter;import java.nio.charset.StandardCharsets;import java.io.*;import com.rotarypumpers.meraki.core.*;import com.rotarypumpers.meraki.sync.ForumSync;


/** Extracted Build 149 activity operations; activity remains the state and lock owner. */
final class ShotsScreen {
    private ShotsScreen() {}
    static void shotSearchDialog(MainActivity __activity) {
        LinearLayout panel=new LinearLayout(__activity);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(__activity.dp(20),__activity.dp(8),__activity.dp(20),__activity.dp(8));
        EditText input=new EditText(__activity);input.setSingleLine();input.setHint("Search coffee, notes or date");input.setText(__activity.journalQuery);panel.addView(input);
        AlertDialog dialog=LightDialogs.builder(__activity).setTitle("Search shots").setView(panel).setNegativeButton("Cancel",null)
          .setNeutralButton("Filters",(d,w)->__activity.journalFilters()).setPositiveButton("Search",(d,w)->{__activity.journalQuery=input.getText().toString().trim();__activity.journalLimit=30;__activity.journalScrollY=0;__activity.show(true);}).create();
        panel.addView(__activity.button(__activity.journalOldest?"Show newest first":"Show oldest first",()->{__activity.journalOldest=!__activity.journalOldest;__activity.journalLimit=30;__activity.journalScrollY=0;dialog.dismiss();__activity.show(true);}));
        panel.addView(__activity.button("Share shots",()->{dialog.dismiss();__activity.shareShots();}));
        panel.addView(__activity.button("Forum sync",()->{dialog.dismiss();__activity.showForumPanel();}));
        dialog.show();
    }

    static void detailFavourite(MainActivity __activity, String id) {
        __activity.annotations.execute(()->{try{
            __activity.saveFavourite(id);boolean chosen=__activity.currentShot(id,new JSONObject()).optBoolean("favourite");
            __activity.runOnUiThread(()->{if(__activity.currentPage!=3||__activity.isFinishing()||__activity.isDestroyed())return;
                View star=__activity.getWindow().getDecorView().findViewWithTag("approved:7:6");if(star instanceof TextView)((TextView)star).setText(chosen?"★":"☆");});
        }catch(Exception e){__activity.toast("Favourite could not be saved");}});
    }

    static void shotOptions(MainActivity __activity, JSONObject shot) {
        String id=shot.optString("start_utc");
        LightDialogs.builder(__activity).setTitle("Shot options").setItems(new String[]{"Save settings as recipe","Diagnostic graph","Delete this shot","Visualizer","Compare recent shots for this recipe","Beanconqueror","Assign brand…","Export this shot","Use as ghost"},(d,w)->{
            if(w==0)__activity.recipeFromShot(shot);else if(w==1)__activity.showDiagnostic(shot);else if(w==2)__activity.confirmDelete(id);else if(w==3)__activity.visualizer().share(shot);else if(w==4)__activity.compareRecentShots(shot.optJSONObject("recipe"));else if(w==5)__activity.sendBeanconqueror(shot);else if(w==6)__activity.brandAssignments().shot(shot,()->__activity.showShotDetails(shot));else if(w==7)__activity.requestShotExport(new ArrayList<>(Collections.singletonList(id)),"meraki-shot.json");else if(w==8)GhostChoice.choose(__activity,shot);
        }).show();
    }

    static void closeDetailPage(MainActivity __activity) {if(__activity.detailWeb!=null){__activity.detailWeb.removeJavascriptInterface("Companion");__activity.detailWeb.stopLoading();__activity.detailWeb.destroy();__activity.detailWeb=null;}}

    static JSONObject attributedShot(MainActivity __activity, JSONObject shot) {try{return __activity.usage.annotated(shot);}catch(Exception e){__activity.toast("Brand attribution unavailable; original shot retained");return shot;}}

    static JSONObject currentShot(MainActivity __activity, String id, JSONObject fallback) {for(int i=0;i<__activity.shots.length();i++){JSONObject s=__activity.shots.optJSONObject(i);if(s!=null&&id.equals(s.optString("start_utc")))return __activity.attributedShot(s);}return __activity.attributedShot(fallback);}

    static void showShotDetails(MainActivity __activity, JSONObject original) {
        try{
            final JSONObject s=__activity.attributedShot(original);
            if(ShotDose.manual(s)){ManualShotsScreen.details(__activity,s);return;}
            __activity.closeDetailPage();__activity.currentPage=3;String id=s.getString("start_utc");__activity.detailShotId=id;String template;byte[] font;
            try(InputStream in=__activity.getAssets().open("shot-detail.html")){template=new String(com.rotarypumpers.meraki.MainActivity.readBounded(in,1024*1024),StandardCharsets.UTF_8);}try(InputStream in=__activity.getAssets().open("detail-sans.ttf")){font=com.rotarypumpers.meraki.MainActivity.readBounded(in,1024*1024);}
            String encodedFont=java.util.Base64.getEncoder().encodeToString(font);String html=ShotDetailPage.render(template,encodedFont,encodedFont,encodedFont,ShotDetailPage.data(s,__activity.shots,GhostSettings.enabled(__activity),GhostChoice.currentRecipe(__activity,s)));
            android.webkit.WebView web=new android.webkit.WebView(__activity);__activity.detailWeb=web;web.setBackgroundColor(CompanionPalette.BACKGROUND);
            android.webkit.WebSettings settings=web.getSettings();settings.setJavaScriptEnabled(true);settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);settings.setBlockNetworkLoads(true);settings.setJavaScriptCanOpenWindowsAutomatically(false);settings.setSupportMultipleWindows(false);settings.setTextZoom(Math.round(__activity.getResources().getConfiguration().fontScale*100));
            web.setWebViewClient(new android.webkit.WebViewClient(){@Override public boolean shouldOverrideUrlLoading(android.webkit.WebView v,android.webkit.WebResourceRequest request){return true;}@Override public boolean shouldOverrideUrlLoading(android.webkit.WebView v,String url){return true;}});
            LinearLayout host=new LinearLayout(__activity);
            host.setOrientation(LinearLayout.VERTICAL);
            host.setBackgroundColor(com.rotarypumpers.meraki.MainActivity.BG);
            host.setOnApplyWindowInsetsListener((v,insets)->{host.setPadding(0,insets.getSystemWindowInsetTop(),0,insets.getSystemWindowInsetBottom());return insets;});
            String title=JournalBrowse.name(s);
            ScrollView scroller=new ScrollView(__activity);scroller.setVerticalScrollBarEnabled(false);LinearLayout content=new LinearLayout(__activity);
            content.setOrientation(LinearLayout.VERTICAL);scroller.addView(content);
            host.addView(scroller,new LinearLayout.LayoutParams(-1,0,1));
            GhostShot.Reference ghost=GhostShot.forShot(s,__activity.shots,GhostSettings.enabled(__activity),GhostChoice.currentRecipe(__activity,s));
            JSONObject ref=__activity.previewMode&&__activity.shots.length()>0?__activity.shots.optJSONObject(0):ghost==null?null:ghost.shot;
            final String ghostLabel=ghost==null?(ref==null&&GhostSettings.enabled(__activity)?GhostSettings.NO_GHOST:""):ghost.label;
            final int[] boardHeight={__activity.dp(800)};
            DesignBoard board=__activity.approvedPages().details(s,ref,ghostLabel,__activity.shots,__activity.dialAdvice(s),DialInScreen.isCurrentHint(__activity,s));
            content.addView(board,-1,board.hasFlow()?-2:boardHeight[0]);
            LinearLayout dialPanel=new LinearLayout(__activity);dialPanel.setOrientation(LinearLayout.VERTICAL);
            content.addView(dialPanel,-1,-2);
            __activity.renderDialPanel(dialPanel,s);
            if(ShotDose.isEntered(s))dialPanel.addView(__activity.text(JournalBrowse.doseAndRatio(s),16,MainActivity.FG));
            if(!Double.isFinite(ShotDose.measured(s)))dialPanel.addView(__activity.button(ShotDose.isEntered(s)?"Edit entered dose":"Enter dose",()->ManualShotsScreen.doseDialog(__activity,s)));
            web.addJavascriptInterface(new Object(){
                @android.webkit.JavascriptInterface public void height(int height){__activity.runOnUiThread(()->{
                    if(__activity.detailWeb==web&&height>0&&height<30000){ViewGroup.LayoutParams lp=web.getLayoutParams();if(lp!=null&&lp.height!=__activity.dp(height)){lp.height=__activity.dp(height);web.setLayoutParams(lp);}}
                });}
                @android.webkit.JavascriptInterface public void action(String action){__activity.runOnUiThread(()->{if(__activity.detailWeb!=web||__activity.isFinishing())return;JSONObject shot=__activity.currentShot(id,s);switch(action){case "record":__activity.show(false);break;case "shots":case "back":__activity.show(true);break;case "recipes":__activity.showRecipes();break;case "tools":__activity.toolsMenu();break;case "replay":__activity.openReplay(shot);break;case "compare":__activity.chooseComparison(shot);break;case "favourite":__activity.annotations.execute(()->{try{__activity.saveFavourite(id);boolean value=__activity.currentShot(id,s).optBoolean("favourite");__activity.runOnUiThread(()->{if(__activity.detailWeb==web)web.evaluateJavascript("window.favoriteSaved("+value+")",null);});}catch(Exception e){__activity.toast("Favourite could not be saved");}});break;case "share":__activity.visualizer().share(shot);break;case "beanconqueror":__activity.sendBeanconqueror(shot);break;case "more":LightDialogs.builder(__activity).setTitle("Shot options").setItems(new String[]{"Save settings as recipe","Diagnostic graph","Delete this shot","Visualizer","Compare recent shots for this recipe","Beanconqueror","Assign brand…","Export this shot","Use as ghost"},(d,w)->{if(w==0)__activity.recipeFromShot(shot);else if(w==1)__activity.showDiagnostic(shot);else if(w==2)__activity.confirmDelete(id);else if(w==3)__activity.visualizer().share(shot);else if(w==4)__activity.compareRecentShots(shot.optJSONObject("recipe"));else if(w==5)__activity.sendBeanconqueror(shot);else if(w==6)__activity.brandAssignments().shot(shot,()->__activity.showShotDetails(shot));else if(w==7)__activity.requestShotExport(new ArrayList<>(Collections.singletonList(id)),"meraki-shot.json");else if(w==8)GhostChoice.choose(__activity,shot);}).show();break;default:break;}});}
                @android.webkit.JavascriptInterface public void taste(String taste){__activity.runOnUiThread(()->{
                    if(__activity.detailWeb!=web||__activity.isFinishing())return;
                    if(!java.util.Arrays.asList("Sour","Balanced","Bitter","Liked","Sharp","Harsh/dry").contains(taste)){web.evaluateJavascript("window.tasteSaveFailed()",null);__activity.toast("Invalid taste");return;}
                    __activity.annotations.execute(()->{try{String chosen=__activity.currentShot(id,s).optString("taste");__activity.saveTasteOnly(id,chosen.equals(taste)?"":taste);__activity.runOnUiThread(()->{if(__activity.detailWeb==web){
                        web.evaluateJavascript("window.tasteSaved("+JSONObject.quote(chosen.equals(taste)?"":taste)+")",null);
                        JSONObject updated=__activity.currentShot(id,s);
                        content.removeViewAt(0);
                        DesignBoard revised=__activity.approvedPages().details(updated,ref,ghostLabel,__activity.shots,__activity.dialAdvice(updated),DialInScreen.isCurrentHint(__activity,updated));
                        content.addView(revised,0,new LinearLayout.LayoutParams(-1,revised.hasFlow()?-2:boardHeight[0]));
                        __activity.renderDialPanel(dialPanel,updated);
                        if(ShotDose.isEntered(updated))dialPanel.addView(__activity.text(JournalBrowse.doseAndRatio(updated),16,MainActivity.FG));
                        if(!Double.isFinite(ShotDose.measured(updated)))dialPanel.addView(__activity.button(ShotDose.isEntered(updated)?"Edit entered dose":"Enter dose",()->ManualShotsScreen.doseDialog(__activity,updated)));
                    }});}catch(Exception e){__activity.runOnUiThread(()->{if(__activity.detailWeb==web)web.evaluateJavascript("window.tasteSaveFailed()",null);});__activity.toast("Taste could not be saved");}});
                });}
                @android.webkit.JavascriptInterface public void save(String taste,String note){__activity.runOnUiThread(()->{if(__activity.detailWeb!=web||__activity.isFinishing())return;if(note==null||note.length()>8000||taste==null||taste.length()>256){__activity.toast("Invalid tasting note");return;}__activity.annotations.execute(()->{try{__activity.saveTaste(id,note,taste);__activity.runOnUiThread(()->{if(__activity.detailWeb==web)web.evaluateJavascript("window.noteSaved('Tasting note saved')",null);});}catch(Exception e){__activity.toast("Could not save tasting note");}});});}
            },"Companion");

            html=html.replace("</head>","<style>body > :not(#tasteCard):not(script){display:none!important} #tasteCard{margin:0 2px 14px!important}</style></head>");
            web.setVerticalScrollBarEnabled(false);web.setOverScrollMode(View.OVER_SCROLL_NEVER);
            content.addView(web,new LinearLayout.LayoutParams(-1,__activity.dp(160)));
            __activity.addTabBar(host,1);
            __activity.setContentView(host);
            web.loadDataWithBaseURL("https://companion.invalid/",html,"text/html","UTF-8",null);
        }catch(Exception e){__activity.toast("Shot details could not open: "+e.getMessage());__activity.show(true);}
    }

    static void saveTasteOnly(MainActivity __activity, String id, String taste) throws Exception {
        __activity.saveTaste(id,__activity.currentShot(id,new JSONObject()).optString("notes"),taste);
        if("Balanced".equals(taste))__activity.markBalancedTarget(id);
    }

    static void ensureFavourite(MainActivity __activity, String id) throws Exception {
        JSONArray next=new JSONArray(__activity.shots.toString());boolean changed=false;
        for(int i=0;i<next.length();i++){JSONObject shot=next.getJSONObject(i);if(id.equals(shot.optString("start_utc"))&&!shot.optBoolean("favourite")){shot.put("favourite",true);changed=true;}}
        if(changed){__activity.store.save(next);__activity.shots=next;}
    }

    static void saveTaste(MainActivity __activity, String id, String note, String taste) throws Exception {JSONArray next=new JSONArray(__activity.shots.toString());for(int i=0;i<next.length();i++){JSONObject s=next.getJSONObject(i);if(id.equals(s.optString("start_utc"))){s.put("notes",note);s.put("taste",taste);}}__activity.store.save(next);__activity.shots=next;}

    static void journal(MainActivity __activity) {
        RedesignUi ui=new RedesignUi(__activity);
        boolean stacked=ui.narrow();LinearLayout controls=ui.row();android.widget.HorizontalScrollView filterScroll=new android.widget.HorizontalScrollView(__activity);filterScroll.setHorizontalScrollBarEnabled(false);filterScroll.addView(controls);__activity.body.addView(filterScroll);
        for(int i=0;i<3;i++){final int f=i;Button chip=ui.outlined(JournalBrowse.FILTERS[i],__activity.journalFilter==i,()->{__activity.journalFilter=f;__activity.journalLimit=30;__activity.journalScrollY=0;__activity.show(true);});LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,-2);cp.leftMargin=__activity.dp(i==0?0:5);controls.addView(chip,cp);}
        Button find=ui.button("⌕",false,()->{__activity.journalSearchOpen=!__activity.journalSearchOpen;__activity.show(true);});find.setContentDescription("Search and more filters");
        find.setText("");find.setCompoundDrawablesWithIntrinsicBounds(R.drawable.search_icon,0,0,0);LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(__activity.dp(48),__activity.dp(48));fp.leftMargin=__activity.dp(5);controls.addView(find,fp);
        if(__activity.journalSearchOpen||!__activity.journalQuery.isEmpty()||__activity.journalFilter>2){
            EditText search=new EditText(__activity);search.setSingleLine(true);search.setTextColor(com.rotarypumpers.meraki.MainActivity.FG);search.setHintTextColor(com.rotarypumpers.meraki.MainActivity.MUTED);search.setHint("Search coffee, notes or date");search.setText(__activity.journalQuery);__activity.body.addView(search);
            LinearLayout more=ui.row();android.widget.HorizontalScrollView moreScroll=new android.widget.HorizontalScrollView(__activity);moreScroll.setHorizontalScrollBarEnabled(false);moreScroll.addView(more);__activity.body.addView(moreScroll);
            Button filters=ui.outlined("More filters",false,__activity::journalFilters),sort=ui.button(__activity.journalOldest?"Oldest ↑":"Newest ↓",false,()->{__activity.journalOldest=!__activity.journalOldest;__activity.show(true);});
            more.addView(filters);more.addView(sort);
            LinearLayout sharing=ui.row();android.widget.HorizontalScrollView shareScroll=new android.widget.HorizontalScrollView(__activity);shareScroll.setHorizontalScrollBarEnabled(false);shareScroll.addView(sharing);__activity.body.addView(shareScroll);Button share=ui.button("Share shots",false,__activity::shareShots),forum=ui.button("Forum sync",false,__activity::showForumPanel);
            sharing.addView(share);sharing.addView(forum);
            LinearLayout results=ui.column();__activity.body.addView(results);__activity.renderJournal(results);
            __activity.watchSearch(search,()->{__activity.journalQuery=search.getText().toString().trim();__activity.journalLimit=30;__activity.renderJournal(results);});return;
        }
        LinearLayout results=ui.column();__activity.body.addView(results);__activity.renderJournal(results);
    }

    static void watchSearch(MainActivity __activity, EditText field, Runnable changed) {field.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int n){}public void onTextChanged(CharSequence s,int a,int b,int c){changed.run();}public void afterTextChanged(android.text.Editable e){}});}

    static String journalDay(MainActivity __activity, String stamp) {
        try{java.time.LocalDate d=java.time.Instant.parse(stamp).atZone(java.time.ZoneId.systemDefault()).toLocalDate(),now=java.time.LocalDate.now();
            return d.equals(now)?"Today":d.equals(now.minusDays(1))?"Yesterday":d.format(java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy",Locale.getDefault()));
        }catch(Exception e){return "Date unavailable";}
    }

    static void renderJournal(MainActivity __activity, LinearLayout results) {
        results.removeAllViews();RedesignUi ui=new RedesignUi(__activity);
        List<JSONObject> dial=ShotTargets.dialingIn(__activity.selectedRecipe,__activity.shots);
        if(dial.size()>=3){
            LinearLayout box=ui.card(results);LinearLayout dialHeader=ui.row();box.addView(dialHeader);ui.weight(dialHeader,ui.label("Dialing in",16,com.rotarypumpers.meraki.MainActivity.FG,true),0);dialHeader.addView(ui.label(__activity.selectedRecipe.optString("name"),13,com.rotarypumpers.meraki.MainActivity.MUTED,false));
            box.addView(new DialingInView(__activity,__activity.selectedRecipe,__activity.shots),-1,__activity.dp(130));
            box.addView(ui.label("Green band: your recipe time window",13,com.rotarypumpers.meraki.MainActivity.SAGE,false));
        }
        JSONArray visible=JournalBrowse.select(__activity.shots,__activity.journalQuery,__activity.journalFilter,__activity.journalOldest);
        if(visible.length()==0)results.addView(ui.label(__activity.shots.length()==0?"Your saved shots will appear here after recording.":"No matching shots. Change the search or clear the filter.",15,com.rotarypumpers.meraki.MainActivity.MUTED,false));
        String day="";
        for(int i=0;i<Math.min(visible.length(),__activity.journalLimit);i++){
            JSONObject shot=visible.optJSONObject(i);String next=__activity.journalDay(shot.optString("start_utc"));
            if(!next.equals(day)){day=next;TextView heading=ui.label(day,17,com.rotarypumpers.meraki.MainActivity.FG,true);ui.add(results,heading,12);}
            LinearLayout card=ui.card(results),row=ui.row();card.addView(row);
            if(!ui.narrow())row.addView(new ShotSparkline(__activity,shot),__activity.dp(74),__activity.dp(48));
            LinearLayout words=ui.column();ui.weight(row,words,10);
            words.addView(ui.label(JournalBrowse.name(shot)+(shot.optBoolean("favourite")?"  ★":""),16,com.rotarypumpers.meraki.MainActivity.FG,true));
            String stamp=JournalBrowse.localTime(shot.optString("start_utc"));if(next.equals("Today")||next.equals("Yesterday"))stamp=stamp.substring(stamp.lastIndexOf(" · ")+3);words.addView(ui.label(stamp,13,com.rotarypumpers.meraki.MainActivity.MUTED,false));
            String status=ShotStatus.journalLabel(shot);
            if(ShotDose.manual(shot))status="Entered by hand · "+status;
            else if(MerakiPlusImport.isPlus(shot))status="Meraki+ · "+status;
            words.addView(ui.label(status,13,ShotStatus.complete(shot)?CompanionPalette.MUTED:CompanionPalette.WARNING,false));
            String quality=JournalBrowse.quality(shot);if(!quality.equals("Complete"))words.addView(ui.label(quality+" · "+MachineError.history(shot),12,CompanionPalette.WARNING,false));
            LinearLayout values=ui.column();row.addView(values);double y=shot.optDouble("settled_yield_g",Double.NaN),t=shot.optDouble("duration_estimate_s",Double.NaN);
            values.addView(ui.label(Double.isFinite(y)?String.format(Locale.US,"%.1f g",y):"—",19,com.rotarypumpers.meraki.MainActivity.FG,true));
            values.addView(ui.label(Double.isFinite(t)?String.format(Locale.US,"%.1f s",t):"—",14,com.rotarypumpers.meraki.MainActivity.MUTED,false));
            card.setOnClickListener(vv->__activity.showShotDetails(shot));card.setContentDescription("Open shot: "+JournalBrowse.name(shot));
        }
        if(visible.length()>__activity.journalLimit)results.addView(ui.button("Show 30 more",false,()->{__activity.journalLimit+=30;__activity.renderJournal(results);}));
    }

    static void showForumPanel(MainActivity __activity) {LinearLayout panel=new LinearLayout(__activity);panel.setOrientation(LinearLayout.VERTICAL);LinearLayout prior=__activity.body;__activity.body=panel;__activity.forumControls();__activity.body=prior;ScrollView scroll=new ScrollView(__activity);scroll.addView(panel);LightDialogs.builder(__activity).setTitle("Private forum sync").setView(scroll).setPositiveButton("Close",null).show();}

    static void journalFilters(MainActivity __activity) {
        LinearLayout panel=new LinearLayout(__activity);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(__activity.dp(16),__activity.dp(12),__activity.dp(16),__activity.dp(12));panel.setBackgroundColor(com.rotarypumpers.meraki.MainActivity.BG);
        panel.addView(__activity.text("Needs review includes incomplete recordings and data gaps. Short events under 15 seconds are kept separately.",12,com.rotarypumpers.meraki.MainActivity.MUTED));
        AlertDialog dialog=LightDialogs.builder(__activity).setTitle("Show shots").setView(panel).create();
        for(int i=0;i<JournalBrowse.FILTERS.length;i++){final int chosen=i;panel.addView(__activity.button((i==__activity.journalFilter?"✓ ":"")+JournalBrowse.FILTERS[i],()->{__activity.journalFilter=chosen;__activity.journalLimit=30;__activity.journalScrollY=0;dialog.dismiss();__activity.show(true);}));}
        panel.addView(__activity.button("Cancel",dialog::dismiss));dialog.show();
    }

    static void toggleFavourite(MainActivity __activity, String id) {
        if(__activity.busy.get()){__activity.toast("Disconnect before changing favourites");return;}
        __activity.worker.execute(()->{try{__activity.saveFavourite(id);__activity.runOnUiThread(()->__activity.show(true));}catch(Exception e){__activity.toast("Favourite could not be saved");}});
    }

    static void saveFavourite(MainActivity __activity, String id) throws Exception {
        JSONArray next=new JSONArray(__activity.shots.toString());for(int i=0;i<next.length();i++){JSONObject s=next.getJSONObject(i);if(id.equals(s.optString("start_utc")))s.put("favourite",!s.optBoolean("favourite"));}__activity.store.save(next);__activity.shots=next;
    }

    static void compareRecentShots(MainActivity __activity, JSONObject recipe) {
        String id = recipe == null ? "" : recipe.optString("id");
        if (id.isEmpty()) {
            __activity.toast("This shot has no saved recipe");
            return;
        }
        JSONArray ordered = JournalBrowse.select(__activity.shots, "", 0, false);
        JSONArray recent = new JSONArray();
        for (int index = 0; index < ordered.length() && recent.length() < 10; index++) {
            JSONObject shot = ordered.optJSONObject(index);
            JSONObject savedRecipe = shot.optJSONObject("recipe");
            if (!ShotDose.manual(shot) && !shot.optBoolean("demo") && savedRecipe != null && id.equals(savedRecipe.optString("id"))) {
                recent.put(shot);
            }
        }
        if (recent.length() == 0) {
            __activity.toast("No saved shots for this recipe");
            return;
        }

        ScrollView scroll = new ScrollView(__activity);
        LinearLayout panel = new LinearLayout(__activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(__activity.dp(16), __activity.dp(4), __activity.dp(16), __activity.dp(12));
        scroll.addView(panel);
        RecentShotChart overlay = new RecentShotChart(__activity, recent);
        panel.addView(overlay, new LinearLayout.LayoutParams(-1, __activity.dp(218)));
        panel.addView(__activity.text("Newest first · Tap a shot to isolate its curve", 12, 0xff5b6860));
        for (int index = 0; index < recent.length(); index++) {
            JSONObject shot = recent.optJSONObject(index);
            JSONObject grind = shot.optJSONObject("grind_workflow");
            double weight = grind == null ? Double.NaN : grind.optDouble("settled_dose_g");
            if (grind != null && grind.optBoolean("cup_movement_detected")) weight = Double.NaN;
            double duration = shot.optDouble("duration_estimate_s");
            String brewTime = Double.isFinite(duration)
                ? String.format(Locale.US, "%.1f s", duration) : "Brew time unavailable";
            String dose = Double.isFinite(weight) && weight > 0
                ? String.format(Locale.US, "%.2f g measured grind", weight) : "Grind weight unavailable";
            String quality = JournalBrowse.review(shot) ? " · " + JournalBrowse.quality(shot) : "";
            String missing = overlay.hasCurve(index) ? "" : " · Curve unavailable";
            TextView row = __activity.text((index + 1) + "   " + brewTime + "  ·  " + dose + "\n"
                + JournalBrowse.localTime(shot.optString("start_utc")) + quality + missing,
                13, 0xff16201b);
            android.graphics.drawable.GradientDrawable swatch = new android.graphics.drawable.GradientDrawable();
            swatch.setColor(RecentShotChart.color(index));
            swatch.setCornerRadius(__activity.dp(2));
            swatch.setBounds(0, 0, __activity.dp(10), __activity.dp(10));
            row.setCompoundDrawablesRelative(swatch, null, null, null);
            row.setCompoundDrawablePadding(__activity.dp(8));
            row.setMinHeight(__activity.dp(48));
            final int traceIndex = index;
            if (overlay.hasCurve(index)) row.setOnClickListener(view -> overlay.toggleTrace(traceIndex));
            panel.addView(row);
        }
        LightDialogs.builder(__activity).setTitle("Recent shots · " + recipe.optString("name"))
            .setView(scroll).setPositiveButton("Done", null).show();
    }

    static void chooseComparison(MainActivity __activity, JSONObject shot) {
        try{new ReplayTimeline(shot);}catch(Exception e){__activity.toast(e.getMessage());return;}
        JSONArray choices=ShotAssessment.candidates(JournalBrowse.select(__activity.shots,"",0,true),shot);if(choices.length()==0){__activity.toast("Record another shot to compare");return;}
        String[] labels=new String[choices.length()];for(int i=0;i<labels.length;i++){
            JSONObject s=choices.optJSONObject(i);JSONObject r=s.optJSONObject("recipe");
            labels[i]=(s.optBoolean("favourite")?"★ ":"")+(r==null?"Shot":r.optString("name"))+" · "+s.optString("start_utc")+"\n"+ShotAssessment.result(s);
        }
        LightDialogs.builder(__activity).setTitle("Compare with · favourites first").setItems(labels,(d,n)->{try{if(__activity.replay!=null)__activity.replay.dismiss();__activity.replay=new ShotReplay(__activity,shot,choices.optJSONObject(n));__activity.replay.show();}catch(Exception e){__activity.toast(e.getMessage());}}).setNegativeButton("Cancel",null).show();
    }

    static void openReplay(MainActivity __activity, JSONObject s) {try{if(__activity.replay!=null)__activity.replay.dismiss();__activity.replay=new ShotReplay(__activity,s);__activity.replay.show();}catch(Exception e){__activity.toast(e.getMessage());}}

    static void showDiagnostic(MainActivity __activity, JSONObject shot) {LinearLayout panel=new LinearLayout(__activity);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(__activity.dp(14),__activity.dp(12),__activity.dp(14),__activity.dp(12));panel.setBackgroundColor(com.rotarypumpers.meraki.MainActivity.BG);panel.addView(__activity.text("Full saved recording, including final drips and settling. P1 is electrical power, not pressure.",13,com.rotarypumpers.meraki.MainActivity.MUTED));JSONArray rows=shot.optJSONArray("samples");if(rows!=null&&rows.length()>0){JSONArray regs=rows.optJSONObject(rows.length()-1).optJSONArray("registers");if(regs!=null&&regs.length()>57)panel.addView(__activity.text("Bean-chamber interlock: "+((regs.optInt(33)&0x100)!=0?"reported seated":"reported open")+" · register 57: "+regs.optInt(57),12,com.rotarypumpers.meraki.MainActivity.MUTED));}ShotChart graph=new ShotChart(__activity);graph.diagnostic(shot);panel.addView(graph,new LinearLayout.LayoutParams(-1,__activity.dp(360)));LightDialogs.builder(__activity).setTitle("Diagnostic graph").setView(panel).setPositiveButton("Close",null).show();}

    static void attachCapture(MainActivity __activity, String id, JSONObject capture) throws Exception {
        JSONArray next=new JSONArray(__activity.shots.toString());for(int i=0;i<next.length();i++){JSONObject shot=next.getJSONObject(i);if(id.equals(shot.optString("start_utc"))){shot.put("screen_capture",capture);__activity.store.save(next);__activity.shots=next;return;}}__activity.captures.put(id,capture);
    }

    static void editNotes(MainActivity __activity, String id) {
        if(__activity.busy.get()){__activity.toast("Disconnect before editing notes");return;}
        String existing="";for(int i=0;i<__activity.shots.length();i++)if(id.equals(__activity.shots.optJSONObject(i).optString("start_utc")))existing=__activity.shots.optJSONObject(i).optString("notes");
        EditText input=new EditText(__activity);input.setTypeface(__activity.face);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);input.setMinLines(4);input.setHint("Taste, beans, puck prep, what to change next time…");input.setText(existing);input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(8000)});
        LightDialogs.builder(__activity).setTitle("Shot notes").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{String note=input.getText().toString();__activity.worker.execute(()->{try{__activity.saveNotes(id,note);__activity.runOnUiThread(()->__activity.show(true));}catch(Exception e){__activity.toast("Notes could not be saved");}});}).show();
    }

    static void saveNotes(MainActivity __activity, String id, String note) throws Exception {JSONArray next=new JSONArray(__activity.shots.toString());for(int i=0;i<next.length();i++)if(id.equals(next.getJSONObject(i).optString("start_utc")))next.getJSONObject(i).put("notes",note);__activity.store.save(next);__activity.shots=next;}

    static void showCapture(MainActivity __activity, JSONObject capture) {try{byte[] png=java.util.Base64.getDecoder().decode(capture.getString("png_base64"));android.graphics.Bitmap bitmap=android.graphics.BitmapFactory.decodeByteArray(png,0,png.length);if(bitmap==null)throw new IOException("Invalid PNG");RoundCaptureView image=new RoundCaptureView(__activity,bitmap);LightDialogs.builder(__activity).setTitle("Brew screen").setView(image).setPositiveButton("Close",null).show();}catch(Exception e){__activity.toast("Screenshot could not be opened");}}

    static void confirmDelete(MainActivity __activity, String id) {boolean manual=ShotDose.manual(__activity.currentShot(id,new JSONObject()));if(__activity.busy.get()&&!manual){__activity.toast("Disconnect before deleting a shot");return;}LightDialogs.builder(__activity).setTitle("Delete this shot?").setMessage("Remove this entry from your journal? This cannot be undone here. Raw recording logs are kept.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(dialog,which)->(manual?__activity.annotations:__activity.worker).execute(()->{try{__activity.deleteShot(id);__activity.runOnUiThread(()->__activity.show(true));}catch(Exception e){__activity.toast("Could not delete shot: "+e.getMessage());}})).show();}

    static void deleteShot(MainActivity __activity, String id) throws Exception {JSONArray before=__activity.shots;JSONObject shot=__activity.currentShot(id,new JSONObject());JSONArray next=__activity.store.delete(before,id);
        if(ShotDose.manual(shot))try{__activity.usage.editManual(id,null);}catch(Exception e){__activity.store.save(before);throw e;}
        __activity.shots=next;}

}
