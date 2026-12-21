package com.shivai.memory;

import android.content.Context;
import com.k2fsa.sherpa.onnx.*;
import java.util.Arrays;

/** Session-local Silero endpoint analysis + CAM++ embedding. Never uploads audio.
 * Vosk receives all microphone samples to preserve the live transcript.
 * Only speech accepted by Silero is used for CAM++ and refinement gating.
 * This is utterance-level matching, not overlapping-speaker diarization. */
final class LocalVoice implements AutoCloseable {
    static final String MODEL = "models/3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx";
    static final int RATE=16000, WINDOW=512, MAX_SAMPLES=24*RATE;
    static final class Features {
        final boolean vadAvailable, inconsistent, provisional; final int speechSamples; final double[] vector;
        Features(boolean available,int samples,double[] v){this(available,samples,v,false);}
        Features(boolean available,int samples,double[] v,boolean mixed){this(available,samples,v,mixed,false);}
        Features(boolean available,int samples,double[] v,boolean mixed,boolean weak){vadAvailable=available;speechSamples=samples;vector=v;inconsistent=mixed;provisional=weak;}
        int frames(){return speechSamples/160;} // 10 ms of detected speech, not Vosk frame count
    }
    private Vad vad;
    private SpeakerEmbeddingExtractor extractor;
    private final float[] window=new float[WINDOW];
    private final float[] speech;
    private int used=0, speechCount=0;
    LocalVoice(Context context, boolean match) {
        speech=match?new float[MAX_SAMPLES]:null;
        try{
            SileroVadModelConfig model=new SileroVadModelConfig();
            model.setModel("models/silero_vad.onnx");
            model.setWindowSize(WINDOW);
            model.setThreshold(0.5f);
            model.setMinSpeechDuration(0.25f);
            model.setMinSilenceDuration(0.25f);
            model.setMaxSpeechDuration(12f);
            VadModelConfig config=new VadModelConfig();
            config.setSileroVadModelConfig(model);
            config.setSampleRate(RATE);config.setNumThreads(1);config.setProvider("cpu");
            vad=new Vad(context.getAssets(),config);
        }catch(Exception | LinkageError e){android.util.Log.w("ShivAi","Silero unavailable; retaining Vosk text fallback");}
        if(match&&vad!=null)try{
            SpeakerEmbeddingExtractorConfig sc=new SpeakerEmbeddingExtractorConfig(MODEL,2,false,"cpu");
            extractor=new SpeakerEmbeddingExtractor(context.getAssets(),sc);
        }catch(Exception | LinkageError e){android.util.Log.w("ShivAi","CAM++ unavailable; leaving speaker unconfirmed");}
    }
    boolean vadReady(){return vad!=null;}
    boolean speakerReady(){return extractor!=null&&vad!=null;}
    void append(byte[] pcm,int length){
        if(vad==null)return;
        try{
            for(int i=0;i+1<length;i+=2){
                window[used++]=(short)((pcm[i]&255)|((pcm[i+1]&255)<<8))/32768f;
                if(used==WINDOW){vad.acceptWaveform(window);used=0;drain();}
            }
        }catch(Exception | LinkageError e){disableVad();}
    }
    private void drain(){
        while(!vad.empty()){
            float[] samples=vad.front().getSamples();
            int n=Math.min(samples.length,MAX_SAMPLES-speechCount);
            if(speech!=null&&n>0)System.arraycopy(samples,0,speech,speechCount,n);
            speechCount+=n;
            vad.pop();
        }
    }
    Features finish() {
        if(vad==null)return new Features(false,0,null);
        double[] vector=null;boolean inconsistent=false,provisional=false;
        try {
            if(used>0){Arrays.fill(window,used,WINDOW,0f);vad.acceptWaveform(window);}
            vad.flush();drain();
            if(extractor!=null&&speechCount>=RATE&&speech!=null){
                // Two independent halves for longer speech. Avoid attributing
                // a likely mixed-speaker utterance to one averaged voice.
                try{
                    if(speechCount>=4*RATE){
                        int middle=speechCount/2;
                        double[] left=embed(0,middle),right=embed(middle,speechCount);
                        VoiceConsistency.Result result=VoiceConsistency.combine(left,right);
                        if(result.inconsistent)result=VoiceConsistency.resolve(left,right,embed(0,speechCount));
                        vector=result.vector;inconsistent=result.inconsistent;provisional=result.provisional;
                    }else vector=embed(0,speechCount);
                }catch(Exception | LinkageError e){android.util.Log.w("ShivAi","CAM++ utterance skipped");}
            }
            return new Features(true,speechCount,vector,inconsistent,provisional);
        }catch(Exception | LinkageError e){
            disableVad();return new Features(false,0,null);
        }finally{
            if(vad!=null)try{vad.reset();}catch(Exception | LinkageError e){disableVad();}
            if(speech!=null)Arrays.fill(speech,0,speechCount,0f);
            Arrays.fill(window,0f);used=0;speechCount=0;
        }
    }
    private double[] embed(int from,int to){
        OnlineStream stream=extractor.createStream();
        try{
            stream.acceptWaveform(Arrays.copyOfRange(speech,from,to),RATE);
            stream.inputFinished();if(!extractor.isReady(stream))return null;
            float[] embedding=extractor.compute(stream);double[] raw=new double[embedding.length];
            for(int i=0;i<embedding.length;i++)raw[i]=embedding[i];
            return SpeakerMath.normalize(raw);
        }finally{stream.release();}
    }
    private void disableVad(){if(vad!=null)try{vad.release();}catch(Exception | LinkageError ignored){}vad=null;}
    @Override public void close(){
        if(extractor!=null)try{extractor.release();}catch(Exception | LinkageError ignored){}extractor=null;
        disableVad();if(speech!=null)Arrays.fill(speech,0f);Arrays.fill(window,0f);
    }
}

