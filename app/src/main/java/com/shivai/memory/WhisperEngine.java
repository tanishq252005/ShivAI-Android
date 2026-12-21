package com.shivai.memory;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

final class WhisperEngine implements AutoCloseable {
    static final String ASSET="models/ggml-base-q5_1.bin";
    static final long SIZE=59707625L;
    private long handle; private boolean ownsSlot;
    private static final Semaphore SLOT=new Semaphore(1,true);
    /** Names of registered people; set when a recording or a check begins. */
    static volatile String nameHint="";
    private static final Object MODEL_LOCK=new Object();
    static { System.loadLibrary("shivai_whisper"); }
    WhisperEngine(Context context)throws IOException{this(context,false);}
    WhisperEngine(Context context,boolean small)throws IOException{
        try {
            if(!SLOT.tryAcquire(2,TimeUnit.SECONDS))throw new IOException("Local Whisper already busy");
            ownsSlot=true;
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("Local Whisper interrupted",e);}
        try{
        File dst; synchronized(MODEL_LOCK){
        File root=new File(context.getFilesDir(),"models");
        if(!root.exists()&&!root.mkdirs())throw new IOException("Cannot prepare local model storage");
        if(small){
            if(!WhisperPacks.deviceEligible(context)||!WhisperPacks.installed(context))throw new IOException("Selected Small model unavailable; choose Base in Settings.");
            dst=WhisperPacks.file(context);
        }else{
        dst=new File(root,"ggml-base-q5_1.bin");
        if(!dst.isFile()||dst.length()!=SIZE){
            File tmp=new File(root,"whisper.partial");tmp.delete();
            try(InputStream in=context.getAssets().open(ASSET);OutputStream out=new BufferedOutputStream(new FileOutputStream(tmp))){
                byte[] b=new byte[65536];int r;long sum=0;
                while((r=in.read(b))!=-1){sum+=r;if(sum>SIZE)throw new IOException("Unexpected Whisper model size");out.write(b,0,r);}
                if(sum!=SIZE)throw new IOException("Incomplete Whisper model");
            }catch(IOException e){tmp.delete();throw e;}
            if(dst.exists()&&!dst.delete()){tmp.delete();throw new IOException("Cannot replace local Whisper model");}
            if(!tmp.renameTo(dst)){tmp.delete();throw new IOException("Cannot activate Whisper model");}
        }
        }
        }
        handle=nativeCreate(dst.getAbsolutePath());
        if(handle==0)throw new IOException("Cannot initialize local Whisper");
        }catch(IOException | RuntimeException | Error e){close();throw e;}
    }
    static final class Decoded {
        final String text;final double mean;final boolean nameSupported;
        Decoded(String text,double mean,boolean supported){this.text=text;this.mean=mean;nameSupported=supported;}
    }
    Decoded decode(File audio,String language)throws IOException{
        return decode(audio,language,false,60000);
    }
    Decoded decode(File audio,String language,boolean duringCapture,int timeoutMs)throws IOException{
        byte[] raw=AudioVault.read(audio);int bytes=raw.length;
        if(bytes<3200||bytes>30*16000*2||bytes%2!=0)throw new IOException("Invalid PCM segment");
        short[] pcm=new short[bytes/2];
        for(int i=0;i<pcm.length;i++)pcm[i]=(short)((raw[2*i]&255)|((raw[2*i+1]&255)<<8));
        java.util.Arrays.fill(raw,(byte)0);
        // Measured on English only; other languages decode without a hint.
        final String hint="en".equals(language)?nameHint:"";
        final long begun=android.os.SystemClock.elapsedRealtime();
        Decoded first=run(pcm,language,duringCapture,timeoutMs,hint);
        if(!NameHints.leaked(first.text,hint)){
            int left=(int)(timeoutMs-(android.os.SystemClock.elapsedRealtime()-begun));
            if(!NameHints.needsCheck(first.text,hint)||left<3000)return first;
            // A hint may pull a similar name towards a registered one. If the
            // clip says another real name without it, keep the name uncertain.
            try{if(NameHints.overrode(first.text,run(pcm,language,duringCapture,left,"").text))return new Decoded(first.text,first.mean,false);}
            catch(IOException e){android.util.Log.w("ShivAi","Name check skipped");}
            return first;
        }
        return run(pcm,language,duringCapture,(int)Math.max(1000,timeoutMs-(android.os.SystemClock.elapsedRealtime()-begun)),"");
    }
    private Decoded run(short[] pcm,String language,boolean duringCapture,int timeoutMs,String hint)throws IOException{
        byte[] result=nativeDecode(handle,pcm,language,Math.max(1,Math.min(duringCapture?2:4,Runtime.getRuntime().availableProcessors())),Math.max(1000,Math.min(timeoutMs,60000)),hint);
        if(result==null)throw new IOException("Missing Whisper result");
        String payload=new String(result,StandardCharsets.UTF_8);
        int boundary=payload.indexOf('\n');
        int second=payload.indexOf('\n',boundary+1);
        if(boundary<1||second<0)throw new IOException("Invalid Whisper result");
        try{
            double mean=Double.parseDouble(payload.substring(0,boundary));
            if(Double.isNaN(mean)||Double.isInfinite(mean)||mean<0||mean>1)throw new IOException("Invalid Whisper score");
            String said=payload.substring(second+1);java.util.List<NameEvidence.Span> spans=new java.util.ArrayList<>();
            String encoded=payload.substring(boundary+1,second);
            for(String item:encoded.split(",")){
                if(item.isEmpty())continue;String[] parts=item.split(":");
                if(parts.length!=3)throw new IOException("Invalid token score");
                spans.add(new NameEvidence.Span(Integer.parseInt(parts[0]),Integer.parseInt(parts[1]),Double.parseDouble(parts[2])));
            }
            return new Decoded(said.trim().replaceAll("\\s+"," "),mean,NameEvidence.supported(said,spans));
        }catch(NumberFormatException e){throw new IOException("Invalid Whisper score",e);}
    }
    @Override public void close(){try{if(handle!=0){nativeClose(handle);handle=0;}}finally{if(ownsSlot){ownsSlot=false;SLOT.release();}}}
    private static native long nativeCreate(String path);
    private static native byte[] nativeDecode(long context,short[] pcm,String language,int threads,int timeoutMillis,String nameHint);
    private static native void nativeClose(long context);
}

