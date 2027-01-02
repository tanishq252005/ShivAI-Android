package com.shivai.memory;

import android.content.Context;
import com.google.android.gms.tasks.Tasks;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.ai.FirebaseAI;
import com.google.firebase.ai.java.GenerativeModelFutures;
import com.google.firebase.ai.type.Content;
import com.google.firebase.ai.type.GenerateContentResponse;
import com.google.firebase.ai.type.GenerativeBackend;
import com.google.firebase.appcheck.AppCheckProviderFactory;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.Blob;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.WriteBatch;
import java.io.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.json.*;

/** ShivAi's online features, all on Firebase's free plan:
 * - Who's who: Gemini through Firebase AI Logic (no key inside the app; App Check guards it).
 * - Send by code: an end-to-end encrypted meeting file passed through Firestore,
 *   deleted when picked up. After 24 hours it can no longer be opened, and the sending
 *   phone deletes its own unclaimed files the next time it is online. Each file also carries
 *   expireAt, so a Firestore TTL policy on drops and parts can delete leftovers server-side.
 * Without the Firebase settings all of this is hidden and the app works offline. */
final class Server {
    private Server(){}
    /** Gemini models to try, newest first; the first one this project can use answers. */
    private static final String[] MODELS={"gemini-4-hydrogen","gemini-3.5-flash-lite","gemini-2.5-flash-lite"};
    static final long LIFETIME_MS=24*3600_000L;
    private static final int PART=900*1024;
    static final class Problem extends IOException{Problem(String m){super(m);}}
    private static Context app;
    /** This phone's own code files, by id, with the time each was sent. */
    private static final String SENT="shivai-sent-codes";
    static boolean configured(){return !BuildConfig.FIREBASE_APP_ID.isEmpty()&&!BuildConfig.FIREBASE_API_KEY.isEmpty();}
    static void start(Context c){
        app=c.getApplicationContext();
        if(!configured())return;
        try{
            if(FirebaseApp.getApps(c).isEmpty())FirebaseApp.initializeApp(c,new FirebaseOptions.Builder()
                .setApplicationId(BuildConfig.FIREBASE_APP_ID).setApiKey(BuildConfig.FIREBASE_API_KEY).setProjectId(BuildConfig.FIREBASE_PROJECT_ID).build());
            if(BuildConfig.DEBUG)testToken(c);
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(factory());
        }catch(RuntimeException e){android.util.Log.w("ShivAi","Firebase unavailable");}
    }
    /** Test builds only: the App Check debug token, made here so Settings can show it for
     * registering in the Firebase console (App Check > Manage debug tokens). Each install has its own. */
    static String testToken(Context c){
        if(!BuildConfig.DEBUG||!configured())return null;
        try{
            String store="com.google.firebase.appcheck.debug.store."+FirebaseApp.getInstance().getPersistenceKey(),key="com.google.firebase.appcheck.debug.DEBUG_SECRET";
            android.content.SharedPreferences p=c.getSharedPreferences(store,Context.MODE_PRIVATE);
            String t=p.getString(key,null);
            if(t==null){t=java.util.UUID.randomUUID().toString();p.edit().putString(key,t).apply();}
            return t;
        }catch(RuntimeException e){return null;}
    }
    /** Test builds use App Check's debug provider (register its token in the Firebase console). */
    private static AppCheckProviderFactory factory(){
        if(BuildConfig.DEBUG)try{
            return (AppCheckProviderFactory)Class.forName("com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory").getMethod("getInstance").invoke(null);
        }catch(ReflectiveOperationException e){/* fall through */}
        return PlayIntegrityAppCheckProviderFactory.getInstance();
    }

    static final class Role {
        final String speaker,name,role,organisation,evidence,confidence;final boolean present;
        Role(JSONObject o){speaker=o.optString("speaker");name=o.optString("name");role=o.optString("role");organisation=o.optString("organisation");evidence=o.optString("evidence");confidence=o.optString("confidence","low");present=o.optBoolean("present",true);}
        String label(){return role+(organisation.isEmpty()?"":", "+organisation);}
    }
    /** Asks Gemini for roles. Runs off the main thread. Only words are sent, never audio. */
    static String roles(List<Store.Line> lines)throws IOException{
        List<String[]> rows=new ArrayList<>();
        for(Store.Line l:lines)if(l.text!=null&&!l.text.trim().isEmpty())rows.add(new String[]{l.displayName(),l.text});
        if(rows.isEmpty())throw new Problem("This conversation has no words yet.");
        String prompt=RoleCheck.prompt(rows),reply=null;IOException last=null;
        for(String model:MODELS){
            try{
                GenerativeModelFutures g=GenerativeModelFutures.from(FirebaseAI.getInstance(GenerativeBackend.googleAI()).generativeModel(model));
                ListenableFuture<GenerateContentResponse> f=g.generateContent(new Content.Builder().addText(prompt).build());
                reply=f.get(90,TimeUnit.SECONDS).getText();break;
            }catch(Exception e){
                String m=String.valueOf(e.getMessage()).toLowerCase(Locale.ROOT);
                if(m.contains("quota")||m.contains("429")||m.contains("resource_exhausted"))throw new Problem("Today's free Gemini limit is reached. Try again tomorrow.");
                if(m.contains("app check")||m.contains("appcheck")||m.contains("unauthenticated"))throw new Problem("This copy of ShivAi could not be verified. Install it from Google Play.");
                last=new Problem("Gemini did not answer. Check the internet connection and try again.");
            }
        }
        if(reply==null)throw last;
        try{
            JSONArray people=new JSONObject(RoleCheck.json(reply)).optJSONArray("people"),kept=new JSONArray();
            if(people!=null)for(int i=0;i<people.length()&&i<60;i++){
                JSONObject p=people.optJSONObject(i);if(p==null)continue;
                // A role without words that are really in the conversation is a guess: drop it.
                // It must also be said by the person it is about (unless they were only mentioned).
                if(!RoleCheck.keep(p.optString("speaker"),p.optBoolean("present",true),p.optString("role"),p.optString("evidence"),rows))continue;
                kept.put(p);
            }
            return kept.toString();
        }catch(JSONException e){throw new Problem("Gemini's answer could not be read. Try again.");}
    }
    static List<Role> parse(String json){
        List<Role> out=new ArrayList<>();if(json==null)return out;
        try{JSONArray a=new JSONArray(json);for(int i=0;i<a.length();i++){Role r=new Role(a.getJSONObject(i));if(!r.role.isEmpty())out.add(r);}}catch(JSONException ignored){}
        return out;
    }

    private static final String ALPHABET="abcdefghijkmnpqrstuvwxyz23456789";
    private static String newId(){SecureRandom r=new SecureRandom();StringBuilder b=new StringBuilder();for(int i=0;i<16;i++)b.append(ALPHABET.charAt(r.nextInt(32)));return b.toString();}
    private static <T> T await(com.google.android.gms.tasks.Task<T> t,String failure)throws Problem{
        try{return Tasks.await(t,60,TimeUnit.SECONDS);}catch(Exception e){
            String m=String.valueOf(e.getMessage()).toLowerCase(Locale.ROOT);
            if(m.contains("permission"))throw new Problem("Sign in on the Events tab first.");
            if(m.contains("resource_exhausted")||m.contains("quota"))throw new Problem("Today's free limit is reached. Try again tomorrow.");
            throw new Problem(failure);
        }
    }
    /** Uploads an already encrypted meeting file; returns its id. Needs a signed-in account. */
    static String upload(byte[] sealed)throws IOException{
        String me=EventsCloud.uid();if(me==null||!EventsCloud.verified())throw new Problem("Sign in on the Events tab first, and verify your email.");
        FirebaseFirestore db=FirebaseFirestore.getInstance();String id=newId();
        int parts=(sealed.length+PART-1)/PART;
        long now=System.currentTimeMillis();Timestamp expires=new Timestamp(new Date(now+LIFETIME_MS));
        WriteBatch b=db.batch();Map<String,Object> head=new HashMap<>();head.put("owner",me);head.put("created",now);head.put("parts",parts);head.put("expireAt",expires);
        b.set(db.document("drops/"+id),head);
        for(int i=0;i<parts;i++){Map<String,Object> m=new HashMap<>();m.put("data",Blob.fromBytes(Arrays.copyOfRange(sealed,i*PART,Math.min(sealed.length,(i+1)*PART))));m.put("expireAt",expires);b.set(db.document("drops/"+id+"/parts/"+i),m);}
        await(b.commit(),"Could not send it. Check the internet connection.");
        if(app!=null)app.getSharedPreferences(SENT,Context.MODE_PRIVATE).edit().putLong(id,now).apply();
        sweep();
        return id;
    }
    /** Downloads and then deletes a meeting file. */
    static byte[] download(String id)throws IOException{
        if(!id.matches("[a-km-np-z2-9]{16}"))throw new Problem("Not found. The code may be wrong, or older than 24 hours.");
        if(EventsCloud.uid()==null||!EventsCloud.verified())throw new Problem("Sign in on the Events tab first, and verify your email.");
        FirebaseFirestore db=FirebaseFirestore.getInstance();
        DocumentSnapshot head=await(db.document("drops/"+id).get(),"Could not reach the server. Check the internet connection.");
        Object created=head.get("created"),parts=head.get("parts");
        if(!head.exists()||!(created instanceof Number)||!(parts instanceof Number)||System.currentTimeMillis()-((Number)created).longValue()>LIFETIME_MS){
            if(head.exists())deleteDrop(db,id);
            throw new Problem("Not found. The code may be wrong, or older than 24 hours.");
        }
        int n=Math.min(8,((Number)parts).intValue());ByteArrayOutputStream out=new ByteArrayOutputStream();
        for(int i=0;i<n;i++){
            Object data=await(db.document("drops/"+id+"/parts/"+i).get(),"Could not download it. Try again.").get("data");
            if(!(data instanceof Blob))throw new Problem("The meeting file is incomplete. Ask for a new code.");
            byte[] chunk=((Blob)data).toBytes();out.write(chunk,0,chunk.length);
        }
        deleteDrop(db,id);sweep();
        return out.toByteArray();
    }
    /** Deletes a code file and all its parts (deleting a part that is not there is harmless). */
    private static com.google.android.gms.tasks.Task<Void> deleteDrop(FirebaseFirestore db,String id){
        WriteBatch b=db.batch();for(int i=0;i<8;i++)b.delete(db.document("drops/"+id+"/parts/"+i));b.delete(db.document("drops/"+id));return b.commit();
    }
    /** Deletes this phone's own code files that nobody picked up within 24 hours.
     * Runs in the background; an id stays on the list until its deletion succeeds. */
    static void sweep(){
        if(app==null||!configured()||EventsCloud.uid()==null||!EventsCloud.verified())return;
        try{
            android.content.SharedPreferences p=app.getSharedPreferences(SENT,Context.MODE_PRIVATE);long now=System.currentTimeMillis();
            FirebaseFirestore db=FirebaseFirestore.getInstance();
            for(Map.Entry<String,?> e:new HashMap<>(p.getAll()).entrySet()){
                final String id=e.getKey();
                if(!(e.getValue() instanceof Long)||!id.matches("[a-km-np-z2-9]{16}")){p.edit().remove(id).apply();continue;}
                if(now-(Long)e.getValue()<LIFETIME_MS)continue;
                deleteDrop(db,id).addOnSuccessListener(x->p.edit().remove(id).apply());
            }
        }catch(RuntimeException e){android.util.Log.w("ShivAi","Old codes will be removed next time");}
    }
}
