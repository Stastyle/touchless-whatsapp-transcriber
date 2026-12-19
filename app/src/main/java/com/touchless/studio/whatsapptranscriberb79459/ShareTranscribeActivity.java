package com.touchless.studio.whatsapptranscriberb79459;
import android.app.*;
import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.security.MessageDigest;
import android.os.SystemClock;
import android.Manifest;
import android.content.pm.PackageManager;
import android.speech.SpeechRecognizer;

/** Instant share target. User shares a WhatsApp audio note; no MediaProjection required. */
public class ShareTranscribeActivity extends Activity {
 private int ink,muted,accent,white;
 private TextView status,result,source,copyButton,elapsed;
 private ProgressBar progress;
 private final Handler ui=new Handler(Looper.getMainLooper());
 private volatile boolean processing=false;
 private long startedAt=0;private int voiceSeconds=0;
 private int activeStage=0;
 private static final int MIC=61;
 private boolean micAsked=false;
 private volatile boolean livePartial=false;
 private final Runnable tick=new Runnable(){@Override public void run(){
   if(!processing||isFinishing())return;
   int secs=(int)((SystemClock.elapsedRealtime()-startedAt)/1000);
   if(elapsed!=null)elapsed.setText("זמן עיבוד: "+clock(secs)+(voiceSeconds>0?"  •  אורך ההקלטה: "+clock(voiceSeconds):""));
   if(activeStage==2&&secs>12&&transcript.isEmpty()&&!livePartial&&result!=null){
      result.setText((engineUsed.startsWith("Gemini")?"מתמלל בעזרת Google Gemini":engineUsed.startsWith("Google")?"מתמלל בעזרת מזהה הדיבור של Google":"מעבד דיבור בעברית בעזרת ivrit.ai")+"\n\nהעיבוד נמשך, ויכול לקחת זמן לפי אורך ההודעה והמנוע הנבחר.\n\nזמן שחלף: "+clock(secs));
   }
   ui.postDelayed(this,1000);
 }};
 private final AtomicInteger generation=new AtomicInteger(0);
 private volatile String transcript="";
 private volatile String engineUsed="";
 private volatile String fallbackReason="";
 private volatile String runningEngine="";
 private static String clock(int seconds){return String.format(java.util.Locale.US,"%02d:%02d",seconds/60,seconds%60);}
 private int dp(float a){return (int)(getResources().getDisplayMetrics().density*a+.5f);}
 private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 private TextView label(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);if(bold)t.setTypeface(null,1);return t;}
 private LinearLayout.LayoutParams lp(int height,int margin){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,height<0?height:dp(height));p.topMargin=dp(margin);return p;}
 private void add(LinearLayout l,View v,int h,int m){l.addView(v,lp(h,m));}
 @Override public void onCreate(Bundle b){
   super.onCreate(b);
   getWindow().setBackgroundDrawableResource(android.R.color.transparent);
   getWindow().addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
   WindowManager.LayoutParams attrs=getWindow().getAttributes();attrs.dimAmount=.37f;attrs.width=WindowManager.LayoutParams.MATCH_PARENT;attrs.height=WindowManager.LayoutParams.WRAP_CONTENT;attrs.gravity=Gravity.CENTER;getWindow().setAttributes(attrs);
   ink=getColor(R.color.on_surface);muted=getColor(R.color.on_surface_variant);accent=getColor(R.color.primary_text);white=getColor(R.color.surface);
   FrameLayout root=new FrameLayout(this);root.setPadding(dp(14),dp(12),dp(14),dp(12));
   root.setBackgroundColor(android.graphics.Color.TRANSPARENT);
   LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(21),dp(19),dp(21),dp(20));card.setBackground(shape(white,26));card.setElevation(dp(12));
   root.addView(card,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER));setContentView(root);
   LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
   ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.ic_launcher_foreground);icon.setBackground(shape(accent,14));header.addView(icon,new LinearLayout.LayoutParams(dp(51),dp(51)));
   LinearLayout heads=new LinearLayout(this);heads.setOrientation(1);heads.setPadding(dp(12),0,0,0);heads.addView(label("VOICE NOTE",12,accent,true));heads.addView(label("התמלול שלך",23,ink,true));header.addView(heads,new LinearLayout.LayoutParams(0,-2,1));
   TextView x=label("×",30,muted,true);x.setGravity(Gravity.CENTER);header.addView(x,new LinearLayout.LayoutParams(dp(42),dp(48)));x.setOnClickListener(v->finish());add(card,header,55,0);
   source=label("מייבא הודעה קולית...",13,muted,false);add(card,source,-2,10);
   progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);add(card,progress,7,11);
   status=label("שלב 1/3 • קורא את הודעת השמע",16,accent,true);add(card,status,48,10);
   elapsed=label("זמן עיבוד: 00:00",14,muted,false);add(card,elapsed,28,2);
   ScrollView scroll=new ScrollView(this);scroll.setBackground(shape(getColor(R.color.surface_variant),17));result=label("התמלול יופיע כאן, ללא מעבר למסך נוסף.",17,ink,false);
   result.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);result.setGravity(Gravity.TOP|Gravity.RIGHT);result.setPadding(dp(15),dp(15),dp(15),dp(15));result.setTextIsSelectable(true);
   scroll.addView(result);add(card,scroll,185,10);
   LinearLayout buttons=new LinearLayout(this);buttons.setGravity(Gravity.CENTER_VERTICAL);
   TextView copy=label("העתק תמלול",16,getColor(R.color.on_primary),true);copy.setGravity(Gravity.CENTER);copy.setBackground(shape(accent,16));copy.setPadding(dp(10),0,dp(10),0);
   buttons.addView(copy,new LinearLayout.LayoutParams(0,dp(53),1));copy.setOnClickListener(v->{if(transcript.isEmpty()){Toast.makeText(this,"עדיין אין תמלול",Toast.LENGTH_SHORT).show();return;}((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("תמלול הודעה קולית",transcript));Toast.makeText(this,"התמלול הועתק",Toast.LENGTH_SHORT).show();});
   TextView done=label("חזרה לוואטסאפ",14,accent,true);done.setGravity(Gravity.CENTER);done.setBackground(shape(getColor(R.color.surface_variant),15));
   LinearLayout.LayoutParams d=new LinearLayout.LayoutParams(dp(129),dp(53));d.leftMargin=dp(8);buttons.addView(done,d);done.setOnClickListener(v->finish());add(card,buttons,53,16);
   add(card,label("שיתוף קובץ אינו מצריך הרשאת הקלטת מסך. תמלול מקומי נשאר במכשיר; Gemini ומזהה הדיבור של Google שולחים את הקובץ ל-Google רק כשמפעילים אותם בהגדרות.",12,muted,false),-2,15);
   start(getIntent());
 }
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);start(i);}
 private Uri audio(Intent intent) {
   if(intent==null)return null;
   if(Intent.ACTION_VIEW.equals(intent.getAction()))return intent.getData();
   if(Intent.ACTION_SEND.equals(intent.getAction())){
     Object extra=intent.getParcelableExtra(Intent.EXTRA_STREAM);
     if(extra instanceof Uri)return (Uri)extra;
   }
   ClipData clip=intent.getClipData();
   return clip!=null&&clip.getItemCount()>0?clip.getItemAt(0).getUri():null;
 }
 private static String joinReason(String a,String b){return a==null||a.isEmpty()?b:a+" • "+b;}
 private void setStatus(String text){runOnUiThread(()->{if(!isFinishing()&&status!=null)status.setText(text);});}
 private void nextStage(int stage,String text){
   final String engine=runningEngine;
   runOnUiThread(()->{if(isFinishing())return;activeStage=stage;status.setText("שלב "+stage+"/3 • "+text);
     if(stage==2&&result!=null&&transcript.isEmpty())result.setText("מתבצע תמלול עם "+(engine.isEmpty()?"ivrit.ai המקומי":engine)+".\nהמודל שנוסה כעת והסיבה להחלפה יוצגו למעלה.");
   });
 }
 private void setDuration(File wav) {
   voiceSeconds=(int)Math.round(Math.max(0,wav.length()-44)/32000.0);
   runOnUiThread(()->{if(!isFinishing()&&source!=null)source.setText("הודעה קולית • "+clock(voiceSeconds)+" • "+(GoogleSpeechSettings.enabled(this)?"מתחיל: Google Speech":SecretStore.enabled(this)?"מתחיל: "+GeminiPrioritySettings.primary(this):"ivrit.ai Large v3 Turbo Q8"));});
 }
 private static String fingerprint(File file)throws Exception {
   MessageDigest digest=MessageDigest.getInstance("SHA-256");
   try(FileInputStream in=new FileInputStream(file)){byte[] buf=new byte[32768];int n;while((n=in.read(buf))!=-1){if(n>0)digest.update(buf,0,n);}}
   StringBuilder hex=new StringBuilder();
   for(byte b:digest.digest())hex.append(String.format(java.util.Locale.US,"%02x",b&255));
   return hex.toString();
 }
 private void finishResult(String text){
   runOnUiThread(()->{if(isFinishing())return;
     transcript=text;processing=false;ui.removeCallbacks(tick);
     progress.setIndeterminate(false);progress.setProgress(100);
     result.setText(text);
     if(source!=null)source.setText("מנוע בפועל: "+(engineUsed.isEmpty()?"לא ידוע":engineUsed)+(fallbackReason.isEmpty()?"":" • "+fallbackReason));
     activeStage=3;status.setText("שלב 3/3 • התמלול הושלם");
     if(elapsed!=null)elapsed.setText("הושלם לאחר "+clock((int)((SystemClock.elapsedRealtime()-startedAt)/1000))+" • אפשר להעתיק");
   });
 }
 private void failure(String message){
   runOnUiThread(()->{if(isFinishing())return;processing=false;ui.removeCallbacks(tick);
     progress.setIndeterminate(false);progress.setProgress(0);
     status.setText("לא הצלחתי לתמלל");result.setText(message);
     if(elapsed!=null)elapsed.setText("העיבוד נעצר לאחר "+clock((int)((SystemClock.elapsedRealtime()-startedAt)/1000)));
   });
 }
 private void start(Intent intent) {
   final Uri u=audio(intent);final int ticket=generation.incrementAndGet();
   processing=true;startedAt=SystemClock.elapsedRealtime();voiceSeconds=0;activeStage=1;transcript="";engineUsed="";fallbackReason="";runningEngine="";livePartial=false;
   progress.setIndeterminate(true);if(elapsed!=null)elapsed.setText("זמן עיבוד: 00:00");
   if(result!=null)result.setText("מאתר וממיר את הודעת השמע…");
   ui.removeCallbacks(tick);ui.post(tick);
   if(u==null){failure("לא התקבל קובץ שמע. שתף הודעה קולית דרך אפשרות השיתוף של WhatsApp.");return;}
   final boolean google=GoogleSpeechSettings.enabled(this);
   final boolean mic=checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
   if(google&&!mic&&!micAsked){
     micAsked=true;
     status.setText("נדרשת הרשאת מיקרופון");
     result.setText("מזהה הדיבור של Google דורש הרשאת מיקרופון, גם כשמתמללים קובץ ולא מקליטים. האפליקציה לא מקליטה דבר: היא רק מעבירה ל-Google את ההודעה ששיתפת.\n\nאשרו את ההרשאה בחלון שנפתח.");
     requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);
     return;
   }
   if(google&&mic){try{SpeechEngineService.start(this);}catch(RuntimeException e){android.util.Log.w("WA-Share","speech service not started: "+e);}}
   source.setText(google?"מנוע: Google Speech":SecretStore.enabled(this)?"מודל ראשון: "+GeminiPrioritySettings.primary(this):"מודל מקומי • ivrit.ai Q8");
   if(google)engineUsed="Google Speech";
   else if(SecretStore.enabled(this))engineUsed="Gemini • "+GeminiPrioritySettings.primary(this);
   nextStage(1,"מפענח קובץ Opus");
   new Thread(()->{
     File wav=null;
     try{
       wav=SharedAudioDecoder.decode(this,u,msg->{if(ticket==generation.get())setStatus("שלב 1/3 • "+msg);});
       setDuration(wav);
       String hash=fingerprint(wav);
       String storedHash=getSharedPreferences("prefs",0).getString("last_share_hash","");
       String storedText=getSharedPreferences("prefs",0).getString("last_share","");
       if(!google&&!SecretStore.enabled(this)&&hash.equals(storedHash)&&!storedText.trim().isEmpty()){
         engineUsed=getSharedPreferences("prefs",0).getString("last_share_engine","תמלול קודם");
         android.util.Log.i("WA-Share","CACHE_HIT reused previously transcribed file");
         if(ticket==generation.get())finishResult(storedText);
         return;
       }
       String text=null;
       if(ticket!=generation.get())return;
       if(google){
         try{
           if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)
             throw new IOException(GoogleSpeechTranscriber.message(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS));
           runningEngine="מזהה הדיבור של Google";
           nextStage(2,"Google • מתמלל");
           text=GoogleSpeechTranscriber.transcribe(this,wav,getSharedPreferences("prefs",0).getString("lang","he-IL"),partial->{
             if(ticket!=generation.get())return;
             livePartial=true;
             runOnUiThread(()->{if(!isFinishing()&&result!=null&&transcript.isEmpty())result.setText(partial);});
           });
           android.util.Log.i("WA-Share","GOOGLE_SPEECH chars="+text.length());
         }catch(Exception error){
           String why=error.getMessage()==null?"מזהה הדיבור של Google נכשל":error.getMessage();
           android.util.Log.w("WA-Share","Google speech failed: "+error.getClass().getSimpleName()+" "+why);
           if(!GoogleSpeechSettings.fallback(this))throw new IOException(why);
           fallbackReason="Google: "+why;
           livePartial=false;text=null;
         }
       }
       if((text==null||text.trim().isEmpty())&&SecretStore.enabled(this)){
         try{
           runningEngine="מודלי Gemini לפי סדר הבחירה";
           nextStage(2,google?"Google נכשל, ממשיך עם Gemini":"Gemini • ממתין לתמלול");
           File file=wav;
           byte[] bytes=readLimited(file,14*1024*1024);
           GeminiTranscriber.Result response=GeminiTranscriber.transcribeDetailed(this,bytes,this::setStatus);
           text=response.text;
           engineUsed="Gemini • "+response.model;
           if(response.route!=null&&!response.route.isEmpty()&&!response.route.equals(response.model+": הצליח"))fallbackReason=joinReason(fallbackReason,response.route);
           android.util.Log.i("WA-Share","CLOUD_TRANSCRIPTION_ENGINE model="+response.model+" route="+response.route);
         }catch(Exception error){
           android.util.Log.w("WA-Share","Gemini unavailable, local fallback: "+error.getClass().getSimpleName());
           fallbackReason=joinReason(fallbackReason,"Gemini: "+(error.getMessage()==null?"מסלול Gemini לא זמין":error.getMessage()));
           text=null;
         }
       }
       if(text==null||text.trim().isEmpty()){
         if(!HebrewModelManager.isReady(this))throw new IOException((fallbackReason.isEmpty()?"":fallbackReason+"\n\n")+"מודל ivrit.ai אינו מותקן. פתח את האפליקציה להתקנה חד-פעמית.");
         engineUsed="ivrit.ai Whisper Large v3 Turbo Q8";
         runningEngine="ivrit.ai המקומי";
         nextStage(2,(fallbackReason.isEmpty()?"":"נפילה • ")+"ivrit.ai Large v3 Turbo Q8 • מעבד שמע");
         WhisperBridge bridge=new WhisperBridge(getApplicationContext());
         try{text=bridge.transcribe(wav.getAbsolutePath(),getSharedPreferences("prefs",0).getString("lang","he-IL"));}
         finally{bridge.close();}
       }
       if(text==null||text.trim().isEmpty())throw new IOException("לא זוהו מילים בהודעה");
       if(ticket==generation.get()){
         getSharedPreferences("prefs",0).edit().putString("last_share",text.trim()).putString("last_share_hash",hash).putString("last_share_engine",engineUsed).apply();
         finishResult(text.trim());
       }
     }catch(Throwable e){
       android.util.Log.e("WA-Share","Share transcription error",e);
       if(ticket==generation.get())failure(e.getMessage()==null?"אירעה שגיאה בפענוח הקלטה":e.getMessage());
     }finally{if(wav!=null)wav.delete();if(google)SpeechEngineService.stop(this);}
   },"share-transcription").start();
 }
 @Override public void onRequestPermissionsResult(int r,String[] permissions,int[] results){
   super.onRequestPermissionsResult(r,permissions,results);
   if(r==MIC&&!isFinishing())start(getIntent());
 }
 @Override protected void onDestroy(){processing=false;ui.removeCallbacks(tick);generation.incrementAndGet();super.onDestroy();}
 private static byte[] readLimited(File file,int max)throws IOException {
   if(file.length()>max)throw new IOException("קובץ גדול מכמות ה-inline המוגדרת");
   try(FileInputStream in=new FileInputStream(file);ByteArrayOutputStream out=new ByteArrayOutputStream()){
     byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){if(out.size()+n>max)throw new IOException("קובץ גדול מדי");out.write(b,0,n);}return out.toByteArray();
   }
 }
}
