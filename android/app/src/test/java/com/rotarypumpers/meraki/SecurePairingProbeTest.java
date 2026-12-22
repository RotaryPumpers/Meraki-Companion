package com.rotarypumpers.meraki;

import com.rotarypumpers.meraki.core.*;
import org.junit.Test;
import javax.net.SocketFactory;
import javax.net.ssl.*;
import java.io.*;
import java.net.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.Assert.*;

/** Local TLS fixture. No Android device or machine is contacted. */
public class SecurePairingProbeTest {
 static final String TOKEN="b".repeat(64);
 static class Redirect extends SocketFactory {
  final int port;Redirect(int p){port=p;}
  public Socket createSocket(){return new Socket(){
   @Override public void connect(SocketAddress ignored,int timeout)throws IOException{
    super.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(),port),timeout);
   }
  };}
  public Socket createSocket(String h,int p)throws IOException{throw new IOException();}
  public Socket createSocket(String h,int p,InetAddress a,int l)throws IOException{throw new IOException();}
  public Socket createSocket(InetAddress h,int p)throws IOException{throw new IOException();}
  public Socket createSocket(InetAddress h,int p,InetAddress a,int l)throws IOException{throw new IOException();}
 }
 void exercise(boolean wrongPin,boolean wrongToken)throws Exception{
  KeyStore ks=KeyStore.getInstance("PKCS12");
  String pass=UUID.randomUUID().toString();
  Path dir=Files.createTempDirectory("companion-probe");
  Path file=dir.resolve("tls.p12");
  try {
   Process keytool=new ProcessBuilder(new File(System.getProperty("java.home"),"bin/keytool").getAbsolutePath(),
    "-genkeypair","-alias","test","-keyalg","EC","-dname","CN=Local test only",
    "-validity","1","-storetype","PKCS12","-keystore",file.toString(),"-storepass",pass,"-keypass",pass)
    .redirectErrorStream(true).start();
   byte[] output=keytool.getInputStream().readAllBytes();
   if(keytool.waitFor()!=0)throw new IOException("Test TLS fixture generation failed: "+new String(output,StandardCharsets.UTF_8));
   try(InputStream in=Files.newInputStream(file)){ks.load(in,pass.toCharArray());}
  } finally {Files.deleteIfExists(file);Files.deleteIfExists(dir);}
  KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
  km.init(ks,pass.toCharArray());
  SSLContext ctx=SSLContext.getInstance("TLS");ctx.init(km.getKeyManagers(),null,null);
  String pin=LocalBundle.hex(MessageDigest.getInstance("SHA-256").digest(ks.getCertificate("test").getEncoded()));
  ExecutorService pool=Executors.newSingleThreadExecutor();
  try(SSLServerSocket server=(SSLServerSocket)ctx.getServerSocketFactory().createServerSocket(0,1,InetAddress.getLoopbackAddress())){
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
   // The production validator requires RFC1918; this generated private test address is never contacted.
   SecurePairing p=new SecurePairing(InetAddress.getByAddress(new byte[]{10,0,0,79}).getHostAddress(),wrongPin?"0".repeat(64):pin,wrongToken?"c".repeat(64):TOKEN);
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
