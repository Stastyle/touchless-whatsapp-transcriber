package com.touchless.studio.whatsapptranscriberb79459;

/** Pitch-preserving speed-up (WSOLA) for 16 kHz mono PCM. Pure Java, no dependency. */
public final class TimeStretch {
 private TimeStretch(){}
 private static final int FRAME=640,HOP=FRAME/2,TOL=128,STEP=4;
 public static short[] stretch(short[] x,float speed){
   if(x==null||Math.abs(speed-1f)<0.01f||x.length<FRAME*4)return x;
   float[] w=new float[FRAME];
   for(int i=0;i<FRAME;i++)w[i]=(float)(0.5-0.5*Math.cos(2*Math.PI*i/FRAME));
   int analysisHop=Math.round(HOP*speed);
   int outLen=(int)(x.length/speed)+FRAME;
   float[] y=new float[outLen];float[] sum=new float[outLen];
   int prev=0;
   for(int k=0;;k++){
     int out=k*HOP,nominal=k*analysisHop;
     if(nominal+FRAME+TOL>=x.length||out+FRAME>=outLen)break;
     int best=nominal;
     if(k>0){
       int natural=prev+HOP;
       if(natural+FRAME<x.length){
         double bestScore=-Double.MAX_VALUE;
         int from=Math.max(0,nominal-TOL),to=Math.min(x.length-FRAME,nominal+TOL);
         for(int c=from;c<=to;c+=2){
           double dot=0,energy=1;
           for(int i=0;i<FRAME;i+=STEP){double a=x[natural+i],b=x[c+i];dot+=a*b;energy+=b*b;}
           double score=dot/Math.sqrt(energy);
           if(score>bestScore){bestScore=score;best=c;}
         }
       }
     }
     for(int i=0;i<FRAME;i++){y[out+i]+=w[i]*x[best+i];sum[out+i]+=w[i];}
     prev=best;
   }
   int last=outLen;while(last>0&&sum[last-1]<1e-3f)last--;
   short[] result=new short[last];
   for(int i=0;i<last;i++){float v=sum[i]>1e-3f?y[i]/sum[i]:0;result[i]=(short)Math.max(-32768,Math.min(32767,Math.round(v)));}
   return result;
 }
}
