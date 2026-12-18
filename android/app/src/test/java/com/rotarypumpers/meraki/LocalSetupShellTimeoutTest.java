package com.rotarypumpers.meraki;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import org.junit.*;
import static org.junit.Assert.*;

public class LocalSetupShellTimeoutTest {
 @Test public void stalledResponseHasAnAbsoluteDeadlineAndClosesSession()throws Exception{
  ExecutorService worker=Executors.newSingleThreadExecutor();
  try(ServerSocket server=new ServerSocket(0,1,InetAddress.getLoopbackAddress())){
   Future<?> peer=worker.submit(()->{
    try(Socket client=server.accept()){
     OutputStream out=client.getOutputStream();out.write("/ # ".getBytes(StandardCharsets.US_ASCII));out.flush();
     client.setSoTimeout(3000);
     InputStream in=client.getInputStream();
     while(in.read()!=-1){out.write('x');out.flush();Thread.sleep(30);}
    }catch(Exception ignored){}
   });
   Socket socket=new Socket(InetAddress.getLoopbackAddress(),server.getLocalPort());
   try(LocalSetupShell shell=new LocalSetupShell(socket,null,1000)){
    long start=System.nanoTime();
    try{shell.command("echo test",250);fail("Expected timeout");}
    catch(SocketTimeoutException expected){}
    assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start)<2500);
    assertTrue(socket.isClosed());
   }
   peer.get(4,TimeUnit.SECONDS);
  }finally{worker.shutdownNow();}
 }
}
