package com.rotarypumpers.meraki;
import android.app.Activity;
import android.app.AlertDialog;
import java.util.ArrayDeque;
import java.util.WeakHashMap;

/** App messages stay readable until dismissed, including at large system font sizes. */
final class ReadableMessage {
 private ReadableMessage(){}
 private static final WeakHashMap<Activity,Queue> queues=new WeakHashMap<>();
 private static final class Queue { AlertDialog active;String current="";final ArrayDeque<String> pending=new ArrayDeque<>(); }
 static void show(Activity activity,String message){
  if(message==null||message.isEmpty())return;
  activity.runOnUiThread(()->{
   if(activity.isFinishing()||activity.isDestroyed())return;
   Queue q=queues.computeIfAbsent(activity,k->new Queue());
   if(message.equals(q.current)||q.pending.contains(message))return;
   q.pending.add(message);next(activity,q);
  });
 }
 private static void next(Activity a,Queue q){
  if(q.active!=null)return;
  if(a.isFinishing()||a.isDestroyed()||q.pending.isEmpty()){queues.remove(a);return;}
  q.current=q.pending.remove();
  AlertDialog dialog=LightDialogs.builder(a).setMessage(q.current).setPositiveButton("OK",null).create();
  q.active=dialog;
  dialog.setOnDismissListener(v->{q.active=null;q.current="";next(a,q);});
  dialog.show();
 }
}
