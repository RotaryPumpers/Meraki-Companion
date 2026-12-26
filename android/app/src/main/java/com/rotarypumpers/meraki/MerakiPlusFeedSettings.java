package com.rotarypumpers.meraki;

import android.content.*;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import java.util.UUID;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;

/** Local-only broker credentials encrypted with a non-exportable Android Keystore key. */
final class MerakiPlusFeedSettings {
    private static final String KEY="companion_merakiplus_credentials_v1";
    final SharedPreferences prefs;
    MerakiPlusFeedSettings(Context c){prefs=c.getSharedPreferences("merakiplus_feed",Context.MODE_PRIVATE);}
    boolean enabled(){return prefs.getBoolean("enabled",false);}
    void enabled(boolean b){prefs.edit().putBoolean("enabled",b).apply();}
    synchronized String id(){
        String id=prefs.getString("id","");
        if(!id.matches("[a-f0-9]{32}")){id=UUID.randomUUID().toString().replace("-","");prefs.edit().putString("id",id).commit();}
        return id;
    }
    private static SecretKey key()throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(KEY)){
            KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            return g.generateKey();
        }
        return (SecretKey)ks.getKey(KEY,null);
    }
    void save(Config c)throws Exception{
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
        byte[] encrypted=cipher.doFinal(c.json().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        prefs.edit().putString("iv",Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP))
            .putString("config",Base64.encodeToString(encrypted,Base64.NO_WRAP)).commit();
    }
    Config load()throws Exception{
        String data=prefs.getString("config","");if(data.isEmpty())return null;
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(prefs.getString("iv",""),Base64.NO_WRAP)));
        return Config.parse(new String(c.doFinal(Base64.decode(data,Base64.NO_WRAP)),java.nio.charset.StandardCharsets.UTF_8));
    }
    static final class Config {
        final String host,user,password;final int port;final boolean tls;
        Config(String h,int p,String u,String pw,boolean t){
            if(h==null||!h.matches("[A-Za-z0-9._:-]{1,253}")||p<1||p>65535||u.length()>256||pw.length()>1024||(!pw.isEmpty()&&u.isEmpty()))
                throw new IllegalArgumentException("Enter a broker host, valid port and username for the password.");
            host=h;port=p;user=u;password=pw;tls=t;
        }
        String json()throws Exception{return new JSONObject().put("host",host).put("port",port).put("user",user).put("password",password).put("tls",tls).toString();}
        static Config parse(String s)throws Exception{JSONObject o=new JSONObject(s);return new Config(o.getString("host"),o.getInt("port"),o.getString("user"),o.getString("password"),o.getBoolean("tls"));}
        String uri(){String h=host.contains(":")&&!host.startsWith("[")?"["+host+"]":host;return (tls?"ssl://":"tcp://")+h+":"+port;}
    }
}
