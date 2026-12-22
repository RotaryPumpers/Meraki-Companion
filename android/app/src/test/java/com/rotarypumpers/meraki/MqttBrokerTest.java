package com.rotarypumpers.meraki;

import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.junit.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.Assert.*;

/** Opt-in integration test against a real, authenticated Mosquitto process. */
public class MqttBrokerTest {
    @Test public void tlsVerifiesBrokerHostname()throws Exception{
        String port=System.getenv("MQTT_TEST_TLS_PORT"),trust=System.getenv("MQTT_TEST_TRUSTSTORE");
        String user=System.getenv("MQTT_TEST_USER"),pass=System.getenv("MQTT_TEST_PASSWORD"),trustPass=System.getenv("MQTT_TEST_TRUSTSTORE_PASSWORD");
        Assume.assumeNotNull(port,trust,user,pass,trustPass);
        String loopback=java.net.InetAddress.getByAddress(new byte[]{127,0,0,1}).getHostAddress();
        System.setProperty("javax.net.ssl.trustStore",trust);
        System.setProperty("javax.net.ssl.trustStorePassword",trustPass);
        MqttPublisher.test(new MqttSettings.Config("localhost",Integer.parseInt(port),user,pass,true));
        try{MqttPublisher.test(new MqttSettings.Config(loopback,Integer.parseInt(port),user,pass,true));fail("wrong hostname accepted");}
        catch(MqttException expected){}
    }
    @Test public void authenticatedDiscoveryAndReadOnlyState()throws Exception{
        String port=System.getenv("MQTT_TEST_PORT");
        String user=System.getenv("MQTT_TEST_USER"),pass=System.getenv("MQTT_TEST_PASSWORD");
        Assume.assumeNotNull(port,user,pass);
        String loopback=java.net.InetAddress.getByAddress(new byte[]{127,0,0,1}).getHostAddress();
        MqttSettings.Config cfg=new MqttSettings.Config(loopback,Integer.parseInt(port),user,pass,false);
        MqttPublisher.test(cfg);
        try{MqttPublisher.test(new MqttSettings.Config(loopback,Integer.parseInt(port),user,UUID.randomUUID().toString(),false));fail("wrong password accepted");}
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
        Map<String,String> configs=MqttProjection.discovery(id);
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
            if("1".equals(System.getenv("MQTT_TEST_KEEP"))){
                writer.publish(base+"/availability","online".getBytes(StandardCharsets.UTF_8),1,true);
                writer.publish(base+"/live_availability","online".getBytes(StandardCharsets.UTF_8),1,true);
            }
        }finally{
            if(writer.isConnected())writer.disconnect();writer.close();
            if(reader.isConnected())reader.disconnect();reader.close();
        }
    }
}
