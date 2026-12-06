package com.touchless.studio.whatsapptranscriberb79459;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

/** A live catalogue from Gemini models.list, not a hardcoded model menu.
 * Only generateContent Flash/Flash-Lite models are relevant for this audio task.
 * The list endpoint does not expose project-specific RPM, TPM or RPD. */
public final class GeminiModelCatalog {
 private static final String TAG="WA-Catalog";
 private static final String PREF="gemini_catalog";
 private static final long CACHE_MS=12*60*60*1000L;
 private static final Object LOCK=new Object();
 private static volatile boolean refreshing=false;
 public static final String LIVE_DEFAULT="gemini-3.5-transcribe-live";
 public static boolean isLive(String id){return id!=null&&id.matches("gemini-[a-z0-9.\\-]*(transcribe[a-z0-9.\\-]*live|live[a-z0-9.\\-]*transcribe)[a-z0-9.\\-]*");}
 public static final String DEFAULT="gemini-2.5-flash";
 private static final String[] KNOWN_SAFE={"gemini-3.5-flash-lite","gemini-3.1-flash-lite","gemini-2.5-flash-lite","gemini-3-flash","gemini-3.6-flash","gemini-3.8-flash","gemini-4-hydrogen","gemini-2.5-flash"};
 public static class Model {
   public final String id,title;
   public final int inputMax,outputMax;
   public final boolean safeFallback;
   Model(String id,String title,int input,int output,boolean safe){
     this.id=id;this.title=title;inputMax=input;outputMax=output;safeFallback=safe;
   }
   public String toString(){
     GeminiQuotaSnapshot.Quota q=GeminiQuotaSnapshot.forModel(id);
     return title+(q!=null?(q.enabled()?" • "+q.rpm+" RPM / "+q.rpd+" RPD":" • ללא מכסה חינמית"):
       (safeFallback?"":" • מכסה לא ידועה"));
   }
 }
 public interface Callback { void complete(String message); }
 private GeminiModelCatalog(){}
 public static boolean refreshing(){return refreshing;}
 public static String selected(Context c){return c.getSharedPreferences(PREF,0).getString("selected",DEFAULT);}
 public static void select(Context c,String model){if(model!=null&&model.matches("gemini-[a-zA-Z0-9.\\-]{1,90}"))c.getSharedPreferences(PREF,0).edit().putString("selected",model).apply();}
 public static boolean knownFreeCandidate(String id){return GeminiQuotaSnapshot.isVerifiedFree(id);}
 private static int priority(String id){for(int i=0;i<KNOWN_SAFE.length;i++)if(KNOWN_SAFE[i].equals(id))return i;return 99;}
 public static List<Model> current(Context c){
   List<Model> out=new ArrayList<>();
   String raw=c.getSharedPreferences(PREF,0).getString("models","");
   if(!raw.isEmpty())try{
     JSONArray a=new JSONArray(raw);
     for(int i=0;i<a.length();i++){
       JSONObject o=a.getJSONObject(i);
       String id=o.optString("id","");
       if(eligible(id)&&!GeminiQuotaSnapshot.isExcluded(id))out.add(new Model(id,o.optString("label",id),o.optInt("in",0),o.optInt("out",0),
         GeminiRateState.limits(c,id).rpm>0&&GeminiRateState.limits(c,id).tpm>0&&GeminiRateState.limits(c,id).rpd>0));
     }
   }catch(Exception e){Log.w(TAG,"Bad model cache");}
   if(out.isEmpty()){for(String id:KNOWN_SAFE)out.add(new Model(id,id,0,0,
          GeminiRateState.limits(c,id).rpm>0&&GeminiRateState.limits(c,id).tpm>0&&GeminiRateState.limits(c,id).rpd>0));}
   boolean hasLive=false;for(Model m:out)if(LIVE_DEFAULT.equals(m.id))hasLive=true;
   if(!hasLive)out.add(new Model(LIVE_DEFAULT,"Gemini 3.5 Transcribe Live (WebSocket)",0,0,false));
   out.sort((a,b)->{int z=Integer.compare(priority(a.id),priority(b.id));return z!=0?z:a.id.compareTo(b.id);});
   return out;
 }
 public static void clearCache(Context c){c.getSharedPreferences(PREF,0).edit().remove("models").remove("fetched").apply();}
 public static boolean refreshed(Context c){return c.getSharedPreferences(PREF,0).getLong("fetched",0)>0;}
 public static String lastSync(Context c){
   SharedPreferences p=c.getSharedPreferences(PREF,0);
   long when=p.getLong("fetched",0);
   if(when==0)return "טרם סונכרן מ-Google • שמות ברירת מחדל";
   return "עודכן מול Google • "+new java.text.SimpleDateFormat("dd/MM HH:mm",new Locale("he")).format(new Date(when));
 }
 public static void refresh(Context context,boolean force,Callback callback){
   final Context c=context.getApplicationContext();
   if(!SecretStore.configured(c)){if(callback!=null)callback.complete("יש לשמור מפתח API כדי לעדכן רשימת מודלים");return;}
   long age=System.currentTimeMillis()-c.getSharedPreferences(PREF,0).getLong("fetched",0);
   if(!force&&age>=0&&age<CACHE_MS){if(callback!=null)callback.complete(lastSync(c));return;}
   synchronized(LOCK){if(refreshing){if(callback!=null)callback.complete("רשימת המודלים כבר מתעדכנת");return;}refreshing=true;}
   new Thread(()->{
     String result;
     try{
       JSONArray items=new JSONArray();
       String next="";
       Set<String> seen=new HashSet<>();
       int pages=0;
       do{
         if(++pages>12)throw new IOException("מודלים רבים מדי; בדוק API");
         String address="https://generativelanguage.googleapis.com/v1beta/models?pageSize=100"+
            (next.isEmpty()?"":"&pageToken="+URLEncoder.encode(next,"UTF-8"));
         HttpsURLConnection conn=(HttpsURLConnection)new URL(address).openConnection();
         conn.setConnectTimeout(15000);conn.setReadTimeout(25000);
         conn.setRequestProperty("x-goog-api-key",SecretStore.get(c));
         try{
           int code=conn.getResponseCode();
           if(code!=200)throw new IOException("models.list HTTP "+code);
           JSONObject json=new JSONObject(read(conn.getInputStream(),2000000));
           JSONArray arr=json.optJSONArray("models");
           if(arr!=null)for(int i=0;i<arr.length();i++){
             JSONObject model=arr.optJSONObject(i);if(model==null)continue;
             String id=model.optString("name","").replaceFirst("^models/","");
             if(!eligible(id)||!(isLive(id)?supportsLive(model):generateContent(model))||!seen.add(id))continue;
             JSONObject m=new JSONObject().put("id",id).put("label",model.optString("displayName",id))
               .put("in",model.optInt("inputTokenLimit",0)).put("out",model.optInt("outputTokenLimit",0));
             items.put(m);
           }
           next=json.optString("nextPageToken","");
         }finally{conn.disconnect();}
       }while(!next.isEmpty());
       if(items.length()==0)throw new IOException("Google לא החזירה מודלי Flash מתאימים");
       c.getSharedPreferences(PREF,0).edit().putString("models",items.toString()).putLong("fetched",System.currentTimeMillis()).apply();
       result="רשימת המודלים סונכרנה: "+items.length()+" דגמים";
       Log.i(TAG,"SYNC_SUCCESS models="+items.length());
     }catch(Exception error){
       result="סנכרון נכשל: "+error.getMessage()+"; הרשימה הקודמת נשמרה";
       Log.w(TAG,"models.list unavailable: "+error.getClass().getSimpleName());
     }finally{refreshing=false;}
     if(callback!=null)callback.complete(result);
   },"gemini-models-list").start();
 }
 private static boolean eligible(String m){
   if(!m.startsWith("gemini-")||m.length()>95)return false;
   String s=m.toLowerCase(Locale.US);
   if(isLive(s))return true;
   if(!(s.contains("flash")||"gemini-4-hydrogen".equals(s)))return false;
   if(GeminiQuotaSnapshot.isExcluded(s))return false;
   for(String excluded:new String[]{"embedding","image","tts","live","native-audio","speech","computer","preview","exp","audio-generation","robot","motion","omni"})if(s.contains(excluded))return false;
   return s.matches("[a-z0-9.\\-]+");
 }
 private static boolean supportsLive(JSONObject model){
   JSONArray a=model.optJSONArray("supportedGenerationMethods");if(a==null)a=model.optJSONArray("supportedActions");
   if(a==null)return false;for(int i=0;i<a.length();i++)if(a.optString(i).toLowerCase(Locale.US).contains("bidigeneratecontent"))return true;return false;
 }
 private static boolean generateContent(JSONObject model){
   JSONArray methods=model.optJSONArray("supportedGenerationMethods");
   if(methods==null)methods=model.optJSONArray("supportedActions");
   if(methods==null)return false;
   for(int i=0;i<methods.length();i++)if("generateContent".equals(methods.optString(i)))return true;
   return false;
 }
 public static List<Model> fallbackCandidates(Context c,String selected){
   List<Model> known=current(c);List<Model> out=new ArrayList<>();
   for(Model m:known)if(m.id.equals(selected)&&m.safeFallback){out.add(m);break;}
   for(Model m:known)if(m.safeFallback&&!m.id.equals(selected))out.add(m);
   return out;
 }
 private static String read(InputStream in,int limit)throws IOException{
   try(InputStream input=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){
     byte[] b=new byte[8192];int n;while((n=input.read(b))!=-1){if(out.size()+n>limit)throw new IOException("Response too large");out.write(b,0,n);}
     return new String(out.toByteArray(),StandardCharsets.UTF_8);
   }
 }
}
