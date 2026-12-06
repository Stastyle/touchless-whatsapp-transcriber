package com.touchless.studio.whatsapptranscriberb79459;
import android.util.Base64;
import android.os.SystemClock;
import okhttp3.*;
import okio.ByteString;
import org.json.*;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.*;

public final class GeminiLiveTranscriber {
 private static final String ENDPOINT="https://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent";
 private static final OkHttpClient CLIENT=new OkHttpClient.Builder().connectTimeout(20,TimeUnit.SECONDS).readTimeout(0,TimeUnit.SECONDS).pingInterval(20,TimeUnit.SECONDS).build();
 public static final class LiveException extends IOException {
   final int code;
   LiveException(int c,String m){super(m);code=c;}
 }
 private static JSONObject obj(String k,Object v)throws JSONException{return new JSONObject().put(k,v);}
 private static void send(WebSocket ws,JSONObject o)throws LiveException{if(!ws.send(o.toString()))throw new LiveException(0,"Live: שליחת נתונים נכשלה");}
 private static final class Session extends WebSocketListener{
   final CountDownLatch ready=new CountDownLatch(1);
   final BlockingQueue<String> finals=new LinkedBlockingQueue<>();
   volatile LiveException error;
   volatile boolean acknowledged=false;
   final String model;
   Session(String m){model=m;}
   void fail(int code,String reason){if(error==null)error=new LiveException(code,reason);ready.countDown();finals.offer("");}
   @Override public void onOpen(WebSocket ws,Response response){
     try{
       JSONObject setup=obj("model","models/"+model)
         .put("generationConfig",obj("responseModalities",new JSONArray().put("TEXT")))
         .put("inputAudioTranscription",obj("languageCodes",new JSONArray()).put("mode","VERBATIM"))
         .put("realtimeInputConfig",obj("automaticActivityDetection",obj("disabled",true)));
       send(ws,obj("setup",setup));
     }catch(Exception e){fail(0,"Live: הגדרת חיבור נכשלה");ws.cancel();}
   }
   @Override public void onMessage(WebSocket ws,ByteString msg){onMessage(ws,msg.utf8());}
   @Override public void onMessage(WebSocket ws,String msg){
     try{
       JSONObject root=new JSONObject(msg);
       if(root.has("setupComplete")){acknowledged=true;ready.countDown();}
       JSONObject err=root.optJSONObject("error");
       if(err!=null){int c=err.optInt("code",0);fail(c,"Live API error "+c);return;}
       JSONObject server=root.optJSONObject("serverContent");if(server==null)return;
       JSONObject t=server.optJSONObject("inputTranscription");
       if(t!=null)finals.offer(t.optString("text",""));
     }catch(Exception e){fail(0,"Live: תשובה לא תקינה");}
   }
   @Override public void onFailure(WebSocket ws,Throwable t,Response r){int code=r==null?0:r.code();fail(code,"Live: שגיאת חיבור "+(code==0?t.getClass().getSimpleName():code));}
   @Override public void onClosing(WebSocket ws,int code,String reason){fail(code,"Live: החיבור נסגר "+code);ws.close(code,null);}
   @Override public void onClosed(WebSocket ws,int code,String reason){fail(code,"Live: החיבור נסגר "+code);}
   void check()throws LiveException{if(error!=null)throw error;}
 }
 private static int[] pcm(byte[] wav)throws LiveException{
   if(wav.length<44)throw new LiveException(0,"Live: WAV לא תקין");
   ByteBuffer b=ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
   if(b.getInt(0)!=0x46464952||b.getInt(8)!=0x45564157)throw new LiveException(0,"Live: WAV לא תקין");
   boolean fmt=false;int start=-1,end=-1;
   for(int i=12;i+8<=wav.length;){
     int type=b.getInt(i),size=b.getInt(i+4);if(size<0||size>wav.length-i-8)break;
     int pos=i+8;
     if(type==0x20746d66&&size>=16)fmt=b.getShort(pos)==1&&b.getShort(pos+2)==1&&b.getInt(pos+4)==16000&&b.getShort(pos+14)==16;
     if(type==0x61746164){start=pos;end=pos+(size&~1);break;}
     i=pos+size+(size&1);
   }
   if(!fmt||start<0||end<=start)throw new LiveException(0,"Live: דרוש PCM 16kHz mono");
   return new int[]{start,end};
 }
 private static int boundary(byte[] wav,int start,int end){
   int hard=Math.min(end,start+30*32000);if(hard==end)return end;
   int best=hard;long lowest=Long.MAX_VALUE;
   for(int p=hard-5*32000;p<=hard-3200;p+=3200){
     long sum=0;for(int k=p;k<p+3200;k+=2){int v=(short)((wav[k]&255)|(wav[k+1]<<8));sum+=Math.abs(v);}
     if(sum<lowest){lowest=sum;best=p+1600;}
   }
   return best;
 }
 public static String transcribe(String key,String model,byte[] wav,GeminiTranscriber.Status status)throws LiveException{
   int[] range=pcm(wav);Session s=new Session(model);WebSocket ws=null;
   try{
     HttpUrl url=HttpUrl.parse(ENDPOINT).newBuilder().addQueryParameter("key",key).build();
     ws=CLIENT.newWebSocket(new Request.Builder().url(url).build(),s);
     status.update("Live API • מתחבר ל-Google");
     if(!s.ready.await(20,TimeUnit.SECONDS))throw new LiveException(0,"Live: פג זמן ההתחברות");
     s.check();if(!s.acknowledged)throw new LiveException(0,"Live: החיבור לא אושר");
     StringBuilder transcript=new StringBuilder();int offset=range[0],total=range[1]-offset;
     while(offset<range[1]){
       int end=boundary(wav,offset,range[1]);
       s.check();send(ws,obj("realtimeInput",obj("activityStart",new JSONObject())));
       for(int i=offset;i<end;i+=3200){
         s.check();int n=Math.min(3200,end-i);
         send(ws,obj("realtimeInput",obj("audio",obj("mimeType","audio/pcm;rate=16000").put("data",Base64.encodeToString(wav,i,n,Base64.NO_WRAP)))));
         if((i-offset)%32000==0)status.update("Live API • "+Math.min(100,(i-range[0])*100/total)+"%");
         SystemClock.sleep(25);
         long deadline=SystemClock.elapsedRealtime()+15000;
         while(ws.queueSize()>256000){s.check();if(SystemClock.elapsedRealtime()>deadline)throw new LiveException(0,"Live: upload timeout");SystemClock.sleep(25);}
       }
       send(ws,obj("realtimeInput",obj("activityEnd",new JSONObject())));
       String text=s.finals.poll(35,TimeUnit.SECONDS);s.check();
       if(text==null||text.trim().isEmpty())throw new LiveException(0,"Live: לא התקבל תמלול סופי");
       if(transcript.length()>0)transcript.append(' ');transcript.append(text.trim());
       offset=end;
     }
     status.update("Live API • 100%");
     return transcript.toString();
   }catch(LiveException e){throw e;}
   catch(InterruptedException e){Thread.currentThread().interrupt();throw new LiveException(0,"Live: הופסק");}
   catch(Exception e){throw new LiveException(0,"Live: "+e.getClass().getSimpleName());}
   finally{if(ws!=null)ws.cancel();}
 }
}
