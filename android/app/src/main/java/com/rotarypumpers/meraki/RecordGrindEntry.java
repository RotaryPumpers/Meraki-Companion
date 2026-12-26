package com.rotarypumpers.meraki;

import android.app.AlertDialog;
import android.text.InputType;
import android.widget.EditText;
import com.rotarypumpers.meraki.core.GrindSteps;
import com.rotarypumpers.meraki.core.RecordPresentation;
import org.json.*;

/** Local grind metadata only. No control or transport calls. */
final class RecordGrindEntry {
 static final String UNASSIGNED="record_unassigned_grind";
 private static boolean editable(MainActivity a){
  return !a.running.get()&&!a.busy.get()||a.recordFresh()&&RecordPresentation.canAdjust(true,a.recordSample,a.recordState);
 }
 static double unassigned(MainActivity a){
  try{double value=Double.parseDouble(a.getPreferences(0).getString(UNASSIGNED,""));return GrindSteps.valid(value)?value:Double.NaN;}catch(NumberFormatException e){return Double.NaN;}
 }
 static void show(MainActivity a){
  if(!editable(a)){a.toast("Enter grind when the machine is idle.");return;}
  JSONObject recipe=a.selectedRecipe;
  double current=recipe==null?unassigned(a):recipe.optDouble("grind");
  if(!Double.isFinite(current)&&a.recordFresh())current=a.recordSample.registers[37];
  EditText input=new EditText(a);input.setSingleLine(true);input.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
  if(Double.isFinite(current))input.setText(GrindSteps.format(current));
  AlertDialog dialog=LightDialogs.builder(a).setTitle("Grind setting").setMessage(recipe==null?"Enter the grinder dial setting for your shots. This does not change the machine.":"Enter the grinder dial setting for this recipe. This does not change the machine.").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();
  if(recipe==null)dialog.setButton(AlertDialog.BUTTON_NEUTRAL,"Clear",(d,w)->{if(editable(a)){a.getPreferences(0).edit().remove(UNASSIGNED).apply();a.dashboardRefresh();}});
  dialog.show();
  dialog.getButton(-1).setOnClickListener(v->{
   try{
    if(!editable(a))throw new IllegalArgumentException("Enter grind when the machine is idle.");
    double n=Double.parseDouble(input.getText().toString().trim());
    if(!GrindSteps.valid(n))throw new IllegalArgumentException("Enter a grind setting from 1 to 30.");
    if(recipe==null){if(a.selectedRecipe!=null)throw new IllegalArgumentException("The recipe changed. Open grind again.");a.getPreferences(0).edit().putString(UNASSIGNED,Double.toString(n)).apply();}
    else{
     if(a.selectedRecipe==null||!recipe.optString("id").equals(a.selectedRecipe.optString("id")))throw new IllegalArgumentException("The recipe changed. Open grind again.");
     JSONArray all=a.recipes.load();JSONObject updated=null;
     for(int i=0;i<all.length();i++){JSONObject r=all.getJSONObject(i);if(r.optString("id").equals(recipe.optString("id"))){r.put("grind",n);updated=r;break;}}
     if(updated==null)throw new IllegalArgumentException("Recipe no longer exists.");
     a.recipes.save(all);a.selectedRecipe=updated;
    }
    a.dashboardRefKey="";a.recordReferenceKey="";dialog.dismiss();a.dashboardRefresh();
   }catch(Exception e){a.toast("Could not save grind: "+e.getMessage());}
  });
 }
 static JSONObject attach(MainActivity a,JSONObject shot,JSONObject recordingRecipe)throws JSONException{
  JSONObject snapshot=recordingRecipe;
  double observed=shot.optDouble("grind_setting");
  double entered=Double.NaN;
  if(recordingRecipe==null){entered=unassigned(a);if(Double.isFinite(entered))shot.put("grind_setting",entered);return null;}
  JSONObject selected=a.selectedRecipe;
  if(selected!=null&&selected.optString("id").equals(recordingRecipe.optString("id"))){
   double chosen=selected.optDouble("grind");if(Double.isFinite(chosen)){snapshot=new JSONObject(recordingRecipe.toString());snapshot.put("grind",chosen);}
  }
  entered=snapshot.optDouble("grind");
  double grind=GrindSteps.preferDecimal(entered,observed);
  if(Double.isFinite(grind))shot.put("grind_setting",grind);
  return snapshot;
 }
}
