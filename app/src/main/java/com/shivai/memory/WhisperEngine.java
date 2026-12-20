package com.shivai.memory;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class WhisperEngine implements AutoCloseable {
    static final String ASSET="models/ggml-base-q5_1.bin";
    static final long SIZE=59707625L;
    private long handle; private static final Object MODEL_LOCK=new Object();
    static { System.loadLibrary("shivai_whisper"); }
    WhisperEngine(Context context)throws IOException{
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
    }
    String decode(File audio,String language)throws IOException{
        int bytes=(int)audio.length();
        if(bytes<3200||bytes>30*16000*2||bytes%2!=0)throw new IOException("Invalid PCM segment");
        short[] pcm=new short[bytes/2];
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(audio)))){
            for(int i=0;i<pcm.length;i++){int lo=in.readUnsignedByte(),hi=in.readUnsignedByte();pcm[i]=(short)(lo|(hi<<8));}
        }
        byte[] result=nativeDecode(handle,pcm,language,Math.max(1,Math.min(4,Runtime.getRuntime().availableProcessors()-1)),60000);
        return result==null?"":new String(result,StandardCharsets.UTF_8).trim().replaceAll("\\s+"," ");
    }
    @Override public void close(){if(handle!=0){nativeClose(handle);handle=0;}}
    private static native long nativeCreate(String path);
    private static native byte[] nativeDecode(long context,short[] pcm,String language,int threads,int timeoutMillis);
    private static native void nativeClose(long context);
}

