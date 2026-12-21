package com.shivai.memory;

import android.content.Context;
import java.io.*;

/** Optional, pinned community ONNX export of AI4Bharat IndicConformer.
 * No automatic download, no model in the base APK, no audio upload. */
final class HindiPack {
    static final String FILE="indic-hi-ctc-int8.onnx";
    static final String TOKENS="indic-hi-tokens.txt";
    static final long BYTES=137507239L;
    static final String SHA="00da0b531b40ca5e85047d228be4737d3d2b2a7c3b02cb47b43c74a512a7db3e";
    static final String TOKENS_SHA="152e58dc9469feb8f74fb006245616ad7cd91b3f7a5ace72ec53f970db10c981";
    static final String DOWNLOAD="https://huggingface.co/daxpatel235/sherpa-onnx-indicconformer-hi-ctc-int8/resolve/a8ffc1367991f55519533c4f83f5bc383a7a35a4/model.int8.onnx";
    static File model(Context c){return new File(new File(c.getFilesDir(),"models"),FILE);}
    static boolean installed(Context c){File f=model(c);return f.isFile()&&f.length()==BYTES;}
    static boolean eligible(Context c){return WhisperPacks.deviceEligible(c);}
    static boolean active(Context c){return installed(c)&&eligible(c)&&c.getSharedPreferences("indic-hi",0).getBoolean("enabled",false);}
    static void enable(Context c,boolean value){c.getSharedPreferences("indic-hi",0).edit().putBoolean("enabled",value&&installed(c)&&eligible(c)).apply();}
    static synchronized void install(Context c,InputStream in)throws IOException{
        if(!eligible(c))throw new IOException("Device not eligible");
        File file=model(c),root=file.getParentFile();
        if(!root.exists()&&!root.mkdirs())throw new IOException("Cannot create model storage");
        if(root.getUsableSpace()<BYTES+150L*1024*1024)throw new IOException("Not enough storage");
        File stage=new File(root,FILE+".partial");
        try{
            VerifiedModelPack.copy(in,stage,BYTES,SHA);
            if(installed(c))return;
            if(file.exists()&&!file.delete())throw new IOException("Cannot replace model");
            if(!stage.renameTo(file))throw new IOException("Cannot activate model");
        }finally{stage.delete();}
    }
    static synchronized File tokens(Context c)throws IOException{
        File root=model(c).getParentFile(),dst=new File(root,TOKENS),stage=new File(root,TOKENS+".partial");
        try(InputStream in=c.getAssets().open(TOKENS)){
            VerifiedModelPack.copy(in,stage,2700,TOKENS_SHA);
            if(dst.exists()&&!dst.delete())throw new IOException("Cannot replace tokenizer");
            if(!stage.renameTo(dst))throw new IOException("Cannot activate tokenizer");
            return dst;
        }finally{stage.delete();}
    }
    static synchronized boolean remove(Context c){enable(c,false);File file=model(c),tokens=new File(file.getParentFile(),TOKENS);tokens.delete();return !file.exists()||file.delete();}
}
