package com.shivai.memory;

import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.functions.FirebaseFunctionsException;
import java.util.*;

/** Accounts, profiles and events on the ShivAi Firebase project. Callbacks run
 * on the main thread. Used only when the server is configured. */
final class EventsCloud {
    private EventsCloud(){}
    interface Done<T>{void ok(T value);}
    interface Failed{void failed(String message);}

    static FirebaseUser user(){try{return FirebaseAuth.getInstance().getCurrentUser();}catch(RuntimeException e){return null;}}
    static String uid(){FirebaseUser u=user();return u==null?null:u.getUid();}
    private static FirebaseFirestore db(){return FirebaseFirestore.getInstance();}
    private static String reason(Exception e,String fallback){
        if(e instanceof FirebaseFunctionsException&&e.getMessage()!=null)return e.getMessage();
        String m=e==null?null:e.getMessage();
        if(m!=null&&m.contains("password is invalid")||m!=null&&m.contains("INVALID_LOGIN_CREDENTIALS")||m!=null&&m.contains("credential is incorrect"))return "Wrong email or password.";
        if(m!=null&&m.contains("no user record"))return "No account with this email. Create one first.";
        if(m!=null&&m.contains("already in use"))return "An account with this email exists. Sign in instead.";
        if(m!=null&&m.contains("at least 6 characters"))return "Use a password of at least 6 characters.";
        if(m!=null&&m.contains("badly formatted"))return "Check the email address.";
        if(m!=null&&(m.contains("network")||m.contains("Unable to resolve")))return "No internet connection.";
        return fallback;
    }
    private static <T> void run(Task<T> t,Done<T> ok,Failed no,String fallback){
        t.addOnSuccessListener(ok::ok).addOnFailureListener(e->no.failed(reason(e,fallback)));
    }

    // Accounts
    static void signIn(String email,String password,Done<FirebaseUser> ok,Failed no){
        run(FirebaseAuth.getInstance().signInWithEmailAndPassword(email.trim(),password),r->ok.ok(r.getUser()),no,"Could not sign in.");
    }
    static void signUp(String name,String email,String password,Done<FirebaseUser> ok,Failed no){
        run(FirebaseAuth.getInstance().createUserWithEmailAndPassword(email.trim(),password),r->{
            FirebaseUser u=r.getUser();
            u.updateProfile(new UserProfileChangeRequest.Builder().setDisplayName(name).build());
            saveProfile(name,"","","",x->ok.ok(u),no);
        },no,"Could not create the account.");
    }
    static void resetPassword(String email,Done<Void> ok,Failed no){run(FirebaseAuth.getInstance().sendPasswordResetEmail(email.trim()),ok,no,"Could not send the email.");}
    static void signOut(){try{FirebaseAuth.getInstance().signOut();}catch(RuntimeException ignored){}}
    static void isAdmin(Done<Boolean> ok){
        String id=uid();if(id==null){ok.ok(false);return;}
        db().document("admins/"+id).get().addOnSuccessListener(s->ok.ok(s.exists())).addOnFailureListener(e->ok.ok(false));
    }

    // Profiles (name, role, organisation, about) that tablemates see.
    static final class Profile{String name="",role="",organisation="",about="";
        String about(){return role+(organisation.isEmpty()?"":(role.isEmpty()?"":", ")+organisation);}}
    static Profile profile(DocumentSnapshot s){
        Profile p=new Profile();if(s==null||!s.exists())return p;
        p.name=val(s,"name");p.role=val(s,"role");p.organisation=val(s,"organisation");p.about=val(s,"about");return p;
    }
    private static String val(DocumentSnapshot s,String k){Object v=s.get(k);return v==null?"":v.toString();}
    static void profile(String id,Done<Profile> ok){db().document("users/"+id).get().addOnSuccessListener(s->ok.ok(profile(s))).addOnFailureListener(e->ok.ok(new Profile()));}
    static void saveProfile(String name,String role,String organisation,String about,Done<Void> ok,Failed no){
        String id=uid();if(id==null){no.failed("Sign in first.");return;}
        Map<String,Object> m=new HashMap<>();m.put("name",clip(name,80));m.put("role",clip(role,60));m.put("organisation",clip(organisation,80));m.put("about",clip(about,500));m.put("updatedAt",FieldValue.serverTimestamp());
        run(db().document("users/"+id).set(m),ok,no,"Could not save the profile.");
    }
    private static String clip(String s,int n){s=s==null?"":s.trim();return s.length()>n?s.substring(0,n):s;}

    // Events
    static final class EventInfo{String id,title,venue,status,createdBy;long tables,perTable,totalMinutes,roundMinutes,startsAt,endsAt;boolean shuffle;}
    static EventInfo event(DocumentSnapshot s){
        EventInfo e=new EventInfo();e.id=s.getId();e.title=val(s,"title");e.venue=val(s,"venue");e.status=val(s,"status");e.createdBy=val(s,"createdBy");
        e.tables=num(s,"tables");e.perTable=num(s,"perTable");e.totalMinutes=num(s,"totalMinutes");e.roundMinutes=num(s,"roundMinutes");e.startsAt=num(s,"startsAt");e.endsAt=num(s,"endsAt");
        e.shuffle=Boolean.TRUE.equals(s.getBoolean("shuffle"));return e;
    }
    private static long num(DocumentSnapshot s,String k){Object v=s.get(k);return v instanceof Number?((Number)v).longValue():0;}
    static String cleanCode(String code){return code==null?"":code.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]","");}
    static void join(String code,String name,Done<EventInfo> ok,Failed no){
        String id=cleanCode(code),me=uid();
        if(me==null){no.failed("Sign in first.");return;}
        if(!id.matches("[A-HJ-NP-Z2-9]{8}")){no.failed("An event code has 8 letters and numbers.");return;}
        db().document("events/"+id).get().addOnSuccessListener(s->{
            if(!s.exists()){no.failed("No event with this code.");return;}
            EventInfo e=event(s);if("ended".equals(e.status)){no.failed("This event has ended.");return;}
            Map<String,Object> m=new HashMap<>();m.put("name",clip(name,80));m.put("joinedAt",FieldValue.serverTimestamp());
            run(db().document("events/"+id+"/participants/"+me).set(m),x->ok.ok(e),no,"Could not join.");
        }).addOnFailureListener(e->no.failed(reason(e,"Could not find the event.")));
    }
    static ListenerRegistration watchEvent(String id,Done<EventInfo> ok){
        return db().document("events/"+id).addSnapshotListener((s,e)->{if(s!=null&&s.exists())ok.ok(event(s));});
    }
    static ListenerRegistration watchRounds(String id,Done<List<EventPlan.Round>> ok){
        return db().collection("events/"+id+"/rounds").addSnapshotListener((q,e)->{
            if(q==null)return;List<EventPlan.Round> out=new ArrayList<>();
            for(QueryDocumentSnapshot d:q){
                Map<String,Integer> seats=new HashMap<>();Object raw=d.get("seats");
                if(raw instanceof Map)for(Map.Entry<?,?> x:((Map<?,?>)raw).entrySet())if(x.getValue() instanceof Number)seats.put(String.valueOf(x.getKey()),((Number)x.getValue()).intValue());
                out.add(new EventPlan.Round((int)num(d,"n"),num(d,"start"),num(d,"end"),seats));
            }
            ok.ok(out);
        });
    }
    static ListenerRegistration watchParticipants(String id,Done<Map<String,String>> ok){
        return db().collection("events/"+id+"/participants").addSnapshotListener((q,e)->{
            if(q==null)return;Map<String,String> out=new TreeMap<>();for(QueryDocumentSnapshot d:q)out.put(d.getId(),val(d,"name"));ok.ok(out);
        });
    }
    private static <T> void call(String name,Map<String,Object> data,Done<Map<?,?>> ok,Failed no){
        FirebaseFunctions.getInstance("asia-south1").getHttpsCallable(name).call(data)
            .addOnSuccessListener(r->ok.ok(r.getData() instanceof Map?(Map<?,?>)r.getData():new HashMap<>()))
            .addOnFailureListener(e->no.failed(reason(e,"The server did not answer. Try again.")));
    }
    static void create(Map<String,Object> settings,Done<String> ok,Failed no){call("createEvent",settings,r->ok.ok(String.valueOf(r.get("id"))),no);}
    static void start(String id,Done<Map<?,?>> ok,Failed no){call("startEvent",Collections.singletonMap("eventId",id),ok,no);}
    static void reshuffle(String id,Done<Map<?,?>> ok,Failed no){call("reshuffleEvent",Collections.singletonMap("eventId",id),ok,no);}
    static void end(String id,Done<Map<?,?>> ok,Failed no){call("endEvent",Collections.singletonMap("eventId",id),ok,no);}
}
