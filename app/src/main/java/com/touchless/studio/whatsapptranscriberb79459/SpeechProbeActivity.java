package com.touchless.studio.whatsapptranscriberb79459;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.*;
import android.util.Log;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.*;

/** Developer probe for the Google SpeechRecognizer engine experiment. Started from adb with extras; writes to logcat (WA-Probe) and files/probe-log.txt. */
public class SpeechProbeActivity extends Activity {
 private static final String TAG="WA-Probe";
 private TextView log;
 private final Handler ui=new Handler(Looper.getMainLooper());
 @Override protected void onCreate(Bundle b){
   super.onCreate(b);
   log=new TextView(this);log.setTextSize(12);log.setPadding(24,48,24,24);log.setTextIsSelectable(true);log.setTextDirection(View.TEXT_DIRECTION_LOCALE);
   ScrollView s=new ScrollView(this);s.addView(log);setContentView(s);
   getExternalFilesDir(null);
   run(getIntent());
 }
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);run(i);}
 private void say(String s){
   Log.i(TAG,s);
   ui.post(()->log.append(s+"\n\n"));
   try(FileWriter w=new FileWriter(new File(getExternalFilesDir(null),"probe-log.txt"),true)){w.write(s+"\n");}catch(IOException ignored){}
 }
 private static String[] list(String s,String def){return (s==null||s.trim().isEmpty()?def:s).split(",");}
 private void run(Intent intent){
   final String action=intent.getStringExtra("action")==null?"support":intent.getStringExtra("action");
   final String lang=intent.getStringExtra("lang")==null?"he-IL":intent.getStringExtra("lang");
   say("=== probe "+action+" sdk="+Build.VERSION.SDK_INT+" "+Build.MODEL);
   if("support".equals(action)){
     for(String svc:list(intent.getStringExtra("services"),"default,ondevice,aiai"))GoogleSpeechTranscriber.checkSupport(this,svc,lang,this::say);
     say("onDeviceAvailable="+android.speech.SpeechRecognizer.isOnDeviceRecognitionAvailable(this)+" available="+android.speech.SpeechRecognizer.isRecognitionAvailable(this));
     return;
   }
   if("download".equals(action)){
     String svc=intent.getStringExtra("services")==null?"ondevice":intent.getStringExtra("services");
     android.speech.SpeechRecognizer sr=GoogleSpeechTranscriber.create(this,svc);
     Intent i=new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE,lang);
     try{sr.triggerModelDownload(i);say("triggerModelDownload sent to "+svc+" for "+lang);}catch(Throwable e){say("download failed "+e);}
     ui.postDelayed(sr::destroy,5000);
     return;
   }
   final String[] files=list(intent.getStringExtra("files"),"n1.opus");
   final String[] services=list(intent.getStringExtra("services"),"default");
   final String[] speeds=list(intent.getStringExtra("speeds"),"1");
   final boolean offline=intent.getBooleanExtra("offline",false);
   final boolean segmented=intent.getBooleanExtra("segmented",true);
   final boolean whisper=intent.getBooleanExtra("whisper",false);
   final String[] wspeeds=list(intent.getStringExtra("wspeeds"),"1");
   final boolean google=intent.getBooleanExtra("google",true);
   final String[] paces=list(intent.getStringExtra("paces"),String.valueOf(intent.getFloatExtra("pace",0f)));
   final Intent keepAlive=new Intent(this,SpeechProbeService.class);
   try{startForegroundService(keepAlive);}catch(RuntimeException e){say("keep-alive service not started: "+e);}
   new Thread(()->{
     for(String name:files){
       File wav=null;
       try{
         File src=new File(getExternalFilesDir(null),name.trim());
         File copy=new File(getCacheDir(),"probe-"+src.getName());
         try(InputStream in=new FileInputStream(src);OutputStream out=new FileOutputStream(copy)){byte[] buf=new byte[65536];int n;while((n=in.read(buf))>0)out.write(buf,0,n);}
         try{wav=SharedAudioDecoder.decode(this,Uri.fromFile(copy),m->{});}finally{copy.delete();}
         short[] pcm=GoogleSpeechTranscriber.readWav(wav);
         say("FILE "+name+" seconds="+(pcm.length/16000.0));
         if(whisper)for(String ws:wspeeds){
           float speed=Float.parseFloat(ws.trim());
           long t=SystemClock.elapsedRealtime();
           File input=wav;
           if(Math.abs(speed-1f)>0.01f){input=new File(getCacheDir(),"probe-stretched.wav");GoogleSpeechTranscriber.writeWav(input,TimeStretch.stretch(pcm,speed));}
           WhisperBridge bridge=new WhisperBridge(getApplicationContext());
           try{String text=bridge.transcribe(input.getAbsolutePath(),lang);say("WHISPER "+name+" speed="+speed+" ms="+(SystemClock.elapsedRealtime()-t)+"\nTEXT: "+text.trim());}
           finally{bridge.close();if(input!=wav)input.delete();}
         }
         if(google)for(String svc:services)for(String sp:speeds)for(String pc:paces){
           GoogleSpeechTranscriber.Options o=new GoogleSpeechTranscriber.Options();
           o.language=lang;o.service=svc.trim();o.preferOffline=offline;o.segmented=segmented;o.speed=Float.parseFloat(sp.trim());o.pace=Float.parseFloat(pc.trim());
           GoogleSpeechTranscriber.Result r=GoogleSpeechTranscriber.transcribe(this,pcm,o,null);
           say("GOOGLE "+name+" svc="+o.service+" speed="+o.speed+" pace="+o.pace+" offline="+offline+" seg="+segmented+" "+r.describe()+"\nEVENTS: "+r.events+"\nTEXT: "+r.text);
           SystemClock.sleep(1500);
         }
       }catch(Throwable e){say("FAILED "+name+": "+e);Log.e(TAG,"probe",e);}
       finally{if(wav!=null)wav.delete();}
     }
     stopService(keepAlive);
     say("=== probe finished");
   },"speech-probe").start();
 }
}
