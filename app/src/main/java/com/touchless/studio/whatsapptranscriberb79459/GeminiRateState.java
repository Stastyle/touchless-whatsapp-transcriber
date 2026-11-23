package com.touchless.studio.whatsapptranscriberb79459;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import org.json.*;
import java.text.*;
import java.util.*;

/** Local per-model safety throttling. Google project quotas are NOT exposed by models.list.
 * User can enter AI Studio RPM/TPM/RPD; server QuotaFailure updates the local cap. */
public final class GeminiRateState {
 public static final int DEFAULT_RPM=0,DEFAULT_TPM=0,DEFAULT_RPD=0; // unknown quota = blocked, not guessed
 public static final String SNAPSHOT_DATE=GeminiQuotaSnapshot.SOURCE_DATE;
 private static final String PREF="gemini_rate_v2";
 private static final String TAG="WA-Rate";
 private GeminiRateState(){}
 public static class Limits {
   public final int rpm,tpm,rpd;
   public final boolean configured,learned;
   Limits(int rpm,int tpm,int rpd,boolean configured,boolean learned){
     this.rpm=rpm;this.tpm=tpm;this.rpd=rpd;this.configured=configured;this.learned=learned;
   }
 }
 public static class Throttled extends Exception {
   Throttled(String reason){super(reason);}
 }
 private static String key(String id){return id.replaceAll("[^a-zA-Z0-9_.-]","_");}
 private static SharedPreferences p(Context c){return c.getSharedPreferences(PREF,0);}
 public static String pacificDay(){
   SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
   f.setTimeZone(TimeZone.getTimeZone("America/Los_Angeles"));
   return f.format(new Date());
 }
 private static long pacificNextMidnight(){
   Calendar x=Calendar.getInstance(TimeZone.getTimeZone("America/Los_Angeles"));
   x.add(Calendar.DAY_OF_MONTH,1);x.set(Calendar.HOUR_OF_DAY,0);x.set(Calendar.MINUTE,0);x.set(Calendar.SECOND,0);x.set(Calendar.MILLISECOND,0);
   return x.getTimeInMillis();
 }
 public static synchronized Limits limits(Context c,String model){
   SharedPreferences s=p(c);String k=key(model);
   boolean cfg=s.getBoolean(k+"_custom",false),learned=s.getBoolean(k+"_learned",false);
   GeminiQuotaSnapshot.Quota screenshot=GeminiQuotaSnapshot.forModel(model);
   int rpm=s.getInt(k+"_rpm",screenshot!=null?screenshot.rpm:DEFAULT_RPM);
   int rpd=s.getInt(k+"_rpd",screenshot!=null?screenshot.rpd:DEFAULT_RPD);
   int tpm=s.getInt(k+"_tpm",screenshot!=null?screenshot.tpm:DEFAULT_TPM);
   int autoRPM=s.getInt(k+"_observed_rpm",Integer.MAX_VALUE);
   int autoRPD=s.getInt(k+"_observed_rpd",Integer.MAX_VALUE);
   int autoTPM=s.getInt(k+"_observed_tpm",Integer.MAX_VALUE);
   return new Limits(Math.max(0,Math.min(rpm,autoRPM)),Math.max(0,Math.min(tpm,autoTPM)),
     Math.max(0,Math.min(rpd,autoRPD)),cfg,learned);
 }
 public static synchronized void configure(Context c,String model,int rpm,int tpm,int rpd){
   if((rpm==0&&tpm==0&&rpd==0)?false:(rpm<1||rpm>30000||tpm<1000||tpm>100000000||rpd<1||rpd>1000000))throw new IllegalArgumentException("מגבלות לא חוקיות");
   String k=key(model);
   p(c).edit().putInt(k+"_rpm",rpm).putInt(k+"_tpm",tpm).putInt(k+"_rpd",rpd).putBoolean(k+"_custom",true).apply();
 }
 public static synchronized int usedToday(Context c,String model){
   SharedPreferences s=p(c);String k=key(model);
   return pacificDay().equals(s.getString(k+"_day",""))?s.getInt(k+"_count",0):0;
 }
 public static synchronized String quotaInfo(Context c,String model){
   Limits l=limits(c,model);
   String provenance=l.configured?" · מכסה אישית שהוזנה":GeminiQuotaSnapshot.forModel(model)!=null?
     " · לפי צילום AI Studio "+SNAPSHOT_DATE:l.learned?" · הותאם בעקבות 429":" · מכסה לא ידועה (חסום עד להגדרה)";
   if(l.rpm==0||l.tpm==0||l.rpd==0)provenance+=" · לא ישלח בקשות";
   return "RPM "+l.rpm+" · TPM "+l.tpm+" · RPD "+usedToday(c,model)+"/"+l.rpd+provenance;
 }
 public static synchronized void reserve(Context c,String model,int estimatedTokens)throws Throttled{
   long now=System.currentTimeMillis();String k=key(model);
   SharedPreferences s=p(c);Limits limits=limits(c,model);
   if(limits.rpm==0||limits.tpm==0||limits.rpd==0)throw new Throttled("אין מכסה חינמית מאומתת למודל "+model);
   long cd=s.getLong(k+"_cooldown",0);
   if(cd>now)throw new Throttled("קירור מודל "+model+" לעוד "+Math.max(1,(cd-now)/1000)+" שניות");
   String today=pacificDay();int day=today.equals(s.getString(k+"_day",""))?s.getInt(k+"_count",0):0;
   if(day>=limits.rpd)throw new Throttled("מגבלת RPD מקומית למודל "+model);
   JSONArray events;
   try{events=new JSONArray(s.getString(k+"_minute","[]"));}catch(Exception e){events=new JSONArray();}
   JSONArray keep=new JSONArray();int rpm=0,tpm=0;
   for(int i=0;i<events.length();i++){
     JSONObject e=events.optJSONObject(i);
     if(e!=null&&now-e.optLong("time")<60000&&e.optLong("time")<=now){
       keep.put(e);rpm++;tpm+=e.optInt("tokens");
     }
   }
   if(rpm>=limits.rpm)throw new Throttled("מגבלת RPM מקומית למודל "+model);
   if(tpm+estimatedTokens>limits.tpm)throw new Throttled("מגבלת TPM משוערת למודל "+model);
   try{keep.put(new JSONObject().put("time",now).put("tokens",estimatedTokens));}catch(org.json.JSONException error){throw new Throttled("שגיאה בהכנת בקרת קצב");}
   s.edit().putString(k+"_minute",keep.toString()).putString(k+"_day",today).putInt(k+"_count",day+1).apply();
 }
 /** Correct a local safe limit using Google structured quota details (if available). */
 public static synchronized void on429(Context c,String model,int status,String json,String retryHeader){
   String k=key(model);long retryMs=60000L;
   if(retryHeader!=null)try{retryMs=Math.max(retryMs,1000L*Long.parseLong(retryHeader.trim()));}catch(Exception ignored){}
   SharedPreferences s=p(c);SharedPreferences.Editor e=s.edit();
   boolean daily=false,learned=false;
   try{
     JSONObject err=new JSONObject(json).optJSONObject("error");
     if(err!=null){
       JSONArray details=err.optJSONArray("details");
       if(details!=null)for(int i=0;i<details.length();i++){
         JSONObject info=details.optJSONObject(i);if(info==null)continue;
         String hint=info.optString("retryDelay","");
         if(hint.matches("[0-9]+(\\.[0-9]+)?s"))retryMs=Math.max(retryMs,(long)(1000*Double.parseDouble(hint.substring(0,hint.length()-1))));
         JSONArray violations=info.optJSONArray("violations");
         if(violations==null)violations=info.optJSONArray("quotaFailures");
         if(violations==null)continue;
         for(int j=0;j<violations.length();j++){
           JSONObject v=violations.optJSONObject(j);if(v==null)continue;
           String s0=(v.optString("quotaId","")+" "+v.optString("quotaMetric","")+" "+v.optString("subject","")+" "+v.optString("description","")).toLowerCase(Locale.US);
           int value=0;try{value=(int)Math.round(Double.parseDouble(v.optString("quotaValue","0")));}catch(Exception ignored){}
           if(s0.contains("day")||s0.contains("rpd")){daily=true;if(value>0){e.putInt(k+"_observed_rpd",value);learned=true;}}
           else if(s0.contains("token")||s0.contains("tpm")){if(value>=1000){e.putInt(k+"_observed_tpm",value);learned=true;}}
           else if(s0.contains("minute")||s0.contains("rpm")){if(value>0){e.putInt(k+"_observed_rpm",value);learned=true;}}
         }
       }
       String message=err.optString("message","").toLowerCase(Locale.US);
       if(message.contains("per day")||message.contains("perday")||message.contains("per-day"))daily=true;
     }
   }catch(Exception ignored){}
   long until=System.currentTimeMillis()+Math.min(3600000L,retryMs+3000L);
   if(daily)until=Math.max(until,pacificNextMidnight());
   e.putLong(k+"_cooldown",until);
   if(learned)e.putBoolean(k+"_learned",true);
   e.apply();
   Log.w(TAG,"429 model="+model+" daily="+daily+" cooldownSeconds="+((until-System.currentTimeMillis())/1000));
 }
 public static synchronized void unavailable(Context c,String model,long millis){
   String k=key(model);p(c).edit().putLong(k+"_cooldown",System.currentTimeMillis()+millis).apply();
 }
 public static int estimateTokens(int wavBytes){
   // Conservative audio tokens per second + prompt + output budget. Not authoritative.
   int durationSecs=Math.max(1,(wavBytes-44)/32000);
   return (int)Math.min(Integer.MAX_VALUE,2500L+durationSecs*60L);
 }
}
