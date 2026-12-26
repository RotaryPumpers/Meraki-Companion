package com.rotarypumpers.meraki;
import android.app.Dialog;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w395dp-h880dp-xhdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RecapScreenTest {
 @Test public void invitationDismissalAndToolsThreshold()throws Exception{
  try(var controller=Robolectric.buildActivity(MainActivity.class).setup().visible()){
   MainActivity a=controller.get();LinearLayout root=new LinearLayout(a);a.shots=RecapStatsTest.journal(19);assertFalse(RecapScreen.eligible(a));RecapScreen.addInvitation(a,root,RecapStatsTest.TODAY,RecapStatsTest.ZONE);assertEquals(0,root.getChildCount());a.toolsMenu();Dialog hidden=ShadowDialog.getLatestDialog();assertFalse(contains(hidden.getWindow().getDecorView(),"Your Year to Date"));hidden.dismiss();
   a.shots=RecapStatsTest.journal(20);assertTrue(RecapScreen.eligible(a));RecapScreen.addInvitation(a,root,RecapStatsTest.TODAY,RecapStatsTest.ZONE);assertEquals(1,root.getChildCount());root.findViewWithTag("recap-dismiss").performClick();assertEquals(0,root.getChildCount());RecapScreen.addInvitation(a,root,LocalDate.of(2027,1,31),RecapStatsTest.ZONE);assertEquals(0,root.getChildCount());RecapScreen.addInvitation(a,root,LocalDate.of(2027,12,1),RecapStatsTest.ZONE);assertEquals(1,root.getChildCount());
   a.toolsMenu();Dialog dialog=ShadowDialog.getLatestDialog();assertTrue(contains(dialog.getWindow().getDecorView(),"Your Year to Date"));dialog.dismiss();
  }
 }
 private boolean contains(View view,String words){if(view instanceof TextView&&words.contentEquals(((TextView)view).getText()))return true;if(view instanceof ViewGroup){ViewGroup g=(ViewGroup)view;for(int i=0;i<g.getChildCount();i++)if(contains(g.getChildAt(i),words))return true;}return false;}
 @Test public void pngSizeAndIntentAndReducedMotion()throws Exception{
  Context ctx=RuntimeEnvironment.getApplication();RecapStats s=RecapStatsTest.stats(RecapStatsTest.recordedJournal());RecapStoryView view=new RecapStoryView(ctx,s,false,()->{},()->{});android.provider.Settings.Global.putFloat(ctx.getContentResolver(),android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,0);assertFalse(RecapStoryView.animations(ctx));assertEquals(1f,view.animationFraction(),0);assertEquals(RecapStats.Card.INTRO,view.currentCard());view.next();assertEquals(RecapStats.Card.TOTALS,view.currentCard());assertEquals(1f,view.animationFraction(),0);view.previous();assertEquals(RecapStats.Card.INTRO,view.currentCard());
  File out=RecapShare.create(ctx,s);byte[] bytes=java.nio.file.Files.readAllBytes(out.toPath());Bitmap b=BitmapFactory.decodeByteArray(bytes,0,bytes.length);assertNotNull(b);assertEquals(1080,b.getWidth());assertEquals(1920,b.getHeight());b.recycle();Intent i=RecapShare.intent(ctx,out);assertEquals(Intent.ACTION_SEND,i.getAction());assertEquals("image/png",i.getType());assertNull(i.getStringExtra(Intent.EXTRA_TEXT));assertEquals(1,i.getClipData().getItemCount());assertTrue((i.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0);String raw=new String(bytes,java.nio.charset.StandardCharsets.ISO_8859_1);assertFalse(raw.contains("192.0.2.55"));assertFalse(raw.contains("synthetic-token"));assertTrue(out.delete());
  org.json.JSONArray privateJournal=RecapStatsTest.recordedJournal();org.json.JSONObject first=privateJournal.getJSONObject(0);first.put("machine_id","r80synthetic").put("serial","synthetic-serial").put("ip","192.0.2.55").put("mac","00:00:5E:00:53:01").put("pairing_token","synthetic-token").put("notes","private synthetic note");
  File second=RecapShare.create(ctx,RecapStatsTest.stats(privateJournal));assertArrayEquals(bytes,java.nio.file.Files.readAllBytes(second.toPath()));assertTrue(second.delete());
 }
 @Test public void wrappedLastWordsStayTogether(){
  android.text.TextPaint paint=new android.text.TextPaint(3);paint.setTypeface(Typeface.MONOSPACE);paint.setTextSize(40);
  String text="One machine. We made it.";
  float width=paint.measureText("One machine. We made ");
  android.text.StaticLayout layout=RecapArt.balancedLayout(text,paint,width,false);
  assertEquals(2,layout.getLineCount());
  String last=layout.getText().subSequence(layout.getLineStart(1),layout.getLineEnd(1)).toString().trim();
  assertTrue(last.replace('\u00a0',' ').endsWith("made it."));assertNotEquals("it.",last);
 }
 @Test public void renderAllCards()throws Exception{
  Context ctx=RuntimeEnvironment.getApplication();RecapStats s=RecapV2Test.sample();assertEquals(7,s.cards.size());String directory=System.getProperty("companion.screenshot.dir");
  for(int width:new int[]{360,393,430})for(RecapStats.Card card:s.cards){
   Bitmap b=Bitmap.createBitmap(width*2,1760,Bitmap.Config.ARGB_8888);RecapArt art=new RecapArt(ctx,s);art.draw(new Canvas(b),width*2,1760,card,1,1,true);art.release();
   if(directory!=null){File dir=new File(directory,"recap166/"+width+"dp");assertTrue(dir.isDirectory()||dir.mkdirs());try(OutputStream out=new FileOutputStream(new File(dir,card.name()+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));}}b.recycle();
  }
 }
}
