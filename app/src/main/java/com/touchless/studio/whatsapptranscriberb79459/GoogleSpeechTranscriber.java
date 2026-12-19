package com.touchless.studio.whatsapptranscriberb79459;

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

/**
 * Transcribes a decoded voice note with Android's SpeechRecognizer (Google's recognizer, the one behind Gboard)
 * by feeding 16 kHz mono PCM through EXTRA_AUDIO_SOURCE (API 33+). No API key. There is no offline Hebrew
 * pack, so the audio goes to Google's servers. The recognizer needs RECORD_AUDIO even for a file, and while
 * the app is in the background it needs a microphone foreground service (SpeechEngineService).
 */
public final class GoogleSpeechTranscriber {
 private static final String TAG="WA-GoogleSR";
 private static final int RATE=16000;
 /** Feed speed as a multiple of real time. Written unpaced, the recognizer's ~8 s input buffer overflows on
  *  notes of 15 s and more; 8-10x was reliable on the test notes, above 12x failed at random with NETWORK. */
 private static final float PACE=8f;
 private GoogleSpeechTranscriber(){}

 public interface Progress { void update(String text); }

 public static final class SpeechException extends IOException {
   private static final long serialVersionUID=1L;
   public final int code;
   SpeechException(int code){super(message(code));this.code=code;}
 }

 public static boolean supported(){return Build.VERSION.SDK_INT>=33;}

 /** Hebrew message for the user. -2 is our own timeout. */
 public static String message(int code){
   switch(code){
     case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:return "חסרה הרשאת מיקרופון. מזהה הדיבור של Google דורש אותה גם לתמלול קובץ. אפשר לאשר אותה בהגדרות האפליקציה.";
     case SpeechRecognizer.ERROR_NETWORK:
     case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
     case SpeechRecognizer.ERROR_SERVER:
     case SpeechRecognizer.ERROR_SERVER_DISCONNECTED:return "אין חיבור לשרת של Google. בדקו את החיבור לאינטרנט ונסו שוב.";
     case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:
     case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:return "מזהה הדיבור של Google לא זמין כרגע לעברית. הוא עובד רק עם חיבור לאינטרנט.";
     case SpeechRecognizer.ERROR_NO_MATCH:
     case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:return "Google לא זיהה דיבור בהודעה.";
     case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
     case SpeechRecognizer.ERROR_TOO_MANY_REQUESTS:return "מזהה הדיבור של Google עסוק. נסו שוב בעוד רגע.";
     case -2:return "Google לא החזיר תמלול בזמן.";
     default:return "מזהה הדיבור של Google נכשל (קוד "+code+").";
   }
 }

 private static boolean retryable(int code){
   return code==SpeechRecognizer.ERROR_NETWORK||code==SpeechRecognizer.ERROR_NETWORK_TIMEOUT||code==SpeechRecognizer.ERROR_SERVER
     ||code==SpeechRecognizer.ERROR_SERVER_DISCONNECTED||code==SpeechRecognizer.ERROR_RECOGNIZER_BUSY;
 }

 /** Blocking call for a worker thread. wav is the 44-byte-header PCM file written by SharedAudioDecoder. */
 public static String transcribe(Context context,File wav,String language,Progress progress)throws Exception{
   if(Looper.myLooper()==Looper.getMainLooper())throw new IllegalStateException("call from a worker thread");
   if(!supported())throw new IOException("מזהה הדיבור של Google מקבל קובץ רק מ-Android 13 ומעלה.");
   short[] pcm=readWav(wav);
   try{return once(context,pcm,language,progress);}
   catch(SpeechException e){
     if(!retryable(e.code))throw e;
     Log.w(TAG,"retrying after "+e.code);
     SystemClock.sleep(1500);
     return once(context,pcm,language,progress);
   }
 }

 private static short[] readWav(File wav)throws IOException{
   int bytes=(int)Math.max(0,wav.length()-44);
   short[] pcm=new short[bytes/2];
   try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(wav)))){
     in.skipBytes(44);
     for(int i=0;i<pcm.length;i++){int lo=in.read(),hi=in.read();if(hi<0)break;pcm[i]=(short)((hi<<8)|lo);}
   }
   return pcm;
 }

 private static String once(Context context,short[] audio,String language,Progress progress)throws Exception{
   final Context app=context.getApplicationContext();
   final long t0=SystemClock.elapsedRealtime();
   final long audioMillis=audio.length*1000L/RATE;
   final ParcelFileDescriptor[] pipe=ParcelFileDescriptor.createPipe();
   final CountDownLatch done=new CountDownLatch(1);
   final Handler main=new Handler(Looper.getMainLooper());
   final SpeechRecognizer[] holder=new SpeechRecognizer[1];
   final List<String> segments=new ArrayList<>();
   final StringBuilder partial=new StringBuilder();
   final int[] error={0};
   main.post(()->{
     try{
       SpeechRecognizer sr=SpeechRecognizer.createSpeechRecognizer(app);holder[0]=sr;
       sr.setRecognitionListener(new RecognitionListener(){
         @Override public void onReadyForSpeech(Bundle b){}
         @Override public void onBeginningOfSpeech(){}
         @Override public void onRmsChanged(float v){}
         @Override public void onBufferReceived(byte[] b){}
         @Override public void onEndOfSpeech(){}
         @Override public void onError(int e){Log.w(TAG,"error "+e);error[0]=e;done.countDown();}
         @Override public void onResults(Bundle b){add(first(b));done.countDown();}
         @Override public void onPartialResults(Bundle b){
           String s=first(b);if(s.isEmpty())return;
           String shown;
           synchronized(segments){partial.setLength(0);partial.append(s);shown=join(segments,s);}
           if(progress!=null)progress.update(shown);
         }
         @Override public void onSegmentResults(Bundle b){add(first(b));}
         @Override public void onEndOfSegmentedSession(){done.countDown();}
         @Override public void onEvent(int type,Bundle b){}
         void add(String s){
           if(s.isEmpty())return;
           String shown;
           synchronized(segments){segments.add(s);partial.setLength(0);shown=join(segments,"");}
           if(progress!=null)progress.update(shown);
         }
       });
       Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
       i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
       i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,language);
       i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true);
       i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE,app.getPackageName());
       i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE,pipe[0]);
       i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT,1);
       i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE,RATE);
       i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING,AudioFormat.ENCODING_PCM_16BIT);
       // Long notes come back as several segments instead of stopping at the first pause.
       i.putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION,RecognizerIntent.EXTRA_AUDIO_SOURCE);
       sr.startListening(i);
     }catch(Throwable e){Log.e(TAG,"start failed",e);error[0]=SpeechRecognizer.ERROR_CLIENT;done.countDown();}
   });
   Thread writer=new Thread(()->{
     try(OutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])){
       byte[] buf=new byte[3200];int pos=0;long w0=SystemClock.elapsedRealtime();
       // One second of trailing silence lets the recognizer close the last segment.
       int total=audio.length+RATE;
       while(pos<total){
         int n=Math.min(buf.length/2,total-pos);
         for(int k=0;k<n;k++){short s=pos+k<audio.length?audio[pos+k]:0;buf[2*k]=(byte)s;buf[2*k+1]=(byte)(s>>8);}
         out.write(buf,0,n*2);pos+=n;
         long wait=(long)(pos*1000L/RATE/PACE)-(SystemClock.elapsedRealtime()-w0);
         if(wait>0)SystemClock.sleep(wait);
       }
     }catch(IOException e){Log.w(TAG,"writer stopped: "+e.getMessage());}
   },"google-sr-writer");
   writer.start();
   boolean finished=done.await(audioMillis*3+45000,TimeUnit.MILLISECONDS);
   final CountDownLatch closed=new CountDownLatch(1);
   main.post(()->{try{if(holder[0]!=null){holder[0].cancel();holder[0].destroy();}}catch(Throwable ignored){}closed.countDown();});
   closed.await(3,TimeUnit.SECONDS);
   try{pipe[0].close();}catch(IOException ignored){}
   writer.interrupt();
   String text;
   synchronized(segments){text=join(segments,partial.toString());}
   int code=!finished?-2:error[0];
   Log.i(TAG,"DONE error="+code+" ms="+(SystemClock.elapsedRealtime()-t0)+" audioMs="+audioMillis+" segments="+segments.size()+" chars="+text.length());
   // A trailing NO_MATCH after real segments only means the last stretch was silence.
   if(code==SpeechRecognizer.ERROR_NO_MATCH&&!text.isEmpty())code=0;
   if(code!=0)throw new SpeechException(code);
   if(text.isEmpty())throw new SpeechException(SpeechRecognizer.ERROR_NO_MATCH);
   return text;
 }

 private static String first(Bundle b){
   if(b==null)return "";
   ArrayList<String> list=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
   return list!=null&&!list.isEmpty()&&list.get(0)!=null?list.get(0).trim():"";
 }
 private static String join(List<String> parts,String tail){
   StringBuilder s=new StringBuilder();
   for(String p:parts){if(s.length()>0)s.append(' ');s.append(p);}
   if(tail!=null&&!tail.trim().isEmpty()){if(s.length()>0)s.append(' ');s.append(tail.trim());}
   return s.toString();
 }
}
