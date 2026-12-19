package com.touchless.studio.whatsapptranscriberb79459;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public class MainActivity extends Activity {
 private static final int OVERLAY=51,MIC=52,GOOGLE_MIC=53;
 Switch enableGoogle;
 int ink,muted,primary; TextView state,modelStatus,geminiSync,geminiQuotaInfo;
 LinearLayout geminiOrderRows;
 TextView geminiOrderSummary;
 EditText rpmInput,tpmInput,rpdInput;
 String quotaEditorModel="gemini-3.5-flash-lite";
 java.util.List<GeminiModelCatalog.Model> modelChoices=new java.util.ArrayList<>();
 ProgressBar modelProgress; android.os.Handler modelUi=new android.os.Handler(android.os.Looper.getMainLooper());
 int d(float n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}
 GradientDrawable bg(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(d(radius));return g;}
 TextView t(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(null,1);return v;}
 LinearLayout.LayoutParams lp(int h,int top){LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(-1,h<0?h:d(h));a.topMargin=d(top);return a;}
 void add(LinearLayout layout,View v,int h,int margin){layout.addView(v,lp(h,margin));}
 @Override public void onCreate(Bundle b){
 super.onCreate(b);
 HebrewModelManager.start(this);

 ink=getColor(R.color.on_surface);muted=getColor(R.color.on_surface_variant);primary=getColor(R.color.primary_text);
 ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(getColor(R.color.background));
 LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(d(24),d(28),d(24),d(32));scroll.addView(root);setContentView(scroll);
 LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
 ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.ic_launcher_foreground);icon.setBackground(bg(primary,20));top.addView(icon,new LinearLayout.LayoutParams(d(74),d(74)));
 LinearLayout headers=new LinearLayout(this);headers.setOrientation(1);headers.setPadding(d(17),0,0,0);
 headers.addView(t("VOICE NOTE",12,primary,true));headers.addView(t("Transcriber",29,ink,true));top.addView(headers);add(root,top,80,0);
 add(root,t("Tap once. Play a note. Read it.",16,muted,false),-2,18);
 LinearLayout hero=new LinearLayout(this);hero.setPadding(d(20),d(22),d(20),d(22));hero.setOrientation(1);hero.setBackgroundResource(R.drawable.kit_hero);add(root,hero,-2,24);
 add(hero,t("שיתוף מהיר • בלי הרשאות לכידת מסך",12,getColor(R.color.on_hero),true),-2,0);
 add(hero,t("משתפים הקלטה. מקבלים טקסט.",24,getColor(R.color.on_hero),true),-2,12);
 add(hero,t("בחרו ב-Transcriber מתוך השיתוף של WhatsApp. אפשר להמשיך להשתמש גם בבועה הצפה, אם רוצים תמלול בזמן ניגון.",15,getColor(R.color.on_hero),false),-2,12);
 LinearLayout share=new LinearLayout(this);share.setOrientation(1);share.setPadding(d(19),d(20),d(19),d(20));share.setBackgroundResource(R.drawable.kit_card);add(root,share,-2,24);
 add(share,t("שיתוף ישיר מ-WHATSAPP",13,primary,true),-2,0);
 add(share,t("לחיצה ארוכה על הודעה קולית, ⋮ ואז Share. בוחרים תמלול הודעה קולית והתוצאה נפתחת מיד.",16,ink,true),-2,10);
 add(share,t("ללא שיתוף: פענוח פרטי ב-ivrit.ai (מקומי). ניתן להפעיל Gemini למהירות גבוהה יותר, פעם אחת בלבד.",13,muted,false),-2,10);
 LinearLayout cloud=new LinearLayout(this);cloud.setOrientation(1);cloud.setPadding(d(19),d(20),d(19),d(19));cloud.setBackgroundResource(R.drawable.kit_card);add(root,cloud,-2,14);
 add(cloud,t("GEMINI • תמלול מהיר אופציונלי",13,primary,true),-2,0);
 add(cloud,t("מפתח API נשמר מוצפן במכשיר. כשהמצב פעיל, ההקלטה נשלחת ל-Google. בתוכנית החינמית Google עשויה להשתמש בנתונים לשיפור שירותיה, לפי המדיניות שלה.",13,muted,false),-2,10);
 EditText key=new EditText(this);key.setSingleLine(true);key.setTextSize(15);key.setHint(SecretStore.configured(this)?"מפתח שמור (הדבק מפתח להחלפה)":"הדבק Gemini API Key");
 key.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
 add(cloud,key,56,13);
 Switch enableGemini=new Switch(this);enableGemini.setText("להשתמש ב-Gemini לשיתופים הבאים");enableGemini.setTextColor(ink);enableGemini.setTextSize(14);
 enableGemini.setChecked(SecretStore.enabled(this));enableGemini.setOnCheckedChangeListener((btn,checked)->{
    if(checked&&!SecretStore.configured(MainActivity.this)){
      enableGemini.setChecked(false);
      Toast.makeText(MainActivity.this,"יש לשמור תחילה מפתח API",Toast.LENGTH_LONG).show();
      return;
    }
    SecretStore.enable(MainActivity.this,checked);
    if(checked&&enableGoogle!=null&&enableGoogle.isChecked())enableGoogle.setChecked(false);
 });add(cloud,enableGemini,57,13);
 Button save=new Button(this);save.setText(SecretStore.configured(this)?"החלף מפתח API":"שמור מפתח והפעל Gemini");save.setOnClickListener(v->{
    String candidate=key.getText().toString().trim();
    if(candidate.isEmpty()){Toast.makeText(this,"יש להדביק מפתח API",Toast.LENGTH_LONG).show();return;}
    try{
       SecretStore.save(this,candidate);SecretStore.enable(this,true);enableGemini.setChecked(true);
       key.setText("");key.setHint("מפתח שמור בצורה מוצפנת");save.setText("החלף מפתח API");
       GeminiModelCatalog.clearCache(this);
       if(geminiSync!=null)geminiSync.setText("מעדכן רשימת מודלים מחשבון Google…");
       GeminiModelCatalog.refresh(this,true,msg->runOnUiThread(()->{
         if(isFinishing())return;
         if(geminiSync!=null)geminiSync.setText(msg);
         populateGeminiModels();
       }));
       Toast.makeText(this,"המפתח נשמר; סנכרון המודלים מתבצע",Toast.LENGTH_LONG).show();
     }
    catch(Exception ex){Toast.makeText(this,"שגיאה בשמירת המפתח",Toast.LENGTH_LONG).show();}
 });add(cloud,save,54,7);
 Button eraseKey=new Button(this);eraseKey.setText("מחיקת מפתח Gemini");eraseKey.setBackgroundResource(R.drawable.kit_btn_text);eraseKey.setTextColor(muted);
 eraseKey.setOnClickListener(v->{SecretStore.clear(this);GeminiModelCatalog.clearCache(this);populateGeminiModels();enableGemini.setChecked(false);key.setHint("הדבק Gemini API Key");save.setText("שמור מפתח והפעל Gemini");Toast.makeText(this,"המפתח הוסר",Toast.LENGTH_SHORT).show();});add(cloud,eraseKey,45,7);
 add(cloud,t("בחר מודלים וסדר עדיפות",17,ink,true),-2,16);
 add(cloud,t("סמן אילו מודלים לנסות. הראשון ברשימה הוא הראשון בתמלול; החצים משנים את הסדר. לא תתבצע החלפה סמויה של המודל הראשי.",13,muted,false),-2,8);
 geminiOrderSummary=t(GeminiPrioritySettings.summary(this),13,primary,true);
 geminiOrderSummary.setTextDirection(View.TEXT_DIRECTION_LTR);
 add(cloud,geminiOrderSummary,-2,11);
 geminiOrderRows=new LinearLayout(this);geminiOrderRows.setOrientation(1);
 add(cloud,geminiOrderRows,-2,10);
 geminiSync=t(GeminiModelCatalog.lastSync(this),12,muted,false);add(cloud,geminiSync,-2,8);
 geminiQuotaInfo=t("",13,muted,false);add(cloud,geminiQuotaInfo,-2,9);
 Button refreshModels=new Button(this);refreshModels.setText("רענן מודלים מ-Google");refreshModels.setBackgroundResource(R.drawable.kit_btn_tonal);refreshModels.setTextColor(getColor(R.color.on_secondary_container));
 refreshModels.setOnClickListener(v->{
   geminiSync.setText("מעדכן רשימת מודלים…");
   GeminiModelCatalog.refresh(this,true,msg->runOnUiThread(()->{
     if(isFinishing())return;geminiSync.setText(msg);populateGeminiModels();
   }));
 });add(cloud,refreshModels,49,9);
 add(cloud,t("מכסות למודל שבחרת לעריכה • RPM / TPM / RPD",14,ink,true),-2,16);
 add(cloud,t("לחיצה על ׳מכסות׳ ליד מודל משנה רק את ערכי המכסה שלו, לא את סדר הניסיונות.",12,muted,false),-2,7);
 LinearLayout rates=new LinearLayout(this);rates.setOrientation(0);
 rpmInput=new EditText(this);tpmInput=new EditText(this);rpdInput=new EditText(this);
 EditText[] edits=new EditText[]{rpmInput,tpmInput,rpdInput};
 String[] hints=new String[]{"RPM","TPM","RPD"};
 for(int i=0;i<edits.length;i++){
   EditText e=edits[i];e.setSingleLine(true);e.setTextSize(15);e.setGravity(Gravity.CENTER);
   e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);e.setHint(hints[i]);
   LinearLayout.LayoutParams w=new LinearLayout.LayoutParams(0,d(53),1);if(i>0)w.leftMargin=d(6);
   rates.addView(e,w);
 }add(cloud,rates,53,10);
 Button saveRates=new Button(this);saveRates.setText("שמור מגבלות למודל הנבחר");
 saveRates.setOnClickListener(v->{
    try{
      String model=quotaEditorModel;
      GeminiRateState.configure(this,model,Integer.parseInt(rpmInput.getText().toString().trim()),
        Integer.parseInt(tpmInput.getText().toString().trim()),Integer.parseInt(rpdInput.getText().toString().trim()));
      renderQuota();populateGeminiModels();
      Toast.makeText(this,"נשמרו מגבלות למודל "+model,Toast.LENGTH_SHORT).show();
    }catch(Exception ex){Toast.makeText(this,"יש להזין RPM, TPM, RPD תקינים",Toast.LENGTH_LONG).show();}
 });add(cloud,saveRates,53,9);
 Button viewGoogle=new Button(this);viewGoogle.setText("צפה במכסה הרשמית ב-Google AI Studio");
 viewGoogle.setBackgroundResource(R.drawable.kit_btn_text);viewGoogle.setTextColor(primary);
 viewGoogle.setOnClickListener(v->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://aistudio.google.com/rate-limit"))));
 add(cloud,viewGoogle,50,6);
 add(cloud,t("מכסות AI Studio הן לפי הצילום שלך מ-22/11/2026. המודלים מסתנכרנים מ-Google, אך המכסות אינן מוחזרות ב-models.list. המערכת תנסה רק את המודלים שסימנת, בדיוק בסדר שקבעת, ותציג סיבת דילוג או מעבר. אחריהם ivrit.ai מקומי.",12,muted,false),-2,11);
 populateGeminiModels();
 if(SecretStore.configured(this)){
   GeminiModelCatalog.refresh(this,false,msg->runOnUiThread(()->{
     if(isFinishing())return;
     if(geminiSync!=null)geminiSync.setText(msg);
     populateGeminiModels();
   }));
 }
 LinearLayout speech=new LinearLayout(this);speech.setOrientation(1);speech.setPadding(d(19),d(20),d(19),d(19));speech.setBackgroundResource(R.drawable.kit_card);add(root,speech,-2,14);
 add(speech,t("GOOGLE • זיהוי דיבור מהיר, בלי מפתח",13,primary,true),-2,0);
 add(speech,t("מזהה הדיבור של Google, זה שמאחורי המקלדת Gboard. הודעה של דקה וחצי מתומללת בכ-15 שניות.",13,muted,false),-2,10);
 add(speech,t("⚠️ "+GoogleSpeechSettings.PRIVACY,13,ink,false),-2,8);
 enableGoogle=new Switch(this);enableGoogle.setText("להשתמש ב-Google לשיתופים הבאים");enableGoogle.setTextColor(ink);enableGoogle.setTextSize(14);
 enableGoogle.setChecked(GoogleSpeechSettings.enabled(this));
 enableGoogle.setOnCheckedChangeListener((btn,checked)->{
    if(!checked){GoogleSpeechSettings.enable(MainActivity.this,false);return;}
    if(!GoogleSpeechSettings.enabled(MainActivity.this)){btn.setChecked(false);confirmGoogle();return;}
    if(enableGemini.isChecked())enableGemini.setChecked(false);
 });add(speech,enableGoogle,57,13);
 Switch googleFallback=new Switch(this);googleFallback.setText("אם Google נכשל, להמשיך עם ivrit.ai המקומי");googleFallback.setTextColor(ink);googleFallback.setTextSize(14);
 googleFallback.setChecked(GoogleSpeechSettings.fallback(this));
 googleFallback.setOnCheckedChangeListener((btn,checked)->GoogleSpeechSettings.setFallback(MainActivity.this,checked));add(speech,googleFallback,57,4);
 if(!GoogleSpeechTranscriber.supported()){
   enableGoogle.setEnabled(false);googleFallback.setEnabled(false);
   add(speech,t("דורש Android 13 ומעלה.",13,muted,false),-2,6);
 }
 LinearLayout modelCard=new LinearLayout(this);modelCard.setOrientation(1);modelCard.setPadding(d(18),d(18),d(18),d(18));modelCard.setBackgroundResource(R.drawable.kit_card);add(root,modelCard,-2,16);
 add(modelCard,t("IVRIT.AI • LARGE V3 TURBO • Q8",13,primary,true),-2,0);
 modelStatus=t(HebrewModelManager.summary(this),14,ink,false);add(modelCard,modelStatus,-2,12);
 modelProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);modelProgress.setMax(1000);add(modelCard,modelProgress,8,11);
 Button retryModel=new Button(this);retryModel.setText("התקנת מודל עברית / ניסיון חוזר");retryModel.setBackgroundResource(R.drawable.kit_btn_tonal);retryModel.setTextColor(getColor(R.color.on_secondary_container));
 retryModel.setOnClickListener(v->HebrewModelManager.start(this));add(modelCard,retryModel,52,10);
 modelUi.post(new Runnable(){public void run(){
    if(isFinishing()||isDestroyed())return;
    if(modelStatus!=null)modelStatus.setText(HebrewModelManager.summary(MainActivity.this));
    if(modelProgress!=null)modelProgress.setProgress(HebrewModelManager.isReady(MainActivity.this)?1000:(int)Math.min(999,HebrewModelManager.received()*1000/HebrewModelManager.EXPECTED_BYTES));
    modelUi.postDelayed(this,1600);
 }});
 state=t("Not running",14,muted,true);add(root,state,-2,24);
 Button button=new Button(this);button.setText("Enable floating bubble");button.setOnClickListener(v->setup());add(root,button,58,12);
 Button stop=new Button(this);stop.setText("Stop floating transcriber");stop.setBackgroundResource(R.drawable.kit_btn_tonal);stop.setTextColor(getColor(R.color.on_secondary_container));stop.setOnClickListener(v->{stopService(new Intent(this,TranscribeService.class));state.setText("Stopped");});add(root,stop,54,10);
 LinearLayout instructions=new LinearLayout(this);instructions.setOrientation(1);instructions.setPadding(d(20),d(19),d(20),d(19));instructions.setBackgroundResource(R.drawable.kit_card);add(root,instructions,-2,24);
 add(instructions,t("SETUP",13,primary,true),-2,0);
 add(instructions,t("1  Enable the floating bubble. No screen/audio sharing starts yet.",15,ink,false),-2,12);
 add(instructions,t("2  Tap the bubble in WhatsApp, then approve Android capture for that session.",15,ink,false),-2,9);
 add(instructions,t("3  Tap again to stop and release screen/audio capture. No approval is held while idle.",15,ink,false),-2,9);
 add(instructions,t("Audio is routed to the capture path where Android allows it; media playback volume is set to zero while armed and restored when stopped.",13,muted,false),-2,13);
 add(root,t("תמלול מקומי באמצעות ivrit.ai Whisper Large v3 Turbo Q8. המודל יורד פעם אחת ומאומת באמצעות SHA-256. הקלטות אינן נשלחות לשרת. לכידת שמע תלויה בהרשאות Android ובמדיניות WhatsApp.",13,muted,false),-2,21);
 Button language=new Button(this);language.setBackgroundResource(R.drawable.kit_btn_outlined);language.setTextColor(ink);
 String now=getSharedPreferences("prefs",0).getString("lang","he-IL");
 language.setText("Language: "+(now.startsWith("he")?"עברית":"English"));
 language.setOnClickListener(v->{String next=getSharedPreferences("prefs",0).getString("lang","he-IL").startsWith("he")?"en-US":"he-IL";getSharedPreferences("prefs",0).edit().putString("lang",next).apply();language.setText("Language: "+(next.startsWith("he")?"עברית":"English"));});
 add(root,language,53,17);
 }
 void setup(){
 if(!Settings.canDrawOverlays(this)){startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())),OVERLAY);return;}
 if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);return;}
 startBubble();
 }
 void startBubble(){
   Intent i=new Intent(this,TranscribeService.class);
   if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);
   state.setText("Bubble ready • capture is OFF");
   Intent w=getPackageManager().getLaunchIntentForPackage("com.whatsapp");
   if(w==null)w=getPackageManager().getLaunchIntentForPackage("com.whatsapp.w4b");
   if(w!=null){Intent wa=w;getWindow().getDecorView().postDelayed(()->startActivity(wa),500);}
 }
 @Override protected void onActivityResult(int request,int result,Intent data){
   super.onActivityResult(request,result,data);
   if(request==OVERLAY){if(Settings.canDrawOverlays(this))setup();else Toast.makeText(this,"Floating overlay permission required",Toast.LENGTH_LONG).show();}
 }
 @Override public void onRequestPermissionsResult(int r,String[] permissions,int[] results){
   super.onRequestPermissionsResult(r,permissions,results);
   boolean granted=results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED;
   if(r==MIC&&granted)setup();
   if(r==GOOGLE_MIC&&!granted)Toast.makeText(this,"בלי הרשאת מיקרופון Google לא יוכל לתמלל. אפשר לאשר אותה בהגדרות האפליקציה.",Toast.LENGTH_LONG).show();
 }
 void confirmGoogle(){
   new AlertDialog.Builder(this).setTitle("להפעיל את מזהה הדיבור של Google?")
     .setMessage(GoogleSpeechSettings.PRIVACY+"\n\nהמנוע דורש הרשאת מיקרופון גם לתמלול קובץ. האפליקציה לא מקליטה דבר: היא רק מעבירה ל-Google את ההודעה ששיתפת.")
     .setPositiveButton("הפעל",(dialog,which)->{
       GoogleSpeechSettings.enable(this,true);enableGoogle.setChecked(true);
       if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},GOOGLE_MIC);
     })
     .setNegativeButton("ביטול",null).show();
 }
 @Override protected void onResume(){super.onResume();if(state!=null&&TranscribeService.active)state.setText("Floating bubble ready");}
 private void populateGeminiModels(){
   if(geminiOrderRows==null)return;
   modelChoices=GeminiModelCatalog.current(this);
   java.util.Map<String,GeminiModelCatalog.Model> lookup=new java.util.LinkedHashMap<>();
   for(GeminiModelCatalog.Model m:modelChoices)lookup.put(m.id,m);
   java.util.List<String> enabled=GeminiPrioritySettings.get(this);
   java.util.List<String> all=new java.util.ArrayList<>();
   for(String chosen:enabled)if(lookup.containsKey(chosen))all.add(chosen);
   for(GeminiModelCatalog.Model m:modelChoices)if(!all.contains(m.id))all.add(m.id);
   geminiOrderRows.removeAllViews();
   for(String id:all){
     final GeminiModelCatalog.Model model=lookup.get(id);
     if(model==null)continue;
     final boolean checked=enabled.contains(id);
     final int pos=enabled.indexOf(id);
     GeminiRateState.Limits limits=GeminiRateState.limits(this,id);
     boolean allowed=limits.rpm>0&&limits.tpm>0&&limits.rpd>0;
     LinearLayout wrapper=new LinearLayout(this);
     wrapper.setOrientation(1);wrapper.setPadding(d(7),d(6),d(7),d(6));
     wrapper.setBackground(bg(getColor(R.color.surface_variant),14));
     add(geminiOrderRows,wrapper,-2,6);
     LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
     wrapper.addView(row,new LinearLayout.LayoutParams(-1,-2));
     CheckBox box=new CheckBox(this);
     box.setText((checked?(pos+1)+". ":"")+model.title);
     box.setTextColor(ink);box.setTextSize(14);box.setTypeface(null,checked?1:0);
     box.setMaxLines(2);box.setChecked(checked);box.setEnabled(allowed);
     row.addView(box,new LinearLayout.LayoutParams(0,d(52),1));
     box.setOnCheckedChangeListener((button,yes)->{
       java.util.List<String> newOrder=GeminiPrioritySettings.get(MainActivity.this);
       if(yes){if(!newOrder.contains(id))newOrder.add(id);}
       else newOrder.remove(id);
       GeminiPrioritySettings.save(MainActivity.this,newOrder);
       populateGeminiModels();
     });
     TextView up=t("↑",23,primary,true);up.setGravity(Gravity.CENTER);
     up.setContentDescription("העלה "+model.title+" בעדיפות");
     row.addView(up,new LinearLayout.LayoutParams(d(36),d(49)));
     up.setAlpha(checked&&pos>0?1f:.25f);up.setOnClickListener(v->{
       java.util.List<String> order=GeminiPrioritySettings.get(MainActivity.this);
       int index=order.indexOf(id);
       if(index>0){java.util.Collections.swap(order,index,index-1);GeminiPrioritySettings.save(MainActivity.this,order);populateGeminiModels();}
     });
     TextView down=t("↓",23,primary,true);down.setGravity(Gravity.CENTER);
     down.setContentDescription("הורד "+model.title+" בעדיפות");
     row.addView(down,new LinearLayout.LayoutParams(d(36),d(49)));
     down.setAlpha(checked&&pos<enabled.size()-1?1f:.25f);down.setOnClickListener(v->{
       java.util.List<String> order=GeminiPrioritySettings.get(MainActivity.this);
       int index=order.indexOf(id);
       if(index>=0&&index<order.size()-1){java.util.Collections.swap(order,index,index+1);GeminiPrioritySettings.save(MainActivity.this,order);populateGeminiModels();}
     });
     LinearLayout sub=new LinearLayout(this);sub.setGravity(Gravity.CENTER_VERTICAL);
     wrapper.addView(sub,new LinearLayout.LayoutParams(-1,-2));
     TextView quota=t(allowed?"RPM "+limits.rpm+"  ·  TPM "+limits.tpm+"  ·  RPD "+limits.rpd:"ללא מכסה חינמית מאומתת",11,muted,false);
     sub.addView(quota,new LinearLayout.LayoutParams(0,d(33),1));
     TextView edit=t("מכסות",12,primary,true);edit.setGravity(Gravity.CENTER);
     edit.setBackground(bg(getColor(R.color.surface),10));
     sub.addView(edit,new LinearLayout.LayoutParams(d(75),d(33)));
     edit.setOnClickListener(v->{quotaEditorModel=id;renderQuota();});
   }
   if(geminiOrderSummary!=null)geminiOrderSummary.setText(GeminiPrioritySettings.summary(this));
   if(geminiSync!=null)geminiSync.setText(GeminiModelCatalog.lastSync(this));
   renderQuota();
 }
 private void renderQuota(){
   if(geminiOrderRows==null)return;
   String m=quotaEditorModel;
   GeminiRateState.Limits l=GeminiRateState.limits(this,m);
   if(geminiQuotaInfo!=null)geminiQuotaInfo.setText("עריכת "+m+"  |  "+GeminiRateState.quotaInfo(this,m));
   if(rpmInput!=null)rpmInput.setText(String.valueOf(l.rpm));
   if(tpmInput!=null)tpmInput.setText(String.valueOf(l.tpm));
   if(rpdInput!=null)rpdInput.setText(String.valueOf(l.rpd));
 }
}
