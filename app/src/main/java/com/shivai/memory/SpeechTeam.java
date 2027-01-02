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
    private final Context context;private final boolean englishOnly,hindiOnly,light,tight;
    private final Collection<String> names;
    /** Likely names for the English model to listen for ("Rahul/Priya"), or null. */
    private String hotwords;
    private OfflineRecognizer english,mixed,hindi;private boolean owns,englishMissing,hindiMissing;
    private final MixedText.Language language=new MixedText.Language();
    /** @param names registered people, to recognise a slightly misheard introduction */
    SpeechTeam(Context c,String lang,Collection<String> names)throws IOException{
        context=c.getApplicationContext();englishOnly=Models.EN.equals(lang);hindiOnly=Models.HI.equals(lang);this.names=names;int tier=memoryTier(context);light=tier==LIGHT;tight=tier==TIGHT;
        try{if(!SLOT.tryAcquire(5,TimeUnit.SECONDS))throw new IOException("Speech models are busy");owns=true;}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("Interrupted",e);}
        try{
            // Without the English or Hindi pack, Shruti (always installed) covers that language.
            if(englishOnly){if(english()==null)shruti();}
            else if(hindiOnly&&!light){hindi();if(hindi==null)shruti();}
            else{shruti();if(!light)hindi();}
        }catch(RuntimeException | Error e){close();throw e;}
    }
    static final int LIGHT=MemoryTier.LIGHT,TIGHT=MemoryTier.TIGHT,FULL=MemoryTier.FULL;
    static int memoryTier(Context c){
        ActivityManager manager=(ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);if(manager==null)return LIGHT;
        ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();manager.getMemoryInfo(info);
        return MemoryTier.of(manager.isLowRamDevice(),info.totalMem,info.availMem,info.lowMemory);
    }
    static boolean lowMemory(Context c){return memoryTier(c)==LIGHT;}
    private void shruti(){
        OfflineMoonshineModelConfig m=new OfflineMoonshineModelConfig();
        m.setPreprocessor(DIR+"shruti-preprocess.onnx");m.setEncoder(DIR+"shruti-encode.onnx");
        m.setUncachedDecoder(DIR+"shruti-uncached-decode.onnx");m.setCachedDecoder(DIR+"shruti-cached-decode.onnx");
        OfflineModelConfig model=new OfflineModelConfig();model.setMoonshine(m);mixed=open(model,DIR+"shruti-tokens.txt",context.getAssets());
    }
    /** Shruti-only mode, used when a language pack is missing or memory is short. */
    boolean reduced(){return english==null&&hindi==null;}
    private OfflineRecognizer open(OfflineModelConfig model,String tokens,android.content.res.AssetManager assets){return open(model,tokens,assets,null,0f);}
    private OfflineRecognizer open(OfflineModelConfig model,String tokens,android.content.res.AssetManager assets,PlayPacks.Source boost,float score){
        model.setTokens(tokens);model.setNumThreads(Math.max(1,Math.min(4,Runtime.getRuntime().availableProcessors()-1)));model.setProvider("cpu");model.setDebug(false);
        OfflineRecognizerConfig config=new OfflineRecognizerConfig();config.setModelConfig(model);config.setDecodingMethod("greedy_search");
        if(boost!=null){
            // Listen a little harder for names the phone already knows (score 1.0), or, with no
            // such names, very gently for common Indian names (0.5). Stronger boosting turned
            // Rahul into Rahil when both were listed, and Aditi into Arti with the long list.
            model.setModelingUnit("bpe");model.setBpeVocab(boost.dir+"parakeet-bpe.vocab");
            config.setDecodingMethod("modified_beam_search");config.setMaxActivePaths(4);
            config.setHotwordsFile(boost.dir+"parakeet-hotwords.txt");config.setHotwordsScore(score);
        }
        return new OfflineRecognizer(assets,config);
    }

    private void hindi(){
        if(hindi!=null||hindiMissing)return;
        PlayPacks.Source s=PlayPacks.find(context,PlayPacks.HINDI);if(s==null){hindiMissing=true;return;}
        OfflineNemoEncDecCtcModelConfig n=new OfflineNemoEncDecCtcModelConfig();n.setModel(s.dir+"indic-hi.int8.onnx");
        OfflineModelConfig model=new OfflineModelConfig();model.setNemo(n);hindi=open(model,s.dir+"indic-hi-tokens.txt",s.assets);
    }
    private OfflineRecognizer english(){
        if(english==null&&!englishMissing){
            PlayPacks.Source s=PlayPacks.find(context,PlayPacks.ENGLISH);
            if(s==null){englishMissing=true;return null;}
            OfflineTransducerModelConfig t=new OfflineTransducerModelConfig();
            t.setEncoder(s.dir+"parakeet-encoder.int8.onnx");t.setDecoder(s.dir+"parakeet-decoder.int8.onnx");t.setJoiner(s.dir+"parakeet-joiner.int8.onnx");
            OfflineModelConfig model=new OfflineModelConfig();model.setTransducer(t);model.setModelType("nemo_transducer");
            String hot=NameMatch.hotwords(names);float score=NameMatch.LIKELY_SCORE;
            if(hot==null){hot=NameMatch.generic();score=NameMatch.GENERIC_SCORE;}
            boolean boost=PlayPacks.has(s,"parakeet-bpe.vocab")&&PlayPacks.has(s,"parakeet-hotwords.txt");
            english=open(model,s.dir+"parakeet-tokens.txt",s.assets,boost?s:null,score);hotwords=boost?hot:null;
        }
        return english;
    }
    private String run(OfflineRecognizer r,float[] pcm){
        OfflineStream s=r==english&&hotwords!=null?r.createStream(hotwords):r.createStream();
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
            if(englishOnly){OfflineRecognizer e=english();String t=run(e!=null?e:mixed,pcm);return result(MixedText.looped(t)?"":t,null);}
            // Hindi setting: the Hindi model alone was more accurate on Hindi speech
            // than any combination, and keeps everything in Hindi script.
            if(hindiOnly){String h=hindi!=null?run(hindi,padded):run(mixed,pcm);return result(MixedText.looped(h)?"":h,null);}
            // TIGHT phones keep only one of the Hindi and English models. In a conversation
            // already learnt to be English, the Hindi model is not needed for every passage.
            boolean wantHindi=!light&&!(tight&&language.englishConversation());
            if(wantHindi&&hindi==null&&!hindiMissing){if(tight)dropEnglish();hindi();}
            String m=run(mixed,pcm),h=hindi==null||!wantHindi?"":run(hindi,padded);
            final boolean hindiRan=hindi!=null&&wantHindi;
            if(language.english(m,h,position)){if(tight)dropHindi();if(english()!=null){
                String e=run(english(),pcm);
                if(!SoundKey.words(e).isEmpty()&&!MixedText.looped(e))return result(e,null);
            }}
            if(!light&&hindiRan&&MixedText.pureHindi(m,h))return result(h,m);
            return result(MixedText.combine(m,h,light||!hindiRan),h.isEmpty()?null:m);
        }finally{Arrays.fill(padded,0f);if(pcm!=null)Arrays.fill(pcm,0f);}
    }
    private Decoded result(String text,String other){
        if(!englishOnly&&!hindiOnly)text=EnglishWords.normalise(text);
        String fixed=AmountText.repair(NameMatch.repair(text,names));
                // A repaired name is a guess: keep it unconfirmed.
        boolean supported=NameMatch.supported(text,other,names)&&fixed.equals(AmountText.repair(text));
        return new Decoded(fixed,other!=null&&MixedText.factsDiffer(fixed,other)?other:null,supported);
    }
    private void dropHindi(){if(hindi!=null){hindi.release();hindi=null;}}
    private void dropEnglish(){if(english!=null){english.release();english=null;hotwords=null;}}
    @Override public void close(){
        try{for(OfflineRecognizer r:new OfflineRecognizer[]{english,mixed,hindi})if(r!=null)r.release();}
        finally{english=mixed=hindi=null;if(owns){owns=false;SLOT.release();}}
    }
}
