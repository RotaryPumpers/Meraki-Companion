package com.rotarypumpers.meraki.core;

import java.math.BigInteger;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import org.json.*;

public final class MachinePackageVerifier {
 public static final String PUBLIC_KEY = "b3e9b8d72a562540fe41584d4164916ffb2f8b7d4a286afee2e120fa29296aaa";
 private static final BigInteger P=BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19));
 private static final BigInteger L=BigInteger.ONE.shiftLeft(252).add(new BigInteger("27742317777372353535851937790883648493"));
 private static final BigInteger D=BigInteger.valueOf(-121665).multiply(BigInteger.valueOf(121666).modInverse(P)).mod(P);
 private static final BigInteger I=BigInteger.valueOf(2).modPow(P.subtract(BigInteger.ONE).divide(BigInteger.valueOf(4)),P);
 private static final String[] NAMES={"rp-secure-link-armv7","rp-capture-armv7","rp-settings-service-059-armv7","rp-temperature-control-armv7","rp-yield-control-021-armv7","rp-dose-control-032-armv7","rp-home-control-041-armv7","rp-preinfusion-control-030-armv7","rp-maintenance-armv7"};
 private static BigInteger le(byte[] b){byte[] x=b.clone();for(int i=0;i<x.length/2;i++){byte t=x[i];x[i]=x[x.length-1-i];x[x.length-1-i]=t;}return new BigInteger(1,x);}
 private static byte[] hex(String s){byte[] b=new byte[s.length()/2];for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(s.substring(i*2,i*2+2),16);return b;}
 private static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format(Locale.US,"%02x",x&255));return s.toString();}
 private static class Point {final BigInteger x,y;Point(BigInteger x,BigInteger y){this.x=x.mod(P);this.y=y.mod(P);}}
 private static Point decode(byte[] enc){
  if(enc.length!=32)throw new IllegalArgumentException();
  byte[] b=enc.clone();int sign=(b[31]>>>7)&1;b[31]&=127;BigInteger y=le(b);
  if(y.compareTo(P)>=0)throw new IllegalArgumentException();
  BigInteger yy=y.multiply(y).mod(P);
  BigInteger xx=yy.subtract(BigInteger.ONE).multiply(D.multiply(yy).add(BigInteger.ONE).mod(P).modInverse(P)).mod(P);
  BigInteger x=xx.modPow(P.add(BigInteger.valueOf(3)).divide(BigInteger.valueOf(8)),P);
  if(!x.multiply(x).mod(P).equals(xx))x=x.multiply(I).mod(P);
  if(!x.multiply(x).mod(P).equals(xx)||(x.signum()==0&&sign==1))throw new IllegalArgumentException();
  if((x.testBit(0)?1:0)!=sign)x=P.subtract(x);
  return new Point(x,y);
 }
 private static Point add(Point a,Point b){
  BigInteger t=D.multiply(a.x).multiply(b.x).multiply(a.y).multiply(b.y).mod(P);
  return new Point(a.x.multiply(b.y).add(a.y.multiply(b.x)).multiply(BigInteger.ONE.add(t).mod(P).modInverse(P)),
   a.y.multiply(b.y).add(a.x.multiply(b.x)).multiply(BigInteger.ONE.subtract(t).mod(P).modInverse(P)));
 }
 private static Point mul(Point p,BigInteger n){Point r=new Point(BigInteger.ZERO,BigInteger.ONE);while(n.signum()>0){if(n.testBit(0))r=add(r,p);p=add(p,p);n=n.shiftRight(1);}return r;}
 private static boolean same(Point a,Point b){return a.x.equals(b.x)&&a.y.equals(b.y);}
 private static boolean signature(byte[] key,byte[] msg,byte[] sig)throws Exception{
  if(key.length!=32||sig.length!=64)return false;
  byte[] r=Arrays.copyOfRange(sig,0,32),s=Arrays.copyOfRange(sig,32,64);
  BigInteger scalar=le(s);if(scalar.compareTo(L)>=0)return false;
  Point a=decode(key),rp=decode(r),id=new Point(BigInteger.ZERO,BigInteger.ONE);
  if(same(mul(a,BigInteger.valueOf(8)),id)||same(mul(rp,BigInteger.valueOf(8)),id))return false;
  byte[] base=new byte[32];Arrays.fill(base,(byte)0x66);base[0]=0x58;
  MessageDigest h=MessageDigest.getInstance("SHA-512");h.update(r);h.update(key);h.update(msg);
  BigInteger k=le(h.digest()).mod(L);
  return same(mul(decode(base),scalar),add(rp,mul(a,k)));
 }
 private static byte[] read(ZipFile z,String name,int max)throws Exception{
  ZipEntry e=z.getEntry(name);if(e==null||e.getSize()<0||e.getSize()>max)throw new IOException("Invalid package metadata");
  try(InputStream in=z.getInputStream(e);ByteArrayOutputStream out=new ByteArrayOutputStream()){
   byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>max)throw new IOException("Package too large");out.write(buf,0,n);}return out.toByteArray();
  }
 }
 public static String verify(File file)throws Exception{
  if(file.length()>110L*1024*1024)throw new IOException("Package too large");
  try(ZipFile z=new ZipFile(file)){
   Set<String> allowed=new HashSet<>(Arrays.asList(NAMES));allowed.add("release.json");allowed.add("release.sig");
   Enumeration<? extends ZipEntry> entries=z.entries();while(entries.hasMoreElements()){ZipEntry e=entries.nextElement();if(e.isDirectory()||!allowed.remove(e.getName())||e.getSize()<1||e.getSize()>12L*1024*1024)throw new IOException("Unexpected package member");}
   if(!allowed.isEmpty())throw new IOException("Incomplete package");
   byte[] raw=read(z,"release.json",32768),sig=read(z,"release.sig",64);
   if(!signature(hex(PUBLIC_KEY),raw,sig))throw new IOException("Machine package signature failed");
   JSONObject m=new JSONObject(new String(raw,java.nio.charset.StandardCharsets.UTF_8));
   if(m.getInt("schema")!=2||!m.getString("profile").equals("us-110")||!m.getString("mcu").equals("5.1.4")||!m.getString("release").matches("beta-[0-9]+\\.[0-9]+\\.[0-9]+"))throw new IOException("Unsupported machine package");
   JSONArray files=m.getJSONArray("files");Set<String> names=new HashSet<>(Arrays.asList(NAMES));
   for(int i=0;i<files.length();i++){
    JSONObject f=files.getJSONObject(i);String name=f.getString("name");if(!names.remove(name))throw new IOException("Unexpected payload");
    ZipEntry entry=z.getEntry(name);if(entry.getSize()!=f.getLong("size"))throw new IOException("Payload size mismatch");
    MessageDigest h=MessageDigest.getInstance("SHA-256");long count=0;
    try(InputStream in=z.getInputStream(entry)){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1){count+=n;if(count>entry.getSize())throw new IOException("Payload too large");h.update(b,0,n);}}
    if(count!=entry.getSize()||!hex(h.digest()).equals(f.getString("sha256")))throw new IOException("Payload checksum failed");
   }
   if(!names.isEmpty())throw new IOException("Missing payload");return m.getString("release");
  }
 }
 private MachinePackageVerifier(){}
}
