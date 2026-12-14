package com.rotarypumpers.meraki.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONObject;

/**
 * Reads the public status file on rotarypumpers.com (meraki-latest.json) and decides
 * which phone notices to show. Pure logic: no Android calls, no network, so it can be
 * checked on a computer. The phone never contacts Meraki's update server.
 */
public final class UpdateNotice {
 public static final String STATUS_URL="https://rotarypumpers.com/companion/meraki-latest.json";
 private static final Pattern BUILD=Pattern.compile("[0-9A-Za-z.\\-]{1,32}");
 private static final Pattern MD5=Pattern.compile("[0-9a-f]{32}");
 private static final Pattern RELEASE=Pattern.compile("\\d{1,3}(\\.\\d{1,3}){0,3}");
 private static final Pattern BETA=Pattern.compile("(?i)beta[ .\\-]?(\\d{1,3}(?:\\.\\d{1,3}){0,3})");

 /** What the website says. */
 public static final class Status {
  public final String build, md5, firstSeen, companionStatus, note, statusUrl;
  public final String appRelease, appLabel, appReleased, appUrl, appNote; // appRelease is "" when not announced
  Status(String build,String md5,String firstSeen,String companionStatus,String note,String statusUrl,
         String appRelease,String appLabel,String appReleased,String appUrl,String appNote){
   this.build=build;this.md5=md5;this.firstSeen=firstSeen;this.companionStatus=companionStatus;this.note=note;this.statusUrl=statusUrl;
   this.appRelease=appRelease;this.appLabel=appLabel;this.appReleased=appReleased;this.appUrl=appUrl;this.appNote=appNote;
  }
 }

 /** What this phone already knows (kept in app preferences). Empty strings on first run. */
 public static final class Seen {
  public final String md5, companionStatus, notifiedApp;
  public Seen(String md5,String companionStatus,String notifiedApp){
   this.md5=md5==null?"":md5;this.companionStatus=companionStatus==null?"":companionStatus;this.notifiedApp=notifiedApp==null?"":notifiedApp;
  }
 }

 public enum Kind { MERAKI_NEW, MERAKI_SUPPORTED, MERAKI_NOT_SUPPORTED, APP_UPDATE }

 public static final class Notice {
  public final Kind kind; public final String title, text, url;
  Notice(Kind kind,String title,String text,String url){this.kind=kind;this.title=title;this.text=text;this.url=url;}
 }

 public static final class Decision {
  public final List<Notice> notices; public final Seen seen;
  Decision(List<Notice> notices,Seen seen){this.notices=notices;this.seen=seen;}
 }

 private static String text(JSONObject o,String key,int max)throws IOException{
  Object v=o.opt(key);
  if(!(v instanceof String))throw new IOException("Missing "+key);
  String s=(String)v;
  if(s.length()>max)throw new IOException("Too long: "+key);
  for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c<32||c=='<'||c=='>')throw new IOException("Odd text in "+key);}
  return s;
 }
 private static String link(JSONObject o,String key,boolean allowGithub)throws IOException{
  String s=text(o,key,300);
  if(s.isEmpty())return s;
  if(s.startsWith("https://rotarypumpers.com/")||(allowGithub&&s.startsWith("https://github.com/")))return s;
  throw new IOException("Untrusted link in "+key);
 }

 /** Parses and checks the status file. Throws if anything looks wrong; the caller then shows nothing. */
 public static Status parse(String json)throws Exception{
  if(json==null||json.length()>65536)throw new IOException("Bad size");
  JSONObject root=new JSONObject(json);
  if(root.optInt("schema",-1)!=1)throw new IOException("Unknown schema");
  JSONObject d=root.getJSONObject("display"),c=root.getJSONObject("companion");
  String build=text(d,"build",32),md5=text(d,"md5",32),firstSeen=text(d,"first_seen",10);
  if(!BUILD.matcher(build).matches()||!MD5.matcher(md5).matches())throw new IOException("Bad display fields");
  String st=text(c,"status",20);
  if(!st.equals("supported")&&!st.equals("testing")&&!st.equals("not_supported")&&!st.equals("unchecked"))throw new IOException("Unknown status");
  String note=text(c,"note",240),statusUrl=link(c,"url",false);
  String rel="",label="",released="",appUrl="",appNote="";
  JSONObject a=root.optJSONObject("app");
  if(a!=null){
   rel=text(a,"release",15);label=text(a,"label",24);released=text(a,"released",10);appUrl=link(a,"url",true);appNote=text(a,"note",160);
   if(!RELEASE.matcher(rel).matches()||appUrl.isEmpty())throw new IOException("Bad app fields");
  }
  return new Status(build,md5,firstSeen,st,note,statusUrl,rel,label,released,appUrl,appNote);
 }

 /** "0.4.68-beta.5.2" -> "5.2"; "" when the version name has no Beta number. */
 public static String installedRelease(String versionName){
  if(versionName==null)return "";
  Matcher m=BETA.matcher(versionName);
  return m.find()?m.group(1):"";
 }

 /** Compares "5.2" with "5.10" numerically. */
 public static int compare(String a,String b){
  String[] x=a.split("\\."),y=b.split("\\.");
  for(int i=0;i<Math.max(x.length,y.length);i++){
   int p=i<x.length?Integer.parseInt(x[i]):0,q=i<y.length?Integer.parseInt(y[i]):0;
   if(p!=q)return Integer.compare(p,q);
  }
  return 0;
 }

 /** True when a newer Companion app has been announced than the one installed. */
 public static boolean appUpdateAvailable(Status s,String versionName){
  String mine=installedRelease(versionName);
  return !s.appRelease.isEmpty()&&!mine.isEmpty()&&compare(s.appRelease,mine)>0;
 }

 public static String appStatus(Status status,String version,boolean subtitle){
  String release=installedRelease(version);
  if(status!=null && appUpdateAvailable(status,version)) return "Beta "+status.appRelease+" available";
  String label=release.isEmpty()?version:"Beta "+release;
  if(status==null || status.appRelease.isEmpty() || release.isEmpty())
   return subtitle?label+" · update status unknown":"Update status unknown";
  return subtitle?label+" · up to date":"Up to date";
 }

 public static String displayStatus(Status status,String machine,String version,boolean locallySupported){
  String build=machine.isEmpty() && status!=null ? status.build : machine;
  if(build.isEmpty())return "Meraki display version unknown";
  String release=installedRelease(version);
  String companion="Companion "+(release.isEmpty()?version:release);
  String support;
  if(status!=null && status.build.equals(build)){
   switch(status.companionStatus){
    case "supported": support="Works with "+companion;break;
    case "testing": support="Being tested with "+companion;break;
    case "not_supported": support="Unsupported by "+companion;break;
    default: support="Compatibility not checked";
   }
  }else{
   support=locallySupported?"Works with "+companion:"Compatibility not checked";
  }
  return "Meraki display "+build+" · "+support;
 }

 /**
  * Decides the notices for this check.
  * machineBuild is the display version this phone last saw from the paired machine ("" if never connected).
  * The first check only remembers the current state, so nobody gets a burst of old news.
  */
 public static Decision decide(Status s,Seen seen,String versionName,String machineBuild){
  List<Notice> out=new ArrayList<>();
  boolean first=seen.md5.isEmpty();
  boolean onIt=machineBuild!=null&&machineBuild.equals(s.build);
  if(!first&&!onIt){
   if(!seen.md5.equals(s.md5)){
    if(s.companionStatus.equals("supported"))
     out.add(new Notice(Kind.MERAKI_NEW,"Meraki "+s.build+" is out","Companion works with it. "+s.note,s.statusUrl));
    else out.add(new Notice(Kind.MERAKI_NEW,"Meraki "+s.build+" is out",s.note,s.statusUrl));
   }else if(!seen.companionStatus.equals(s.companionStatus)){
    if(s.companionStatus.equals("supported"))
     out.add(new Notice(Kind.MERAKI_SUPPORTED,"Companion works with Meraki "+s.build,s.note,s.statusUrl));
    else if(s.companionStatus.equals("not_supported"))
     out.add(new Notice(Kind.MERAKI_NOT_SUPPORTED,"Don't update to Meraki "+s.build+" yet",s.note,s.statusUrl));
   }
  }
  String notified=seen.notifiedApp;
  if(appUpdateAvailable(s,versionName)&&!s.appRelease.equals(seen.notifiedApp)){
   out.add(new Notice(Kind.APP_UPDATE,"Companion "+s.appLabel+" is available",
     s.appNote.isEmpty()?"Tap to download the update.":s.appNote+" Tap to download.",s.appUrl));
   notified=s.appRelease;
  }
  return new Decision(out,new Seen(s.md5,s.companionStatus,notified));
 }

 private UpdateNotice(){}
}
