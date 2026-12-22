package com.rotarypumpers.meraki;

import android.app.*;
import android.content.*;
import android.os.IBinder;
import com.rotarypumpers.meraki.core.Sample;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.json.JSONObject;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Outbound-only MQTT. Network work never runs on the recorder thread. */
public final class MqttPublisher extends Service {
    private static final String CHANNEL="mqtt_sharing", STOP="com.rotarypumpers.meraki.STOP_MQTT";
    private static final AtomicReference<String> live=new AtomicReference<>();
    private static volatile boolean accepting;
    private static volatile long lastSampleAt;
    private boolean liveOnline;
    private ScheduledExecutorService worker;
    private MqttClient client;
    private MqttSettings settings;
    private long nextConnect;
    private int failures;
    private String lastLive;
    private volatile boolean stopping;

    static void sample(Sample s,String state,double elapsed){
        if(accepting){live.set(MqttProjection.live(s,state,elapsed).toString());lastSampleAt=android.os.SystemClock.elapsedRealtime();}
    }
    static void disconnected(){live.set(null);}
    static boolean sharing(){return accepting;}
    static void saved(Context c,JSONObject s){
        if(accepting)new MqttOutbox(c).enqueue(c,s);
    }
    static void start(Context c){
        Intent i=new Intent(c,MqttPublisher.class);
        c.startForegroundService(i);
    }
    static void stop(Context c){
        new MqttSettings(c).enabled(false);new MqttOutbox(c).clear();
        c.stopService(new Intent(c,MqttPublisher.class));
    }
    @Override public void onCreate(){
        super.onCreate();settings=new MqttSettings(this);
        worker=Executors.newSingleThreadScheduledExecutor();
    }
    @Override public int onStartCommand(Intent intent,int flags,int id){
        if(intent!=null&&STOP.equals(intent.getAction())){
            settings.enabled(false);new MqttOutbox(this).clear();stopSelf();return START_NOT_STICKY;
        }
        if(!settings.enabled()){stopSelf();return START_NOT_STICKY;}
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Home Assistant sharing",NotificationManager.IMPORTANCE_LOW));
        Intent stop=new Intent(this,MqttPublisher.class).setAction(STOP);
        PendingIntent stopAction=PendingIntent.getService(this,0,stop,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Companion sharing is on").setContentText("Readings are shared with your MQTT broker.")
            .setOngoing(true).setContentIntent(open).addAction(new Notification.Action.Builder(null,"Stop",stopAction).build()).build();
        startForeground(4817,n);
        if(!accepting){accepting=true;worker.scheduleWithFixedDelay(this::tick,0,1,TimeUnit.SECONDS);}
        return START_NOT_STICKY;
    }
    private static MqttConnectOptions options(MqttSettings.Config c){
        MqttConnectOptions o=new MqttConnectOptions();o.setMqttVersion(MqttConnectOptions.MQTT_VERSION_3_1_1);
        o.setConnectionTimeout(8);o.setKeepAliveInterval(20);o.setCleanSession(true);
        if(!c.user.isEmpty())o.setUserName(c.user);
        if(!c.password.isEmpty())o.setPassword(c.password.toCharArray());
        if(c.tls)o.setHttpsHostnameVerificationEnabled(true);
        return o;
    }
    static void test(MqttSettings.Config c)throws Exception{
        MqttClient test=new MqttClient(c.uri(),"rp-test-"+java.util.UUID.randomUUID().toString().replace("-","").substring(0,16),new MemoryPersistence());
        try{test.connect(options(c));}finally{close(test);}
    }
    private static void close(MqttClient c){
        if(c==null)return;
        try{if(c.isConnected())c.disconnect(1000);}catch(Exception ignored){}
        try{c.close(true);}catch(Exception ignored){}
    }
    static void send(MqttClient c,String topic,String payload,boolean retain)throws Exception{
        c.publish(topic,payload.getBytes(java.nio.charset.StandardCharsets.UTF_8),1,retain);
    }
    private void send(String topic,String payload,boolean retain)throws Exception{send(client,topic,payload,retain);}
    static void announce(MqttClient c,String id)throws Exception{
        for(java.util.Map.Entry<String,String> e:MqttProjection.discovery(id).entrySet())
            send(c,e.getKey(),e.getValue(),true);
    }
    private void tick(){
        if(stopping||!settings.enabled())return;
        try{
            String id=settings.id(),base=MqttProjection.base(id);
            if(client==null||!client.isConnected()){
                if(System.currentTimeMillis()<nextConnect)return;
                close(client);client=null;
                MqttSettings.Config c=settings.load();if(c==null)return;
                client=new MqttClient(c.uri(),"rp-"+id.substring(0,20),new MemoryPersistence());
                MqttConnectOptions o=options(c);o.setWill(base+"/availability","offline".getBytes(java.nio.charset.StandardCharsets.UTF_8),1,true);
                client.connect(o);
                if(stopping||!settings.enabled()){close(client);client=null;return;}
                announce(client,id);
                if(stopping||!settings.enabled()){close(client);client=null;return;}
                send(base+"/availability","online",true);
                send(base+"/live_availability","offline",true);liveOnline=false;
                lastLive=null;failures=0;
            }
            String l=live.get();
            boolean fresh=l!=null&&android.os.SystemClock.elapsedRealtime()-lastSampleAt<5000;
            if(fresh!=liveOnline){send(base+"/live_availability",fresh?"online":"offline",true);liveOnline=fresh;}
            if(fresh&&l!=null&&!l.equals(lastLive)){send(base+"/live",l,false);lastLive=l;}
            MqttOutbox outbox=new MqttOutbox(this);
            for(int i=0;i<10&&!stopping&&settings.enabled();i++){
                org.json.JSONObject summary=outbox.peek();if(summary==null)break;
                org.json.JSONObject value=summary.optJSONObject("summary");if(value==null)break;
                send(base+"/shot",value.toString(),true);outbox.acknowledge(summary.optString("id"));
            }
        }catch(Exception ignored){
            close(client);client=null;nextConnect=System.currentTimeMillis()+Math.min(30000,1000L<<Math.min(5,failures++));
        }
    }
    @Override public void onDestroy(){
        stopping=true;accepting=false;live.set(null);
        if(worker!=null){
            try{worker.execute(()->{
                if(client!=null&&client.isConnected())try{send(MqttProjection.base(settings.id())+"/live_availability","offline",true);send(MqttProjection.base(settings.id())+"/availability","offline",true);}catch(Exception ignored){}
                close(client);client=null;
            });}catch(RejectedExecutionException ignored){}
            worker.shutdown();
        }
        stopForeground(STOP_FOREGROUND_REMOVE);MainActivity.sharingStopped();super.onDestroy();
    }
    @Override public IBinder onBind(Intent i){return null;}
}
