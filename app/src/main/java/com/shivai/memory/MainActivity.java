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
    private static final int BG=0xff080b10, CARD=0xff101b27, BORDER=0xff243749, WHITE=0xfff2f6fc, MUTED=0xffa5b5ca, BLUE=0xff00b8ff;
    private final ExecutorService executor=Executors.newSingleThreadExecutor();
    private Store store;
    private NoteEngine notes;
    private boolean transcriptMode=false;
    private final Set<String> liveNoteKeys=new HashSet<>();
    private LinearLayout root, body, nav, output;
    private TextView title, status, partial, elapsed;
    private Button recordButton;
    private String lang=Models.EN, page="record";
    private volatile boolean running=false, busy=false;
    private boolean destroyed=false;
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
        super.onCreate(saved);store=new Store(this);
        try{notes=new NoteEngine(getAssets().open("notes-model.tsv"));}catch(Exception e){android.util.Log.e("ShivAi","Offline note model unavailable",e);}
        lang=getPreferences(MODE_PRIVATE).getString("lang",Models.EN);
        getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG);
        go("record");
    }
    int dp(float n){ return (int)(n*getResources().getDisplayMetrics().density+.5f); }
    GradientDrawable shape(int color,int border,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));if(border!=0)g.setStroke(dp(1),border);return g;}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setLineSpacing(dp(3),1f);return t;}
    void space(LinearLayout l,int h){l.addView(new View(this),new LinearLayout.LayoutParams(1,dp(h)));}
    Button button(String s,boolean primary,Runnable action){Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextColor(primary?BG:WHITE);b.setTextSize(15);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setMinHeight(dp(48));b.setPadding(dp(14),dp(7),dp(14),dp(7));b.setBackground(shape(primary?BLUE:CARD,primary?0:BORDER,14));b.setOnClickListener(v->action.run());return b;}
    void addButton(LinearLayout parent,Button b){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(50));lp.topMargin=dp(12);parent.addView(b,lp);}
    LinearLayout panel(){LinearLayout c=column();c.setBackground(shape(CARD,BORDER,18));c.setPadding(dp(16),dp(17),dp(16),dp(17));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(14);body.addView(c,lp);return c;}
    void header(String t,String sub){body.addView(text(t,29,WHITE,true));space(body,7);body.addView(text(sub,15,MUTED,false));}
    void go(String p){
        if(busy){if(!"record".equals(p)||!"record".equals(page)) toast("Stop the recording first.");return;}
        page=p;render();
    }
    private void render(){
        root=column();root.setBackgroundColor(BG);
        LinearLayout top=row();top.setPadding(dp(20),dp(12),dp(20),dp(12));
        ImageView brand=new ImageView(this);brand.setImageResource(R.drawable.shivai_logo);brand.setScaleType(ImageView.ScaleType.FIT_CENTER);brand.setContentDescription("ShivAi");
        top.addView(brand,new LinearLayout.LayoutParams(dp(103),dp(65)));
        View fill=new View(this);top.addView(fill,new LinearLayout.LayoutParams(0,1,1));
        TextView offline=text("●  OFFLINE",12,BLUE,true);top.addView(offline);root.addView(top);
        View divider=new View(this);divider.setBackgroundColor(BORDER);root.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);body=column();body.setPadding(dp(20),dp(20),dp(20),dp(24));scroll.addView(body,new ScrollView.LayoutParams(-1,-2));root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        nav=row();nav.setPadding(dp(10),dp(8),dp(10),dp(10));nav.setBackgroundColor(CARD);
        String[] labels={"Record","People","Memories","Settings"},pages={"record","people","memories","settings"};
        for(int i=0;i<labels.length;i++){final String key=pages[i];Button b=button(labels[i],false,()->go(key));b.setTextSize(12);b.setTextColor(page.equals(key)?BLUE:MUTED);b.setBackground(shape(CARD,0,10));nav.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));}
        root.addView(nav);setContentView(root);
        switch(page){case "people":peoplePage();break;case "memories":memoriesPage();break;case "settings":settingsPage();break;default:recordPage();}
    }
    void recordPage(){
        header("Remember conversations","Offline speech, speaker matching and important notes.");
        LinearLayout c=panel();c.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView mark=new ImageView(this);mark.setImageResource(R.drawable.shivai_mark);c.addView(mark,new LinearLayout.LayoutParams(dp(125),dp(65)));
        space(c,8);status=text("Ready to record",19,WHITE,true);status.setGravity(Gravity.CENTER);c.addView(status);
        elapsed=text("00:00",34,BLUE,true);elapsed.setGravity(Gravity.CENTER);c.addView(elapsed);
        space(c,6);partial=text("Speak one person at a time for more reliable speaker matching.",14,MUTED,false);partial.setGravity(Gravity.CENTER);c.addView(partial);
        recordButton=button("Start recording",true,()->{if(busy)stop();else consentRecord();});addButton(c,recordButton);
        LinearLayout language=panel();language.addView(text("Transcription language",16,WHITE,true));
        space(language,7);language.addView(text(lang.equals(Models.HI)?"Hindi (India)":"English (India)",15,MUTED,false));
        addButton(language,button("Change language",false,()->{if(busy)toast("Stop the recording first.");else selectLanguage();}));
        LinearLayout transcript=panel();transcript.addView(text("Live key points",19,WHITE,true));space(transcript,6);transcript.addView(text("Only selected notes appear here. The full transcript is saved separately.",14,MUTED,false));output=column();transcript.addView(output);
        output.addView(text(notes==null?"Note engine unavailable. Full transcripts can still be recorded.":"No key points yet.",14,MUTED,false));
    }
    void selectLanguage(){
        new AlertDialog.Builder(this).setTitle("Transcription language").setSingleChoiceItems(new String[]{"English (India)","Hindi (India)"},lang.equals(Models.HI)?1:0,(d,i)->{
            lang=i==1?Models.HI:Models.EN;getPreferences(MODE_PRIVATE).edit().putString("lang",lang).apply();d.dismiss();render();
        }).setNegativeButton("Cancel",null).show();
    }
    void consentRecord(){
        LinearLayout v=column();v.setPadding(dp(20),dp(10),dp(20),dp(4));
        CheckBox c=new CheckBox(this);c.setText("Everyone agrees to recording and offline transcription.");v.addView(c);
        CheckBox sp=new CheckBox(this);sp.setText("Everyone also agrees to experimental speaker matching.");v.addView(sp);
        TextView h=text("Key points and transcripts stay on this phone. Possible speaker names are marked as unconfirmed. Raw audio is not saved.",14,MUTED,false);v.addView(h);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Before you record").setView(v).setNegativeButton("Cancel",null).setPositiveButton("Start",null).create();
        dialog.setOnShowListener(x->{Button b=dialog.getButton(-1);b.setEnabled(false);c.setOnCheckedChangeListener((z,checked)->b.setEnabled(checked));b.setOnClickListener(z->{dialog.dismiss();withMic(()->begin(null,sp.isChecked()));});});dialog.show();
    }
    void peoplePage(){
        header("People","Register a real voice sample with the person's explicit permission.");
        addButton(body,button("Register a voice",true,this::enrollDialog));
        List<Store.Person> persons=store.people();
        if(persons.isEmpty()){LinearLayout p=panel();p.addView(text("No voices registered",18,WHITE,true));space(p,6);p.addView(text("Record a quiet, single-speaker sample. Future matches will be shown for review.",14,MUTED,false));}
        for(Store.Person person:persons){LinearLayout p=panel();p.addView(text(person.name,20,WHITE,true));p.addView(text(person.samples.size()+" voice sample"+(person.samples.size()==1?"":"s")+" stored on this phone",14,MUTED,false));addButton(p,button("Add another sample",true,()->enrollDialog(person.name)));addButton(p,button("Delete voice profile",false,()->new AlertDialog.Builder(this).setTitle("Delete "+person.name+"?").setMessage("Voice features will be deleted; names in past transcripts remain.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{store.deletePerson(person.id);render();}).show()));}
    }
    void enrollDialog(){enrollDialog("");}
    void enrollDialog(String preferredName){
        LinearLayout v=column();v.setPadding(dp(20),dp(10),dp(20),dp(4));
        EditText name=new EditText(this);name.setHint("Full name");name.setSingleLine();name.setText(preferredName);v.addView(name);
        CheckBox c=new CheckBox(this);c.setText("This person agrees to save their voice features on this phone.");v.addView(c);
        v.addView(text("Speak naturally for about 20 seconds, alone, in a quiet room. Registration stops automatically.",14,MUTED,false));
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Register voice").setView(v).setNegativeButton("Cancel",null).setPositiveButton("Record sample",null).create();
        d.setOnShowListener(x->{Button b=d.getButton(-1);b.setEnabled(false);c.setOnCheckedChangeListener((z,y)->b.setEnabled(y));b.setOnClickListener(z->{String n=name.getText().toString().trim();if(n.isEmpty()||n.length()>80){name.setError("Enter a name (1–80 characters)");return;}d.dismiss();for(Store.Person p:store.people())if(p.name.equalsIgnoreCase(n)){new AlertDialog.Builder(this).setTitle("Add another voice sample?").setMessage("Keep previous samples and add another for "+p.name+". Up to five are retained.").setNegativeButton("Cancel",null).setPositiveButton("Record",(a,w)->withMic(()->begin(p.name,true))).show();return;}withMic(()->begin(n,true));});});d.show();
    }
    void withMic(Runnable action){
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED){action.run();return;}
        permissionAction=action;requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(request==MIC){Runnable a=permissionAction;permissionAction=null;if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED&&a!=null)a.run();else toast("Microphone permission is required.");}}
    void begin(String name,boolean match){
        if(busy)return;
        page="record";live.clear();liveNoteKeys.clear();render();
        enrollName=name;matchEnabled=match;busy=true;running=true;
        final String selected=lang;final boolean useSpk=match;final String requested=name;
        status.setText("Preparing offline models…");partial.setText("First use may take a minute. Keep the app open.");recordButton.setText("Cancel");
        executor.execute(()->capture(selected,requested,useSpk));
    }
    void capture(String selected,String requested,boolean useSpk){
        String error=null; boolean usable=false; List<Store.Line> captured=new ArrayList<>(); SpeakerMath.Average avg=new SpeakerMath.Average();
        Model model=null;SpeakerModel spk=null;Recognizer recognizer=null;AudioRecord mic=null;
        long start=0;
        try {
            File modelPath=Models.unpack(this,selected);
            model=new Model(modelPath.getAbsolutePath());
            if(useSpk){spk=new SpeakerModel(Models.unpack(this,Models.SPK).getAbsolutePath());recognizer=new Recognizer(model,16000f,spk);}else recognizer=new Recognizer(model,16000f);
            if(!running)return;
            int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if(min<=0)throw new IllegalStateException("This microphone does not support 16 kHz audio.");
            mic=new AudioRecord(MediaRecorder.AudioSource.MIC,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,6400));
            if(mic.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException("Cannot initialize microphone.");
            mic.startRecording();if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Microphone access failed.");
            start=SystemClock.elapsedRealtime();final boolean enrollment=requested!=null;
            runOnUiThread(()->{if(destroyed)return;status.setText(enrollment?"Recording "+requested:"Recording");partial.setText("Listening…");recordButton.setText("Stop recording");});
            List<Store.Person> people=useSpk&&requested==null?store.people():Collections.emptyList();
            byte[] buffer=new byte[3200];long previous=0,segmentStart=0;
            while(running){
                int read=mic.read(buffer,0,buffer.length);if(read<0)throw new IllegalStateException("Microphone interrupted.");if(read==0)continue;
                long sec=(SystemClock.elapsedRealtime()-start)/1000;
                if(recognizer.acceptWaveForm(buffer,read)){parseResult(recognizer.getResult(),segmentStart,people,requested,avg,captured);segmentStart=sec;}
                if(sec!=previous){previous=sec;String p="";
                    if(requested==null){p="Listening… selecting key points.";}
                    final String preview=p;final long time=sec;runOnUiThread(()->{if(destroyed)return;elapsed.setText(String.format(Locale.US,"%02d:%02d",time/60,time%60));partial.setText(enrollment?"Speak naturally • 20-second sample":preview.isEmpty()?"Listening…":preview);});
                }
                if(enrollment&&sec>=22)running=false;
                if(sec>=3600)running=false;
            }
            parseResult(recognizer.getFinalResult(),segmentStart,people,requested,avg,captured);usable=true;
        }catch(Throwable e){error=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
        finally{
            if(mic!=null){try{mic.stop();}catch(Exception ignored){}mic.release();}
            if(recognizer!=null)recognizer.close();if(spk!=null)spk.close();if(model!=null)model.close();
            final String problem=error;final boolean completed=usable;final double[] sample=avg.get();
            runOnUiThread(()->finishCapture(selected,requested,captured,completed,sample,problem));
        }
    }
    void parseResult(String json,long sec,List<Store.Person> people,String requested,SpeakerMath.Average avg,List<Store.Line> captured){
        try{
            JSONObject j=new JSONObject(json);String speech=j.optString("text").trim();JSONArray vec=j.optJSONArray("spk");int frames=j.optInt("spk_frames",0);double[] voice=null;
            if(vec!=null&&frames>=50){voice=new double[vec.length()];for(int i=0;i<voice.length;i++)voice[i]=vec.getDouble(i);voice=SpeakerMath.normalize(voice);}
            if(requested!=null){if(voice!=null)avg.add(voice,frames);return;}
            if(speech.isEmpty())return;
            String candidate=null,kind=null;
            // Prefer independently matched registered voices over the name heuristic.
            if(voice!=null&&frames>=100){double best=-1,second=-1;String probable=null;for(Store.Person p:people){double score=p.match(voice);if(score>best){second=best;best=score;probable=p.name;}else if(score>second)second=score;}int tier=SpeakerMath.tier(best,second,frames);if(tier>0){candidate=probable;kind=tier==2?"high":"medium";}}
            if(candidate==null){Matcher self=SELF.matcher(speech);if(self.find()){candidate=self.group(1).replaceAll("(?iu)\\s+(?:and|is|hai|है)$","").trim();kind="intro";}}
            Store.Line line=new Store.Line(0,sec,speech,"Unknown speaker",candidate,kind);captured.add(line);
            final NoteEngine.Note point=notes==null?null:notes.note(0,sec,speech);
            runOnUiThread(()->{if(destroyed)return;live.add(line);if(point!=null){
                String key=line.displayName()+"|"+point.text.toLowerCase(Locale.ROOT);
                if(liveNoteKeys.add(key)){if(liveNoteKeys.size()==1)output.removeAllViews();renderNote(output,line,point,false);}
            }});
        }catch(Exception e){android.util.Log.w("ShivAi","Speech result parse skipped",e);}
    }
    void stop(){if(!busy)return;running=false;status.setText("Finishing…");recordButton.setEnabled(false);}
    void finishCapture(String selected,String name,List<Store.Line> lines,boolean completed,double[] sample,String problem){
        busy=false;running=false;if(destroyed)return;
        if(name!=null){if(completed&&sample!=null){try{store.savePerson(name,sample);toast("Voice profile saved on this phone.");}catch(Exception e){toast("Could not save sample.");}}else if(problem==null)toast("Sample too short or cancelled. Speak more clearly for about 20 seconds.");page="people";render();}
        else{if(!lines.isEmpty()){long id=store.save(selected,lines);page="memories";transcriptMode=false;showMemory(id);}else{live.clear();page="record";render();if(problem==null)toast("No speech detected; nothing was saved.");}}
        if(problem!=null)new AlertDialog.Builder(this).setTitle("Recording could not finish").setMessage(problem+"\nTry a quiet room, close other recording apps, and make sure free storage is available.").setPositiveButton("OK",null).show();
    }
    void renderLine(LinearLayout parent,Store.Line line,boolean editable){
        space(parent,10);LinearLayout r=column();r.setPadding(dp(12),dp(12),dp(12),dp(12));r.setBackground(shape(BG,BORDER,12));
        r.addView(text(line.displayName()+"  ·  "+String.format(Locale.US,"%02d:%02d",line.seconds/60,line.seconds%60),15,BLUE,true));
        space(r,5);r.addView(text(line.text,16,WHITE,false));
        if(line.hasCandidate()){space(r,5);r.addView(text(line.identityNote(),14,MUTED,false));}
        if(editable)addButton(r,button(line.candidate!=null?"Review / confirm speaker":"Edit speaker name",false,()->editLine(line)));parent.addView(r);
    }
    void renderNote(LinearLayout parent,Store.Line line,NoteEngine.Note note,boolean editable){
        space(parent,10);LinearLayout r=column();r.setPadding(dp(12),dp(12),dp(12),dp(12));r.setBackground(shape(BG,BORDER,12));
        r.addView(text(note.category+(note.timing?"  ·  Timing mentioned":""),14,BLUE,true));
        space(r,6);r.addView(text(note.text,17,WHITE,true));
        space(r,7);r.addView(text(line.displayName()+"  ·  "+String.format(Locale.US,"%02d:%02d",note.seconds/60,note.seconds%60),14,WHITE,false));
        if(line.hasCandidate()){space(r,4);r.addView(text(line.identityNote(),14,MUTED,false));}
        if(editable)addButton(r,button(line.hasCandidate()?"Review speaker":"Edit speaker",false,()->editLine(line)));
        parent.addView(r);
    }
    void editLine(Store.Line l){
        EditText n=new EditText(this);n.setSingleLine();n.setText(l.candidate!=null?l.candidate:l.name);
        new AlertDialog.Builder(this).setTitle("Confirm speaker").setMessage("Only assign a name if you know who spoke.").setView(n).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{String value=n.getText().toString().trim();if(!value.isEmpty()&&value.length()<=80){store.rename(l.id,value);showMemory(openMemory);}}).show();
    }
    long openMemory;
    void memoriesPage(){
        header("Memories","Search and review saved conversations.");
        EditText query=new EditText(this);query.setTextColor(WHITE);query.setHintTextColor(MUTED);query.setHint("Search by name or words");query.setSingleLine();space(body,15);body.addView(query);
        addButton(body,button("Search",true,()->showMemoryList(query.getText().toString())));
        renderMemoryRows(body,store.memories(""));
    }
    void showMemoryList(String q){render();body.removeAllViews();header("Search results",q.isEmpty()?"All conversations":q);addButton(body,button("Back to memories",false,this::render));renderMemoryRows(body,store.memories(q));}
    void renderMemoryRows(LinearLayout parent,List<Store.Memory> memories){
        if(memories.isEmpty()){LinearLayout c=panel();c.addView(text("No conversations found",16,MUTED,false));}
        for(Store.Memory m:memories){LinearLayout c=panel();c.addView(text(dateFormat.format(new Date(m.date)),17,WHITE,true));space(c,5);c.addView(text(m.count+" transcript segments • "+(Models.HI.equals(m.language)?"Hindi":"English"),14,MUTED,false));addButton(c,button("Open conversation",false,()->{transcriptMode=false;showMemory(m.id);}));}
    }
    void showMemory(long id){
        openMemory=id;page="memories";render();body.removeAllViews();
        header(transcriptMode?"Full transcript":"Conversation notes",transcriptMode?"The original recognized words, with speaker labels.":"Locally selected key points, possible actions and decisions.");
        addButton(body,button("Back to memories",false,this::render));
        LinearLayout tabs=row();space(body,12);
        Button key=button("Key points",!transcriptMode,()->{transcriptMode=false;showMemory(id);});
        Button raw=button("Full transcript",transcriptMode,()->{transcriptMode=true;showMemory(id);});
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,dp(48),1);left.rightMargin=dp(6);tabs.addView(key,left);tabs.addView(raw,new LinearLayout.LayoutParams(0,dp(48),1));body.addView(tabs);
        List<Store.Line> lines=store.lines(id);LinearLayout c=panel();
        if(transcriptMode){for(Store.Line l:lines)renderLine(c,l,true);}
        else if(notes==null)c.addView(text("The note model could not load. Open the full transcript to review.",15,MUTED,false));
        else{
            List<NoteEngine.Note> extracted=new ArrayList<>();Map<Long,Store.Line> sources=new HashMap<>();Set<String> duplicates=new HashSet<>();
            for(Store.Line l:lines){sources.put(l.id,l);NoteEngine.Note n=notes.note(l.id,l.seconds,l.text);if(n!=null&&duplicates.add(l.displayName()+"|"+n.text.toLowerCase(Locale.ROOT)))extracted.add(n);}
            List<NoteEngine.Note> selected=NoteEngine.select(extracted);
            if(selected.isEmpty()){c.addView(text("No clear key points found. Review the full transcript to make sure nothing important was missed.",15,MUTED,false));}
            else {c.addView(text(selected.size()+" selected key point"+(selected.size()==1?"":"s"),19,WHITE,true));space(c,5);c.addView(text("AI-selected excerpts may omit details. Check the full transcript before acting.",14,MUTED,false));for(NoteEngine.Note n:selected)renderNote(c,sources.get(n.lineId),n,true);}
        }
        addButton(body,button("Delete conversation",false,()->new AlertDialog.Builder(this).setTitle("Delete this conversation?").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{store.deleteMemory(id);render();}).show()));
    }
    void settingsPage(){
        header("Settings","Privacy, language and device compatibility.");
        LinearLayout c=panel();c.addView(text("Offline speech engine",19,WHITE,true));space(c,7);c.addView(text("Small Vosk models for Indian English and Hindi. Models are included in the APK and extracted only when needed.",14,MUTED,false));addButton(c,button("Select language",false,this::selectLanguage));
        LinearLayout intelligence=panel();intelligence.addView(text("Local note intelligence",19,WHITE,true));space(intelligence,7);intelligence.addView(text(notes==null?"Note classifier unavailable.":"A compact bilingual classifier selects important excerpts, possible decisions and tasks. The full transcript stays accessible. This is extractive, not a generative LLM.",14,MUTED,false));
        LinearLayout p=panel();p.addView(text("Private by design",19,WHITE,true));space(p,7);p.addView(text("No internet permission. Transcripts and consenting voice profiles remain in app-private storage. No accounts, paid AI calls, or microphone recording in the background.",14,MUTED,false));
        LinearLayout a=panel();a.addView(text("Device compatibility",19,WHITE,true));space(a,7);a.addView(text("Android 6+ targeted. At least 2 GB RAM recommended; performance varies. Speaker matching is experimental. Overlapping voices and Hindi-English code-switching may reduce accuracy.",14,MUTED,false));
        addButton(body,button("Delete all local data",false,()->new AlertDialog.Builder(this).setTitle("Delete all conversations and people?").setMessage("This cannot be undone.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{for(Store.Memory m:store.memories(""))store.deleteMemory(m.id);for(Store.Person person:store.people())store.deletePerson(person.id);live.clear();render();}).show()));
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    @Override protected void onPause(){super.onPause();if(busy)running=false;}
    @Override protected void onDestroy(){destroyed=true;running=false;executor.shutdown();super.onDestroy();}
}
