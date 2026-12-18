package com.rotarypumpers.meraki.core;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.*;
import javax.net.SocketFactory;
import javax.net.ssl.*;
import org.json.JSONObject;

/** Authenticated, read-only check. Does not open a recording or issue machine commands. */
public final class SecurePairingProbe {
 private SecurePairingProbe(){}
 public static void verify(SecurePairing p,SocketFactory sockets)throws Exception{
  byte[] pin=new byte[32];
  for(int i=0;i<pin.length;i++)pin[i]=(byte)Integer.parseInt(p.pin.substring(i*2,i*2+2),16);
  X509TrustManager trust=new X509TrustManager(){
   public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
   public void checkClientTrusted(X509Certificate[] c,String a)throws CertificateException{throw new CertificateException("Client role only");}
   public void checkServerTrusted(X509Certificate[] c,String a)throws CertificateException{
    try{if(c==null||c.length==0||!MessageDigest.isEqual(pin,MessageDigest.getInstance("SHA-256").digest(c[0].getEncoded())))
     throw new CertificateException("Machine certificate mismatch");}
    catch(NoSuchAlgorithmException e){throw new CertificateException(e);}
   }
  };
  SSLContext context=SSLContext.getInstance("TLS");context.init(null,new TrustManager[]{trust},new SecureRandom());
  try(Socket tcp=sockets.createSocket()){
   tcp.connect(new InetSocketAddress(p.host,p.port),5000);
   try(SSLSocket tls=(SSLSocket)context.getSocketFactory().createSocket(tcp,p.host,p.port,true)){
    tls.setEnabledProtocols(new String[]{"TLSv1.2"});tls.setSoTimeout(8000);tls.startHandshake();
    OutputStream out=tls.getOutputStream();out.write(("RP-STATE/1 "+p.token+"\n").getBytes(StandardCharsets.US_ASCII));out.flush();
    ByteArrayOutputStream b=new ByteArrayOutputStream();InputStream in=tls.getInputStream();int c;
    while((c=in.read())!=-1&&c!='\n'){if(b.size()>=4096)throw new IOException("Invalid Secure Link response");b.write(c);}
    if(c!='\n')throw new EOFException("Secure Link did not accept pairing");
    JSONObject result=new JSONObject(new String(b.toByteArray(),StandardCharsets.UTF_8));
    String ui=result.optString("ui"),status=result.optString("status");
    if(!(ui.equals("stock")||ui.equals("merakiplus")||ui.equals("unknown"))||status.isEmpty())
     throw new IOException("Invalid Secure Link response");
   }
  }
 }
}
