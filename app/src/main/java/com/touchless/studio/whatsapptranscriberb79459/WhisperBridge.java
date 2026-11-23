package com.touchless.studio.whatsapptranscriberb79459;

import android.content.Context;
import android.util.Log;
import dev.ffmpegkit.whisper.Whisper;
import dev.ffmpegkit.whisper.WhisperConfig;
import dev.ffmpegkit.whisper.WhisperModel;
import dev.ffmpegkit.whisper.WhisperResult;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import kotlin.ResultKt;
import kotlin.coroutines.Continuation;
import kotlin.coroutines.CoroutineContext;
import kotlin.coroutines.EmptyCoroutineContext;
import kotlin.coroutines.intrinsics.IntrinsicsKt;

/** An offline, local Whisper wrapper for Java-only builds. Never uploads audio. */
public final class WhisperBridge {
    private static final String TAG="WA-Whisper";
    private WhisperModel model;
    private final Context app;
    public WhisperBridge(Context context){app=context.getApplicationContext();}
    private interface SuspendCall<T>{Object run(Continuation<? super T> cont) throws Exception;}
    @SuppressWarnings("unchecked")
    private static <T> T invoke(SuspendCall<T> call) throws Exception {
        final AtomicReference<Object> completed=new AtomicReference<>();
        final CountDownLatch latch=new CountDownLatch(1);
        Continuation<T> continuation=new Continuation<T>(){
            @Override public CoroutineContext getContext(){return EmptyCoroutineContext.INSTANCE;}
            @Override public void resumeWith(Object result){completed.set(result);latch.countDown();}
        };
        Object answer=call.run(continuation);
        if(answer==IntrinsicsKt.getCOROUTINE_SUSPENDED()){
            if(!latch.await(180,TimeUnit.SECONDS))throw new IllegalStateException("Whisper operation timed out");
            answer=completed.get();
        }
        ResultKt.throwOnFailure(answer);
        return (T)answer;
    }
    public synchronized void load() throws Exception {
        if(model!=null)return;
        if(!HebrewModelManager.isReady(app))throw new IllegalStateException("מודל ivrit.ai טרם הותקן");
        java.io.File modelFile=HebrewModelManager.file(app);
        Log.i(TAG,"Loading ivrit.ai Whisper Large-v3 Turbo Q8 "+modelFile.length()+" bytes");
        final long t=System.currentTimeMillis();
        model=invoke(cont->Whisper.INSTANCE.loadModel(app,modelFile.getAbsolutePath(),cont));
        if(model==null||!model.isValid())throw new IllegalStateException("Whisper model invalid");
        Log.i(TAG,"MODEL_READY in "+(System.currentTimeMillis()-t)+"ms");
    }
    public synchronized String transcribe(String wavPath,String language) throws Exception {
        load();
        String iso=language!=null&&language.startsWith("en")?"en":"he";
        WhisperConfig config=new WhisperConfig(iso,false,3,0,false);
        final long t=System.currentTimeMillis();
        WhisperResult res=invoke(cont->Whisper.INSTANCE.transcribe(model,wavPath,config,cont));
        String text=res!=null?res.getText():"";
        Log.i(TAG,"TRANSCRIPTION_DONE duration="+(System.currentTimeMillis()-t)+"ms chars="+text.length());
        return text;
    }
    public synchronized void close(){
        if(model!=null){Whisper.INSTANCE.releaseModel(model);model=null;}
    }
}
