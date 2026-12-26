package com.rotarypumpers.meraki;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import java.io.*;
import java.util.UUID;

final class RecapShare {
 static final int WIDTH=1080,HEIGHT=1920;
 static final String FOOTER="Companion for Meraki Espresso · rotarypumpers.com";
 static File create(Context context,RecapStats stats)throws IOException{
  File dir=new File(context.getCacheDir(),RecapShareProvider.DIRECTORY);
  if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Could not create share image folder");
  // Remove only stale recap images, never any other app files.
  File[] old=dir.listFiles();long cutoff=System.currentTimeMillis()-7L*24*60*60*1000;
  if(old!=null)for(File f:old)if(f.getName().matches("year-[a-f0-9]{32}\\.png")&&f.lastModified()<cutoff)f.delete();
  File out=new File(dir,"year-"+UUID.randomUUID().toString().replace("-","")+".png");
  Bitmap bitmap=Bitmap.createBitmap(WIDTH,HEIGHT,Bitmap.Config.ARGB_8888);
  try{
   RecapArt art=new RecapArt(context,stats);try{art.draw(new Canvas(bitmap),WIDTH,HEIGHT,RecapStats.Card.SHARE,1,1,false);}finally{art.release();}
   try(OutputStream stream=new FileOutputStream(out)){if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,stream))throw new IOException("Could not render PNG");}
   return out;
  }catch(Exception e){out.delete();throw new IOException("Could not create recap image",e);}finally{bitmap.recycle();}
 }
 static Intent intent(Context context,File image){
  Uri uri=Uri.parse("content://"+context.getPackageName()+".recap-share/"+image.getName());
  Intent share=new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
  share.setClipData(ClipData.newUri(context.getContentResolver(),"Your Year to Date",uri));return share;
 }
 private RecapShare(){}
}
