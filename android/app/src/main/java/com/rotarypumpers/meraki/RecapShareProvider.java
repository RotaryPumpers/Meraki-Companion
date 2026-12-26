package com.rotarypumpers.meraki;

import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.regex.Pattern;

/** One explicitly granted PNG only. Never exposes journal data, setup files or arbitrary paths. */
public final class RecapShareProvider extends ContentProvider {
 static final String DIRECTORY="recap-shares";
 private static final Pattern FILE=Pattern.compile("year-[a-f0-9]{32}\\.png");
 @Override public boolean onCreate(){return true;}
 private File file(Uri u)throws FileNotFoundException{
  String name=u.getLastPathSegment();
  if(u.getPathSegments().size()!=1||name==null||!FILE.matcher(name).matches())throw new FileNotFoundException("Unknown recap image");
  File result=new File(new File(getContext().getCacheDir(),DIRECTORY),name);
  if(!result.isFile())throw new FileNotFoundException("Recap image unavailable");return result;
 }
 @Override public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
  if(!"r".equals(mode))throw new FileNotFoundException("Read-only image");
  return ParcelFileDescriptor.open(file(u),ParcelFileDescriptor.MODE_READ_ONLY);
 }
 @Override public String getType(Uri u){return "image/png";}
 @Override public Cursor query(Uri u,String[] projection,String selection,String[] args,String sort){
  if(projection==null)projection=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
  MatrixCursor c=new MatrixCursor(projection);
  try{File f=file(u);Object[] row=new Object[projection.length];for(int i=0;i<projection.length;i++)if(OpenableColumns.DISPLAY_NAME.equals(projection[i]))row[i]="Your-Year-to-Date.png";else if(OpenableColumns.SIZE.equals(projection[i]))row[i]=f.length();c.addRow(row);}catch(FileNotFoundException ignored){}
  return c;
 }
 @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
 @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
