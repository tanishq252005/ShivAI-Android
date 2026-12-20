package com.shivai.memory;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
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
    private static final int BG=0xff050507, CARD=0xff101219, BORDER=0xff272d40, WHITE=0xffecebf3, MUTED=0xffb4bdd0, BLUE=0xff87afff;
    private Constellation sky;
    private Typeface editorial;
    private boolean onlineTools;
    private final ExecutorService executor=Executors.newSingleThreadExecutor();
    private final ExecutorService cloudExecutor=Executors.newSingleThreadExecutor();
    private boolean cloudBusy=false;
    private long cloudMemory=0;
    private String cloudToken="";
    private int cloudView=0;
    private GrokLiveTest grokTest;
    private GroqChunkTest groqTest;
    private boolean comparisonRunning(){return grokTest!=null||groqTest!=null;}
    private Store store;
    private NoteEngine notes;
    private boolean transcriptMode=false;
    private final Set<String> liveNoteKeys=new HashSet<>();
    private LinearLayout root, body, nav, output;
    private TextView title, status, partial, elapsed, liveTranscript;
    private ScrollView liveScroll;
    private PendingRefinement pending;
    private volatile boolean refining=false, cancelRefine=false;
    private boolean viewingMemory=false;
    private long refinementSource=0, refinedSource=0, refinedCopy=0;
    private static final class PendingRefinement {
        final SpeechSegments segments; final LiveWhisper worker; final String language; final List<Store.Person> people; final boolean match; long memoryId;
        PendingRefinement(SpeechSegments s,String l,List<Store.Person> p,boolean m,LiveWhisper w){segments=s;worker=w;language=l;people=p;match=m;}
    }
    private Button recordButton;
    private String lang=Models.EN, page="record";
    private volatile boolean running=false, busy=false;
    private volatile boolean destroyed=false,interruptedByPause=false;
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
        onlineTools=checkSelfPermission(Manifest.permission.INTERNET)==PackageManager.PERMISSION_GRANTED;
        store=new Store(this);store.recoverInterrupted();
        try{notes=new NoteEngine(getAssets().open("notes-model.tsv"));}catch(Exception e){android.util.Log.e("ShivAi","Offline note model unavailable",e);}
        lang=getPreferences(MODE_PRIVATE).getString("lang",Models.EN);
        speechMode=getPreferences(MODE_PRIVATE).getString("speechMode",getPreferences(MODE_PRIVATE).getBoolean("accurateSpeech",true)?TranscriptPolicy.ACCURATE:TranscriptPolicy.FAST);
        File[] leftovers=getCacheDir().listFiles();if(leftovers!=null)for(File item:leftovers)if(item.getName().startsWith("shivai-speech-"))Models.remove(item);
        getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG);
        go("record");
    }
    int dp(float n){ return (int)(n*getResources().getDisplayMetrics().density+.5f); }
    GradientDrawable shape(int color,int border,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));if(border!=0)g.setStroke(dp(1),border);return g;}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setLineSpacing(dp(3),1f);return t;}
    void space(LinearLayout l,int h){l.addView(new View(this),new LinearLayout.LayoutParams(1,dp(h)));}
    Button button(String s,boolean primary,Runnable action){Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextColor(primary?0xffffffff:WHITE);b.setTextSize(15);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setMinHeight(dp(48));b.setPadding(dp(14),dp(7),dp(14),dp(7));b.setBackground(shape(primary?0xff285cd8:0xff181b25,primary?0:BORDER,24));b.setOnClickListener(v->action.run());return b;}
    void addButton(LinearLayout parent,Button b){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);parent.addView(b,lp);}
    LinearLayout panel(){LinearLayout c=column();c.setBackground(shape("record".equals(page)?0xe0101219:CARD,BORDER,18));c.setPadding(dp(16),dp(17),dp(16),dp(17));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(14);body.addView(c,lp);return c;}
    void header(String t,String sub){body.addView(text(t,29,WHITE,true));space(body,7);body.addView(text(sub,15,MUTED,false));}
    void go(String p){
        if(transferBusy){toast("Finish the profile transfer first.");return;}
        if(comparisonRunning()){toast("Stop the live comparison first.");return;}
        if(busy){if(!"record".equals(p)||!"record".equals(page)) toast("Stop the recording first.");return;}
        page=p;render();
    }
    private void render(){
        viewingMemory=false;root=column();boolean recorder="record".equals(page);root.setBackgroundColor(recorder?Color.TRANSPARENT:BG);
        LinearLayout top=row();top.setPadding(dp(20),dp(12),dp(20),dp(12));
        TextView brand=text("ShivAi",23,WHITE,true);
        top.addView(brand);
        View fill=new View(this);top.addView(fill,new LinearLayout.LayoutParams(0,1,1));
        TextView offline=text(onlineTools?"●   LOCAL FIRST":"●   ON DEVICE",11,BLUE,true);top.addView(offline);root.addView(top);
        View divider=new View(this);divider.setBackgroundColor(BORDER);root.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);body=column();body.setPadding(dp(20),dp(20),dp(20),dp(24));scroll.addView(body,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        nav=row();nav.setPadding(dp(10),dp(8),dp(10),dp(10));nav.setBackgroundColor(recorder?0xe0101219:CARD);
        String[] labels={"Record","People","Memories","Settings"},pages={"record","people","memories","settings"};int[] navIds={R.id.nav_record,R.id.nav_people,R.id.nav_memories,R.id.nav_settings};
        for(int i=0;i<labels.length;i++){final String key=pages[i];Button b=button(labels[i],false,()->go(key));b.setId(navIds[i]);b.setTextSize(12);b.setPadding(0,0,0,0);b.setMinWidth(0);b.setTextColor(page.equals(key)?BLUE:MUTED);b.setBackground(shape(page.equals(key)?0xff182744:CARD,0,24));nav.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));}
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
            setContentView(stage);
        }else{sky=null;setContentView(root);}
        switch(page){case "people":peoplePage();break;case "memories":memoriesPage();break;case "settings":settingsPage();break;case "cloud":cloudPage();break;case "grok":comparisonPage(false);break;case "groq":comparisonPage(true);break;default:recordPage();}
    }
    void recordPage(){
        // Keep the primary action reachable even at 320dp wide and with enlarged text.
        android.content.res.Configuration cfg=getResources().getConfiguration();
        boolean compact=cfg.screenWidthDp<360||cfg.screenHeightDp<720||cfg.fontScale>1.2f;
        TextView first=text("Be here.",compact?26:34,WHITE,false);
        first.setGravity(Gravity.CENTER);body.addView(first);
        TextView second=text("Remember later.",compact?29:40,BLUE,false);
        second.setTypeface(editorial);second.setGravity(Gravity.CENTER);body.addView(second);
        LinearLayout c=column();body.addView(c);c.setGravity(Gravity.CENTER_HORIZONTAL);
        status=text("Ready to record",15,MUTED,false);status.setGravity(Gravity.CENTER);
        elapsed=text("00:00",compact?30:36,WHITE,false);elapsed.setTypeface(Typeface.create("sans-serif-light",0));elapsed.setGravity(Gravity.CENTER);
        partial=text("Speak one at a time for clearer voice matches.",13,MUTED,false);partial.setGravity(Gravity.CENTER);
        recordButton=button("Start recording",true,()->{if(busy)stop();else consentRecord();});recordButton.setId(R.id.recorder_start);
        View logoSpace=new View(this);logoSpace.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        // The full-screen backdrop tracks this empty logo anchor.
        if(compact){c.addView(status);c.addView(elapsed);addButton(c,recordButton);c.addView(logoSpace,new LinearLayout.LayoutParams(-1,dp(72)));c.addView(partial);}
        else {c.addView(logoSpace,new LinearLayout.LayoutParams(-1,dp(144)));c.addView(status);c.addView(elapsed);c.addView(partial);addButton(c,recordButton);}
        sky.setAnchor(logoSpace);
        LinearLayout options=row();space(body,10);body.addView(options);
        Button language=button(Models.label(lang),false,()->{if(!busy)selectLanguage();});
        Button engine=button(TranscriptPolicy.FAST.equals(speechMode)?"Fast":TranscriptPolicy.ACCURATE.equals(speechMode)?"Accurate":"Balanced",false,()->{if(!busy)selectEngine();});
        options.addView(language,new LinearLayout.LayoutParams(0,-2,1));options.addView(new View(this),new LinearLayout.LayoutParams(dp(8),1));
        options.addView(engine,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout preview=panel();preview.addView(text("Live draft",16,WHITE,true));space(preview,7);
        liveScroll=new ScrollView(this);liveTranscript=text("Your words will appear here.",15,MUTED,false);
        liveScroll.addView(liveTranscript,new ScrollView.LayoutParams(-1,-2));preview.addView(liveScroll,new LinearLayout.LayoutParams(-1,dp(84)));
        if(refining){LinearLayout progress=panel();progress.addView(text("Checking speech on device",16,BLUE,true));if(!cancelRefine)addButton(progress,button("Cancel refinement",false,()->{cancelRefine=true;render();}));}
    }
    void selectEngine(){
        String[] modes={"Balanced · optional check of three clips","Accurate · Whisper during recording + final check","Fast — Vosk only"};
        String[] values={TranscriptPolicy.BALANCED,TranscriptPolicy.ACCURATE,TranscriptPolicy.FAST};
        new AlertDialog.Builder(this).setTitle("Speech engine").setSingleChoiceItems(modes,Arrays.asList(values).indexOf(speechMode),(d,i)->{
            speechMode=values[i];if(Models.AUTO.equals(lang)&&!TranscriptPolicy.ACCURATE.equals(speechMode)){lang=Models.EN;getPreferences(MODE_PRIVATE).edit().putString("lang",lang).apply();}getPreferences(MODE_PRIVATE).edit().putString("speechMode",speechMode).apply();d.dismiss();render();
        }).setNegativeButton("Cancel",null).show();
    }
    void selectLanguage(){
        new AlertDialog.Builder(this).setTitle("Transcription language").setSingleChoiceItems(new String[]{"English (India)","Hindi (India)","Auto language (Whisper experimental)"},Models.AUTO.equals(lang)?2:Models.HI.equals(lang)?1:0,(d,i)->{
            lang=i==2?Models.AUTO:i==1?Models.HI:Models.EN;if(Models.AUTO.equals(lang)){speechMode=TranscriptPolicy.ACCURATE;getPreferences(MODE_PRIVATE).edit().putString("speechMode",speechMode).apply();}getPreferences(MODE_PRIVATE).edit().putString("lang",lang).apply();d.dismiss();render();
        }).setNegativeButton("Cancel",null).show();
    }
    ScrollView scrollDialog(View content){ScrollView scroll=new ScrollView(this);scroll.addView(content);return scroll;}
    void consentRecord(){
        LinearLayout v=column();v.setPadding(dp(20),dp(10),dp(20),dp(4));
        CheckBox c=new CheckBox(this);c.setText("Everyone agrees to recording and offline transcription.");v.addView(c);
        CheckBox sp=new CheckBox(this);sp.setText("Everyone also agrees to experimental speaker matching.");v.addView(sp);
        TextView h=text("Drafts and tentative names stay on this device. "+(TranscriptPolicy.FAST.equals(speechMode)?"Fast mode does not keep audio.":TranscriptPolicy.ACCURATE.equals(speechMode)?"Whisper checks speech as you record and finishes remaining clips after you stop. Temporary audio is removed when processing finishes.":"Temporary clips are kept for optional review for up to five minutes while open.")+" Use only with permission.",14,MUTED,false);v.addView(h);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Before you record").setView(scrollDialog(v)).setNegativeButton("Cancel",null).setPositiveButton("Start",null).create();
        dialog.setOnShowListener(x->{Button b=dialog.getButton(-1);b.setEnabled(false);c.setOnCheckedChangeListener((z,checked)->b.setEnabled(checked));b.setOnClickListener(z->{dialog.dismiss();withMic(()->begin(null,sp.isChecked()));});});dialog.show();
    }
    void peoplePage(){
        header("People","Register a real voice sample with the person's explicit permission. Older Vosk voice samples need to be re-registered for CAM++.");
        Button register=button("Register a voice",true,this::enrollDialog);register.setId(R.id.people_register);addButton(body,register);
        Button share=button("Import shared voice profile",false,this::chooseProfile);share.setId(R.id.people_import);addButton(body,share);
        List<Store.Person> persons=store.people();
        if(persons.isEmpty()){LinearLayout p=panel();p.addView(text("No voices registered",18,WHITE,true));space(p,6);p.addView(text("Record a quiet, single-speaker sample. Future matches will be shown for review.",14,MUTED,false));}
        for(Store.Person person:persons){LinearLayout p=panel();p.addView(text(person.name,20,WHITE,true));p.addView(text("Profile #"+person.id+("shared".equals(person.source)?" · shared, unverified":""),12,MUTED,false));p.addView(text(person.samples.isEmpty()?"Re-register this voice for CAM++":person.samples.size()+" CAM++ voice sample"+(person.samples.size()==1?"":"s")+" stored on this phone",14,MUTED,false));addButton(p,button("Add another sample",true,()->enrollDialog(person)));if(!person.samples.isEmpty()&&!"shared".equals(person.source))addButton(p,button("Share encrypted profile",false,()->exportProfile(person)));addButton(p,button("Delete voice profile",false,()->new AlertDialog.Builder(this).setTitle("Delete "+person.name+"?").setMessage("Voice features will be deleted; names in past transcripts remain.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{discardPending();cancelRefine=true;store.deletePerson(person.id);render();}).show()));}
    }
    // ShivAi Connect: explicit encrypted document transfer, no network service.
    private static final int EXPORT_PROFILE=210,IMPORT_PROFILE=211;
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
        LinearLayout box=column();box.setPadding(dp(20),0,dp(20),0);
        box.addView(text("Keep this key private. Give it to the intended recipient separately from the encrypted file. ShivAi will not save it or be able to recover it.",14,MUTED,false));
        TextView secret=text(display,18,WHITE,true);secret.setTextIsSelectable(true);secret.setTypeface(Typeface.MONOSPACE);box.addView(secret);
        CheckBox ready=new CheckBox(this);ready.setText("I have kept the key safely.");box.addView(ready);
        final boolean[] selected={false};
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Private transfer key").setView(scrollDialog(box)).setNegativeButton("Cancel",null).setPositiveButton("Choose file location",null).create();
        dialog.setOnShowListener(x->{dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);Button b=dialog.getButton(-1);b.setEnabled(false);ready.setOnCheckedChangeListener((a,checked)->b.setEnabled(checked));b.setOnClickListener(v->{
            selected[0]=true;if(pendingExport!=null)Arrays.fill(pendingExport,(byte)0);pendingExport=sealed;dialog.dismiss();
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/octet-stream");intent.putExtra(Intent.EXTRA_TITLE,"shivai-profile.svp");
            try{startActivityForResult(intent,EXPORT_PROFILE);}catch(ActivityNotFoundException e){Arrays.fill(pendingExport,(byte)0);pendingExport=null;toast("No file picker is available.");}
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
        if(request==EXPORT_PROFILE){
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
                final boolean saved=success;runOnUiThread(()->{transferBusy=false;if(!destroyed)toast(saved?"Encrypted profile saved. Send it and the key separately.":"Could not save the encrypted profile.");});
            });
        }else if(request==IMPORT_PROFILE&&result==RESULT_OK&&data!=null&&data.getData()!=null)importKeyDialog(data.getData());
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
        v.addView(text("Speak naturally for 20 seconds, alone in a quiet room. We check several separate sections for consistent speech before saving. Registration stops automatically.",14,MUTED,false));
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Register voice").setView(scrollDialog(v)).setNegativeButton("Cancel",null).setPositiveButton("Record sample",null).create();
        d.setOnShowListener(x->{Button b=d.getButton(-1);b.setEnabled(false);c.setOnCheckedChangeListener((z,y)->b.setEnabled(y));b.setOnClickListener(z->{String n=name.getText().toString().trim();if(n.isEmpty()||n.length()>80){name.setError("Enter a name (1–80 characters)");return;}d.dismiss();long id=existing==null?0:existing.id;withMic(()->begin(n,true,id));});});d.show();
    }
    void withMic(Runnable action){
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED){action.run();return;}
        permissionAction=action;requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(request==MIC){Runnable a=permissionAction;permissionAction=null;if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED&&a!=null)a.run();else toast("Microphone permission is required.");}}
    void begin(String name,boolean match){begin(name,match,0);}
    void begin(String name,boolean match,long profileId){
        if(busy||transferBusy){toast("Finish the current task first.");return;}
        if(refining){toast("Cancel or finish the refinement first.");return;}
        discardPending();
        page="record";live.clear();liveNoteKeys.clear();render();
        enrollName=name;matchEnabled=match;interruptedByPause=false;busy=true;running=true;
        final String selected=lang;final boolean useSpk=match;final String requested=name;final String mode=name==null?speechMode:TranscriptPolicy.FAST;
        status.setText("Preparing offline models…");partial.setText("First use may take a minute. Keep the app open.");recordButton.setText("Cancel");
        if(requested!=null)executor.execute(()->captureEnrollment(requested,profileId));
        else executor.execute(()->capture(selected,useSpk,mode));
    }
    /** Enrollment uses only VAD and speaker embeddings. Do not unpack or initialize ASR. */
    private void captureEnrollment(String name,long profileId){
        String problem=null; EnrollmentQuality.Result result=null;
        EnrollmentQuality quality=new EnrollmentQuality();
        AudioRecord mic=null;MicPump pump=null;LocalVoice voice=null;
        try{
            voice=new LocalVoice(this,true);
            if(!voice.speakerReady())throw new IllegalStateException("Voice registration is unavailable on this device.");
            if(running){
                List<double[]> existing=null;List<List<double[]>> others=new ArrayList<>();
                if(profileId!=0){
                    boolean found=false;
                    for(Store.Person person:store.people())if(person.id==profileId){existing=person.samples;found=true;}else others.add(person.samples);
                    if(!found)throw new IllegalStateException("The selected profile no longer exists.");
                }
                mic=openMicrophone();mic.startRecording();
                if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Microphone access failed.");
                runOnUiThread(()->{if(destroyed||!running)return;sky.scatter(true);status.setText("Registering "+name);partial.setText("Speak alone in a quiet room • 20 seconds");recordButton.setText("Stop sample");});
                pump=new MicPump(mic);long total=0,window=0,lastSecond=-1;
                while(true){
                    if(!running)pump.stopInput();
                    byte[] buffer=pump.poll();
                    if(buffer==null){if(pump.done&&pump.queue.isEmpty())break;continue;}
                    voice.append(buffer,buffer.length);total+=buffer.length;window+=buffer.length;
                    if(window>=EnrollmentQuality.WINDOW_SECONDS*32000L){
                        LocalVoice.Features f=voice.finish();quality.add(f.vector,f.frames());window=0;
                    }
                    long sec=total/32000L;
                    if(sec!=lastSecond){
                        lastSecond=sec;final long seconds=sec;final int sections=quality.acceptedWindows();
                        runOnUiThread(()->{if(destroyed||!busy)return;elapsed.setText(String.format(Locale.US,"%02d:%02d",seconds/60,seconds%60));partial.setText("Clear sections: "+sections+" • keep speaking naturally");});
                    }
                    if(sec>=20)running=false;
                }
                if(window>0){LocalVoice.Features f=voice.finish();quality.add(f.vector,f.frames());}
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
            busy=false;running=false;if(destroyed){if(evaluated!=null&&evaluated.sample!=null)Arrays.fill(evaluated.sample,0);return;}page="people";render();
            String reason=failure!=null?failure:evaluated!=null?evaluated.reason:"Enrollment cancelled; no sample saved.";
            if(failure==null&&evaluated!=null&&evaluated.accepted()){
                try{store.savePerson(name,profileId,evaluated.sample);render();toast("Voice sample saved. Matches remain suggestions.");return;}
                catch(Exception e){reason="Could not save the voice sample.";}
                finally{Arrays.fill(evaluated.sample,0);}
            }
            new AlertDialog.Builder(this).setTitle("Voice sample not saved").setMessage(reason).setPositiveButton("OK",null).show();
        });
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
        String error=null;boolean usable=false;long checkpointId=0,lastCheckpoint=0;int checkpointed=0;
        List<Store.Line> captured=new ArrayList<>();String savedEngine="vosk";
        List<Store.Person> people=Collections.emptyList();
        LiveIdentityCache identityCache=new LiveIdentityCache();
        Model model=null;Recognizer recognizer=null;AudioRecord mic=null;LocalVoice voice=null;
        SpeechSegments segments=null;LiveWhisper liveWorker=null;MicPump pump=null;
        try{
            model=new Model(Models.unpack(this,Models.AUTO.equals(selected)?Models.EN:selected).getAbsolutePath());
            recognizer=new Recognizer(model,16000f);
            voice=new LocalVoice(this,useSpk);
            recognizer.setWords(true);
            if(running){
                segments=new SpeechSegments(new File(getCacheDir(),"shivai-speech-"+UUID.randomUUID()),mode);if(useSpk)people=store.people();if(TranscriptPolicy.ACCURATE.equals(mode))liveWorker=new LiveWhisper(this,selected);
                mic=openMicrophone();
                mic.startRecording();if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Microphone access failed.");
                final boolean voiceReady=voice.speakerReady();final boolean vadReady=voice.vadReady();
                runOnUiThread(()->{if(destroyed||!running)return;sky.scatter(true);status.setText("Recording");partial.setText("Listening live"+(vadReady?" • Silero active":" • Vosk fallback")+(useSpk?(voiceReady?" • CAM++ active":" • speaker matching unavailable"):""));recordButton.setText("Stop recording");});
                pump=new MicPump(mic);long previous=0,segmentStart=0,lastPreview=0,bytesCaptured=0;
                while(true){
                    if(!running)pump.stopInput();
                    byte[] buffer=pump.poll();if(buffer==null){if(pump.done&&pump.queue.isEmpty())break;continue;}
                    int read=buffer.length;bytesCaptured+=read;long sec=bytesCaptured/32000;
                    if(segments!=null)segments.append(buffer,read);
                    voice.append(buffer,read);
                    boolean endpoint=recognizer.acceptWaveForm(buffer,read);
                    boolean limit=!endpoint&&(sec-segmentStart>=18||(segments!=null&&segments.full()));
                    if(endpoint||limit){
                        String json=endpoint?recognizer.getResult():recognizer.getFinalResult();
                        LocalVoice.Features f=voice.finish();
                        finishLiveSegment(segments,json,segmentStart,f,liveWorker);
                        if(limit)recognizer.reset();
                        segmentStart=sec;
                        // A small durable text checkpoint after a completed utterance. No raw voice records are persisted.
                        if(checkpointId==0||sec-lastCheckpoint>=12){
                            List<ConversationIdentity.Utterance> fresh=new ArrayList<>();
                            for(int i=0;i<segments.items.size();i++){SpeechSegments.Segment seg=segments.items.get(i);if(!seg.fastText.isEmpty())fresh.add(new ConversationIdentity.Utterance(seg.seconds,seg.fastText,seg.voice,seg.frames,i));}
                            if(!fresh.isEmpty()&&checkpointed<segments.items.size()){
                                List<Store.Line> rows=identifyLines(fresh,people,useSpk);
                                if(checkpointId==0)checkpointId=store.saveWithState(selected,"vosk",rows,"recording");
                                else store.applyRefinement(checkpointId,"vosk",rows);
                                checkpointed=segments.items.size();lastCheckpoint=sec;
                            }
                        }
                    }
                    long now=SystemClock.elapsedRealtime();
                    if(sec!=previous||endpoint||limit||now-lastPreview>=250){
                        previous=sec;lastPreview=now;final long time=sec;String snippet="";
                        if(!endpoint&&!limit)try{snippet=new JSONObject(recognizer.getPartialResult()).optString("partial");}catch(Exception ignored){}
                        final String preview=renderLivePreview(segments,people,useSpk,snippet,identityCache);
                        runOnUiThread(()->{if(destroyed||!busy)return;elapsed.setText(String.format(Locale.US,"%02d:%02d",time/60,time%60));liveTranscript.setText(preview);liveScroll.post(()->liveScroll.scrollTo(0,Math.max(0,liveTranscript.getHeight()-liveScroll.getHeight())));});
                    }
                    if(sec>=3600)running=false;
                }
                String last=recognizer.getFinalResult();
                LocalVoice.Features f=voice.finish();
                finishLiveSegment(segments,last,segmentStart,f,liveWorker);
                error=pump.error;if(error==null&&interruptedByPause)error="Recording was interrupted when the app left the foreground. Saved text remains available.";usable=error==null;
            }
        }catch(Throwable e){error=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
        finally{
            if(liveWorker!=null)liveWorker.seal();if(pump!=null)pump.close();
            if(mic!=null){try{mic.stop();}catch(Exception ignored){}mic.release();}
            if(voice!=null)voice.close();if(recognizer!=null)recognizer.close();if(model!=null)model.close();
        }
        // Save the already-recognized draft; only an explicit later action loads Whisper.
        PendingRefinement offered=null;
        try{
            if(segments!=null&&!destroyed){
                List<ConversationIdentity.Utterance> statements=new ArrayList<>();
                int local=0,fast=0;
                for(int i=0;i<segments.items.size();i++){
                    SpeechSegments.Segment seg=segments.items.get(i);String words=SpeechSegments.currentText(seg);
                    if(!words.trim().isEmpty()){
                        statements.add(new ConversationIdentity.Utterance(seg.seconds,words,seg.voice,seg.frames,i));
                        if(seg.liveText!=null)local++;else fast++;
                    }
                }
                captured=identifyLines(statements,people,useSpk);
                for(Store.Line line:captured){
                    SpeechSegments.Segment segment=segments.items.get(line.segment);
                    line.reviewText=segment.reviewText;
                    if(!segment.fastText.isEmpty()&&!segment.fastText.equals(line.text))line.originalText=segment.fastText;
                }
                savedEngine=local==0?"vosk":fast==0?"whisper":"mixed";
                if(segments.retentionWarning&&error==null)error="Some audio clips could not be retained because storage was low or unavailable. The text draft was saved.";
                segments.boundRefinement();
                if(segments.hasRetainedAudio()){offered=new PendingRefinement(segments,selected,people,useSpk,liveWorker);segments=null;}
            }
        }catch(Throwable e){error=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
        finally{if(segments!=null)segments.close();}
        final List<Store.Line> ready=captured;final PendingRefinement next=offered;
        final String problem=error;final boolean completed=usable;final long savedCheckpoint=checkpointId;final String engine=savedEngine;
        runOnUiThread(()->finishCapture(selected,engine,ready,completed,problem,next,savedCheckpoint));
    }
    private void finishLiveSegment(SpeechSegments segments,String json,long start,LocalVoice.Features f,LiveWhisper worker)throws Exception{
        int before=segments.items.size();segments.finish(json,start,f);
        if(worker!=null&&segments.items.size()>before)worker.offer(segments.items.get(before));
    }
    // Recompute session identity only when a completed segment or its refined
    // wording changes. Partial text updates do not repeatedly score every voice.
    private static final class LiveIdentityCache {
        List<String> text=new ArrayList<>();
        List<Store.Line> lines=Collections.emptyList();
    }
    private String renderLivePreview(SpeechSegments segments,List<Store.Person> people,boolean match,String partialText,LiveIdentityCache cache){
        List<String> current=new ArrayList<>(segments.items.size());
        for(SpeechSegments.Segment segment:segments.items)current.add(SpeechSegments.currentText(segment));
        if(!current.equals(cache.text)){
            List<ConversationIdentity.Utterance> statements=new ArrayList<>();
            for(int i=0;i<current.size();i++){
                SpeechSegments.Segment seg=segments.items.get(i);String words=current.get(i);
                if(!words.trim().isEmpty())statements.add(new ConversationIdentity.Utterance(seg.seconds,words,seg.voice,seg.frames,i));
            }
            cache.lines=identifyLines(statements,people,match);
            cache.text=current;
        }
        LiveDraft draft=new LiveDraft();
        for(int i=Math.max(0,cache.lines.size()-12);i<cache.lines.size();i++){
            Store.Line line=cache.lines.get(i);
            draft.append((line.hasCandidate()?line.candidate+" (suggested): ":line.key!=null&&line.key.startsWith("unknown:")?line.displayName()+": ":"")+line.text);
        }
        return draft.display(partialText);
    }
    List<Store.Line> identifyLines(List<ConversationIdentity.Utterance> statements,List<Store.Person> people,boolean useSpk){
        List<ConversationIdentity.Reference> known=new ArrayList<>();
        for(Store.Person person:people)known.add(new ConversationIdentity.Reference(person.name,person.samples,false,"person:"+person.id));
        List<ConversationIdentity.Identity> names=ConversationIdentity.identify(statements,known,useSpk);
        List<Store.Line> result=new ArrayList<>();
        for(int i=0;i<statements.size();i++){
            ConversationIdentity.Utterance u=statements.get(i);ConversationIdentity.Identity identity=names.get(i);
            Store.Line line=new Store.Line(0,u.seconds,u.text,"Unknown speaker",identity.name,identity.kind);line.segment=u.segment;line.key=identity.key;result.add(line);
        }
        return result;
    }
    void discardPending(){if(pending!=null){if(pending.worker!=null)pending.worker.seal();pending.segments.close();pending=null;}}
    void offerRefinement(PendingRefinement job,long id){
        if(job==null)return;discardPending();pending=job;job.memoryId=id;
        handler.postDelayed(()->{if(pending==job){discardPending();if(viewingMemory&&page.equals("memories")&&openMemory==id)showMemory(id);}},300000);
    }
    void refinePending(){
        if(pending==null||refining||busy)return;
        PendingRefinement job=pending;pending=null;refining=true;cancelRefine=false;refinementSource=job.memoryId;
        if(job.memoryId>0)showMemory(job.memoryId);else{render();toast("Refining locally. You can open Memories when finished.");}
        executor.execute(()->{
            List<Store.Line> result=Collections.emptyList();int refined=0,fast=0,failedClips=0;boolean alternatives=false;
            WhisperEngine whisper=null;
            try{
                long deadline=android.os.SystemClock.elapsedRealtime()+90000;
                boolean available=true;
                if(job.worker!=null){job.worker.seal();available=job.worker.await(20000);}
                List<ConversationIdentity.Utterance> statements=new ArrayList<>();
                for(int i=0;i<job.segments.items.size();i++){
                    SpeechSegments.Segment seg=job.segments.items.get(i);
                    if(destroyed||cancelRefine)break;
                    String speech=SpeechSegments.currentText(seg);boolean usedWhisper=seg.liveText!=null;
                    if(seg.liveError!=null)failedClips++;
                    if(!usedWhisper&&seg.reviewText==null&&seg.liveError==null&&seg.pcm!=null&&seg.pcm.isFile()){
                        long remaining=deadline-android.os.SystemClock.elapsedRealtime();
                        if(!available||remaining<1000){failedClips++;}
                        else try{
                        if(whisper==null)whisper=new WhisperEngine(this);
                        String candidate=whisper.decode(seg.pcm,SpeechSegments.decodeLanguage(job.language),false,(int)Math.min(remaining,60000));
                        if(TranscriptPolicy.accept(candidate,seg.fastText)){speech=candidate;usedWhisper=true;}
                        else if(TranscriptPolicy.criticalConflict(candidate,seg.fastText))seg.reviewText=candidate;
                    }catch(Exception | LinkageError e){failedClips++;if(whisper==null||(e.getMessage()!=null&&e.getMessage().contains("timed out")))available=false;android.util.Log.w("ShivAi","Optional Whisper segment fallback");}
                    }
                    if(seg.reviewText!=null)alternatives=true;
                    if(!speech.trim().isEmpty()){statements.add(new ConversationIdentity.Utterance(seg.seconds,speech,seg.voice,seg.frames,i));if(usedWhisper)refined++;else fast++;}
                    if(seg.pcm!=null)seg.pcm.delete();
                }
                if(!destroyed&&!cancelRefine&&(refined>0||alternatives)){
                    result=identifyLines(statements,job.people,job.match);
                    for(Store.Line line:result){
                        SpeechSegments.Segment segment=job.segments.items.get(line.segment);line.reviewText=segment.reviewText;
                        if(!segment.fastText.isEmpty()&&!segment.fastText.equals(line.text))line.originalText=segment.fastText;
                    }
                }
            }catch(Exception | LinkageError e){android.util.Log.w("ShivAi","Optional refinement failed");}
            finally{if(whisper!=null)whisper.close();job.segments.close();}
            final int unchecked=failedClips;final List<Store.Line> improved=result;final String engine=refined==0?"vosk":fast>0?"mixed":"whisper";
            runOnUiThread(()->{
                refining=false;if(destroyed)return;
                if(!cancelRefine&&!improved.isEmpty()){
                    try{long id=job.memoryId;
                        if(id==0)id=store.save(job.language,engine,improved);
                        else if(!store.applyRefinement(id,engine,improved)){toast("Conversation was deleted.");return;}
                        toast("Review updated. Original words and manual edits are preserved."+(unchecked>0?" "+unchecked+" clip(s) could not be checked.":""));
                        if((viewingMemory&&page.equals("memories")&&openMemory==job.memoryId)||job.memoryId==0){transcriptMode=false;showMemory(id);}else if(page.equals("record"))render();
                    }catch(Exception e){toast("Could not save refinement.");}
                }else{toast(cancelRefine?"Refinement cancelled.":unchecked>0?"Some speech checks timed out or failed; draft retained.":"No reliable refinement found; draft unchanged.");if(viewingMemory&&page.equals("memories")&&openMemory==job.memoryId&&job.memoryId>0){transcriptMode=false;showMemory(job.memoryId);}else if(page.equals("record"))render();}
            });
        });
    }
    void stop(){if(!busy)return;running=false;sky.scatter(false);status.setText("Finishing…");recordButton.setEnabled(false);}
    void finishCapture(String selected,String engine,List<Store.Line> lines,boolean completed,String problem,PendingRefinement next,long checkpoint){
        busy=false;running=false;if(destroyed){if(next!=null)next.segments.close();if(checkpoint>0)store.markMemory(checkpoint,"interrupted");return;}
        if(!lines.isEmpty()){
            try{long id=checkpoint>0?checkpoint:store.save(selected,engine,lines);if(checkpoint>0)store.applyRefinement(id,engine,lines);store.markMemory(id,completed?"complete":"interrupted");offerRefinement(next,id);page="memories";transcriptMode=false;
                if(next!=null&&completed&&TranscriptPolicy.ACCURATE.equals(next.segments.mode))refinePending();
                else showMemory(id);}
            catch(Exception e){if(next!=null)next.segments.close();toast("Could not save conversation.");page="record";render();}
        }else{
            if(checkpoint>0)store.markMemory(checkpoint,"interrupted");page="record";render();
            if(next!=null&&completed&&TranscriptPolicy.ACCURATE.equals(next.segments.mode)){offerRefinement(next,0);refinePending();}else if(next!=null){offerRefinement(next,0);new AlertDialog.Builder(this).setTitle("No draft text recognized").setMessage("Try optional local Whisper refinement? This can take time.").setPositiveButton("Refine audio",(d,w)->refinePending()).setNegativeButton("Discard",(d,w)->discardPending()).setOnCancelListener(d->discardPending()).show();}
            else if(problem==null)toast("No speech detected; nothing was saved.");
        }
        if(problem!=null)new AlertDialog.Builder(this).setTitle("Recording could not finish").setMessage(problem+"\nTry a quiet room, close other recording apps, and make sure free storage is available.").setPositiveButton("OK",null).show();
    }
    void renderLine(LinearLayout parent,Store.Line line,boolean editable){
        space(parent,10);LinearLayout r=column();r.setPadding(dp(12),dp(12),dp(12),dp(12));r.setBackground(shape(BG,BORDER,12));
        r.addView(text(line.displayName()+"  ·  "+String.format(Locale.US,"%02d:%02d",line.seconds/60,line.seconds%60),15,BLUE,true));
        space(r,5);r.addView(text(line.text,16,WHITE,false));
        if(line.hasCandidate()){space(r,5);r.addView(text(line.identityNote(),14,MUTED,false));}
        if(line.originalText!=null){space(r,5);r.addView(text("Original draft: "+line.originalText,13,MUTED,false));}
        if(line.reviewText!=null){space(r,5);r.addView(text("Alternative wording — verify names, dates or amounts: "+line.reviewText,14,BLUE,false));}
        if(editable){TextView link=text("Edit words or speaker",14,BLUE,true);link.setGravity(Gravity.CENTER_VERTICAL);link.setMinHeight(dp(48));link.setOnClickListener(v->editLine(line));r.addView(link);}parent.addView(r);
    }
    void renderNote(LinearLayout parent,Store.Line line,NoteEngine.Note note,boolean editable){
        space(parent,10);LinearLayout r=column();r.setPadding(dp(12),dp(12),dp(12),dp(12));r.setBackground(shape(BG,BORDER,12));
        r.addView(text(note.category+(note.timing?"  ·  Timing mentioned":""),14,BLUE,true));
        space(r,6);r.addView(text(note.text,17,WHITE,true));
        space(r,7);r.addView(text(line.displayName()+"  ·  "+String.format(Locale.US,"%02d:%02d",note.seconds/60,note.seconds%60),14,WHITE,false));
        if(line.hasCandidate()){space(r,4);r.addView(text(line.identityNote(),14,MUTED,false));}
        if(line.reviewText!=null){space(r,4);r.addView(text("Alternative wording — check transcript: "+line.reviewText,14,BLUE,false));}
        if(editable)addButton(r,button("Edit passage",false,()->editLine(line)));
        parent.addView(r);
    }
    void editLine(Store.Line l){
        LinearLayout box=column();box.setPadding(dp(20),0,dp(20),0);
        EditText n=new EditText(this);n.setSingleLine();n.setHint("Speaker");
        n.setText(!l.hasCandidate()&&"Unknown speaker".equals(l.name)?"":l.displayName());box.addView(n);
        EditText words=new EditText(this);words.setText(l.text);words.setMaxLines(7);box.addView(words);
        CheckBox confirm=new CheckBox(this);
        confirm.setText("I confirm this speaker");confirm.setChecked(!l.hasCandidate()&&!"Unknown speaker".equals(l.name));
        box.addView(confirm);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Review passage").setView(scrollDialog(box)).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();
        d.setOnShowListener(x->d.getButton(-1).setOnClickListener(v->{
            String who=n.getText().toString().trim(),said=words.getText().toString().trim();
            if(said.isEmpty()){words.setError("Enter the spoken words");return;}
            if(confirm.isChecked()&&(who.isEmpty()||who.length()>80||"Unknown speaker".equals(who))){n.setError("Enter a name");return;}
            if(!confirm.isChecked()&&!who.equals(l.displayName())&&!who.isEmpty()){n.setError("Confirm the name or clear it");return;}
            store.correct(l,said,confirm.isChecked()?who:null,who.isEmpty());d.dismiss();showMemory(openMemory);
        }));d.show();
    }
    long openMemory;
    void memoriesPage(){
        header("Memories","Search and review saved conversations.");
        EditText query=new EditText(this);query.setId(R.id.memory_search);query.setTextColor(WHITE);query.setHintTextColor(MUTED);query.setHint("Search by name or words");query.setSingleLine();space(body,15);body.addView(query);
        addButton(body,button("Search",true,()->showMemoryList(query.getText().toString())));
        renderMemoryRows(body,store.memories(""));
    }
    void showMemoryList(String q){render();body.removeAllViews();header("Search results",q.isEmpty()?"All conversations":q);addButton(body,button("Back to memories",false,this::render));renderMemoryRows(body,store.memories(q));}
    void renderMemoryRows(LinearLayout parent,List<Store.Memory> memories){
        if(memories.isEmpty()){LinearLayout c=panel();c.addView(text("No conversations found",16,MUTED,false));}
        for(Store.Memory m:memories){LinearLayout c=panel();c.addView(text(dateFormat.format(new Date(m.date)),17,WHITE,true));space(c,5);c.addView(text(("interrupted".equals(m.state)?"Recovered/interrupted • ":"")+m.count+" transcript segments • "+Models.label(m.language)+" • "+Store.engineLabel(m.engine),14,MUTED,false));addButton(c,button("Open conversation",false,()->{transcriptMode=false;showMemory(m.id);}));}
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
    void showMemory(long id){
        openMemory=id;page="memories";render();viewingMemory=true;body.removeAllViews();
        header(transcriptMode?"Full transcript":"Conversation notes",(transcriptMode?"Recognized words with speaker labels. ":"Selected key points, possible actions and decisions. ")+Store.engineLabel(store.memoryEngine(id))+" transcription.");
        addButton(body,button("Back to memories",false,this::render));
        if(pending!=null&&pending.memoryId==id){
            LinearLayout refine=panel();refine.addView(text("Draft ready",17,BLUE,true));refine.addView(text("Your notes are saved. Offline refinement checks "+(TranscriptPolicy.BALANCED.equals(pending.segments.mode)?"up to three priority speech segments":"remaining retained speech")+". Original words and manual edits are preserved. Audio expires after five minutes.",14,MUTED,false));
            addButton(refine,button("Refine transcript",true,this::refinePending));
            addButton(refine,button("Keep draft · discard audio",false,()->{discardPending();showMemory(id);}));
        }else if(refining&&refinementSource==id){
            LinearLayout refine=panel();refine.addView(text(cancelRefine?"Cancelling refinement…":"Refining locally…",17,BLUE,true));refine.addView(text("Your original notes remain available.",14,MUTED,false));
            if(!cancelRefine)addButton(refine,button("Cancel refinement",false,()->{cancelRefine=true;showMemory(id);}));
        }else if(refinedSource==id&&refinedCopy>0)addButton(body,button("Open refined copy",true,()->showMemory(refinedCopy)));
        LinearLayout tabs=row();space(body,12);
        Button key=button("Key points",!transcriptMode,()->{transcriptMode=false;showMemory(id);});
        Button raw=button("Full transcript",transcriptMode,()->{transcriptMode=true;showMemory(id);});
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,dp(48),1);left.rightMargin=dp(6);tabs.addView(key,left);tabs.addView(raw,new LinearLayout.LayoutParams(0,dp(48),1));body.addView(tabs);
        List<Store.Line> lines=store.lines(id);LinearLayout c=panel();
        if(transcriptMode){
            Map<String,List<Store.Line>> groups=new LinkedHashMap<>();
            for(Store.Line l:lines)if("high".equals(l.kind)&&l.hasCandidate()&&l.key!=null){List<Store.Line> group=groups.get(l.key);if(group==null){group=new ArrayList<>();groups.put(l.key,group);}group.add(l);}
            for(Map.Entry<String,List<Store.Line>> g:groups.entrySet())if(g.getValue().size()>1){
                final String keyId=g.getKey(),who=g.getValue().get(0).candidate;final List<Store.Line> group=g.getValue();
                addButton(c,button("Review "+group.size()+" matches for "+who+" ("+keyId.replace("person:","profile ")+")",false,()->{
                    StringBuilder examples=new StringBuilder();
                    for(Store.Line l:group)examples.append(l.text).append("\n\n");
                    new AlertDialog.Builder(this).setTitle("Did "+who+" say all of these?").setMessage(examples)
                        .setNegativeButton("Cancel",null).setPositiveButton("Confirm all",(d,w)->{store.confirmMatches(id,who,keyId);showMemory(id);}).show();
                }));
            }
            appendPassages(c,lines,0);
        }
        else if(notes==null)c.addView(text("The note model could not load. Open the full transcript to review.",15,MUTED,false));
        else{
            List<NoteEngine.Note> extracted=new ArrayList<>();Map<Long,Store.Line> sources=new HashMap<>();
            for(Store.Line l:lines){sources.put(l.id,l);for(NoteEngine.Note n:notes.notesForLine(l.id,l.seconds,l.text))extracted.add(n);}
            List<NoteEngine.Note> selected=NoteEngine.select(extracted);
            if(selected.isEmpty()){c.addView(text("No clear key points found. Review the full transcript to make sure nothing important was missed.",15,MUTED,false));}
            else {c.addView(text(selected.size()+" selected key point"+(selected.size()==1?"":"s"),19,WHITE,true));space(c,5);c.addView(text("AI-selected excerpts may omit details. Check the full transcript before acting.",14,MUTED,false));appendNotes(c,selected,sources,0);}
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
        header("Settings","Privacy, language and device compatibility.");
        LinearLayout c=panel();c.addView(text("Offline speech engine",19,WHITE,true));space(c,7);c.addView(text("Vosk supplies immediate text. Accurate checks speech with local Whisper during recording and completes remaining clips after Stop. Balanced offers up to three priority clips for optional refinement. Original words stay available. Fast uses Vosk alone. Hindi and English models are included. Auto language uses an English live draft and experimental Whisper language detection; code-switch accuracy is not guaranteed.",14,MUTED,false));Button languageChoice=button("Select language",false,this::selectLanguage);languageChoice.setId(R.id.settings_language);addButton(c,languageChoice);addButton(c,button("Select speech engine",false,this::selectEngine));
        LinearLayout intelligence=panel();intelligence.addView(text("Local note intelligence",19,WHITE,true));space(intelligence,7);intelligence.addView(text(notes==null?"Note classifier unavailable.":"A compact bilingual classifier selects important excerpts, possible decisions and tasks. The full transcript stays accessible. This is extractive, not a generative LLM.",14,MUTED,false));
        if(onlineTools){LinearLayout cloud=panel();cloud.addView(text("Optional multi-AI review",19,WHITE,true));space(cloud,7);cloud.addView(text("Gemini corrects permitted text, GPT extracts structured facts, Claude creates summaries. Each is independently optional and requires a configured credit-only backend. No automatic cloud calls.",14,MUTED,false));addButton(cloud,button("Configure and test cloud AI",false,()->{cloudMemory=0;go("cloud");}));
        LinearLayout grok=panel();grok.addView(text("Live transcription lab",19,WHITE,true));grok.addView(text("Compare Groq Whisper or Grok streaming with local Vosk using an explicitly permitted 60-second fictional test. Groq can use a verified Free organization tier. No automatic cloud audio.",14,MUTED,false));addButton(grok,button("Test Groq Whisper",true,()->go("groq")));addButton(grok,button("Test Grok live (optional credits)",false,()->go("grok")));
        }
        LinearLayout p=panel();p.addView(text("Private by design",19,WHITE,true));space(p,7);p.addView(text(!onlineTools?"This build has no Internet permission. Transcripts stay in app storage. Voice profiles are shared only when you explicitly export an encrypted file. Imported profiles are unverified and cannot be remotely revoked. Names require your confirmation.":"Recording and voice profiles remain local. Internet is used only for explicit non-personal text review or the separate consented speech comparison test. Ordinary recordings and registered voice profiles never leave the phone. Names are tentative; temporary audio expires after five minutes unless refinement is active, and is discarded when refinement ends or another recording starts.",14,MUTED,false));
        LinearLayout a=panel();a.addView(text("Device compatibility",19,WHITE,true));space(a,7);a.addView(text("Android 6+ targeted. At least 2 GB RAM recommended; performance varies. Silero and CAM++ run locally. Speaker matching is experimental and requires new CAM++ samples. Overlapping voices and Hindi-English code-switching may reduce accuracy.",14,MUTED,false));
        addButton(body,button("Delete all local data",false,()->new AlertDialog.Builder(this).setTitle("Delete all conversations and people?").setMessage("This cannot be undone.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{discardPending();cancelRefine=true;refinedCopy=0;for(Store.Memory m:store.memories(""))store.deleteMemory(m.id);for(Store.Person person:store.people())store.deletePerson(person.id);live.clear();render();}).show()));
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    @Override public void onBackPressed(){
        if(busy){stop();return;}
        if(viewingMemory){go("memories");return;}
        if(!page.equals("record")){go("record");return;}
        super.onBackPressed();
    }
    @Override protected void onPause(){super.onPause();if(busy){interruptedByPause=true;running=false;}if(grokTest!=null)grokTest.cancel();if(groqTest!=null)groqTest.cancel();}
    @Override protected void onDestroy(){destroyed=true;running=false;if(grokTest!=null)grokTest.cancel();if(groqTest!=null)groqTest.cancel();cancelRefine=true;discardPending();handler.removeCallbacksAndMessages(null);executor.shutdown();cloudExecutor.shutdownNow();cloudToken="";if(pendingExport!=null){Arrays.fill(pendingExport,(byte)0);pendingExport=null;}super.onDestroy();}
}

