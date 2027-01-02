package com.shivai.memory;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.vosk.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import java.io.File;

public class MainActivity extends Activity {
    static final int BG=0xff050507, CARD=0xff101219, BORDER=0xff272d40, WHITE=0xffecebf3, MUTED=0xffb4bdd0, BLUE=0xff87afff;
    private Constellation sky;
    private Typeface editorial;
    private boolean onlineTools;
    final ExecutorService executor=Executors.newSingleThreadExecutor();
    private final ExecutorService cloudExecutor=Executors.newSingleThreadExecutor();
    private boolean cloudBusy=false;
    private long cloudMemory=0;
    private String cloudToken="";
    private int cloudView=0;
    private GrokLiveTest grokTest;
    private GroqChunkTest groqTest;
    private boolean comparisonRunning(){return grokTest!=null||groqTest!=null;}
    Store store;
    private NoteEngine notes;
    private boolean transcriptMode=false;
    private final Set<String> liveNoteKeys=new HashSet<>();
    LinearLayout root, body, nav, output;
    private TextView title, status, partial, elapsed, liveTranscript;
    private ScrollView liveScroll;
    private PendingRefinement pending;
    private volatile boolean refining=false, cancelRefine=false;
    private boolean viewingMemory=false;
    private long refinementSource=0, refinedSource=0, refinedCopy=0;
    private static final class PendingRefinement {
        final SpeechSegments segments; final LiveChecker worker; final String language; final List<Store.Person> people; final boolean match; long memoryId,expiresAt; boolean started;
        PendingRefinement(SpeechSegments s,String l,List<Store.Person> p,boolean m,LiveChecker w){segments=s;worker=w;language=l;people=p;match=m;}
    }
    private Button recordButton;
    private String lang=Models.EN, page="record";
    private volatile boolean running=false, busy=false;
    volatile boolean destroyed=false,interruptedByPause=false;
    private String speechMode=TranscriptPolicy.BALANCED;
    private String enrollName;
    private boolean matchEnabled;
    private long started;
    private final List<Store.Line> live=new ArrayList<>();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private Runnable permissionAction;
    private static final int MIC=120;
    private final SimpleDateFormat dateFormat=new SimpleDateFormat("dd MMM yyyy, h:mm a",Locale.getDefault());
    private static final Pattern SELF=Pattern.compile("(?iu)(?:my name is|i am called|i'm called|mera naam|मेरा नाम)\\s+([\\p{L}][\\p{L}\\p{M}'’-]*(?:\\s+[\\p{L}][\\p{L}\\p{M}'’-]*){0,2})");
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        try{editorial=Typeface.createFromAsset(getAssets(),"EditorialItalic.ttf");}catch(RuntimeException e){editorial=Typeface.create("serif",Typeface.ITALIC);}
        // The developer test labs stay hidden; the ShivAi server has its own switch.
        onlineTools=false;Server.start(this);executor.execute(Server::sweep);
        // Automated UI tests of test builds may skip the sign-in screen; real builds never can.
        skipLogin=BuildConfig.DEBUG&&getIntent()!=null&&getIntent().getBooleanExtra("shivai_test_skip_login",false);
        store=new Store(this);store.recoverInterrupted();
        try{notes=new NoteEngine(getAssets().open("notes-model.tsv"));}catch(Exception e){android.util.Log.e("ShivAi","Offline note model unavailable",e);}
        // One automatic mode: each passage is recognised as Hindi, English or Hinglish by itself.
        lang=Models.MIX;romanHindi=getPreferences(MODE_PRIVATE).getBoolean("romanHindi",true);
        if(!Models.EN.equals(lang)&&!Models.HI.equals(lang))lang=Models.MIX;
        if(!Models.EN.equals(lang)&&!Models.available(this,Models.HI))lang=Models.EN;
        // Play build: English comes as a pack; start in Hinglish until it is installed.
        if(Models.EN.equals(lang)&&!Models.available(this,Models.EN)&&Models.available(this,Models.HI))lang=Models.MIX;
        speechMode=getPreferences(MODE_PRIVATE).getString("speechMode",getPreferences(MODE_PRIVATE).getBoolean("accurateSpeech",true)?TranscriptPolicy.ACCURATE:TranscriptPolicy.FAST);
        File[] leftovers=getCacheDir().listFiles();if(leftovers!=null)for(File item:leftovers)if(item.getName().startsWith("shivai-speech-"))Models.remove(item);
        getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG);
        applyPrivacyFlag();go("record");
    }
    int dp(float n){ return (int)(n*getResources().getDisplayMetrics().density+.5f); }
    GradientDrawable shape(int color,int border,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));if(border!=0)g.setStroke(dp(1),border);return g;}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setLineSpacing(dp(3),1f);return t;}
    void space(LinearLayout l,int h){l.addView(new View(this),new LinearLayout.LayoutParams(1,dp(h)));}
    Button button(String s,boolean primary,Runnable action){Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextColor(primary?0xffffffff:WHITE);b.setTextSize(15);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setMinHeight(dp(48));b.setPadding(dp(14),dp(7),dp(14),dp(7));if(primary){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff3f78ff,0xff1d3f9e});g.setCornerRadius(dp(28));g.setStroke(dp(1),0x9987afff);b.setBackground(g);}else b.setBackground(shape(0x80101320,0xff323a52,28));b.setStateListAnimator(null);b.setOnClickListener(v->action.run());Motion.press(b);return b;}
    /** A rounded input field in the app's colours (the default underlined box looked unfinished). */
    EditText input(String hint,int type){
        EditText e=new EditText(this);e.setHint(hint);e.setInputType(type);e.setTextColor(WHITE);e.setHintTextColor(0xff7d869c);e.setTextSize(16);
        e.setTypeface(Typeface.DEFAULT);e.setBackground(shape(0xff0b0d13,BORDER,14));e.setPadding(dp(14),dp(13),dp(14),dp(13));
        if((type&android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE)==0)e.setSingleLine();
        e.setOnFocusChangeListener((v,f)->v.setBackground(shape(0xff0b0d13,f?BLUE:BORDER,14)));
        return e;
    }
    void addInput(LinearLayout parent,EditText e){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(10);parent.addView(e,lp);}
    /** A small spaced heading that groups the cards below it. */
    void section(String label){TextView t=text(label.toUpperCase(Locale.ROOT),12,0xff7d869c,true);t.setLetterSpacing(.12f);t.setPadding(dp(4),dp(22),0,0);body.addView(t);}
    /** A tappable row inside a card: title, current value and an arrow. */
    View settingRow(LinearLayout parent,String title,String value,Runnable action){
        LinearLayout r=row();r.setPadding(dp(4),dp(14),dp(4),dp(14));r.setMinimumHeight(dp(52));
        r.setBackground(shape(Color.TRANSPARENT,0,12));r.setClickable(true);r.setFocusable(true);
        TextView t=text(title,16,WHITE,false);r.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        if(value!=null&&!value.isEmpty()){TextView v=text(value,14,BLUE,true);v.setPadding(dp(8),0,dp(8),0);r.addView(v);}
        if(action!=null){TextView arrow=text("›",22,0xff7d869c,false);r.addView(arrow);r.setOnClickListener(v->action.run());Motion.press(r);}
        else{r.setClickable(false);r.setFocusable(false);}
        if(parent.getChildCount()>1){View line=new View(this);line.setBackgroundColor(0xff1d2231);parent.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));}
        parent.addView(r,new LinearLayout.LayoutParams(-1,-2));
        return r;
    }
    /** A friendly empty state: an icon, a short title and one helpful line. */
    void emptyState(String icon,String title,String line){
        LinearLayout p=panel();p.setGravity(Gravity.CENTER_HORIZONTAL);p.setPadding(dp(20),dp(26),dp(20),dp(26));
        View i=new View(this);NavIcon d=new NavIcon(icon,BLUE,getResources().getDisplayMetrics().density);i.setBackground(d);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(40),dp(40));lp.bottomMargin=dp(10);p.addView(i,lp);
        TextView t=text(title,18,WHITE,true);t.setGravity(Gravity.CENTER);p.addView(t);
        TextView l=text(line,14,MUTED,false);l.setGravity(Gravity.CENTER);l.setPadding(0,dp(6),0,0);p.addView(l);
    }
    void addButton(LinearLayout parent,Button b){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);parent.addView(b,lp);}
    LinearLayout panel(){LinearLayout c=column();GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{"record".equals(page)?0xcc151a2a:0xff131726,"record".equals(page)?0xcc0b0d14:0xff0b0d14});g.setCornerRadius(dp(22));g.setStroke(dp(1),0xff222a3e);c.setBackground(g);c.setPadding(dp(16),dp(17),dp(16),dp(17));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(14);body.addView(c,lp);return c;}
    /** The highlighted tab already names the page, so tab pages show no title or subtitle. */
    void header(String t,String sub){}
    void title(String t){body.addView(text(t,24,WHITE,true));}
    void go(String p){
        if(transferBusy){toast("Finish the profile transfer first.");return;}
        if(comparisonRunning()){toast("Stop the live comparison first.");return;}
        if(busy){if(!"record".equals(p)||!"record".equals(page)) toast("Stop the recording first.");return;}
        page=p;render();
    }
    private void render(){
        if(breathing!=null){breathing.cancel();breathing=null;}
        if(events!=null)events.stop();
        if(needsLogin()){welcome();return;}
        viewingMemory=false;root=column();boolean recorder="record".equals(page);root.setBackgroundColor(recorder?Color.TRANSPARENT:BG);
        LinearLayout top=row();top.setPadding(dp(20),dp(12),dp(20),dp(12));
        TextView brand=text("ShivAi",23,WHITE,true);
        top.addView(brand);
        View fill=new View(this);top.addView(fill,new LinearLayout.LayoutParams(0,1,1));
        TextView offline=text("●  Private",12,BLUE,true);offline.setPadding(dp(12),dp(6),dp(12),dp(6));offline.setBackground(shape(0x223a6ff0,0x553a6ff0,20));top.addView(offline);
        top.setGravity(Gravity.CENTER_VERTICAL);
        if(Server.configured()&&EventsCloud.user()!=null){TextView me=text(initial(),15,WHITE,true);me.setGravity(Gravity.CENTER);
            GradientDrawable av=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff4a7dff,0xff1b3a9e});av.setShape(GradientDrawable.OVAL);av.setStroke(dp(1),0x9987afff);me.setBackground(av);
            me.setContentDescription("Your account");me.setOnClickListener(v->go("events"));LinearLayout.LayoutParams alp=new LinearLayout.LayoutParams(dp(36),dp(36));alp.leftMargin=dp(10);top.addView(me,alp);}
        root.addView(top);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);body=column();body.setPadding(dp(20),dp(20),dp(20),dp(24));scroll.addView(body,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        nav=row();nav.setPadding(dp(10),dp(8),dp(10),dp(10));nav.setBackgroundColor(recorder?0xe0101219:CARD);
        boolean withEvents=Server.configured();
        String[] labels=withEvents?new String[]{"Record","People","Memories","Events","Settings"}:new String[]{"Record","People","Memories","Settings"};
        String[] pages=withEvents?new String[]{"record","people","memories","events","settings"}:new String[]{"record","people","memories","settings"};
        int[] navIds=withEvents?new int[]{R.id.nav_record,R.id.nav_people,R.id.nav_memories,R.id.nav_events,R.id.nav_settings}:new int[]{R.id.nav_record,R.id.nav_people,R.id.nav_memories,R.id.nav_settings};
        for(int i=0;i<labels.length;i++){final String key=pages[i];Button b=button(labels[i],false,()->go(key));b.setId(navIds[i]);b.setTag(key);b.setTextSize(12);b.setPadding(0,0,0,0);b.setMinWidth(0);boolean on=page.equals(key);b.setTextColor(on?BLUE:MUTED);b.setTextSize(11);
            // Icon above the label; the chosen tab sits on a soft pill.
            NavIcon icon=new NavIcon(key,on?BLUE:MUTED,getResources().getDisplayMetrics().density);icon.setBounds(0,0,dp(22),dp(22));
            b.setCompoundDrawables(null,icon,null,null);b.setCompoundDrawablePadding(dp(2));b.setPadding(0,dp(6),0,dp(4));
            b.setTypeface(Typeface.create("sans-serif-medium",on?Typeface.BOLD:Typeface.NORMAL));
            b.setBackground(shape(on?0xff182744:Color.TRANSPARENT,0,18));nav.addView(b,new LinearLayout.LayoutParams(0,dp(58),1));}
        root.addView(nav);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets edges=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(edges.left,edges.top,edges.right,edges.bottom);return insets;
        });
        if(recorder){
            FrameLayout stage=new FrameLayout(this);stage.setBackgroundColor(BG);
            sky=new Constellation(this);sky.setId(R.id.record_constellation);
            stage.addView(sky,new FrameLayout.LayoutParams(-1,-1));
            stage.addView(root,new FrameLayout.LayoutParams(-1,-1));
            edge=new EdgeGlow(this);stage.addView(edge,new FrameLayout.LayoutParams(-1,-1));
            setContentView(stage);
        }else{sky=null;edge=null;setContentView(root);}
        Motion.tab(nav,page);
        switch(page){case "events":if(events==null)events=new EventsScreen(this);events.render();break;case "people":peoplePage();break;case "memories":memoriesPage();break;case "settings":settingsPage();break;case "cloud":cloudPage();break;case "grok":comparisonPage(false);break;case "groq":comparisonPage(true);break;default:recordPage();}
        Motion.enter(body);
        if(busy&&"record".equals(page)&&!refining)pulse(true);
    }
    EventsScreen events;
    /** The record button breathes while recording. */
    private android.animation.Animator breathing;
    EdgeGlow edge;
    void pulse(boolean on){if(breathing!=null){breathing.cancel();breathing=null;}if(recordButton instanceof RecordButton)((RecordButton)recordButton).setActive(on);if(edge!=null)edge.show(on);}
    /** The signed-in person's first name, or "". */
    String firstName(){com.google.firebase.auth.FirebaseUser u=Server.configured()?EventsCloud.user():null;String n=u==null?null:u.getDisplayName();
        if(n==null||n.trim().isEmpty())return "";return n.trim().split("\\s+")[0];}
    String initial(){String n=firstName();if(n.isEmpty()){com.google.firebase.auth.FirebaseUser u=EventsCloud.user();n=u==null||u.getEmail()==null?"?":u.getEmail();}return n.substring(0,1).toUpperCase(Locale.ROOT);}
    /** Big light headline whose letters fade from grey-blue to white, top to bottom. */
    TextView headline(String s,int size){TextView t=text(s,size,WHITE,false);t.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));t.setLineSpacing(0,.95f);t.setLetterSpacing(-.02f);
        t.addOnLayoutChangeListener((v,l,tp,r,b,ol,ot,or,ob)->{if(b-tp>0)t.getPaint().setShader(new LinearGradient(0,0,0,b-tp,0xff8590aa,0xffffffff,Shader.TileMode.CLAMP));});return t;}
    /** A small rounded label with a glowing dot. */
    TextView chip(String s){TextView t=text("●  "+s,12,0xffcfdcf5,false);t.setPadding(dp(12),dp(6),dp(14),dp(6));t.setBackground(shape(0xcc141a2b,0xff2a3450,20));return t;}
    /** A round badge with the person's first letter, in the app's blue. */
    TextView avatar(String name,int size){String n=name==null?"":name.trim();TextView t=text(n.isEmpty()?"?":n.substring(0,1).toUpperCase(Locale.ROOT),Math.max(12,size*2/5),0xffffffff,true);
        t.setGravity(Gravity.CENTER);t.setLineSpacing(0,1f);t.setIncludeFontPadding(false);
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff4a7dff,0xff1b3a9e});g.setShape(GradientDrawable.OVAL);g.setStroke(dp(1),0x9987afff);t.setBackground(g);
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return t;}
    /** A smaller pill button for actions inside a card. */
    Button small(String s,boolean primary,Runnable action){Button b=button(s,primary,action);b.setTextSize(13);b.setMinHeight(dp(40));b.setMinimumHeight(dp(40));b.setPadding(dp(12),0,dp(12),0);return b;}
    /** A thin line between rows inside a card. */
    /** A two- or three-way switch in one rounded track; the chosen part glows blue. */
    LinearLayout segments(String[] labels,int chosen,java.util.function.IntConsumer pick){
        LinearLayout track=row();track.setBackground(shape(0xff0b0d13,BORDER,26));track.setPadding(dp(4),dp(4),dp(4),dp(4));
        for(int i=0;i<labels.length;i++){final int at=i;boolean on=i==chosen;
            TextView t=text(labels[i],14,on?0xffffffff:MUTED,on);t.setGravity(Gravity.CENTER);
            if(on){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff3f78ff,0xff1d3f9e});g.setCornerRadius(dp(22));g.setStroke(dp(1),0x9987afff);t.setBackground(g);}
            else{t.setOnClickListener(v->pick.accept(at));Motion.press(t);}
            t.setSelected(on);t.setContentDescription(labels[i]+(on?", selected":""));
            track.addView(t,new LinearLayout.LayoutParams(0,dp(42),1));}
        return track;
    }
    void divider(LinearLayout parent){View line=new View(this);line.setBackgroundColor(0xff1d2231);parent.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));}
    void recordPage(){
        // Keep the primary action reachable even at 320dp wide and with enlarged text.
        android.content.res.Configuration cfg=getResources().getConfiguration();
        boolean compact=cfg.screenWidthDp<360||cfg.screenHeightDp<720||cfg.fontScale>1.2f;
        metNow=column();body.addView(metNow);
        synchronized(seenBefore){for(String[] card:seenBefore)addMetCard(card);}
        View logoSpace=new View(this);logoSpace.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        // The full-screen backdrop draws the logo and its star dust on this empty anchor;
        // while recording the dust scatters into the galaxy.
        body.addView(logoSpace,new LinearLayout.LayoutParams(-1,dp(compact?84:120)));
        sky.setAnchor(logoSpace);
        String who=firstName();
        TextView hi=headline(who.isEmpty()?"Hi there,":"Hi "+who+",",compact?30:38);hi.setPadding(dp(4),dp(compact?2:6),0,0);body.addView(hi);
        TextView lead=text("Tap the orb and talk. ShivAi writes it down and remembers who said what.",14,MUTED,false);lead.setPadding(dp(4),dp(6),dp(24),0);body.addView(lead);
        LinearLayout c=column();body.addView(c);c.setGravity(Gravity.CENTER_HORIZONTAL);c.setPadding(0,dp(compact?10:18),0,0);
        elapsed=text("00:00",compact?30:38,WHITE,false);elapsed.setTypeface(Typeface.create("sans-serif-light",0));elapsed.setGravity(Gravity.CENTER);
        status=text("Ready to record",14,MUTED,false);status.setGravity(Gravity.CENTER);status.setLetterSpacing(.04f);
        partial=text("Speak one at a time for clearer voice matches.",13,MUTED,false);partial.setGravity(Gravity.CENTER);partial.setPadding(dp(12),dp(10),dp(12),0);
        RecordButton big=new RecordButton(this);recordButton=big;
        big.setOnClickListener(v->{if(busy)stop();else consentRecord();});recordButton.setId(R.id.recorder_start);
        TextView caption=text("",15,WHITE,true);caption.setGravity(Gravity.CENTER);big.setCaption(caption);big.setText("Start recording");
        c.addView(elapsed);c.addView(status);
        LinearLayout.LayoutParams rlp=new LinearLayout.LayoutParams(-1,dp(compact?180:220));rlp.topMargin=dp(compact?0:4);rlp.gravity=Gravity.CENTER_HORIZONTAL;c.addView(recordButton,rlp);
        c.addView(caption);
        c.addView(partial);
        String mode=TranscriptPolicy.FAST.equals(effectiveSpeechMode())?"Fast":TranscriptPolicy.ACCURATE.equals(effectiveSpeechMode())?"Accurate":"Balanced";
        TextView engine=text("Speech checking: "+mode+"  ›",13,BLUE,true);engine.setGravity(Gravity.CENTER);engine.setPadding(dp(12),dp(12),dp(12),dp(6));
        engine.setOnClickListener(v->{if(!busy)selectEngine();});c.addView(engine);
        LinearLayout preview=panel();preview.addView(text("Live draft",16,WHITE,true));space(preview,7);
        liveScroll=new ScrollView(this);liveTranscript=text("Your words will appear here.",15,MUTED,false);
        liveScroll.addView(liveTranscript,new ScrollView.LayoutParams(-1,-2));preview.addView(liveScroll,new LinearLayout.LayoutParams(-1,dp(84)));
        if(pending!=null&&pending.memoryId==0&&!refining){LinearLayout progress=panel();progress.addView(text("Captured speech awaits review",16,BLUE,true));addButton(progress,button("Continue local review",true,this::refinePending));addButton(progress,button("Discard temporary audio",false,()->{discardPending();render();}));}
        if(refining){LinearLayout progress=panel();progress.addView(text("Checking speech on device",16,BLUE,true));refineStatus=text(refineProgress,14,MUTED,false);progress.addView(refineStatus);if(!cancelRefine)addButton(progress,button("Cancel refinement",false,()->{cancelRefine=true;render();}));}
    }
    void selectEngine(){
        String[] modes={"Balanced · checks names, numbers and dates as you talk","Accurate · checks every line on this phone, a little slower","Fast · quick draft only, nothing checked"};
        String[] values={TranscriptPolicy.BALANCED,TranscriptPolicy.ACCURATE,TranscriptPolicy.FAST};
        new AlertDialog.Builder(this).setTitle("Speech engine").setSingleChoiceItems(modes,Arrays.asList(values).indexOf(speechMode),(d,i)->{
            speechMode=values[i];getPreferences(MODE_PRIVATE).edit().putString("speechMode",speechMode).apply();d.dismiss();render();
        }).setNegativeButton("Cancel",null).show();
    }
    void selectLanguage(){
        new AlertDialog.Builder(this).setTitle("Transcription language").setSingleChoiceItems(new String[]{"Hinglish • Hindi and English together","Hindi","English"},Models.MIX.equals(lang)?0:Models.HI.equals(lang)?1:2,(d,i)->{
            if(i!=2&&!Models.available(this,Models.HI)){d.dismiss();requestHindiPack();return;}
            if(i==2&&!Models.available(this,Models.EN)){d.dismiss();getPack(PlayPacks.ENGLISH,Models.EN,false);return;}
            String chosen=i==0?Models.MIX:i==1?Models.HI:Models.EN;
            if(i==1&&!PlayPacks.ready(this,PlayPacks.HINDI)){d.dismiss();getPack(PlayPacks.HINDI,chosen,true);return;}
            setLanguage(chosen);d.dismiss();
        }).setNegativeButton("Cancel",null).show();
    }
    /** Hindi words in Roman letters ("mera naam"), unless switched off in Settings. Display only. */
    boolean romanHindi=true;
    String shown(String t){return romanHindi&&t!=null&&Roman.hasDevanagari(t)?Roman.hinglish(EnglishWords.normalise(t)):t;}
    void setLanguage(String chosen){lang=chosen;getPreferences(MODE_PRIVATE).edit().putString("lang",lang).apply();render();}
    private com.google.android.play.core.assetpacks.AssetPackStateUpdateListener packListener;
    /** Google Play downloads the pack; the app itself never goes online.
     * @param optional the language also works without the pack, less accurately */
    void getPack(String pack,String language,boolean optional){
        if(PlayPacks.ready(this,pack)){setLanguage(language);return;}
        if(busy||refining){toast("Finish the current recording first.");return;}
        LinearLayout v=column();v.setPadding(dp(20),dp(10),dp(20),dp(4));
        v.addView(text(PlayPacks.ENGLISH.equals(pack)
            ?"The English accuracy pack makes English speech more accurate. Google Play downloads it once (about 165 MB); after that it works offline. Wi-Fi is recommended."
            :"The Hindi accuracy pack makes Hindi transcripts more accurate and also improves Hinglish. Google Play downloads it once (about 130 MB); after that it works offline. Wi-Fi is recommended.",15,WHITE,false));
        TextView status=text("",14,MUTED,false);space(v,8);v.addView(status);
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle(PlayPacks.label(pack)).setView(scrollDialog(v)).setPositiveButton("Download",null)
            .setNegativeButton(optional?"Use without it":"Cancel",(d,w)->{if(optional)setLanguage(language);});
        AlertDialog dialog=b.create();
        dialog.setOnShowListener(x->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view->{
            view.setEnabled(false);status.setText("Asking Google Play…");
            PlayPacks.stop(this,packListener);
            packListener=PlayPacks.listen(this,state->runOnUiThread(()->{
                if(destroyed||!pack.equals(state.name()))return;
                switch(state.status()){
                    case com.google.android.play.core.assetpacks.model.AssetPackStatus.DOWNLOADING:status.setText("Downloading… "+PlayPacks.percent(state)+"%");break;
                    case com.google.android.play.core.assetpacks.model.AssetPackStatus.TRANSFERRING:status.setText("Installing…");break;
                    case com.google.android.play.core.assetpacks.model.AssetPackStatus.WAITING_FOR_WIFI:
                    case com.google.android.play.core.assetpacks.model.AssetPackStatus.REQUIRES_USER_CONFIRMATION:status.setText("Waiting for your permission to use mobile data…");PlayPacks.confirm(this);break;
                    case com.google.android.play.core.assetpacks.model.AssetPackStatus.COMPLETED:
                        PlayPacks.stop(this,packListener);packListener=null;
                        if(PlayPacks.ready(this,pack)){status.setText("Ready");toast(PlayPacks.label(pack).replaceAll(" \\(.*","")+" is ready.");dialog.dismiss();setLanguage(language);}
                        else status.setText("Downloaded, but the models could not be found. Please reinstall ShivAi from Google Play.");
                        break;
                    case com.google.android.play.core.assetpacks.model.AssetPackStatus.FAILED:
                    case com.google.android.play.core.assetpacks.model.AssetPackStatus.CANCELED:
                        PlayPacks.stop(this,packListener);packListener=null;
                        status.setText("The download did not finish. Check your connection and try again.");view.setEnabled(true);break;
                    default:status.setText("Waiting for Google Play…");
                }
            }));
            PlayPacks.fetch(this,pack,()->runOnUiThread(()->{if(destroyed)return;status.setText("Google Play could not download the pack. It works only when ShivAi is installed from Google Play.");view.setEnabled(true);}));
        }));
        dialog.show();
    }
    ScrollView scrollDialog(View content){ScrollView scroll=new ScrollView(this);scroll.addView(content);return scroll;}
    void consentRecord(){
        LinearLayout v=column();v.setPadding(dp(20),dp(10),dp(20),dp(4));
        CheckBox c=new CheckBox(this);c.setText("Everyone agrees to recording and offline transcription.");v.addView(c);
        CheckBox sp=new CheckBox(this);sp.setText("Everyone also agrees to experimental speaker matching.");v.addView(sp);
        TextView h=text("Drafts and tentative names stay on this device. "+(TranscriptPolicy.FAST.equals(effectiveSpeechMode())?"Fast mode does not keep audio.":TranscriptPolicy.ACCURATE.equals(effectiveSpeechMode())?"Local refinement checks speech as you record and finishes remaining clips after you stop. Temporary audio is removed when processing finishes.":"Priority clips are checked during recording. Up to three remaining clips can be reviewed for five minutes after recording.")+" Recording continues if you lock the phone or open another app, until you tap Stop. Use only with permission.",14,MUTED,false);v.addView(h);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Before you record").setView(scrollDialog(v)).setNegativeButton("Cancel",null).setPositiveButton("Start",null).create();
        dialog.setOnShowListener(x->{Button b=dialog.getButton(-1);b.setEnabled(false);c.setOnCheckedChangeListener((z,checked)->b.setEnabled(checked));b.setOnClickListener(z->{dialog.dismiss();withMic(()->begin(null,sp.isChecked()));});});dialog.show();
    }
    void peoplePage(){
        header("People","Register a real voice sample with the person's explicit permission. Older Vosk voice samples need to be re-registered for CAM++.");
        Button register=button("Register a voice",true,this::enrollDialog);register.setId(R.id.people_register);addButton(body,register);
        Button share=button("Import a shared voice profile",false,this::chooseProfile);share.setId(R.id.people_import);
        share.setBackground(shape(Color.TRANSPARENT,0,24));share.setTextColor(BLUE);share.setTextSize(14);addButton(body,share);
        List<Store.Encounter> met=store.encounters("");
        if(!met.isEmpty()){
            LinearLayout p=panel();p.addView(text("People you met",19,WHITE,true));
            EditText find=input("Search a name",android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);addInput(p,find);
            LinearLayout list=column();p.addView(list);metRows(list,met.subList(0,Math.min(met.size(),20)),false);
            find.addTextChangedListener(new android.text.TextWatcher(){
                public void beforeTextChanged(CharSequence x,int a,int b,int c){}public void onTextChanged(CharSequence x,int a,int b,int c){}
                public void afterTextChanged(android.text.Editable e){list.removeAllViews();List<Store.Encounter> r=store.encounters(e.toString());if(r.isEmpty())list.addView(text("No one by that name.",14,MUTED,false));else metRows(list,r.subList(0,Math.min(r.size(),30)),false);}
            });
        }
        List<Store.Person> persons=store.people();
        if(persons.isEmpty())emptyState("people","No voices yet","Register a person's voice, with their permission, and ShivAi will show who said what.");
        if(!persons.isEmpty()&&ownerId()==0){TextView hint=text("Tip: tap ⋯ on your own card and choose “This is me”, so combined recordings know which voice is yours.",13,MUTED,false);hint.setPadding(dp(4),dp(16),dp(4),0);body.addView(hint);}
        for(Store.Person person:persons)personCard(person);
    }
    /** One registered voice: who, how many samples, and the two common actions; the rest sits under ⋯. */
    void personCard(Store.Person person){
        boolean shared="shared".equals(person.source);int n=person.samples.size();boolean me=!shared&&n>0&&person.id==ownerId();
        LinearLayout p=panel();LinearLayout head=row();p.addView(head);
        head.addView(avatar(person.name,44),new LinearLayout.LayoutParams(dp(44),dp(44)));
        LinearLayout words=column();words.setPadding(dp(12),0,dp(4),0);head.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        words.addView(text(person.name,18,WHITE,true));
        words.addView(text((me?"You · ":"")+(n==0?"Needs a new voice sample":n+" voice sample"+(n==1?"":"s")+" on this phone")+(shared?" · shared, not verified":""),13,me?BLUE:MUTED,me));
        TextView more=text("⋯",24,MUTED,true);more.setGravity(Gravity.CENTER);more.setContentDescription("More for "+person.name);
        more.setOnClickListener(v->personMenu(v,person,shared,me));Motion.press(more);head.addView(more,new LinearLayout.LayoutParams(dp(44),dp(44)));
        if(n<2){TextView tip=text(n==0?"Saved by an older version. Record a new sample so ShivAi can suggest this voice again.":"Add one or two more clear samples for reliable suggestions.",13,0xffa9c2ff,false);tip.setPadding(dp(2),dp(12),0,0);p.addView(tip);}
        LinearLayout actions=row();actions.setPadding(0,dp(14),0,0);p.addView(actions);
        actions.addView(small("Add a sample",n<2,()->enrollDialog(person)),new LinearLayout.LayoutParams(0,dp(40),1));
        if(!shared&&n>0){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(40),1);lp.leftMargin=dp(10);actions.addView(small("Share",false,()->exportProfile(person)),lp);}
    }
    void personMenu(View anchor,Store.Person person,boolean shared,boolean me){
        PopupMenu m=new PopupMenu(this,anchor);
        if(!shared&&!person.samples.isEmpty())m.getMenu().add(0,1,0,me?"This is not me":"This is me");
        m.getMenu().add(0,2,1,"Delete voice profile");
        m.setOnMenuItemClickListener(item->{
            if(item.getItemId()==1){getPreferences(MODE_PRIVATE).edit().putLong("ownerProfile",me?0:person.id).apply();render();}
            else new AlertDialog.Builder(this).setTitle("Delete "+person.name+"?").setMessage("Voice features will be deleted; names in past transcripts remain.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{discardPending();cancelRefine=true;if(person.id==ownerId())getPreferences(MODE_PRIVATE).edit().remove("ownerProfile").apply();store.deletePerson(person.id);render();}).show();
            return true;});
        m.show();
    }
    private EditText passwordField(String hint){EditText e=new EditText(this);e.setHint(hint);e.setSingleLine();e.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);return e;}
    private void backupDialog(){
        if(busy||refining||transferBusy){toast("Finish the current task first.");return;}
        LinearLayout box=column();box.setPadding(dp(20),0,dp(20),0);
        box.addView(text("Creates one encrypted file with all conversations and voice profiles. Audio is not included. Save it somewhere other than this phone. If you forget the password, nobody can open the file.",15,MUTED,false));
        EditText first=passwordField("Password, at least "+BackupFile.MIN_PASSWORD+" characters"),again=passwordField("Repeat password");box.addView(first);box.addView(again);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Create backup").setView(scrollDialog(box)).setNegativeButton("Cancel",null).setPositiveButton("Create",null).create();
        dialog.setOnShowListener(x->{dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.getButton(-1).setOnClickListener(v->{
            String p=first.getText().toString();
            if(p.length()<BackupFile.MIN_PASSWORD){first.setError("Use at least "+BackupFile.MIN_PASSWORD+" characters");return;}
            if(!p.equals(again.getText().toString())){again.setError("Passwords do not match");return;}
            final char[] password=p.toCharArray();first.setText("");again.setText("");dialog.dismiss();transferBusy=true;toast("Preparing backup…");final long owner=ownerId();
            executor.execute(()->{
                byte[] made=null;try{made=BackupFile.seal(store.backup(owner),password);}catch(Exception | OutOfMemoryError e){android.util.Log.w("ShivAi","Backup failed");}finally{Arrays.fill(password,'\0');}
                final byte[] file=made;
                runOnUiThread(()->{transferBusy=false;if(destroyed)return;if(file==null){toast("Could not create the backup.");return;}
                    pendingExport=file;Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/octet-stream");intent.putExtra(Intent.EXTRA_TITLE,"shivai-backup-"+new SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date())+".svb");
                    try{startActivityForResult(intent,EXPORT_BACKUP);}catch(ActivityNotFoundException e){pendingExport=null;toast("No file picker is available.");}
                });
            });
        });});dialog.show();
    }
    private void chooseBackup(){
        if(busy||refining||transferBusy){toast("Finish the current task first.");return;}
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("*/*");
        try{startActivityForResult(intent,IMPORT_BACKUP);}catch(ActivityNotFoundException e){toast("No file picker is available.");}
    }
    private void restoreDialog(android.net.Uri uri){
        LinearLayout box=column();box.setPadding(dp(20),0,dp(20),0);box.addView(text("Adds conversations and voices that are missing. Nothing on this phone is replaced or deleted.",15,MUTED,false));
        EditText field=passwordField("Backup password");box.addView(field);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Restore backup").setView(scrollDialog(box)).setNegativeButton("Cancel",null).setPositiveButton("Restore",null).create();
        dialog.setOnShowListener(x->{dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.getButton(-1).setOnClickListener(v->{
            if(field.length()==0){field.setError("Enter the password");return;}
            final char[] password=field.getText().toString().toCharArray();field.setText("");dialog.dismiss();transferBusy=true;toast("Restoring…");
            executor.execute(()->{
                long[] added=null;
                try(java.io.InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new java.io.IOException("No document");added=store.restore(BackupFile.open(BackupFile.read(in),password));}
                catch(Exception | OutOfMemoryError e){android.util.Log.w("ShivAi","Restore failed");}finally{Arrays.fill(password,'\0');}
                final long[] done=added;
                runOnUiThread(()->{transferBusy=false;if(destroyed)return;
                    if(done!=null&&done[2]>0&&ownerId()==0)getPreferences(MODE_PRIVATE).edit().putLong("ownerProfile",done[2]).apply();
                    if(done!=null)go("memories");
                    new AlertDialog.Builder(this).setTitle(done==null?"Not restored":"Backup restored").setMessage(done==null?"Check the password and that this is a complete ShivAi backup. Nothing was changed.":done[1]+" conversations and "+done[0]+" voice profiles added.").setPositiveButton("OK",null).show();
                });
            });
        });});dialog.show();
    }
    // App lock uses the phone's own fingerprint, face or PIN screen. No secret is stored here.
    private boolean unlocked,lockDeclined;private long leftAt;private Dialog lockCover;
    private boolean lockEnabled(){return getPreferences(MODE_PRIVATE).getBoolean("appLock",false);}
    private boolean phoneSecure(){KeyguardManager k=(KeyguardManager)getSystemService(KEYGUARD_SERVICE);return k!=null&&k.isDeviceSecure();}
    private void applyPrivacyFlag(){if(lockEnabled())getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);}
    private void showLock(){
        if(lockCover==null){
            LinearLayout cover=column();cover.setBackgroundColor(BG);cover.setGravity(Gravity.CENTER);cover.setClickable(true);cover.setPadding(dp(32),dp(32),dp(32),dp(32));
            TextView t=text("ShivAi is locked",24,WHITE,true);t.setGravity(Gravity.CENTER);cover.addView(t);addButton(cover,button("Unlock",true,this::askUnlock));
            // Its own window, so it also covers any dialog that was open.
            Dialog window=new Dialog(this,android.R.style.Theme_Black_NoTitleBar_Fullscreen);window.setContentView(cover);window.setCancelable(false);
            window.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            window.setOnKeyListener((d,code,event)->{if(code==KeyEvent.KEYCODE_BACK&&event.getAction()==KeyEvent.ACTION_UP)moveTaskToBack(true);return code==KeyEvent.KEYCODE_BACK;});
            window.show();lockCover=window;
        }
        View content=findViewById(android.R.id.content);if(content!=null)content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }
    private void hideLock(){
        if(lockCover!=null){lockCover.dismiss();lockCover=null;}
        View content=findViewById(android.R.id.content);if(content!=null)content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    }
    @SuppressWarnings("deprecation") private void askUnlock(){
        KeyguardManager k=(KeyguardManager)getSystemService(KEYGUARD_SERVICE);
        Intent ask=k==null?null:k.createConfirmDeviceCredentialIntent("Unlock ShivAi",null);
        if(ask==null){unlocked=true;hideLock();toast("The phone has no screen lock, so ShivAi cannot stay locked.");return;}
        try{startActivityForResult(ask,UNLOCK);}catch(ActivityNotFoundException e){unlocked=true;hideLock();}
    }
    private void checkLock(){
        if(!lockEnabled())return;
        if(unlocked&&leftAt>0&&SystemClock.elapsedRealtime()-leftAt>60000)unlocked=false;
        leftAt=0;if(unlocked)return;
        showLock();if(lockDeclined){lockDeclined=false;return;}askUnlock();
    }
    @Override protected void onStop(){super.onStop();if(unlocked)leftAt=SystemClock.elapsedRealtime();}
    private void toggleLock(){
        if(!lockEnabled()&&!phoneSecure()){toast("First set a PIN, pattern or fingerprint in the phone's settings.");return;}
        boolean on=!lockEnabled();getPreferences(MODE_PRIVATE).edit().putBoolean("appLock",on).apply();unlocked=true;applyPrivacyFlag();render();
    }
    private List<String> registeredNames(){List<String> names=new ArrayList<>();for(Store.Person p:store.people())names.add(p.name);return names;}
    /** Names likely to be spoken: registered voices, then people met at events in the last 30 days
     * (most recent first), at most 60. They help the speech models and the name repair. */
    private List<String> likelyNames(){
        LinkedHashSet<String> out=new LinkedHashSet<>();
        for(Store.Person p:store.people())if(p.name!=null&&!p.name.trim().isEmpty())out.add(p.name.trim());
        long since=System.currentTimeMillis()-30L*24*60*60*1000;
        for(Store.Encounter e:store.encounters(null)){
            if(out.size()>=60||e.start<since)break;
            if(e.name!=null&&!e.name.trim().isEmpty())out.add(e.name.trim());
        }
        return new ArrayList<>(out);
    }
    private long ownerId(){return getPreferences(MODE_PRIVATE).getLong("ownerProfile",0);}
    private String ownerName(){long id=ownerId();if(id!=0)for(Store.Person p:store.people())if(p.id==id&&!"shared".equals(p.source))return p.name;return null;}
    private List<MeetingMerge.Line> meetingLines(long id){
        String owner=ownerName();String key="person:"+ownerId();List<MeetingMerge.Line> out=new ArrayList<>();
        for(Store.Line l:store.lines(id)){
            String confirmed="Unknown speaker".equals(l.name)?null:l.name;
            // Only a strong match to this phone's own registered voice counts as the owner speaking.
            String mine=confirmed==null&&"owner".equals(l.kind)?l.candidate:confirmed==null&&owner!=null&&key.equals(l.key)&&"high".equals(l.kind)?owner:null;
            boolean conflict="owner_conflict".equals(l.kind);
            String other=mine==null&&confirmed==null&&l.hasCandidate()?l.candidate:null;
            MeetingMerge.Line row=new MeetingMerge.Line(l.seconds,l.text,confirmed,mine,other,l.reviewText,conflict);row.imported=l.imported();out.add(row);
        }
        return out;
    }
    private void shareMeeting(long id){
        if(busy||refining||transferBusy){toast("Finish the current task first.");return;}
        final String owner=ownerName();
        LinearLayout box=column();box.setPadding(dp(20),0,dp(20),0);
        box.addView(text("Creates an encrypted file with this transcript and its names, for someone who recorded the same conversation on another phone. No audio or voice profile is included. You cannot take back a copy.",15,MUTED,false));
        if(owner==null)box.addView(text("Your own voice is not set. Register it in People and tap This is me, so the other phone knows which words are yours.",15,BLUE,true));
        CheckBox consent=new CheckBox(this);consent.setText("Everyone in this conversation agrees to share the transcript.");box.addView(consent);
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle("Send to another phone").setView(scrollDialog(box)).setNegativeButton("Cancel",null).setPositiveButton("Create file",null);
        if(Server.configured())builder.setNeutralButton("Send by code",null);
        AlertDialog dialog=builder.create();
        dialog.setOnShowListener(x->{Button b=dialog.getButton(-1);Button code=dialog.getButton(AlertDialog.BUTTON_NEUTRAL);b.setEnabled(false);if(code!=null)code.setEnabled(false);
            consent.setOnCheckedChangeListener((a,checked)->{b.setEnabled(checked);if(code!=null)code.setEnabled(checked);});
            if(code!=null)code.setOnClickListener(v->{dialog.dismiss();sendByCode(id,owner);});
            b.setOnClickListener(v->{
            dialog.dismiss();byte[] key=ProfileTransfer.newKey();byte[] sealed;String display;
            try{sealed=MeetingTransfer.seal(new MeetingTransfer.Meeting(owner,store.memoryLanguage(id),meetingLines(id)),key);display=ProfileTransfer.displayKey(key);}
            catch(Exception e){toast("Could not create the file. The conversation may be too long.");return;}
            finally{Arrays.fill(key,(byte)0);}
            showTransferKey(sealed,display,"shivai-conversation.svm",EXPORT_MEETING);
        });});dialog.show();
    }
    /** Roles from Gemini, shown with the words they came from. */
    void whoIsWho(long id,List<Store.Line> lines){
        LinearLayout w=panel();w.addView(text("Who's who",17,WHITE,true));
        List<Server.Role> roles=Server.parse(store.roles(id));
        if(roles.isEmpty())w.addView(text(store.roles(id)==null?"Find each person's role, such as founder or investor, from what was said.":"No roles were mentioned in this conversation.",14,MUTED,false));
        for(Server.Role r:roles){
            space(w,10);w.addView(text((r.name.isEmpty()?r.speaker:r.name)+(r.present?"":" (mentioned)"),16,WHITE,true));
            w.addView(text(r.label(),15,BLUE,true));
            w.addView(text("“"+r.evidence+"”"+("low".equals(r.confidence)?" · unsure":""),13,MUTED,false));
        }
        addButton(w,button(store.roles(id)==null?"Find roles with Gemini":"Check again with Gemini",false,()->{
            if(busy||refining||transferBusy){toast("Finish the current task first.");return;}
            LinearLayout box=column();box.setPadding(dp(20),0,dp(20),0);
            box.addView(text("The words of this conversation (no audio) are sent to Google Gemini, through Firebase, to find people's roles. ShivAi uses Gemini's free tier, where Google may use what is sent to improve its products, so don't use this for confidential conversations. Gemini can make mistakes, so each role shows the words it came from.",15,MUTED,false));
            CheckBox consent=new CheckBox(this);consent.setText("Everyone in this conversation agrees to this.");box.addView(consent);
            AlertDialog d=new AlertDialog.Builder(this).setTitle("Find roles with Gemini").setView(scrollDialog(box)).setNegativeButton("Cancel",null).setPositiveButton("Send",null).create();
            d.setOnShowListener(x->{Button b=d.getButton(-1);b.setEnabled(false);consent.setOnCheckedChangeListener((a,c)->b.setEnabled(c));b.setOnClickListener(v->{
                d.dismiss();transferBusy=true;toast("Asking Gemini…");
                executor.execute(()->{String problem=null;
                    try{store.saveRoles(id,Server.roles(lines));}catch(java.io.IOException e){problem=e instanceof Server.Problem?e.getMessage():"Could not reach the ShivAi server.";}
                    final String failure=problem;
                    runOnUiThread(()->{transferBusy=false;if(destroyed)return;if(failure!=null)toast(failure);if(viewingMemory&&openMemory==id)showMemory(id);});
                });
            });});d.show();
        }));
    }
    /** The other phone sends a code; the meeting comes through the server, still locked. */
    private void meetingCodeDialog(long id){
        if(EventsCloud.uid()==null||!EventsCloud.verified()){toast("Sign in on the Events tab first, and verify your email.");return;}
        if(busy||refining||transferBusy){toast("Finish the current task first.");return;}
        EditText input=new EditText(this);input.setHint("Meeting code");input.setSingleLine();
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Combine using a code").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Combine",null).create();
        dialog.setOnShowListener(x->{dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.getButton(-1).setOnClickListener(v->{
            String[] parts=MeetingCode.split(input.getText().toString());final byte[] key;
            try{if(parts==null)throw new IllegalArgumentException();key=ProfileTransfer.parseKey(parts[1]);}catch(Exception e){input.setError("Enter the entire meeting code.");return;}
            input.setText("");dialog.dismiss();mergeTarget=id;
            combine(id,key,()->Server.download(parts[0]));
        });});dialog.setOnDismissListener(x->input.setText(""));dialog.show();
    }
    interface MeetingSource{byte[] get()throws Exception;}
    private void combine(long target,byte[] key,MeetingSource source){
            transferBusy=true;toast("Combining…");
            final List<MeetingMerge.Line> mine=meetingLines(target);final String language=store.memoryLanguage(target),engine=store.memoryEngine(target),me=ownerName();
            executor.execute(()->{
                String problem=null;MeetingMerge.Result merged=null;long saved=0;
                try{
                    MeetingTransfer.Meeting other=MeetingTransfer.open(source.get(),key);
                    merged=MeetingMerge.merge(mine,MeetingMerge.received(other.lines,me));
                    if(merged==null)problem="These recordings do not seem to be the same conversation. Nothing was changed.";
                    else saved=store.save(language,engine,mergedLines(merged));
                }catch(Server.Problem e){problem=e.getMessage();}
                catch(Exception e){problem="Could not open it. Check the key or code, and that it is a ShivAi conversation.";}
                finally{Arrays.fill(key,(byte)0);}
                final String failure=problem;final MeetingMerge.Result result=merged;final long id=saved;
                runOnUiThread(()->{transferBusy=false;if(destroyed)return;
                    if(failure!=null){new AlertDialog.Builder(this).setTitle("Not combined").setMessage(failure).setPositiveButton("OK",null).show();return;}
                    transcriptMode=true;showMemory(id);
                    new AlertDialog.Builder(this).setTitle("Combined conversation saved").setMessage(result.matched+" passages were heard by both phones, "+(result.onlyFirst+result.onlySecond)+" by only one."+(result.conflicts>0?" "+result.conflicts+" have two possible speakers and need your review.":"")+" Words and names that came only from the other phone are marked, because this phone did not hear them. Your original recording is unchanged. You can combine more phones from here.").setPositiveButton("OK",null).show();
                });
            });
    }
    /** Locks the meeting on this phone, then the server only passes it on. */
    private void sendByCode(long id,String owner){
        if(EventsCloud.uid()==null||!EventsCloud.verified()){toast("Sign in on the Events tab first, and verify your email.");return;}
        byte[] key=ProfileTransfer.newKey();final byte[] sealed;final String display;
        try{sealed=MeetingTransfer.seal(new MeetingTransfer.Meeting(owner,store.memoryLanguage(id),meetingLines(id)),key);display=ProfileTransfer.displayKey(key);}
        catch(Exception e){toast("Could not prepare it. The conversation may be too long.");return;}
        finally{Arrays.fill(key,(byte)0);}
        transferBusy=true;toast("Sending…");
        executor.execute(()->{String id2=null,problem=null;
            try{id2=Server.upload(sealed);}catch(Server.Problem e){problem=e.getMessage();}catch(Exception e){problem="Could not send it. Try again later.";}
            final String serverId=id2,failure=problem;
            runOnUiThread(()->{transferBusy=false;if(destroyed)return;
                if(failure!=null){toast(failure);return;}
                String c=MeetingCode.code(serverId,display);
                TextView shown=text(c,17,WHITE,true);shown.setTextIsSelectable(true);
                LinearLayout box=column();box.setPadding(dp(20),0,dp(20),0);box.addView(text("On the other phone, open the same conversation and tap Combine using a code. The code works for 24 hours. Share it only with that person.",15,MUTED,false));space(box,10);box.addView(shown);
                AlertDialog d=new AlertDialog.Builder(this).setTitle("Meeting code").setView(scrollDialog(box)).setPositiveButton("Done",null)
                    .setNeutralButton("Share code",(x,w)->{Intent send=new Intent(Intent.ACTION_SEND);send.setType("text/plain");send.putExtra(Intent.EXTRA_TEXT,"ShivAi meeting code: "+c);startActivity(Intent.createChooser(send,"Share code"));}).create();
                d.setOnShowListener(x->d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE));d.show();
            });
        });
    }
    private void chooseMeeting(long id){
        if(busy||refining||transferBusy){toast("Finish the current task first.");return;}
        mergeTarget=id;Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("*/*");
        try{startActivityForResult(intent,IMPORT_MEETING);}catch(ActivityNotFoundException e){toast("No file picker is available.");}
    }
    private void meetingKeyDialog(android.net.Uri uri){
        final long target=mergeTarget;if(target==0){toast("Open the conversation and choose the file again.");return;}
        EditText input=new EditText(this);input.setHint("Private transfer key");input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);input.setSingleLine();
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Combine with another phone").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Combine",null).create();
        dialog.setOnShowListener(x->{dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.getButton(-1).setOnClickListener(v->{
            final byte[] key;try{key=ProfileTransfer.parseKey(input.getText().toString());}catch(Exception e){input.setError("Enter the entire transfer key.");return;}
            input.setText("");dialog.dismiss();
            combine(target,key,()->{try(java.io.InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new java.io.IOException("No document");return MeetingTransfer.read(in);}});
        });});dialog.setOnDismissListener(x->input.setText(""));dialog.show();
    }
    private static List<Store.Line> mergedLines(MeetingMerge.Result merged){
        List<Store.Line> out=new ArrayList<>();
        for(MeetingMerge.Line l:merged.lines){
            String candidate=l.confirmed!=null?null:l.owner!=null?l.owner:l.suggested;
            String kind=candidate==null?null:l.conflict?"owner_conflict":l.owner!=null?"owner":"medium";
            Store.Line row=new Store.Line(0,l.seconds,l.text,l.confirmed==null?"Unknown speaker":l.confirmed,candidate,kind);
            row.segment=out.size();row.reviewText=l.alternative;if(l.imported)row.key=Store.IMPORTED;row.edited=l.confirmed!=null;out.add(row);
        }
        return out;
    }
    // ShivAi Connect: explicit encrypted document transfer, no network service.
    private static final int EXPORT_PROFILE=210,IMPORT_PROFILE=211,IMPORT_HINDI=212,EXPORT_MEETING=215,IMPORT_MEETING=216,EXPORT_BACKUP=217,IMPORT_BACKUP=218,UNLOCK=219;
    private long mergeTarget;
    private byte[] pendingExport;
    private volatile boolean transferBusy;
    void exportProfile(Store.Person person){
        if(busy||refining||transferBusy){toast("Finish the current task first.");return;}
        if(person.samples.isEmpty()||"shared".equals(person.source)){toast("Only locally enrolled voices can be exported.");return;}
        LinearLayout box=column();box.setPadding(dp(20),0,dp(20),0);
        box.addView(text("The encrypted file contains "+person.name+"'s name and "+person.samples.size()+" voice features, not audio or conversations. Recipients can use their own copy offline. You cannot remotely revoke that copy.",15,MUTED,false));
        CheckBox consent=new CheckBox(this);consent.setText("The registered person explicitly agrees to share their voice profile with the intended recipient.");box.addView(consent);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Share voice profile").setView(scrollDialog(box)).setNegativeButton("Cancel",null).setPositiveButton("Create transfer",null).create();
        dialog.setOnShowListener(x->{Button b=dialog.getButton(-1);b.setEnabled(false);consent.setOnCheckedChangeListener((a,checked)->b.setEnabled(checked));b.setOnClickListener(v->{dialog.dismiss();createProfileTransfer(person);});});dialog.show();
    }
    private void createProfileTransfer(Store.Person person){
        byte[] key=ProfileTransfer.newKey();byte[] sealed;
        String display;
        try{sealed=ProfileTransfer.seal(person.name,person.samples,key);display=ProfileTransfer.displayKey(key);}
        catch(Exception e){toast("Could not create the encrypted profile.");return;}
        finally{Arrays.fill(key,(byte)0);}
        showTransferKey(sealed,display,"shivai-profile.svp",EXPORT_PROFILE);
    }
    private void showTransferKey(byte[] sealed,String display,String fileName,int request){
        LinearLayout box=column();box.setPadding(dp(20),0,dp(20),0);
        box.addView(text("Keep this key private. Give it to the intended recipient separately from the encrypted file. ShivAi will not save it or be able to recover it.",14,MUTED,false));
        TextView secret=text(display,18,WHITE,true);secret.setTextIsSelectable(true);secret.setTypeface(Typeface.MONOSPACE);box.addView(secret);
        CheckBox ready=new CheckBox(this);ready.setText("I have kept the key safely.");box.addView(ready);
        final boolean[] selected={false};
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Private transfer key").setView(scrollDialog(box)).setNegativeButton("Cancel",null).setPositiveButton("Choose file location",null).create();
        dialog.setOnShowListener(x->{dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);Button b=dialog.getButton(-1);b.setEnabled(false);ready.setOnCheckedChangeListener((a,checked)->b.setEnabled(checked));b.setOnClickListener(v->{
            selected[0]=true;if(pendingExport!=null)Arrays.fill(pendingExport,(byte)0);pendingExport=sealed;dialog.dismiss();
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/octet-stream");intent.putExtra(Intent.EXTRA_TITLE,fileName);
            try{startActivityForResult(intent,request);}catch(ActivityNotFoundException e){Arrays.fill(pendingExport,(byte)0);pendingExport=null;toast("No file picker is available.");}
        });});
        dialog.setOnDismissListener(d->{secret.setText("");if(!selected[0])Arrays.fill(sealed,(byte)0);});dialog.show();
    }
    void chooseProfile(){
        if(busy||refining||transferBusy){toast("Finish the current task first.");return;}
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("*/*");
        try{startActivityForResult(intent,IMPORT_PROFILE);}catch(ActivityNotFoundException e){toast("No file picker is available.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==EXPORT_PROFILE||request==EXPORT_MEETING||request==EXPORT_BACKUP){
            final byte[] payload=pendingExport;pendingExport=null;
            if(payload==null){if(result==RESULT_OK)toast("Transfer expired. Create a new transfer.");return;}
            if(result!=RESULT_OK||data==null||data.getData()==null){Arrays.fill(payload,(byte)0);return;}
            final android.net.Uri uri=data.getData();transferBusy=true;
            executor.execute(()->{
                boolean success=false;
                try{
                    try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"w")){
                        if(out==null)throw new java.io.IOException("No output");out.write(payload);out.flush();
                    }
                    success=true;
                }catch(Exception e){/* report generic error; no profile data in logs */}
                finally{Arrays.fill(payload,(byte)0);}
                final boolean saved=success;runOnUiThread(()->{transferBusy=false;if(!destroyed)toast(saved?(request==EXPORT_BACKUP?"Backup saved. Keep the password safe; it cannot be recovered.":"Encrypted file saved. Send it and the key separately."):"Could not save the encrypted file.");});
            });
        }else if(request==IMPORT_PROFILE&&result==RESULT_OK&&data!=null&&data.getData()!=null)importKeyDialog(data.getData());
        else if(request==UNLOCK){
            if(result==RESULT_OK){unlocked=true;hideLock();}else{lockDeclined=true;moveTaskToBack(true);}
        }else if(request==IMPORT_BACKUP&&result==RESULT_OK&&data!=null&&data.getData()!=null)restoreDialog(data.getData());
        else if(request==IMPORT_MEETING&&result==RESULT_OK&&data!=null&&data.getData()!=null)meetingKeyDialog(data.getData());
        else if(request==IMPORT_HINDI&&result==RESULT_OK&&data!=null&&data.getData()!=null){
            final android.net.Uri uri=data.getData();transferBusy=true;toast("Verifying and installing Hindi model…");
            executor.execute(()->{
                boolean success=false;
                try(java.io.InputStream in=getContentResolver().openInputStream(uri)){Models.installHindi(this,in);success=true;}
                catch(Exception e){android.util.Log.w("ShivAi","Hindi model import rejected");}
                final boolean installed=success;
                runOnUiThread(()->{transferBusy=false;if(destroyed)return;
                    if(installed){lang=Models.HI;getPreferences(MODE_PRIVATE).edit().putString("lang",lang).apply();render();toast("Hindi speech pack ready.");}
                    else toast("Model not installed. Select the original "+Models.HI_PACK+" and check free storage.");
                });
            });
        }
    }
    private boolean canChangeSpeechPack(){
        if(busy||refining||transferBusy||comparisonRunning()||pending!=null){toast("Finish or discard the pending recording review first.");return false;}
        return true;
    }
    private String effectiveSpeechMode(){
        return speechMode;
    }
    private void requestHindiPack(){
        if(busy||refining||transferBusy){toast("Finish the current task first.");return;}
        new AlertDialog.Builder(this).setTitle("Install Hindi speech pack")
            .setMessage("This smaller build has English only. To enable Hindi live drafts, download the original "+Models.HI_PACK+" from alphacephei.com/vosk/models in your browser, then select the ZIP. It is about 44 MB and is verified before installation. No data or voice recordings are uploaded.")
            .setNegativeButton("Cancel",null).setPositiveButton("Choose model ZIP",(d,w)->{
                Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("*/*");
                try{startActivityForResult(intent,IMPORT_HINDI);}catch(ActivityNotFoundException e){toast("No file picker is available.");}
            }).show();
    }
    private void importKeyDialog(android.net.Uri uri){
        LinearLayout box=column();box.setPadding(dp(20),0,dp(20),0);
        box.addView(text("Only open files sent by the registered person with their consent. A transfer file is not proof of identity.",14,MUTED,false));
        EditText input=new EditText(this);input.setHint("Private transfer key");input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);input.setSingleLine();box.addView(input);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Unlock shared profile").setView(scrollDialog(box)).setNegativeButton("Cancel",null).setPositiveButton("Unlock",null).create();
        dialog.setOnShowListener(x->{dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.getButton(-1).setOnClickListener(v->{
            final byte[] key;try{key=ProfileTransfer.parseKey(input.getText().toString());}catch(Exception e){input.setError("Enter the entire transfer key.");return;}
            input.setText("");dialog.dismiss();transferBusy=true;
            executor.execute(()->{
                ProfileTransfer.Profile profile=null;
                try(java.io.InputStream in=getContentResolver().openInputStream(uri)){
                    if(in==null)throw new java.io.IOException("No document");byte[] payload=ProfileTransfer.readBounded(in);
                    try{profile=ProfileTransfer.open(payload,key);}finally{Arrays.fill(payload,(byte)0);}
                }catch(Exception e){/* wrong key, corrupted file or unsupported model */}
                finally{Arrays.fill(key,(byte)0);}
                final ProfileTransfer.Profile opened=profile;
                runOnUiThread(()->{transferBusy=false;if(destroyed){if(opened!=null)for(double[] a:opened.samples)Arrays.fill(a,0);return;}if(opened==null){toast("Could not unlock this file. Check the key and model version.");return;}confirmImportedProfile(opened);});
            });
        });});dialog.setOnDismissListener(x->input.setText(""));dialog.show();
    }
    private void confirmImportedProfile(ProfileTransfer.Profile profile){
        LinearLayout box=column();box.setPadding(dp(20),0,dp(20),0);
        box.addView(text(profile.name,23,WHITE,true));box.addView(text(profile.samples.size()+" voice samples. This will create a separate local profile; no existing person will be overwritten.",14,MUTED,false));
        ConversationIdentity.Reference incoming=new ConversationIdentity.Reference(profile.name,profile.samples,false,"incoming",true);
        for(Store.Person p:store.people()){
            double match=-1;for(double[] sample:profile.samples)match=Math.max(match,p.match(sample));
            if(match>=EnrollmentQuality.DUPLICATE_MATCH&&!ConversationIdentity.samePerson(incoming,reference(p))){box.addView(text("This voice sounds like "+p.name+", who is already saved here. With two names for one voice, ShivAi will name neither.",15,BLUE,true));break;}
        }
        CheckBox consent=new CheckBox(this);consent.setText("I have this person's permission to store and use their voice profile for speaker suggestions.");box.addView(consent);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Import unverified voice profile").setView(scrollDialog(box)).setNegativeButton("Cancel",null).setPositiveButton("Import",null).create();
        dialog.setOnShowListener(x->{Button b=dialog.getButton(-1);b.setEnabled(false);consent.setOnCheckedChangeListener((a,checked)->b.setEnabled(checked));b.setOnClickListener(v->{
            try{store.importProfile(profile);dialog.dismiss();page="people";render();toast("Shared profile added. Matches still require review.");}
            catch(Exception e){dialog.dismiss();toast("Could not import the profile.");}
        });});dialog.setOnDismissListener(x->{for(double[] a:profile.samples)Arrays.fill(a,0);});dialog.show();
    }
    void enrollDialog(){enrollDialog(null);}
    void enrollDialog(Store.Person existing){
        LinearLayout v=column();v.setPadding(dp(20),dp(10),dp(20),dp(4));
        EditText name=new EditText(this);name.setHint("Full name");name.setSingleLine();name.setText(existing==null?"":existing.name);name.setEnabled(existing==null);v.addView(name);
        CheckBox c=new CheckBox(this);c.setText("This person agrees to save their voice features on this phone.");v.addView(c);
        v.addView(text("Speak naturally for about 24 seconds, alone in a quiet room. If clear speech is insufficient, recording can continue up to 40 seconds. We stop automatically after three consistent sections; a conflicting voice requires a new sample.",14,MUTED,false));
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Register voice").setView(scrollDialog(v)).setNegativeButton("Cancel",null).setPositiveButton("Record sample",null).create();
        d.setOnShowListener(x->{Button b=d.getButton(-1);b.setEnabled(false);c.setOnCheckedChangeListener((z,y)->b.setEnabled(y));b.setOnClickListener(z->{String n=name.getText().toString().trim();if(n.isEmpty()||n.length()>80){name.setError("Enter a name (1–80 characters)");return;}d.dismiss();long id=existing==null?0:existing.id;withMic(()->begin(n,true,id));});});d.show();
    }
    void withMic(Runnable action){
        boolean mic=checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
        // Ask once for the notification that shows a background recording. Recording works without it.
        final String notify="android.permission.POST_NOTIFICATIONS";
        boolean ask=Build.VERSION.SDK_INT>=33&&checkSelfPermission(notify)!=PackageManager.PERMISSION_GRANTED&&!getPreferences(MODE_PRIVATE).getBoolean("askedNotifications",false);
        if(mic&&!ask){action.run();return;}
        permissionAction=action;
        if(ask)getPreferences(MODE_PRIVATE).edit().putBoolean("askedNotifications",true).apply();
        requestPermissions(ask?(mic?new String[]{notify}:new String[]{Manifest.permission.RECORD_AUDIO,notify}):new String[]{Manifest.permission.RECORD_AUDIO},MIC);
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(request==MIC){Runnable a=permissionAction;permissionAction=null;if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED){if(a!=null)a.run();}else toast("Microphone permission is required.");}}
    private PowerManager.WakeLock processor;
    /** A locked phone may otherwise sleep in the middle of checking, while the audio deadline keeps running. */
    private void holdProcessor(boolean on){
        try{
            if(on&&(processor==null||!processor.isHeld())){
                PowerManager power=(PowerManager)getSystemService(POWER_SERVICE);if(power==null)return;
                processor=power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"shivai:speech");processor.setReferenceCounted(false);
                processor.acquire(10*3600000L);
            }else if(!on&&processor!=null){if(processor.isHeld())processor.release();processor=null;}
        }catch(RuntimeException e){android.util.Log.w("ShivAi","Could not keep the processor awake");}
    }
    /** A sleeping display pauses the activity, which ends capture. Hold the
     * screen on only while recording, registering a voice or refining. */
    private void updateAwake(){
        if(destroyed)return; // onDestroy already stopped the service; a newer window may own it now.
        boolean background=RecordingService.active();
        holdProcessor(busy||refining);
        if(!busy&&refining)RecordingService.finishing();
        if(!busy&&!refining)RecordingService.stop(this);
        // With the service running the display may sleep; otherwise it must not.
        if((busy||refining)&&!background)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    boolean captureActive(){return busy;}
    void begin(String name,boolean match){begin(name,match,0);}
    void begin(String name,boolean match,long profileId){
        if(busy||transferBusy){toast("Finish the current task first.");return;}
        if(refining){toast("The last recording is still being checked. Wait, or cancel it: parts already checked are kept.");return;}
        if(name==null&&!Models.EN.equals(lang)&&!Models.available(this,Models.HI)){requestHindiPack();return;}
        if(Models.EN.equals(lang)&&!Models.available(this,Models.EN)){getPack(PlayPacks.ENGLISH,Models.EN,false);return;}
        discardPending();
        page="record";live.clear();liveNoteKeys.clear();render();
        enrollName=name;matchEnabled=match;interruptedByPause=false;busy=true;running=true;
        if(name==null)RecordingService.start(this,this::updateAwake,this::stop);
        updateAwake();
        final String selected=lang;final boolean useSpk=match;final String requested=name;final String mode=name==null?effectiveSpeechMode():TranscriptPolicy.FAST;
        status.setText("Preparing offline models…");partial.setText("First use may take a minute. Keep the app open.");recordButton.setText("Cancel");
        if(requested!=null)executor.execute(()->captureEnrollment(requested,profileId));
        else executor.execute(()->capture(selected,useSpk,mode));
    }
    /** Enrollment uses only VAD and speaker embeddings. Do not unpack or initialize ASR. */
    private void captureEnrollment(String name,long profileId){
        String problem=null; EnrollmentQuality.Result result=null;
        EnrollmentQuality quality=new EnrollmentQuality();final List<Store.Person> matches=new ArrayList<>();
        AudioRecord mic=null;MicPump pump=null;LocalVoice voice=null;
        try{
            voice=new LocalVoice(this,true);
            if(!voice.speakerReady())throw new IllegalStateException("Voice registration is unavailable on this device.");
            if(running){
                List<double[]> existing=null;List<List<double[]>> others=new ArrayList<>();
                List<Store.Person> saved=store.people();
                if(profileId==0)for(Store.Person person:saved){others.add(person.samples);matches.add(person);}
                else{
                    boolean found=false;Store.Person chosen=null;
                    for(Store.Person person:saved)if(person.id==profileId){existing=person.samples;chosen=person;found=true;}
                    // A second copy of the same person must not block a new sample.
                    for(Store.Person person:saved)if(found&&person!=chosen&&!ConversationIdentity.samePerson(reference(chosen),reference(person)))others.add(person.samples);
                    if(!found)throw new IllegalStateException("The selected profile no longer exists.");
                }
                mic=openMicrophone();mic.startRecording();
                if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Microphone access failed.");
                runOnUiThread(()->{if(destroyed||!running)return;sky.scatter(true);status.setText("Registering "+name);partial.setText("Speak alone in a quiet room • about 24 seconds");recordButton.setText("Stop sample");});
                pump=new MicPump(mic);long total=0,window=0,lastSecond=-1;
                while(true){
                    if(!running)pump.stopInput();
                    byte[] buffer=pump.poll();
                    if(buffer==null){if(pump.done&&pump.queue.isEmpty())break;continue;}
                    voice.append(buffer,buffer.length);total+=buffer.length;window+=buffer.length;
                    if(window>=EnrollmentQuality.WINDOW_SECONDS*32000L){
                        LocalVoice.Features f=voice.finish();quality.addWindow(f.vector,f.frames(),f.inconsistent,f.provisional);window=0;
                        if(quality.ready()||quality.conflicting())running=false;
                    }
                    long sec=total/32000L;
                    if(sec!=lastSecond){
                        lastSecond=sec;final long seconds=sec;final int sections=quality.acceptedWindows();
                        runOnUiThread(()->{if(destroyed||!busy)return;elapsed.setText(String.format(Locale.US,"%02d:%02d",seconds/60,seconds%60));partial.setText("Clear sections: "+sections+"/3 • "+(seconds>=24?"Collecting extra clear speech (up to 40s)":"Keep speaking naturally"));});
                    }
                    if(sec>=EnrollmentQuality.MAX_SECONDS)running=false;
                }
                if(window>0){LocalVoice.Features f=voice.finish();quality.addWindow(f.vector,f.frames(),f.inconsistent,f.provisional);}
                if(pump.error!=null)problem=pump.error;
                else if(interruptedByPause)problem="Enrollment interrupted. No sample was saved.";
                else if(!voice.speakerReady())problem="Voice analysis stopped unexpectedly. Please try again.";
                else result=quality.finish(existing,others);
            }
        }catch(Throwable e){problem=e.getMessage()==null?"Could not complete voice enrollment.":e.getMessage();}
        finally{
            if(pump!=null)pump.close();
            if(mic!=null){try{mic.stop();}catch(Exception ignored){}mic.release();}
            if(voice!=null)voice.close();
        }
        final EnrollmentQuality.Result evaluated=result;final String failure=problem;
        runOnUiThread(()->{
            busy=false;running=false;updateAwake();if(destroyed){if(evaluated!=null&&evaluated.sample!=null)Arrays.fill(evaluated.sample,0);return;}page="people";render();
            String reason=failure!=null?failure:evaluated!=null?evaluated.reason:"Enrollment cancelled; no sample saved.";
            if(failure==null&&evaluated!=null&&evaluated.accepted()&&evaluated.duplicate>=0&&evaluated.duplicate<matches.size()){
                Store.Person match=matches.get(evaluated.duplicate);
                if(!("shared".equals(match.source)&&match.name.equalsIgnoreCase(name))){alreadySaved(name,evaluated.sample,match);return;}
            }
            if(failure==null&&evaluated!=null&&evaluated.accepted()){
                try{store.savePerson(name,profileId,evaluated.sample);render();toast("Voice sample saved. Matches remain suggestions.");return;}
                catch(Exception e){reason="Could not save the voice sample.";}
                finally{Arrays.fill(evaluated.sample,0);}
            }
            new AlertDialog.Builder(this).setTitle("Voice sample not saved").setMessage(reason).setPositiveButton("OK",null).show();
        });
    }
    private static ConversationIdentity.Reference reference(Store.Person p){return new ConversationIdentity.Reference(p.name,p.samples,false,"person:"+p.id,"shared".equals(p.source));}
    /** The same voice under two names can never be told apart, so ask before saving a copy. */
    private void alreadySaved(String name,double[] sample,Store.Person match){
        boolean shared="shared".equals(match.source);
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("This voice sounds like "+match.name)
            .setMessage(match.name+" is already saved on this phone. If you save the same voice under another name, ShivAi cannot tell the two apart and will name neither.")
            .setNegativeButton("Cancel",null)
            .setNeutralButton("Save as "+name,(d,w)->saveSample(name,0,sample));
        if(!shared)b.setPositiveButton("Add to "+match.name,(d,w)->saveSample(match.name,match.id,sample));
        AlertDialog dialog=b.create();dialog.setOnDismissListener(d->Arrays.fill(sample,0));dialog.show();
    }
    private void saveSample(String name,long id,double[] sample){
        try{store.savePerson(name,id,sample);render();toast("Voice sample saved. Matches remain suggestions.");}
        catch(Exception e){toast("Could not save the voice sample.");}
    }
    private AudioRecord openMicrophone(){
        int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
        if(min<=0)throw new IllegalStateException("This microphone does not support 16 kHz audio.");
        AudioRecord mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,64000));
        if(mic.getState()!=AudioRecord.STATE_INITIALIZED){mic.release();mic=new AudioRecord(MediaRecorder.AudioSource.MIC,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,64000));}
        if(mic.getState()!=AudioRecord.STATE_INITIALIZED){mic.release();throw new IllegalStateException("Cannot initialize microphone.");}
        return mic;
    }
    void capture(String selected,boolean useSpk,String mode){
        String error=null;boolean usable=false;long checkpointId=0,lastCheckpoint=0;int checkpointed=0;long segmentStart=0;List<String> drafts=new ArrayList<>();PauseCutter cutter=new PauseCutter();boolean saveFailed=false;Map<Integer,String> savedRows=new HashMap<>();
        List<Store.Line> captured=new ArrayList<>();String savedEngine="vosk";
        List<Store.Person> people=Collections.emptyList();
        LiveIdentityCache identityCache=new LiveIdentityCache();
        Model model=null;Recognizer recognizer=null;AudioRecord mic=null;LocalVoice voice=null;
        SpeechSegments segments=null;LiveChecker liveWorker=null;MicPump pump=null;MicMonitor monitor=null;
        try{
            model=new Model(Models.unpack(this,Models.EN.equals(selected)?Models.EN:Models.HI).getAbsolutePath());
            recognizer=new Recognizer(model,16000f);
            voice=new LocalVoice(this,useSpk);
            recognizer.setWords(true);
            if(running){
                segments=new SpeechSegments(new File(getCacheDir(),"shivai-speech-"+UUID.randomUUID()),mode);if(useSpk)people=store.people();if(!TranscriptPolicy.FAST.equals(mode))liveWorker=new LiveChecker(this,selected,likelyNames());
                mic=openMicrophone();
                mic.startRecording();if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Microphone access failed.");
                if(Build.VERSION.SDK_INT>=29)try{monitor=new MicMonitor(mic,silent->runOnUiThread(()->{if(!destroyed&&busy&&running)status.setText(silent?"Microphone in use by another app":"Recording");}));}
                catch(RuntimeException e){android.util.Log.w("ShivAi","Microphone monitoring unavailable");}
                final boolean voiceReady=voice.speakerReady();final boolean vadReady=voice.vadReady();
                recordingSince=System.currentTimeMillis();noticed.clear();seenBefore.clear();
                runOnUiThread(()->{if(destroyed||!running)return;if(metNow!=null)metNow.removeAllViews();sky.scatter(true);status.setText("Recording");partial.setText(useSpk&&!voiceReady?"Listening • speaker names unavailable":"Listening");recordButton.setText("Stop recording");pulse(true);});
                pump=new MicPump(mic,silent->runOnUiThread(()->{if(!destroyed&&busy&&running)status.setText(silent?"No sound from the microphone. Is a call or another app using it?":"Recording");}));long previous=0,lastPreview=0,bytesCaptured=0,passageBytes=0;
                while(true){
                    if(!running)pump.stopInput();
                    byte[] buffer=pump.poll();if(buffer==null){if(pump.done&&pump.queue.isEmpty())break;continue;}
                    int read=buffer.length;bytesCaptured+=read;long sec=bytesCaptured/32000;
                    if(segments!=null)segments.append(buffer,read);
                    voice.append(buffer,read);
                    if(recognizer.acceptWaveForm(buffer,read))drafts.add(recognizer.getResult());
                    passageBytes+=read;
                    int cutAt=cutter.add(buffer,read);boolean endpoint=cutAt>=0;
                    if(endpoint){
                        cutAt=(int)Math.min(cutAt,passageBytes);
                        drafts.add(recognizer.getFinalResult());recognizer.reset();
                        LocalVoice.Features f=voice.finish();
                        finishLiveSegment(segments,SpeechSegments.merge(drafts),segmentStart,f,liveWorker,cutAt);
                        drafts.clear();cutter.cut(cutAt);passageBytes-=cutAt;
                        segmentStart=(bytesCaptured-passageBytes)/32000;
                        // A small durable text checkpoint after a completed utterance. No raw voice records are persisted.
                        if(checkpointId==0||sec-lastCheckpoint>=12){
                            List<ConversationIdentity.Utterance> fresh=new ArrayList<>();
                            for(int i=0;i<segments.items.size();i++){SpeechSegments.Segment seg=segments.items.get(i);String speech=SpeechSegments.currentText(seg);if(!speech.isEmpty())fresh.add(new ConversationIdentity.Utterance(seg.seconds,speech,seg.voice,seg.frames,i,seg.reviewText,SpeechSegments.weakIntro(seg),seg.mixedVoice,seg.provisionalVoice));}
                            if(!fresh.isEmpty()&&checkpointed<segments.items.size()){
                                List<Store.Line> rows=identifyLines(fresh,people,useSpk);
                                for(Store.Line row:rows){SpeechSegments.Segment seg=segments.items.get(row.segment);row.reviewText=seg.reviewText;row.checked=checked(seg,segments);if(!seg.fastText.isEmpty()&&!seg.fastText.equals(row.text))row.originalText=seg.fastText;}
                                // Long recordings: write only passages that changed since the last save.
                                List<Store.Line> changed=new ArrayList<>();
                                final Map<Integer,String> before=new HashMap<>(savedRows);
                                for(Store.Line row:rows){String now=row.checked+"\u001f"+row.text+"\u001f"+row.candidate+"\u001f"+row.kind+"\u001f"+row.key+"\u001f"+row.reviewText;if(!now.equals(savedRows.put(row.segment,now)))changed.add(row);}
                                boolean anyChecked=false;
                                for(SpeechSegments.Segment seg:segments.items)if(seg.liveText!=null){anyChecked=true;break;}
                                String checkpointEngine=anyChecked?"mixed":"vosk";
                                try{
                                    if(checkpointId==0)checkpointId=store.saveWithState(selected,checkpointEngine,rows,"recording");
                                    else store.applyRefinement(checkpointId,checkpointEngine,changed);
                                    checkpointed=segments.items.size();lastCheckpoint=sec;
                                    if(saveFailed){saveFailed=false;runOnUiThread(()->{if(!destroyed&&busy&&running)status.setText("Recording");});}
                                }catch(RuntimeException e){
                                    // Full storage must not end the recording. Words stay in memory; try again after the next passage.
                                    savedRows=before;
                                    if(!saveFailed){saveFailed=true;runOnUiThread(()->{if(!destroyed&&busy&&running)status.setText("Recording • not saved yet, free some storage");});}
                                }
                            }
                        }
                    }
                    long now=SystemClock.elapsedRealtime();
                    if(sec!=previous||endpoint||now-lastPreview>=250){
                        previous=sec;lastPreview=now;final long time=sec;String snippet="";
                        if(!endpoint)try{snippet=(new JSONObject(SpeechSegments.merge(drafts)).optString("text")+" "+new JSONObject(recognizer.getPartialResult()).optString("partial")).trim();}catch(Exception ignored){}
                        final String preview=renderLivePreview(segments,people,useSpk,snippet,identityCache);
                        final String progress=liveWorker==null?"Live draft • Vosk":liveWorker.failed()?"Local check unavailable • draft retained":liveWorker.checking()?"Checking speech ("+liveWorker.queued()+" waiting)":"Live draft • local check ready";
                        runOnUiThread(()->{if(destroyed||!busy)return;elapsed.setText(String.format(Locale.US,"%02d:%02d",time/60,time%60));liveTranscript.setText(preview);partial.setText(progress);liveScroll.post(()->liveScroll.scrollTo(0,Math.max(0,liveTranscript.getHeight()-liveScroll.getHeight())));});
                    }
                    if(sec>=3*3600)running=false;
                }
                drafts.add(recognizer.getFinalResult());
                LocalVoice.Features f=voice.finish();
                finishLiveSegment(segments,SpeechSegments.merge(drafts),segmentStart,f,liveWorker,Integer.MAX_VALUE);
                error=pump.error;if(error==null&&interruptedByPause)error="Recording was interrupted when the app left the foreground. Saved text remains available.";
                usable=error==null;
                if(error==null&&(monitor!=null&&monitor.everSilenced()||pump.dead.ever()))error="For part of this recording the microphone gave no sound (a call or another app may have used it), so some speech may be missing. Everything heard was saved.";
            }
        }catch(Throwable e){error=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
        finally{
            if(liveWorker!=null)liveWorker.seal();if(pump!=null)pump.close();if(monitor!=null)monitor.close();
            if(mic!=null){try{mic.stop();}catch(Exception ignored){}mic.release();}
            if(voice!=null)voice.close();if(recognizer!=null)recognizer.close();if(model!=null)model.close();
        }
        // Save the already-recognized draft; checking continues after Stop.
        PendingRefinement offered=null;
        try{
            if(segments!=null){
                boolean lateLive=liveWorker!=null&&liveWorker.isRunning();
                List<ConversationIdentity.Utterance> statements=new ArrayList<>();
                int local=0,fast=0;
                for(int i=0;i<segments.items.size();i++){
                    SpeechSegments.Segment seg=segments.items.get(i);String words=SpeechSegments.currentText(seg);
                    if(!words.trim().isEmpty()){
                        statements.add(new ConversationIdentity.Utterance(seg.seconds,words,seg.voice,seg.frames,i,seg.reviewText,SpeechSegments.weakIntro(seg),seg.mixedVoice,seg.provisionalVoice));
                        if(seg.liveText!=null)local++;else fast++;
                    }
                }
                captured=identifyLines(statements,people,useSpk);
                for(Store.Line line:captured){
                    SpeechSegments.Segment segment=segments.items.get(line.segment);
                    line.reviewText=segment.reviewText;line.checked=checked(segment,segments);
                    if(!segment.fastText.isEmpty()&&!segment.fastText.equals(line.text))line.originalText=segment.fastText;
                }
                savedEngine=local==0?"vosk":fast==0?"team":"mixed";
                if(segments.retentionWarning&&error==null)error="Some audio clips could not be retained because storage was low or unavailable. The text draft was saved.";
                segments.boundRefinement();
                if(lateLive||segments.hasRetainedAudio()){offered=new PendingRefinement(segments,selected,people,useSpk,liveWorker);segments=null;}
            }
        }catch(Throwable e){error=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
        finally{if(segments!=null)segments.close();}
        final List<Store.Line> ready=captured;final PendingRefinement next=offered;
        final String problem=error;final boolean completed=usable;final long savedCheckpoint=checkpointId;final String engine=savedEngine;
        runOnUiThread(()->finishCapture(selected,engine,ready,completed,problem,next,savedCheckpoint));
    }
    private void finishLiveSegment(SpeechSegments segments,String json,long start,LocalVoice.Features f,LiveChecker worker,int bytes)throws Exception{
        int before=segments.items.size();segments.finish(json,start,f,bytes);
        if(worker!=null&&segments.items.size()>before)worker.offer(segments.items.get(before));
    }
    // Recompute session identity only when a completed segment or its refined
    // wording changes. Partial text updates do not repeatedly score every voice.
    private static final class LiveIdentityCache {
        List<String> text=new ArrayList<>();long lastUpdate;
        List<Store.Line> lines=Collections.emptyList();
    }
    private String renderLivePreview(SpeechSegments segments,List<Store.Person> people,boolean match,String partialText,LiveIdentityCache cache){
        List<String> current=new ArrayList<>(segments.items.size());
        for(SpeechSegments.Segment segment:segments.items)current.add(SpeechSegments.currentText(segment)+"\u001f"+(segment.reviewText==null?"":segment.reviewText)+"\u001f"+SpeechSegments.weakIntro(segment));
        if(!current.equals(cache.text)&&(cache.lines.isEmpty()||SystemClock.elapsedRealtime()-cache.lastUpdate>=750)){
            cache.lastUpdate=SystemClock.elapsedRealtime();
            List<ConversationIdentity.Utterance> statements=new ArrayList<>();
            for(int i=0;i<current.size();i++){
                SpeechSegments.Segment seg=segments.items.get(i);String words=SpeechSegments.currentText(seg);
                if(!words.trim().isEmpty())statements.add(new ConversationIdentity.Utterance(seg.seconds,words,seg.voice,seg.frames,i,seg.reviewText,SpeechSegments.weakIntro(seg),seg.mixedVoice,seg.provisionalVoice));
            }
            cache.lines=identifyLines(statements,people,match);
            cache.text=current;
            for(Store.Line l:cache.lines){String who=l.hasCandidate()?l.candidate:"Unknown speaker".equals(l.name)?null:l.name;if(who!=null)noticePerson(who);}
        }
        LiveDraft draft=new LiveDraft();
        for(int i=Math.max(0,cache.lines.size()-12);i<cache.lines.size();i++){
            Store.Line line=cache.lines.get(i);
            draft.append((line.hasCandidate()?line.displayName()+" (suggested): ":line.key!=null&&line.key.startsWith("unknown:")?line.displayName()+": ":"")+shown(line.text));
        }
        return draft.display(partialText);
    }
    /** People recognised in the current recording, and what is known of them from before. */
    private final Set<String> noticed=Collections.synchronizedSet(new HashSet<>());
    private final List<String[]> seenBefore=Collections.synchronizedList(new ArrayList<>());
    private volatile long recordingSince;
    private LinearLayout metNow;
    /** Someone recognised now was met long ago: put their profile on top of the recorder. */
    private void noticePerson(String name){
        if(recordingSince==0||!noticed.add(name.toLowerCase(Locale.ROOT)))return;
        String me=ownerName();if(me!=null&&me.equalsIgnoreCase(name))return;
        List<Store.Encounter> met=store.metBefore(null,name,recordingSince);
        List<long[]> talks=store.conversationsWith(name,recordingSince-60_000,1);
        if(met.isEmpty()&&talks.isEmpty())return;
        java.text.DateFormat f=java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM);
        String about="",where="";long memory=0;
        if(!met.isEmpty()){Store.Encounter e=met.get(0);about=e.about();where="Met at "+e.where()+" · "+f.format(new Date(e.start));memory=store.memoryDuring(e.start,e.end);}
        if(!talks.isEmpty()&&(memory==0||talks.get(0)[1]>(met.isEmpty()?0:met.get(0).start))){memory=talks.get(0)[0];where=(where.isEmpty()?"":where+"\n")+"Last talked "+f.format(new Date(talks.get(0)[1]));}
        String[] card={name,about,where,String.valueOf(memory)};seenBefore.add(card);
        runOnUiThread(()->{if(!destroyed&&metNow!=null&&"record".equals(page))addMetCard(card);});
    }
    private void addMetCard(String[] card){
        LinearLayout c=column();c.setBackground(shape(0xff182744,BLUE,18));c.setPadding(dp(16),dp(14),dp(16),dp(14));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);metNow.addView(c,0,lp);
        c.addView(text("You've met "+card[0]+" before",17,WHITE,true));
        if(!card[1].isEmpty())c.addView(text(card[1],14,BLUE,true));
        c.addView(text(card[2],13,MUTED,false));
        long memory=Long.parseLong(card[3]);
        if(memory>0)addButton(c,button("Open that conversation",false,()->{if(busy){toast("Stop the recording first.");return;}showMemory(memory);}));
        c.setAlpha(0f);c.setTranslationY(-dp(12));c.animate().alpha(1f).translationY(0f).setDuration(320).start();
    }
    List<Store.Line> identifyLines(List<ConversationIdentity.Utterance> statements,List<Store.Person> people,boolean useSpk){
        List<ConversationIdentity.Reference> known=new ArrayList<>();
        for(Store.Person person:people)known.add(reference(person));
        List<ConversationIdentity.Identity> names=ConversationIdentity.identify(statements,known,useSpk);
        List<Store.Line> result=new ArrayList<>();
        for(int i=0;i<statements.size();i++){
            ConversationIdentity.Utterance u=statements.get(i);ConversationIdentity.Identity identity=names.get(i);
            Store.Line line=new Store.Line(0,u.seconds,u.text,"Unknown speaker",identity.name,identity.kind);line.segment=u.segment;line.key=identity.key;result.add(line);
        }
        return result;
    }
    /** 1: a second model checked it, 0: live draft only, -1: Fast mode, where nothing is checked. */
    private static int checked(SpeechSegments.Segment s,SpeechSegments all){return TranscriptPolicy.FAST.equals(all.mode)?-1:s.liveText!=null||s.reviewText!=null||s.liveDone&&s.liveError==null?1:0;}
    void discardPending(){if(pending!=null){if(pending.worker!=null)pending.worker.seal();pending.segments.close();pending=null;}}
    void offerRefinement(PendingRefinement job,long id){
        if(job==null)return;
        discardPending();
        long now=SystemClock.elapsedRealtime();
        if(job.expiresAt==0)job.expiresAt=now+300000;
        if(job.expiresAt<=now){job.segments.close();return;}
        pending=job;job.memoryId=id;
        handler.postDelayed(()->{if(pending==job){discardPending();if(viewingMemory&&page.equals("memories")&&openMemory==id)showMemory(id);}},job.expiresAt-now);
    }
    private volatile String refineProgress="";private TextView refineStatus;
    private List<Store.Line> refinedLines(PendingRefinement job,List<ConversationIdentity.Utterance> statements){
        List<Store.Line> rows=identifyLines(statements,job.people,job.match);
        for(Store.Line line:rows){
            SpeechSegments.Segment segment=job.segments.items.get(line.segment);line.reviewText=segment.reviewText;line.checked=checked(segment,job.segments);
            if(!segment.fastText.isEmpty()&&!segment.fastText.equals(line.text))line.originalText=segment.fastText;
        }
        return rows;
    }
    void refinePending(){
        if(pending==null||refining||busy)return;
        PendingRefinement job=pending;pending=null;job.started=true;refining=true;cancelRefine=false;
        if(!RecordingService.active())RecordingService.start(this,this::updateAwake,()->cancelRefine=true,true);
        updateAwake();refinementSource=job.memoryId;
        // Once checking starts, keep the protected audio long enough to finish it.
        job.expiresAt=Math.max(job.expiresAt,SystemClock.elapsedRealtime()+TranscriptPolicy.refinementBudgetMs(job.segments.retainedBytes()/32));
        refineProgress="";
        if(job.memoryId>0)showMemory(job.memoryId);else{render();toast("Refining locally. You can open Memories when finished.");}
        executor.execute(()->{
            List<Store.Line> result=Collections.emptyList();
            int refined=0,fast=0,failedClips=0,deferred=0,timeouts=0,unsaved=0;final int clips=job.segments.items.size();
            boolean alternatives=false,canKeep=false;
            SpeechTeam team=null;
            try{
                long deadline=job.expiresAt;
                boolean available=true;
                if(job.worker!=null){
                    job.worker.seal();
                    long wait=Math.min(120000,deadline-SystemClock.elapsedRealtime());
                    available=wait>0&&job.worker.await(wait);
                }
                List<ConversationIdentity.Utterance> statements=new ArrayList<>();
                for(int i=0;i<job.segments.items.size();i++){
                    SpeechSegments.Segment seg=job.segments.items.get(i);
                    if(destroyed||cancelRefine)break;
                    // An already-attempted live clip is never run a second time
                    // automatically. Only clips the worker did not reach are deferred.
                    boolean retained=seg.pcm!=null&&seg.pcm.isFile();
                    boolean attempted=seg.liveDone||(!seg.liveStarted&&(seg.liveText!=null||seg.reviewText!=null||seg.liveError!=null));
                    boolean inFlight=seg.liveStarted&&!seg.liveDone;
                    if(inFlight){deferred++;}
                    else if(!attempted&&retained){
                        long remaining=deadline-SystemClock.elapsedRealtime();
                        if(!available||remaining<1000)deferred++;
                        else{
                            try{
                                if(team==null)team=new SpeechTeam(this,job.language,likelyNames());
                                remaining=deadline-SystemClock.elapsedRealtime();
                                if(remaining<1000){deferred++;available=false;}
                                else{
                                    attempted=true;
                                    SpeechSegments.applyCandidate(seg,team.decode(seg.pcm,seg.position));
                                }
                            }catch(Exception | LinkageError e){
                                if(attempted){seg.liveError=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();if(seg.liveError.contains("timed out")&&++timeouts>=3)available=false;}
                                else {available=false;deferred++;}
                                android.util.Log.w("ShivAi","Passage check skipped");
                            }finally{if(attempted)seg.liveDone=true;}
                        }
                    }
                    if(seg.liveError!=null)failedClips++;
                    String speech=SpeechSegments.currentText(seg);boolean usedCheck=seg.liveText!=null;
                    if(seg.reviewText!=null)alternatives=true;
                    if(!speech.trim().isEmpty()){statements.add(new ConversationIdentity.Utterance(seg.seconds,speech,seg.voice,seg.frames,i,seg.reviewText,SpeechSegments.weakIntro(seg),seg.mixedVoice,seg.provisionalVoice));if(usedCheck)refined++;else fast++;}
                    if(attempted&&seg.pcm!=null)seg.pcm.delete();
                    final String progress=(i+1)+" of "+clips+" passages checked";
                    runOnUiThread(()->{refineProgress=progress;if(refineStatus!=null)refineStatus.setText(progress);});
                    // Save as we go, so closing the app never loses finished work.
                    if(job.memoryId>0&&++unsaved>=20&&(refined>0||alternatives)){
                        unsaved=0;
                        if(!store.applyRefinement(job.memoryId,"mixed",refinedLines(job,statements)))cancelRefine=true;
                    }
                }
                if(!destroyed&&!cancelRefine&&(refined>0||alternatives)){
                    result=refinedLines(job,statements);
                }
                canKeep=deferred>0&&!destroyed&&!cancelRefine&&SystemClock.elapsedRealtime()<job.expiresAt;
            }catch(Exception | LinkageError e){android.util.Log.w("ShivAi","Optional refinement failed");}
            finally{if(team!=null)team.close();if(!canKeep)job.segments.close();}
            final int unchecked=failedClips,remainingClips=deferred;final boolean retry=canKeep;
            final List<Store.Line> improved=result;final String engine=refined==0?"vosk":fast>0?"mixed":"team";
            runOnUiThread(()->{
                refining=false;updateAwake();
                if(destroyed||cancelRefine){job.segments.close();if(!destroyed){toast("Checking stopped. Parts already checked are kept.");render();}return;}
                long id=job.memoryId;final boolean newMemory=id==0;
                try{
                    if(!improved.isEmpty()){
                        if(id==0)id=store.save(job.language,engine,improved);
                        else if(!store.applyRefinement(id,engine,improved)){job.segments.close();toast("Conversation was deleted.");return;}
                    }
                    if(retry){job.expiresAt=Math.min(job.expiresAt,SystemClock.elapsedRealtime()+1800000);offerRefinement(job,id);}else job.segments.close();
                    String feedback=improved.isEmpty()?"Draft retained.":"Review updated; original words and manual edits preserved.";
                    if(unchecked>0)feedback+=" "+unchecked+" clip(s) could not be checked.";
                    if(remainingClips>0)feedback+=pending==job?" More speech remains; choose Continue refinement before audio expires.":" "+remainingClips+" remaining clip(s) expired or could not be checked.";
                    toast(feedback);
                    if(id>0&&((viewingMemory&&page.equals("memories")&&openMemory==job.memoryId)||newMemory)){transcriptMode=false;showMemory(id);}else if(page.equals("record"))render();
                }catch(Exception e){job.segments.close();toast("Could not save refinement; original draft retained.");}
            });
        });
    }
    void stop(){if(!busy)return;running=false;pulse(false);recordingSince=0;sky.scatter(false);status.setText("Finishing…");recordButton.setEnabled(false);}
    void finishCapture(String selected,String engine,List<Store.Line> lines,boolean completed,String problem,PendingRefinement next,long checkpoint){
        busy=false;running=false;
        if(problem!=null&&completed&&lines.isEmpty()&&problem.startsWith("A call"))problem="A call or another app was using the microphone, so no speech was heard. Nothing was saved.";
        // Decide after this method: refinement may start immediately and still needs the service.
        handler.post(this::updateAwake);
        if(destroyed){
            // The window is gone, but words spoken since the last checkpoint are still worth keeping.
            if(next!=null)next.segments.close();
            try{
                long id=checkpoint;
                if(!lines.isEmpty()){if(id>0)store.applyRefinement(id,engine,lines);else id=store.save(selected,engine,lines);}
                if(id>0)store.markMemory(id,"interrupted");
            }catch(RuntimeException e){android.util.Log.w("ShivAi","Could not save the end of an interrupted recording");}
            return;
        }
        if(!lines.isEmpty()){
            try{long id=checkpoint>0?checkpoint:store.save(selected,engine,lines);if(checkpoint>0)store.applyRefinement(id,engine,lines);store.markMemory(id,completed?"complete":"interrupted");offerRefinement(next,id);page="memories";transcriptMode=false;
                if(next!=null&&completed&&TranscriptPolicy.ACCURATE.equals(next.segments.mode))refinePending();
                else showMemory(id);}
            catch(Exception e){
                final String reason=problem;page="record";render();
                // Keep the words until they are saved or the user decides otherwise.
                new AlertDialog.Builder(this).setTitle("Conversation not saved yet").setMessage("The phone could not save it, usually because storage is full. Free some space, then try again. Keep ShivAi open until then.").setCancelable(false)
                    .setPositiveButton("Try again",(d,w)->finishCapture(selected,engine,lines,completed,reason,next,checkpoint))
                    .setNegativeButton("Discard",(d,w)->{if(next!=null)next.segments.close();}).show();
                return;
            }
        }else{
            if(checkpoint>0)store.markMemory(checkpoint,"interrupted");page="record";render();
            if(next!=null&&completed&&TranscriptPolicy.ACCURATE.equals(next.segments.mode)){offerRefinement(next,0);refinePending();}else if(next!=null){offerRefinement(next,0);new AlertDialog.Builder(this).setTitle("No draft text recognized").setMessage("Try optional local speech refinement? This can take time.").setPositiveButton("Refine audio",(d,w)->refinePending()).setNegativeButton("Discard",(d,w)->discardPending()).setOnCancelListener(d->discardPending()).show();}
            else if(problem==null)toast("No speech detected; nothing was saved.");
        }
        if(problem!=null)new AlertDialog.Builder(this).setTitle(completed?(lines.isEmpty()?"Nothing was recorded":"Recording saved with a gap"):"Recording could not finish").setMessage(completed?problem:problem+"\nTry a quiet room, close other recording apps, and make sure free storage is available.").setPositiveButton("OK",null).show();
    }
    void renderLine(LinearLayout parent,Store.Line line,boolean editable){
        space(parent,10);LinearLayout r=column();r.setPadding(dp(12),dp(12),dp(12),dp(12));r.setBackground(shape(BG,BORDER,14));
        // Speaker initial in a small circle, then the name and time.
        LinearLayout head=row();String who=line.displayName();
        TextView badge=text(who.isEmpty()?"?":who.substring(0,1).toUpperCase(Locale.ROOT),13,0xffffffff,true);badge.setGravity(Gravity.CENTER);
        badge.setBackground(shape("Unknown speaker".equals(who)?0xff2a3044:0xff285cd8,0,14));head.addView(badge,new LinearLayout.LayoutParams(dp(28),dp(28)));
        TextView name=text(who,15,BLUE,true);name.setPadding(dp(10),0,0,0);head.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        head.addView(text(String.format(Locale.US,"%02d:%02d",line.seconds/60,line.seconds%60),12,0xff7d869c,false));
        r.addView(head);
        space(r,5);r.addView(text(shown(line.text),16,WHITE,false));
        if(!line.identityNote().isEmpty()){space(r,5);r.addView(text(line.identityNote(),14,MUTED,false));}
        if(line.checked==0&&!line.edited){space(r,5);r.addView(text("Live draft only · not checked",13,MUTED,false));}
        if(line.originalText!=null){space(r,5);r.addView(text("Original draft: "+line.originalText,13,MUTED,false));}
        if(line.reviewText!=null){space(r,5);r.addView(text("Alternative wording — verify names, dates or amounts: "+line.reviewText,14,BLUE,false));}
        if(editable){TextView link=text("Edit words or speaker",14,BLUE,true);link.setGravity(Gravity.CENTER_VERTICAL);link.setMinHeight(dp(48));link.setOnClickListener(v->editLine(line));r.addView(link);}parent.addView(r);
    }
    void renderNote(LinearLayout parent,Store.Line line,NoteEngine.Note note,boolean editable){
        space(parent,10);LinearLayout r=column();r.setPadding(dp(12),dp(12),dp(12),dp(12));r.setBackground(shape(BG,BORDER,12));
        r.addView(text(note.category+(note.timing?"  ·  Timing mentioned":""),14,BLUE,true));
        space(r,6);r.addView(text(shown(note.text),17,WHITE,true));
        space(r,7);r.addView(text(line.displayName()+"  ·  "+String.format(Locale.US,"%02d:%02d",note.seconds/60,note.seconds%60),14,WHITE,false));
        if(!line.identityNote().isEmpty()){space(r,4);r.addView(text(line.identityNote(),14,MUTED,false));}
        if(line.reviewText!=null){space(r,4);r.addView(text("Alternative wording — check transcript: "+line.reviewText,14,BLUE,false));}
        if(editable)addButton(r,button("Edit passage",false,()->editLine(line)));
        parent.addView(r);
    }
    void editLine(Store.Line l){
        LinearLayout box=column();box.setPadding(dp(20),0,dp(20),0);
        EditText n=new EditText(this);n.setSingleLine();n.setHint("Speaker");
        n.setText(l.hasCandidate()?l.candidate:"Unknown speaker".equals(l.name)?"":l.displayName());box.addView(n);
        EditText words=new EditText(this);words.setText(l.text);words.setMaxLines(7);box.addView(words);
        CheckBox confirm=new CheckBox(this);
        confirm.setText("I confirm this speaker");confirm.setChecked(!l.hasCandidate()&&!"Unknown speaker".equals(l.name));
        box.addView(confirm);
        if(l.reviewText!=null){addButton(box,button("Use alternative wording",false,()->{
            words.setText(l.reviewText);
            NameDetector.Intro intro=NameDetector.find(l.reviewText);
            n.setText(intro==null?"":intro.name);
            confirm.setChecked(false);
        }));}
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Review passage").setView(scrollDialog(box)).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();
        d.setOnShowListener(x->d.getButton(-1).setOnClickListener(v->{
            String who=n.getText().toString().trim(),said=words.getText().toString().trim();
            if(said.isEmpty()){words.setError("Enter the spoken words");return;}
            if(confirm.isChecked()&&(who.isEmpty()||who.length()>80||"Unknown speaker".equals(who))){n.setError("Enter a name");return;}
            if(!confirm.isChecked()&&!who.equals(l.hasCandidate()?l.candidate:l.displayName())&&!who.isEmpty()&&(!said.equals(l.reviewText)||!TranscriptPolicy.introDisagreement(l.text,said))){n.setError("Confirm the name or clear it");return;}
            store.correct(l,said,confirm.isChecked()?who:null,who.isEmpty());d.dismiss();showMemory(openMemory);
        }));d.show();
    }
    long openMemory;
    void memoriesPage(){
        header("Memories","Search and review saved conversations.");
        LinearLayout bar=row();EditText query=input("Search",android.text.InputType.TYPE_CLASS_TEXT);query.setId(R.id.memory_search);
        query.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        query.setOnEditorActionListener((v,a,e)->{showMemoryList(query.getText().toString());return true;});
        bar.addView(query,new LinearLayout.LayoutParams(0,-2,1));
        Button go=button("Search",true,()->showMemoryList(query.getText().toString()));go.setPadding(dp(18),0,dp(18),0);
        LinearLayout.LayoutParams glp=new LinearLayout.LayoutParams(-2,dp(50));glp.leftMargin=dp(8);bar.addView(go,glp);body.addView(bar);
        renderMemoryRows(body,store.memories(""));
    }
    void showMemoryList(String q){render();body.removeAllViews();TextView back=text("‹  Memories",15,BLUE,true);back.setPadding(0,dp(2),dp(16),dp(10));back.setContentDescription("Back to memories");back.setOnClickListener(v->render());Motion.press(back);LinearLayout backRow=row();backRow.addView(back);body.addView(backRow);title(q.isEmpty()?"All conversations":"“"+q+"”");if(!q.trim().isEmpty())metRows(body,store.encounters(q),true);renderMemoryRows(body,store.memories(q));}
    /** Each meeting: who, their role, the event and table, when, and the recording of that time. */
    void metRows(LinearLayout parent,List<Store.Encounter> met,boolean ownPanel){
        if(met.isEmpty())return;
        LinearLayout box=ownPanel?panel():parent;
        if(ownPanel)box.addView(text("Met at events",17,WHITE,true));
        java.text.DateFormat f=java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM,java.text.DateFormat.SHORT);
        boolean first=true;
        for(Store.Encounter e:met){
            if(!first||ownPanel&&box.getChildCount()>0)divider(box);first=false;
            long memory=store.memoryDuring(e.start,e.end);
            LinearLayout r=row();r.setPadding(0,dp(12),0,dp(12));r.setMinimumHeight(dp(56));
            r.addView(avatar(e.name,38),new LinearLayout.LayoutParams(dp(38),dp(38)));
            LinearLayout w=column();w.setPadding(dp(12),0,dp(6),0);r.addView(w,new LinearLayout.LayoutParams(0,-2,1));
            w.addView(text(e.name,16,WHITE,true));
            if(!e.about().isEmpty())w.addView(text(e.about(),13,BLUE,true));
            w.addView(text(e.where()+" · "+f.format(new Date(e.start)),12,MUTED,false));
            if(memory>0){r.addView(text("Recording ›",13,BLUE,true));r.setClickable(true);r.setFocusable(true);
                r.setContentDescription("Open the recording with "+e.name);r.setOnClickListener(v->showMemory(memory));Motion.press(r);}
            box.addView(r,new LinearLayout.LayoutParams(-1,-2));
        }
    }
    void renderMemoryRows(LinearLayout parent,List<Store.Memory> memories){
        if(memories.isEmpty()){if(parent==body)emptyState("memories","No conversations yet","Record a conversation and it appears here, searchable by name or words.");else{LinearLayout c=panel();c.addView(text("No conversations found",16,MUTED,false));}}
        int shown=0;
        for(Store.Memory m:memories){
            // The whole card opens the conversation.
            LinearLayout c=panel();LinearLayout r=row();c.addView(r);
            LinearLayout words=column();r.addView(words,new LinearLayout.LayoutParams(0,-2,1));
            String[] pv=shown++<60?store.preview(m.id):new String[]{"",""};
            words.addView(text(dateFormat.format(new Date(m.date))+" · "+m.count+(m.count==1?" line":" lines"),12,MUTED,false));
            words.addView(text(pv[0].isEmpty()?"Conversation":pv[0],17,WHITE,true));
            if(!pv[1].isEmpty()){TextView q=text("“"+pv[1]+"”",14,0xffc3cad9,false);q.setMaxLines(2);q.setEllipsize(android.text.TextUtils.TruncateAt.END);q.setPadding(0,dp(4),0,0);words.addView(q);}
            if("interrupted".equals(m.state))words.addView(text("Recovered after an interruption",12,0xffffc27a,false));
            r.addView(text("›",24,0xff7d869c,false));
            c.setClickable(true);c.setFocusable(true);c.setContentDescription("Open conversation from "+dateFormat.format(new Date(m.date)));
            c.setOnClickListener(v->{transcriptMode=false;showMemory(m.id);});Motion.press(c);
        }
    }
    void appendPassages(LinearLayout c,List<Store.Line> lines,int start){
        int end=Math.min(start+30,lines.size());
        for(int i=start;i<end;i++)renderLine(c,lines.get(i),true);
        if(end<lines.size()){
            Button more=button("Show more",false,()->{});more.setOnClickListener(v->{c.removeView(v);appendPassages(c,lines,end);});addButton(c,more);
        }
    }
    void appendNotes(LinearLayout c,List<NoteEngine.Note> notes,Map<Long,Store.Line> sources,int start){
        int end=Math.min(start+30,notes.size());for(int i=start;i<end;i++){NoteEngine.Note n=notes.get(i);renderNote(c,sources.get(n.lineId),n,true);}
        if(end<notes.size()){Button more=button("Show more notes",false,()->{});more.setOnClickListener(v->{c.removeView(v);appendNotes(c,notes,sources,end);});addButton(c,more);}
    }
    private void reviewSpeakerGroup(long memoryId,String key,List<SpeakerReview.Passage> batch){
        LinearLayout box=column();box.setPadding(dp(20),dp(8),dp(20),dp(8));
        box.addView(text("Read every passage below. Confirm the speaker only if you know the same person said all of them.",15,MUTED,false));
        EditText name=new EditText(this);name.setSingleLine();name.setHint("Confirmed speaker name");
        if(batch.get(0).candidate!=null)name.setText(batch.get(0).candidate);box.addView(name);
        for(int i=0;i<batch.size();i++){space(box,10);box.addView(text((i+1)+". "+shown(batch.get(i).text),15,WHITE,false));}
        CheckBox confirm=new CheckBox(this);confirm.setText("I reviewed every passage and confirm the speaker.");box.addView(confirm);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Confirm speaker group").setView(scrollDialog(box))
            .setNegativeButton("Cancel",null).setPositiveButton("Confirm reviewed passages",null).create();
        dialog.setOnShowListener(x->{
            Button save=dialog.getButton(-1);save.setEnabled(false);
            confirm.setOnCheckedChangeListener((v,checked)->save.setEnabled(checked));
            save.setOnClickListener(v->{
                String who=name.getText().toString().trim();
                if(!SpeakerReview.validName(who)){name.setError("Enter a valid speaker name");return;}
                boolean saved=store.confirmReviewedGroup(memoryId,key,batch,who);
                dialog.dismiss();showMemory(memoryId);
                toast(saved?"Speaker confirmed for reviewed passages.":"These passages changed. Review the updated text before confirming.");
            });
        });dialog.show();
    }
    private static boolean disputed(Store.Line l){
        return l.reviewText!=null||Arrays.asList("mixed_voice","transcript_conflict","intro_conflict","low_confidence_intro","ambiguous_voice","owner_conflict").contains(l.kind);
    }
    private void shareMemory(long id){
        new AlertDialog.Builder(this).setTitle("Share this conversation?")
            .setMessage("The text leaves ShivAi and goes to the app you choose. Share it only if the people in the conversation would agree. Audio and voice profiles are not included.")
            .setNegativeButton("Cancel",null).setPositiveButton("Choose app",(d,w)->{
                Map<String,List<String>> groups=new LinkedHashMap<>();
                for(String label:new String[]{"Action items","Decisions","Key facts","Needs review"})groups.put(label,new ArrayList<>());
                List<ShareText.Row> rows=new ArrayList<>();List<NoteEngine.Note> found=new ArrayList<>();Map<Long,Store.Line> origin=new HashMap<>();
                for(Store.Line l:store.lines(id)){
                    origin.put(l.id,l);
                    rows.add(new ShareText.Row(l.seconds,l.displayName(),!"Unknown speaker".equals(l.name),shown(l.text),l.reviewText==null?null:shown(l.reviewText)));
                    if(notes!=null)found.addAll(notes.notesForLine(l.id,l.seconds,l.text));
                }
                for(NoteEngine.Note n:NoteEngine.select(found))groups.get(NoteEngine.group(n,disputed(origin.get(n.lineId)))).add(shown(n.text));
                String date=dateFormat.format(new Date());
                for(Store.Memory m:store.memories(""))if(m.id==id)date=dateFormat.format(new Date(m.date));
                Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT,"ShivAi conversation").putExtra(Intent.EXTRA_TEXT,ShareText.build(date,groups,rows));
                try{startActivity(Intent.createChooser(send,"Share conversation"));}
                catch(RuntimeException e){toast("This conversation could not be shared. It may be too long, or no app can receive text.");}
            }).show();
    }
    void showMemory(long id){
        openMemory=id;page="memories";render();viewingMemory=true;body.removeAllViews();
        header(transcriptMode?"Full transcript":"Conversation notes",(transcriptMode?"Recognized words with speaker labels. ":"Selected key points, possible actions and decisions. ")+Store.engineLabel(store.memoryEngine(id))+" transcription.");
        TextView back=text("‹  Memories",15,BLUE,true);back.setPadding(0,dp(2),dp(16),dp(10));back.setContentDescription("Back to memories");back.setOnClickListener(v->render());Motion.press(back);
        LinearLayout backRow=row();backRow.addView(back);body.addView(backRow);
        String[] pv=store.preview(id);long when=store.memoryDate(id);
        body.addView(text(pv[0].isEmpty()?"Conversation":pv[0],24,WHITE,true));
        TextView meta=text((when>0?dateFormat.format(new Date(when))+" · ":"")+Store.engineLabel(store.memoryEngine(id)),13,MUTED,false);meta.setPadding(0,dp(4),0,0);body.addView(meta);
        if(pending!=null&&pending.memoryId==id){
            LinearLayout refine=panel();refine.addView(text("Draft ready",17,BLUE,true));refine.addView(text("Your notes are saved. Offline refinement checks "+(TranscriptPolicy.BALANCED.equals(pending.segments.mode)?"up to three priority speech segments":"remaining retained speech")+". Original words and manual edits are preserved. Until you start, audio is kept for five minutes; once started, until checking finishes.",14,MUTED,false));
            addButton(refine,button(pending.started?"Continue refinement":"Refine transcript",true,this::refinePending));
            addButton(refine,button("Keep draft · discard audio",false,()->{discardPending();showMemory(id);}));
        }else if(refining&&refinementSource==id){
            LinearLayout refine=panel();refine.addView(text(cancelRefine?"Cancelling refinement…":"Refining locally…",17,BLUE,true));refineStatus=text(refineProgress,15,WHITE,false);refine.addView(refineStatus);refine.addView(text("You can lock the phone or use other apps. Long recordings can take a while; plug in if the battery is low. Your original notes remain available.",14,MUTED,false));
            if(!cancelRefine)addButton(refine,button("Cancel refinement",false,()->{cancelRefine=true;showMemory(id);}));
        }else if(refinedSource==id&&refinedCopy>0)addButton(body,button("Open refined copy",true,()->showMemory(refinedCopy)));
        space(body,16);body.addView(segments(new String[]{"Key points","Full transcript"},transcriptMode?1:0,i->{transcriptMode=i==1;showMemory(id);}));
        List<Store.Line> lines=store.lines(id);LinearLayout c=panel();
        if(transcriptMode){
            Map<String,List<SpeakerReview.Passage>> groups=new LinkedHashMap<>();
            for(Store.Line l:lines){
                SpeakerReview.Passage row=Store.reviewPassage(l);if(!row.eligible())continue;
                List<SpeakerReview.Passage> group=groups.get(row.key);
                if(group==null){group=new ArrayList<>();groups.put(row.key,group);}group.add(row);
            }
            for(Map.Entry<String,List<SpeakerReview.Passage>> entry:groups.entrySet()){
                List<SpeakerReview.Passage> group=entry.getValue();
                if(group.size()<2)continue;
                for(int i=0;i<group.size();i+=SpeakerReview.MAX_BATCH){
                    List<SpeakerReview.Passage> batch=new ArrayList<>(group.subList(i,Math.min(i+SpeakerReview.MAX_BATCH,group.size())));
                    String suggested=batch.get(0).candidate;
                    String title=suggested==null?"Review possible speaker "+entry.getKey().substring(8):"Review "+suggested;
                    addButton(c,button(title+" · "+batch.size()+" passages",false,()->reviewSpeakerGroup(id,entry.getKey(),batch)));
                }
            }
            appendPassages(c,lines,0);
        }
        else if(notes==null)c.addView(text("The note model could not load. Open the full transcript to review.",15,MUTED,false));
        else{
            List<NoteEngine.Note> extracted=new ArrayList<>();Map<Long,Store.Line> sources=new HashMap<>();
            for(Store.Line l:lines){sources.put(l.id,l);for(NoteEngine.Note n:notes.notesForLine(l.id,l.seconds,l.text))extracted.add(n);}
            List<NoteEngine.Note> selected=NoteEngine.select(extracted);
            if(selected.isEmpty()){c.addView(text("No clear key points found. Review the full transcript to make sure nothing important was missed.",15,MUTED,false));}
            else {
                c.addView(text("Conversation insights",19,WHITE,true));space(c,5);
                c.addView(text("Selected evidence, not a generated account. Verify uncertain details against the full transcript.",14,MUTED,false));
                Map<String,List<NoteEngine.Note>> groups=new LinkedHashMap<>();
                for(String label:new String[]{"Action items","Decisions","Key facts","Needs review"})groups.put(label,new ArrayList<>());
                for(NoteEngine.Note note:selected){
                    Store.Line origin=sources.get(note.lineId);
                    groups.get(NoteEngine.group(note,disputed(origin))).add(note);
                }
                for(Map.Entry<String,List<NoteEngine.Note>> g:groups.entrySet())if(!g.getValue().isEmpty()){
                    space(c,15);c.addView(text(g.getKey()+" · "+g.getValue().size(),17,BLUE,true));
                    LinearLayout evidence=column();c.addView(evidence);appendNotes(evidence,g.getValue(),sources,0);
                }
            }
        }
        if(onlineTools&&!transcriptMode){
            LinearLayout reviews=panel();reviews.addView(text("Optional AI review",19,WHITE,true));space(reviews,6);
            reviews.addView(text("Review a manually anonymized, non-confidential excerpt with Gemini, GPT or Claude. No transcript, name or voice profile is automatically sent.",14,MUTED,false));
            addButton(reviews,button("Review permitted text",false,()->{cloudMemory=id;go("cloud");}));
            for(Store.Review r:store.reviews(id)){
                space(reviews,12);reviews.addView(text(r.provider.toUpperCase(Locale.ROOT)+" · "+r.model,14,BLUE,true));
                reviews.addView(text(r.output,15,WHITE,false));space(reviews,5);reviews.addView(text("Reviewed excerpt: "+r.excerpt,13,MUTED,false));
                addButton(reviews,button("Delete this review",false,()->{store.deleteReview(r.id);showMemory(id);}));
            }
        }
        if(!lines.isEmpty()&&!(refining&&refinementSource==id)&&Server.configured())whoIsWho(id,lines);
        if(!lines.isEmpty()&&!(refining&&refinementSource==id)){
            LinearLayout phones=panel();phones.addView(text("Recorded on several phones?",17,WHITE,true));space(phones,5);
            phones.addView(text("Combine them into one conversation. Each phone recognises its own owner best.",14,MUTED,false));
            space(phones,6);
            settingRow(phones,"Combine with another phone","",()->chooseMeeting(id));
            settingRow(phones,"Send to another phone","",()->shareMeeting(id));
            if(Server.configured())settingRow(phones,"Combine using a code","",()->meetingCodeDialog(id));
        }
        if(!lines.isEmpty())addButton(body,button("Share as text",false,()->shareMemory(id)));
        addButton(body,button("Delete conversation",false,()->new AlertDialog.Builder(this).setTitle("Delete this conversation?").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{if(pending!=null&&pending.memoryId==id)discardPending();if(refining&&refinementSource==id)cancelRefine=true;if(refinedCopy==id)refinedCopy=0;store.deleteMemory(id);render();}).show()));
    }
    void cloudPage(){
        final int view=++cloudView;final long memoryId=cloudMemory;
        header("AI review","Optional cloud intelligence for non-personal test or sanitized text only.");
        addButton(body,button(memoryId==0?"Back to settings":"Back to conversation",false,()->{if(memoryId==0)go("settings");else showMemory(memoryId);}));
        LinearLayout c=panel();c.addView(text("Connect review backend",18,WHITE,true));
        space(c,7);c.addView(text("Enter the HTTPS origin and access token of your deployed ShivAi backend. Never enter provider API keys here.",14,MUTED,false));
        EditText url=new EditText(this);url.setTextColor(WHITE);url.setHintTextColor(MUTED);url.setHint("https://your-backend.example");url.setSingleLine();url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);url.setText(getPreferences(MODE_PRIVATE).getString("cloudOrigin",""));c.addView(url);
        EditText token=new EditText(this);token.setTextColor(WHITE);token.setHintTextColor(MUTED);token.setHint("Backend access token");token.setSingleLine();token.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);token.setText(cloudToken);c.addView(token);
        space(c,7);c.addView(text("The access token is kept in memory for this app session only.",12,MUTED,false));
        LinearLayout work=panel();work.addView(text("Choose an AI task",18,WHITE,true));
        RadioGroup options=new RadioGroup(this);options.setOrientation(RadioGroup.VERTICAL);
        String[] labels={"Gemini — draft text correction","GPT — key facts, decisions and tasks","Claude — concise summary and action items"};
        String[] providers={"gemini","gpt","claude"};
        for(int i=0;i<labels.length;i++){RadioButton r=new RadioButton(this);r.setId(8100+i);r.setText(labels[i]);r.setTextColor(WHITE);options.addView(r);}options.check(8100);work.addView(options);
        space(work,8);EditText excerpt=new EditText(this);excerpt.setGravity(Gravity.TOP);excerpt.setTextColor(WHITE);excerpt.setHintTextColor(MUTED);excerpt.setHint("Type a non-personal, non-confidential excerpt or a synthetic test");excerpt.setMinLines(5);excerpt.setMaxLines(8);excerpt.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(CloudReview.MAX_TEXT)});work.addView(excerpt);
        addButton(work,button("Use synthetic test text",false,()->excerpt.setText("Speaker A: We should complete the sample prototype by Monday. Speaker B: The proposed sample budget is five thousand rupees. Speaker A: The demo will be reviewed next week.")));
        CheckBox confirm=new CheckBox(this);confirm.setTextColor(WHITE);confirm.setText("I checked the text. It contains no personal, identifying, sensitive or confidential information, and I agree to send it to the chosen provider.");work.addView(confirm);
        TextView progress=text(cloudBusy?"Another review is running.":"Cloud review does not modify your offline transcript.",14,MUTED,false);work.addView(progress);
        Button run=button("Run selected AI",true,()->{});run.setEnabled(!cloudBusy);
        addButton(work,run);
        LinearLayout result=panel();result.addView(text("Review output",17,WHITE,true));TextView report=text("No cloud review yet.",15,MUTED,false);result.addView(report);
        LinearLayout saveArea=column();result.addView(saveArea);
        run.setOnClickListener(v->{
            if(cloudBusy){toast("Another AI review is running.");return;}
            String origin=url.getText().toString().trim(),secret=token.getText().toString().trim(),input=excerpt.getText().toString().trim();
            if(!confirm.isChecked()){toast("Confirm the text is safe to send.");return;}
            if(!CloudReview.validText(input)){toast("Enter up to 3,200 characters of permitted text; remove obvious identifiers.");return;}
            try{CloudReview.endpoint(origin);}catch(Exception e){toast(e.getMessage());return;}
            if(secret.length()<32||secret.length()>512||secret.matches("(?s).*\\s.*")){toast("Enter the backend access token.");return;}
            int selected=options.getCheckedRadioButtonId()-8100;if(selected<0||selected>=providers.length)return;
            String provider=providers[selected];cloudToken=secret;getPreferences(MODE_PRIVATE).edit().putString("cloudOrigin",origin).apply();
            cloudBusy=true;run.setEnabled(false);saveArea.removeAllViews();progress.setText("Waiting for "+labels[selected]+"…");report.setText("Processing permitted text only.");
            cloudExecutor.execute(()->{
                CloudReview.Result output=null;String problem=null;
                try{output=CloudReview.review(origin,secret,provider,input);}catch(Exception e){problem=e.getMessage();}
                final CloudReview.Result review=output;final String error=problem;
                runOnUiThread(()->{
                    cloudBusy=false;if(destroyed||!page.equals("cloud"))return;if(view!=cloudView){render();return;}
                    run.setEnabled(true);
                    if(review==null){progress.setText("Cloud review unavailable");report.setText(error==null?"Offline notes remain available.":error);return;}
                    progress.setText(review.provider.toUpperCase(Locale.ROOT)+" · "+review.model+(review.remaining>=0?" · "+review.remaining+" app calls left today":""));
                    report.setTextColor(WHITE);report.setText(review.output);
                    if(memoryId>0)addButton(saveArea,button("Save separate review",false,()->{try{store.saveReview(memoryId,review,input);toast("Review saved separately; original transcript unchanged.");showMemory(memoryId);}catch(Exception e){toast("Could not save review.");}}));
                });
            });
        });
    }
    /** Separate consent gate: this is a test lab, not the normal recorder. */
    void comparisonPage(boolean groq){
        String provider=groq?"Groq":"Grok";String expected=groq?"groq":"grok";
        header(provider+" speech test",groq?"Compare near-live Whisper transcription with local Vosk.":"Compare live online speech against the same offline microphone input.");
        addButton(body,button("Back to settings",false,()->go("settings")));
        LinearLayout setup=panel();setup.addView(text("60-second comparison",19,WHITE,true));
        setup.addView(text("Speak a fictional, non-confidential script. Test audio is sent to "+provider+" through your HTTPS backend. Never use private conversations or registered voice samples. Nothing is added to Memories. "+(groq?"Groq transcribes 10-second chunks during recording, without speaker labels.":"Grok speaker numbers are not verified identities."),14,MUTED,false));
        EditText url=new EditText(this);url.setSingleLine();url.setHint("HTTPS backend origin");url.setText(getPreferences(MODE_PRIVATE).getString("cloudOrigin",""));url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);setup.addView(url);
        EditText token=new EditText(this);token.setSingleLine();token.setHint("Backend access token");token.setText(cloudToken);token.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);setup.addView(token);
        setup.addView(text("Offline Vosk language: "+(Models.HI.equals(lang)?"Hindi":"English")+". Set it in Settings.",14,MUTED,false));
        Spinner cloudLang=new Spinner(this);
        if(groq){setup.addView(text("Groq audio language",14,WHITE,true));ArrayAdapter<String> choices=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Auto detect (try for Hinglish)","English","Hindi"});cloudLang.setAdapter(choices);setup.addView(cloudLang);}
        CheckBox consent=new CheckBox(this);consent.setText("All participants agree to send this fictional test audio to "+provider+". I verified "+(groq?"the Free organization tier and no paid billing.":"no-charge credits and no paid recharge."));setup.addView(consent);
        TextView progress=text("Ready • no audio is sent until you start.",14,BLUE,true);setup.addView(progress);
        Button startTest=button("Start comparison",true,()->{});addButton(setup,startTest);
        Button stopTest=button("Stop & compare",false,()->{if(grokTest!=null)grokTest.stop();if(groqTest!=null)groqTest.stop();progress.setText("Finishing test…");});stopTest.setEnabled(false);addButton(setup,stopTest);
        LinearLayout local=panel();local.addView(text("Offline Vosk",17,WHITE,true));TextView localResult=text("Waiting for test",15,MUTED,false);local.addView(localResult);
        LinearLayout online=panel();online.addView(text(groq?"Groq Whisper transcript":"Grok streaming",17,WHITE,true));TextView cloudResult=text("Waiting for test",15,MUTED,false);online.addView(cloudResult);
        startTest.setOnClickListener(v->{
            if(comparisonRunning()||busy||refining||cloudBusy){toast("Finish the current task first.");return;}
            String origin=url.getText().toString().trim(),secret=token.getText().toString().trim();
            if(!consent.isChecked()){toast("Confirm participant permission and no-charge API access first.");return;}
            try{CloudReview.endpoint(origin);}catch(Exception e){toast(e.getMessage());return;}
            if(secret.length()<32||secret.length()>512||secret.matches("(?s).*\\s.*")){toast("Enter your backend access token.");return;}
            withMic(()->{
                if(destroyed||!page.equals(expected)||comparisonRunning())return;
                cloudToken=secret;getPreferences(MODE_PRIVATE).edit().putString("cloudOrigin",origin).apply();
                consent.setChecked(false);startTest.setEnabled(false);stopTest.setEnabled(true);url.setEnabled(false);token.setEnabled(false);cloudLang.setEnabled(false);
                localResult.setText("");cloudResult.setText("");progress.setText("Preparing comparison…");
                GrokLiveTest.Listener listener=new GrokLiveTest.Listener(){
                    public void update(String state,String offline,String cloud){runOnUiThread(()->{if(destroyed||!page.equals(expected)||!comparisonRunning())return;progress.setText(state);localResult.setText(offline);cloudResult.setText(cloud);});}
                    public void finished(String state,String offline,String cloud){runOnUiThread(()->{grokTest=null;groqTest=null;if(destroyed||!page.equals(expected))return;progress.setText(state);localResult.setText(offline);cloudResult.setText(cloud);startTest.setEnabled(true);stopTest.setEnabled(false);url.setEnabled(true);token.setEnabled(true);cloudLang.setEnabled(true);});}
                };
                if(groq){String cl=new String[]{"auto","en","hi"}[cloudLang.getSelectedItemPosition()];groqTest=new GroqChunkTest(this,origin,secret,lang,cl,listener);executor.execute(groqTest);}
                else{grokTest=new GrokLiveTest(this,origin,secret,lang,listener);executor.execute(grokTest);}
            });
        });
    }
    void settingsPage(){
        String mode=TranscriptPolicy.FAST.equals(effectiveSpeechMode())?"Fast":TranscriptPolicy.ACCURATE.equals(effectiveSpeechMode())?"Accurate":"Balanced";
        section("Transcription");
        LinearLayout t=panel();t.setPadding(dp(14),dp(6),dp(14),dp(6));
        t.addView(text("ShivAi recognises Hindi, English and Hinglish by itself.",13,MUTED,false),new LinearLayout.LayoutParams(-1,-2));
        settingRow(t,"Speech checking",mode,this::selectEngine).setId(R.id.settings_language);
        settingRow(t,"Hindi words",romanHindi?"mera naam":"मेरा नाम",()->{romanHindi=!romanHindi;getPreferences(MODE_PRIVATE).edit().putBoolean("romanHindi",romanHindi).apply();render();});
        if(!Models.available(this,Models.HI))settingRow(t,"Install Hindi speech pack","",this::requestHindiPack);
        if(!PlayPacks.ready(this,PlayPacks.ENGLISH))settingRow(t,"English accuracy pack","Get",()->getPack(PlayPacks.ENGLISH,lang,true));
        if(!PlayPacks.ready(this,PlayPacks.HINDI))settingRow(t,"Hindi accuracy pack","Get",()->getPack(PlayPacks.HINDI,lang,true));

        section("Privacy and safety");
        LinearLayout p=panel();p.setPadding(dp(14),dp(6),dp(14),dp(6));
        settingRow(p,"How your data is kept","",()->info("Private by design",!onlineTools?(Server.configured()?"Recording, audio and voice profiles never leave the phone. Words leave the phone only when you choose Who\'s who (sent to Google Gemini through Firebase) or Send by code (locked on this phone first, so no one without the code can read it; deleted once picked up, and a file nobody picks up stops working after 24 hours and is deleted by your phone the next time it is online). Event profiles and seating are stored in Firebase. ":"Everything stays on this phone. ")+"Transcripts stay in app storage. Voice profiles are shared only when you explicitly export an encrypted file. Imported profiles are unverified and cannot be remotely revoked. Names require your confirmation.":"Recording and voice profiles remain local. Internet is used only for explicit non-personal text review or the separate consented speech comparison test. Ordinary recordings and registered voice profiles never leave the phone. Names are tentative; temporary audio expires after five minutes unless refinement is active, and is discarded when refinement finishes, expires, is cancelled, or another recording starts."));
        settingRow(p,"App lock",lockEnabled()?"On":"Off",this::toggleLock);
        settingRow(p,"Create backup","",this::backupDialog);
        settingRow(p,"Restore backup","",this::chooseBackup);

        section("About");
        LinearLayout a=panel();a.setPadding(dp(14),dp(6),dp(14),dp(6));
        settingRow(a,"Speech models and licences","",()->info("Speech models","English: Parakeet TDT-CTC 110M by NVIDIA and Suno (CC BY 4.0). Hindi: IndicConformer by AI4Bharat (MIT). Hinglish: Shruti by Udgam Labs (Apache 2.0). Quick draft: Vosk (Apache 2.0). Voices: CAM++ by 3D-Speaker (Apache 2.0), trained on VoxCeleb (CC BY 4.0, University of Oxford). The first and second were converted for phones."));
        String version="";try{version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception ignored){}
        settingRow(a,"Version",version,null);
        String token=Server.testToken(this);
        if(token!=null){LinearLayout k=panel();k.addView(text("Test build: App Check token",16,WHITE,true));k.addView(text("Add it in Firebase console > App Check > ShivAi Android > Manage debug tokens, so this test copy can use Gemini.",13,MUTED,false));
            TextView tv=text(token,14,BLUE,true);tv.setTextIsSelectable(true);k.addView(tv);
            addButton(k,button("Copy token",false,()->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("token",token));toast("Copied");}));}
        TextView wipe=text("Delete all local data",15,0xffff8a8a,true);wipe.setGravity(Gravity.CENTER);wipe.setPadding(0,dp(26),0,dp(8));
        wipe.setOnClickListener(v->{Runnable r=()->new AlertDialog.Builder(this).setTitle("Delete everything on this phone?").setMessage("Deletes all conversations, voice profiles, notes and the people you met at events from this phone. This cannot be undone.\n\nYour account and anything you already sent to someone stay online; sign out or delete the account on the Events tab.").setNegativeButton("Cancel",null).setPositiveButton("Delete everything",(d,w)->{discardPending();cancelRefine=true;refinedCopy=0;store.wipeAll();getPreferences(MODE_PRIVATE).edit().remove("ownerProfile").apply();live.clear();seenBefore.clear();toast("Everything on this phone was deleted.");render();}).show();r.run();});body.addView(wipe);
    }
    private boolean skipLogin;
    /** Signing in comes first: with Google, or a verified email. */
    boolean needsLogin(){
        if(!Server.configured()||skipLogin)return false;
        com.google.firebase.auth.FirebaseUser u=EventsCloud.user();
        return u==null||!u.isEmailVerified();
    }
    /** After signing in, out or deleting the account: the app, or the welcome screen again. */
    void afterLogin(){if(events==null)events=new EventsScreen(this);events.savePendingName();executor.execute(Server::sweep);page="record";render();}
    private boolean emailOpen;
    /** The first screen: the logo, what ShivAi does, and Continue with Google. */
    void welcome(){
        if(events==null)events=new EventsScreen(this);
        FrameLayout stage=new FrameLayout(this);
        stage.setBackgroundColor(0xff000000);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);stage.addView(scroll);
        root=column();body=column();body.setPadding(dp(24),dp(28),dp(24),dp(28));body.setGravity(Gravity.CENTER_HORIZONTAL);
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        RecordButton orb=new RecordButton(this);orb.decorative();
        body.addView(orb,new LinearLayout.LayoutParams(-1,dp(260)));
        TextView pill=chip("ShivAi · Private AI memory");LinearLayout.LayoutParams plp=new LinearLayout.LayoutParams(-2,-2);plp.gravity=Gravity.CENTER_HORIZONTAL;plp.bottomMargin=dp(16);body.addView(pill,plp);
        TextView head=headline("Remember every\nconversation",36);head.setGravity(Gravity.CENTER);body.addView(head);
        TextView tag=text("Records and writes down Hindi, English and Hinglish, knows who said what, and remembers who you met.",14,MUTED,false);
        tag.setGravity(Gravity.CENTER);tag.setPadding(dp(10),dp(12),dp(10),dp(26));body.addView(tag);
        com.google.firebase.auth.FirebaseUser u=EventsCloud.user();
        if(u!=null&&!u.isEmailVerified()){events.verify(u);}
        else{
            space(body,14);
            if(GoogleSignIn.available()){
                Button g=button("Continue with Google",true,()->GoogleSignIn.start(this,x->afterLogin(),m->new AlertDialog.Builder(this).setMessage(m).setPositiveButton("OK",null).show()));
                g.setTextSize(17);LinearLayout.LayoutParams glp=new LinearLayout.LayoutParams(-1,dp(58));body.addView(g,glp);
                Button other=button(emailOpen?"Hide email sign-in":"Use email instead",false,()->{emailOpen=!emailOpen;welcome();});
                other.setTextSize(16);LinearLayout.LayoutParams olp=new LinearLayout.LayoutParams(-1,dp(56));olp.topMargin=dp(12);body.addView(other,olp);
                if(emailOpen)events.signIn();
            }else events.signIn();
            TextView note=text("Your recordings and voices stay on this phone. The account is for events and sharing.",12,0xff7d869c,false);
            note.setGravity(Gravity.CENTER);note.setPadding(dp(8),dp(18),dp(8),0);body.addView(note);
        }
        if(Build.VERSION.SDK_INT>=35)stage.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets edges=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(edges.left,edges.top,edges.right,edges.bottom);return insets;
        });
        Motion.enter(body);
        setContentView(stage);
    }
    /** A short explanation in a dialog, so the screens stay uncluttered. */
    void info(String title,String message){new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("OK",null).show();}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    @Override public void onBackPressed(){
        if(busy){stop();return;}
        if(viewingMemory){go("memories");return;}
        if(!page.equals("record")){go("record");return;}
        super.onBackPressed();
    }
    @Override protected void onResume(){
        super.onResume();checkLock();
        // Handler delays stop during deep sleep; enforce the real expiry on return.
        if(pending!=null&&!refining&&SystemClock.elapsedRealtime()>=pending.expiresAt){
            long id=pending.memoryId;discardPending();
            if(viewingMemory&&page.equals("memories")&&openMemory==id)showMemory(id);else if(page.equals("record")&&!busy)render();
        }
    }
    @Override protected void onPause(){super.onPause();if(busy&&(enrollName!=null||!RecordingService.active())){interruptedByPause=true;running=false;}if(grokTest!=null)grokTest.cancel();if(groqTest!=null)groqTest.cancel();}
    @Override protected void onDestroy(){destroyed=true;if(events!=null)events.stop();PlayPacks.stop(this,packListener);running=false;RecordingService.stop(this);holdProcessor(false);hideLock();if(grokTest!=null)grokTest.cancel();if(groqTest!=null)groqTest.cancel();cancelRefine=true;discardPending();handler.removeCallbacksAndMessages(null);executor.shutdown();cloudExecutor.shutdownNow();cloudToken="";if(pendingExport!=null){Arrays.fill(pendingExport,(byte)0);pendingExport=null;}super.onDestroy();}
}

