package com.touchless.studio.whatsapptranscriberb79459;

import android.app.*;
import android.content.*;
import android.media.projection.MediaProjectionManager;
import android.os.*;

public class CaptureConsentActivity extends Activity {
 private static final int REQUEST_MEDIA_PROJECTION=103;
 private boolean requested=false;
 @Override protected void onCreate(Bundle saved){
   super.onCreate(saved);
   if(saved!=null)requested=saved.getBoolean("requested",false);
   if(!requested){
     requested=true;
     try{
       MediaProjectionManager mgr=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
       startActivityForResult(mgr.createScreenCaptureIntent(),REQUEST_MEDIA_PROJECTION);
     }catch(Exception e){
       Intent cancel=new Intent(this,TranscribeService.class).setAction("com.touchless.studio.WA_CANCEL_CAPTURE");
       startService(cancel);finish();
     }
   }
 }
 @Override protected void onSaveInstanceState(Bundle out){out.putBoolean("requested",requested);super.onSaveInstanceState(out);}
 @Override protected void onActivityResult(int request,int result,Intent data){
   super.onActivityResult(request,result,data);
   if(request==REQUEST_MEDIA_PROJECTION){
     Intent i=new Intent(this,TranscribeService.class);
     if(result==RESULT_OK&&data!=null){
       i.setAction("com.touchless.studio.WA_START_CAPTURE");
       i.putExtra("projection_code",result);
       i.putExtra("projection_data",data);
     }else i.setAction("com.touchless.studio.WA_CANCEL_CAPTURE");
     try{startService(i);}catch(Exception ignored){}
     finish();
   }
 }
 @Override public void onBackPressed(){
   try{startService(new Intent(this,TranscribeService.class).setAction("com.touchless.studio.WA_CANCEL_CAPTURE"));}catch(Exception ignored){}
   super.onBackPressed();
 }
}
