package com.touchless.studio.whatsapptranscriberb79459;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;

/** Microphone-type foreground service that keeps the speech probe alive (not frozen, mic op allowed) while the probe activity is in the background. */
public class SpeechProbeService extends Service {
 @Override public void onCreate(){super.onCreate();getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("probe","Speech engine test",NotificationManager.IMPORTANCE_LOW));}
 @Override public int onStartCommand(Intent i,int flags,int id){
   Notification n=new Notification.Builder(this,"probe").setContentTitle("WhatsApp Transcriber").setContentText("Speech engine test running").setSmallIcon(android.R.drawable.ic_btn_speak_now).setOngoing(true).build();
   startForeground(702,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
   return START_NOT_STICKY;
 }
 @Override public IBinder onBind(Intent i){return null;}
}
