package com.shivai.memory;

import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import android.util.Log;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;

/** The whole online flow through the app's own code, against the Firebase Auth and
 * Firestore emulators (running on the CI machine, reached at 10.0.2.2) with the real
 * security rules. Accounts, email verification, admins, events, seating, the guest's
 * table and timers, profiles, Send by code, what the rules must refuse, people met,
 * and account deletion. */
public final class OnlineFlow {
    private final Instrumentation in;
    OnlineFlow(Instrumentation in){this.in=in;}
    private static final String TAG="ShivAiOnline",HOST="10.0.2.2",PROJECT="shivai-5a2d9";
    private int failures,checks;
    private Context ctx;

    boolean runAll(){
        try{run();}catch(Throwable t){fail("unexpected",t.toString());Log.e(TAG,"crash",t);}
        Log.i(TAG,verdict());return failures==0;
    }
    String verdict(){return failures==0?"ONLINE_PASS "+checks+" checks":"ONLINE_FAIL "+failures+" of "+checks;}
    private void ok(String what){checks++;Log.i(TAG,"OK   "+what);}
    private void fail(String what,String why){checks++;failures++;Log.e(TAG,"FAIL "+what+": "+why);}
    private void check(boolean good,String what,String why){if(good)ok(what);else fail(what,why);}

    // The app's callback API, waited for from this test thread.
    private interface Call<T>{void run(EventsCloud.Done<T> ok,EventsCloud.Failed no);}
    private <T> T call(String what,Call<T> c)throws Exception{
        CountDownLatch done=new CountDownLatch(1);AtomicReference<T> value=new AtomicReference<>();AtomicReference<String> problem=new AtomicReference<>();
        in.runOnMainSync(()->c.run(v->{value.set(v);done.countDown();},m->{problem.set(m==null?"failed":m);done.countDown();}));
        if(!done.await(60,TimeUnit.SECONDS))throw new Exception(what+": timed out");
        if(problem.get()!=null)throw new Exception(what+": "+problem.get());
        return value.get();
    }
    private <T> void refused(String what,Call<T> c){
        try{call(what,c);fail(what,"was allowed, should be refused");}catch(Exception e){ok(what+" refused ("+e.getMessage()+")");}
    }
    private void refusedTask(String what,com.google.android.gms.tasks.Task<?> t){
        try{Tasks.await(t,30,TimeUnit.SECONDS);fail(what,"was allowed, should be refused");}catch(Exception e){ok(what+" refused");}
    }

    // Emulator helpers (only reachable from the CI machine).
    private String http(String method,String path,String body,boolean owner)throws IOException{
        boolean auth=path.startsWith("/emulator/v1/projects/"+PROJECT+"/oob")||path.startsWith("/identitytoolkit");
        HttpURLConnection h=(HttpURLConnection)new URL("http://"+HOST+(auth?":9099":":8080")+path).openConnection();
        h.setRequestMethod(method);if(owner)h.setRequestProperty("Authorization","Bearer owner");
        if(body!=null){h.setDoOutput(true);h.setRequestProperty("Content-Type","application/json");try(OutputStream o=h.getOutputStream()){o.write(body.getBytes("UTF-8"));}}
        int code=h.getResponseCode();InputStream in=code<400?h.getInputStream():h.getErrorStream();
        ByteArrayOutputStream out=new ByteArrayOutputStream();if(in!=null){byte[] b=new byte[8192];int n;while((n=in.read(b))>0)out.write(b,0,n);}
        if(code>=400)throw new IOException(method+" "+path+" -> "+code+" "+out);
        return out.toString("UTF-8");
    }
    /** Clicks the newest verification link the Auth emulator "sent" to this email. */
    private void clickVerification(String email)throws Exception{
        String link=null;
        for(int attempt=0;attempt<20&&link==null;attempt++){
            if(attempt>0)Thread.sleep(500);
            JSONArray codes=new JSONObject(http("GET","/emulator/v1/projects/"+PROJECT+"/oobCodes",null,false)).getJSONArray("oobCodes");
            for(int i=0;i<codes.length();i++){JSONObject c=codes.getJSONObject(i);if(email.equalsIgnoreCase(c.optString("email"))&&"VERIFY_EMAIL".equals(c.optString("requestType")))link=c.getString("oobLink");}
        }
        if(link==null)throw new Exception("no verification email for "+email);
        URL u=new URL(link.replace("127.0.0.1",HOST).replace("localhost",HOST));
        HttpURLConnection h=(HttpURLConnection)u.openConnection();h.getResponseCode();h.disconnect();
    }
    private void makeAdmin(String uid)throws IOException{
        http("POST","/v1/projects/"+PROJECT+"/databases/(default)/documents/admins?documentId="+uid,"{\"fields\":{\"role\":{\"stringValue\":\"admin\"}}}",true);
    }
    private String newAccount(String name,String email,boolean verify)throws Exception{
        in.runOnMainSync(EventsCloud::signOut);
        String uid=call("create account "+email,(ok,no)->EventsCloud.signUp(name,email,"test-pass-123",u->ok.ok(u.getUid()),no));
        if(verify){clickVerification(email);Boolean v=call("verify "+email,EventsCloud::checkVerified);check(Boolean.TRUE.equals(v),"email verified "+email,"still unverified");}
        return uid;
    }
    private void signIn(String email)throws Exception{
        in.runOnMainSync(EventsCloud::signOut);
        call("sign in "+email,(ok,no)->EventsCloud.signIn(email,"test-pass-123",u->ok.ok(u.getUid()),no));
    }
    private List<EventPlan.Round> rounds(String id)throws Exception{
        QuerySnapshot q=Tasks.await(FirebaseFirestore.getInstance().collection("events/"+id+"/rounds").get(),30,TimeUnit.SECONDS);
        List<EventPlan.Round> out=new ArrayList<>();
        for(QueryDocumentSnapshot d:q){Map<String,Integer> seats=new HashMap<>();for(Map.Entry<String,Object> e:((Map<String,Object>)d.get("seats")).entrySet())seats.put(e.getKey(),((Number)e.getValue()).intValue());
            out.add(new EventPlan.Round(((Number)d.get("n")).intValue(),((Number)d.get("start")).longValue(),((Number)d.get("end")).longValue(),seats));}
        Collections.sort(out,(a,b)->Integer.compare(a.n,b.n));return out;
    }

    private void run()throws Exception{
        ctx=in.getTargetContext();
        in.runOnMainSync(()->{
            if(FirebaseApp.getApps(ctx).isEmpty())FirebaseApp.initializeApp(ctx,new FirebaseOptions.Builder().setApplicationId("1:326849901389:android:dc9c85f047bd795ba07d04").setApiKey("test-key").setProjectId(PROJECT).build());
            FirebaseAuth.getInstance().useEmulator(HOST,9099);FirebaseFirestore.getInstance().useEmulator(HOST,8080);
        });
        long stamp=System.currentTimeMillis()%1_000_000;
        String a="asha"+stamp+"@test.example",b="bilal"+stamp+"@test.example",c="chen"+stamp+"@test.example",h="host"+stamp+"@test.example",e="eve"+stamp+"@test.example";

        // 1. A new account cannot do anything until its email is verified.
        String eve=newAccount("Eve",e,false);
        check(!EventsCloud.verified(),"new account starts unverified","was verified at once");
        this.<Void>refused("unverified account saves a profile",(ok,no)->EventsCloud.saveProfile("Eve","","","",ok,no));
        Boolean still=call("check unverified",EventsCloud::checkVerified);check(Boolean.FALSE.equals(still),"I've verified says not yet when the link was not clicked","said verified");
        clickVerification(e);check(Boolean.TRUE.equals(call("check after link",EventsCloud::checkVerified)),"verification link works","still unverified");
        this.<Void>call("verified account saves a profile",(ok,no)->EventsCloud.saveProfile("Eve","Analyst","","",ok,no));ok("verified account saves a profile");

        // 2. Profiles.
        String asha=newAccount("Asha",a,true);
        this.<Void>call("save profile",(ok,no)->EventsCloud.saveProfile("Asha Rao","Founder","ShivAi","Building offline AI",ok,no));
        EventsCloud.Profile p=call("read profile",(ok,no)->EventsCloud.profile(asha,ok::ok));
        check("Founder".equals(p.role)&&"ShivAi".equals(p.organisation),"profile saved and read back",p.role+"/"+p.organisation);
        refusedTask("editing someone else's profile",FirebaseFirestore.getInstance().document("users/"+eve).set(Collections.singletonMap("name","Hacked")));
        refusedTask("listing every user's profile",FirebaseFirestore.getInstance().collection("users").get());
        Map<String,Object> extra=new HashMap<>();extra.put("name","Asha");extra.put("admin",true);
        refusedTask("profile with a field outside the allowed list",FirebaseFirestore.getInstance().document("users/"+asha).set(extra));
        this.<String>refused("non-admin creates an event",(ok,no)->EventsCloud.create(form("Not allowed"),ok,no));
        Boolean notAdmin=call("admin check",(ok,no)->EventsCloud.isAdmin(ok));check(Boolean.FALSE.equals(notAdmin),"ordinary user is not admin","was admin");

        // 3. An admin creates an event.
        String host=newAccount("Host",h,true);makeAdmin(host);
        Boolean admin=call("admin check",(ok,no)->EventsCloud.isAdmin(ok));check(Boolean.TRUE.equals(admin),"admin recognised","not admin");
        String id=call("create event",(ok,no)->EventsCloud.create(form("Startup Mixer"),ok,no));
        check(id!=null&&id.matches("[A-HJ-NP-Z2-9]{8}"),"event created with an 8-character code",String.valueOf(id));
        refusedTask("admin changes the event's owner",FirebaseFirestore.getInstance().document("events/"+id).update(Collections.singletonMap("createdBy",asha)));

        // 4. People join with the code.
        String bilal=newAccount("Bilal",b,true),chen=newAccount("Chen",c,true);
        for(String[] who:new String[][]{{a,"Asha"},{b,"Bilal"},{c,"Chen"}}){
            signIn(who[0]);EventsCloud.EventInfo info=call("join as "+who[1],(ok,no)->EventsCloud.join(id.toLowerCase(Locale.ROOT),who[1],ok,no));
            check("Startup Mixer".equals(info.title),who[1]+" joined (code typed in lower case)",info.title);
        }
        signIn(e);EventsCloud.EventInfo eveJoin=call("join as Eve",(ok,no)->EventsCloud.join(id,"Eve",ok,no));check(eveJoin!=null,"Eve joined","");
        this.<EventsCloud.EventInfo>refused("join with a wrong code",(ok,no)->EventsCloud.join("ZZZZ2222","Eve",ok,no));
        this.<EventsCloud.EventInfo>refused("join with a malformed code",(ok,no)->EventsCloud.join("abc","Eve",ok,no));

        // 5. Before seating, a guest sees no rounds; the host seats everyone.
        signIn(a);check(rounds(id).isEmpty(),"no rounds before the host starts","had rounds");
        refusedTask("guest writes a round",FirebaseFirestore.getInstance().document("events/"+id+"/rounds/0").set(Collections.singletonMap("n",0)));
        refusedTask("guest starts the event",FirebaseFirestore.getInstance().document("events/"+id).update(Collections.singletonMap("status","live")));
        signIn(h);
        String seated=call("start event",(ok,no)->EventsCloud.seat(id,true,ok,no));check(seated.startsWith("Seated 4 people in 3 rounds"),"host seats everyone: "+seated,seated);
        List<EventPlan.Round> r=rounds(id);
        check(r.size()==3,"three conversation rounds for 10 minutes of 3-minute rounds",String.valueOf(r.size()));
        boolean limits=true;for(EventPlan.Round x:r){if(x.seats.size()!=4)limits=false;Map<Integer,Integer> n=new HashMap<>();for(int t:x.seats.values())n.merge(t,1,Integer::sum);for(int k:n.values())if(k>3)limits=false;}
        check(limits,"everyone seated each round, at most 3 per table","limits broken");
        check(r.get(0).start-System.currentTimeMillis()>30_000,"first conversation starts in about a minute","starts at "+r.get(0).start);
        String again=call("reshuffle",(ok,no)->EventsCloud.seat(id,false,ok,no));check(again.startsWith("Seated"),"host reshuffles",again);

        // 6. A guest's phone: table, tablemates, next table, the two timers.
        signIn(a);r=rounds(id);
        EventPlan.State before=EventPlan.at(r,asha,System.currentTimeMillis());
        check(before.round==-1&&before.untilStart>0&&before.nextTable>0,"before the start: countdown and first table","round "+before.round+" table "+before.nextTable);
        EventPlan.State during=EventPlan.at(r,asha,r.get(0).start+1000);
        check(during.table>0&&!during.tablemates.isEmpty()&&during.roundLeft>0&&during.totalLeft>during.roundLeft,"during round 1: table "+during.table+", tablemates "+during.tablemates.size()+", both timers","state "+during.table+"/"+during.tablemates);
        EventPlan.State second=EventPlan.at(r,asha,r.get(1).start+1000);check(second.round==1&&second.table>0,"after the shuffle: table for round 2 is "+second.table,"no table");
        Map<String,String> people=call("participants",(ok,no)->{com.google.firebase.firestore.ListenerRegistration[] w=new com.google.firebase.firestore.ListenerRegistration[1];w[0]=EventsCloud.watchParticipants(id,m->{if(m.size()>=4){w[0].remove();ok.ok(m);}});});
        check(people.containsValue("Bilal")&&people.containsValue("Chen"),"guest sees tablemates' names","names "+people.values());

        // 7. People met, saved on the phone, with search and table numbers.
        Store store=new Store(ctx);
        store.saveEvent(id,"Startup Mixer","Indore",r.get(0).start,r.get(r.size()-1).end);
        for(String[] m:EventPlan.met(r,asha,r.get(r.size()-1).end))store.saveEncounter(id,Integer.parseInt(m[1]),Integer.parseInt(m[2]),Long.parseLong(m[3]),Long.parseLong(m[4]),m[0],people.getOrDefault(m[0],"Guest"),"","");
        List<Store.Encounter> met=store.encounters("");boolean mine=false;for(Store.Encounter x:met)if(id.equals(x.eventId))mine=true;
        check(mine,"people met are saved with the event","none saved");
        String someone=null;for(Store.Encounter x:met)if(id.equals(x.eventId)){someone=x.name;break;}
        List<Store.Encounter> found=store.encounters(someone.substring(0,3).toLowerCase(Locale.ROOT));
        check(!found.isEmpty()&&found.get(0).table>0,"searching part of a name shows the table ("+someone+": table "+(found.isEmpty()?0:found.get(0).table)+")","not found");
        check(!store.metBefore(found.get(0).uid,someone,Long.MAX_VALUE).isEmpty(),"met-before lookup finds the earlier meeting","not found");

        // 8. Send by code: a 2.5 MB locked file, picked up once, then gone.
        signIn(a);byte[] sealed=new byte[2_500_000];new Random(7).nextBytes(sealed);
        String drop=Server.upload(sealed);check(drop.matches("[a-km-np-z2-9]{16}"),"meeting file sent in parts","id "+drop);
        signIn(b);byte[] got=Server.download(drop);check(Arrays.equals(got,sealed),"other phone receives the exact file","bytes differ");
        try{Server.download(drop);fail("picked-up file is deleted","could download twice");}catch(Server.Problem x){ok("picked-up file is deleted");}
        refusedTask("listing other people's meeting files",FirebaseFirestore.getInstance().collection("drops").get());
        Map<String,Object> forever=new HashMap<>();forever.put("owner",EventsCloud.uid());forever.put("created",System.currentTimeMillis());forever.put("parts",1);
        forever.put("expireAt",new com.google.firebase.Timestamp(new java.util.Date(System.currentTimeMillis()+30L*24*3600_000L)));
        refusedTask("a code file that never expires",FirebaseFirestore.getInstance().document("drops/abcdefghjkmnpqrs").set(forever));

        // 9. Ending the event, then deleting an account.
        signIn(h);this.<Void>call("end event",(ok,no)->EventsCloud.end(id,ok,no));ok("host ends the event");
        String late="late"+stamp+"@test.example";newAccount("Late",late,true);
        this.<EventsCloud.EventInfo>refused("joining an ended event",(ok,no)->EventsCloud.join(id,"Late",ok,no));
        signIn(e);this.<Void>call("delete account",EventsCloud::deleteAccount);ok("account deleted");
        in.runOnMainSync(EventsCloud::signOut);
        this.<com.google.firebase.auth.FirebaseUser>refused("signing in to a deleted account",(ok,no)->EventsCloud.signIn(e,"test-pass-123",ok,no));
        DocumentSnapshot gone=null;
        try{signIn(a);gone=Tasks.await(FirebaseFirestore.getInstance().document("users/"+eve).get(),30,TimeUnit.SECONDS);}catch(Exception x){/* reported below */}
        check(gone!=null&&!gone.exists(),"deleted account's profile is gone","still there");
    }
    private static Map<String,Object> form(String title){
        Map<String,Object> m=new HashMap<>();m.put("title",title);m.put("venue","Indore");m.put("tables",2);m.put("perTable",3);
        m.put("totalMinutes",10);m.put("roundMinutes",3);m.put("shuffle",true);return m;
    }
}
