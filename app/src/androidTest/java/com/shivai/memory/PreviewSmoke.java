package com.shivai.memory;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.view.View;
import java.util.concurrent.atomic.AtomicReference;
import android.os.Bundle;
import android.util.Log;
import org.vosk.Model;
import org.vosk.Recognizer;
import java.io.File;
import java.io.FileOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Locale;
import org.json.JSONObject;
import java.util.Arrays;
import java.util.List;

/** Runs only in the CI test APK against a freshly installed preview. */
public final class PreviewSmoke extends Instrumentation {
    private static final String REFERENCE="My name is Rahul. I will send the report on Monday.";
    private byte[] fixture(String name)throws java.io.IOException{
        try(InputStream in=getContext().getAssets().open(name);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buffer=new byte[4096];int n;
            while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
            return out.toByteArray();
        }
    }
    private String voskFixture(Recognizer recognizer,byte[] sample)throws Exception{
        recognizer.reset();StringBuilder output=new StringBuilder();
        for(int start=0;start<sample.length;start+=3200){
            byte[] chunk=Arrays.copyOfRange(sample,start,Math.min(sample.length,start+3200));
            if(recognizer.acceptWaveForm(chunk,chunk.length))output.append(new JSONObject(recognizer.getResult()).optString("text")).append(" ");
        }
        return output.append(new JSONObject(recognizer.getFinalResult()).optString("text")).toString().trim();
    }
    private boolean fixtureNameSupported;
    private String checkedFixture(Context ctx,LiveChecker live,String name,byte[] audio)throws Exception{
        File pcm=new File(ctx.getCacheDir(),name);
        try{
            AudioVault.write(pcm,audio);
            SpeechSegments.Segment clip=new SpeechSegments.Segment(pcm,0,"",null,0,0,0,0);
            long start=android.os.SystemClock.elapsedRealtime();
            require(live.offer(clip),"Checker did not accept fixture");
            while(!clip.liveDone&&android.os.SystemClock.elapsedRealtime()-start<120000)android.os.SystemClock.sleep(100);
            require(clip.liveDone,"Checking did not complete before QA deadline");
            require(clip.liveError==null,"Checking error: "+clip.liveError);
            String result=clip.liveText==null?"":clip.liveText;
            fixtureNameSupported=clip.nameSupported;
            Log.i("ShivAiSmoke","Checked "+name+" synthetic text="+result+" elapsed_ms="+(android.os.SystemClock.elapsedRealtime()-start));
            return result;
        }finally{pcm.delete();}
    }
    private static int[] errors(String reference,String heard){
        String[] ref=reference.split(" ");List<String> h=SoundKey.words(heard);int[] out=new int[3];out[2]=ref.length;
        for(int mode=0;mode<2;mode++){
            int[] d=new int[h.size()+1];for(int j=0;j<d.length;j++)d[j]=j;
            for(int i=1;i<=ref.length;i++){
                int p=d[0];d[0]=i;
                for(int j=1;j<=h.size();j++){
                    boolean same=false;for(String option:ref[i-1].split("/"))if(option.equals(h.get(j-1))||mode==1&&SoundKey.close(option,h.get(j-1)))same=true;
                    int old=d[j];d[j]=Math.min(Math.min(d[j]+1,d[j-1]+1),p+(same?0:1));p=old;
                }
            }
            out[mode]=d[h.size()];
        }
        return out;
    }
    private static long memoryMb(){android.os.Debug.MemoryInfo m=new android.os.Debug.MemoryInfo();android.os.Debug.getMemoryInfo(m);return m.getTotalPss()/1024;}
    /** Real Indian speakers, all through the Hinglish setting, plus English through its own.
     * The bounds catch a broken model; they are not the release targets. */
    private void checkRealSpeech(Context ctx)throws Exception{
        String[] rows=new String(fixture("real-speech/references.tsv"),java.nio.charset.StandardCharsets.UTF_8).split("\n");
        for(String setting:new String[]{Models.MIX,Models.HI,Models.EN}){
            LiveChecker live=new LiveChecker(ctx,setting,java.util.Collections.<String>emptyList());
            try{
                java.util.Map<String,int[]> totals=new java.util.TreeMap<>();long audio=0,spent=0;
                for(String row:rows){
                    String[] f=row.split("\t",-1);if(f.length!=3||Models.EN.equals(setting)&&!"en".equals(f[0])||Models.HI.equals(setting)&&!"hi".equals(f[0]))continue;
                    byte[] clip=fixture("real-speech/"+f[1]+".pcm");long t=android.os.SystemClock.elapsedRealtime();
                    int[] e=errors(f[2],checkedFixture(ctx,live,"real-"+f[1]+".pcm",clip));
                    if(!totals.isEmpty()){spent+=android.os.SystemClock.elapsedRealtime()-t;audio+=clip.length/32;}
                    int[] sum=totals.get(f[0]);if(sum==null)totals.put(f[0],sum=new int[3]);for(int k=0;k<3;k++)sum[k]+=e[k];
                }
                for(java.util.Map.Entry<String,int[]> e:totals.entrySet()){
                    int[] v=e.getValue();double strict=100.0*v[0]/v[2],sound=100.0*v[1]/v[2];
                    Log.i("ShivAiSmoke","REAL SPEECH setting="+setting+" speech="+e.getKey()+String.format(Locale.US," WER=%.1f%% by_sound=%.1f%% words=%d",strict,sound,v[2]));
                    require(sound<("hinglish".equals(e.getKey())?60:45),"real "+e.getKey()+" speech is recognised");
                }
                Log.i("ShivAiSmoke","REAL SPEECH setting="+setting+" WER=n/a time="+String.format(Locale.US,"%.2f",(double)spent/audio)+"x of audio, memory_mb="+memoryMb());
            }finally{live.seal();require(live.await(70000),"Checker did not exit after sealing");}
        }
    }
    /** A mixed conversation through the app's own cutting, live draft and checking. */
    private void checkMeeting(Context ctx)throws Exception{
        String[] rows=new String(fixture("real-speech/references.tsv"),java.nio.charset.StandardCharsets.UTF_8).split("\n");
        ByteArrayOutputStream talk=new ByteArrayOutputStream();StringBuilder reference=new StringBuilder();int used=0;
        for(String row:rows){String[] f=row.split("\t",-1);if(f.length!=3||!"hi".equals(f[0])||used==5)continue;used++;talk.write(fixture("real-speech/"+f[1]+".pcm"));talk.write(new byte[16000]);reference.append(reference.length()>0?" ":"").append(f[2]);}
        byte[] pcm=talk.toByteArray();File dir=new File(ctx.getCacheDir(),"qa-meeting");Models.remove(dir);
        Model model=new Model(Models.unpack(ctx,Models.HI).getAbsolutePath());Recognizer recognizer=new Recognizer(model,16000f);
        LiveChecker live=new LiveChecker(ctx,Models.MIX,java.util.Collections.<String>emptyList());
        try(SpeechSegments segments=new SpeechSegments(dir,TranscriptPolicy.ACCURATE);LocalVoice voice=new LocalVoice(ctx,true)){
            recognizer.setWords(true);PauseCutter cutter=new PauseCutter();List<String> drafts=new java.util.ArrayList<>();long held=0;
            for(int at=0;at<pcm.length;at+=3200){
                byte[] b=Arrays.copyOfRange(pcm,at,Math.min(pcm.length,at+3200));segments.append(b,b.length);voice.append(b,b.length);held+=b.length;
                if(recognizer.acceptWaveForm(b,b.length))drafts.add(recognizer.getResult());
                int cut=cutter.add(b,b.length);if(cut<0&&at+3200<pcm.length)continue;
                if(cut<0)cut=Integer.MAX_VALUE;cut=(int)Math.min(cut,held);
                drafts.add(recognizer.getFinalResult());recognizer.reset();int before=segments.items.size();
                segments.finish(SpeechSegments.merge(drafts),(at-held)/32000,voice.finish(),cut);drafts.clear();cutter.cut(cut);held-=cut;
                if(segments.items.size()>before)require(live.offer(segments.items.get(before)),"passage queued for checking");
            }
            long end=android.os.SystemClock.elapsedRealtime()+180000;StringBuilder checked=new StringBuilder(),draft=new StringBuilder();int done=0;
            for(SpeechSegments.Segment s:segments.items){
                while(!s.liveDone&&android.os.SystemClock.elapsedRealtime()<end)android.os.SystemClock.sleep(50);
                require(s.liveDone&&s.liveError==null,"passage checked: "+s.liveError);if(s.liveText!=null)done++;
                checked.append(SpeechSegments.currentText(s)).append(' ');draft.append(s.fastText).append(' ');
            }
            require(segments.items.size()>=4&&done>=segments.items.size()-2,"meeting passages "+done+"/"+segments.items.size());
            int[] a=errors(reference.toString(),checked.toString()),b=errors(reference.toString(),draft.toString());
            Log.i("ShivAiSmoke",String.format(Locale.US,"MEETING passages=%d checked=%d draft_WER=%.1f%% checked_WER=%.1f%% by_sound=%.1f%%",segments.items.size(),done,100.0*b[0]/b[2],100.0*a[0]/a[2],100.0*a[1]/a[2]));
            require(a[1]<b[1],"checking improves the live draft");
        }finally{live.seal();live.await(70000);recognizer.close();model.close();}
    }
    /** "-e shivai_mode online" runs the online flow test instead (CI, with the Firebase emulators). */
    private boolean online;
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        online=arguments!=null&&"online".equals(arguments.getString("shivai_mode"));
        start();
    }

    private void require(boolean pass, String message) {
        if (!pass) throw new AssertionError(message);
    }

    /** Exercise navigation and UI wiring on the exact installed APK. */
    private void checkNavigation(Context ctx)throws Throwable{
        Activity activity=startActivitySync(new Intent(ctx,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("shivai_test_skip_login",true));
        AtomicReference<Throwable> error=new AtomicReference<>();
        try{
            android.os.SystemClock.sleep(300);
            runOnMainSync(()->{
                try{
                    require(activity.findViewById(R.id.recorder_start)!=null,"recorder button wired");
                    Constellation stars=activity.findViewById(R.id.record_constellation);
                    require(stars!=null&&stars.getWidth()>0&&stars.getHeight()>0,"constellation rendered");
                    View stage=(View)stars.getParent();
                    require(stars.getWidth()==stage.getWidth()&&stars.getHeight()==stage.getHeight(),"stars fill the entire recorder window");
                    stars.scatter(true);require(stars.isRecordingTarget(),"recording scatter effect activated");
                    stars.scatter(false);require(!stars.isRecordingTarget(),"recording scatter effect reset");
                    click(activity,R.id.nav_people);
                    require(activity.findViewById(R.id.people_register)!=null,"people registration control");
                    require(activity.findViewById(R.id.people_import)!=null,"profile import control");
                    click(activity,R.id.nav_memories);
                    require(activity.findViewById(R.id.memory_search)!=null,"memory search control");
                    click(activity,R.id.nav_settings);
                    require(activity.findViewById(R.id.settings_language)!=null,"language control");
                    click(activity,R.id.nav_record);
                    require(activity.findViewById(R.id.recorder_start)!=null,"record navigation returns home");
                }catch(Throwable t){error.set(t);}
            });
            if(error.get()!=null)throw error.get();
        }finally{runOnMainSync(activity::finish);}
    }
    /** The display must stay on for the whole capture and be released after it. */
    private void checkCaptureKeepsScreenOn(Context ctx)throws Throwable{
        MainActivity activity=(MainActivity)startActivitySync(new Intent(ctx,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("shivai_test_skip_login",true));
        final int flag=android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        try{
            require(ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED,"microphone permission granted for QA");
            final boolean[] held={false};
            runOnMainSync(()->{activity.begin(null,false);held[0]=(activity.getWindow().getAttributes().flags&flag)!=0;});
            require(held[0],"screen kept on while recording");
            android.os.SystemClock.sleep(6000);
            if(activity.captureActive()){
                require(RecordingService.active(),"recording service running");
                ctx.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                android.os.SystemClock.sleep(5000);
                require(activity.captureActive()&&RecordingService.active(),"recording continues in the background");
                Log.i("ShivAiSmoke","BACKGROUND_RECORDING_PASS");
            }else Log.w("ShivAiSmoke","BACKGROUND_RECORDING_SKIPPED: emulator microphone unavailable");
            runOnMainSync(activity::stop);
            long end=android.os.SystemClock.elapsedRealtime()+120000;
            while(activity.captureActive()&&android.os.SystemClock.elapsedRealtime()<end)android.os.SystemClock.sleep(200);
            require(!activity.captureActive(),"recording finishes after Stop");
            android.os.SystemClock.sleep(1000);
            require(!RecordingService.active(),"recording service stops with the recording");
        }finally{runOnMainSync(activity::finish);}
    }
    private void click(Activity activity,int id){
        View view=activity.findViewById(id);
        require(view!=null&&view.isEnabled()&&view.performClick(),"navigation control "+id);
    }
    private void checkMigration(Store store){
        // Isolated in-memory database at the older schema; no real profiles.
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            db.execSQL("CREATE TABLE people(id INTEGER PRIMARY KEY,name TEXT UNIQUE NOT NULL,vector TEXT NOT NULL)");
            db.execSQL("CREATE TABLE lines(id INTEGER PRIMARY KEY,memory_id INTEGER,seconds INTEGER,text TEXT,name TEXT,candidate TEXT,candidate_kind TEXT)");
            db.execSQL("CREATE TABLE memories(id INTEGER PRIMARY KEY,date INTEGER,language TEXT,engine TEXT)");
            db.execSQL("INSERT INTO people VALUES (7,'Migration fixture','[]')");
            db.execSQL("INSERT INTO memories VALUES (9,1,'en-in','vosk')");
            db.execSQL("INSERT INTO lines VALUES (10,9,0,'Original text','Confirmed speaker',NULL,NULL)");
            store.onUpgrade(db,5,9);
            try(Cursor c=db.rawQuery("SELECT id,name,source FROM people",null)){
                require(c.moveToFirst()&&c.getLong(0)==7&&"local".equals(c.getString(2)),"old profile preserved");
            }
            try(Cursor c=db.rawQuery("SELECT text,edited,segment_index FROM lines",null)){
                require(c.moveToFirst()&&"Original text".equals(c.getString(0))&&c.getInt(1)==1&&c.getInt(2)==-1,"old confirmed transcript preserved");
            }
            try(Cursor c=db.rawQuery("SELECT state FROM memories",null)){require(c.moveToFirst()&&"complete".equals(c.getString(0)),"old memory preserved");}
        }
    }
    /** Back up, wipe everything, restore, and restore again: nothing lost, nothing doubled. */
    private void checkBackupWipeRestore(Store store)throws Exception{
        store.save("en-in","vosk",Arrays.asList(new Store.Line(0,0,"Backup fixture one","Unknown speaker",null,null),new Store.Line(0,4,"Backup fixture two","Riya",null,null)));
        store.save("en-in","vosk",Arrays.asList(new Store.Line(0,0,"Different words here","Unknown speaker",null,null),new Store.Line(0,4,"Also different","Unknown speaker",null,null)));
        double[] v=new double[512];v[3]=1;long person=store.savePerson("Backup person",v);
        store.saveEncounter("EVTFIXT1",1,2,1000,2000,"uid-fixture","Met person","Founder","Acme");
        byte[] sealed=BackupFile.seal(store.backup(person),"correct horse battery".toCharArray());
        store.wipeAll();
        require(store.memories("").isEmpty()&&store.people().isEmpty()&&store.encounters("").isEmpty(),"delete all leaves no conversations, voices or event history");
        long[] added=store.restore(BackupFile.open(BackupFile.read(new java.io.ByteArrayInputStream(sealed)),"correct horse battery".toCharArray()));
        require(added[0]==1&&added[1]==2,"restore brings back both conversations and the voice profile");
        require(store.memories("Backup fixture").size()==1&&store.memories("Also different").size()==1,"restored words are searchable");
        long[] again=store.restore(BackupFile.open(BackupFile.read(new java.io.ByteArrayInputStream(sealed)),"correct horse battery".toCharArray()));
        require(again[0]==0&&again[1]==0,"restoring the same backup twice adds nothing");
        store.wipeAll();
        Log.i("ShivAiSmoke","Backup, wipe and restore verified");
    }
    /** Same introduction clips, now with an event's attendee list, as the app passes it
     * (registered voices and people met recently). Reported only; the gate above is unchanged. */
    private void checkNamesWithAttendees(Context ctx)throws Exception{
        java.util.List<String> attendees=java.util.Arrays.asList("Rahul Priya Arjun Rohan Neha Aditi Vikram Sameer Anil Deepa Gaurav Isha Jatin Kavita Lalit Manish Nisha Om Pooja Rakesh Sunita Tarun Uma Varun Yogesh Zoya Harish Komal Bhavesh Divya".split(" "));
        LiveChecker live=new LiveChecker(ctx,Models.EN,attendees);int names=0,right=0,wrong=0;
        try{
            for(String corpus:new String[]{"speech-benchmark","speech-held-out"}){
                for(String row:new String(fixture(corpus+"/references.tsv"),java.nio.charset.StandardCharsets.UTF_8).split("\n")){
                    String[] f=row.split("\t",-1);if(f.length!=3||f[1].isEmpty())continue;
                    byte[] clip;try{clip=fixture(corpus+"/"+f[0]+".pcm");}catch(java.io.IOException absent){continue;}
                    NameDetector.Intro found=NameDetector.find(checkedFixture(ctx,live,"listed-"+f[0]+".pcm",clip));names++;
                    if(found!=null&&f[1].equalsIgnoreCase(found.name))right++;else if(found!=null)wrong++;
                }
            }
        }finally{live.seal();require(live.await(70000),"Checker did not exit after sealing");}
        Log.i("ShivAiSmoke","Benchmark with attendee list names="+right+"/"+names+" wrong_names="+wrong);
    }
    @Override public void onStart() {
        if(online){Bundle r=new Bundle();OnlineFlow f=new OnlineFlow(this);boolean pass=f.runAll();r.putString("stream",f.verdict()+"\n");finish(pass?0:1,r);return;}
        Bundle result = new Bundle();
        try {
            Context ctx = getTargetContext();
            checkNavigation(ctx);
            checkCaptureKeepsScreenOn(ctx);
            try (Store store = new Store(ctx)) {
                checkMigration(store);
                checkBackupWipeRestore(store);
                long memory = store.save("en-in", "vosk", Arrays.asList(
                    new Store.Line(0, 0, "We will meet Monday", "Unknown speaker", "Riya", "high"),
                    new Store.Line(0, 3, "Send the report", "Unknown speaker", "Riya", "high")));
                require(store.lines(memory).size() == 2, "memory insert");
                store.confirmMatches(memory, "Riya");
                require("Riya".equals(store.lines(memory).get(1).name), "group confirmation");
                Store.Line line = store.lines(memory).get(0);
                store.correct(line, "We will meet Tuesday", "Riya", false);
                require("We will meet Tuesday".equals(store.lines(memory).get(0).text), "corrected passage");
                require(!store.memories("Tuesday").isEmpty(), "search corrected passage");
                require(store.memories("%").isEmpty()&&store.memories("_").isEmpty(),"search treats wildcards as plain text");
                long mixed=store.save(Models.MIX,"team",Arrays.asList(new Store.Line(0,0,"डिजाइन वेंडर को भेज दो","Unknown speaker",null,null)));
                boolean crossFound=false,stray=false;for(Store.Memory m:store.memories("design vendor"))crossFound|=m.id==mixed;for(Store.Memory m:store.memories("budget"))stray|=m.id==mixed;
                require(crossFound&&!stray,"search finds English words written in Hindi script, and nothing else");
                store.deleteMemory(mixed);
                store.deleteMemory(memory);
                Store.Line checked=new Store.Line(0,0,"The report is ready","Unknown speaker",null,null);
                checked.segment=0;checked.originalText="the report ready";
                long saved=store.save("en-in","mixed",Arrays.asList(checked));
                require("the report ready".equals(store.lines(saved).get(0).originalText),"original retained on first save");
                Store.Line secondCheck=new Store.Line(0,0,"The report is ready.","Unknown speaker",null,null);
                secondCheck.segment=0;secondCheck.originalText="different draft";
                require(store.applyRefinement(saved,"whisper",Arrays.asList(secondCheck)),"second refinement");
                require("the report ready".equals(store.lines(saved).get(0).originalText),"first original retained across checks");
                store.deleteMemory(saved);
                require(store.lines(memory).isEmpty(), "delete conversation");
                double[] a=new double[512],b=new double[512];a[0]=1;b[1]=1;
                long p1=store.savePerson("Same name",a),p2=store.savePerson("Same name",b);
                require(p1!=p2,"same-name profiles are distinct");
                store.savePerson("Same name",p1,a);
                for(Store.Person person:store.people())if(person.id==p1||person.id==p2)
                    require(person.samples.size()==(person.id==p1?2:1),"sample added only to selected profile");
                byte[] key=ProfileTransfer.newKey();
                byte[] file=ProfileTransfer.seal("Same name",Arrays.asList(a,b),key);
                ProfileTransfer.Profile imported=ProfileTransfer.open(file,key);
                long shared=store.importProfile(imported);
                require(shared!=p1&&shared!=p2,"shared profile creates a distinct ID");
                boolean found=false;
                for(Store.Person person:store.people())if(person.id==shared){
                    found=true;
                    require("shared".equals(person.source)&&person.samples.size()==2,"shared profile provenance and samples");
                    require(SpeakerMath.cosine(person.samples.get(0),a)>.999,"imported voice vector");
                }
                require(found,"shared profile is readable");
                store.deletePerson(shared);
                Arrays.fill(key,(byte)0);
                store.deletePerson(p1);store.deletePerson(p2);
                Store.Line first=new Store.Line(0,0,"We will meet Monday","Unknown speaker","Same name","high");first.segment=0;first.key="person:1";
                Store.Line second=new Store.Line(0,1,"The report is ready","Unknown speaker","Same name","high");second.segment=1;second.key="person:2";
                long draft=store.saveWithState("en-in","vosk",Arrays.asList(first,second),"recording");
                store.recoverInterrupted();
                require(store.memories("").stream().anyMatch(m->m.id==draft&&"interrupted".equals(m.state)),"interrupted session recovered");
                store.confirmMatches(draft,"Same name","person:1");
                require("Unknown speaker".equals(store.lines(draft).get(1).name),"group confirmation uses profile key");
                Store.Line u1=new Store.Line(0,2,"First passage","Unknown speaker",null,null);u1.segment=2;u1.key="unknown:1";
                Store.Line u2=new Store.Line(0,3,"Second passage","Unknown speaker",null,null);u2.segment=3;u2.key="unknown:1";
                Store.Line u3=new Store.Line(0,4,"Other passage","Unknown speaker",null,null);u3.segment=4;u3.key="unknown:2";
                long reviewMemory=store.save("en-in","vosk",Arrays.asList(u1,u2,u3));
                List<Store.Line> reviewRows=store.lines(reviewMemory);
                List<SpeakerReview.Passage> reviewed=Arrays.asList(Store.reviewPassage(reviewRows.get(0)),Store.reviewPassage(reviewRows.get(1)));
                Store.Line changed=new Store.Line(0,3,"Second passage changed","Unknown speaker",null,null);changed.segment=3;changed.key="unknown:1";
                store.applyRefinement(reviewMemory,"mixed",Arrays.asList(changed));
                require(!store.confirmReviewedGroup(reviewMemory,"unknown:1",reviewed,"Test speaker"),"stale group cannot overwrite refined text");
                require("Unknown speaker".equals(store.lines(reviewMemory).get(0).name),"stale group is atomic");
                reviewRows=store.lines(reviewMemory);
                reviewed=Arrays.asList(Store.reviewPassage(reviewRows.get(0)),Store.reviewPassage(reviewRows.get(1)));
                require(store.confirmReviewedGroup(reviewMemory,"unknown:1",reviewed,"Test speaker"),"explicit current group confirms reviewed rows");
                require("Test speaker".equals(store.lines(reviewMemory).get(0).name)&&"Unknown speaker".equals(store.lines(reviewMemory).get(2).name),"unreviewed group unchanged");
                store.deleteMemory(reviewMemory);
                // Three hours of eight-second passages: first save, a full update, then a small one.
                List<Store.Line> meeting=new java.util.ArrayList<>();
                for(int i=0;i<1350;i++){Store.Line p=new Store.Line(0,i*8,"Long meeting passage number "+i+" about the delivery plan","Unknown speaker",null,null);p.segment=i;meeting.add(p);}
                long t0=android.os.SystemClock.elapsedRealtime();long longMemory=store.saveWithState("en-in","vosk",meeting,"recording");
                long t1=android.os.SystemClock.elapsedRealtime();for(Store.Line p:meeting)p.text+=" checked";
                require(store.applyRefinement(longMemory,"mixed",meeting),"long meeting update");
                long t2=android.os.SystemClock.elapsedRealtime();store.applyRefinement(longMemory,"mixed",meeting.subList(1340,1350));
                long t3=android.os.SystemClock.elapsedRealtime();List<Store.Line> longRows=store.lines(longMemory);long t4=android.os.SystemClock.elapsedRealtime();
                require(longRows.size()==1350&&longRows.get(700).text.endsWith("700 about the delivery plan checked"),"long meeting intact");
                Log.i("ShivAiSmoke","Three-hour storage WER=n/a save_ms="+(t1-t0)+" update_all_ms="+(t2-t1)+" update_ten_ms="+(t3-t2)+" read_ms="+(t4-t3));
                store.deleteMemory(longMemory);
                double[] saved1=new double[512];saved1[3]=1;long original=store.savePerson("Backup fixture",saved1);
                Store.Line kept=new Store.Line(0,4,"Backup passage","Unknown speaker","Backup fixture","high");kept.segment=0;kept.key="person:"+original;
                long keptMemory=store.save("en-in","vosk",Arrays.asList(kept));
                BackupFile.Data copy=store.backup(original);
                long[] nothing=store.restore(copy);require(nothing[0]==0&&nothing[1]==0,"restoring twice adds nothing");
                store.deleteMemory(keptMemory);store.deletePerson(original);
                long[] added=store.restore(copy);require(added[0]==1&&added[1]>=1&&added[2]>0,"backup restores what was deleted");
                Store.Memory returned=store.memories("Backup passage").get(0);
                require(("person:"+added[2]).equals(store.lines(returned.id).get(0).key),"restored passage points to the restored voice");
                store.deleteMemory(returned.id);store.deletePerson(added[2]);
                store.correct(store.lines(draft).get(0),"We will meet Tuesday","Same name",false);
                Store.Line corrected1=new Store.Line(0,0,"We will meet Friday","Unknown speaker",null,null);corrected1.segment=0;
                Store.Line corrected2=new Store.Line(0,1,"The report is now ready","Unknown speaker",null,null);corrected2.segment=1;corrected2.reviewText="The report is not ready";
                require(store.applyRefinement(draft,"mixed",Arrays.asList(corrected1,corrected2)),"refinement in-place");
                require(store.lines(draft).size()==2,"no duplicate conversation passages");
                require("We will meet Tuesday".equals(store.lines(draft).get(0).text),"manual edit not overwritten");
                require("The report is ready".equals(store.lines(draft).get(1).originalText),"original text retained");
                require("The report is not ready".equals(store.lines(draft).get(1).reviewText),"alternative retained");
                store.deleteMemory(draft);
                require(!store.applyRefinement(draft,"whisper",Arrays.asList(corrected1)),"deleted memory not recreated");

            }
            byte[] silence = new byte[64000];
            byte[] sample=fixture("english-fixture.pcm");
            byte[] reference=fixture("english-reference.pcm");
            require(reference.length>32000,"Reference speech asset present");
            require(sample.length > 32000, "English speech fixture");
            if(!Models.available(ctx,Models.HI)){
                require(!Models.available(ctx,Models.HI),"compact pack absent before installation");
                try(InputStream pack=getContext().getAssets().open("hi-in.zip")){Models.installHindi(ctx,pack);}
                require(Models.available(ctx,Models.HI),"verified Hindi import activates model");
            }
            for (String language : new String[]{"en-in", "hi-in"}) {
                long loadStart=android.os.SystemClock.elapsedRealtime();
                Model model = new Model(Models.unpack(ctx, language).getAbsolutePath());
                Log.i("ShivAiSmoke","Vosk "+language+" load_ms="+(android.os.SystemClock.elapsedRealtime()-loadStart));
                try {
                    Recognizer recognizer = new Recognizer(model, 16000f);
                    try {
                        recognizer.acceptWaveForm(silence, silence.length);
                        require(new JSONObject(recognizer.getFinalResult()).optString("text").trim().isEmpty(), "Vosk silence result for "+language);
                        if ("en-in".equals(language)) {
                            long decodeStart=android.os.SystemClock.elapsedRealtime();
                            String recognized=voskFixture(recognizer,sample).toLowerCase(Locale.ROOT);
                            Log.i("ShivAiSmoke","Vosk synthetic fixture: "+recognized+" decode_ms="+(android.os.SystemClock.elapsedRealtime()-decodeStart)+" audio_ms="+sample.length/32);
                            require(recognized.contains("report") && recognized.contains("monday"),"Vosk English fixture keywords: "+recognized);
                            decodeStart=android.os.SystemClock.elapsedRealtime();
                            String draft=voskFixture(recognizer,reference);
                            NameDetector.Intro intro=NameDetector.find(draft);
                            Log.i("ShivAiSmoke","Vosk reference WER="+SpeechAccuracy.wordErrorRate(REFERENCE,draft)+" name_correct="+(intro!=null&&"Rahul".equalsIgnoreCase(intro.name))+" elapsed_ms="+(android.os.SystemClock.elapsedRealtime()-decodeStart)+" text="+draft);
                        }
                    } finally { recognizer.close(); }
                } finally { model.close(); }
            }
            try (LocalVoice voice = new LocalVoice(ctx, true)) {
                require(voice.vadReady(), "Silero initialization");
                require(voice.speakerReady(), "CAM++ initialization");
                voice.append(silence, silence.length);
                LocalVoice.Features features = voice.finish();
                require(features.vadAvailable && features.vector == null, "silence has no speaker");
                voice.append(sample, sample.length);
                LocalVoice.Features speech = voice.finish();
                require(speech.vadAvailable && speech.speechSamples >= 16000, "Silero speech detected");
                require(speech.vector != null && speech.vector.length == 512, "CAM++ speech embedding");
                voice.append(sample,sample.length);
                LocalVoice.Features repeated=voice.finish();
                require(repeated.vector!=null&&SpeakerMath.cosine(speech.vector,repeated.vector)>.95,"repeatable same-fixture CAM++ embedding");
                Log.i("ShivAiSmoke","CAM++ same synthetic fixture similarity="+SpeakerMath.cosine(speech.vector,repeated.vector));
            }
            String qualityFailure=null;
            LiveChecker live=new LiveChecker(ctx,Models.EN,java.util.Collections.<String>emptyList());
            try{
                require(checkedFixture(ctx,live,"smoke-silence.pcm",silence).trim().isEmpty(),"The checker must not invent words for silence");
                String referenceText=checkedFixture(ctx,live,"smoke-reference.pcm",reference);
                double wer=SpeechAccuracy.wordErrorRate(REFERENCE,referenceText);
                NameDetector.Intro intro=NameDetector.find(referenceText);
                boolean nameCorrect=intro!=null&&"Rahul".equalsIgnoreCase(intro.name);
                Log.i("ShivAiSmoke","Checked reference WER="+wer+" name_correct="+nameCorrect);
                require(wer<=.10,"Checked synthetic reference WER exceeded 10%: "+wer);
                if(!nameCorrect)qualityFailure="Reference introduction heard as: "+referenceText;
                String recognized=checkedFixture(ctx,live,"smoke-original.pcm",sample).toLowerCase(Locale.ROOT);
                require(recognized.contains("report")&&recognized.contains("monday"),"Checked original fixture keywords: "+recognized);
                NameDetector.Intro spelled=NameDetector.find(recognized);
                if(spelled==null||!"Tanishq".equalsIgnoreCase(spelled.name))qualityFailure=(qualityFailure==null?"":qualityFailure+"; ")+"Spelled introduction heard as: "+recognized;
                int words=0,edits=0,names=0,correctNames=0,falseNames=0,facts=0,cases=0,supportedCorrect=0,wrongSupported=0,claimFacts=0;
                int missingClips=0;
                for(String corpus:new String[]{"speech-benchmark","speech-held-out"}){
                    String manifest=new String(fixture(corpus+"/references.tsv"),java.nio.charset.StandardCharsets.UTF_8);
                    for(String row:manifest.split("\n")){
                        if(row.trim().isEmpty())continue;
                        String[] fields=row.split("\t",-1);require(fields.length==3,"Benchmark manifest");
                        byte[] clip;
                        try{clip=fixture(corpus+"/"+fields[0]+".pcm");}
                        catch(java.io.IOException absent){missingClips++;continue;}
                        String output=checkedFixture(ctx,live,"benchmark-"+fields[0]+".pcm",clip);
                        int count=SpeechAccuracy.words(SpeechAccuracy.numbersAsWords(fields[2])).size();
                        Log.i("ShivAiSmoke","Benchmark strict WER="+SpeechAccuracy.wordErrorRate(fields[2],output));double w=SpeechAccuracy.numberAwareErrorRate(fields[2],output);words+=count;edits+=(int)Math.round(w*count);
                        NameDetector.Intro found=NameDetector.find(output);
                        boolean matchName=fields[1].isEmpty()?found==null:found!=null&&fields[1].equalsIgnoreCase(found.name);
                        if(!fields[1].isEmpty()){names++;if(matchName){correctNames++;if(fixtureNameSupported)supportedCorrect++;}}else if(!matchName)falseNames++;
                        if(found!=null&&!matchName&&fixtureNameSupported)wrongSupported++;
                        boolean matchFacts=CriticalFacts.tokens(fields[2]).equals(CriticalFacts.tokens(output));
                        if(matchFacts)facts++;
                        if(matchFacts&&CriticalFacts.claimCues(fields[2]).equals(CriticalFacts.claimCues(output))&&!CriticalFacts.conflictingCurrency(output))claimFacts++;
                        cases++;
                        Log.i("ShivAiSmoke","Benchmark "+corpus+" "+fields[0]+" WER="+w+" exact_name="+matchName+" facts="+matchFacts);
                    }
                }
                double overall=(double)edits/words;
                Log.i("ShivAiSmoke","Benchmark aggregate WER="+overall+" names="+correctNames+"/"+names+" false_names="+falseNames+" facts="+facts+"/"+cases);
                if(missingClips>0)qualityFailure=(qualityFailure==null?"":qualityFailure+"; ")+"speech accuracy not fully measured: "+missingClips+" test clips are not in the repository";
                else if(!(overall<=.05&&correctNames==names&&falseNames==0&&facts==cases&&claimFacts==cases&&wrongSupported==0&&supportedCorrect>=Math.ceil(.80*names)))qualityFailure=(qualityFailure==null?"":qualityFailure+"; ")+"Controlled quality corpora did not meet acceptance: WER="+overall+" names="+correctNames+"/"+names+" false_names="+falseNames+" facts="+facts+"/"+cases;
            }finally{live.seal();require(live.await(70000),"Checker did not exit after sealing");}
            checkRealSpeech(ctx);
            checkMeeting(ctx);
            checkNamesWithAttendees(ctx);
            // Report working functions separately from recognition accuracy. The
            // accuracy targets are unchanged and still fail the overall check.
            String functional="\nSHIVAI_FUNCTIONAL_PASS\n";
            if(qualityFailure!=null){
                result.putString("stream",functional+"SHIVAI_QUALITY_FAIL: "+qualityFailure+"\n");
                finish(Activity.RESULT_CANCELED,result);return;
            }
            result.putString("stream", functional+"\nSHIVAI_SMOKE_PASS: navigation, migration, database and recovery, same-name profiles, encrypted profile import, edit preservation, both Vosk models, English speech fixtures and reference WER/name, Silero, CAM++, live checking in English and Hinglish\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            Log.e("ShivAiSmoke", "Smoke test failed", failure);
            result.putString("stream", "\nSHIVAI_SMOKE_FAIL: " + Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}

