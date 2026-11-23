package com.touchless.studio.whatsapptranscriberb79459;
import android.content.Context;
import android.media.*;
import android.net.Uri;
import android.util.Log;
import java.io.*;
import java.nio.*;

/** Decodes a user-shared audio stream (including WhatsApp Ogg/Opus) to WAV PCM 16k mono. */
public final class SharedAudioDecoder {
 private SharedAudioDecoder(){}
 public interface Status { void update(String message); }
 public static File decode(Context c,Uri uri,Status status) throws Exception {
   if(uri==null)throw new IOException("לא התקבל קובץ שמע");
   File output=File.createTempFile("share-note-",".wav",c.getCacheDir());
   MediaExtractor extractor=new MediaExtractor();MediaCodec decoder=null;
   try{
     extractor.setDataSource(c,uri,null);
     int track=-1;
     for(int i=0;i<extractor.getTrackCount();i++){
       MediaFormat fmt=extractor.getTrackFormat(i);
       String mime=fmt.getString(MediaFormat.KEY_MIME);
       if(mime!=null&&mime.startsWith("audio/")){track=i;break;}
     }
     if(track<0)throw new IOException("לא נמצאה רצועת שמע בקובץ");
     extractor.selectTrack(track);
     MediaFormat fmt=extractor.getTrackFormat(track);
     String mime=fmt.getString(MediaFormat.KEY_MIME);
     int originalRate=fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)?fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE):48000;
     int channels=fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)?fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT):1;
     decoder=MediaCodec.createDecoderByType(mime);
     decoder.configure(fmt,null,null,0);
     decoder.start();
     MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
     status.update("ממיר הודעה קולית לתמלול…");
     int rate=originalRate;int encoding=AudioFormat.ENCODING_PCM_16BIT;
     PCMDownsampler down=new PCMDownsampler(rate,channels);
     boolean endInput=false,endOutput=false;
     long started=System.currentTimeMillis();
     try(RandomAccessFile wav=new RandomAccessFile(output,"rw")){
       wav.setLength(0);wav.write(new byte[44]);long written=0;
       int emptyCount=0;
       while(!endOutput){
         if(System.currentTimeMillis()-started>180000)throw new IOException("זמן המרת השמע הסתיים");
         if(!endInput){
           int index=decoder.dequeueInputBuffer(15000);
           if(index>=0){
             ByteBuffer input=decoder.getInputBuffer(index);
             if(input==null)throw new IOException("Decoder input unavailable");
             input.clear();
             int n=extractor.readSampleData(input,0);
             if(n<0){decoder.queueInputBuffer(index,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);endInput=true;}
             else{long timestamp=extractor.getSampleTime();decoder.queueInputBuffer(index,0,n,timestamp,0);extractor.advance();}
           }
         }
         int index=decoder.dequeueOutputBuffer(info,20000);
         if(index>=0){
           if(info.size>0){
             ByteBuffer outputBuffer=decoder.getOutputBuffer(index);
             if(outputBuffer!=null){
               outputBuffer.position(info.offset);
               outputBuffer.limit(info.offset+info.size);
               byte[] chunk=down.convert(outputBuffer,encoding);
               wav.write(chunk);written+=chunk.length;
               if(written>75L*1024*1024)throw new IOException("הקלטה ארוכה מדי");
             }
           }
           endOutput=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
           decoder.releaseOutputBuffer(index,false);
           emptyCount=0;
         }else if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
           MediaFormat out=decoder.getOutputFormat();
           rate=out.containsKey(MediaFormat.KEY_SAMPLE_RATE)?out.getInteger(MediaFormat.KEY_SAMPLE_RATE):rate;
           channels=out.containsKey(MediaFormat.KEY_CHANNEL_COUNT)?out.getInteger(MediaFormat.KEY_CHANNEL_COUNT):channels;
           encoding=out.containsKey(MediaFormat.KEY_PCM_ENCODING)?out.getInteger(MediaFormat.KEY_PCM_ENCODING):AudioFormat.ENCODING_PCM_16BIT;
           down=new PCMDownsampler(rate,channels);
         }else if(++emptyCount>600)throw new IOException("ממיר השמע אינו מגיב");
       }
       wav.seek(0);writeHeader(wav,written);
       if(written<2000)throw new IOException("לא זוהה תוכן שמע");
     }
     Log.i("WA-Share","WAV_DECODED bytes="+output.length()+" type="+mime);
     return output;
   }catch(Exception error){output.delete();throw error;}
   finally{if(decoder!=null){try{decoder.stop();}catch(Exception ignored){}try{decoder.release();}catch(Exception ignored){}}extractor.release();}
 }
 private static void writeHeader(RandomAccessFile file,long size)throws Exception{
   if(size>0xFFFFFF00L)throw new IOException("WAV too large");
   file.writeBytes("RIFF");littleInt(file,(int)(36+size));
   file.writeBytes("WAVEfmt ");littleInt(file,16);littleShort(file,1);littleShort(file,1);
   littleInt(file,16000);littleInt(file,32000);littleShort(file,2);littleShort(file,16);
   file.writeBytes("data");littleInt(file,(int)size);
 }
 private static void littleInt(RandomAccessFile f,int v)throws IOException{f.write(v&255);f.write((v>>8)&255);f.write((v>>16)&255);f.write((v>>24)&255);}
 private static void littleShort(RandomAccessFile f,int v)throws IOException{f.write(v&255);f.write((v>>8)&255);}
 private static class PCMDownsampler{
   final int sampleRate,channels;long phase=0, sum=0;int count=0;
   PCMDownsampler(int rate,int ch){sampleRate=Math.max(8000,rate);channels=Math.max(1,ch);}
   byte[] convert(ByteBuffer data,int encoding){
     data.order(ByteOrder.LITTLE_ENDIAN);ByteArrayOutputStream pcm=new ByteArrayOutputStream();
     int bps=encoding==AudioFormat.ENCODING_PCM_FLOAT?4:(encoding==AudioFormat.ENCODING_PCM_8BIT?1:2);
     int frameSize=channels*bps;
     while(data.remaining()>=frameSize){
       int mono=0;
       for(int ch=0;ch<channels;ch++){
         int sample;
         if(encoding==AudioFormat.ENCODING_PCM_FLOAT)sample=(int)(Math.max(-1,Math.min(1,data.getFloat()))*32767);
         else if(encoding==AudioFormat.ENCODING_PCM_8BIT)sample=((data.get()&255)-128)*256;
         else sample=data.getShort();
         mono+=sample/channels;
       }
       sum+=mono;count++;phase+=16000;
       while(phase>=sampleRate){
         int val=(int)Math.max(-32768,Math.min(32767,sum/Math.max(1,count)));
         pcm.write(val&255);pcm.write((val>>8)&255);
         phase-=sampleRate;sum=0;count=0;
       }
     }
     return pcm.toByteArray();
   }
 }
}
