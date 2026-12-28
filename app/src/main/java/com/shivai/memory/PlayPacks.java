package com.shivai.memory;

import android.app.Activity;
import android.content.Context;
import android.content.res.AssetManager;
import com.google.android.play.core.assetpacks.AssetPackLocation;
import com.google.android.play.core.assetpacks.AssetPackManager;
import com.google.android.play.core.assetpacks.AssetPackManagerFactory;
import com.google.android.play.core.assetpacks.AssetPackState;
import com.google.android.play.core.assetpacks.AssetPackStateUpdateListener;
import java.io.*;
import java.util.Collections;

/** The English and Hindi accuracy models are Google Play asset packs that Play
 * downloads the first time someone chooses that language, which keeps the
 * install small. The app itself never goes online: Google Play fetches them.
 * Full test builds carry the models inside the app, which is checked first. */
final class PlayPacks {
    static final String ENGLISH="english", HINDI="hindi";
    static final class Source {
        /** Null when the files are on disk rather than inside the app. */
        final AssetManager assets;final String dir;
        Source(AssetManager a,String d){assets=a;dir=d;}
    }
    static String label(String pack){return ENGLISH.equals(pack)?"English accuracy pack (about 165 MB)":"Hindi accuracy pack (about 130 MB)";}
    private static String probe(String pack){return ENGLISH.equals(pack)?"parakeet-encoder.int8.onnx":"indic-hi.int8.onnx";}
    static Source find(Context c,String pack){
        try(InputStream in=c.getAssets().open("models/"+probe(pack))){return new Source(c.getAssets(),"models/");}
        catch(IOException e){/* not inside the app */}
        File d=folder(c,pack);
        return d==null?null:new Source(null,d.getAbsolutePath()+File.separator);
    }
    static boolean ready(Context c,String pack){return find(c,pack)!=null;}
    /** Whether the pack holds this file (inside the app or on disk). */
    static boolean has(Source s,String name){
        if(s==null)return false;
        if(s.assets!=null){try(InputStream in=s.assets.open(s.dir+name)){return true;}catch(IOException e){return false;}}
        return new File(s.dir+name).isFile();
    }
    /** The pack's models folder on disk once Play has installed it, else null. */
    static File folder(Context c,String pack){
        try{
            AssetPackLocation l=manager(c).getPackLocation(pack);
            if(l==null||l.assetsPath()==null)return null;
            File d=new File(l.assetsPath(),"models");
            return new File(d,probe(pack)).isFile()?d:null;
        }catch(RuntimeException | LinkageError e){return null;}
    }
    private static AssetPackManager manager(Context c){return AssetPackManagerFactory.getInstance(c.getApplicationContext());}
    static AssetPackStateUpdateListener listen(Context c,AssetPackStateUpdateListener l){
        try{manager(c).registerListener(l);}catch(RuntimeException | LinkageError e){return null;}
        return l;
    }
    static void stop(Context c,AssetPackStateUpdateListener l){
        if(l==null)return;
        try{manager(c).unregisterListener(l);}catch(RuntimeException | LinkageError ignored){}
    }
    /** Asks Google Play for the pack. Progress arrives through the listener. */
    static void fetch(Context c,String pack,Runnable failed){
        try{manager(c).fetch(Collections.singletonList(pack)).addOnFailureListener(e->failed.run());}
        catch(RuntimeException | LinkageError e){failed.run();}
    }
    /** Large downloads on mobile data need the person's yes in Play's own dialog. */
    static void confirm(Activity a){
        // Called by name: the other overload's androidx type is not part of this app.
        try{AssetPackManager m=manager(a);m.getClass().getMethod("showConfirmationDialog",Activity.class).invoke(m,a);}
        catch(ReflectiveOperationException | RuntimeException | LinkageError ignored){}
    }
    static int percent(AssetPackState s){
        long total=s.totalBytesToDownload();return total<=0?0:(int)Math.min(100,100*s.bytesDownloaded()/total);
    }
}
