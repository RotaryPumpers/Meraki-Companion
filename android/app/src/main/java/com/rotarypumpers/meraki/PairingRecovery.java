package com.rotarypumpers.meraki;

import android.content.Context;
import android.net.Network;
import com.rotarypumpers.meraki.core.SecurePairingProbe;
import com.rotarypumpers.meraki.core.SecurePairing;
import java.io.IOException;

/** Pair-only reads a fixed phone export. It never installs or reads the device private key. */
final class PairingRecovery {
 static SecurePairing read(PhoneSetupEngine.Shell shell,String host)throws Exception{
  String raw;
  try{raw=shell.command("cat /customer/rotarypumpers-beta-recovery/pairing/phone-pairing.json");}
  catch(Exception e){throw new PhoneSetupEngine.SetupFailure("Phone pairing file","Could not read the installed phone export","No pairing was changed.");}
  try{return SecurePairing.fromPhoneFile(host,raw);}
  catch(Exception e){throw new PhoneSetupEngine.SetupFailure("Phone pairing file","Missing, invalid, or unsupported phone export","No pairing was changed.");}
 }
 static void verify(SecurePairing pairing,Network network,int attempts)throws Exception{
  Exception last=new IOException("No response");
  for(int i=0;i<attempts;i++){
   try{
    SecurePairingProbe.verify(pairing,network.getSocketFactory());
    return;
   }catch(Exception e){last=e;}
   if(i+1<attempts)Thread.sleep(2000);
  }
  throw last;
 }
 static void save(Context context,SecurePairing p)throws Exception{
  SecureLinkCredentials store=new SecureLinkCredentials(context);
  store.save(p);
  SecurePairing saved=store.load();
  if(!saved.host.equals(p.host)||!saved.pin.equals(p.pin)||!saved.token.equals(p.token))
   throw new IOException("Pairing read-back failed");
  if(!context.getSharedPreferences("MainActivity",Context.MODE_PRIVATE).edit().putString("host",p.host).commit())
   throw new IOException("Machine address could not be saved");
 }
}
