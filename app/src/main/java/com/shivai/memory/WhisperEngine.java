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
    private static final Object MODEL_LOCK=new Object();
    static { System.loadLibrary("shivai_whisper"); }
    WhisperEngine(Context context)throws IOException{
        try {
            if(!SLOT.tryAcquire(2,TimeUnit.SECONDS))throw new IOException("Local Whisper already busy");
            ownsSlot=true;
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("Local Whisper interrupted",e);}
        try{
        File dst; synchronized(MODEL_LOCK){
        File root=new File(context.getFilesDir(),"models");
        if(!root.exists()&&!root.mkdirs())throw new IOException("Cannot prepare local model storage");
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
        handle=nativeCreate(dst.getAbsolutePath());
        if(handle==0)throw new IOException("Cannot initialize local Whisper");
        }catch(IOException | RuntimeException | Error e){close();throw e;}
    }
    String decode(File audio,String language)throws IOException{
        return decode(audio,language,false,60000);
    }
    String decode(File audio,String language,boolean duringCapture,int timeoutMs)throws IOException{
        int bytes=(int)audio.length();
        if(bytes<3200||bytes>30*16000*2||bytes%2!=0)throw new IOException("Invalid PCM segment");
        short[] pcm=new short[bytes/2];
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(audio)))){
            for(int i=0;i<pcm.length;i++){int lo=in.readUnsignedByte(),hi=in.readUnsignedByte();pcm[i]=(short)(lo|(hi<<8));}
        }
        byte[] result=nativeDecode(handle,pcm,language,Math.max(1,Math.min(duringCapture?2:4,Runtime.getRuntime().availableProcessors())),Math.max(1000,Math.min(timeoutMs,60000)));
        return result==null?"":new String(result,StandardCharsets.UTF_8).trim().replaceAll("\\s+"," ");
    }
    @Override public void close(){try{if(handle!=0){nativeClose(handle);handle=0;}}finally{if(ownsSlot){ownsSlot=false;SLOT.release();}}}
    private static native long nativeCreate(String path);
    private static native byte[] nativeDecode(long context,short[] pcm,String language,int threads,int timeoutMillis);
    private static native void nativeClose(long context);
}

