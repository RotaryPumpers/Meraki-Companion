package com.rotarypumpers.meraki;

import javax.net.ssl.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Minimal MQTT 3.1.1 protocol broker for tests only. Ephemeral loopback socket, no external traffic. */
final class EmbeddedMqttBroker implements AutoCloseable {
 static final String USER="fixture-user", PASSWORD="fixture-password";
 final ServerSocket server;final ExecutorService threads=Executors.newCachedThreadPool();
 final List<Peer> peers=new CopyOnWriteArrayList<>();final Map<String,byte[]> retained=new ConcurrentHashMap<>();
 final AtomicInteger feedPublishes=new AtomicInteger(),subscriptions=new AtomicInteger();
 volatile boolean closed;
 EmbeddedMqttBroker()throws IOException{this(ServerSocketFactoryHolder.plain());}
 EmbeddedMqttBroker(javax.net.ServerSocketFactory factory)throws IOException{
  server=factory.createServerSocket();server.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(),0));
  threads.execute(()->{while(!closed)try{Socket socket=server.accept();Peer p=new Peer(socket);peers.add(p);threads.execute(p);}catch(IOException e){if(!closed)throw new UncheckedIOException(e);}});
 }
 private static final class ServerSocketFactoryHolder {static javax.net.ServerSocketFactory plain(){return javax.net.ServerSocketFactory.getDefault();}}
 int port(){return server.getLocalPort();}
 String host(){return server.getInetAddress().getHostAddress();}
 MqttSettings.Config publisher(boolean tls){return new MqttSettings.Config(tls?"localhost":host(),port(),USER,PASSWORD,tls);}
 MerakiPlusFeedSettings.Config feed(){return new MerakiPlusFeedSettings.Config(host(),port(),USER,PASSWORD,false);}
 static boolean matches(String filter,String topic){
  String[] a=filter.split("/",-1),b=topic.split("/",-1);
  for(int i=0;i<a.length;i++){if(a[i].equals("#"))return true;if(i>=b.length||!a[i].equals("+")&&!a[i].equals(b[i]))return false;}return a.length==b.length;
 }
 final class Peer implements Runnable {
  final Socket socket;final Set<String> filters=ConcurrentHashMap.newKeySet();DataInputStream in;DataOutputStream out;String id="";
  Peer(Socket s){socket=s;}
  synchronized void packet(int type,byte[] payload)throws IOException{
   out.writeByte(type);int n=payload.length;do{int digit=n%128;n/=128;out.writeByte(digit|(n>0?128:0));}while(n>0);out.write(payload);out.flush();
  }
  void publish(String topic,byte[] payload,boolean retain)throws IOException{
   ByteArrayOutputStream b=new ByteArrayOutputStream();DataOutputStream d=new DataOutputStream(b);d.writeUTF(topic);d.write(payload);packet(retain?0x31:0x30,b.toByteArray());
  }
  public void run(){
   try{in=new DataInputStream(socket.getInputStream());out=new DataOutputStream(socket.getOutputStream());
    while(!closed){
     int hdr=in.readUnsignedByte(),n=0,mult=1,digit;do{digit=in.readUnsignedByte();n+=(digit&127)*mult;mult*=128;if(mult>268435456)throw new IOException("packet length");}while((digit&128)!=0);
     if(n>8*1024*1024)throw new IOException("oversized packet");byte[] body=new byte[n];in.readFully(body);DataInputStream d=new DataInputStream(new ByteArrayInputStream(body));
     switch(hdr>>4){
      case 1:{
       d.readUTF();d.readUnsignedByte();int flags=d.readUnsignedByte();d.readUnsignedShort();id=d.readUTF();
       if((flags&4)!=0){d.readUTF();int len=d.readUnsignedShort();d.skipBytes(len);}
       String user=(flags&128)!=0?d.readUTF():"",pass=(flags&64)!=0?d.readUTF():"";
       boolean ok=USER.equals(user)&&PASSWORD.equals(pass);packet(0x20,new byte[]{0,(byte)(ok?0:4)});if(!ok)return;break;}
      case 8:{
       int mid=d.readUnsignedShort();ByteArrayOutputStream ack=new ByteArrayOutputStream();DataOutputStream a=new DataOutputStream(ack);a.writeShort(mid);
       List<String> newFilters=new ArrayList<>();while(d.available()>0){String filter=d.readUTF();d.readUnsignedByte();filters.add(filter);newFilters.add(filter);subscriptions.incrementAndGet();a.writeByte(0);}
       packet(0x90,ack.toByteArray());for(Map.Entry<String,byte[]> entry:retained.entrySet())for(String filter:newFilters)if(matches(filter,entry.getKey())){publish(entry.getKey(),entry.getValue(),true);break;}break;}
      case 3:{
       String topic=d.readUTF();int qos=(hdr>>1)&3,mid=qos>0?d.readUnsignedShort():0;byte[] payload=new byte[d.available()];d.readFully(payload);
       if(id.startsWith("companion-feed-"))feedPublishes.incrementAndGet();
       if((hdr&1)!=0){if(payload.length==0)retained.remove(topic);else retained.put(topic,payload);}
       for(Peer peer:peers)for(String filter:peer.filters)if(matches(filter,topic)){try{peer.publish(topic,payload,false);}catch(IOException ignored){}break;}
       if(qos==1)packet(0x40,new byte[]{(byte)(mid>>8),(byte)mid});break;}
      case 12:packet(0xd0,new byte[0]);break;
      case 14:return;
      default:throw new IOException("Unsupported test packet");
     }
    }
   }catch(IOException ignored){}finally{peers.remove(this);try{socket.close();}catch(IOException ignored){}}
  }
 }
 @Override public void close()throws Exception{closed=true;server.close();for(Peer p:peers)p.socket.close();threads.shutdownNow();threads.awaitTermination(5,TimeUnit.SECONDS);}
 /** Generate a fresh, disposable self-signed localhost certificate, never commit a key. */
 static final class Tls implements AutoCloseable {
  final Path directory,store; final String password=UUID.randomUUID().toString();final SSLContext context;
  final String oldTrust=System.getProperty("javax.net.ssl.trustStore"),oldPass=System.getProperty("javax.net.ssl.trustStorePassword");
  Tls()throws Exception{
   directory=Files.createTempDirectory("companion-mqtt-tls-");store=directory.resolve("test.p12");
   Path keytool=Paths.get(System.getProperty("java.home"),"bin","keytool");
   Process p=new ProcessBuilder(keytool.toString(),"-genkeypair","-alias","fixture","-keyalg","RSA","-keysize","2048","-validity","1","-dname","CN=localhost","-ext","SAN=dns:localhost","-storetype","PKCS12","-keystore",store.toString(),"-storepass",password,"-keypass",password).redirectErrorStream(true).start();
   if(!p.waitFor(30,TimeUnit.SECONDS)){p.destroyForcibly();throw new IOException("Test certificate generation timed out");}if(p.exitValue()!=0)throw new IOException("Test certificate generation failed");
   KeyStore ks=KeyStore.getInstance("PKCS12");try(InputStream in=Files.newInputStream(store)){ks.load(in,password.toCharArray());}
   KeyManagerFactory keys=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());keys.init(ks,password.toCharArray());
   context=SSLContext.getInstance("TLS");context.init(keys.getKeyManagers(),null,null);
   System.setProperty("javax.net.ssl.trustStore",store.toString());System.setProperty("javax.net.ssl.trustStorePassword",password);
  }
  public void close()throws Exception{restore("javax.net.ssl.trustStore",oldTrust);restore("javax.net.ssl.trustStorePassword",oldPass);Files.deleteIfExists(store);Files.deleteIfExists(directory);}
  static void restore(String k,String v){if(v==null)System.clearProperty(k);else System.setProperty(k,v);}
 }
}
