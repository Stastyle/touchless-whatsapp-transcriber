package com.touchless.studio.whatsapptranscriberb79459;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.media.AudioFormat;
import android.os.*;
import android.speech.*;
import android.util.Log;
import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Feeds decoded PCM (16 kHz mono 16-bit) to Android's SpeechRecognizer through EXTRA_AUDIO_SOURCE (API 33+). No API key. */
public final class GoogleSpeechTranscriber {
 private static final String TAG="WA-GoogleSR";
 public static final int RATE=16000;
 private GoogleSpeechTranscriber(){}

 public static final class Options {
   public String language="he-IL";
   /** default = the system recognizer, ondevice = createOnDeviceSpeechRecognizer, aiai = Android System Intelligence. */
   public String service="default";
   public boolean preferOffline=false;
   public boolean segmented=true;
   public float speed=1f;
   /** 0 = write as fast as the pipe takes it; otherwise a multiple of real time. */
   public float pace=0f;
 }
 public static final class Result {
   public String text="";
   public final List<String> segments=new ArrayList<>();
   public final List<String> events=new ArrayList<>();
   public int error=0;
   public long millis,audioMillis,stretchMillis,firstResultMillis=-1;
   public boolean beganSpeech;
   public int rmsEvents;
   public String describe(){return "error="+error+(error!=0?"("+errorName(error)+")":"")+" ms="+millis+" audioMs="+audioMillis+" stretchMs="+stretchMillis+" firstResultMs="+firstResultMillis+" segments="+segments.size()+" rms="+rmsEvents+" began="+beganSpeech+" chars="+text.length();}
 }
 public interface Progress { void update(String message); }

 public static String errorName(int e){
   switch(e){
     case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:return "NETWORK_TIMEOUT";
     case SpeechRecognizer.ERROR_NETWORK:return "NETWORK";
     case SpeechRecognizer.ERROR_AUDIO:return "AUDIO";
     case SpeechRecognizer.ERROR_SERVER:return "SERVER";
     case SpeechRecognizer.ERROR_CLIENT:return "CLIENT";
     case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:return "SPEECH_TIMEOUT";
     case SpeechRecognizer.ERROR_NO_MATCH:return "NO_MATCH";
     case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:return "BUSY";
     case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:return "INSUFFICIENT_PERMISSIONS";
     case SpeechRecognizer.ERROR_TOO_MANY_REQUESTS:return "TOO_MANY_REQUESTS";
     case SpeechRecognizer.ERROR_SERVER_DISCONNECTED:return "SERVER_DISCONNECTED";
     case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:return "LANGUAGE_NOT_SUPPORTED";
     case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:return "LANGUAGE_UNAVAILABLE";
     case SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT:return "CANNOT_CHECK_SUPPORT";
     case SpeechRecognizer.ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS:return "CANNOT_LISTEN_TO_DOWNLOAD_EVENTS";
     default:return "E"+e;
   }
 }

 /** Must be called on the main thread. */
 public static SpeechRecognizer create(Context c,String service){
   if("ondevice".equals(service))return SpeechRecognizer.createOnDeviceSpeechRecognizer(c);
   if("aiai".equals(service))return SpeechRecognizer.createSpeechRecognizer(c,new ComponentName("com.google.android.as","com.google.android.apps.miphone.aiai.app.AiAiSpeechRecognitionService"));
   return SpeechRecognizer.createSpeechRecognizer(c);
 }

 /** Reads a 44-byte-header PCM WAV written by SharedAudioDecoder. */
 public static short[] readWav(File wav)throws IOException{
   int bytes=(int)Math.max(0,wav.length()-44);
   short[] pcm=new short[bytes/2];
   try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(wav)))){
     in.skipBytes(44);
     for(int i=0;i<pcm.length;i++){int lo=in.read(),hi=in.read();if(hi<0)break;pcm[i]=(short)((hi<<8)|lo);}
   }
   return pcm;
 }

 /** Writes 16 kHz mono 16-bit PCM as a WAV file (the format WhisperBridge reads). */
 public static void writeWav(File wav,short[] pcm)throws IOException{
   java.nio.ByteBuffer b=java.nio.ByteBuffer.allocate(44+pcm.length*2).order(java.nio.ByteOrder.LITTLE_ENDIAN);
   b.put(new byte[]{'R','I','F','F'});b.putInt(36+pcm.length*2);
   b.put(new byte[]{'W','A','V','E','f','m','t',' '});b.putInt(16);
   b.putShort((short)1);b.putShort((short)1);b.putInt(RATE);b.putInt(RATE*2);b.putShort((short)2);b.putShort((short)16);
   b.put(new byte[]{'d','a','t','a'});b.putInt(pcm.length*2);
   for(short s:pcm)b.putShort(s);
   try(FileOutputStream out=new FileOutputStream(wav)){out.write(b.array());}
 }

 /** Blocking call for a worker thread. */
 public static Result transcribe(Context context,short[] pcm,Options o,Progress progress)throws Exception{
   if(Looper.myLooper()==Looper.getMainLooper())throw new IllegalStateException("call from a worker thread");
   if(Build.VERSION.SDK_INT<33)throw new IOException("מזהה הדיבור של Google מקבל קובץ רק מ-Android 13");
   final Context app=context.getApplicationContext();
   final Result r=new Result();
   final long t0=SystemClock.elapsedRealtime();
   final short[] audio=TimeStretch.stretch(pcm,o.speed);
   r.stretchMillis=SystemClock.elapsedRealtime()-t0;
   r.audioMillis=audio.length*1000L/RATE;
   final ParcelFileDescriptor[] pipe=ParcelFileDescriptor.createPipe();
   final CountDownLatch done=new CountDownLatch(1);
   final Handler main=new Handler(Looper.getMainLooper());
   final SpeechRecognizer[] holder=new SpeechRecognizer[1];
   final long[] started=new long[1];
   final StringBuilder partial=new StringBuilder();
   main.post(()->{
     try{
       SpeechRecognizer sr=create(app,o.service);holder[0]=sr;
       sr.setRecognitionListener(new RecognitionListener(){
         void ev(String s){long ms=SystemClock.elapsedRealtime()-started[0];synchronized(r){r.events.add(ms+"ms "+s);}Log.i(TAG,ms+"ms "+s);}
         @Override public void onReadyForSpeech(Bundle b){ev("ready");}
         @Override public void onBeginningOfSpeech(){r.beganSpeech=true;ev("begin");}
         @Override public void onRmsChanged(float v){r.rmsEvents++;}
         @Override public void onBufferReceived(byte[] b){}
         @Override public void onEndOfSpeech(){ev("endOfSpeech");}
         @Override public void onError(int e){ev("error "+errorName(e));r.error=e;done.countDown();}
         @Override public void onResults(Bundle b){String s=first(b);ev("results \""+s+"\"");if(!s.isEmpty())add(s);done.countDown();}
         @Override public void onPartialResults(Bundle b){String s=first(b);if(!s.isEmpty()){if(!s.contentEquals(partial))ev("partial \""+s+"\"");partial.setLength(0);partial.append(s);if(r.firstResultMillis<0)r.firstResultMillis=SystemClock.elapsedRealtime()-started[0];if(progress!=null)progress.update(s);}}
         @Override public void onSegmentResults(Bundle b){String s=first(b);ev("segment \""+s+"\"");if(!s.isEmpty())add(s);}
         @Override public void onEndOfSegmentedSession(){ev("endOfSegmentedSession");done.countDown();}
         @Override public void onEvent(int type,Bundle b){ev("event "+type);}
         void add(String s){synchronized(r){r.segments.add(s);if(r.firstResultMillis<0)r.firstResultMillis=SystemClock.elapsedRealtime()-started[0];}if(progress!=null)progress.update(join(r.segments));}
       });
       Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
       i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
       i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,o.language);
       i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true);
       i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,o.preferOffline);
       i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE,app.getPackageName());
       i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE,pipe[0]);
       i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT,1);
       i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE,RATE);
       i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING,AudioFormat.ENCODING_PCM_16BIT);
       if(o.segmented)i.putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION,RecognizerIntent.EXTRA_AUDIO_SOURCE);
       started[0]=SystemClock.elapsedRealtime();
       sr.startListening(i);
       Log.i(TAG,"START service="+o.service+" lang="+o.language+" offline="+o.preferOffline+" segmented="+o.segmented+" speed="+o.speed+" audioMs="+r.audioMillis);
     }catch(Throwable e){Log.e(TAG,"start failed",e);r.error=-1;r.events.add("start failed: "+e);done.countDown();}
   });
   Thread writer=new Thread(()->{
     try(OutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])){
       byte[] buf=new byte[3200];int pos=0;long w0=SystemClock.elapsedRealtime();
       short[] tail=new short[RATE];
       int total=audio.length+tail.length;
       while(pos<total){
         int n=Math.min(buf.length/2,total-pos);
         for(int k=0;k<n;k++){short s=pos+k<audio.length?audio[pos+k]:0;buf[2*k]=(byte)s;buf[2*k+1]=(byte)(s>>8);}
         out.write(buf,0,n*2);pos+=n;
         if(o.pace>0){long due=(long)(pos*1000L/RATE/o.pace);long wait=due-(SystemClock.elapsedRealtime()-w0);if(wait>0)SystemClock.sleep(wait);}
       }
       Log.i(TAG,"WRITER_DONE in "+(SystemClock.elapsedRealtime()-w0)+"ms");
       synchronized(r){r.events.add("writer done after "+(SystemClock.elapsedRealtime()-w0)+"ms");}
     }catch(IOException e){Log.w(TAG,"writer stopped: "+e.getMessage());synchronized(r){r.events.add("writer stopped: "+e.getMessage());}}
   },"google-sr-writer");
   writer.start();
   long limit=r.audioMillis*3+45000;
   boolean finished=done.await(limit,TimeUnit.MILLISECONDS);
   r.millis=SystemClock.elapsedRealtime()-t0;
   if(!finished){r.events.add("timeout after "+limit+"ms");if(r.error==0)r.error=-2;}
   final CountDownLatch closed=new CountDownLatch(1);
   main.post(()->{try{if(holder[0]!=null){holder[0].cancel();holder[0].destroy();}}catch(Throwable ignored){}closed.countDown();});
   closed.await(3,TimeUnit.SECONDS);
   try{pipe[0].close();}catch(IOException ignored){}
   writer.interrupt();
   synchronized(r){r.text=join(r.segments);if(r.text.isEmpty()&&partial.length()>0){r.text=partial.toString();r.events.add("used last partial");}}
   Log.i(TAG,"DONE "+r.describe());
   return r;
 }

 private static String first(Bundle b){
   if(b==null)return "";
   ArrayList<String> list=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
   return list!=null&&!list.isEmpty()&&list.get(0)!=null?list.get(0).trim():"";
 }
 private static String join(List<String> parts){StringBuilder s=new StringBuilder();for(String p:parts){if(p==null||p.trim().isEmpty())continue;if(s.length()>0)s.append(' ');s.append(p.trim());}return s.toString();}

 /** Asks the recognizer which languages it supports (API 33+). Must be called on the main thread; the answer arrives on the main thread. */
 public static void checkSupport(Context c,String service,String language,Progress out){
   if(Build.VERSION.SDK_INT<33){out.update(service+": API<33");return;}
   SpeechRecognizer sr;
   try{sr=create(c,service);}catch(Throwable e){out.update(service+": create failed "+e);return;}
   Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
   i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,language);
   i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
   try{
     sr.checkRecognitionSupport(i,c.getMainExecutor(),new RecognitionSupportCallback(){
       @Override public void onSupportResult(RecognitionSupport s){
         out.update(service+": installed="+s.getInstalledOnDeviceLanguages()+" pending="+s.getPendingOnDeviceLanguages()+" supportedOnDevice="+s.getSupportedOnDeviceLanguages()+" online="+s.getOnlineLanguages());
         sr.destroy();
       }
       @Override public void onError(int e){out.update(service+": support error "+errorName(e));sr.destroy();}
     });
   }catch(Throwable e){out.update(service+": check failed "+e);sr.destroy();}
 }
}
