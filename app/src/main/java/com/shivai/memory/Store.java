package com.shivai.memory;

import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import org.json.*;
import java.util.*;

final class Store extends SQLiteOpenHelper {
    static final class Person {
        long id; String name,source="local"; final List<double[]> samples=new ArrayList<>();
        Person(long i,String n,double[] v){id=i;name=n;if(v!=null)samples.add(v);}
        double match(double[] voice){return SpeakerMath.profileSimilarity(voice,samples);}
    }
    static final String IMPORTED="import:";
    static final class Line {
        long id; long seconds; String text,name,candidate,kind,key,originalText,reviewText; int segment=-1,checked=-1; boolean edited;
        /** These words came from another phone's file. */ boolean imported(){return IMPORTED.equals(key);}
        Line(long id,long s,String t,String n,String c,String k){this.id=id;seconds=s;text=t;name=n;candidate=c;kind=k;}
        boolean hasCandidate(){return candidate!=null&&!candidate.trim().isEmpty();}
        String displayName(){if(hasCandidate()&&"Unknown speaker".equals(name)&&!Arrays.asList("mixed_voice","low_confidence_intro","transcript_conflict","intro_conflict","owner_conflict").contains(kind))return candidate;if("Unknown speaker".equals(name)&&key!=null&&key.startsWith("unknown:"))return "Possible speaker "+key.substring(8);return name;}
        String identityNote(){
            if(!imported())return voiceNote();
            String note=voiceNote();return "From another phone's file · not heard or verified by this phone"+(note.isEmpty()?"":"\n"+note);
        }
        private String voiceNote(){if("mixed_voice".equals(kind))return "Possible speaker change or mixed speech · verify manually"+(hasCandidate()?" · heard name: "+candidate:"");if("ambiguous_voice".equals(kind))return "Voice matches multiple profiles too closely · assign manually";if(!hasCandidate())return "";if("intro".equals(kind))return "Self-introduction · unconfirmed";if("low_confidence_intro".equals(kind))return "Uncertain spoken name: "+candidate+" · verify before assigning";if("transcript_conflict".equals(kind))return "Conflicting spoken name: "+candidate+" · verify manually";if("intro_conflict".equals(kind))return "Stated name "+candidate+" conflicts with voice evidence · verify manually";
            if("owner".equals(kind))return "Recognised by this person's own phone · unconfirmed";
            if("owner_conflict".equals(kind))return "Phones disagree: "+candidate+" · verify manually";
            if("shared_match".equals(kind))return "Shared voice profile · unverified";
            if("medium".equals(kind))return "Possible voice match · unconfirmed";
            if("intro_match".equals(kind))return "Matched to name stated in this conversation · unconfirmed";
            if("legacy".equals(kind))return "Suggested name · unconfirmed (older recording)";
            return "Voice match"+(key!=null&&key.startsWith("person:")?" · profile "+key.substring(7):"")+" · unconfirmed";}
    }
    static final class Memory {
        long id,date; String language,engine,state="complete"; int count;
        Memory(long i,long d,String l,int c,String e){id=i;date=d;language=l;count=c;engine=e;}
    }
    Store(Context c){super(c,"shivai.db",null,11);}
    // Overwrite deleted conversations and voice features instead of leaving
    // their bytes in unused database pages.
    @Override public void onConfigure(SQLiteDatabase db){
        super.onConfigure(db);
        try(Cursor c=db.rawQuery("PRAGMA secure_delete=ON",null)){c.moveToFirst();}
    }
    // Long recordings update passages by position; without this each save scans every passage.
    @Override public void onOpen(SQLiteDatabase db){
        super.onOpen(db);if(!db.isReadOnly())db.execSQL("CREATE INDEX IF NOT EXISTS lines_position ON lines(memory_id,segment_index)");
    }
    synchronized BackupFile.Data backup(long owner){
        List<BackupFile.Person> people=new ArrayList<>();List<BackupFile.Memory> all=new ArrayList<>();
        for(Person p:people())people.add(new BackupFile.Person(p.id,p.name,p.source,p.samples));
        for(Memory m:memories("")){
            List<BackupFile.Line> rows=new ArrayList<>();
            for(Line l:lines(m.id))rows.add(new BackupFile.Line(l.seconds,l.segment,l.edited,l.text,l.name,l.candidate,l.kind,l.key,l.originalText,l.reviewText));
            all.add(new BackupFile.Memory(m.date,m.language,m.engine,"recording".equals(m.state)?"interrupted":m.state,rows));
        }
        return new BackupFile.Data(owner,people,all);
    }
    /** Adds what is missing and never replaces or deletes existing data.
     * All or nothing. @return people added, conversations added, new owner profile id */
    synchronized long[] restore(BackupFile.Data data){
        List<Person> present=people();Set<String> have=new HashSet<>();
        for(Memory m:memories("")){List<String> t=new ArrayList<>();for(Line l:lines(m.id))t.add(l.text);have.add(BackupFile.fingerprint(m.date,m.language,t));}
        Map<String,String> keys=new HashMap<>();long addedPeople=0,addedMemories=0,owner=0;
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            for(BackupFile.Person p:data.people){
                long id=0;
                for(Person q:present)if(q.name.equalsIgnoreCase(p.name)&&q.source.equals(p.source)&&q.samples.size()==p.samples.size()){
                    boolean same=true;for(int i=0;i<p.samples.size();i++)if(SpeakerMath.cosine(p.samples.get(i),q.samples.get(i))<.9999)same=false;
                    if(same){id=q.id;break;}
                }
                if(id==0){
                    ContentValues v=new ContentValues();v.put("name",p.name);v.put("vector","[]");v.put("source",p.source);id=db.insertOrThrow("people",null,v);addedPeople++;
                    for(double[] sample:p.samples){
                        StringBuilder a=new StringBuilder("[");for(int i=0;i<sample.length;i++){if(i>0)a.append(',');a.append(sample[i]);}
                        ContentValues s=new ContentValues();s.put("person_id",id);s.put("vector",a.append(']').toString());db.insertOrThrow("campp_samples",null,s);
                    }
                }
                keys.put("person:"+p.id,"person:"+id);if(p.id==data.owner&&data.owner!=0)owner=id;
            }
            for(BackupFile.Memory m:data.memories){
                List<String> texts=new ArrayList<>();for(BackupFile.Line l:m.lines)texts.add(l.text);
                if(!have.add(BackupFile.fingerprint(m.date,m.language,texts)))continue;
                ContentValues v=new ContentValues();v.put("date",m.date);v.put("language",m.language);v.put("engine",m.engine);v.put("state",m.state);
                long id=db.insertOrThrow("memories",null,v);addedMemories++;
                for(BackupFile.Line l:m.lines){
                    Line row=new Line(0,l.seconds,l.text,l.name,l.candidate,l.kind);row.segment=l.segment;row.edited=l.edited;row.originalText=l.original;row.reviewText=l.review;
                    row.key=l.key!=null&&l.key.startsWith("person:")?keys.get(l.key):l.key;
                    ContentValues r=lineValues(row);r.put("memory_id",id);db.insertOrThrow("lines",null,r);
                }
            }
            db.setTransactionSuccessful();return new long[]{addedPeople,addedMemories,owner};
        }finally{db.endTransaction();}
    }
    @Override public void onCreate(SQLiteDatabase db){
        createEventTables(db);
        db.execSQL("CREATE TABLE people(id INTEGER PRIMARY KEY, name TEXT NOT NULL COLLATE NOCASE, vector TEXT NOT NULL, source TEXT NOT NULL DEFAULT 'local')");
        db.execSQL("CREATE TABLE memories(id INTEGER PRIMARY KEY, date INTEGER NOT NULL, language TEXT NOT NULL, engine TEXT NOT NULL DEFAULT 'vosk', state TEXT NOT NULL DEFAULT 'complete', roles TEXT)");
        db.execSQL("CREATE TABLE lines(id INTEGER PRIMARY KEY, memory_id INTEGER NOT NULL, seconds INTEGER NOT NULL, text TEXT NOT NULL, name TEXT NOT NULL, candidate TEXT, candidate_kind TEXT, candidate_key TEXT, segment_index INTEGER NOT NULL DEFAULT -1, edited INTEGER NOT NULL DEFAULT 0, original_text TEXT, review_text TEXT, checked INTEGER NOT NULL DEFAULT -1, sound TEXT)");
        db.execSQL("CREATE TABLE voice_samples(id INTEGER PRIMARY KEY, person_id INTEGER NOT NULL, vector TEXT NOT NULL)");
        createReviews(db);
        createCampp(db);
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){
        if(oldVersion<2){db.execSQL("ALTER TABLE lines ADD COLUMN candidate_kind TEXT");db.execSQL("UPDATE lines SET candidate_kind='legacy' WHERE candidate IS NOT NULL");
            db.execSQL("CREATE TABLE voice_samples(id INTEGER PRIMARY KEY, person_id INTEGER NOT NULL, vector TEXT NOT NULL)");}
        if(oldVersion<3)db.execSQL("ALTER TABLE memories ADD COLUMN engine TEXT NOT NULL DEFAULT 'vosk'");
        if(oldVersion<4)createReviews(db);
        if(oldVersion<5)createCampp(db);
        if(oldVersion<6){
            db.execSQL("CREATE TABLE people_v6(id INTEGER PRIMARY KEY, name TEXT NOT NULL COLLATE NOCASE, vector TEXT NOT NULL)");
            db.execSQL("INSERT INTO people_v6(id,name,vector) SELECT id,name,vector FROM people");
            db.execSQL("DROP TABLE people");db.execSQL("ALTER TABLE people_v6 RENAME TO people");
            db.execSQL("ALTER TABLE lines ADD COLUMN candidate_key TEXT");
            db.execSQL("ALTER TABLE lines ADD COLUMN segment_index INTEGER NOT NULL DEFAULT -1");
            db.execSQL("ALTER TABLE lines ADD COLUMN edited INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE lines ADD COLUMN original_text TEXT");
            db.execSQL("ALTER TABLE lines ADD COLUMN review_text TEXT");
            db.execSQL("ALTER TABLE memories ADD COLUMN state TEXT NOT NULL DEFAULT 'complete'");
            db.execSQL("UPDATE lines SET edited=1 WHERE name<>'Unknown speaker'");
        }
        if(oldVersion<8)db.execSQL("ALTER TABLE lines ADD COLUMN checked INTEGER NOT NULL DEFAULT -1");
        if(oldVersion<9){
            // Search finds a word in either script: "design" also finds डिजाइन.
            db.execSQL("ALTER TABLE lines ADD COLUMN sound TEXT");
            try(Cursor c=db.rawQuery("SELECT id,text FROM lines",null)){
                while(c.moveToNext()){ContentValues v=new ContentValues();v.put("sound",EnglishWords.soundIndex(c.getString(1)));db.update("lines",v,"id=?",new String[]{Long.toString(c.getLong(0))});}
            }
        }
        // Who's who from Gemini, stored as the server returned it.
        if(oldVersion<10)db.execSQL("ALTER TABLE memories ADD COLUMN roles TEXT");
        if(oldVersion<11)createEventTables(db);
        if(oldVersion<7)db.execSQL("ALTER TABLE people ADD COLUMN source TEXT NOT NULL DEFAULT 'local'");
    }
    private static void createCampp(SQLiteDatabase db){db.execSQL("CREATE TABLE campp_samples(id INTEGER PRIMARY KEY, person_id INTEGER NOT NULL, vector TEXT NOT NULL)");}
    private static void createReviews(SQLiteDatabase db){db.execSQL("CREATE TABLE cloud_reviews(id INTEGER PRIMARY KEY, memory_id INTEGER NOT NULL, date INTEGER NOT NULL, provider TEXT NOT NULL, model TEXT NOT NULL, excerpt TEXT NOT NULL, output TEXT NOT NULL)");}
    static final class Review {
        long id; String provider,model,excerpt,output;
        Review(long i,String p,String m,String e,String o){id=i;provider=p;model=m;excerpt=e;output=o;}
    }
    synchronized void saveReview(long id,CloudReview.Result result,String excerpt){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            try(Cursor c=db.rawQuery("SELECT id FROM memories WHERE id=?",new String[]{String.valueOf(id)})){if(!c.moveToFirst())throw new IllegalStateException("Memory no longer exists");}
            ContentValues values=new ContentValues();values.put("memory_id",id);values.put("date",System.currentTimeMillis());values.put("provider",result.provider);values.put("model",result.model);values.put("excerpt",excerpt);values.put("output",result.output);
            db.insertOrThrow("cloud_reviews",null,values);db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    synchronized List<Review> reviews(long id){
        List<Review> rows=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,provider,model,excerpt,output FROM cloud_reviews WHERE memory_id=? ORDER BY id DESC",new String[]{String.valueOf(id)})){while(c.moveToNext())rows.add(new Review(c.getLong(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4)));}
        return rows;
    }
    synchronized void deleteReview(long id){getWritableDatabase().delete("cloud_reviews","id=?",new String[]{String.valueOf(id)});}
    static double[] vector(String raw){
        try {JSONArray a=new JSONArray(raw);double[] out=new double[a.length()];for(int i=0;i<out.length;i++)out[i]=a.getDouble(i);return SpeakerMath.normalize(out);}catch(Exception e){return null;}
    }
    synchronized List<Person> people() {
        List<Person> out=new ArrayList<>();Map<Long,Person> index=new HashMap<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,name,source FROM people ORDER BY name,id",null)){
            while(c.moveToNext()){Person p=new Person(c.getLong(0),c.getString(1),null);p.source=c.getString(2);out.add(p);index.put(p.id,p);}
        }
        try(Cursor c=getReadableDatabase().rawQuery("SELECT person_id,vector FROM campp_samples ORDER BY id",null)){
            while(c.moveToNext()){Person p=index.get(c.getLong(0));double[] v=vector(c.getString(1));if(p!=null&&v!=null)p.samples.add(v);}
        }return out;
    }
    synchronized long savePerson(String name,double[] vec) throws JSONException {return savePerson(name,0,vec);}
    synchronized long savePerson(String name,long personId,double[] vec) throws JSONException {
        if(vec==null||vec.length!=512||SpeakerMath.normalize(vec)==null)throw new IllegalArgumentException("Invalid CAM++ sample");
        JSONArray a=new JSONArray();for(double d:vec)a.put(d);SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();try{
            if(personId==0){ContentValues v=new ContentValues();v.put("name",name);v.put("vector","[]");personId=db.insertOrThrow("people",null,v);}
            else try(Cursor c=db.rawQuery("SELECT id FROM people WHERE id=?",new String[]{Long.toString(personId)})){if(!c.moveToFirst())throw new IllegalStateException("Voice profile no longer exists");}
            ContentValues v=new ContentValues();v.put("person_id",personId);v.put("vector",a.toString());db.insertOrThrow("campp_samples",null,v);
            db.execSQL("DELETE FROM campp_samples WHERE person_id=? AND id NOT IN (SELECT id FROM campp_samples WHERE person_id=? ORDER BY id DESC LIMIT 5)",new Object[]{personId,personId});
            db.setTransactionSuccessful();return personId;
        }finally{db.endTransaction();}
    }
    synchronized long importProfile(ProfileTransfer.Profile profile)throws JSONException {
        if(profile==null||profile.samples.isEmpty()||profile.samples.size()>5)throw new IllegalArgumentException("Invalid shared profile");
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            ContentValues v=new ContentValues();v.put("name",profile.name);v.put("vector","[]");v.put("source","shared");
            long id=db.insertOrThrow("people",null,v);
            for(double[] sample:profile.samples){
                if(sample==null||sample.length!=512||SpeakerMath.normalize(sample)==null)throw new IllegalArgumentException("Invalid shared sample");
                JSONArray a=new JSONArray();for(double d:sample)a.put(d);
                ContentValues sv=new ContentValues();sv.put("person_id",id);sv.put("vector",a.toString());db.insertOrThrow("campp_samples",null,sv);
            }
            db.setTransactionSuccessful();return id;
        }finally{db.endTransaction();}
    }
    /** Deleted words can also remain in the write-ahead log until it is emptied. */
    private static void forget(SQLiteDatabase db){
        try(Cursor c=db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)",null)){c.moveToFirst();}catch(RuntimeException e){android.util.Log.w("ShivAi","Deleted data will be cleared from the log later");}
    }
    /** Every table that holds a person's data. "Delete all local data" empties each of them. */
    static final String[] PERSONAL_TABLES={"lines","cloud_reviews","memories","campp_samples","voice_samples","people","encounters","events"};
    /** Deletes every conversation, voice, review and event record in one transaction, then clears the freed pages. */
    synchronized void wipeAll(){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{createEventTables(db);for(String t:PERSONAL_TABLES)db.delete(t,null,null);db.setTransactionSuccessful();}finally{db.endTransaction();}
        forget(db);
        try{db.execSQL("VACUUM");}catch(RuntimeException e){android.util.Log.w("ShivAi","Deleted pages will be reused later");}
    }
    synchronized void deletePerson(long id){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{String[] a={String.valueOf(id)};db.delete("voice_samples","person_id=?",a);db.delete("campp_samples","person_id=?",a);db.delete("people","id=?",a);db.setTransactionSuccessful();}finally{db.endTransaction();}forget(db);
    }
    synchronized long save(String lang,String engine,List<Line> lines){return saveWithState(lang,engine,lines,"complete");}
    synchronized long saveWithState(String lang,String engine,List<Line> lines,String state){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            ContentValues m=new ContentValues();m.put("date",System.currentTimeMillis());m.put("language",lang);m.put("engine",engine);m.put("state",state);
            long id=db.insertOrThrow("memories",null,m);
            for(Line l:lines){ContentValues v=lineValues(l);v.put("memory_id",id);l.id=db.insertOrThrow("lines",null,v);}
            db.setTransactionSuccessful();return id;
        }finally{db.endTransaction();}
    }
    synchronized void markMemory(long id,String state){ContentValues v=new ContentValues();v.put("state",state);getWritableDatabase().update("memories",v,"id=?",new String[]{Long.toString(id)});}
    synchronized void recoverInterrupted(){ContentValues v=new ContentValues();v.put("state","interrupted");getWritableDatabase().update("memories",v,"state=?",new String[]{"recording"});}
    private static ContentValues lineValues(Line l){
        ContentValues v=new ContentValues();v.put("seconds",l.seconds);v.put("text",l.text);v.put("sound",EnglishWords.soundIndex(l.text));v.put("name",l.name);
        v.put("candidate",l.candidate);v.put("candidate_kind",l.kind);v.put("candidate_key",l.key);
        v.put("segment_index",l.segment);v.put("checked",l.checked);if(l.edited)v.put("edited",1);v.put("review_text",l.reviewText);if(l.originalText!=null)v.put("original_text",l.originalText);return v;
    }
    synchronized boolean applyRefinement(long memoryId,String engine,List<Line> refined){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            try(Cursor c=db.rawQuery("SELECT id FROM memories WHERE id=?",new String[]{Long.toString(memoryId)})){if(!c.moveToFirst())return false;}
            for(Line l:refined){
                if(l.segment<0)continue;
                try(Cursor c=db.rawQuery("SELECT id,text,edited,original_text FROM lines WHERE memory_id=? AND segment_index=?",
                        new String[]{Long.toString(memoryId),Integer.toString(l.segment)})){
                    if(c.moveToFirst()){
                        if(c.getInt(2)!=0)continue;
                        ContentValues v=lineValues(l);
                        if(!c.isNull(3))v.remove("original_text");
                        else if(l.originalText==null&&!c.getString(1).equals(l.text))v.put("original_text",c.getString(1));
                        db.update("lines",v,"id=?",new String[]{Long.toString(c.getLong(0))});
                    }else{ContentValues v=lineValues(l);v.put("memory_id",memoryId);db.insertOrThrow("lines",null,v);}
                }
            }
            ContentValues m=new ContentValues();m.put("engine",engine);db.update("memories",m,"id=?",new String[]{Long.toString(memoryId)});
            db.setTransactionSuccessful();return true;
        }finally{db.endTransaction();}
    }
    synchronized List<Memory> memories(String search){
        List<Memory> out=new ArrayList<>();
        String sql="SELECT m.id,m.date,m.language,COUNT(l.id),m.engine,m.state FROM memories m LEFT JOIN lines l ON l.memory_id=m.id ";
        String[] args=null;
        if(!search.trim().isEmpty()){
            String q="%"+search.trim().replace("!","!!").replace("%","!%").replace("_","!_")+"%";List<String> a=new ArrayList<>(Arrays.asList(q,q,q));
            // Or every searched word sounds like one in the line, in either script.
            StringBuilder sound=new StringBuilder();
            for(String w:SoundKey.words(search)){String t=EnglishWords.searchToken(w);if(t==null)continue;sound.append(" AND x.sound LIKE ?");a.add("% "+t+" %");}
            String bySound=sound.length()==0?"":" OR (x.sound IS NOT NULL"+sound+")";
            sql+="WHERE EXISTS (SELECT 1 FROM lines x WHERE x.memory_id=m.id AND (x.text LIKE ? ESCAPE '!' OR x.name LIKE ? ESCAPE '!' OR x.candidate LIKE ? ESCAPE '!'"+bySound+")) ";
            args=a.toArray(new String[0]);
        }
        sql+=" GROUP BY m.id ORDER BY m.date DESC";
        try(Cursor c=getReadableDatabase().rawQuery(sql,args)){while(c.moveToNext()){Memory m=new Memory(c.getLong(0),c.getLong(1),c.getString(2),c.getInt(3),c.getString(4));m.state=c.getString(5);out.add(m);}}return out;
    }
    /** For a memory card: up to three speaker names (most lines first) and the opening words. */
    synchronized String[] preview(long id){
        StringBuilder who=new StringBuilder();String first="";String[] a={String.valueOf(id)};
        try(Cursor c=getReadableDatabase().rawQuery("SELECT name FROM lines WHERE memory_id=? AND name IS NOT NULL AND name<>'Unknown speaker' GROUP BY name ORDER BY COUNT(*) DESC LIMIT 3",a)){
            while(c.moveToNext()){if(who.length()>0)who.append(", ");who.append(c.getString(0));}}
        try(Cursor c=getReadableDatabase().rawQuery("SELECT text FROM lines WHERE memory_id=? AND TRIM(text)<>'' ORDER BY CASE WHEN segment_index<0 THEN id ELSE segment_index END,id LIMIT 1",a)){
            if(c.moveToNext())first=c.getString(0).trim();}
        return new String[]{who.toString(),first};
    }
    static String engineLabel(String engine){return "vosk".equals(engine)?"Live draft only":engine!=null&&engine.contains("mixed")?"Partly checked":"Checked on this phone";}
    /** Events this phone joined, and who sat at its owner's table in each round. */
    private static void createEventTables(SQLiteDatabase db){
        db.execSQL("CREATE TABLE IF NOT EXISTS events(id TEXT PRIMARY KEY, title TEXT NOT NULL, venue TEXT, starts INTEGER, ends INTEGER)");
        db.execSQL("CREATE TABLE IF NOT EXISTS encounters(event_id TEXT NOT NULL, round INTEGER NOT NULL, table_no INTEGER NOT NULL, start INTEGER NOT NULL, end INTEGER NOT NULL, uid TEXT NOT NULL, name TEXT NOT NULL COLLATE NOCASE, role TEXT, organisation TEXT, PRIMARY KEY(event_id, round, uid))");
    }
    static final class Event {final String id,title,venue;final long starts,ends;Event(String i,String t,String v,long s,long e){id=i;title=t;venue=v;starts=s;ends=e;}}
    static final class Encounter {
        String eventId,eventTitle,venue,uid,name,role,organisation;int round,table;long start,end;
        String where(){return eventTitle+" · Table "+table+(venue==null||venue.isEmpty()?"":" · "+venue);}
        String about(){return (role==null||role.isEmpty()?"":role)+(organisation==null||organisation.isEmpty()?"":(role==null||role.isEmpty()?"":", ")+organisation);}
    }
    synchronized void saveEvent(String id,String title,String venue,long starts,long ends){
        ContentValues v=new ContentValues();v.put("id",id);v.put("title",title);v.put("venue",venue);v.put("starts",starts);v.put("ends",ends);
        getWritableDatabase().insertWithOnConflict("events",null,v,SQLiteDatabase.CONFLICT_REPLACE);
    }
    synchronized List<Event> events(){
        List<Event> out=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,title,venue,starts,ends FROM events ORDER BY starts DESC",null)){while(c.moveToNext())out.add(new Event(c.getString(0),c.getString(1),c.getString(2),c.getLong(3),c.getLong(4)));}
        return out;
    }
    synchronized void forgetEvent(String id){SQLiteDatabase db=getWritableDatabase();db.delete("encounters","event_id=?",new String[]{id});db.delete("events","id=?",new String[]{id});}
    synchronized void saveEncounter(String eventId,int round,int table,long start,long end,String uid,String name,String role,String organisation){
        ContentValues v=new ContentValues();v.put("event_id",eventId);v.put("round",round);v.put("table_no",table);v.put("start",start);v.put("end",end);
        v.put("uid",uid);v.put("name",name);v.put("role",role);v.put("organisation",organisation);
        getWritableDatabase().insertWithOnConflict("encounters",null,v,SQLiteDatabase.CONFLICT_REPLACE);
    }
    private static final String ENCOUNTER="SELECT x.event_id,COALESCE(e.title,'Event'),e.venue,x.round,x.table_no,x.start,x.end,x.uid,x.name,x.role,x.organisation FROM encounters x LEFT JOIN events e ON e.id=x.event_id ";
    private List<Encounter> encounters(String where,String[] args){
        List<Encounter> out=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery(ENCOUNTER+where+" ORDER BY x.start DESC LIMIT 500",args)){
            while(c.moveToNext()){Encounter m=new Encounter();m.eventId=c.getString(0);m.eventTitle=c.getString(1);m.venue=c.getString(2);m.round=c.getInt(3);m.table=c.getInt(4);m.start=c.getLong(5);m.end=c.getLong(6);m.uid=c.getString(7);m.name=c.getString(8);m.role=c.getString(9);m.organisation=c.getString(10);out.add(m);}
        }
        return out;
    }
    /** Everyone met at events, most recent first; or only names containing the search. */
    synchronized List<Encounter> encounters(String search){
        if(search==null||search.trim().isEmpty())return encounters("",new String[0]);
        return encounters("WHERE x.name LIKE ? ESCAPE '\\'",new String[]{"%"+search.trim().replace("\\","\\\\").replace("%","\\%").replace("_","\\_")+"%"});
    }
    /** Earlier meetings with this person, before the given time. */
    synchronized List<Encounter> metBefore(String uid,String name,long before){
        if(uid!=null)return encounters("WHERE x.uid=? AND x.end<=?",new String[]{uid,String.valueOf(before)});
        return encounters("WHERE x.name=? AND x.end<=?",new String[]{name,String.valueOf(before)});
    }
    /** The conversation recorded on this phone while that round ran, if any. */
    synchronized long memoryDuring(long start,long end){
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id FROM memories WHERE date BETWEEN ? AND ? ORDER BY date LIMIT 1",new String[]{String.valueOf(start-5*60_000),String.valueOf(end)})){return c.moveToFirst()?c.getLong(0):0;}
    }
    /** Earlier conversations in which this name was a speaker, newest first. */
    synchronized List<long[]> conversationsWith(String name,long before,int limit){
        List<long[]> out=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT m.id,m.date FROM memories m WHERE m.date<? AND EXISTS(SELECT 1 FROM lines l WHERE l.memory_id=m.id AND l.name=? COLLATE NOCASE) ORDER BY m.date DESC LIMIT ?",new String[]{String.valueOf(before),name,String.valueOf(limit)})){while(c.moveToNext())out.add(new long[]{c.getLong(0),c.getLong(1)});}
        return out;
    }
    synchronized void saveRoles(long id,String json){ContentValues v=new ContentValues();v.put("roles",json);getWritableDatabase().update("memories",v,"id=?",new String[]{String.valueOf(id)});}
    synchronized String roles(long id){try(Cursor c=getReadableDatabase().rawQuery("SELECT roles FROM memories WHERE id=?",new String[]{String.valueOf(id)})){return c.moveToFirst()?c.getString(0):null;}}
    synchronized String memoryLanguage(long id){try(Cursor c=getReadableDatabase().rawQuery("SELECT language FROM memories WHERE id=?",new String[]{String.valueOf(id)})){return c.moveToFirst()?c.getString(0):Models.EN;}}
    synchronized long memoryDate(long id){try(Cursor c=getReadableDatabase().rawQuery("SELECT date FROM memories WHERE id=?",new String[]{String.valueOf(id)})){return c.moveToFirst()?c.getLong(0):0;}}
    synchronized String memoryEngine(long id){try(Cursor c=getReadableDatabase().rawQuery("SELECT engine FROM memories WHERE id=?",new String[]{String.valueOf(id)})){return c.moveToFirst()?c.getString(0):"vosk";}}
    synchronized List<Line> lines(long id){
        List<Line> out=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,seconds,text,name,candidate,candidate_kind,candidate_key,segment_index,edited,original_text,review_text,checked FROM lines WHERE memory_id=? ORDER BY CASE WHEN segment_index<0 THEN id ELSE segment_index END,id",new String[]{String.valueOf(id)})){while(c.moveToNext()){Line l=new Line(c.getLong(0),c.getLong(1),c.getString(2),c.getString(3),c.getString(4),c.getString(5));l.key=c.getString(6);l.segment=c.getInt(7);l.edited=c.getInt(8)!=0;l.originalText=c.getString(9);l.reviewText=c.getString(10);l.checked=c.getInt(11);out.add(l);}}return out;
    }
    synchronized void correct(Line line,String text,String speaker,boolean clear){
        ContentValues v=new ContentValues();v.put("text",text);v.put("sound",EnglishWords.soundIndex(text));v.put("edited",1);v.putNull("review_text");if(line.originalText==null&&!text.equals(line.text))v.put("original_text",line.text);
        v.put("name",speaker==null?"Unknown speaker":speaker);
        if(speaker!=null||clear){v.putNull("candidate");v.putNull("candidate_kind");v.putNull("candidate_key");}
        else if(!text.equals(line.text)){
            NameDetector.Intro intro=NameDetector.find(text);
            if(intro!=null){v.put("candidate",intro.name);v.put("candidate_kind",NameDetector.contradictory(text)?"transcript_conflict":intro.weakSyntax?"low_confidence_intro":"intro");v.putNull("candidate_key");}
            else if(line.hasCandidate()){v.putNull("candidate");v.putNull("candidate_kind");v.putNull("candidate_key");}
        }
        getWritableDatabase().update("lines",v,"id=?",new String[]{String.valueOf(line.id)});
    }
    synchronized void rename(long id,String name){ContentValues v=new ContentValues();v.put("name",name);v.put("edited",1);v.putNull("candidate");v.putNull("candidate_kind");v.putNull("candidate_key");getWritableDatabase().update("lines",v,"id=?",new String[]{String.valueOf(id)});}
    static SpeakerReview.Passage reviewPassage(Line l){
        return new SpeakerReview.Passage(l.id,l.key,l.kind,l.name,l.candidate,l.text,l.reviewText,l.originalText,l.edited);
    }
    synchronized boolean confirmReviewedGroup(long memoryId,String key,List<SpeakerReview.Passage> reviewed,String name){
        if(!SpeakerReview.validName(name)||key==null||reviewed==null||reviewed.isEmpty()||reviewed.size()>SpeakerReview.MAX_BATCH)return false;
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            Map<Long,Line> current=new HashMap<>();for(Line line:lines(memoryId))current.put(line.id,line);
            Set<Long> seen=new HashSet<>();
            // All-or-nothing. Inference may refine a group while its dialog is open.
            for(SpeakerReview.Passage row:reviewed){
                if(row==null||!key.equals(row.key)||!seen.add(row.id))return false;
                Line live=current.get(row.id);
                if(live==null||!row.same(reviewPassage(live)))return false;
            }
            ContentValues values=new ContentValues();values.put("name",name.trim());values.put("edited",1);
            values.putNull("candidate");values.putNull("candidate_kind");values.putNull("candidate_key");
            for(SpeakerReview.Passage row:reviewed)
                if(db.update("lines",values,"memory_id=? AND id=? AND edited=0",new String[]{Long.toString(memoryId),Long.toString(row.id)})!=1)return false;
            db.setTransactionSuccessful();return true;
        }finally{db.endTransaction();}
    }
    synchronized void confirmMatches(long memoryId,String candidate){confirmMatches(memoryId,candidate,null);}
    synchronized void confirmMatches(long memoryId,String candidate,String key){
        ContentValues v=new ContentValues();v.put("name",candidate);v.put("edited",1);v.putNull("candidate");v.putNull("candidate_kind");v.putNull("candidate_key");
        if(key==null)getWritableDatabase().update("lines",v,"memory_id=? AND candidate=? AND candidate_key IS NULL AND name=? AND candidate_kind='high' AND edited=0 AND review_text IS NULL",new String[]{String.valueOf(memoryId),candidate,"Unknown speaker"});
        else getWritableDatabase().update("lines",v,"memory_id=? AND candidate=? AND candidate_key=? AND name=? AND candidate_kind='high' AND edited=0 AND review_text IS NULL",new String[]{String.valueOf(memoryId),candidate,key,"Unknown speaker"});
    }
    synchronized void deleteMemory(long id){SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{String[] a={String.valueOf(id)};db.delete("cloud_reviews","memory_id=?",a);db.delete("lines","memory_id=?",a);db.delete("memories","id=?",a);db.setTransactionSuccessful();}finally{db.endTransaction();}forget(db);}
}

