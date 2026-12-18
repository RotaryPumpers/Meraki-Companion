package com.rotarypumpers.meraki;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** Session-scoped, single-peer HTTP server for verified setup files. */
final class LocalFileServer implements AutoCloseable {
 private final File root;
 private final String peer;
 private final ServerSocket listener;
 private final ExecutorService workers=Executors.newFixedThreadPool(2);
 private final Set<Socket> sockets=ConcurrentHashMap.newKeySet();
 private volatile boolean closed;
 LocalFileServer(File root,String bind,String peer)throws IOException{
  this.root=root;this.peer=peer;
  listener=new ServerSocket();
  try{listener.bind(new InetSocketAddress(InetAddress.getByName(bind),0));}
  catch(IOException e){listener.close();workers.shutdownNow();throw e;}
  Thread t=new Thread(()->{
   while(!closed)try{
    Socket s=listener.accept();
    if(!s.getInetAddress().getHostAddress().equals(peer)){s.close();continue;}
    sockets.add(s);
    try{workers.execute(()->serve(s));}catch(RejectedExecutionException e){sockets.remove(s);s.close();}
   }catch(IOException e){if(!closed)close();}
  },"local-setup-files");
  t.setDaemon(true);t.start();
 }
 int port(){return listener.getLocalPort();}
 private static String request(InputStream in)throws IOException{
  ByteArrayOutputStream b=new ByteArrayOutputStream();int last=0,c;
  while(b.size()<16384&&(c=in.read())!=-1){
   b.write(c);
   int size=b.size();
   if(c=='\n'){
    byte[] a=b.toByteArray();
    if((size>=2&&a[size-2]=='\n')||(size>=4&&a[size-4]=='\r'&&a[size-3]=='\n'&&a[size-2]=='\r'))
     return b.toString("US-ASCII").split("\\r?\\n",2)[0];
   }
   last=c;
  }
  throw new IOException("Incomplete or oversized request");
 }
 private void serve(Socket s){
  try(s){
   s.setSoTimeout(20000);
   InputStream in=s.getInputStream();OutputStream out=s.getOutputStream();
   String[] parts=request(in).split(" ");
   File f=null;
   if(parts.length==3&&parts[0].equals("GET")){
    if(parts[1].equals("/installer"))f=new File(root,"installer");
    else if(parts[1].equals("/service-return"))f=new File(root,"service-return");
    else if(parts[1].matches("/payload/(release\\.json|rp-[a-z0-9-]+)"))
     f=new File(root,parts[1].substring(1));
   }
   if(f==null||!f.isFile()){
    out.write("HTTP/1.0 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
   }else{
    long length=f.length();
    out.write(("HTTP/1.0 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: "+length+
      "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
    long sent=0;
    try(InputStream file=new FileInputStream(f)){
     byte[] buf=new byte[65536];int n;
     while((n=file.read(buf))!=-1){out.write(buf,0,n);sent+=n;}
    }
    if(sent!=length)throw new IOException("File changed during transfer");
   }
   out.flush();
   // Consume the peer's close after sending FIN. Closing with unread request data
   // can reset a TCP connection while response bytes are still in flight.
   s.shutdownOutput();s.setSoTimeout(60000);
   byte[] discard=new byte[1024];while(in.read(discard)!=-1){}
  }catch(IOException ignored){}finally{sockets.remove(s);}
 }
 public void close(){
  closed=true;try{listener.close();}catch(IOException ignored){}
  for(Socket s:sockets)try{s.close();}catch(IOException ignored){}
  workers.shutdownNow();
 }
}
