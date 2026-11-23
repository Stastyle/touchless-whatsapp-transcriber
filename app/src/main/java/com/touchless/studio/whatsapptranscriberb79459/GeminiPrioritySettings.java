package com.touchless.studio.whatsapptranscriberb79459;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import org.json.JSONArray;
import java.util.*;

/** Explicit ordered, enabled Gemini models. The UI model list is the only writer.
 * No Spinner callback or models.list refresh is allowed to alter this plan. */
public final class GeminiPrioritySettings {
 private static final String PREF="gemini_priority_v1";
 private static final String KEY="selected_order";
 private static final String TAG="WA-Priority";
 private static final List<String> DEFAULT=Arrays.asList(
   "gemini-3.5-flash-lite",
   "gemini-3.1-flash-lite",
   "gemini-2.5-flash-lite"
 );
 private GeminiPrioritySettings(){}
 public static synchronized List<String> get(Context context){
   SharedPreferences p=context.getSharedPreferences(PREF,0);
   if(!p.contains(KEY))return new ArrayList<>(DEFAULT);
   List<String> result=new ArrayList<>();
   try{
     JSONArray a=new JSONArray(p.getString(KEY,"[]"));
     for(int i=0;i<a.length();i++){
       String id=a.optString(i,"");
       if(allowedId(id)&&!result.contains(id))result.add(id);
     }
   }catch(Exception ignored){}
   return result;
 }
 public static synchronized void save(Context context,List<String> selected){
   ArrayList<String> verified=new ArrayList<>();
   for(String id:selected){
     if(allowedId(id)&&!verified.contains(id))verified.add(id);
   }
   JSONArray array=new JSONArray();
   for(String id:verified)array.put(id);
   context.getSharedPreferences(PREF,0).edit().putString(KEY,array.toString()).commit();
   if(!verified.isEmpty())GeminiModelCatalog.select(context,verified.get(0));
   Log.i(TAG,"ORDER_SAVED "+verified);
 }
 private static boolean allowedId(String id){
   return id!=null&&id.matches("gemini-[a-z0-9.\\-]{1,90}");
 }
 public static String primary(Context c){
   List<String> a=get(c);
   return a.isEmpty()?"":a.get(0);
 }
 public static String summary(Context c){
   List<String> a=get(c);
   if(a.isEmpty())return "לא נבחר מודל Gemini • שימוש במודל המקומי";
   StringBuilder out=new StringBuilder();
   for(int i=0;i<a.size();i++){
     if(i>0)out.append("  →  ");
     out.append(i+1).append(". ").append(a.get(i).replace("gemini-","Gemini "));
   }
   out.append("  →  ivrit.ai");
   return out.toString();
 }
 /** Exactly the user's selected sequence; never append implicit fallback models. */
 public static List<GeminiModelCatalog.Model> candidates(Context c){
   List<String> desired=get(c);
   List<GeminiModelCatalog.Model> available=GeminiModelCatalog.current(c);
   List<GeminiModelCatalog.Model> plan=new ArrayList<>();
   for(String id:desired){
     for(GeminiModelCatalog.Model model:available){
       if(model.id.equals(id)){
         plan.add(model);
         break;
       }
     }
   }
   return plan;
 }
}