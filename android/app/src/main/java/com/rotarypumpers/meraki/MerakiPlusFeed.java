package com.rotarypumpers.meraki;

import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;

/** Foreground-only subscriber. No publish, will, controller or recording interfaces. */
final class MerakiPlusFeed {
 static final String[] TOPICS={"merakiplus/+/availability","merakiplus/+/info","merakiplus/+/state","merakiplus/+/live","merakiplus/+/event","merakiplus/+/shot","merakiplus/+/shot/full","merakiplus/+/recipe","merakiplus/+/maintenance"};
 interface Sink {void shot(JSONObject shot)throws Exception;void live(String text);void error();}
 static MqttClient connect(MerakiPlusFeedSettings.Config config,Sink sink)throws Exception{
  MqttClient client=new MqttClient(config.uri(),"companion-feed-"+UUID.randomUUID().toString().substring(0,16),new MemoryPersistence());
  MqttConnectOptions opts=new MqttConnectOptions();opts.setMqttVersion(MqttConnectOptions.MQTT_VERSION_3_1_1);opts.setCleanSession(true);opts.setConnectionTimeout(8);opts.setKeepAliveInterval(20);
  if(!config.user.isEmpty())opts.setUserName(config.user);if(!config.password.isEmpty())opts.setPassword(config.password.toCharArray());if(config.tls)opts.setHttpsHostnameVerificationEnabled(true);
  client.setCallback(new MqttCallback(){
   public void connectionLost(Throwable cause){sink.live("");}
   public void deliveryComplete(IMqttDeliveryToken token){}
   public void messageArrived(String topic,MqttMessage message){try{receive(topic,message.getPayload(),sink);}catch(Exception invalid){sink.error();}}
  });
  try{client.connect(opts);client.subscribe(TOPICS,new int[]{1,1,0,0,1,1,1,1,1});return client;}catch(Exception e){close(client);throw e;}
 }
 static void receive(String topic,byte[] bytes,Sink sink)throws Exception{
  if(bytes.length==0||bytes.length>8*1024*1024)return;
  String[] parts=topic.split("/");if(parts.length<3||!parts[0].equals("merakiplus"))return;
  String text=new String(bytes,StandardCharsets.UTF_8);
  if(parts.length==3&&parts[2].equals("availability")){if("offline".equals(text))sink.live("");return;}
  if(parts.length==3&&parts[2].equals("shot")||parts.length==4&&parts[2].equals("shot")&&parts[3].equals("full")){
   JSONObject r=new JSONObject(text);if(MerakiPlusImport.wire(r)){sink.shot(r);sink.live("");}else throw new JSONException("Invalid Meraki+ shot");
  }else if(parts.length==3&&parts[2].equals("live")){
   JSONObject r=new JSONObject(text);if(!"merakiplus.live/1".equals(r.optString("schema")))return;
   if(!Arrays.asList("brew","brew_steam").contains(r.optString("activity"))||"done".equals(r.optString("phase"))){sink.live("");return;}
   StringBuilder value=new StringBuilder("Meraki+ · live (read-only)");
   String[] keys={"t_s","brew_weight_g","cup_flow_gs","group_c"},units={" s"," g"," g/s"," °C"};
   for(int i=0;i<keys.length;i++){double n=r.optDouble(keys[i],Double.NaN);if(Double.isFinite(n))value.append(" · ").append(String.format(Locale.US,"%.1f%s",n,units[i]));}
   sink.live(value.toString());
  }else if(parts.length==3&&parts[2].equals("state")){
   JSONObject r=new JSONObject(text);if("merakiplus.state/1".equals(r.optString("schema"))&&!r.optBoolean("brewing"))sink.live("");
  }
 }
 static void close(MqttClient c){if(c==null)return;try{if(c.isConnected())c.disconnect(1000);}catch(Exception ignored){}try{c.close(true);}catch(Exception ignored){}}
 private final MainActivity a;private final MerakiPlusFeedSettings settings;private final ScheduledExecutorService executor=Executors.newSingleThreadScheduledExecutor();
 private MqttClient client;private volatile int generation;private volatile boolean active;private volatile String live="";private volatile long liveAt;
 MerakiPlusFeed(MainActivity a){this.a=a;settings=new MerakiPlusFeedSettings(a);executor.scheduleWithFixedDelay(this::tick,0,3,TimeUnit.SECONDS);}
 void start(){active=true;}
 void stop(){active=false;generation++;live="";executor.execute(()->{close(client);client=null;});}
 void restart(){generation++;live="";executor.execute(()->{close(client);client=null;});}
 void destroy(){stop();executor.shutdown();}
 String live(){return active&&settings.enabled()&&android.os.SystemClock.elapsedRealtime()-liveAt<4000?live:"";}
 private void tick(){
  if(!active||!settings.enabled())return;if(client!=null&&client.isConnected())return;close(client);client=null;
  int g=generation;
  try{MerakiPlusFeedSettings.Config config=settings.load();if(config==null)return;
   client=connect(config,new Sink(){
    public void shot(JSONObject shot){if(!active||g!=generation)return;executor.execute(()->{if(!active||g!=generation)return;try{MerakiPlusImport.save(a,new JSONArray().put(shot));a.runOnUiThread(()->{if(a.currentPage==1&&!a.isFinishing()&&a.foreground)a.show(true);});}catch(Exception e){error();}});}
    public void live(String value){if(g==generation){live=value;liveAt=android.os.SystemClock.elapsedRealtime();}}
    public void error(){if(g==generation)a.toast("Meraki+ shot rejected: invalid record or curve data");}
   });if(!active||g!=generation){close(client);client=null;}
  }catch(Exception ignored){live="";}
 }
}
