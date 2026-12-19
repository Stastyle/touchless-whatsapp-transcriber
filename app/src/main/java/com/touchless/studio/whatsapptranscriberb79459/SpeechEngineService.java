package com.touchless.studio.whatsapptranscriberb79459;

import android.app.*;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;

/**
 * Microphone-type foreground service held while the Google speech engine transcribes a shared note. Android only
 * lets the recognizer read audio while the app is visible or holds such a service, so the transcription keeps
 * going when the user switches back to WhatsApp. It must be started while ShareTranscribeActivity is in front.
 */
public class SpeechEngineService extends Service {
 private static final String CHANNEL="google_speech";

 public static void start(Context c){c.startForegroundService(new Intent(c,SpeechEngineService.class));}
 public static void stop(Context c){c.stopService(new Intent(c,SpeechEngineService.class));}

 @Override public void onCreate(){
   super.onCreate();
   getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CHANNEL,"תמלול עם Google",NotificationManager.IMPORTANCE_LOW));
 }
 @Override public int onStartCommand(Intent i,int flags,int id){
   Notification n=new Notification.Builder(this,CHANNEL).setContentTitle("WhatsApp Transcriber").setContentText("מתמלל הודעה קולית עם Google")
     .setSmallIcon(android.R.drawable.ic_btn_speak_now).setOngoing(true).build();
   startForeground(702,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
   return START_NOT_STICKY;
 }
 @Override public IBinder onBind(Intent i){return null;}
}
