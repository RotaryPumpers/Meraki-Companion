package com.rotarypumpers.meraki;

import android.database.*;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract.*;
import android.provider.DocumentsProvider;
import java.io.*;

/** Demo-only document source for exercising Android's real system file picker. */
public final class DemoDocuments extends DocumentsProvider {
 private static final String ID="signed",ROOT="root",NAME="RP-Machine-beta-0.3.0.zip";
 private File packageFile()throws FileNotFoundException{
  File f=new File(getContext().getCacheDir(),NAME);
  try{if(!f.isFile())try(InputStream in=getContext().getAssets().open("phone-setup/"+NAME)){LocalBundle.copy(in,f,110L<<20);}return f;}
  catch(Exception e){throw new FileNotFoundException("Demo package unavailable");}
 }
 public boolean onCreate(){return true;}
 public Cursor queryRoots(String[] p){
  if(p==null)p=new String[]{Root.COLUMN_ROOT_ID,Root.COLUMN_DOCUMENT_ID,Root.COLUMN_TITLE,Root.COLUMN_FLAGS,Root.COLUMN_MIME_TYPES};
  MatrixCursor c=new MatrixCursor(p);MatrixCursor.RowBuilder r=c.newRow();
  for(String x:p){switch(x){case Root.COLUMN_ROOT_ID:r.add(ROOT);break;case Root.COLUMN_DOCUMENT_ID:r.add(ROOT);break;case Root.COLUMN_TITLE:r.add("Companion test files");break;case Root.COLUMN_FLAGS:r.add(0);break;case Root.COLUMN_MIME_TYPES:r.add("application/zip");break;default:r.add(null);}}return c;
 }
 private Cursor doc(String id,String[] p){
  if(p==null)p=new String[]{Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_FLAGS,Document.COLUMN_SIZE};
  MatrixCursor c=new MatrixCursor(p);MatrixCursor.RowBuilder r=c.newRow();
  for(String x:p){switch(x){case Document.COLUMN_DOCUMENT_ID:r.add(id);break;
   case Document.COLUMN_DISPLAY_NAME:r.add(id.equals(ROOT)?"Companion test files":NAME);break;
   case Document.COLUMN_MIME_TYPE:r.add(id.equals(ROOT)?Document.MIME_TYPE_DIR:"application/zip");break;
   case Document.COLUMN_FLAGS:r.add(0);break;
   case Document.COLUMN_SIZE:try{r.add(id.equals(ROOT)?null:packageFile().length());}catch(Exception e){r.add(null);}break;
   default:r.add(null);
  }}return c;
 }
 public Cursor queryDocument(String id,String[] p)throws FileNotFoundException{if(!id.equals(ROOT)&&!id.equals(ID))throw new FileNotFoundException();return doc(id,p);}
 public Cursor queryChildDocuments(String id,String[] p,String sort)throws FileNotFoundException{if(!id.equals(ROOT))throw new FileNotFoundException();return doc(ID,p);}
 public ParcelFileDescriptor openDocument(String id,String mode,android.os.CancellationSignal signal)throws FileNotFoundException{
  if(!id.equals(ID)||!mode.equals("r"))throw new FileNotFoundException();
  return ParcelFileDescriptor.open(packageFile(),ParcelFileDescriptor.MODE_READ_ONLY);
 }
}
