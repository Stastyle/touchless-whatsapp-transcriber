package com.touchless.studio.whatsapptranscriberb79459;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.speech.*;
import android.util.Log;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class TranscribeService extends Service {
 static boolean active=false;
 private WindowManager wm;
 private WindowManager.LayoutParams bubbleParams,cardParams;
 private WaveBubble bubble;
 private LinearLayout card;
 private TextView words,subtitle;
 private Handler ui=new Handler(Looper.getMainLooper());
 private MediaProjection projection;
 private AudioRecord recorder;
 private Thread thread;
 private SpeechRecognizer recognizer;
 private ParcelFileDescriptor readPipe,writePipe;
 private OutputStream pcmOut;
 private volatile boolean armed=false,streaming=false;
 private boolean speechActive=false,pendingPermission=false,speechBlocked=false;
 private final ExecutorService whisperThread=Executors.newSingleThreadExecutor();
 private final java.util.concurrent.atomic.AtomicInteger pendingSegments=new java.util.concurrent.atomic.AtomicInteger(0);
 private WhisperBridge whisper;
 private volatile int sessionNumber=0;
 private volatile boolean detectedSound=false;
 private String screenStatus="ממתין להשמעה…";
 private int originalVolume=-1,silenceCount=0;
 private long lastSignal=0,lastResult=0;
 private String accumulated="",interim="";
 private Runnable dismiss=()->hideCard();
 private final String TAG="WA-Transcriber";
 private int accent,ink,muted;
 private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
 private GradientDrawable shape(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
 private TextView label(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(null,1);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
 private LinearLayout.LayoutParams lp(int height,int margin){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,height<0?height:dp(height));p.topMargin=dp(margin);return p;}
 private void add(LinearLayout v,View child,int h,int top){v.addView(child,lp(h,top));}
 private void notifyText(String msg){NotificationManager nm=getSystemService(NotificationManager.class);nm.notify(701,buildNotice(msg));}
 private Notification buildNotice(String content){Intent i=new Intent(this,MainActivity.class);PendingIntent pi=PendingIntent.getActivity(this,101,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);return new Notification.Builder(this,"transcribe").setContentTitle("WhatsApp Transcriber").setContentText(content).setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentIntent(pi).setOngoing(true).build();}
 @Override public void onCreate(){super.onCreate();active=true;accent=getColor(R.color.primary_text);ink=getColor(R.color.on_surface);muted=getColor(R.color.on_surface_variant);NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("transcribe","Internal audio transcription",NotificationManager.IMPORTANCE_LOW));wm=(WindowManager)getSystemService(WINDOW_SERVICE);HebrewModelManager.start(this);}
 @Override public int onStartCommand(Intent intent,int flags,int startId){
   String action=intent==null?"":intent.getAction();
   if("com.touchless.studio.WA_START_CAPTURE".equals(action)){
      pendingPermission=false;
      try{
        startForeground(701,buildNotice("Internal-audio session starting"),ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE|ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        MediaProjectionManager manager=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
        Intent consent=(Intent)intent.getParcelableExtra("projection_data");
        projection=manager.getMediaProjection(intent.getIntExtra("projection_code",Activity.RESULT_CANCELED),consent);
        if(projection==null)throw new IllegalStateException("MediaProjection unavailable");
        MediaProjection current=projection;
        projection.registerCallback(new MediaProjection.Callback(){@Override public void onStop(){ui.post(()->{if(projection==current){Log.i(TAG,"Android revoked MediaProjection");disarm();}});}},ui);
        arm();
      }catch(Exception error){Log.e(TAG,"Capture initialization failed",error);disarm();notifyText("Capture failed: "+error.getClass().getSimpleName());Toast.makeText(this,"Can't capture audio: "+error.getMessage(),Toast.LENGTH_LONG).show();}
   }else if("com.touchless.studio.WA_CANCEL_CAPTURE".equals(action)){
      pendingPermission=false;
      notifyText("Ready • capture cancelled; sharing is OFF");
   }else{
      startForeground(701,buildNotice("Bubble ready • capture is OFF"),ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
      addBubble();
   }
   return START_NOT_STICKY;
 }
 private void requestCapture(){
   if(!HebrewModelManager.isReady(this)){
     HebrewModelManager.start(this);
     String msg=HebrewModelManager.summary(this);
     notifyText(msg);
     Toast.makeText(this,msg,Toast.LENGTH_LONG).show();
     return;
   }
   if(pendingPermission)return;
   pendingPermission=true;
   try{
     Intent intent=new Intent(this,CaptureConsentActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
     startActivity(intent);
     notifyText("Tap Android Start now to enable audio capture");
   }catch(Exception error){
     pendingPermission=false;Log.e(TAG,"Cannot request capture consent",error);
     notifyText("Unable to display capture approval");
   }
 }
 private WindowManager.LayoutParams overlayParams(int width,int height,int x,int y){WindowManager.LayoutParams p=new WindowManager.LayoutParams(width,height,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);p.gravity=Gravity.LEFT|Gravity.TOP;p.x=x;p.y=y;return p;}
 private class WaveBubble extends View {
 Paint paint=new Paint(3);
 WaveBubble(){super(TranscribeService.this);setLayerType(View.LAYER_TYPE_SOFTWARE,null);setElevation(dp(10));setContentDescription("Toggle internal audio transcription");}
 @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);float w=getWidth(),h=getHeight(),cx=w/2,cy=h/2;
 paint.setStyle(Paint.Style.FILL);paint.setColor(getColor(armed?R.color.primary:R.color.surface_highest));canvas.drawCircle(cx,cy,Math.min(w,h)/2-dp(3),paint);
 paint.setColor(getColor(armed?R.color.on_primary:R.color.on_surface_variant));paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(dp(3.2f));
 for(int k=0;k<5;k++){int[] spans={10,19,28,18,10};float x=cx+dp((k-2)*7);canvas.drawLine(x,cy-dp(spans[k]/2f),x,cy+dp(spans[k]/2f),paint);}
 if(armed){paint.setColor(getColor(R.color.item_green));paint.setStyle(Paint.Style.FILL);canvas.drawCircle(w-dp(11),dp(11),dp(6),paint);}}
 }
 private float touchX,touchY; private int initialX,initialY;private boolean dragging;
 private void addBubble(){if(bubble!=null)return;bubble=new WaveBubble();int w=getResources().getDisplayMetrics().widthPixels;bubbleParams=overlayParams(dp(66),dp(66),w-dp(84),dp(190));wm.addView(bubble,bubbleParams);
 bubble.setOnTouchListener((v,e)->{switch(e.getActionMasked()){
 case MotionEvent.ACTION_DOWN:touchX=e.getRawX();touchY=e.getRawY();initialX=bubbleParams.x;initialY=bubbleParams.y;dragging=false;return true;
 case MotionEvent.ACTION_MOVE:int dx=(int)(e.getRawX()-touchX),dy=(int)(e.getRawY()-touchY);
 if(Math.abs(dx)>dp(5)||Math.abs(dy)>dp(5))dragging=true;
 bubbleParams.x=Math.max(dp(2),Math.min(getResources().getDisplayMetrics().widthPixels-dp(66),initialX+dx));
 bubbleParams.y=Math.max(dp(28),Math.min(getResources().getDisplayMetrics().heightPixels-dp(110),initialY+dy));wm.updateViewLayout(bubble,bubbleParams);return true;
 case MotionEvent.ACTION_UP:if(!dragging){if(armed||projection!=null)disarm();else requestCapture();}return true;}
 return false;});
 }
 private int whatsappUid() throws PackageManager.NameNotFoundException {PackageManager pm=getPackageManager();try{return pm.getApplicationInfo("com.whatsapp",0).uid;}catch(PackageManager.NameNotFoundException e){return pm.getApplicationInfo("com.whatsapp.w4b",0).uid;}}
 private void arm(){
 if(projection==null){Toast.makeText(this,"Open Transcriber to approve internal audio capture",Toast.LENGTH_LONG).show();return;}
 try{
 int target=whatsappUid();
 AudioPlaybackCaptureConfiguration config=new AudioPlaybackCaptureConfiguration.Builder(projection)
  .addMatchingUid(target)
  .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
  .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
  .addMatchingUsage(AudioAttributes.USAGE_GAME).build();
 AudioFormat format=new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(16000).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build();
 int min=Math.max(AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT),dp(8000));
 recorder=new AudioRecord.Builder().setAudioFormat(format).setBufferSizeInBytes(Math.max(min,16000)).setAudioPlaybackCaptureConfig(config).build();
 if(recorder.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException("AudioRecord not available");
 recorder.startRecording();
 if(recorder.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Audio capture cannot start");
 armed=true;streaming=true;sessionNumber++;detectedSound=false;screenStatus="ממתין להשמעה…";silenceCount=0;lastSignal=SystemClock.elapsedRealtime();accumulated="";interim="";
 AudioManager a=(AudioManager)getSystemService(AUDIO_SERVICE);originalVolume=a.getStreamVolume(AudioManager.STREAM_MUSIC);a.setStreamVolume(AudioManager.STREAM_MUSIC,0,0);
 bubble.invalidate();pump();notifyText("Active • silent capture • local Whisper");
 try{((android.os.Vibrator)getSystemService(VIBRATOR_SERVICE)).vibrate(35);}catch(Exception ignored){}
 }catch(Exception e){Log.e(TAG,"arm failed",e);disarm();notifyText("Capture unavailable: "+e.getMessage());Toast.makeText(this,"Internal audio unavailable: "+e.getMessage(),Toast.LENGTH_LONG).show();}
 }
 private void pump(){
 final int startedSession=sessionNumber;
 thread=new Thread(()->{
   byte[] buf=new byte[3200];
   ByteArrayOutputStream buffer=new ByteArrayOutputStream(262144);
   long lastDebug=SystemClock.elapsedRealtime();
   long warningAt=lastDebug+12000;
   int segmentPeak=0;
   int lastPeak=0;
   while(streaming&&sessionNumber==startedSession){
     int bytes;
     try{
       AudioRecord capture=recorder;
       if(capture==null)break;
       bytes=capture.read(buf,0,buf.length);
     }catch(Exception e){Log.e(TAG,"Audio read failed",e);break;}
     if(bytes<=0)continue;
     long squareSum=0;int count=0;
     for(int x=0;x+1<bytes;x+=2){
       int sample=(short)(((buf[x+1]&255)<<8)|(buf[x]&255));
       squareSum+=(long)sample*sample;count++;
     }
     int rms=count==0?0:(int)Math.sqrt(squareSum/(double)count);
     segmentPeak=Math.max(rms,segmentPeak);
     lastPeak=Math.max(lastPeak,rms);
     if(rms>150){
       lastSignal=SystemClock.elapsedRealtime();
       if(!detectedSound){
         detectedSound=true;
         ui.post(()->{
           if(!armed||sessionNumber!=startedSession)return;
           screenStatus="שמע מזוהה • מעבד את ההקלטה…";
           showTranscript();
         });
       }
     }
     buffer.write(buf,0,bytes);
     long now=SystemClock.elapsedRealtime();
     if(now-lastDebug>2000){
       Log.i(TAG,"PCM rms_peak_2s="+lastPeak+" total_bytes="+buffer.size()+" active="+armed);
       lastPeak=0;lastDebug=now;
     }
     if(buffer.size()>=16000*2*8){
       byte[] segment=buffer.toByteArray();
       buffer.reset();
       final int strength=segmentPeak;
       segmentPeak=0;
       if(strength>150)submitSegment(segment,startedSession);
     }
     if(now>warningAt&&lastSignal+11000<now){
       warningAt=now+12000;
       ui.post(()->{
         if(!armed||sessionNumber!=startedSession)return;
         notifyText("WhatsApp audio not capturable; system may return silence");
         screenStatus="לא התקבל שמע שניתן לקליטה מ-WhatsApp.";
         showTranscript();
       });
     }
   }
   if(buffer.size()>=32000&&segmentPeak>150&&sessionNumber==startedSession){
     submitSegment(buffer.toByteArray(),startedSession);
   }
 },"whatsapp-audio-capture");
 thread.setDaemon(true);
 thread.start();
 }
 private void submitSegment(byte[] pcm,int session){
   pendingSegments.incrementAndGet();
   ui.post(()->{
     if(sessionNumber!=session)return;
     screenStatus="מתמלל בעברית • ivrit.ai Q8 • קטעים בתור: "+pendingSegments.get();
     showTranscript();
   });
   whisperThread.execute(()->{
     File wav=null;
     try{
       if(whisper==null)whisper=new WhisperBridge(getApplicationContext());
       whisper.load();
       wav=File.createTempFile("wa-transcription-",".wav",getCacheDir());
       writeWav(wav,pcm);
       final String lang=getSharedPreferences("prefs",0).getString("lang","he-IL");
       String result=whisper.transcribe(wav.getAbsolutePath(),lang).trim();
       Log.i(TAG,"Whisper result chars="+result.length());
       if(!result.isEmpty()&& !result.equalsIgnoreCase("[BLANK_AUDIO]")){
         ui.post(()->{
           if(sessionNumber!=session)return;
           accumulated+=(accumulated.length()==0?"":"\n")+result;
           getSharedPreferences("prefs",0).edit().putString("last",accumulated).apply();
           screenStatus="תמלול ivrit.ai הושלם • "+Math.max(0,pendingSegments.get()-1)+" קטעים ממתינים";
           showTranscript();
         });
       }else{
         ui.post(()->{
           if(!armed||sessionNumber!=session)return;
           screenStatus="התקבל שמע אך לא זוהו מילים";
           showTranscript();
         });
       }
     }catch(Throwable error){
       Log.e(TAG,"Local Whisper transcription failed",error);
       ui.post(()->{
         if(!armed||sessionNumber!=session)return;
         screenStatus="מנוע התמלול נכשל: "+error.getClass().getSimpleName();
         showTranscript();
       });
     }finally{
       if(wav!=null)wav.delete();
       pendingSegments.decrementAndGet();
     }
   });
 }
 private static void writeWav(File output,byte[] pcm) throws IOException {
   int size=pcm.length;int rate=16000;
   ByteBuffer header=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
   header.put(new byte[]{'R','I','F','F'});header.putInt(size+36);
   header.put(new byte[]{'W','A','V','E','f','m','t',' '});header.putInt(16);
   header.putShort((short)1);header.putShort((short)1);header.putInt(rate);header.putInt(rate*2);
   header.putShort((short)2);header.putShort((short)16);
   header.put(new byte[]{'d','a','t','a'});header.putInt(size);
   try(FileOutputStream f=new FileOutputStream(output)){
     f.write(header.array());f.write(pcm);
   }
 }
 private void startSpeech(){if(!armed||speechActive||speechBlocked)return;try{
 if(!SpeechRecognizer.isRecognitionAvailable(this)){notifyText("Speech recognition service unavailable");return;}
 speechActive=true;
 ParcelFileDescriptor[] fds=ParcelFileDescriptor.createPipe();readPipe=fds[0];writePipe=fds[1];pcmOut=new ParcelFileDescriptor.AutoCloseOutputStream(writePipe);
 if(recognizer!=null){recognizer.destroy();recognizer=null;}
 recognizer=SpeechRecognizer.createSpeechRecognizer(this,new ComponentName("com.google.android.as","com.google.android.apps.miphone.aiai.app.AiAiSpeechRecognitionService"));
 recognizer.setRecognitionListener(new RecognitionListener(){
 @Override public void onReadyForSpeech(Bundle b){Log.d(TAG,"Recognizer ready");}
 @Override public void onBeginningOfSpeech(){}
 @Override public void onRmsChanged(float v){}
 @Override public void onBufferReceived(byte[] b){}
 @Override public void onEndOfSpeech(){}
 @Override public void onError(int error){Log.w(TAG,"Recognizer error: "+error);if(error==SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS||error==SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED||error==SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE){speechBlocked=true;speechActive=false;closePipes();if(recognizer!=null){recognizer.destroy();recognizer=null;}String msg=error==12?"Hebrew unsupported by speech engine":"Speech engine blocked internal audio";notifyText("Capture ON • "+msg+" • tap bubble to stop");Toast.makeText(TranscribeService.this,msg+"; capture remains active until you tap OFF",Toast.LENGTH_LONG).show();return;}completeSpeech(800);}
 @Override public void onResults(Bundle b){saveResult(b);completeSpeech(250);}
 @Override public void onPartialResults(Bundle b){ArrayList<String> list=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);if(list!=null&&!list.isEmpty()&&!list.get(0).trim().isEmpty()){interim=list.get(0).trim();showTranscript();}}
 @Override public void onEvent(int type,Bundle b){}
 @Override public void onSegmentResults(Bundle b){saveResult(b);}
 @Override public void onEndOfSegmentedSession(){completeSpeech(250);}
 });
 Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
 i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,getSharedPreferences("prefs",0).getString("lang","he-IL"));
 i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true);i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
 i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE,readPipe);
 i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT,1);
 i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE,16000);
 i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING,AudioFormat.ENCODING_PCM_16BIT);
 i.putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION,RecognizerIntent.EXTRA_AUDIO_SOURCE);
 recognizer.startListening(i);
 }catch(Exception e){Log.e(TAG,"Speech input unavailable",e);speechActive=false;closePipes();notifyText("Recognizer cannot accept injected audio: "+e.getMessage());}
 }
 private void saveResult(Bundle b){ArrayList<String> list=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);if(list!=null&&!list.isEmpty()){String s=list.get(0).trim();if(s.length()>0){if(!s.equals(interim)||!accumulated.endsWith(s)){accumulated+=(accumulated.length()==0?"":"\n")+s;}interim="";getSharedPreferences("prefs",0).edit().putString("last",accumulated).apply();showTranscript();}}}
 private void completeSpeech(long delay){speechActive=false;interim="";closePipes();if(recognizer!=null){try{recognizer.destroy();}catch(Exception ignored){}recognizer=null;}
 if(armed)ui.postDelayed(()->{if(armed&&!speechActive)startSpeech();},delay);}
 private void closePipes(){OutputStream out=pcmOut;pcmOut=null;if(out!=null)try{out.close();}catch(IOException ignored){}if(readPipe!=null)try{readPipe.close();}catch(IOException ignored){}if(writePipe!=null)try{writePipe.close();}catch(IOException ignored){}readPipe=null;writePipe=null;}
 private void disarm(){if(!armed&&recorder==null&&projection==null&&!pendingPermission)return;armed=false;streaming=false;speechActive=false;speechBlocked=false;pendingPermission=false;ui.removeCallbacks(dismiss);closePipes();
 if(recognizer!=null){try{recognizer.cancel();recognizer.destroy();}catch(Exception ignored){}recognizer=null;}
 if(recorder!=null){try{recorder.stop();}catch(Exception ignored){}try{recorder.release();}catch(Exception ignored){}recorder=null;}
 AudioManager a=(AudioManager)getSystemService(AUDIO_SERVICE);if(originalVolume>=0){try{if(a.getStreamVolume(AudioManager.STREAM_MUSIC)==0)a.setStreamVolume(AudioManager.STREAM_MUSIC,originalVolume,0);}catch(Exception ignored){}originalVolume=-1;}
 MediaProjection old=projection;projection=null;if(old!=null)try{old.stop();}catch(Exception ignored){}try{startForeground(701,buildNotice("Bubble ready • capture is OFF"),ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);}catch(Exception e){Log.w(TAG,"Could not downgrade foreground type",e);}if(bubble!=null)bubble.invalidate();if(pendingSegments.get()==0&&!detectedSound)hideCard();else{screenStatus="הלכידה הופסקה • משלים תמלול מקומי";showTranscript();}notifyText("Capture OFF • queued audio processing continues locally");
 }
 private void showTranscript(){String text=accumulated+(interim.length()>0?(accumulated.isEmpty()?"":"\n")+interim:"");if(text.trim().isEmpty()&&screenStatus.isEmpty())return;
 if(text.trim().isEmpty())text=screenStatus;
 if(card==null){card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(18),dp(15),dp(18),dp(16));card.setBackground(shape(getColor(R.color.surface),22));card.setElevation(dp(15));
 LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);TextView title=label("TRANSCRIPT",13,accent,true);header.addView(title,new LinearLayout.LayoutParams(0,dp(43),1));
 TextView close=label("×",28,muted,true);close.setGravity(Gravity.CENTER);header.addView(close,new LinearLayout.LayoutParams(dp(48),dp(48)));close.setOnClickListener(v->hideCard());add(card,header,48,0);
 subtitle=label("WhatsApp voice note • internal audio",12,muted,false);add(card,subtitle,-2,0);
 ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setBackground(shape(getColor(R.color.surface_variant),15));
 words=label("",17,ink,false);words.setGravity(Gravity.TOP);words.setTextIsSelectable(false);words.setPadding(dp(14),dp(13),dp(14),dp(13));scroll.addView(words);add(card,scroll,155,12);
 LinearLayout row=new LinearLayout(this);Button copy=new Button(this);copy.setText("Copy text");row.addView(copy,new LinearLayout.LayoutParams(0,dp(51),1));copy.setOnClickListener(v->{String result=accumulated+(interim.length()==0?"":"\n"+interim);((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("WhatsApp transcript",result));Toast.makeText(this,"Transcript copied",Toast.LENGTH_SHORT).show();});
 Button stop=new Button(this);stop.setText("Stop");stop.setBackgroundResource(R.drawable.kit_btn_tonal);row.addView(stop,new LinearLayout.LayoutParams(dp(95),dp(51)));stop.setOnClickListener(v->disarm());add(card,row,51,12);
 int width=Math.min(dp(390),getResources().getDisplayMetrics().widthPixels-dp(24));
 int x=Math.max(dp(8),Math.min(bubbleParams.x,getResources().getDisplayMetrics().widthPixels-width-dp(8)));
 int y=Math.max(dp(56),Math.min(bubbleParams.y+dp(75),getResources().getDisplayMetrics().heightPixels-dp(415)));
 cardParams=overlayParams(width,-2,x,y);try{wm.addView(card,cardParams);}catch(Exception e){Log.e(TAG,"Overlay transcript failed",e);card=null;return;}
 card.setAlpha(0f);card.setScaleX(.94f);card.setScaleY(.94f);card.animate().alpha(1).scaleX(1).scaleY(1).setDuration(210).start();
 }
 if(words!=null)words.setText(text);if(subtitle!=null)subtitle.setText(screenStatus);
 ui.removeCallbacks(dismiss);ui.postDelayed(dismiss,pendingSegments.get()>0?120000:40000);
 }
 private void hideCard(){ui.removeCallbacks(dismiss);if(card!=null){try{wm.removeView(card);}catch(Exception ignored){}card=null;words=null;subtitle=null;}}
 @Override public void onDestroy(){disarm();whisperThread.shutdownNow();if(whisper!=null){try{whisper.close();}catch(Exception ignored){}}if(bubble!=null){try{wm.removeView(bubble);}catch(Exception ignored){}bubble=null;}if(projection!=null){try{projection.stop();}catch(Exception ignored){}projection=null;}active=false;super.onDestroy();}
 @Override public IBinder onBind(Intent i){return null;}
}
