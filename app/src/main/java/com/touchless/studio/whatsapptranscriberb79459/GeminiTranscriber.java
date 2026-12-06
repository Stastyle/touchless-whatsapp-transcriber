package com.touchless.studio.whatsapptranscriberb79459;

import android.content.Context;
import android.util.Base64;
import android.util.Log;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

/** Per-model Gemini transcriber. Catalog is dynamic. Quotas are local guards
 * plus observed 429; true project limits must be confirmed in AI Studio. */
public final class GeminiTranscriber {
 private static final String TAG="WA-Gemini";
 private static final Object LOCK=new Object();
 public interface Status{void update(String s);}
 public static class Result{
   public final String text,model,route;
   public final int attempts;
   Result(String t,String m,int a,String route){text=t;model=m;attempts=a;this.route=route;}
 }
 public static class LimitException extends Exception{
   private static final long serialVersionUID=1L;
   public LimitException(String m){super(m);}
 }
 private static class HttpError extends Exception{
   final int status;final String body,retry;
   HttpError(int code,String body,String retry){super("Gemini HTTP "+code);status=code;this.body=body;this.retry=retry;}
 }
 private GeminiTranscriber(){}
 public static String quota(Context c){return GeminiRateState.quotaInfo(c,GeminiModelCatalog.selected(c));}
 public static String transcribe(Context c,byte[] wav,Status callback)throws Exception{
   return transcribeDetailed(c,wav,callback).text;
 }
 public static Result transcribeDetailed(Context c,byte[] wav,Status callback)throws Exception{
   if(!SecretStore.enabled(c))throw new LimitException("Gemini אינו מופעל");
   if(wav.length>14*1024*1024)throw new LimitException("הקלטה גדולה מדי ל-inline Gemini; השתמש בתמלול המקומי");
   String api=SecretStore.get(c);if(api.isEmpty())throw new LimitException("מפתח Gemini חסר");
   List<String> chosen=GeminiPrioritySettings.get(c);
   List<GeminiModelCatalog.Model> models=GeminiPrioritySettings.candidates(c);
   Log.i(TAG,"PLAN chosen="+chosen+" available="+models.size());
   if(chosen.isEmpty())throw new LimitException("לא נבחרו מודלים בענן");
   if(models.isEmpty())throw new LimitException("המודלים שבחרת לא זמינים כעת ב-API");
   callback.update("סדר הפעולה: "+GeminiPrioritySettings.summary(c));
   if(models.isEmpty())throw new LimitException("לא נמצאו מודלים תואמים");
   // Refresh catalogue on normal app opens. We do not silently update while a request is running.
   GeminiModelCatalog.refresh(c,false,null);
   Exception last=null;int attempts=0;
   StringBuilder trail=new StringBuilder();
   synchronized(LOCK){
     for(GeminiModelCatalog.Model m:models){
       String id=m.id;
       try{
         int estimated=GeminiRateState.estimateTokens(wav.length);
         GeminiRateState.reserve(c,id,estimated);
       }catch(GeminiRateState.Throttled e){
         callback.update("מכסת "+id+" הוגבלה מקומית; בודק מודל אחר");
         last=e;
         Log.i(TAG,"SKIP model="+id+" reason="+e.getMessage());
         if(trail.length()>0)trail.append(" · ");
         trail.append(id).append(": ").append(e.getMessage());
         continue;
       }
       attempts++;
       Log.i(TAG,"REQUEST_START model="+id+" number="+attempts+" chosenPrimary="+chosen.get(0));
       callback.update("מנסה כעת "+id+" • ניסיון "+attempts+" מתוך "+models.size());
       try{
         String transcript=GeminiModelCatalog.isLive(id)?GeminiLiveTranscriber.transcribe(api,id,wav,callback):request(api,id,wav);
         callback.update("הושלם בעזרת "+id);
         if(trail.length()>0)trail.append(" · ");
         trail.append(id).append(": הצליח");
         return new Result(transcript,id,attempts,trail.toString());
       }catch(GeminiLiveTranscriber.LiveException e){
         last=e; if(trail.length()>0)trail.append(" · ");trail.append(id).append(": ").append(e.getMessage());
         Log.w(TAG,"LIVE_FAIL model="+id+" code="+e.code);
         if(e.code==429)GeminiRateState.on429(c,id,429,"",null);else GeminiRateState.unavailable(c,id,60000);
         callback.update(id+" לא זמין; בודק מודל חלופי");continue;
       }catch(HttpError e){
         last=e;
         Log.w(TAG,"REQUEST_FAIL model="+id+" http="+e.status);
         if(trail.length()>0)trail.append(" · ");
         trail.append(id).append(": HTTP ").append(e.status);
         if(e.status==429){
           GeminiRateState.on429(c,id,e.status,e.body,e.retry);
           callback.update(id+" החזיר 429; בודק מודל חלופי");
           continue;
         }
         if(e.status==503||e.status==500||e.status==502||e.status==504){
           GeminiRateState.unavailable(c,id,60000);
           callback.update(id+" לא זמין זמנית; מודל חלופי");
           continue;
         }
         if(e.status==401||e.status==403)throw new LimitException("מפתח Gemini לא מורשה למודל "+id+"; מעבר למקומי");
         if(e.status==400||e.status==404){
           GeminiRateState.unavailable(c,id,12*60*60*1000L);
           callback.update(id+" לא תומך בבקשה; בודק חלופי");
           continue;
         }
         throw e;
       }catch(IOException error){
         last=error;
         Log.w(TAG,"REQUEST_NETWORK_FAIL model="+id+" reason="+error.getClass().getSimpleName());
         if(trail.length()>0)trail.append(" · ");
         trail.append(id).append(": שגיאת תקשורת");
         callback.update("תקלה בחיבור ל-Google; עובר למודל מקומי");
         break;
       }
     }
   }
   Log.w(TAG,"ALL_MODELS_UNAVAILABLE route="+trail);
   throw new LimitException(last==null?"אין מודלים זמינים":"מסלול Gemini נכשל: "+trail);
 }
 private static String request(String key,String model,byte[] wav)throws Exception{
   HttpsURLConnection c=null;
   try{
     String id=URLEncoder.encode(model,"UTF-8").replace("+","%20");
     c=(HttpsURLConnection)new URL("https://generativelanguage.googleapis.com/v1beta/models/"+id+":generateContent").openConnection();
     c.setRequestMethod("POST");c.setDoOutput(true);
     c.setConnectTimeout(20000);c.setReadTimeout(90000);
     c.setRequestProperty("Content-Type","application/json; charset=UTF-8");
     c.setRequestProperty("x-goog-api-key",key);
     JSONObject prompt=new JSONObject().put("text","תמלל במדויק ובמלואו את הדיבור בהקלטה בשפת המקור, במיוחד עברית. השב רק בטקסט של ההקלטה ללא הקדמה או סיכום. אל תוסיף מידע שלא נשמע.");
     JSONObject blob=new JSONObject().put("inline_data",new JSONObject()
        .put("mime_type","audio/wav").put("data",Base64.encodeToString(wav,Base64.NO_WRAP)));
     JSONArray parts=new JSONArray().put(prompt).put(blob);
     JSONObject body=new JSONObject().put("contents",new JSONArray().put(new JSONObject().put("role","user").put("parts",parts)))
       .put("generationConfig",new JSONObject().put("temperature",0.0).put("maxOutputTokens",2048));
     byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);
     c.setFixedLengthStreamingMode(bytes.length);
     try(OutputStream os=c.getOutputStream()){os.write(bytes);}
     int code=c.getResponseCode();
     if(code<200||code>=300){
       String error="";
       try(InputStream in=c.getErrorStream()){if(in!=null)error=read(in,100000);}
       throw new HttpError(code,error,c.getHeaderField("Retry-After"));
     }
     JSONObject response;
     try(InputStream in=c.getInputStream()){response=new JSONObject(read(in,2000000));}
     JSONArray candidates=response.optJSONArray("candidates");
     if(candidates==null||candidates.length()==0)throw new IOException("Gemini לא החזיר תמלול");
     JSONObject candidate=candidates.optJSONObject(0);
     JSONArray outs=candidate.getJSONObject("content").getJSONArray("parts");
     StringBuilder transcript=new StringBuilder();
     for(int i=0;i<outs.length();i++){
       JSONObject p=outs.optJSONObject(i);String t=p==null?"":p.optString("text","");
       if(!t.trim().isEmpty()){if(transcript.length()>0)transcript.append("\n");transcript.append(t.trim());}
     }
     if(transcript.length()==0)throw new IOException("Gemini החזיר תשובה ללא טקסט");
     Log.i(TAG,"OK model="+model+" chars="+transcript.length());
     return transcript.toString();
   }finally{if(c!=null)c.disconnect();}
 }
 private static String read(InputStream in,int limit)throws IOException{
   ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;
   while((n=in.read(b))!=-1){if(out.size()+n>limit)throw new IOException("Gemini response too large");out.write(b,0,n);}
   return new String(out.toByteArray(),StandardCharsets.UTF_8);
 }
}
