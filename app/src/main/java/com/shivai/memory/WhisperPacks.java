package com.shivai.memory;

import android.app.ActivityManager;
import android.content.Context;
import java.io.*;

/** The optional multilingual Small Q5 model is never bundled or uploaded.
 * Pin the provider's immutable LFS pointer, not a moving URL.
 * Source: https://huggingface.co/ggerganov/whisper.cpp/raw/fb5ed9369c26eaf08392504d8446da431e0fffb9/ggml-small-q5_1.bin */
final class WhisperPacks {
    static final String SMALL_FILE="ggml-small-q5_1.bin";
    static final long SMALL_BYTES=190085487L;
    static final String SMALL_SHA="ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb";
    static final String SMALL_DOWNLOAD="https://huggingface.co/ggerganov/whisper.cpp/resolve/fb5ed9369c26eaf08392504d8446da431e0fffb9/"+SMALL_FILE;
    static File file(Context c){return new File(new File(c.getFilesDir(),"models"),SMALL_FILE);}
    static boolean installed(Context c){File f=file(c);return f.isFile()&&f.length()==SMALL_BYTES;}
    static boolean deviceEligible(Context c){
        ActivityManager manager=(ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);
        if(manager==null||manager.isLowRamDevice()||!android.os.Process.is64Bit())return false;
        ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();manager.getMemoryInfo(info);
        // A conservative entry condition, not a guarantee of runtime capacity.
        return info.totalMem>=5L*1024*1024*1024;
    }
    static synchronized void install(Context c,InputStream input)throws IOException{
        if(!deviceEligible(c))throw new IOException("Device not eligible for Small model");
        File dst=file(c),root=dst.getParentFile();
        if(!root.exists()&&!root.mkdirs())throw new IOException("Cannot create model storage");
        if(root.getUsableSpace()<SMALL_BYTES+150L*1024*1024)throw new IOException("Not enough free space");
        File stage=new File(root,"whisper-small.partial");
        try{
            VerifiedModelPack.copy(input,stage,SMALL_BYTES,SMALL_SHA);
            // Preserve an already-valid model if selected again.
            if(installed(c))return;
            if(dst.exists()&&!dst.delete())throw new IOException("Cannot replace invalid model file");
            if(!stage.renameTo(dst))throw new IOException("Cannot activate verified model");
        }finally{stage.delete();}
    }
    static synchronized boolean remove(Context c){File f=file(c);return !f.exists()||f.delete();}
}
