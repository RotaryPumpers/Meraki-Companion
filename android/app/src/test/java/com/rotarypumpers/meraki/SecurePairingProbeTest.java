package com.rotarypumpers.meraki;

import com.rotarypumpers.meraki.core.*;
import org.junit.Test;
import javax.net.SocketFactory;
import javax.net.ssl.*;
import java.io.*;
import java.net.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import static org.junit.Assert.*;

/** Local TLS fixture. No Android device or machine is contacted. */
public class SecurePairingProbeTest {
 static final String TOKEN="b".repeat(64);
 static class Redirect extends SocketFactory {
  final int port;Redirect(int p){port=p;}
  public Socket createSocket(){return new Socket(){
   @Override public void connect(SocketAddress ignored,int timeout)throws IOException{
    super.connect(new InetSocketAddress("127.0.0.1",port),timeout);
   }
  };}
  public Socket createSocket(String h,int p)throws IOException{throw new IOException();}
  public Socket createSocket(String h,int p,InetAddress a,int l)throws IOException{throw new IOException();}
  public Socket createSocket(InetAddress h,int p)throws IOException{throw new IOException();}
  public Socket createSocket(InetAddress h,int p,InetAddress a,int l)throws IOException{throw new IOException();}
 }
 void exercise(boolean wrongPin,boolean wrongToken)throws Exception{
  KeyStore ks=KeyStore.getInstance("PKCS12");
  java.nio.file.Path dir=java.nio.file.Files.createTempDirectory("companion-tls-test");
  java.nio.file.Path file=dir.resolve("probe.p12");
  try {
   String keytool=System.getProperty("java.home")+File.separator+"bin"+File.separator+"keytool";
   Process process=new ProcessBuilder(keytool,"-genkeypair","-alias","test","-keyalg","RSA","-keysize","2048",
     "-storetype","PKCS12","-keystore",file.toString(),"-storepass","test-password","-keypass","test-password",
     "-dname","CN=Companion test","-validity","2").redirectErrorStream(true).redirectOutput(dir.resolve("keytool.log").toFile()).start();
   if(process.waitFor()!=0)throw new IOException("Could not create temporary test certificate");
   try(InputStream in=java.nio.file.Files.newInputStream(file)){ks.load(in,"test-password".toCharArray());}
  } finally {java.nio.file.Files.deleteIfExists(file);java.nio.file.Files.deleteIfExists(dir.resolve("keytool.log"));java.nio.file.Files.deleteIfExists(dir);}
  KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
  km.init(ks,"test-password".toCharArray());
  SSLContext ctx=SSLContext.getInstance("TLS");ctx.init(km.getKeyManagers(),null,null);
  String pin=LocalBundle.hex(MessageDigest.getInstance("SHA-256").digest(ks.getCertificate("test").getEncoded()));
  ExecutorService pool=Executors.newSingleThreadExecutor();
  try(SSLServerSocket server=(SSLServerSocket)ctx.getServerSocketFactory().createServerSocket(0,1,InetAddress.getByName("127.0.0.1"))){
   Future<String> request=pool.submit(()->{
    try(Socket s=server.accept()){
     String line=new BufferedReader(new InputStreamReader(s.getInputStream(),StandardCharsets.US_ASCII)).readLine();
     if(("RP-STATE/1 "+TOKEN).equals(line)){
      s.getOutputStream().write("{\"ui\":\"stock\",\"status\":\"Locked\"}\n".getBytes(StandardCharsets.UTF_8));
      s.getOutputStream().flush();
     }
     return line;
    }catch(IOException expected){return null;}
   });
   SecurePairing p=new SecurePairing("192.168.1.79",wrongPin?"0".repeat(64):pin,wrongToken?"c".repeat(64):TOKEN);
   boolean passed=false;
   try{SecurePairingProbe.verify(p,new Redirect(server.getLocalPort()));passed=true;}
   catch(Exception e){if(!wrongPin&&!wrongToken)throw e;}
   assertEquals(!wrongPin&&!wrongToken,passed);
   String line=request.get(10,TimeUnit.SECONDS);
   if(!wrongPin)assertEquals("RP-STATE/1 "+p.token,line);
  }finally{pool.shutdownNow();}
 }
 @Test public void acceptsOnlyMatchingCertificateAndToken()throws Exception{
  exercise(false,false);exercise(true,false);exercise(false,true);
 }
}
