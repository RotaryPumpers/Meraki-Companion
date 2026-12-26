package com.rotarypumpers.meraki;

import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.junit.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.Assert.*;

/** Integration test against a disposable embedded MQTT broker. */
public class MqttBrokerTest {
    @Test public void tlsVerifiesBrokerHostname()throws Exception{
        try(EmbeddedMqttBroker.Tls tls=new EmbeddedMqttBroker.Tls();EmbeddedMqttBroker broker=new EmbeddedMqttBroker(tls.context.getServerSocketFactory())){
            MqttPublisher.test(broker.publisher(true));
            MerakiPlusFeed.Sink sink=new MerakiPlusFeed.Sink(){
                public void shot(org.json.JSONObject record){}
                public void live(String text){}
                public void error(){throw new AssertionError("Unexpected feed error");}
            };
            MqttClient subscriber=MerakiPlusFeed.connect(new MerakiPlusFeedSettings.Config("localhost",broker.port(),EmbeddedMqttBroker.USER,EmbeddedMqttBroker.PASSWORD,true),sink);
            MerakiPlusFeed.close(subscriber);
            try{MerakiPlusFeed.close(MerakiPlusFeed.connect(new MerakiPlusFeedSettings.Config(broker.host(),broker.port(),EmbeddedMqttBroker.USER,EmbeddedMqttBroker.PASSWORD,true),sink));fail("feed accepted wrong hostname");}
            catch(MqttException expected){}
            try{MqttPublisher.test(new MqttSettings.Config(broker.host(),broker.port(),EmbeddedMqttBroker.USER,EmbeddedMqttBroker.PASSWORD,true));fail("wrong hostname accepted");}
            catch(MqttException expected){}
        }
    }
    @Test public void authenticatedDiscoveryAndReadOnlyState()throws Exception{
      try(EmbeddedMqttBroker broker=new EmbeddedMqttBroker()){
        MqttSettings.Config cfg=broker.publisher(false);
        String user=cfg.user,pass=cfg.password;
        MqttPublisher.test(cfg);
        try{MqttPublisher.test(new MqttSettings.Config(cfg.host,cfg.port,user,UUID.randomUUID().toString(),false));fail("wrong password accepted");}
        catch(MqttException expected){}
        String id="a61a61a61a61a61a61a61a61a61a61a6",base=MqttProjection.base(id);
        MqttClient reader=new MqttClient(cfg.uri(),"reader-"+UUID.randomUUID(),new MemoryPersistence());
        MqttClient writer=new MqttClient(cfg.uri(),"writer-"+UUID.randomUUID(),new MemoryPersistence());
        MqttConnectOptions opts=new MqttConnectOptions();opts.setUserName(user);opts.setPassword(pass.toCharArray());
        ConcurrentHashMap<String,String> received=new ConcurrentHashMap<>();
        CountDownLatch latch=new CountDownLatch(12);
        reader.setCallback(new MqttCallback(){
            public void connectionLost(Throwable t){}
            public void deliveryComplete(IMqttDeliveryToken t){}
            public void messageArrived(String topic,MqttMessage m){if(received.put(topic,new String(m.getPayload(),StandardCharsets.UTF_8))==null)latch.countDown();}
        });
        try{
            reader.connect(opts);reader.subscribe(new String[]{"homeassistant/sensor/companion_"+id+"/+/config",base+"/live",base+"/shot"});
            writer.connect(opts);
            MqttPublisher.announce(writer,id);
            MqttPublisher.send(writer,base+"/live","{\"state\":\"ready\",\"weight_g\":0}",false);
            org.json.JSONObject fixture=new org.json.JSONObject("{\"settled_yield_g\":36.4,\"duration_estimate_s\":24,\"grind_workflow\":{\"settled_dose_g\":18}}");
            MqttPublisher.send(writer,base+"/shot",MqttProjection.shot(fixture).toString(),true);
            assertTrue("discovery and states received",latch.await(10,TimeUnit.SECONDS));
            assertEquals(12,received.size());
            for(String p:received.values())assertFalse(p.contains("command_topic"));
        }finally{
            if(writer.isConnected())writer.disconnect();writer.close();
            if(reader.isConnected())reader.disconnect();reader.close();
        }
      }
    }
}
