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

    private static JSONArray legacyHistory(MainActivity __activity) {
        try{JSONObject h=new JSONObject(__activity.getPreferences(0).getString("dial_history","{}"));
            if(!__activity.latestShotId().equals(h.optString("shot"))||!new SecureLinkCredentials(__activity).configured()||
               !new SecureLinkCredentials(__activity).load().pin.equals(h.optString("pin")))return new JSONArray();
            return h.optJSONArray("changes")==null?new JSONArray():h.getJSONArray("changes");
        }catch(Exception e){return new JSONArray();}
    }

    static JSONObject latestForRecipe(JSONArray shots,JSONObject recipe){
        if(recipe==null||recipe.optString("id").isEmpty())return null;
        JSONObject latest=null;for(int i=0;i<shots.length();i++){JSONObject s=shots.optJSONObject(i),r=s==null?null:s.optJSONObject("recipe");
            if(r!=null&&recipe.optString("id").equals(r.optString("id"))&&(latest==null||s.optString("start_utc").compareTo(latest.optString("start_utc"))>0))latest=s;}
        return latest;
    }

    // Keep the previous distinction between current advice and older history.
    static boolean isCurrentHint(MainActivity a,JSONObject shot){
        if(shot==null||MerakiPlusImport.isPlus(shot)||a.selectedRecipe==null||shot.optJSONObject("recipe")==null||
           !a.selectedRecipe.optString("id").equals(shot.optJSONObject("recipe").optString("id")))return false;
        JSONObject newest=latestForRecipe(a.shots,shot.optJSONObject("recipe"));
        return newest!=null&&shot.optString("start_utc").equals(newest.optString("start_utc"))&&shot.optString("start_utc").equals(a.latestShotId());
    }

    static DialIn.Advice dialAdvice(MainActivity __activity, JSONObject shot) {
        DialIn.Advice a=DialIn.assess(shot,__activity.shots);if(!a.actionable()||!isCurrentHint(__activity,shot))return a;
        JSONArray history=legacyHistory(__activity);
        for(int i=history.length()-1;i>=0;i--){JSONObject h=history.optJSONObject(i);
            if(h!=null&&h.optInt("field",-1)==a.field.index&&__activity.selectedRecipe!=null&&__activity.selectedRecipe.optString("id").equals(h.optString("recipe"))){
                double scale=a.field==DialIn.Field.DOSE?10.0:1.0;
                return DialIn.rebase(a,h.optInt("after")/scale,__activity.selectedRecipe,shot.optDouble("dose_target_g",Double.NaN));
            }}
        return a;
    }

    static void refreshDialScreen(MainActivity __activity) {
        if(__activity.currentPage==0){__activity.dashboardSavedFor=null;__activity.dashboardRefresh();}
        else if(__activity.currentPage==3&&!__activity.detailShotId.isEmpty())__activity.showShotDetails(__activity.currentShot(__activity.detailShotId,new JSONObject()));
        else if(__activity.currentPage==2)__activity.showRecipes();
    }

    static void renderDialPanel(MainActivity __activity, LinearLayout panel, JSONObject shot) {
        panel.removeAllViews();DialIn.Advice advice=__activity.dialAdvice(shot);
        boolean save=!ShotDose.manual(shot)&&(DialHintSettings.enabled(__activity)&&advice.actionable()||"Balanced".equals(shot.optString("taste")));
        panel.setVisibility(View.VISIBLE);
        panel.setPadding(__activity.dp(14),0,__activity.dp(14),__activity.dp(8));
        if(!ShotDose.manual(shot))panel.addView(__activity.button("Use as ghost",()->GhostChoice.choose(__activity,shot)));
        if(save)panel.addView(__activity.button("Save to recipe",()->__activity.dialSave(shot)));
    }

    static void dialSave(MainActivity __activity, JSONObject original) {
        JSONObject shot=__activity.currentShot(original.optString("start_utc"),original),r=shot.optJSONObject("recipe");
        DialIn.Advice a=__activity.dialAdvice(shot);boolean balanced="Balanced".equals(shot.optString("taste"));
        if(ShotDose.manual(shot)||r==null||(!balanced&&(!DialHintSettings.enabled(__activity)||!a.actionable())))return;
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
                    double grind=shot.optDouble("grind_setting",-1);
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
