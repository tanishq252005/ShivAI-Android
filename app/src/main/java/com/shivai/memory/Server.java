package com.shivai.memory;

import android.content.Context;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.appcheck.AppCheckProviderFactory;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.json.*;

/** ShivAi's own server (server/ in the repository, on Firebase). Two jobs:
 * who's who through Gemini, and passing encrypted meeting files between phones.
 * The Gemini key stays on the server. Every call proves with Firebase App Check
 * that it comes from the real app. Without a configured server, all of this is
 * hidden and the app works offline as before. */
final class Server {
    private Server(){}
    /** A problem to show the person as it is. */
    static final class Problem extends IOException{Problem(String m){super(m);}}
    static boolean configured(){return !BuildConfig.SHIVAI_SERVER.isEmpty()&&!BuildConfig.FIREBASE_APP_ID.isEmpty();}
    static void start(Context c){
        if(!configured())return;
        try{
            if(FirebaseApp.getApps(c).isEmpty())FirebaseApp.initializeApp(c,new FirebaseOptions.Builder()
                .setApplicationId(BuildConfig.FIREBASE_APP_ID).setApiKey(BuildConfig.FIREBASE_API_KEY).setProjectId(BuildConfig.FIREBASE_PROJECT_ID).build());
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(factory());
        }catch(RuntimeException e){android.util.Log.w("ShivAi","Server unavailable");}
    }
    /** Test builds use App Check's debug provider (register its token in the Firebase console). */
    private static AppCheckProviderFactory factory(){
        if(BuildConfig.DEBUG)try{
            return (AppCheckProviderFactory)Class.forName("com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory").getMethod("getInstance").invoke(null);
        }catch(ReflectiveOperationException e){/* fall through */}
        return PlayIntegrityAppCheckProviderFactory.getInstance();
    }
    private static String token()throws IOException{
        try{return Tasks.await(FirebaseAppCheck.getInstance().getAppCheckToken(false),20,TimeUnit.SECONDS).getToken();}
        catch(Exception e){throw new Problem("This copy of ShivAi could not be verified. Install it from Google Play.");}
    }
    private static HttpURLConnection open(String path,String method)throws IOException{
        HttpURLConnection h=(HttpURLConnection)new URL(BuildConfig.SHIVAI_SERVER+path).openConnection();
        h.setRequestMethod(method);h.setConnectTimeout(15000);h.setReadTimeout(60000);h.setUseCaches(false);
        h.setRequestProperty("X-Firebase-AppCheck",token());
        return h;
    }
    private static byte[] read(InputStream in,int max)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[16384];int n;
        while((n=in.read(b))>0){out.write(b,0,n);if(out.size()>max)throw new Problem("Answer too large");}
        return out.toByteArray();
    }
    private static byte[] send(HttpURLConnection h,byte[] body,String type,int max)throws IOException{
        try{
            if(body!=null){h.setDoOutput(true);h.setRequestProperty("Content-Type",type);h.setFixedLengthStreamingMode(body.length);try(OutputStream o=h.getOutputStream()){o.write(body);}}
            int code=h.getResponseCode();
            if(code==404)throw new Problem("Not found. The code may be wrong, or older than 24 hours.");
            if(code==429)throw new Problem("Today's limit is reached. Try again tomorrow.");
            if(code==401)throw new Problem("This copy of ShivAi could not be verified. Install it from Google Play.");
            if(code/100!=2)throw new Problem("The ShivAi server did not answer ("+code+"). Try again later.");
            try(InputStream in=h.getInputStream()){return read(in,max);}
        }catch(Problem p){throw p;}
        catch(IOException e){throw new Problem("Could not reach the ShivAi server. Check the internet connection.");}
        finally{h.disconnect();}
    }

    static final class Role {
        final String speaker,name,role,organisation,evidence,confidence;final boolean present;
        Role(JSONObject o){speaker=o.optString("speaker");name=o.optString("name");role=o.optString("role");organisation=o.optString("organisation");evidence=o.optString("evidence");confidence=o.optString("confidence","low");present=o.optBoolean("present",true);}
        String label(){return role+(organisation.isEmpty()?"":", "+organisation);}
    }
    /** Sends the conversation's words (no audio) to the server, which asks Gemini. */
    static String roles(List<Store.Line> lines)throws IOException{
        try{
            JSONArray rows=new JSONArray();
            for(Store.Line l:lines){if(l.text==null||l.text.trim().isEmpty())continue;rows.put(new JSONObject().put("speaker",l.displayName()).put("text",l.text));}
            byte[] body=new JSONObject().put("lines",rows).toString().getBytes(StandardCharsets.UTF_8);
            String answer=new String(send(open("/roles","POST"),body,"application/json",256*1024),StandardCharsets.UTF_8);
            return new JSONObject(answer).getJSONArray("people").toString();
        }catch(JSONException e){throw new Problem("Unexpected answer from the server");}
    }
    static List<Role> parse(String json){
        List<Role> out=new ArrayList<>();if(json==null)return out;
        try{JSONArray a=new JSONArray(json);for(int i=0;i<a.length();i++){Role r=new Role(a.getJSONObject(i));if(!r.role.isEmpty())out.add(r);}}catch(JSONException ignored){}
        return out;
    }
    /** Uploads an already encrypted meeting file; returns the server's id for it. */
    static String upload(byte[] sealed)throws IOException{
        try{return new JSONObject(new String(send(open("/meetings","POST"),sealed,"application/octet-stream",4096),StandardCharsets.UTF_8)).getString("id");}
        catch(JSONException e){throw new Problem("Unexpected answer from the server");}
    }
    static byte[] download(String id)throws IOException{
        if(!id.matches("[a-km-np-z2-9]{16}"))throw new Problem("Not found. The code may be wrong, or older than 24 hours.");
        return send(open("/meetings?id="+id,"GET"),null,null,MeetingTransfer.MAX_BYTES+1024);
    }
}
