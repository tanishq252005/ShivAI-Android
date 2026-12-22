package com.shivai.memory;

import android.app.ActivityManager;
import android.content.Context;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** The checking pass. Small models that run on the phone: Parakeet 110M for
 * English, IndicConformer for Hindi, and for Hinglish Shruti together with
 * IndicConformer. MixedText decides whose words to keep. Audio never leaves. */
final class SpeechTeam implements AutoCloseable {
    private static final String DIR="models/";
    private static final Semaphore SLOT=new Semaphore(1,true);
    static final class Decoded {
        final String text;
        /** Another model's reading when it disagrees about a number, day or "not"; otherwise null. */
        final String second;
        final boolean nameSupported;
        Decoded(String t,String s,boolean n){text=t;second=s;nameSupported=n;}
    }
    private final Context context;private final boolean englishOnly,hindiOnly,light;
    private final Collection<String> names;
    private OfflineRecognizer english,mixed,hindi;private boolean owns;
    private final MixedText.Language language=new MixedText.Language();
    /** @param names registered people, to recognise a slightly misheard introduction */
    SpeechTeam(Context c,String lang,Collection<String> names)throws IOException{
        context=c.getApplicationContext();englishOnly=Models.EN.equals(lang);hindiOnly=Models.HI.equals(lang);this.names=names;light=lowMemory(context);
        try{if(!SLOT.tryAcquire(5,TimeUnit.SECONDS))throw new IOException("Speech models are busy");owns=true;}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("Interrupted",e);}
        try{
            if(englishOnly)english();
            else if(hindiOnly&&!light)hindi();
            else{
                OfflineMoonshineModelConfig m=new OfflineMoonshineModelConfig();
                m.setPreprocessor(DIR+"shruti-preprocess.onnx");m.setEncoder(DIR+"shruti-encode.onnx");
                m.setUncachedDecoder(DIR+"shruti-uncached-decode.onnx");m.setCachedDecoder(DIR+"shruti-cached-decode.onnx");
                OfflineModelConfig model=new OfflineModelConfig();model.setMoonshine(m);mixed=open(model,"shruti-tokens.txt");
                if(!light)hindi();
            }
        }catch(RuntimeException | Error e){close();throw e;}
    }
    /** Phones with little memory use one model for Hindi and Hinglish. */
    static boolean lowMemory(Context c){
        ActivityManager manager=(ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);if(manager==null)return true;
        ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();manager.getMemoryInfo(info);
        return manager.isLowRamDevice()||info.totalMem<2_600_000_000L;
    }
    private OfflineRecognizer open(OfflineModelConfig model,String tokens){
        model.setTokens(DIR+tokens);model.setNumThreads(Math.max(1,Math.min(4,Runtime.getRuntime().availableProcessors()-1)));model.setProvider("cpu");model.setDebug(false);
        OfflineRecognizerConfig config=new OfflineRecognizerConfig();config.setModelConfig(model);config.setDecodingMethod("greedy_search");
        return new OfflineRecognizer(context.getAssets(),config);
    }
    private void hindi(){
        OfflineNemoEncDecCtcModelConfig n=new OfflineNemoEncDecCtcModelConfig();n.setModel(DIR+"indic-hi.int8.onnx");
        OfflineModelConfig model=new OfflineModelConfig();model.setNemo(n);hindi=open(model,"indic-hi-tokens.txt");
    }
    private OfflineRecognizer english(){
        if(english==null){
            OfflineTransducerModelConfig t=new OfflineTransducerModelConfig();
            t.setEncoder(DIR+"parakeet-encoder.int8.onnx");t.setDecoder(DIR+"parakeet-decoder.int8.onnx");t.setJoiner(DIR+"parakeet-joiner.int8.onnx");
            OfflineModelConfig model=new OfflineModelConfig();model.setTransducer(t);model.setModelType("nemo_transducer");english=open(model,"parakeet-tokens.txt");
        }
        return english;
    }
    private static String run(OfflineRecognizer r,float[] pcm){
        OfflineStream s=r.createStream();
        try{s.acceptWaveform(pcm,16000);r.decode(s);String t=r.getResult(s).getText();return t==null?"":t.trim().replaceAll("\\s+"," ");}
        finally{s.release();}
    }
    /** @param position order of the passage in the recording */
    Decoded decode(File audio,int position)throws IOException{
        if(!owns)throw new IOException("Speech models closed");
        byte[] raw=AudioVault.read(audio);
        if(raw.length<3200||raw.length>30*32000||raw.length%2!=0)throw new IOException("Invalid PCM segment");
        // Half a second of silence on each side steadies the Hindi model.
        final int pad=8000,n=raw.length/2;float[] padded=new float[n+2*pad],pcm=null;
        try{
            for(int i=0;i<n;i++)padded[pad+i]=(short)((raw[2*i]&255)|((raw[2*i+1]&255)<<8))/32768f;
            Arrays.fill(raw,(byte)0);
            // Given only silence, every model invents a word ("hello", "जी").
            if(!MixedText.hasSpeech(padded,pad,n))return new Decoded("",null,false);
            pcm=Arrays.copyOfRange(padded,pad,pad+n);
            if(englishOnly){String t=run(english(),pcm);return result(MixedText.looped(t)?"":t,null);}
            // Hindi setting: the Hindi model alone was more accurate on Hindi speech
            // than any combination, and keeps everything in Hindi script.
            if(hindiOnly){String h=hindi!=null?run(hindi,padded):run(mixed,pcm);return result(MixedText.looped(h)?"":h,null);}
            String m=run(mixed,pcm),h=hindi==null?"":run(hindi,padded);
            if(language.english(m,h,position)){
                String e=run(english(),pcm);
                if(!SoundKey.words(e).isEmpty()&&!MixedText.looped(e))return result(e,null);
            }
            return result(MixedText.combine(m,h,light),h.isEmpty()?null:m);
        }finally{Arrays.fill(padded,0f);if(pcm!=null)Arrays.fill(pcm,0f);}
    }
    private Decoded result(String text,String other){
        if(!englishOnly&&!hindiOnly)text=EnglishWords.normalise(text);
        String fixed=AmountText.repair(NameMatch.repair(text,names));
                // A repaired name is a guess: keep it unconfirmed.
        boolean supported=NameMatch.supported(text,other,names)&&fixed.equals(AmountText.repair(text));
        return new Decoded(fixed,other!=null&&MixedText.factsDiffer(fixed,other)?other:null,supported);
    }
    @Override public void close(){
        try{for(OfflineRecognizer r:new OfflineRecognizer[]{english,mixed,hindi})if(r!=null)r.release();}
        finally{english=mixed=hindi=null;if(owns){owns=false;SLOT.release();}}
    }
}
