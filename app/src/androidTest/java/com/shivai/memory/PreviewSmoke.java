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
    private String whisperFixture(Context ctx,LiveWhisper live,String name,byte[] audio)throws Exception{
        File pcm=new File(ctx.getCacheDir(),name);
        try{
            try(FileOutputStream out=new FileOutputStream(pcm)){out.write(audio);}
            SpeechSegments.Segment clip=new SpeechSegments.Segment(pcm,0,"",null,0,0,0,0);
            long start=android.os.SystemClock.elapsedRealtime();
            require(live.offer(clip),"Whisper worker did not accept fixture");
            while(!clip.liveDone&&android.os.SystemClock.elapsedRealtime()-start<120000)android.os.SystemClock.sleep(100);
            require(clip.liveDone,"Live Whisper did not complete before QA deadline");
            require(clip.liveError==null,"Live Whisper error: "+clip.liveError);
            String result=clip.liveText==null?"":clip.liveText;
            Log.i("ShivAiSmoke","Whisper "+name+" synthetic text="+result+" elapsed_ms="+(android.os.SystemClock.elapsedRealtime()-start));
            return result;
        }finally{pcm.delete();}
    }
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    private void require(boolean pass, String message) {
        if (!pass) throw new AssertionError(message);
    }

    /** Exercise navigation and UI wiring on the exact installed APK. */
    private void checkNavigation(Context ctx)throws Throwable{
        Activity activity=startActivitySync(new Intent(ctx,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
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
            store.onUpgrade(db,5,7);
            try(Cursor c=db.rawQuery("SELECT id,name,source FROM people",null)){
                require(c.moveToFirst()&&c.getLong(0)==7&&"local".equals(c.getString(2)),"old profile preserved");
            }
            try(Cursor c=db.rawQuery("SELECT text,edited,segment_index FROM lines",null)){
                require(c.moveToFirst()&&"Original text".equals(c.getString(0))&&c.getInt(1)==1&&c.getInt(2)==-1,"old confirmed transcript preserved");
            }
            try(Cursor c=db.rawQuery("SELECT state FROM memories",null)){require(c.moveToFirst()&&"complete".equals(c.getString(0)),"old memory preserved");}
        }
    }
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Context ctx = getTargetContext();
            checkNavigation(ctx);
            try (Store store = new Store(ctx)) {
                checkMigration(store);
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
            for (String language : new String[]{"en-in", "hi-in"}) {
                long loadStart=android.os.SystemClock.elapsedRealtime();
                Model model = new Model(Models.unpack(ctx, language).getAbsolutePath());
                Log.i("ShivAiSmoke","Vosk "+language+" load_ms="+(android.os.SystemClock.elapsedRealtime()-loadStart));
                try {
                    Recognizer recognizer = new Recognizer(model, 16000f);
                    try {
                        recognizer.acceptWaveForm(silence, silence.length);
                        require(recognizer.getFinalResult() != null, "Vosk result for "+language);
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
            LiveWhisper live=new LiveWhisper(ctx,Models.EN);
            try{
                String referenceText=whisperFixture(ctx,live,"smoke-reference.pcm",reference);
                double wer=SpeechAccuracy.wordErrorRate(REFERENCE,referenceText);
                NameDetector.Intro intro=NameDetector.find(referenceText);
                boolean nameCorrect=intro!=null&&"Rahul".equalsIgnoreCase(intro.name);
                Log.i("ShivAiSmoke","Whisper reference WER="+wer+" name_correct="+nameCorrect);
                require(wer<=.35,"Whisper synthetic reference WER exceeded 35%: "+wer);
                require(nameCorrect,"Whisper synthetic introduction did not extract Rahul");
                String recognized=whisperFixture(ctx,live,"smoke-original.pcm",sample).toLowerCase(Locale.ROOT);
                require(recognized.contains("report")&&recognized.contains("monday"),"Whisper original fixture keywords: "+recognized);
            }finally{live.seal();require(live.await(70000),"Whisper worker did not exit after sealing");}
            result.putString("stream", "\nSHIVAI_SMOKE_PASS: navigation, migration, database and recovery, same-name profiles, encrypted profile import, edit preservation, both Vosk models, English speech fixtures and reference WER/name, Silero, CAM++, live Whisper JNI\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            Log.e("ShivAiSmoke", "Smoke test failed", failure);
            result.putString("stream", "\nSHIVAI_SMOKE_FAIL: " + Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}

