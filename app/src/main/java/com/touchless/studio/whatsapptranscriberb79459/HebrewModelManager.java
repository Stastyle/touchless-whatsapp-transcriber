package com.touchless.studio.whatsapptranscriberb79459;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.StatFs;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.concurrent.atomic.AtomicBoolean;

/** Installs the official ivrit.ai Hebrew-tuned Whisper Large-v3 Turbo weights
 * from a documented Q8_0 ggml conversion. Audio is never uploaded. */
public final class HebrewModelManager {
    public static final String MODEL_NAME="ivrit.ai Whisper Large v3 Turbo Q8";
    public static final long EXPECTED_BYTES=874188075L;
    private static final String EXPECTED_SHA256="123a936e686b06d45b52dc1790251a1418841352ca94079ae643d57893ffc9a6";
    private static final String SOURCE="https://huggingface.co/tagidu/ivrit-whisper-large-v3-turbo-ggml-quantized/resolve/main/ggml-ivrit-large-v3-turbo-q8_0.bin";
    private static final String TAG="WA-Model";
    private static final AtomicBoolean RUNNING=new AtomicBoolean(false);
    private static volatile long bytes=0;
    private static volatile String state="מוכן להורדה";
    private static volatile boolean ready=false;
    private HebrewModelManager(){}
    public static File file(Context c){File dir=new File(c.getFilesDir(),"models");if(!dir.exists())dir.mkdirs();return new File(dir,"ivrit-ai-whisper-large-v3-turbo-q8_0.ggml");}
    public static boolean isReady(Context c){
        File f=file(c);
        if(!f.exists()||f.length()!=EXPECTED_BYTES)return false;
        return ready||c.getSharedPreferences("he_model",0).getBoolean("verified",false);
    }
    public static boolean downloading(){return RUNNING.get();}
    public static long received(){return bytes;}
    public static String state(){return state;}
    public static String summary(Context c){
        if(isReady(c))return "המודל העברי מותקן • Q8 • עיבוד מקומי";
        if(downloading())return String.format(java.util.Locale.US,"מוריד מודל עברי: %.1f / %.1f MB",bytes/1048576.0,EXPECTED_BYTES/1048576.0);
        return state;
    }
    public static void start(Context app){
        final Context c=app.getApplicationContext();
        if(isReady(c)){ready=true;state="המודל מותקן";return;}
        if(!RUNNING.compareAndSet(false,true))return;
        new Thread(()->{
            try{
                final File target=file(c);
                if(target.length()==EXPECTED_BYTES){
                    if(EXPECTED_SHA256.equals(sha256(target))){
                        markReady(c);return;
                    }
                    Log.w(TAG,"Existing model checksum mismatch, deleting");
                    target.delete();
                }
                File part=new File(target.getParentFile(),target.getName()+".part");
                StatFs st=new StatFs(target.getParent());
                if(st.getAvailableBytes()<EXPECTED_BYTES+256L*1024*1024)throw new IllegalStateException("אין די נפח פנוי להורדת המודל (נדרש לפחות 1.1GB)");
                state="מתחבר לשרת המודל…";
                for(int attempt=0;attempt<5;attempt++){
                    try{
                        transfer(part);
                        if(part.length()!=EXPECTED_BYTES)throw new IllegalStateException("Model size mismatch: "+part.length()+" vs "+EXPECTED_BYTES);
                        state="מאמת שלמות הקובץ…";
                        String actual=sha256(part);
                        if(!EXPECTED_SHA256.equals(actual)){
                            Log.e(TAG,"Checksum mismatch "+actual);
                            part.delete();
                            throw new IllegalStateException("בדיקת שלמות הקובץ נכשלה");
                        }
                        if(!part.renameTo(target)){
                            copy(part,target);
                            part.delete();
                        }
                        markReady(c);
                        return;
                    }catch(Exception e){
                        state="שגיאת הורדה ("+(attempt+1)+"/5): "+e.getMessage();
                        Log.w(TAG,state,e);
                        if(attempt==4)throw e;
                        try{Thread.sleep(1600L*(attempt+1));}catch(InterruptedException ie){Thread.currentThread().interrupt();throw ie;}
                    }
                }
            }catch(Throwable e){
                state="שגיאה בהתקנת מודל עברית: "+e.getMessage();
                Log.e(TAG,state,e);
            }finally{
                RUNNING.set(false);
            }
        },"ivrit-ai-model-download").start();
    }
    private static void markReady(Context c){
        ready=true;bytes=EXPECTED_BYTES;state="מודל ivrit.ai מותקן ומאומת";
        c.getSharedPreferences("he_model",0).edit().putBoolean("verified",true).apply();
        Log.i(TAG,"MODEL_VERIFIED sha256="+EXPECTED_SHA256+" bytes="+EXPECTED_BYTES);
    }
    private static void transfer(File part) throws Exception{
        long offset=part.exists()?part.length():0;
        if(offset>EXPECTED_BYTES){part.delete();offset=0;}
        HttpURLConnection conn=(HttpURLConnection)new URL(SOURCE).openConnection();
        conn.setConnectTimeout(30000);conn.setReadTimeout(90000);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent","WhatsappTranscriber/1.0 (Android)");
        if(offset>0)conn.setRequestProperty("Range","bytes="+offset+"-");
        int status=conn.getResponseCode();
        if(status==416&&offset==EXPECTED_BYTES){conn.disconnect();return;}
        if(status!=200&&status!=206)throw new IllegalStateException("Server HTTP "+status);
        if(offset>0&&status==200){part.delete();offset=0;}
        if(status==206&&offset==0){String range=conn.getHeaderField("Content-Range");if(range!=null&&!range.startsWith("bytes 0-"))throw new IllegalStateException("Unexpected server range");}
        if(status==206&&offset>0){String range=conn.getHeaderField("Content-Range");if(range==null||!range.startsWith("bytes "+offset+"-"))throw new IllegalStateException("Cannot resume: "+range);}
        Log.i(TAG,"DOWNLOAD_CONNECTED status="+status+" offset="+offset);
        state="מוריד מודל ivrit.ai…";
        bytes=offset;
        try(BufferedInputStream in=new BufferedInputStream(conn.getInputStream(),131072);
            BufferedOutputStream out=new BufferedOutputStream(new FileOutputStream(part,offset>0),131072)){
            byte[] chunk=new byte[131072];
            int n;long lastLog=System.currentTimeMillis();
            while((n=in.read(chunk))!=-1){
                out.write(chunk,0,n);
                bytes+=n;
                if(bytes>EXPECTED_BYTES)throw new IllegalStateException("Download exceeded declared size");
                if(System.currentTimeMillis()-lastLog>10000){
                    lastLog=System.currentTimeMillis();
                    Log.i(TAG,"DOWNLOAD_PROGRESS bytes="+bytes+" of "+EXPECTED_BYTES);
                }
            }
        }finally{conn.disconnect();}
    }
    private static String sha256(File f)throws Exception{
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        try(BufferedInputStream in=new BufferedInputStream(new FileInputStream(f),131072)){
            byte[] chunk=new byte[131072];int count;
            while((count=in.read(chunk))>=0){if(count>0)digest.update(chunk,0,count);}
        }
        StringBuilder sb=new StringBuilder();
        for(byte x:digest.digest())sb.append(String.format(java.util.Locale.US,"%02x",x&255));
        return sb.toString();
    }
    private static void copy(File src,File dst)throws Exception{
        try(BufferedInputStream in=new BufferedInputStream(new FileInputStream(src));
            BufferedOutputStream out=new BufferedOutputStream(new FileOutputStream(dst))){
            byte[] b=new byte[131072];int n;while((n=in.read(b))!=-1)out.write(b,0,n);
        }
    }
}
