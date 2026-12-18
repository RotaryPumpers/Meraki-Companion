package com.rotarypumpers.meraki;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.GZIPInputStream;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.json.*;

/** Authenticated, encrypted backup over local HTTP. Keys exist only for this transfer. */
final class RemovalBackupReceiver implements AutoCloseable {
 final String url,pin,token,publicKey;
 private final ServerSocket listener;
 private final KeyPair keys;
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final Future<Receipt> result;
 private final File destination;
 private volatile String failure="Backup receiver was not reached; received 0 bytes (total unknown).";
 static final class Receipt {final File file;final String sha;Receipt(File f,String s){file=f;sha=s;}}
 RemovalBackupReceiver(Context context,String local,String peer)throws Exception{
  this(new ServerSocket(0,2,InetAddress.getByName(local)),local,peer,newKeys(),backupFile(context));
 }
 private static File backupFile(Context context)throws IOException{
  File folder=new File(context.getFilesDir(),"machine-recovery");
  if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("Cannot create private backup folder");
  return new File(folder,"removal-"+UUID.randomUUID()+".tar.gz");
 }
 private static KeyPair newKeys()throws Exception{
  KeyPairGenerator g=KeyPairGenerator.getInstance("RSA");g.initialize(2048);return g.generateKeyPair();
 }
 // Local test harness uses the same receiver with a supplied socket and key.
 RemovalBackupReceiver(ServerSocket s,String local,String peer,KeyPair k,File target)throws Exception{
  listener=s;keys=k;destination=target;
  byte[] secret=new byte[32];new SecureRandom().nextBytes(secret);token=LocalBundle.hex(secret);
  byte[] der=k.getPublic().getEncoded();publicKey=Base64.getEncoder().encodeToString(der);
  pin=LocalBundle.hex(MessageDigest.getInstance("SHA-256").digest(der));
  url="http://"+local+":"+s.getLocalPort()+"/backup";listener.setSoTimeout(1200000);
  result=worker.submit(()->receive(peer));
 }
 private static String line(InputStream in,int max)throws IOException{
  ByteArrayOutputStream b=new ByteArrayOutputStream();int c;
  while((c=in.read())!=-1&&c!='\n'){if(b.size()>=max)throw new IOException("Oversized backup header");if(c!='\r')b.write(c);}
  if(c<0)throw new EOFException();return b.toString("US-ASCII");
 }
 private static byte[] unhex(String s)throws IOException{
  if(!s.matches("[0-9a-f]{64}"))throw new IOException("Invalid token");
  byte[] b=new byte[32];for(int i=0;i<32;i++)b[i]=(byte)Integer.parseInt(s.substring(i*2,i*2+2),16);return b;
 }
 private String auth(String wrapped,long n)throws Exception{
  Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(unhex(token),"HmacSHA256"));
  return LocalBundle.hex(m.doFinal(("rp-backup-v1\n"+wrapped+"\n"+n).getBytes(StandardCharsets.US_ASCII)));
 }
 private Receipt receive(String peer)throws Exception{
  File tmp=new File(destination.getParentFile(),destination.getName()+".partial");
  try{
   while(!listener.isClosed()){
    Socket accepted=listener.accept();boolean authenticated=false;long received=0,expected=-1;
    try(Socket s=accepted){
     if(!s.getInetAddress().getHostAddress().equals(peer))continue;
     s.setSoTimeout(1200000);InputStream in=new BufferedInputStream(s.getInputStream());OutputStream out=s.getOutputStream();
     if(!line(in,1024).equals("POST /backup HTTP/1.1"))throw new IOException("Invalid request");
     Map<String,String> h=new HashMap<>();String l;int count=0;
     while(!(l=line(in,8192)).isEmpty()){
      int colon=l.indexOf(':');if(++count>40||colon<1||h.put(l.substring(0,colon).toLowerCase(Locale.US),l.substring(colon+1).trim())!=null)throw new IOException("Invalid headers");
     }
     long n=Long.parseLong(h.getOrDefault("x-rp-bytes","0"));
     if(n<1||n>96L*1024*1024||h.containsKey("transfer-encoding"))throw new IOException("Invalid size");
     String wrapped=h.getOrDefault("x-rp-key",""),tag=h.getOrDefault("x-rp-auth","");
     if(wrapped.length()>1024||!MessageDigest.isEqual(auth(wrapped,n).getBytes(StandardCharsets.US_ASCII),tag.getBytes(StandardCharsets.US_ASCII)))throw new IOException("Invalid authorization");
     authenticated=true;expected=n+((n+32767)/32768)*16;
     if(!Long.toString(expected).equals(h.get("content-length")))throw new IOException("Invalid transfer length");
     Cipher rsa=Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
     rsa.init(Cipher.DECRYPT_MODE,keys.getPrivate(),new OAEPParameterSpec("SHA-256","MGF1",MGF1ParameterSpec.SHA256,PSource.PSpecified.DEFAULT));
     byte[] aes=rsa.doFinal(Base64.getDecoder().decode(wrapped));if(aes.length!=32)throw new IOException("Invalid key");
     MessageDigest digest=MessageDigest.getInstance("SHA-256");long left=n,index=0;
     try(FileOutputStream file=new FileOutputStream(tmp)){
      while(left>0){
       int plain=(int)Math.min(32768,left);byte[] encrypted=new byte[plain+16];int off=0;
       while(off<encrypted.length){int r=in.read(encrypted,off,encrypted.length-off);if(r<0)throw new EOFException();off+=r;received+=r;}
       byte[] nonce=ByteBuffer.allocate(12).putInt(0).putLong(index++).array();
       Cipher g=Cipher.getInstance("AES/GCM/NoPadding");g.init(Cipher.DECRYPT_MODE,new SecretKeySpec(aes,"AES"),new GCMParameterSpec(128,nonce));
       byte[] data=g.doFinal(encrypted);file.write(data);digest.update(data);left-=data.length;
      }
      file.getFD().sync();
     }finally{Arrays.fill(aes,(byte)0);}
     verifyArchive(tmp);if(!tmp.renameTo(destination))throw new IOException("Cannot save verified backup");
     String sha=LocalBundle.hex(digest.digest());
     byte[] body=("{\"verified\":true,\"sha256\":\""+sha+"\"}").getBytes(StandardCharsets.US_ASCII);
     out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: "+body.length+"\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));out.write(body);out.flush();
     try{s.setSoTimeout(5000);while(in.read()!=-1){}}catch(IOException ignored){}
     return new Receipt(destination,sha);
    }catch(Exception e){
     String reason=e instanceof EOFException?"transfer ended early":e instanceof SocketTimeoutException?"transfer timed out":e instanceof GeneralSecurityException?"authentication or decryption failed":"backup could not be verified";
     failure="Backup "+reason+"; received "+received+" of "+(expected<0?"unknown":Long.toString(expected))+" bytes.";
     if(authenticated)throw new IOException(failure,e);
    }finally{tmp.delete();}
   }
   throw new IOException(failure);
  }finally{tmp.delete();}
 }
 String failureDetails(){return failure;}
 static void verifyArchive(File file)throws Exception{
  try(InputStream in=new GZIPInputStream(new BufferedInputStream(new FileInputStream(file)))){
   Map<String,JSONObject> expected=null;Set<String> seen=new HashSet<>();long total=0;
   while(true){
    byte[] header=read(in,512);boolean zero=true;for(byte b:header)if(b!=0){zero=false;break;}if(zero)break;
    int sum=0;for(int i=0;i<512;i++)sum+=i>=148&&i<156?32:header[i]&255;
    if(sum!=octal(header,148,8))throw new IOException("Invalid tar checksum");
    String name=str(header,0,100),prefix=str(header,345,155);if(!prefix.isEmpty())name=prefix+"/"+name;
    while(name.endsWith("/"))name=name.substring(0,name.length()-1);
    if(name.startsWith("/")||name.contains("..")||!seen.add(name)||seen.size()>5000)throw new IOException("Invalid backup path");
    long size=octal(header,124,12);if(size<0||size>96L*1024*1024||(total+=size)>96L*1024*1024)throw new IOException("Invalid backup size");
    char type=(char)header[156];
    if(expected==null){
     if(!name.equals("recovery-manifest.json")||size>2*1024*1024||!(type==0||type=='0'))throw new IOException("Missing backup manifest");
     JSONObject manifest=new JSONObject(new String(read(in,(int)size),StandardCharsets.UTF_8));if(manifest.getInt("schema")!=1)throw new IOException("Invalid backup manifest");
     JSONArray files=manifest.getJSONArray("files");expected=new HashMap<>();
     for(int i=0;i<files.length();i++){JSONObject x=files.getJSONObject(i);String p=x.getString("Path");if(expected.put(p,x)!=null)throw new IOException("Duplicate manifest entry");}
    }else{
     JSONObject x=expected.remove(name);if(x==null)throw new IOException("Unexpected backup entry");
     String kind=x.getString("Kind");
     if(kind.equals("file")){
      if(!(type==0||type=='0')||size!=x.getLong("Size"))throw new IOException("Backup file size mismatch");
      MessageDigest sha=MessageDigest.getInstance("SHA-256");byte[] buf=new byte[32768];long left=size;
      while(left>0){int n=in.read(buf,0,(int)Math.min(left,buf.length));if(n<0)throw new EOFException();sha.update(buf,0,n);left-=n;}
      if(!LocalBundle.hex(sha.digest()).equals(x.getString("SHA")))throw new IOException("Backup checksum mismatch");
     }else if(kind.equals("dir")){if(type!='5'||size!=0)throw new IOException("Invalid directory");}
     else if(kind.equals("link")){if(type!='2'||size!=0||!str(header,157,100).equals(x.getString("Target")))throw new IOException("Invalid link");}
     else throw new IOException("Invalid entry kind");
    }
    int padding=(int)((512-size%512)%512);read(in,padding);
   }
   if(expected==null||!expected.isEmpty())throw new IOException("Incomplete backup");
   // Consume gzip to verify its CRC and trailer.
   byte[] buf=new byte[8192];while(in.read(buf)!=-1){}
  }
 }
 private static byte[] read(InputStream in,int n)throws IOException{byte[] b=new byte[n];new DataInputStream(in).readFully(b);return b;}
 private static String str(byte[] b,int off,int n){int end=off;while(end<off+n&&b[end]!=0)end++;return new String(b,off,end-off,StandardCharsets.UTF_8);}
 private static long octal(byte[] b,int off,int n)throws IOException{String s=str(b,off,n).trim();try{return s.isEmpty()?0:Long.parseLong(s,8);}catch(Exception e){throw new IOException("Invalid tar number");}}
 Receipt verified(String output)throws Exception{
  Receipt r=result.get(15,TimeUnit.SECONDS);
  if(!output.contains("RP_PRIVATE_BACKUP_VERIFIED sha256="+r.sha+" machine_files_modified=no"))throw new IOException("Backup confirmation mismatch");
  return r;
 }
 public void close(){
  try{listener.close();}catch(Exception ignored){}worker.shutdownNow();
 }
}
