package com.rotarypumpers.meraki;

import android.app.Dialog;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.util.concurrent.*;

/** Guided removal, with a persisted phone-private record for both restarts. */
final class RemovalScreen {
 private final MainActivity a;
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private Dialog dialog;private LinearLayout body;private TextView status;
 private final TextView[] steps=new TextView[6];
 private boolean started,secondRestartAlreadyDone;
 RemovalScreen(MainActivity a){this.a=a;}
 static boolean pending(Context c){return c.getSharedPreferences("removal_flow",0).contains("state");}
 private int dp(int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
 private GradientDrawable shape(int color,int border){
  GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(16));d.setStroke(dp(2),border);return d;
 }
 private TextView text(String s,int size,int color){
  TextView t=new TextView(a);t.setTypeface(a.getResources().getFont(R.font.space_grotesk));t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(5),0,dp(5));return t;
 }
 private void screen(String title,String subtitle){
  ScrollView scroll=new ScrollView(a);scroll.setBackgroundColor(CompanionPalette.SURFACE);
  body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(20),dp(20),dp(20),dp(24));scroll.addView(body);
  body.addView(text("⚙  Companion",16,CompanionPalette.ACCENT));
  TextView h=text(title,27,CompanionPalette.TEXT);h.setTypeface(a.getResources().getFont(R.font.space_grotesk),Typeface.BOLD);body.addView(h);
  body.addView(text(subtitle,16,CompanionPalette.MUTED));
  dialog.setContentView(scroll);
 }
 private LinearLayout card(){
  LinearLayout c=new LinearLayout(a);c.setOrientation(LinearLayout.VERTICAL);c.setPadding(dp(16),dp(12),dp(16),dp(12));
  c.setBackground(shape(CompanionPalette.CARD,CompanionPalette.CARD_BORDER));
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(12);body.addView(c,p);return c;
 }
 private void button(LinearLayout parent,String label,boolean primary,Runnable action){
  Button b=new Button(a);b.setAllCaps(false);b.setText(label);b.setTextSize(16);
  b.setTextColor(primary?0xffffffff:CompanionPalette.ACCENT);
  b.setBackground(shape(primary?CompanionPalette.ACCENT:CompanionPalette.CARD,CompanionPalette.CARD_BORDER));
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(10);parent.addView(b,p);
  b.setOnClickListener(v->action.run());
 }
 private boolean savedClean(){
  try{
   String raw=a.getSharedPreferences("removal_flow",0).getString("state",null);
   return raw!=null&&new JSONObject(raw).optBoolean("clean",false);
  }catch(Exception ignored){return false;}
 }
 void show(){
  dialog=new Dialog(a,android.R.style.Theme_Material_Light_NoActionBar);
  dialog.setOnDismissListener(d->{if(!started)worker.shutdownNow();});
  dialog.setCancelable(true);
  if(pending(a))confirm(savedClean(),true);else choose();
  dialog.show();
 }
 private void choose(){
  screen("Remove Companion from the machine?","Choose what to keep on the Meraki. Your phone journal, recipes and private backups stay on this phone.");
  LinearLayout c=card();
  c.addView(text("Keep recovery for an easy reinstall",19,CompanionPalette.TEXT));
  c.addView(text("Keeps the machine recovery folder and this phone’s pairing for a later reinstall.",16,CompanionPalette.MUTED));
  button(c,"Keep recovery for an easy reinstall",true,()->confirm(false,false));
  LinearLayout clean=card();
  clean.addView(text("Remove everything (clean)",19,CompanionPalette.TEXT));
  clean.addView(text("Removes Companion files, recovery and machine pairing. This phone will forget the machine pairing.",16,CompanionPalette.MUTED));
  button(clean,"Remove everything (clean)",false,()->confirm(true,false));
  button(body,"Cancel",false,()->dialog.dismiss());
 }
 private void confirm(boolean clean,boolean resume){
  screen(resume?"Resume removal?":clean?"Confirm clean removal":"Confirm removal",
   clean?"The Meraki will return to stock. The phone journal, recipes and private backup will be kept.":
    "The Meraki will return to stock with its recovery folder retained.");
  LinearLayout c=card();
  c.addView(text(clean?"A verified private backup is saved first. Companion, its machine recovery folder and machine pairing will be removed. This phone will forget the pairing.":
   "A verified private backup is saved first. Machine recovery and this phone’s pairing are kept for an easy reinstall.",16,CompanionPalette.TEXT));
  c.addView(text("Keep the Meraki idle. Follow the two normal power-cycle prompts.",15,CompanionPalette.MUTED));
  button(c,resume?"Resume removal":clean?"Confirm clean removal":"Confirm removal",true,()->start(clean));
  button(c,"Cancel",false,()->{if(resume)dialog.dismiss();else choose();});
 }
 private void start(boolean clean){
  dialog.setCancelable(false);screen("Removing Companion","Keep this screen open. Follow the restart prompts when shown.");
  LinearLayout c=card();status=text("Preparing connection…",16,CompanionPalette.TEXT);c.addView(status);
  String[] labels={"Save backup","Restore stock startup","First restart","Remove inactive files","Second restart","Verify stock"};
  for(int i=0;i<labels.length;i++){steps[i]=text("○  "+labels[i],15,CompanionPalette.MUTED);c.addView(steps[i]);}
  a.prepareMachineMaintenance(()->{
   a.keepRemovalScreenOn(true);
   worker.execute(()->{
   try{
    RemovalWorkflow.Store store=new RemovalWorkflow.Store(){
     final SharedPreferences prefs=a.getSharedPreferences("removal_flow",0);
     public JSONObject load()throws Exception{
      String raw=prefs.getString("state",null);if(raw==null)return null;
      JSONObject j=new JSONObject(raw);String[] receipt=j.getString("backup").split(":",-1);
      if(receipt.length!=2||!receipt[0].matches("removal-[0-9a-f-]{36}\\.tar\\.gz")||!receipt[1].matches("[0-9a-f]{64}"))
       throw new IOException("Saved backup receipt is invalid");
      File file=new File(new File(a.getFilesDir(),"machine-recovery"),receipt[0]);
      if(!file.isFile()||!receipt[1].equals(LocalBundle.sha(file)))throw new IOException("Private backup is missing or changed");
      RemovalBackupReceiver.verifyArchive(file);return j;
     }
     public void save(JSONObject j)throws Exception{if(!prefs.edit().putString("state",j.toString()).commit())throw new IOException("Cannot save removal progress");}
     public void clear()throws Exception{
      // This is called only after stock verification. Preserve the saved flow
      // if local forgetting fails so verification can be resumed safely.
      if(clean){
       JSONObject savedState=load();
       if(savedState==null)throw new IOException("Saved removal state is missing");
       new SecureLinkCredentials(a).forgetForHost(a,savedState.getString("host"));
      }
      if(!prefs.edit().remove("state").commit())throw new IOException("Cannot save removal result");
     }
    };
    JSONObject saved=store.load();
    String host=saved==null?a.maintenanceHost():saved.getString("host");
    RemovalWorkflow flow=new RemovalWorkflow(store,h->new RemovalMachine(a,h,clean),()->Thread.sleep(5000),(phase,msg)->{
     if(!phase.equals("done"))update(phase,msg);
    });
    flow.run(host,clean);
    a.runOnUiThread(()->result(true,"Removed. Your Meraki is back to stock ✓",(clean?"Machine recovery and pairing were removed. Your phone journal and private backup were kept.":"Machine recovery and phone pairing were kept for reinstall. Your journal and private backup were kept.")+(secondRestartAlreadyDone?" Restart already done.":"")));
   }catch(Exception e){
    String detail=e instanceof RemovalWorkflow.Failure?((RemovalWorkflow.Failure)e).details():safe(e);
    a.runOnUiThread(()->result(false,"Removal stopped",detail));
   }finally{a.runOnUiThread(()->{a.keepRemovalScreenOn(false);a.finishMachineMaintenance();});worker.shutdown();}
   });
  },reason->{worker.shutdownNow();result(false,"Removal could not start",reason);});
 }
 private static String safe(Exception e){
  if(e instanceof java.net.SocketTimeoutException)return "The machine did not respond in time. Keep the backup and resume when it is back.";
  String s=e.getMessage();if(s==null||s.length()>200||s.matches(".*[0-9a-fA-F]{32,}.*"))return "The machine connection or private backup could not be verified. Resume after checking Wi-Fi.";
  return s;
 }
 private void update(String phase,String msg){a.runOnUiThread(()->{
  if(phase.equals("restart2done"))secondRestartAlreadyDone=true;
  if(status!=null)status.setText(msg);
  int current=switch(phase){case "backup"->0;case "prepare"->1;case "restart1"->2;case "finish"->3;case "restart2"->4;case "restart2done","restart2observed","verify"->5;default->0;};
  String[] labels={"Save backup","Restore stock startup","First restart","Remove inactive files","Second restart","Verify stock"};
  for(int i=0;i<steps.length;i++)if(steps[i]!=null){
   String label=i==4&&secondRestartAlreadyDone?"Second restart · already done":labels[i];
   steps[i].setText((i<current?"✓  ":i==current?"●  ":"○  ")+label);
   steps[i].setTextColor(i<=current?CompanionPalette.ACCENT:CompanionPalette.MUTED);
  }
 });}
 private void result(boolean ok,String title,String detail){
  started=true;dialog.setCancelable(true);screen(title,detail);LinearLayout c=card();
  if(!ok){
   c.addView(text("Progress and any verified backup are retained. Resume from Machine connection after resolving the issue.",15,CompanionPalette.MUTED));
   button(c,"Copy details",false,()->{
    ClipboardManager cm=(ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE);
    cm.setPrimaryClip(ClipData.newPlainText("Removal details",detail));Toast.makeText(a,"Details copied",Toast.LENGTH_SHORT).show();
   });
  }
  button(c,"Close",true,()->dialog.dismiss());
 }
}
