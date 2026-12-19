package com.rotarypumpers.meraki;

import android.app.Activity;
import android.os.*;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import com.rotarypumpers.meraki.core.*;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;

/** Guided, local-only first installation. Each page is scrollable for large text. */
public final class PhoneSetupActivity extends Activity {
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private LinearLayout column;
 private String host;
 private PhoneSetupEngine.Check checked;
 private PhoneSetupNetwork network;
 private boolean working;
 private int page;
 private final TextView[] progressRows=new TextView[SetupProgress.values().length];
 private TextView progressStatus;
 private int progressIndex=-1;
 private boolean pairOnly(){return getIntent().getBooleanExtra("pair_only",false);}
 private boolean demo(){return BuildConfig.DEBUG && "demo".equals(BuildConfig.BUILD_TYPE);}
 private String scenario(){return demo()?getIntent().getStringExtra("scenario"):"";}
 private static final int BG=CompanionPalette.BACKGROUND,FG=CompanionPalette.TEXT,
  MUTED=CompanionPalette.MUTED,COPPER=CompanionPalette.CARD_BORDER,GREEN=CompanionPalette.ACCENT;
 @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);findPage();}
 private int dp(float v){return (int)(getResources().getDisplayMetrics().density*v+.5f);}
 private GradientDrawable card(int color,int border){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(16));g.setStroke(dp(1),border);return g;}
 private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setTypeface(getResources().getFont(R.font.space_grotesk));t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(5),0,dp(5));return t;}
 private void screen(int p,String title,String subtitle){
  page=p;ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
  column=new LinearLayout(this);column.setOrientation(LinearLayout.VERTICAL);column.setPadding(dp(20),dp(20),dp(20),dp(28));scroll.addView(column);setContentView(scroll);
  TextView header=text("⚙  Companion",18,GREEN);header.setTypeface(getResources().getFont(R.font.space_grotesk),Typeface.BOLD);column.addView(header);
  if(demo())column.addView(text("SIMULATED MACHINE · NO NETWORK",14,GREEN));
  TextView heading=text(title,27,FG);heading.setTypeface(getResources().getFont(R.font.space_grotesk),Typeface.BOLD);column.addView(heading);
  column.addView(text(subtitle,16,MUTED));
 }
 private LinearLayout panel(){LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(16),dp(12),dp(16),dp(12));box.setBackground(card(CompanionPalette.CARD,COPPER));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(12);column.addView(box,p);return box;}
 private void button(LinearLayout parent,String label,Runnable r,boolean primary){
  Button b=new Button(this);b.setTypeface(getResources().getFont(R.font.space_grotesk));b.setText(label);b.setAllCaps(false);b.setTextSize(16);b.setTextColor(primary?0xffffffff:GREEN);b.setBackground(card(primary?GREEN:CompanionPalette.CARD,primary?GREEN:COPPER));
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(10);parent.addView(b,p);b.setOnClickListener(v->r.run());
 }
 private void cancel(){if(!working)finish();}
 private void findPage(){
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  working=false;screen(0,pairOnly()?"Pair with this machine":"Set up your Meraki",pairOnly()?"Connect this phone to the already installed Companion service. No installation is performed.":"Install Companion's machine software using this phone on your home Wi-Fi.");
  LinearLayout box=panel();box.addView(text("Find your machine",19,FG));box.addView(text("Keep the Meraki on and idle. Finding checks nearby addresses for a local connection. Checking the selected machine reads its version information.",16,MUTED));
  button(box,"Find machines",()->search(),true);
  button(box,"Enter address manually",()->manual(),false);
  button(column,"Close",this::cancel,false);
 }
 private void waitPage(String title,String msg){
  working=true;screen(9,title,msg);LinearLayout box=panel();ProgressBar bar=new ProgressBar(this);box.addView(bar);
 }
 private void setupProgressPage(){
  working=true;progressIndex=-1;
  screen(10,"Setting up your Meraki","Keep the machine idle and Companion open.");
  LinearLayout box=panel();
  LinearLayout banner=new LinearLayout(this);banner.setGravity(Gravity.CENTER_VERTICAL);
  box.addView(banner,-1,-2);
  banner.addView(new SetupCupView(this),dp(44),dp(44));
  progressStatus=text("Preparing setup…",16,FG);
  progressStatus.setPadding(dp(12),0,0,0);
  progressStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  banner.addView(progressStatus,new LinearLayout.LayoutParams(0,-2,1));
  View divider=new View(this);divider.setBackgroundColor(COPPER);
  LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(-1,dp(1));
  line.topMargin=dp(10);line.bottomMargin=dp(5);box.addView(divider,line);
  for(SetupProgress step:SetupProgress.values()){
   TextView row=text("○  "+step.label,15,MUTED);
   row.setPadding(0,dp(4),0,dp(4));
   progressRows[step.ordinal()]=row;box.addView(row);
  }
 }
 private void setupProgress(String message){
  if(page!=10||progressStatus==null)return;
  SetupProgress step=SetupProgress.fromMessage(message);
  if(step==null){progressStatus.setText(message);return;}
  if(step.ordinal()<progressIndex)return;
  progressIndex=step.ordinal();
  progressStatus.setText(step.message+"…");
  for(SetupProgress item:SetupProgress.values()){
   TextView row=progressRows[item.ordinal()];
   boolean done=item.ordinal()<progressIndex,active=item.ordinal()==progressIndex;
   row.setText((done?"✓  ":active?"●  ":"○  ")+item.label);
   row.setTextColor(done||active?GREEN:MUTED);
   row.setContentDescription(item.label+(done?", complete":active?", in progress":", pending"));
  }
 }
 private interface Work<T>{T run()throws Exception;}
 private interface Done<T>{void done(T v);}
 private <T> void run(Work<T> task,Done<T> done){
  worker.execute(()->{try{T v=task.run();runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()){working=false;done.done(v);}});}
  catch(Exception e){String message=e.getMessage()==null?"Connection failed.":e.getMessage();runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()){working=false;error(message,e instanceof PhoneSetupEngine.SetupFailure ? ((PhoneSetupEngine.SetupFailure)e).details() : "Check: setup\nRead: "+message);}});}});
 }
 private void error(String message,String details){
  getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  screen(5,"Setup stopped",message);LinearLayout box=panel();
  box.addView(text(details,16,MUTED));
  if(message.toLowerCase(Locale.US).contains("connection lost"))
   box.addView(text("Keep your backup. Do not retry automatically. Check machine status with the recovery kit.",16,MUTED));
  button(box,"Copy details",()->{
   android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
   clipboard.setPrimaryClip(ClipData.newPlainText("Companion setup details",message+"\n"+details));
   Toast.makeText(this,"Details copied",Toast.LENGTH_SHORT).show();
  },false);
  button(box,"Close",this::cancel,true);button(box,"Back to start",this::findPage,false);
  backupButton(box);
 }
 private void search(){
  waitPage("Finding machines","Looking on your home Wi-Fi.");
  run(()->{if(demo())return "none".equals(scenario())?java.util.Collections.<String>emptyList():java.util.Collections.singletonList("192.168.1.79");network=new PhoneSetupNetwork(this);return network.discover();},hits->{
   if(hits.isEmpty()){screen(1,"No machines found","Make sure the Meraki is on and on the same Wi-Fi.");button(column,"Enter address",this::manual,true);button(column,"Search again",this::findPage,false);return;}
   screen(1,"Choose a machine",pairOnly()?"Select the Meraki whose installed service you want to pair.":"These local addresses answered. Select your Meraki to read its version information.");
   LinearLayout box=panel();for(String ip:hits)button(box,ip,()->checkHost(ip),false);
   button(column,"Enter address",this::manual,false);button(column,"Back",this::findPage,false);
  });
 }
 private void manual(){
  screen(1,"Enter machine address","Use the private IPv4 address shown in the Meraki Wi-Fi settings.");
  LinearLayout box=panel();EditText field=new EditText(this);field.setSingleLine();field.setHint("192.168.1.79");field.setInputType(android.text.InputType.TYPE_CLASS_PHONE);box.addView(field);
  button(box,"Check machine",()->checkHost(field.getText().toString().trim()),true);button(column,"Back",this::findPage,false);
 }
 private void checkHost(String input){
  waitPage("Checking machine","Reading the selected machine's display and startup identity. No files are changed.");
  run(()->{if(pairOnly()){
    String a=PhoneSetupEngine.address(input);network=new PhoneSetupNetwork(this);
    if(!network.sameNetwork(a))throw new IOException("Use an address on the same Wi-Fi subnet.");
    host=a;return new PhoneSetupEngine.Check("","", "");
   }
   if(demo()){if("incompatible".equals(scenario()))throw new IOException("Display build is not supported by this package.");host="192.168.1.79";return new PhoneSetupEngine.Check(PhoneSetupEngine.DISPLAY,PhoneSetupEngine.STOCK,"773",new PhoneSetupEngine.Electrical("V5.1.4",120,122,60));}network=new PhoneSetupNetwork(this);String a=PhoneSetupEngine.address(input);if(!network.sameNetwork(a))throw new IOException("Use an address on the same Wi-Fi subnet.");
   try(LocalSetupShell s=new LocalSetupShell(a,network.wifi);LocalBundle bundle=new LocalBundle(this)){
    PhoneSetupEngine.Check check=PhoneSetupEngine.check(s);
    bundle.start(network.local,a);
    String capture="/tmp/rp-compat-"+UUID.randomUUID().toString().replace("-","");
    try{
     PhoneSetupEngine.Electrical electrical=PhoneSetupEngine.verifyIdle(s,capture,bundle.payload(),check.pid);
     host=a;return check.withElectrical(electrical);
    }finally{try{s.command("rm -f "+capture);}catch(Exception ignored){}}
   }
  },result->{checked=result;if(pairOnly())pairConfirm();else compatibility();});
 }
 private void pairConfirm(){
  screen(2,"Pair with this machine?","Machine  ·  "+host);
  LinearLayout box=panel();box.addView(text("Read the installed pairing from the local machine shell, verify its secure connection, and replace this phone’s saved pairing. This does not install or change machine software.",16,MUTED));
  box.addView(text("The local shell connection is unencrypted. Use a trusted home Wi-Fi network.",16,MUTED));
  button(box,"Verify and pair",this::pairExisting,true);
  button(column,"Back",this::findPage,false);
 }
 private void pairExisting(){
  waitPage("Pairing this phone","Checking the installed Secure Link and saving the verified pairing.");
  run(()->{
   if(!network.sameNetwork(host))throw new IOException("Wi-Fi changed. No pairing was saved.");
   try(LocalSetupShell shell=new LocalSetupShell(host,network.wifi)){
    SecurePairing p=PairingRecovery.read(shell,host);
    try{PairingRecovery.verify(p,network.wifi,3);}catch(Exception e){
     throw new PhoneSetupEngine.SetupFailure("Secure Link pairing",PhoneSetupEngine.safeFailure(e),"Pairing was not changed. Check the installed service and try again.");
    }
    try{PairingRecovery.save(this,p);}catch(Exception e){
     throw new PhoneSetupEngine.SetupFailure("Phone pairing storage","Could not save verified pairing","Pairing could not be saved on this phone.");
    }
    return p;
   }
  },p->{getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);screen(4,"Paired","The secure connection was verified and this phone’s saved pairing was replaced.");
   button(column,"Open Record",()->{setResult(RESULT_OK);finish();},true);});
 }
 private void compatibility(){
  screen(2,"Compatibility","The display matches the package. No software has been installed.");
  LinearLayout box=panel();box.addView(text("Machine  ·  "+host,17,FG));
  box.addView(text("Display  ·  1.1.1-70",17,FG));
  box.addView(text(checked.electrical==null?"Electrical readings unavailable":checked.electrical.summary(),17,FG));
  if(PhoneSetupEngine.supported(checked.electrical)){
   box.addView(text("Controller and mains readings match this package.",16,MUTED));
   if(checked.electrical.factory==220){
    box.addView(text("220 V machines: not yet tested on a real machine. Your machine software and controller match. Continue only if you're comfortable being an early tester.",16,FG));
    android.widget.CheckBox consent=new android.widget.CheckBox(this);
    consent.setText("I understand and want to continue");consent.setTextColor(FG);box.addView(consent);
    button(column,"Continue",this::confirm,true);
    View next=column.getChildAt(column.getChildCount()-1);next.setEnabled(false);
    consent.setOnCheckedChangeListener((v,on)->next.setEnabled(on));
   }else button(column,"Continue",this::confirm,true);
  }else box.addView(text("This package requires controller V5.1.4, a 120 V or 220 V factory setting, 50 or 60 Hz, and mains within 85–135 V or 198–254 V respectively. Check the readings before installing.",16,MUTED));
  button(column,"Back",this::findPage,false);
 }
 private void confirm(){
  screen(3,"Install Companion?","A backup is saved first. Continue?");
  LinearLayout box=panel();box.addView(text("Keep your Meraki idle. Companion will start its services directly when possible. The next normal power-on uses the saved startup.",16,MUTED));
  Button go=new Button(this);go.setText("Save backup and install");go.setAllCaps(false);go.setTextSize(16);go.setTextColor(0xffffffff);go.setBackground(card(GREEN,GREEN));box.addView(go,-1,-2);
  go.setOnClickListener(v->InstallWarning.show(this,this::install));button(column,"Cancel",this::cancel,false);
 }
 private void install(){
  setupProgressPage();
  run(()->{
   if(demo()){
    try(PhoneSetupDemo machine=new PhoneSetupDemo(scenario())){
     PhoneSetupEngine.Services svc=machine.services(msg->runOnUiThread(()->{if(working)setupProgress(msg);}));
     SecurePairing paired=PhoneSetupEngine.install(machine,svc,"192.168.1.79",checked,"0123456789abcdef01234567");
     byte[] sample="SIMULATED BACKUP ONLY".getBytes(StandardCharsets.UTF_8);
     saveStartup(android.util.Base64.encodeToString(sample,android.util.Base64.NO_WRAP),
      LocalBundle.hex(java.security.MessageDigest.getInstance("SHA-256").digest(sample)),"SIMULATED");
     return paired;
    }
   }
   PhoneSetupNetwork net=new PhoneSetupNetwork(this);if(!net.sameNetwork(host))throw new IOException("Wi-Fi changed. No installation started.");
   try(LocalBundle bundle=new LocalBundle(this)){
    bundle.start(net.local,host);
    try(LocalSetupShell shell=new LocalSetupShell(host,net.wifi)){
     PhoneSetupEngine.Services svc=new PhoneSetupEngine.Services(){
      public String installerUrl(){return bundle.installer();}public String payloadUrl(){return bundle.payload();}
      public String installerSha(){return LocalBundle.INSTALLER_SHA;}
      public void progress(String msg){runOnUiThread(()->{if(working)setupProgress(msg);});}
      public void saveBackup(String b,String sha,String display)throws Exception{saveStartup(b,sha,display);}
      public void verifyService(SecurePairing p)throws Exception{
       PairingRecovery.verify(p,net.wifi,15);
      }
      public void savePairing(SecurePairing p)throws Exception{PairingRecovery.save(PhoneSetupActivity.this,p);}

     };
     byte[] nonce=new byte[12];new SecureRandom().nextBytes(nonce);
     return PhoneSetupEngine.install(shell,svc,host,checked,LocalBundle.hex(nonce));
    }
   }
  },p->{
   getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
   if(!demo()){
    progressStatus.setText("Setup complete");
    for(SetupProgress step:SetupProgress.values()){
     TextView row=progressRows[step.ordinal()];
     row.setText("✓  "+step.label);row.setTextColor(GREEN);
     row.setContentDescription(step.label+", complete");
    }
    progressStatus.postDelayed(()->{
     if(!isFinishing()&&!isDestroyed()){setResult(RESULT_OK);finish();}
    },800);
    return;
   }
   screen(4,"Done","Your phone is paired. Open Record to connect and see live readings.");LinearLayout box=panel();box.addView(text("✓  All setup steps complete",17,GREEN));box.addView(text("Companion beta-0.3.0 is running.",17,FG));backupButton(box);button(column,"Open Record",()->{setResult(RESULT_OK);finish();},true);});
 }
 private File backupFile(){return new File(getFilesDir(),"meraki-stock-startup-backup.json");}
 private void saveStartup(String encoded,String sha,String display)throws Exception{
  byte[] data=android.util.Base64.decode(encoded,android.util.Base64.DEFAULT);
  if(data.length<1||data.length>32768||!LocalBundle.hex(java.security.MessageDigest.getInstance("SHA-256").digest(data)).equals(sha))throw new IOException("Backup verification failed. Nothing was installed.");
  JSONObject j=new JSONObject().put("schema",1).put("display",display).put("startup_sha256",sha)
   .put("startup_base64",android.util.Base64.encodeToString(data,android.util.Base64.NO_WRAP)).put("saved_at",System.currentTimeMillis());
  android.util.AtomicFile file=new android.util.AtomicFile(backupFile());FileOutputStream out=file.startWrite();
  try{out.write(j.toString().getBytes(StandardCharsets.UTF_8));file.finishWrite(out);}catch(Exception e){file.failWrite(out);throw e;}
  try(InputStream in=file.openRead()){ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)b.write(buf,0,n);
   JSONObject read=new JSONObject(b.toString("UTF-8"));if(!sha.equals(read.getString("startup_sha256"))||!encoded.replaceAll("\\s","").equals(read.getString("startup_base64")))throw new IOException("Backup could not be verified.");}
 }
 private void backupButton(LinearLayout box){if(!backupFile().isFile())return;button(box,"Save a copy",()->{
  Intent share=new Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM,android.net.Uri.parse("content://"+getPackageName()+".setup-backup/backup")).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
  startActivity(Intent.createChooser(share,"Save a private backup copy"));
 },false);}
 @Override public void onBackPressed(){if(working)return;if(page==3){compatibility();return;}if(page==0||page==4||page==5){finish();return;}findPage();}
 @Override protected void onDestroy(){getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);super.onDestroy();worker.shutdownNow();}
}
