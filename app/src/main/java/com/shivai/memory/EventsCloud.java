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
        if(e!=null&&e.getMessage()!=null&&e.getMessage().contains("PERMISSION_DENIED"))return fallback;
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
            // The email must be confirmed before the account can be used (the database rules check it too).
            u.sendEmailVerification().addOnCompleteListener(x->ok.ok(u));
        },no,"Could not create the account.");
    }
    static boolean verified(){FirebaseUser u=user();return u!=null&&u.isEmailVerified();}
    static void sendVerification(Done<Void> ok,Failed no){FirebaseUser u=user();if(u==null){no.failed("Sign in first.");return;}run(u.sendEmailVerification(),ok,no,"Could not send the email. Try again in a minute.");}
    /** Checks again whether the link was clicked, and refreshes the sign-in so the database sees it. */
    static void checkVerified(Done<Boolean> ok,Failed no){
        FirebaseUser u=user();if(u==null){no.failed("Sign in first.");return;}
        u.reload().addOnSuccessListener(x->{
            FirebaseUser fresh=user();
            if(fresh==null||!fresh.isEmailVerified()){ok.ok(false);return;}
            fresh.getIdToken(true).addOnSuccessListener(t->ok.ok(true)).addOnFailureListener(e->ok.ok(true));
        }).addOnFailureListener(e->no.failed(reason(e,"Could not check. Try again.")));
    }
    static void resetPassword(String email,Done<Void> ok,Failed no){run(FirebaseAuth.getInstance().sendPasswordResetEmail(email.trim()),ok,no,"Could not send the email.");}
    /** Deletes the profile and then the account itself (Google Play requires this in apps with accounts). */
    static void deleteAccount(Done<Void> ok,Failed no){
        FirebaseUser u=user();if(u==null){no.failed("Sign in first.");return;}
        db().document("users/"+u.getUid()).delete().addOnCompleteListener(x->
            u.delete().addOnSuccessListener(ok::ok).addOnFailureListener(e->no.failed(e.getMessage()!=null&&e.getMessage().contains("recent")?"For safety, sign out, sign in again, then delete the account.":reason(e,"Could not delete the account."))));
    }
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
    // Host actions run on the admin's phone; the security rules allow them only for admins.
    static void create(Map<String,Object> form,Done<String> ok,Failed no){
        String me=uid();if(me==null){no.failed("Sign in first.");return;}
        Map<String,Object> e=new HashMap<>();
        String title=clip(String.valueOf(form.get("title")),80),venue=clip(String.valueOf(form.get("venue")),120);
        int tables=(Integer)form.get("tables"),per=(Integer)form.get("perTable"),total=(Integer)form.get("totalMinutes"),round=(Integer)form.get("roundMinutes");
        boolean shuffle=Boolean.TRUE.equals(form.get("shuffle"));if(!shuffle)round=total;
        if(title.isEmpty()){no.failed("Give the event a name.");return;}
        if(tables<1||tables>500){no.failed("Tables: 1 to 500.");return;}
        if(per<2||per>50){no.failed("People per table: 2 to 50.");return;}
        try{Seating.schedule(0,total,round,shuffle);}catch(Seating.Problem x){no.failed(x.getMessage());return;}
        e.put("title",title);e.put("venue",venue);e.put("tables",tables);e.put("perTable",per);e.put("totalMinutes",total);e.put("roundMinutes",round);
        e.put("shuffle",shuffle);e.put("status","draft");e.put("createdBy",me);e.put("createdAt",FieldValue.serverTimestamp());
        String id=Seating.code(new java.security.SecureRandom());
        run(db().document("events/"+id).set(e),x->ok.ok(id),no,"Only admins can create events.");
    }
    /** Seats everyone. restart: from now; otherwise keeps rounds that have started. */
    static void seat(String id,boolean restart,Done<String> ok,Failed no){
        com.google.firebase.firestore.DocumentReference ref=db().document("events/"+id);
        ref.get().addOnSuccessListener(s->{
            if(!s.exists()){no.failed("No such event.");return;}
            EventInfo e=event(s);
            ref.collection("participants").get().addOnSuccessListener(ps->{
                List<String> people=new ArrayList<>();for(QueryDocumentSnapshot d:ps)people.add(d.getId());Collections.sort(people);
                ref.collection("rounds").get().addOnSuccessListener(rs->{
                    List<EventPlan.Round> old=new ArrayList<>();
                    for(QueryDocumentSnapshot d:rs){Map<String,Integer> seats=new HashMap<>();Object raw=d.get("seats");if(raw instanceof Map)for(Map.Entry<?,?> x:((Map<?,?>)raw).entrySet())if(x.getValue() instanceof Number)seats.put(String.valueOf(x.getKey()),((Number)x.getValue()).intValue());old.add(new EventPlan.Round((int)num(d,"n"),num(d,"start"),num(d,"end"),seats));}
                    Collections.sort(old,(a,b)->Integer.compare(a.n,b.n));
                    long now=System.currentTimeMillis();List<long[]> times=new ArrayList<>();List<Map<String,Integer>> history=new ArrayList<>();
                    try{
                        if(restart||!"live".equals(e.status)||old.isEmpty())times=Seating.schedule(now+60_000,(int)e.totalMinutes,(int)e.roundMinutes,e.shuffle);
                        else{for(EventPlan.Round r:old){times.add(new long[]{r.start,r.end});if(r.start<=now)history.add(r.seats);}}
                        List<Map<String,Integer>> plans=Seating.plan(people,(int)e.tables,(int)e.perTable,times.size(),now,history);
                        com.google.firebase.firestore.WriteBatch b=db().batch();
                        for(EventPlan.Round r:old)if(r.n>=history.size())b.delete(ref.collection("rounds").document(String.valueOf(r.n)));
                        for(int n=history.size();n<plans.size();n++){Map<String,Object> m=new HashMap<>();m.put("n",n);m.put("start",times.get(n)[0]);m.put("end",times.get(n)[1]);m.put("seats",new HashMap<String,Object>(plans.get(n)));b.set(ref.collection("rounds").document(String.valueOf(n)),m);}
                        Map<String,Object> u=new HashMap<>();u.put("status","live");u.put("startsAt",times.get(0)[0]);u.put("endsAt",times.get(times.size()-1)[1]);u.put("rounds",times.size());u.put("seated",people.size());
                        b.update(ref,u);
                        int repeats=Seating.repeats(plans);
                        final int rounds=times.size(),seated=people.size();
                        run(b.commit(),x->ok.ok("Seated "+seated+" people in "+rounds+(rounds==1?" round.":" rounds.")+(repeats==0?" Everyone meets someone new each round.":"")),no,"Only this event's admin can seat people.");
                    }catch(Seating.Problem x){no.failed(x.getMessage());}
                }).addOnFailureListener(x->no.failed(reason(x,"Could not read the rounds.")));
            }).addOnFailureListener(x->no.failed(reason(x,"Could not read who joined.")));
        }).addOnFailureListener(x->no.failed(reason(x,"Could not find the event.")));
    }
    static void end(String id,Done<Void> ok,Failed no){
        Map<String,Object> u=new HashMap<>();u.put("status","ended");u.put("endedAt",System.currentTimeMillis());
        run(db().document("events/"+id).update(u),ok,no,"Only this event's admin can end it.");
    }
}
