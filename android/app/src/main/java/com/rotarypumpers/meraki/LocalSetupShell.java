package com.rotarypumpers.meraki;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.regex.Pattern;

/** Short-lived local telnet session. Never logs commands or pairing material. */
final class LocalSetupShell implements PhoneSetupEngine.Shell {
 private final Socket socket;
 private final InputStream in;
 private final OutputStream out;
 private final SecureRandom random=new SecureRandom();
 private final int commandTimeoutMs;
 private static final Pattern PROMPT=Pattern.compile("(?s).*(?:^|\n)[^\n]{0,80}#\\s*$");
 LocalSetupShell(String host,android.net.Network wifi)throws Exception{
  this(host,wifi,1500000);
 }
 LocalSetupShell(String host,android.net.Network wifi,int timeoutMs)throws Exception{
  this(wifi.getSocketFactory().createSocket(),new InetSocketAddress(PhoneSetupEngine.address(host),23),timeoutMs);
 }
 // Also used by local socket tests. No machine connection is needed for those tests.
 LocalSetupShell(Socket supplied,InetSocketAddress address,int timeoutMs)throws Exception{
  socket=supplied;commandTimeoutMs=timeoutMs;
  try{
   if(!socket.isConnected())socket.connect(address,5000);
   socket.setSoTimeout(8000); in=socket.getInputStream();out=socket.getOutputStream();
   String greeting=readUntil(null,null,8000);
   if(!PROMPT.matcher(greeting).matches())throw new IOException("Machine shell is unavailable; no login was attempted.");

  }catch(Exception e){try{socket.close();}catch(Exception ignored){}throw e;}
 }
 private String readUntil(String begin,String end,int timeoutMs)throws Exception{
  long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(timeoutMs);
  socket.setSoTimeout(Math.min(1000,timeoutMs));
  ByteArrayOutputStream b=new ByteArrayOutputStream(); int state=0,verb=0;
  while(b.size()<65536){
   long remaining=deadline-System.nanoTime();
   if(remaining<=0)throw new SocketTimeoutException("Machine shell response timed out.");
   // Bound the entire response, including a peer that sends occasional bytes.
   int c;
   try{c=in.read();}catch(SocketTimeoutException timeout){continue;}
   if(c<0)throw new EOFException("Machine connection lost.");
   if(state==1){if(c==255){b.write(c);state=0;}else if(c==250)state=3;else if(c>=251&&c<=254){verb=c;state=2;}else state=0;continue;}
   if(state==2){if(verb==253||verb==251){out.write(new byte[]{(byte)255,(byte)(verb==253?252:254),(byte)c});out.flush();}state=0;continue;}
   if(state==3){if(c==255)state=4;continue;}
   if(state==4){state=c==240?0:3;continue;}
   if(c==255){state=1;continue;}
   if(c==13)b.write('\n');else if(c!=0&&c!=10)b.write(c);
   else if(c==10&&b.size()>0){byte[] a=b.toByteArray();if(a[a.length-1]!='\n')b.write(c);}
   // A marker ends on a newline. Avoid copying the entire response per byte.
   if(c=='\n'||c==13||(begin==null&&(c=='#'||c==' '))){
    String text=b.toString("UTF-8");
    if(begin==null&&PROMPT.matcher(text).matches())return text;
    if(begin!=null){
     int a=text.indexOf("\n"+begin+"\n");if(a<0)continue;
     int z=text.indexOf("\n"+end+"\n",a+begin.length()+2);
     if(z>=0)return text.substring(a+begin.length()+2,z).trim();
    }
   }
  }
  throw new IOException("Machine response exceeds the safe limit.");
 }
 public synchronized String command(String body)throws Exception{
  return command(body,commandTimeoutMs);
 }
 synchronized String command(String body,int timeoutMs)throws Exception{
  if(body.length()>2000||body.indexOf('\r')>=0)throw new IOException("Invalid command.");
  byte[] n=new byte[12];random.nextBytes(n);String tag="RP_SETUP_"+LocalBundle.hex(n);
  String begin=tag+"_BEGIN",end=tag+"_END";
  String wire="{ printf '\\n%s\\n' '"+begin+"';\n"+body+"\nprintf '\\n%s\\n' '"+end+"';\n}\r\n";
  out.write(wire.getBytes(StandardCharsets.US_ASCII));out.flush();
  try{return readUntil(begin,end,timeoutMs);}
  catch(Exception e){close();throw e;} // Never reuse a session with an incomplete response.
 }
 public void close(){try{socket.close();}catch(Exception ignored){}}
}
