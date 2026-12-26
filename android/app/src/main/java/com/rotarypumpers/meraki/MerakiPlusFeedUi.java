package com.rotarypumpers.meraki;
import android.widget.*;
import android.view.View;
import android.text.InputType;
import android.app.AlertDialog;
import android.content.Intent;

final class MerakiPlusFeedUi {
 static void settings(MainActivity a){
  MerakiPlusFeedSettings prefs=new MerakiPlusFeedSettings(a);
  LinearLayout panel=new LinearLayout(a);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(a.dp(16),a.dp(8),a.dp(16),a.dp(8));
  Switch enabled=new Switch(a);enabled.setText("Enable Meraki+ feed");enabled.setChecked(prefs.enabled());panel.addView(enabled);
  EditText host=field(a,panel,"Broker address",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
  EditText port=field(a,panel,"Port",InputType.TYPE_CLASS_NUMBER);port.setText("1883");
  EditText user=field(a,panel,"Username",InputType.TYPE_CLASS_TEXT);
  EditText pass=field(a,panel,"Password",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
  CheckBox tls=new CheckBox(a);tls.setText("TLS");panel.addView(tls);
  try{MerakiPlusFeedSettings.Config c=prefs.load();if(c!=null){host.setText(c.host);port.setText(String.valueOf(c.port));user.setText(c.user);pass.setText(c.password);tls.setChecked(c.tls);}}catch(Exception ignored){}
  TextView note=new TextView(a);note.setText("Read-only. Receives shots while Companion is open. Use a broker account with subscribe-only access.");panel.addView(note);
  ScrollView scroll=new ScrollView(a);scroll.addView(panel);
  AlertDialog d=LightDialogs.builder(a).setTitle("Meraki+ feed (MQTT)").setView(scroll).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();
  d.setOnShowListener(x->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{
   if(enabled.isChecked())prefs.save(new MerakiPlusFeedSettings.Config(host.getText().toString().trim(),Integer.parseInt(port.getText().toString()),user.getText().toString(),pass.getText().toString(),tls.isChecked()));
   prefs.enabled(enabled.isChecked());a.plusFeed.restart();d.dismiss();
  }catch(Exception e){a.toast("Check broker settings");}}));d.show();
 }
 static EditText field(MainActivity a,LinearLayout panel,String label,int type){EditText e=new EditText(a);e.setHint(label);e.setInputType(type);e.setSingleLine(true);panel.addView(e);return e;}
 static void pick(MainActivity a){a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),7185);}
 static void result(MainActivity a,Intent data){a.annotations.execute(()->{try(java.io.InputStream in=a.getContentResolver().openInputStream(data.getData())){
  if(in==null)throw new java.io.IOException("Cannot open file");String text=new String(MainActivity.readBounded(in,32*1024*1024),java.nio.charset.StandardCharsets.UTF_8);
  MerakiPlusImport.Merge m=MerakiPlusImport.save(a,MerakiPlusImport.parse(text));a.toast("Imported "+m.added.size()+", updated curves "+m.upgraded+", skipped "+m.skipped);a.runOnUiThread(()->a.show(true));
 }catch(Exception e){a.toast("Meraki+ import failed: "+e.getMessage());}});}
 static void update(MainActivity a){
  if(a.plusFeed==null||a.currentPage!=0||a.body==null)return;
  String text=a.plusFeed.live();
  if(text.isEmpty()){if(a.plusLive!=null){android.view.ViewParent parent=a.plusLive.getParent();if(parent instanceof android.view.ViewGroup)((android.view.ViewGroup)parent).removeView(a.plusLive);a.plusLive=null;}return;}
  if(a.plusLive==null&&a.body.getParent() instanceof LinearLayout){
   LinearLayout shell=(LinearLayout)a.body.getParent();a.plusLive=new TextView(a);a.plusLive.setPadding(a.dp(12),a.dp(6),a.dp(12),a.dp(6));shell.addView(a.plusLive,0,new LinearLayout.LayoutParams(-1,-2));
  }
  if(a.plusLive!=null)a.plusLive.setText(text);
 }
}
