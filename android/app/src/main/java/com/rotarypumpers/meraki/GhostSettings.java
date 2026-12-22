package com.rotarypumpers.meraki;
import android.content.Context;
import android.app.Activity;
import android.content.SharedPreferences;
final class GhostSettings {
 static final String EXPLANATION="The ghost is a faint curve of one of your good shots, drawn behind the shot you're pulling so you can see if you're running faster or slower.\n"
   +"To set it: pull a shot you like with a recipe, mark it Balanced, then tap Save to recipe. That shot becomes the recipe's reference shot.\n"
   +"If there's no reference shot yet, Companion uses a favourite or an earlier on-target shot for that recipe.";
 static final String NO_GHOST="No ghost yet · save a reference shot for this recipe";
 static void explain(Activity a){LightDialogs.builder(a).setTitle("Ghost shot").setMessage(EXPLANATION).setPositiveButton("Got it",null).show();}
 static void explainFirstEnable(Activity a,boolean on){
  if(!on)return;
  SharedPreferences prefs=a.getSharedPreferences("shot_insights",0);
  if(prefs.getBoolean("ghost_explanation_shown",false))return;
  explain(a);
  prefs.edit().putBoolean("ghost_explanation_shown",true).apply();
 }
 static boolean enabled(Context c){return c.getSharedPreferences("shot_insights",0).getBoolean("ghost",true);}
 static void set(Context c,boolean on){c.getSharedPreferences("shot_insights",0).edit().putBoolean("ghost",on).apply();}
}
