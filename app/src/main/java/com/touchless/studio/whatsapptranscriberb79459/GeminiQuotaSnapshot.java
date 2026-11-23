package com.touchless.studio.whatsapptranscriberb79459;

import java.util.*;

/** User-provided screenshot of the selected project's Google AI Studio rate-limit page,
 * dated 2026-11-22. These are project-specific limits, NOT universal Gemini quotas.
 * models.list never includes account/project quotas. */
public final class GeminiQuotaSnapshot {
 public static final String SOURCE_DATE="22/11/2026";
 public static final class Quota {
   public final int rpm,tpm,rpd;
   public final String name;
   Quota(String name,int rpm,int tpm,int rpd){this.name=name;this.rpm=rpm;this.tpm=tpm;this.rpd=rpd;}
   public boolean enabled(){return rpm>0&&tpm>0&&rpd>0;}
 }
 private static final Map<String,Quota> MAP=new LinkedHashMap<>();
 private GeminiQuotaSnapshot(){}
 private static void add(String model,int rpm,int tpm,int rpd){
   MAP.put(normalize(model),new Quota(model,rpm,tpm,rpd));
 }
 private static String normalize(String model){return model.toLowerCase(Locale.US).replaceAll("[^a-z0-9]","");}
 static {
   // Screenshot: no free quota.
   add("gemini-2-flash",0,0,0);
   add("gemini-2-flash-lite",0,0,0);
   add("gemini-2.5-pro",0,0,0);
   add("gemini-3.1-pro",0,0,0);
   add("gemini-4-argon",0,0,0);
   add("gemini-4-carbon",0,0,0);
   add("gemini-4-neon",0,0,0);
   // Screenshot: enabled project-level free quotas, columns RPM / TPM / RPD.
   add("gemini-2.5-flash",5,250000,20);
   add("gemini-2.5-flash-lite",10,250000,20);
   add("gemini-3-flash",5,250000,20);
   add("gemini-3.1-flash-lite",15,250000,500);
   add("gemini-3.5-flash-lite",15,250000,500);
   add("gemini-3.6-flash",5,250000,20);
   add("gemini-3.8-flash",5,250000,20);
   add("gemini-4-hydrogen",5,250000,20);
 }
 public static Quota forModel(String modelId){
   if(modelId==null)return null;
   // Exact canonical id only. Never assume a preview, experimental or revision id
   // shares the rate limits of a GA model.
   return MAP.get(normalize(modelId));
 }
 public static boolean isExcluded(String model){Quota q=forModel(model);return q!=null&&!q.enabled();}
 public static boolean isVerifiedFree(String model){Quota q=forModel(model);return q!=null&&q.enabled();}
}
