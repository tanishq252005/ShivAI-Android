package com.shivai.memory;

import android.content.Context;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.util.Arrays;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/** Language-specific second pass. Hindi uses CTC with no calibrated token
 * probabilities; never invent confidence scores or auto-learn names. */
final class SpeechRefiner implements AutoCloseable {
    private static final Semaphore HINDI_SLOT=new Semaphore(1,true);
    private final WhisperEngine whisper;
    private OfflineRecognizer hindi;
    private boolean ownsHindi;
    SpeechRefiner(Context c,String language,boolean small)throws IOException{
        if(!Models.HI.equals(language)){whisper=new WhisperEngine(c,small);return;}
        whisper=null;
        if(!HindiPack.active(c))throw new IOException("Optional Hindi recognizer unavailable; draft retained");
        try{
            if(!HINDI_SLOT.tryAcquire(2,TimeUnit.SECONDS))throw new IOException("Hindi recognizer busy");
            ownsHindi=true;
            OfflineNemoEncDecCtcModelConfig nemo=new OfflineNemoEncDecCtcModelConfig();nemo.setModel(HindiPack.model(c).getAbsolutePath());
            OfflineModelConfig model=new OfflineModelConfig();model.setNemo(nemo);model.setTokens(HindiPack.tokens(c).getAbsolutePath());
            model.setNumThreads(2);model.setProvider("cpu");model.setDebug(false);
            OfflineRecognizerConfig config=new OfflineRecognizerConfig();config.setModelConfig(model);config.setDecodingMethod("greedy_search");
            hindi=new OfflineRecognizer(null,config);
        }catch(InterruptedException e){Thread.currentThread().interrupt();close();throw new IOException("Hindi initialization interrupted",e);}
        catch(IOException|RuntimeException|Error e){close();throw e;}
    }
    boolean isHindi(){return whisper==null;}
    WhisperEngine.Decoded decode(File audio,String language,boolean live,int timeoutMs)throws IOException{
        if(whisper!=null)return whisper.decode(audio,SpeechSegments.decodeLanguage(language),live,timeoutMs);
        if(hindi==null)throw new IOException("Hindi recognizer closed");
        byte[] raw=AudioVault.read(audio);long bytes=raw.length;
        if(bytes<3200||bytes>18*32000L||bytes%2!=0)throw new IOException("Invalid PCM segment");
        float[] pcm=new float[(int)bytes/2];OfflineStream stream=null;
        try{
            for(int i=0;i<pcm.length;i++)pcm[i]=(short)((raw[2*i]&255)|((raw[2*i+1]&255)<<8))/32768f;
            Arrays.fill(raw,(byte)0);
            long start=android.os.SystemClock.elapsedRealtime();
            stream=hindi.createStream();stream.acceptWaveform(pcm,16000);hindi.decode(stream);
            if(android.os.SystemClock.elapsedRealtime()-start>timeoutMs)throw new IOException("Hindi inference timed out; draft retained");
            String text=hindi.getResult(stream).getText().trim().replaceAll("\\s+"," ");
            // 0 means unavailable -- not a confidence estimate. Hindi
            // arbitration is separate from Whisper's token-score gate.
            return new WhisperEngine.Decoded(text,0,false);
        }finally{Arrays.fill(pcm,0f);if(stream!=null)stream.release();}
    }
    @Override public void close(){try{if(whisper!=null)whisper.close();if(hindi!=null){hindi.release();hindi=null;}}finally{if(ownsHindi){ownsHindi=false;HINDI_SLOT.release();}}}
}
