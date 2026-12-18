package com.rotarypumpers.meraki;

import android.content.Context;
import android.net.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.io.IOException;

/** Discovery is limited to the active Wi-Fi subnet. It sends no machine commands. */
final class PhoneSetupNetwork {
 final String local;
 final Network wifi;
 final int prefix;
 PhoneSetupNetwork(Context c)throws Exception{
  ConnectivityManager cm=(ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);
  Network n=cm.getActiveNetwork();
  NetworkCapabilities caps=n==null?null:cm.getNetworkCapabilities(n);
  if(caps==null||!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)){
   n=null;
   for(Network candidate:cm.getAllNetworks()){
    NetworkCapabilities c1=cm.getNetworkCapabilities(candidate);
    if(c1!=null&&c1.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)){n=candidate;break;}
   }
  }
  LinkProperties lp=n==null?null:cm.getLinkProperties(n);
  if(n==null||lp==null)throw new IOException("Connect to your home Wi-Fi first.");
  wifi=n;
  String found=null;int bits=0;
  for(LinkAddress a:lp.getLinkAddresses())if(a.getAddress() instanceof Inet4Address){
   try{found=PhoneSetupEngine.address(a.getAddress().getHostAddress());bits=a.getPrefixLength();break;}catch(Exception ignored){}
  }
  if(found==null||bits<8||bits>30)throw new IOException("A private Wi-Fi address is required.");
  local=found;prefix=bits;
 }
 private static int ip(String s){String[] a=s.split("\\.");return (Integer.parseInt(a[0])<<24)|(Integer.parseInt(a[1])<<16)|(Integer.parseInt(a[2])<<8)|Integer.parseInt(a[3]);}
 boolean sameNetwork(String s)throws Exception{
  String a=PhoneSetupEngine.address(s);int mask=-1<<(32-prefix);
  return !a.equals(local)&&(ip(a)&mask)==(ip(local)&mask);
 }
 List<String> discover()throws Exception{
  String base=local.substring(0,local.lastIndexOf('.')+1);
  ExecutorService pool=Executors.newFixedThreadPool(24);List<Future<String>> pending=new ArrayList<>();
  try{
   for(int i=1;i<255;i++){String host=base+i;if(!sameNetwork(host))continue;
    pending.add(pool.submit(()->{try(Socket s=wifi.getSocketFactory().createSocket()){s.connect(new InetSocketAddress(host,23),450);return host;}catch(Exception e){return null;}}));
   }
   List<String> hits=new ArrayList<>();for(Future<String> f:pending){String hit=f.get(20,TimeUnit.SECONDS);if(hit!=null)hits.add(hit);}
   return hits;
  }finally{pool.shutdownNow();}
 }
}
