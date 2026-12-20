package com.shivai.memory;

import android.content.Context;
import java.io.*;
import java.util.zip.*;

final class Models {
    static final String EN="en-in", HI="hi-in", AUTO="auto", SPK="spk";
    static String label(String lang){return HI.equals(lang)?"Hindi":AUTO.equals(lang)?"Auto (experimental)":"English (IN)";}
    private static boolean hasModel(File dir, String id) {
        return SPK.equals(id) ? new File(dir,"final.ext.raw").isFile() : new File(dir,"am/final.mdl").isFile();
    }
    static File unpack(Context context, String id) throws IOException {
        File root = new File(context.getFilesDir(),"models");
        if (!root.exists() && !root.mkdirs()) throw new IOException("Cannot create model storage");
        File target = new File(root,id);
        if (hasModel(target,id)) return target;
        File stage = new File(root,id+".partial");
        remove(stage);
        if (!stage.mkdirs()) throw new IOException("Cannot prepare model");
        byte[] buffer=new byte[65536];
        long size=0;
        try (ZipInputStream zin=new ZipInputStream(new BufferedInputStream(context.getAssets().open("models/"+id+".zip")))) {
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

