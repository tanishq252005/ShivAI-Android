package com.shivai.memory;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.ListenerRegistration;
import java.text.DateFormat;
import java.util.*;

/** The Events tab: sign in, join or (for admins) create an event, and during the
 * event see your table, the time left and who sits with you. After each shuffle
 * it shows your next table. */
final class EventsScreen {
    private final MainActivity a;
    private final Handler clock=new Handler(Looper.getMainLooper());
    private final List<ListenerRegistration> watches=new ArrayList<>();
    private final Map<String,EventsCloud.Profile> profiles=new HashMap<>();
    void savePendingName(){if(pendingName!=null&&EventsCloud.verified()){String n=pendingName;pendingName=null;EventsCloud.saveProfile(n,"","","",x->{},m->{});}}
    /** The name typed at sign-up, saved to the profile once the email is verified. */
    private String pendingName;
    private String openId;private EventsCloud.EventInfo info;private List<EventPlan.Round> rounds=new ArrayList<>();
    private Map<String,String> participants=new TreeMap<>();private boolean admin;
    private TextView tableView,stateView,roundClock,totalClock,nextView;private LinearLayout matesBox,metBox;
    private int shownRound=-2;private String shownMates="";

    EventsScreen(MainActivity a){this.a=a;}

    void stop(){clock.removeCallbacksAndMessages(null);for(ListenerRegistration w:watches)w.remove();watches.clear();}

    void render(){
        stop();
        FirebaseUser u=EventsCloud.user();
        if(u==null){signIn();return;}
        if(!u.isEmailVerified()){verify(u);return;}
        if(openId!=null){event(openId);return;}
        home(u);
    }

    // Sign in
    /** Email sign-in and sign-up, shown on the welcome screen as the alternative to Google. */
    void signIn(){
        LinearLayout p=a.panel();p.addView(a.text("Sign in with email",19,MainActivity.WHITE,true));a.space(p,5);
        p.addView(a.text("New passwords need at least 6 characters.",14,MainActivity.MUTED,false));
        EditText name=field("Your name (new account)",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText email=field("Email",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText password=field("Password",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        p.addView(email);p.addView(password);
        a.addButton(p,a.button("Sign in",true,()->{busy("Signing in…");EventsCloud.signIn(email.getText().toString(),password.getText().toString(),x->{password.setText("");a.afterLogin();},this::fail);}));
        LinearLayout c=a.panel();c.addView(a.text("New here?",17,MainActivity.WHITE,true));c.addView(name);
        a.addButton(c,a.button("Create account",false,()->{
            String n=name.getText().toString().trim();
            if(n.isEmpty()){name.setError("Your name");return;}
            busy("Creating your account…");EventsCloud.signUp(n,email.getText().toString(),password.getText().toString(),x->{password.setText("");pendingName=n;a.afterLogin();},this::fail);
        }));
        a.addButton(c,a.button("Forgot password",false,()->{
            if(email.getText().toString().trim().isEmpty()){email.setError("Enter your email above");return;}
            EventsCloud.resetPassword(email.getText().toString(),x->a.toast("Check your email for a reset link."),this::fail);
        }));
    }

    // Email verification: required before the account can be used.
    void verify(FirebaseUser u){
        LinearLayout p=a.panel();p.addView(a.text("Verify your email",19,MainActivity.WHITE,true));a.space(p,5);
        p.addView(a.text("We sent a link to "+u.getEmail()+". Open it, then come back and tap I've verified. Check the spam folder if it isn't there.",14,MainActivity.MUTED,false));
        a.addButton(p,a.button("I've verified",true,()->EventsCloud.checkVerified(ok->{if(ok){a.toast("Email verified.");a.afterLogin();}else fail("Not verified yet. Open the link in the email first.");},this::fail)));
        a.addButton(p,a.button("Send the email again",false,()->EventsCloud.sendVerification(x->a.toast("Sent. Check your inbox."),this::fail)));
        a.addButton(p,a.button("Use another account",false,()->{EventsCloud.signOut();a.afterLogin();}));
    }

    // Home: profile, join, my events, admin create
    private void home(FirebaseUser u){
        LinearLayout me=a.panel();
        TextView who=a.text(u.getDisplayName()==null||u.getDisplayName().isEmpty()?"Your profile":u.getDisplayName(),19,MainActivity.WHITE,true);me.addView(who);
        TextView mail=a.text(u.getEmail()==null?"":u.getEmail(),13,MainActivity.MUTED,false);me.addView(mail);
        EditText name=field("Name",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS),role=field("Role, e.g. Founder, Investor",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS),
            org=field("Organisation",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS),about=field("About you (optional)",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        about.setMaxLines(4);me.addView(name);me.addView(role);me.addView(org);me.addView(about);
        if(pendingName!=null){String n=pendingName;pendingName=null;EventsCloud.saveProfile(n,"","","",x->{},m->{});}
        EventsCloud.profile(u.getUid(),p->{if(a.destroyed)return;name.setText(p.name.isEmpty()&&u.getDisplayName()!=null?u.getDisplayName():p.name);role.setText(p.role);org.setText(p.organisation);about.setText(p.about);});
        a.addButton(me,a.button("Save profile",false,()->{
            if(name.getText().toString().trim().isEmpty()){name.setError("Your name");return;}
            EventsCloud.saveProfile(name.getText().toString(),role.getText().toString(),org.getText().toString(),about.getText().toString(),x->a.toast("Profile saved. Your tablemates see it."),this::fail);
        }));
        a.addButton(me,a.button("Sign out",false,()->{EventsCloud.signOut();openId=null;a.afterLogin();}));
        a.addButton(me,a.button("Delete account",false,()->confirm("Delete your account?","Your profile and account are deleted. Your recordings on this phone stay.",()->EventsCloud.deleteAccount(x->{openId=null;a.toast("Account deleted.");a.afterLogin();},this::fail))));

        LinearLayout join=a.panel();join.addView(a.text("Join an event",17,MainActivity.WHITE,true));
        EditText code=field("Event code",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);join.addView(code);
        a.addButton(join,a.button("Join",true,()->{busy("Joining…");
            String n=name.getText().toString().trim();if(n.isEmpty())n=u.getDisplayName()==null?"Guest":u.getDisplayName();
            EventsCloud.join(code.getText().toString(),n,e->{a.store.saveEvent(e.id,e.title,e.venue,e.startsAt,e.endsAt);openId=e.id;a.go("events");},this::fail);
        }));

        List<Store.Event> mine=a.store.events();
        if(!mine.isEmpty()){
            LinearLayout list=a.panel();list.addView(a.text("Your events",17,MainActivity.WHITE,true));
            DateFormat f=DateFormat.getDateInstance(DateFormat.MEDIUM);
            for(Store.Event e:mine)a.addButton(list,a.button(e.title+(e.starts>0?" · "+f.format(new Date(e.starts)):""),false,()->{openId=e.id;a.go("events");}));
        }
        LinearLayout adminBox=a.column();a.body.addView(adminBox);
        EventsCloud.isAdmin(yes->{admin=yes;if(!yes||a.destroyed)return;createForm(adminBox);});
    }

    private void createForm(LinearLayout parent){
        LinearLayout p=new LinearLayout(a);p.setOrientation(LinearLayout.VERTICAL);
        p.setBackground(a.shape(MainActivity.CARD,MainActivity.BORDER,18));p.setPadding(a.dp(16),a.dp(17),a.dp(16),a.dp(17));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=a.dp(14);parent.addView(p,lp);
        p.addView(a.text("Create an event · admin",17,MainActivity.BLUE,true));
        EditText title=field("Event name",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS),venue=field("Venue (optional)",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText tables=field("Number of tables",InputType.TYPE_CLASS_NUMBER),per=field("People per table",InputType.TYPE_CLASS_NUMBER);
        EditText total=field("Total meeting time (minutes)",InputType.TYPE_CLASS_NUMBER),round=field("Conversation time per table (minutes)",InputType.TYPE_CLASS_NUMBER);
        CheckBox shuffle=new CheckBox(a);shuffle.setText("Shuffle tables after each conversation");shuffle.setTextColor(MainActivity.WHITE);shuffle.setChecked(true);
        shuffle.setOnCheckedChangeListener((b,on)->round.setVisibility(on?View.VISIBLE:View.GONE));
        for(View v:new View[]{title,venue,tables,per,total,shuffle,round})p.addView(v);
        a.addButton(p,a.button("Create event",true,()->{
            Map<String,Object> m=new HashMap<>();m.put("title",title.getText().toString());m.put("venue",venue.getText().toString());
            m.put("tables",num(tables));m.put("perTable",num(per));m.put("totalMinutes",num(total));m.put("roundMinutes",num(round));m.put("shuffle",shuffle.isChecked());
            busy("Creating…");
            EventsCloud.create(m,id->{a.store.saveEvent(id,title.getText().toString().trim(),venue.getText().toString().trim(),0,0);openId=id;a.go("events");},this::fail);
        }));
    }
    private static int num(EditText e){try{return Integer.parseInt(e.getText().toString().trim());}catch(NumberFormatException x){return 0;}}

    // One event
    private void event(String id){
        a.addButton(a.body,a.button("All events",false,()->{openId=null;a.go("events");}));
        metBox=a.column();a.body.addView(metBox);
        LinearLayout hero=a.panel();hero.setGravity(Gravity.CENTER_HORIZONTAL);
        stateView=a.text("Loading…",15,MainActivity.MUTED,false);stateView.setGravity(Gravity.CENTER);
        tableView=a.text("",54,MainActivity.BLUE,true);tableView.setGravity(Gravity.CENTER);
        nextView=a.text("",17,MainActivity.WHITE,true);nextView.setGravity(Gravity.CENTER);
        hero.addView(stateView);hero.addView(tableView);hero.addView(nextView);
        LinearLayout times=a.row();a.space(hero,10);hero.addView(times);
        roundClock=a.text("",14,MainActivity.WHITE,false);totalClock=a.text("",14,MainActivity.WHITE,false);roundClock.setGravity(Gravity.CENTER);totalClock.setGravity(Gravity.CENTER);
        times.addView(roundClock,new LinearLayout.LayoutParams(0,-2,1));times.addView(totalClock,new LinearLayout.LayoutParams(0,-2,1));
        a.addButton(hero,a.button("Record this conversation",true,()->a.go("record")));
        LinearLayout mates=a.panel();mates.addView(a.text("At your table",17,MainActivity.WHITE,true));matesBox=a.column();mates.addView(matesBox);
        LinearLayout adminBox=a.column();a.body.addView(adminBox);
        watches.add(EventsCloud.watchEvent(id,e->{if(a.destroyed)return;info=e;a.store.saveEvent(e.id,e.title,e.venue,e.startsAt,e.endsAt);
            if(adminBox.getChildCount()==0&&e.createdBy.equals(EventsCloud.uid()))EventsCloud.isAdmin(yes->{if(yes&&adminBox.getChildCount()==0&&!a.destroyed)adminControls(adminBox,e);});
            tick();}));
        watches.add(EventsCloud.watchRounds(id,r->{if(a.destroyed)return;rounds=r;shownMates="";remember();tick();}));
        watches.add(EventsCloud.watchParticipants(id,p->{if(a.destroyed)return;participants=p;shownMates="";tick();}));
        clock.post(new Runnable(){public void run(){tick();clock.postDelayed(this,1000);}});
    }
    private void tick(){
        if(info==null||tableView==null)return;
        EventPlan.State s=EventPlan.at(rounds,EventsCloud.uid(),System.currentTimeMillis());
        String title=info.title+(info.venue.isEmpty()?"":" · "+info.venue);
        if(rounds.isEmpty()){stateView.setText(title+"\nWaiting for the host to start. Code: "+info.id);tableView.setText("");nextView.setText("");roundClock.setText("");totalClock.setText("");}
        else if(s.ended){stateView.setText(title+"\nThe event is over.");tableView.setText("✓");nextView.setText("");roundClock.setText("");totalClock.setText("");}
        else if(s.round<0){stateView.setText(title+"\nStarts in "+EventPlan.clock(s.untilStart));tableView.setText(s.nextTable==0?"":"Table "+s.nextTable);nextView.setText(s.nextTable==0?"You are not seated yet":"Your first table");roundClock.setText("");totalClock.setText("Meeting · "+EventPlan.clock(info.totalMinutes*60_000));}
        else{
            stateView.setText(title+"\nConversation "+(s.round+1)+" of "+s.rounds);
            tableView.setText(s.table==0?"—":"Table "+s.table);
            nextView.setText(s.table==0?"You are not seated in this round":s.moving?"Next: Table "+s.nextTable+" in "+EventPlan.clock(s.roundLeft):s.nextTable!=0?"Stay at this table next":"Last conversation");
            nextView.setTextColor(s.moving&&s.roundLeft<60_000?MainActivity.BLUE:MainActivity.WHITE);
            roundClock.setText("Conversation\n"+EventPlan.clock(s.roundLeft)+" left");totalClock.setText("Meeting\n"+EventPlan.clock(s.totalLeft)+" left");
        }
        if(s.round!=shownRound){
            if(shownRound>=-1&&s.round>shownRound&&s.round>=0&&!s.ended){buzz();if(s.table!=0)a.toast("Move to Table "+s.table);Motion.enter((LinearLayout)tableView.getParent());}
            shownRound=s.round;remember();
        }
        String key=s.round+":"+s.table+":"+s.tablemates+":"+participants.size();
        if(!key.equals(shownMates)){shownMates=key;showMates(s);}
    }
    private void buzz(){
        try{Vibrator v=(Vibrator)a.getSystemService(android.content.Context.VIBRATOR_SERVICE);
            if(v!=null&&android.os.Build.VERSION.SDK_INT>=26)v.vibrate(VibrationEffect.createOneShot(400,VibrationEffect.DEFAULT_AMPLITUDE));}catch(RuntimeException ignored){}
    }
    private void showMates(EventPlan.State s){
        matesBox.removeAllViews();metBox.removeAllViews();
        if(s.tablemates.isEmpty()){matesBox.addView(a.text(s.round<0?"Your tablemates appear when the event starts.":"No one else at your table.",14,MainActivity.MUTED,false));return;}
        long startedAt=s.round>=0&&s.round<rounds.size()?sorted().get(s.round).start:System.currentTimeMillis();
        for(String id:s.tablemates){
            LinearLayout row=a.column();a.space(matesBox,10);matesBox.addView(row);
            String name=participants.containsKey(id)?participants.get(id):"Guest";
            TextView n=a.text(name,16,MainActivity.WHITE,true),about=a.text("",14,MainActivity.MUTED,false);row.addView(n);row.addView(about);
            profile(id,p->{if(!p.name.isEmpty())n.setText(p.name);about.setText(p.about());about.setVisibility(p.about().isEmpty()?View.GONE:View.VISIBLE);});
            List<Store.Encounter> before=a.store.metBefore(id,name,startedAt);
            if(!before.isEmpty())metCard(name,id,before.get(0));
        }
    }
    /** The person was met before: their profile goes on top, with where and when. */
    private void metCard(String name,String id,Store.Encounter e){
        LinearLayout c=new LinearLayout(a);c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(a.shape(0xff182744,MainActivity.BLUE,18));c.setPadding(a.dp(16),a.dp(14),a.dp(16),a.dp(14));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=a.dp(12);metBox.addView(c,lp);
        c.addView(a.text("You've met "+name+" before",17,MainActivity.WHITE,true));
        TextView about=a.text(e.about(),14,MainActivity.BLUE,true);c.addView(about);
        profile(id,p->{if(!p.about().isEmpty())about.setText(p.about());if(!p.about.isEmpty())c.addView(a.text(p.about,13,MainActivity.MUTED,false),1);});
        c.addView(a.text(e.where()+" · "+DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT).format(new Date(e.start)),13,MainActivity.MUTED,false));
        long memory=a.store.memoryDuring(e.start,e.end);
        if(memory>0)a.addButton(c,a.button("Open that conversation",false,()->a.showMemory(memory)));
        Motion.enter(metBox);
    }
    private interface Got{void got(EventsCloud.Profile p);}
    private void profile(String id,Got got){
        EventsCloud.Profile p=profiles.get(id);if(p!=null){got.got(p);return;}
        EventsCloud.profile(id,x->{profiles.put(id,x);if(!a.destroyed)got.got(x);remember();});
    }
    private List<EventPlan.Round> sorted(){List<EventPlan.Round> r=new ArrayList<>(rounds);Collections.sort(r,(x,y)->Integer.compare(x.n,y.n));return r;}
    /** Saves, on this phone, everyone met so far, so history works offline. */
    private void remember(){
        if(info==null||rounds.isEmpty())return;String me=EventsCloud.uid();if(me==null)return;
        for(String[] m:EventPlan.met(sorted(),me,System.currentTimeMillis())){
            EventsCloud.Profile p=profiles.get(m[0]);String name=p!=null&&!p.name.isEmpty()?p.name:participants.getOrDefault(m[0],"Guest");
            a.store.saveEncounter(info.id,Integer.parseInt(m[1]),Integer.parseInt(m[2]),Long.parseLong(m[3]),Long.parseLong(m[4]),m[0],name,p==null?"":p.role,p==null?"":p.organisation);
        }
    }

    private void adminControls(LinearLayout parent,EventsCloud.EventInfo e){
        LinearLayout p=new LinearLayout(a);p.setOrientation(LinearLayout.VERTICAL);
        p.setBackground(a.shape(MainActivity.CARD,MainActivity.BORDER,18));p.setPadding(a.dp(16),a.dp(17),a.dp(16),a.dp(17));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=a.dp(14);parent.addView(p,lp);
        p.addView(a.text("Host controls",17,MainActivity.BLUE,true));
        TextView code=a.text("Event code: "+e.id,22,MainActivity.WHITE,true);code.setTextIsSelectable(true);p.addView(code);
        TextView count=a.text("",14,MainActivity.MUTED,false);p.addView(count);
        p.addView(a.text(e.tables+" tables · "+e.perTable+" per table · "+e.totalMinutes+" min"+(e.shuffle?" · shuffle every "+e.roundMinutes+" min":" · no shuffle"),14,MainActivity.MUTED,false));
        watches.add(EventsCloud.watchParticipants(e.id,ps->count.setText(ps.size()+" joined · "+(e.tables*e.perTable)+" seats")));
        a.addButton(p,a.button("Share event code",false,()->{Intent s=new Intent(Intent.ACTION_SEND);s.setType("text/plain");s.putExtra(Intent.EXTRA_TEXT,"Join "+e.title+" on ShivAi with event code "+e.id);a.startActivity(Intent.createChooser(s,"Share event code"));}));
        a.addButton(p,a.button(rounds.isEmpty()?"Start event · seat everyone":"Start again from now",true,()->confirm(rounds.isEmpty()?"Start the event?":"Start again?","Everyone who has joined gets a table. The first conversation starts in one minute.",()->{busy("Seating everyone…");EventsCloud.seat(e.id,true,a::toast,this::fail);})));
        if(e.shuffle)a.addButton(p,a.button("Reshuffle remaining rounds",false,()->confirm("Reshuffle?","Seats people again for the coming rounds, including anyone who joined late. The current conversation is not changed.",()->{busy("Reshuffling…");EventsCloud.seat(e.id,false,m->a.toast("Reshuffled. "+m),this::fail);})));
        a.addButton(p,a.button("End event",false,()->confirm("End the event?","No one can join after this.",()->EventsCloud.end(e.id,r->a.toast("Event ended."),this::fail))));
    }

    private void confirm(String title,String message,Runnable yes){new AlertDialog.Builder(a).setTitle(title).setMessage(message).setNegativeButton("Cancel",null).setPositiveButton("OK",(d,w)->yes.run()).show();}
    private EditText field(String hint,int type){EditText e=a.input(hint,type);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=a.dp(10);e.setLayoutParams(lp);return e;}
    private void busy(String what){a.toast(what);}
    private void fail(String message){if(!a.destroyed)new AlertDialog.Builder(a).setMessage(message).setPositiveButton("OK",null).show();}
}
