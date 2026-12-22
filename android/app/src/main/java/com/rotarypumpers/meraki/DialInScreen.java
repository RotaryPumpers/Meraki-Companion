package com.rotarypumpers.meraki;
import android.app.*;import android.os.*;import android.view.*;import android.widget.*;import android.content.*;import android.graphics.Color;import android.graphics.Typeface;import android.graphics.drawable.GradientDrawable;import org.json.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.AtomicBoolean;import java.time.Instant;import java.time.YearMonth;import java.time.ZoneId;import java.time.format.DateTimeFormatter;import java.nio.charset.StandardCharsets;import java.io.*;import com.rotarypumpers.meraki.core.*;import com.rotarypumpers.meraki.sync.ForumSync;


/** Extracted Build 149 activity operations; activity remains the state and lock owner. */
final class DialInScreen {
    private DialInScreen() {}
    static void markBalancedTarget(MainActivity __activity, String id) throws Exception {
        JSONObject shot=__activity.currentShot(id,new JSONObject()),r=shot.optJSONObject("recipe");
        if(ShotDose.manual(shot)||r==null||r.optString("id").isEmpty()||!shot.optBoolean("complete")||shot.optBoolean("interrupted")||
           "gapped".equals(shot.optString("capture_quality"))){__activity.ensureFavourite(id);return;}
        String recipeId=r.optString("id");JSONArray next=new JSONArray(__activity.shots.toString());
        for(int i=0;i<next.length();i++){JSONObject entry=next.getJSONObject(i),er=entry.optJSONObject("recipe");
            if(er!=null&&recipeId.equals(er.optString("id"))){
                if(id.equals(entry.optString("start_utc")))entry.put("favourite",true).put("dial_target",true);
                else entry.remove("dial_target");
            }}
        __activity.store.save(next);__activity.shots=next;
        JSONArray list=__activity.recipes.load(),updated=new JSONArray();JSONObject selected=null;
        for(int i=0;i<list.length();i++){JSONObject item=list.getJSONObject(i);
            if(recipeId.equals(item.optString("id"))){item.put("dial_target_shot",id);item=RecipeStore.validate(item);selected=item;}
            updated.put(item);
        }
        if(selected!=null){__activity.recipes.save(updated);final JSONObject result=selected;
            __activity.runOnUiThread(()->{if(__activity.selectedRecipe!=null&&recipeId.equals(__activity.selectedRecipe.optString("id")))__activity.selectedRecipe=result;});}
    }

    static String latestShotId(MainActivity __activity) {
        String latest="";for(int i=0;i<__activity.shots.length();i++){JSONObject s=__activity.shots.optJSONObject(i);if(s!=null&&s.optString("start_utc").compareTo(latest)>0)latest=s.optString("start_utc");}return latest;
    }

    static JSONArray dialHistory(MainActivity __activity) {
        try{JSONObject h=new JSONObject(__activity.getPreferences(0).getString("dial_history","{}"));
            if(!__activity.latestShotId().equals(h.optString("shot"))||!new SecureLinkCredentials(__activity).configured()||
               !new SecureLinkCredentials(__activity).load().pin.equals(h.optString("pin")))return new JSONArray();
            return h.optJSONArray("changes")==null?new JSONArray():h.getJSONArray("changes");
        }catch(Exception e){return new JSONArray();}
    }

    static void storeDialHistory(MainActivity __activity, JSONArray changes, String shot) {
        try{__activity.getPreferences(0).edit().putString("dial_history",new JSONObject().put("shot",shot).put("pin",new SecureLinkCredentials(__activity).load().pin).put("changes",changes).toString()).commit();}
        catch(Exception e){__activity.toast("Could not retain Undo details");}
    }

    static JSONObject latestForRecipe(JSONArray shots,JSONObject recipe){
        if(recipe==null||recipe.optString("id").isEmpty())return null;
        JSONObject latest=null;for(int i=0;i<shots.length();i++){JSONObject s=shots.optJSONObject(i),r=s==null?null:s.optJSONObject("recipe");
            if(r!=null&&recipe.optString("id").equals(r.optString("id"))&&(latest==null||s.optString("start_utc").compareTo(latest.optString("start_utc"))>0))latest=s;}
        return latest;
    }

    // Do not relax Build 152's machine-operation guard or its newest-overall Undo contract.
    static boolean canOfferApply(MainActivity a,JSONObject shot){
        if(shot==null||a.selectedRecipe==null||shot.optJSONObject("recipe")==null||
           !a.selectedRecipe.optString("id").equals(shot.optJSONObject("recipe").optString("id")))return false;
        JSONObject newest=latestForRecipe(a.shots,shot.optJSONObject("recipe"));
        return newest!=null&&shot.optString("start_utc").equals(newest.optString("start_utc"))&&shot.optString("start_utc").equals(a.latestShotId());
    }

    static DialIn.Advice dialAdvice(MainActivity __activity, JSONObject shot) {
        DialIn.Advice a=DialIn.assess(shot,__activity.shots);if(!a.actionable()||!canOfferApply(__activity,shot))return a;
        JSONArray history=__activity.dialHistory();
        for(int i=history.length()-1;i>=0;i--){JSONObject h=history.optJSONObject(i);
            if(h!=null&&h.optInt("field",-1)==a.field.index&&__activity.selectedRecipe!=null&&__activity.selectedRecipe.optString("id").equals(h.optString("recipe"))){
                double scale=a.field==DialIn.Field.DOSE?10.0:1.0;
                return DialIn.rebase(a,h.optInt("after")/scale,__activity.selectedRecipe,shot.optDouble("dose_target_g",Double.NaN));
            }}
        return a;
    }

    static boolean dialReady(MainActivity __activity, JSONObject shot, DialIn.Field field, double before) {
        if(shot==null||__activity.selectedRecipe==null||shot.optJSONObject("recipe")==null||
           !__activity.selectedRecipe.optString("id").equals(shot.optJSONObject("recipe").optString("id"))||
           !__activity.latestShotId().equals(shot.optString("start_utc"))){__activity.toast("Use the latest shot for the selected recipe");return false;}
        if(!__activity.quickReady()||__activity.quickRetryRequired||__activity.quickRestore.consumed()){__activity.toast("Connect to the idle machine and check pending settings first");return false;}
        if(__activity.observedQuick(field.index)!=field.raw(before)){__activity.toast("Machine settings changed. Check the latest shot first.");return false;}
        return true;
    }

    static boolean dialAllowedLive(MainActivity __activity, DialIn.Field field, double value) {
        double dose=field==DialIn.Field.DOSE?value:__activity.observedQuick(0)/10.0;
        double yield=field==DialIn.Field.YIELD?value:__activity.observedQuick(1);
        return DialIn.allowed(field,value,__activity.selectedRecipe,__activity.observedQuick(0)/10.0)&&dose>0&&yield/dose>=1.5-1e-7&&yield/dose<=3+1e-7;
    }

    static void dialApply(MainActivity __activity, JSONObject original) {
        JSONObject shot=__activity.currentShot(original.optString("start_utc"),original);
        DialIn.Advice a=__activity.dialAdvice(shot);if(!a.actionable()||__activity.selectedRecipe==null)return;
        if(!__activity.dialReady(shot,a.field,a.before)||!__activity.dialAllowedLive(a.field,a.after))return;
        final String pin=__activity.stockPin,id=shot.optString("start_utc"),recipeId=__activity.selectedRecipe.optString("id");
        final JSONArray history=__activity.dialHistory();
        Runnable send=()->{
            if(!pin.equals(__activity.stockPin)||__activity.selectedRecipe==null||!recipeId.equals(__activity.selectedRecipe.optString("id"))||
               !__activity.dialReady(shot,a.field,a.before)||!__activity.dialAllowedLive(a.field,a.after))return;
            __activity.quickSubmit(a.field.index,a.field.raw(a.after),()->{
                try{history.put(new JSONObject().put("field",a.field.index).put("before",a.field.raw(a.before)).put("after",a.field.raw(a.after)).put("recipe",recipeId));
                    __activity.storeDialHistory(history,id);__activity.refreshDialScreen();}
                catch(Exception e){__activity.toast("Settings applied; Undo details could not be saved");}
            });
        };
        LightDialogs.builder(__activity).setTitle(a.confirmation()).setNegativeButton("Cancel",null)
          .setPositiveButton("Apply",(d,w)->{
            if(history.length()>0)LightDialogs.builder(__activity).setTitle("Change more than one thing at once?")
              .setMessage("Dialing in works best one change at a time.").setNegativeButton("Cancel",null)
              .setPositiveButton("Change anyway",(dd,ww)->send.run()).show();
            else send.run();
          }).show();
    }

    static void dialUndo(MainActivity __activity) {
        JSONArray history=__activity.dialHistory();JSONObject last=history.optJSONObject(history.length()-1);
        if(last==null||__activity.selectedRecipe==null||!__activity.selectedRecipe.optString("id").equals(last.optString("recipe"))){__activity.toast("No dial-in change to undo");return;}
        int i=last.optInt("field",-1);if(i<0||i>2)return;
        DialIn.Field field=DialIn.Field.values()[i];int before=last.optInt("before"),after=last.optInt("after");
        double scale=i==0?10.0:1.0;
        JSONObject shot=__activity.currentShot(__activity.latestShotId(),new JSONObject());
        if(!__activity.dialReady(shot,field,after/scale))return;
        LightDialogs.builder(__activity).setTitle("Undo "+field.label+" change?").setNegativeButton("Cancel",null)
          .setPositiveButton("Undo",(d,w)->{
            if(!__activity.dialReady(shot,field,after/scale))return;
            __activity.quickSubmit(i,before,()->{history.remove(history.length()-1);__activity.storeDialHistory(history,shot.optString("start_utc"));__activity.refreshDialScreen();});
          }).show();
    }

    static void refreshDialScreen(MainActivity __activity) {
        if(__activity.currentPage==0){__activity.dashboardSavedFor=null;__activity.dashboardRefresh();}
        else if(__activity.currentPage==3&&!__activity.detailShotId.isEmpty())__activity.showShotDetails(__activity.currentShot(__activity.detailShotId,new JSONObject()));
        else if(__activity.currentPage==2)__activity.showRecipes();
    }

    static void renderDialPanel(MainActivity __activity, LinearLayout panel, JSONObject shot) {
        panel.removeAllViews();DialIn.Advice advice=__activity.dialAdvice(shot);
        boolean undo=__activity.dialHistory().length()>0&&shot.optString("start_utc").equals(__activity.latestShotId());
        boolean save=!ShotDose.manual(shot)&&(advice.actionable()||"Balanced".equals(shot.optString("taste")));
        panel.setVisibility(View.VISIBLE);
        panel.setPadding(__activity.dp(14),0,__activity.dp(14),__activity.dp(8));
        if(!ShotDose.manual(shot))panel.addView(__activity.button("Use as ghost",()->GhostChoice.choose(__activity,shot)));
        if(undo)panel.addView(__activity.button("Undo",__activity::dialUndo));
        if(save)panel.addView(__activity.button("Save to recipe",()->__activity.dialSave(shot)));
    }

    static void dialSave(MainActivity __activity, JSONObject original) {
        JSONObject shot=__activity.currentShot(original.optString("start_utc"),original),r=shot.optJSONObject("recipe");
        DialIn.Advice a=__activity.dialAdvice(shot);boolean balanced="Balanced".equals(shot.optString("taste"));
        if(ShotDose.manual(shot)||r==null||(!balanced&&!a.actionable()))return;
        if(__activity.quickBase!=null){__activity.toast("Finish or reset next-shot changes before saving the recipe");return;}
        String id=r.optString("id");
        LightDialogs.builder(__activity).setTitle("Save to recipe?")
          .setMessage(balanced?"Keep this shot as the recipe's reference shot and ghost. Machine settings will not change.":a.confirmation()+" Save this value to the recipe only. Machine settings will not change.")
          .setNegativeButton("Cancel",null).setPositiveButton("Save to recipe",(d,w)->{
            try{
              if(__activity.quickBase!=null)throw new IOException("Finish or reset next-shot changes first");
              JSONArray list=__activity.recipes.load(),next=new JSONArray();JSONObject updated=null;
              for(int i=0;i<list.length();i++){JSONObject item=list.getJSONObject(i);
                if(id.equals(item.optString("id"))){
                  if(balanced){
                    for(DialIn.Field f:DialIn.Field.values()){
                      double value=shot.optDouble(f.shotKey,Double.NaN);
                      if(!DialIn.allowed(f,value,item,shot.optDouble("dose_target_g")))throw new IOException("Shot targets are outside recipe limits");
                      item.put(f.recipeKey,value);
                    }
                    int grind=shot.optInt("grind_setting",-1);
                    if(grind>=1&&grind<=30)item.put("grind",grind);
                    item.remove("yield_max_g");item.put("dial_target_shot",shot.getString("start_utc"));
                  }else{
                    if(!DialIn.allowed(a.field,a.after,item,shot.optDouble("dose_target_g")))throw new IOException("Value outside recipe limits");
                    item.put(a.field.recipeKey,a.after);
                    if(a.field==DialIn.Field.YIELD)item.remove("yield_max_g");
                  }
                  item=RecipeStore.validate(item);updated=item;
                }next.put(item);
              }
              if(updated==null)throw new IOException("Recipe no longer exists");
              __activity.recipes.save(next);if(balanced)__activity.ensureFavourite(shot.optString("start_utc"));
              if(__activity.selectedRecipe!=null&&id.equals(__activity.selectedRecipe.optString("id")))__activity.selectedRecipe=updated;
              __activity.toast("Recipe saved");__activity.refreshDialScreen();
            }catch(Exception e){__activity.toast("Recipe not saved: "+e.getMessage());}
          }).show();
    }

}
