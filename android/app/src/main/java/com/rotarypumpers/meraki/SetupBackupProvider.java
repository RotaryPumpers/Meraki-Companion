package com.rotarypumpers.meraki;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** Read-only, explicitly granted access to the owner-selected startup backup. */
public final class SetupBackupProvider extends ContentProvider {
 public boolean onCreate(){return true;}
 private File file(Uri u)throws FileNotFoundException{
  if(!"/backup".equals(u.getPath()))throw new FileNotFoundException();
  return new File(getContext().getFilesDir(),"meraki-stock-startup-backup.json");
 }
 public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
  if(!"r".equals(mode))throw new FileNotFoundException();return ParcelFileDescriptor.open(file(u),ParcelFileDescriptor.MODE_READ_ONLY);
 }
 public String getType(Uri u){return "application/json";}
 public Cursor query(Uri u,String[] projection,String selection,String[] args,String sort){
  if(projection==null)projection=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
  MatrixCursor c=new MatrixCursor(projection);Object[] row=new Object[projection.length];
  for(int i=0;i<row.length;i++)try{if(projection[i].equals(OpenableColumns.DISPLAY_NAME))row[i]="meraki-stock-startup-backup.json";else if(projection[i].equals(OpenableColumns.SIZE))row[i]=file(u).length();}catch(Exception ignored){}
  c.addRow(row);return c;
 }
 public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
 public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
