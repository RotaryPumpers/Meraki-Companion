package com.rotarypumpers.meraki.core;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.*;
import javax.net.ssl.*;
import org.json.JSONObject;

/** Fixed operations over the paired, certificate-pinned Secure Link connection. */
public final class MachineMaintenanceTransport {
 private final SecurePairing pairing;
 private final javax.net.SocketFactory sockets;
 public MachineMaintenanceTransport(SecurePairing pairing){this(pairing,javax.net.SocketFactory.getDefault());}
 public MachineMaintenanceTransport(SecurePairing pairing,javax.net.SocketFactory sockets){this.pairing=pairing;this.sockets=sockets;}
 public interface Progress {void update(int percent);}
 public JSONObject request(String op,File file)throws Exception{return request(op,file,n->{});}
 public JSONObject request(String op,File file,Progress progress)throws Exception{
  if(!op.equals("status")&&!op.equals("update")&&!op.equals("remove"))throw new IOException("Unsupported operation");
  if(op.equals("update")&&(file==null||file.length()<1||file.length()>110L*1024*1024))throw new IOException("Invalid package");
  byte[] pin=new byte[32];for(int i=0;i<32;i++)pin[i]=(byte)Integer.parseInt(pairing.pin.substring(i*2,i*2+2),16);
  X509TrustManager trust=new X509TrustManager(){
   public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
   public void checkClientTrusted(X509Certificate[] c,String a)throws CertificateException{throw new CertificateException("Client role only");}
   public void checkServerTrusted(X509Certificate[] c,String a)throws CertificateException{
    try{if(c==null||c.length==0||!MessageDigest.isEqual(pin,MessageDigest.getInstance("SHA-256").digest(c[0].getEncoded())))throw new CertificateException("Machine certificate mismatch");}
    catch(NoSuchAlgorithmException e){throw new CertificateException(e);}
   }
  };
  SSLContext context=SSLContext.getInstance("TLS");context.init(null,new TrustManager[]{trust},new SecureRandom());
  try(Socket tcp=sockets.createSocket()){
   tcp.connect(new InetSocketAddress(pairing.host,pairing.port),5000);
   try(SSLSocket s=(SSLSocket)context.getSocketFactory().createSocket(tcp,pairing.host,pairing.port,true)){
    s.setEnabledProtocols(new String[]{"TLSv1.2"});s.setSoTimeout(op.equals("status")?8000:240000);s.startHandshake();
    OutputStream out=s.getOutputStream();
    String line="RP-MAINT/1 "+pairing.token+"\n"+op+(op.equals("update")?" "+file.length():"")+"\n";
    out.write(line.getBytes(StandardCharsets.US_ASCII));
    if(op.equals("update"))try(InputStream in=new FileInputStream(file)){byte[] b=new byte[32768];int n;long sent=0;while((n=in.read(b))!=-1){out.write(b,0,n);sent+=n;progress.update((int)(100*sent/file.length()));}}
    out.flush();ByteArrayOutputStream response=new ByteArrayOutputStream();InputStream in=s.getInputStream();int c;
    while((c=in.read())!=-1&&c!='\n'){if(response.size()>=8192)throw new IOException("Invalid machine response");response.write(c);}
    return new JSONObject(new String(response.toByteArray(),StandardCharsets.UTF_8));
   }
  }
 }
}
