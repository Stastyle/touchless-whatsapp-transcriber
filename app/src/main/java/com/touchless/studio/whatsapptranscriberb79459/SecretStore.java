package com.touchless.studio.whatsapptranscriberb79459;
import android.content.Context;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Per-install AndroidKeyStore envelope. No plaintext API keys on disk or in logs. */
public final class SecretStore {
 private static final String ALIAS="wa_transcriber_gemini_v1";
 private SecretStore(){}
 private static SecretKey key() throws Exception {
   KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
   SecretKey k=(SecretKey)ks.getKey(ALIAS,null);
   if(k!=null)return k;
   KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
   gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
   return gen.generateKey();
 }
 public static synchronized void save(Context ctx,String value) throws Exception {
   if(value==null||value.trim().isEmpty()){clear(ctx);return;}
   Cipher aes=Cipher.getInstance("AES/GCM/NoPadding");aes.init(Cipher.ENCRYPT_MODE,key());
   byte[] c=aes.doFinal(value.trim().getBytes(StandardCharsets.UTF_8));
   ctx.getSharedPreferences("gemini_config",0).edit().putString("key_ct",Base64.encodeToString(c,Base64.NO_WRAP))
     .putString("key_iv",Base64.encodeToString(aes.getIV(),Base64.NO_WRAP)).apply();
 }
 public static synchronized String get(Context ctx) {
   try {
     String enc=ctx.getSharedPreferences("gemini_config",0).getString("key_ct","");
     String iv=ctx.getSharedPreferences("gemini_config",0).getString("key_iv","");
     if(enc.isEmpty()||iv.isEmpty())return "";
     Cipher aes=Cipher.getInstance("AES/GCM/NoPadding");
     aes.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(iv,Base64.NO_WRAP)));
     return new String(aes.doFinal(Base64.decode(enc,Base64.NO_WRAP)),StandardCharsets.UTF_8);
   } catch(Exception e){return "";}
 }
 public static boolean configured(Context ctx){return !get(ctx).isEmpty();}
 public static void clear(Context ctx){ctx.getSharedPreferences("gemini_config",0).edit().remove("key_ct").remove("key_iv").putBoolean("gemini_enabled",false).apply();}
 public static boolean enabled(Context ctx){return ctx.getSharedPreferences("gemini_config",0).getBoolean("gemini_enabled",false)&&configured(ctx);}
 public static void enable(Context ctx,boolean yes){ctx.getSharedPreferences("gemini_config",0).edit().putBoolean("gemini_enabled",yes&&configured(ctx)).apply();}
}