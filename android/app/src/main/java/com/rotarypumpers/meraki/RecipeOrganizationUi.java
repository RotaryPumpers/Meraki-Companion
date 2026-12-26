package com.rotarypumpers.meraki;
import android.app.AlertDialog;import android.graphics.Color;import android.graphics.Paint;import android.graphics.Typeface;import android.graphics.drawable.GradientDrawable;import android.view.*;import android.widget.*;import org.json.*;import java.util.*;import java.time.ZoneId;

/** Local recipe list organization and editable checklist; no machine interfaces. */
final class RecipeOrganizationUi {
 private final MainActivity a; private final CareJobsLayout ui;
 RecipeOrganizationUi(MainActivity a){this.a=a;ui=new CareJobsLayout(a);}
 int dp(int x){return a.dp(x);}
 void add(LinearLayout parent,List<JSONObject> list,JSONObject featured,JSONObject selected){
  LinearLayout content=ui.column();content.setTag("recipe-organization");content.setPadding(dp(14),dp(4),dp(14),dp(14));parent.addView(content,-1,-2);
  if(featured!=null){
   LinearLayout metadata=ui.column();content.addView(metadata,-1,-2);
   LinearLayout progress=ui.row();metadata.addView(progress,-1,-2);RecipeOrganization.Window n=RecipeOrganization.window(featured,a.shots,5);progress.addView(new CarePie(a,n.fraction(),false,n.label()),dp(22),dp(22));TextView window=ui.text(n.label(),13,ui.muted,false);window.setPadding(dp(8),0,0,0);progress.addView(window,new LinearLayout.LayoutParams(0,-2,1));
   addTags(metadata,featured);
   try{JSONObject bag=new BagStore(a.getFilesDir()).find(featured.optString("bag_id"));String weight=RecipeOrganization.bagWeight(bag,a.shots,ZoneId.systemDefault());if(!weight.isEmpty()){TextView label=ui.text(weight,14,ui.muted,false);label.setTag("recipe-bag-weight");metadata.addView(label,-1,-2);}}catch(Exception ignored){}
   if(featured.optString("id").equals(a.viewingRecipe)){checklist(content,featured);TextView all=ui.pill("All recipes",false,()->{a.viewingRecipe="";a.showRecipes();});content.addView(all,-1,-2);}else{TextView open=ui.pill("Open checklist",false,()->{a.viewingRecipe=featured.optString("id");a.showRecipes();});content.addView(open,-1,-2);}
  }
  List<JSONObject> others=new ArrayList<>();
  for(JSONObject r:list){if(featured!=null&&selected!=null&&r.optString("id").equals(featured.optString("id"))&&r.optString("id").equals(selected.optString("id")))continue;others.add(r);}
  if(selected!=null){JSONObject next=null;for(JSONObject r:others)if(r.optString("id").equals(selected.optString("id"))){next=r;break;}if(next!=null){heading(content,"Next shot");row(content,next);others.remove(next);}}
  for(Map.Entry<String,List<JSONObject>> group:RecipeOrganization.groups(others).entrySet()){heading(content,group.getKey());for(JSONObject r:group.getValue())row(content,r);}
 }
 void heading(LinearLayout p,String name){TextView h=ui.text(name,17,ui.ink,true);h.setPadding(0,dp(12),0,dp(4));p.addView(h,-1,-2);}
 void row(LinearLayout p,JSONObject r){
  ui.divider(p);LinearLayout line=ui.row();line.setTag("recipe-row-"+r.optString("id"));line.setPadding(0,dp(7),0,dp(7));p.addView(line,-1,-2);
  RecipeOrganization.Window n=RecipeOrganization.window(r,a.shots,5);CarePie pie=new CarePie(a,n.fraction(),false,n.label());pie.setTag("recipe-pie");line.addView(pie,dp(22),dp(22));
  View photo=a.recipeThumbnail(r);if(photo==null){photo=new View(a);photo.setBackground(ui.shape(ApprovedPages.swatch(r),0,7));}
  photo.setTag("recipe-thumbnail");LinearLayout.LayoutParams thumb=new LinearLayout.LayoutParams(dp(34),dp(44));thumb.leftMargin=dp(7);line.addView(photo,thumb);
  LinearLayout words=ui.column();LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(10);line.addView(words,lp);
  TextView title=ui.text(r.optString("name"),17,ui.ink,true);words.addView(title,-1,-2);words.addView(ui.text(RecipeCardLabels.doseYield(r)+" · grind "+RecipeCardLabels.tiles(r)[3],13,ui.muted,false),-1,-2);addTags(words,r);
  words.setOnClickListener(v->{a.viewingRecipe=r.optString("id");a.showRecipes();});pie.setOnClickListener(v->words.performClick());
  TextView options=ui.pill("⋯",false,()->a.recipeOptions(r));options.setContentDescription("Options for "+r.optString("name"));line.addView(options,dp(44),-2);
 }
 void addTags(LinearLayout parent,JSONObject recipe){
  JSONArray tags=RecipeOrganization.tags(recipe);if(tags.length()==0)return;
  // Horizontal scroll keeps each pill readable and avoids condensing long tags.
  HorizontalScrollView scroll=new HorizontalScrollView(a);scroll.setHorizontalScrollBarEnabled(false);LinearLayout row=ui.row();scroll.addView(row,-2,-2);parent.addView(scroll,-1,-2);
  for(int i=0;i<tags.length();i++){TextView t=ui.text(tags.optString(i),12,ui.green,false);t.setBackground(ui.shape(CompanionPalette.TRACK,0,14));t.setPadding(dp(8),dp(3),dp(8),dp(3));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.rightMargin=dp(5);row.addView(t,lp);}
 }
 void checklist(LinearLayout p,JSONObject recipe){
  LinearLayout card=ui.card(p,"recipe-checklist");LinearLayout header=ui.row();card.addView(header,-1,-2);header.addView(ui.text("Dialing-in checklist",17,ui.ink,true),new LinearLayout.LayoutParams(0,-2,1));TextView add=ui.pill("+",false,()->addItem(recipe));add.setContentDescription("Add checklist item");header.addView(add,dp(42),-2);
  card.addView(ui.text("Your own prep steps for this recipe — tick them off while you dial in.",13,ui.muted,false),-1,-2);
  JSONArray list=RecipeOrganization.checklist(recipe);
  if(list.length()==0)card.addView(ui.text("Add steps like WDT, level tamp or purge grinder.",13,ui.muted,false),-1,-2);
  for(int i=0;i<list.length();i++){JSONObject item=list.optJSONObject(i);int index=i;boolean done=item.optBoolean("done");LinearLayout row=ui.row();row.setPadding(0,dp(4),0,dp(4));card.addView(row,-1,-2);
   TextView check=ui.text(done?"✓":"",17,done?Color.WHITE:ui.green,true);check.setGravity(Gravity.CENTER);check.setBackground(ui.shape(done?ui.green:Color.TRANSPARENT,ui.green,15));check.setContentDescription(done?"Uncheck item":"Check item");LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(dp(27),dp(27));cp.rightMargin=dp(7);row.addView(check,cp);TextView words=ui.text(item.optString("text"),14,done?ui.muted:ui.ink,false);if(done)words.setPaintFlags(words.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG);row.addView(words,new LinearLayout.LayoutParams(0,-2,1));View.OnClickListener toggle=v->change(recipe,index,"",false);check.setOnClickListener(toggle);words.setOnClickListener(toggle);
   TextView delete=ui.text("×",20,ui.muted,false);delete.setGravity(Gravity.CENTER);delete.setContentDescription("Delete checklist item");delete.setOnClickListener(v->LightDialogs.builder(a).setTitle("Delete checklist item?").setMessage(item.optString("text")).setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->change(recipe,index,"",true)).show());row.addView(delete,dp(40),dp(36));
  }
 }
 private void addItem(JSONObject r){EditText edit=new EditText(a);edit.setHint("Checklist item");edit.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(200)});LightDialogs.builder(a).setTitle("Add checklist item").setView(edit).setNegativeButton("Cancel",null).setPositiveButton("Add",(d,w)->change(r,-1,edit.getText().toString(),false)).show();}
 private void change(JSONObject recipe,int index,String text,boolean delete){try{JSONObject updated=RecipeOrganization.updateChecklist(a.recipes,recipe.optString("id"),index,text,delete);if(a.selectedRecipe!=null&&a.selectedRecipe.optString("id").equals(updated.optString("id")))a.selectedRecipe=updated;a.viewingRecipe=updated.optString("id");a.showRecipes();}catch(Exception e){a.toast("Checklist not saved: "+e.getMessage());}}
}
