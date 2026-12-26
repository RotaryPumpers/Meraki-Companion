package com.rotarypumpers.meraki;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import com.rotarypumpers.meraki.core.GhostShot;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import java.util.concurrent.*;
import static com.rotarypumpers.meraki.MerakiPlusImportTest.fixture;

public class MerakiPlusFeedBrokerTest {
 @Test public void embeddedFeedSavesFinishedShotAndNeverPublishes()throws Exception{
  try(EmbeddedMqttBroker broker=new EmbeddedMqttBroker()){
   java.nio.file.Path temp=java.nio.file.Files.createTempDirectory("merakiplus-feed-test");JsonStore storage=new JsonStore(temp.toFile());
   final JSONArray[] journal={new JSONArray()};CountDownLatch shots=new CountDownLatch(2),live=new CountDownLatch(1);
   MerakiPlusFeed.Sink sink=new MerakiPlusFeed.Sink(){
    public synchronized void shot(JSONObject raw)throws Exception{journal[0]=new MerakiPlusImport.Merge(storage.load(),new JSONArray().put(MerakiPlusImport.convert(raw))).shots;storage.save(journal[0]);shots.countDown();}
    public void live(String text){if(text.contains("14.2 g"))live.countDown();}
    public void error(){throw new AssertionError("Unexpected feed error");}
   };
   try{MerakiPlusFeed.close(MerakiPlusFeed.connect(new MerakiPlusFeedSettings.Config(broker.host(),broker.port(),EmbeddedMqttBroker.USER,"wrong-fixture-password",false),sink));fail("feed accepted wrong password");}catch(MqttException expected){}
   MqttClient reader=MerakiPlusFeed.connect(broker.feed(),sink),writer=new MqttClient(broker.publisher(false).uri(),"fixture-writer",new MemoryPersistence());
   try{
    MqttConnectOptions o=new MqttConnectOptions();o.setUserName(EmbeddedMqttBroker.USER);o.setPassword(EmbeddedMqttBroker.PASSWORD.toCharArray());writer.connect(o);
    String base="merakiplus/fixture";JSONObject full=fixture("normal"),summary=new JSONObject(full.toString());summary.remove("curve");
    MqttPublisher.send(writer,base+"/live","{\"schema\":\"merakiplus.live/1\",\"activity\":\"brew\",\"phase\":\"extraction\",\"brew_weight_g\":14.2}",false);
    MqttPublisher.send(writer,base+"/shot",summary.toString(),true);MqttPublisher.send(writer,base+"/shot/full",full.toString(),true);
    assertTrue(live.await(5,TimeUnit.SECONDS));assertTrue(shots.await(5,TimeUnit.SECONDS));assertEquals(1,storage.load().length());assertEquals(1,journal[0].length());assertTrue(GhostShot.drawable(journal[0].getJSONObject(0)));assertEquals(0,broker.feedPublishes.get());assertEquals(9,broker.subscriptions.get());
   }finally{MerakiPlusFeed.close(reader);MerakiPlusFeed.close(writer);java.nio.file.Files.deleteIfExists(temp.resolve("journal-v2.json.gz"));java.nio.file.Files.deleteIfExists(temp);}
  }
 }
}
