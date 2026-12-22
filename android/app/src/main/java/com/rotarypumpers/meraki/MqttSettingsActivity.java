package com.rotarypumpers.meraki;

import android.Manifest;
import android.app.*;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;

/** Explicit opt-in for an existing broker. No machine connection is opened here. */
public final class MqttSettingsActivity extends Activity {
    private LinearLayout column;
    private EditText host,port,user,password;
    private CheckBox tls;
    private TextView status;
    private Button test,enable,stop;
    private MqttSettings settings;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private boolean busy;
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView label(String s,int size,int color){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);
        v.setTypeface(getResources().getFont(R.font.space_grotesk));return v;
    }
    private GradientDrawable shape(int color,int stroke,int radius){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));g.setStroke(dp(1),stroke);return g;
    }
    private void gap(LinearLayout l,int n){l.addView(new View(this),-1,dp(n));}
    private LinearLayout card(){
        LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setPadding(dp(16),dp(14),dp(16),dp(14));
        c.setBackground(shape(CompanionPalette.CARD,CompanionPalette.CARD_BORDER,14));column.addView(c);gap(column,10);return c;
    }
    private EditText field(LinearLayout c,String title,String hint,int type){
        c.addView(label(title,14,CompanionPalette.MUTED));EditText e=new EditText(this);e.setSingleLine(true);e.setInputType(type);
        e.setTextColor(CompanionPalette.TEXT);e.setHint(hint);e.setPadding(dp(10),dp(8),dp(10),dp(8));
        e.setBackground(shape(CompanionPalette.BACKGROUND,CompanionPalette.SAGE,8));c.addView(e,-1,dp(48));gap(c,8);return e;
    }
    private Button button(LinearLayout c,String title,boolean primary,Runnable action){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextColor(primary?0xffffffff:CompanionPalette.DARK_GREEN);
        b.setBackground(shape(primary?CompanionPalette.DARK_GREEN:CompanionPalette.PALE,CompanionPalette.SAGE,24));
        b.setOnClickListener(v->action.run());c.addView(b,-1,-2);gap(c,6);return b;
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);settings=new MqttSettings(this);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(CompanionPalette.BACKGROUND);setContentView(scroll);
        column=new LinearLayout(this);column.setOrientation(LinearLayout.VERTICAL);column.setPadding(dp(16),dp(16),dp(16),dp(16));scroll.addView(column);
        TextView back=label("‹  Settings",16,CompanionPalette.ACCENT);back.setOnClickListener(v->finish());column.addView(back);gap(column,8);
        TextView title=label("Home Assistant / MQTT",24,CompanionPalette.TEXT);title.setTypeface(title.getTypeface(),Typeface.BOLD);column.addView(title);gap(column,12);
        LinearLayout intro=card();intro.addView(label("Share live data on your home network?",18,CompanionPalette.TEXT));
        gap(intro,6);intro.addView(label("Off by default. Send live readings and saved-shot summaries to your own MQTT broker. Home Assistant can discover read-only sensors. No machine commands are received.",14,CompanionPalette.MUTED));
        LinearLayout form=card();form.addView(label("Existing MQTT broker",18,CompanionPalette.TEXT));gap(form,8);
        host=field(form,"Broker host","e.g. homeassistant.local",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        port=field(form,"Port","1883",InputType.TYPE_CLASS_NUMBER);port.setText("1883");
        user=field(form,"Username (optional)","Username",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        password=field(form,"Password (optional)","Password",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        tls=new CheckBox(this);tls.setText("Use TLS (verified certificate)");tls.setTextColor(CompanionPalette.TEXT);
        tls.setOnCheckedChangeListener((v,checked)->{String p=port.getText().toString();if(p.equals("1883")||p.equals("8883"))port.setText(checked?"8883":"1883");});
        form.addView(tls);form.addView(label("Without TLS, broker traffic and login details travel unencrypted. Use only on a trusted network.",13,CompanionPalette.WARNING));
        try{MqttSettings.Config c=settings.load();if(c!=null){host.setText(c.host);tls.setChecked(c.tls);port.setText(""+c.port);user.setText(c.user);password.setText(c.password);}}catch(Exception ignored){statusError("Saved broker settings could not be read. Enter them again.");}
        LinearLayout controls=card();status=label(settings.enabled()?"Sharing is enabled.":"Sharing is off.",15,CompanionPalette.MUTED);controls.addView(status);gap(controls,8);
        test=button(controls,"Test connection",false,this::testConnection);
        enable=button(controls,"Enable sharing",true,this::enableSharing);
        stop=button(controls,"Stop sharing",false,()->{MqttPublisher.stop(this);status.setText("Sharing is off.");refresh();});
        refresh();
    }
    private void statusError(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void refresh(){if(test!=null){test.setEnabled(!busy);enable.setEnabled(!busy&&!settings.enabled());stop.setEnabled(settings.enabled());}}
    private MqttSettings.Config config(){
        try{return new MqttSettings.Config(host.getText().toString().trim(),Integer.parseInt(port.getText().toString()),user.getText().toString().trim(),password.getText().toString(),tls.isChecked());}
        catch(Exception e){status.setText("Enter a broker host, valid port and username if using a password.");return null;}
    }
    private void testConnection(){
        MqttSettings.Config c=config();if(c==null)return;
        busy=true;refresh();status.setText("Testing broker connection…");
        worker.execute(()->{boolean ok;try{MqttPublisher.test(c);ok=true;}catch(Exception e){ok=false;}
            final boolean success=ok;runOnUiThread(()->{if(isDestroyed())return;busy=false;refresh();status.setText(success?"Connection successful.":"Connection failed. Check broker address, port, login and TLS settings.");});});
    }
    private void enableSharing(){
        MqttSettings.Config c=config();if(c==null)return;
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},81);return;
        }
        try{settings.save(c);settings.enabled(true);MqttPublisher.start(this);status.setText("Sharing is on. See the notification to stop.");}
        catch(Exception e){settings.enabled(false);status.setText("Could not start sharing. Check your notification settings and try again.");}
        refresh();
    }
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] r){
        super.onRequestPermissionsResult(code,p,r);
        if(code==81){if(r.length>0&&r[0]==PackageManager.PERMISSION_GRANTED)enableSharing();else status.setText("Allow notifications to enable sharing and its Stop control.");}
    }
    @Override protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
}
