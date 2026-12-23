package com.shivai.memory;

import android.content.Context;
import java.io.*;
import java.util.zip.*;

final class Models {
    static final String EN="en-in", HI="hi-in", MIX="hi-en", SPK="spk";
    static String label(String lang){return HI.equals(lang)?"Hindi":EN.equals(lang)?"English":"Hinglish";}
    private static boolean hasModel(File dir, String id) {
        return SPK.equals(id) ? new File(dir,"final.ext.raw").isFile() : new File(dir,"am/final.mdl").isFile();
    }
    static final String HI_PACK="vosk-model-small-hi-0.22.zip";
    static final long HI_PACK_BYTES=44458845L;
    static final String HI_PACK_SHA="7c50a10866889f0ac21d912c20537a055a597ed09fc1d3e5bcd798f9f0017e48";
    static boolean available(Context context,String id){
        if(hasModel(new File(new File(context.getFilesDir(),"models"),id),id))return true;
        try(InputStream in=context.getAssets().open("models/"+id+".zip")){return true;}
        catch(IOException e){return packed(context,id)!=null;}
    }
    static synchronized void installHindi(Context context,InputStream input)throws IOException{
        File root=new File(context.getFilesDir(),"models");
        if(!root.exists()&&!root.mkdirs())throw new IOException("Cannot prepare storage");
        if(hasModel(new File(root,HI),HI))return;
        if(root.getUsableSpace()<HI_PACK_BYTES+150L*1024*1024)throw new IOException("Not enough space");
        File packed=new File(root,"import-hi.partial");
        try{
            VerifiedModelPack.copy(input,packed,HI_PACK_BYTES,HI_PACK_SHA);
            try(InputStream in=new BufferedInputStream(new FileInputStream(packed))){unpackStream(context,HI,in);}
        }finally{packed.delete();}
    }
    static synchronized File unpack(Context context, String id) throws IOException {
        File target=new File(new File(context.getFilesDir(),"models"),id);
        if(hasModel(target,id))return target;
        InputStream source;
        try{source=context.getAssets().open("models/"+id+".zip");}
        catch(IOException e){File f=packed(context,id);if(f==null)throw e;source=new FileInputStream(f);}
        try(InputStream in=source){return unpackStream(context,id,in);}
    }
    /** In the Play build the English draft model travels in the English pack. */
    private static File packed(Context context,String id){
        if(!EN.equals(id))return null;
        File d=PlayPacks.folder(context,PlayPacks.ENGLISH);File f=d==null?null:new File(d,id+".zip");
        return f!=null&&f.isFile()?f:null;
    }
    private static File unpackStream(Context context,String id,InputStream input)throws IOException {
        File root = new File(context.getFilesDir(),"models");
        if (!root.exists() && !root.mkdirs()) throw new IOException("Cannot create model storage");
        File target = new File(root,id);
        if (hasModel(target,id)) return target;
        File stage = new File(root,id+".partial");
        remove(stage);
        if (!stage.mkdirs()) throw new IOException("Cannot prepare model");
        byte[] buffer=new byte[65536];
        long size=0;
        try (ZipInputStream zin=new ZipInputStream(new BufferedInputStream(input))) {
            ZipEntry entry;
            while((entry=zin.getNextEntry())!=null){
                String name=entry.getName();
                int separator=name.indexOf('/');
                if(separator<0) continue;
                name=name.substring(separator+1);
                if(name.isEmpty()) continue;
                File file=new File(stage,name);
                if(!file.getCanonicalPath().startsWith(stage.getCanonicalPath()+File.separator)) throw new IOException("Unsafe model package");
                if(entry.isDirectory()) { if(!file.exists() && !file.mkdirs()) throw new IOException("Cannot create model path"); continue; }
                if(!file.getParentFile().exists()&&!file.getParentFile().mkdirs()) throw new IOException("Cannot create model path");
                try(OutputStream out=new BufferedOutputStream(new FileOutputStream(file))){
                    int n; while((n=zin.read(buffer))!=-1){ size+=n; if(size>900L*1024*1024) throw new IOException("Model too large"); out.write(buffer,0,n); }
                }
            }
            if (!hasModel(stage,id)) throw new IOException("Invalid model pack: "+id);
            remove(target);
            if(!stage.renameTo(target)) throw new IOException("Cannot activate model");
            return target;
        } catch(IOException e) { remove(stage); throw e; }
    }
    static void remove(File file) {
        if(file.isDirectory()) {File[] files=file.listFiles();if(files!=null)for(File f:files)remove(f);}
        file.delete();
    }
}

