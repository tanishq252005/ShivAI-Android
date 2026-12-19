package com.shivai.memory;

import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import org.json.*;
import java.util.*;

final class Store extends SQLiteOpenHelper {
    static final class Person {
        long id; String name; final List<double[]> samples=new ArrayList<>();
        Person(long i,String n,double[] v){id=i;name=n;if(v!=null)samples.add(v);}
        double match(double[] voice){double best=-1;for(double[] s:samples)best=Math.max(best,SpeakerMath.cosine(voice,s));return best;}
    }
    static final class Line {
        long id; long seconds; String text,name,candidate,kind;
        Line(long id,long s,String t,String n,String c,String k){this.id=id;seconds=s;text=t;name=n;candidate=c;kind=k;}
        boolean hasCandidate(){return candidate!=null&&!candidate.trim().isEmpty();}
        String displayName(){return hasCandidate()&&"Unknown speaker".equals(name)?candidate:name;}
        String identityNote(){if(!hasCandidate())return "";if("intro".equals(kind))return "Self-introduction · unconfirmed";
            if("medium".equals(kind))return "Possible voice match · unconfirmed";
            if("intro_match".equals(kind))return "Matched to name stated in this conversation · unconfirmed";
            if("legacy".equals(kind))return "Suggested name · unconfirmed (older recording)";
            return "Voice match · unconfirmed";}
    }
    static final class Memory {
        long id,date; String language,engine; int count;
        Memory(long i,long d,String l,int c,String e){id=i;date=d;language=l;count=c;engine=e;}
    }
    Store(Context c){super(c,"shivai.db",null,5);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE people(id INTEGER PRIMARY KEY, name TEXT NOT NULL COLLATE NOCASE UNIQUE, vector TEXT NOT NULL)");
        db.execSQL("CREATE TABLE memories(id INTEGER PRIMARY KEY, date INTEGER NOT NULL, language TEXT NOT NULL, engine TEXT NOT NULL DEFAULT 'vosk')");
        db.execSQL("CREATE TABLE lines(id INTEGER PRIMARY KEY, memory_id INTEGER NOT NULL, seconds INTEGER NOT NULL, text TEXT NOT NULL, name TEXT NOT NULL, candidate TEXT, candidate_kind TEXT)");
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
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,name,vector FROM people ORDER BY name",null)){
            while(c.moveToNext()){Person p=new Person(c.getLong(0),c.getString(1),null);out.add(p);index.put(p.id,p);}
        }
        try(Cursor c=getReadableDatabase().rawQuery("SELECT person_id,vector FROM campp_samples ORDER BY id",null)){
            while(c.moveToNext()){Person p=index.get(c.getLong(0));double[] v=vector(c.getString(1));if(p!=null&&v!=null)p.samples.add(v);}
        }return out;
    }
    synchronized void savePerson(String name,double[] vec) throws JSONException {
        JSONArray a=new JSONArray();for(double d:vec)a.put(d);SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();try{
            long personId=0;
            try(Cursor c=db.rawQuery("SELECT id FROM people WHERE name=? COLLATE NOCASE",new String[]{name})){if(c.moveToFirst())personId=c.getLong(0);}
            if(personId==0){ContentValues v=new ContentValues();v.put("name",name);v.put("vector","[]");personId=db.insertOrThrow("people",null,v);}
            {ContentValues v=new ContentValues();v.put("person_id",personId);v.put("vector",a.toString());db.insertOrThrow("campp_samples",null,v);
                db.execSQL("DELETE FROM campp_samples WHERE person_id=? AND id NOT IN (SELECT id FROM campp_samples WHERE person_id=? ORDER BY id DESC LIMIT 5)",new Object[]{personId,personId});}
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    synchronized void deletePerson(long id){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{String[] a={String.valueOf(id)};db.delete("voice_samples","person_id=?",a);db.delete("campp_samples","person_id=?",a);db.delete("people","id=?",a);db.setTransactionSuccessful();}finally{db.endTransaction();}
    }
    synchronized long save(String lang,String engine,List<Line> lines){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            ContentValues m=new ContentValues();m.put("date",System.currentTimeMillis());m.put("language",lang);m.put("engine",engine);
            long id=db.insertOrThrow("memories",null,m);
            for(Line l:lines){ContentValues v=new ContentValues();v.put("memory_id",id);v.put("seconds",l.seconds);v.put("text",l.text);v.put("name",l.name);v.put("candidate",l.candidate);v.put("candidate_kind",l.kind);l.id=db.insertOrThrow("lines",null,v);}
            db.setTransactionSuccessful();return id;
        }finally{db.endTransaction();}
    }
    synchronized List<Memory> memories(String search){
        List<Memory> out=new ArrayList<>();
        String sql="SELECT m.id,m.date,m.language,COUNT(l.id),m.engine FROM memories m LEFT JOIN lines l ON l.memory_id=m.id ";
        String[] args=null;
        if(!search.trim().isEmpty()){sql+="WHERE EXISTS (SELECT 1 FROM lines x WHERE x.memory_id=m.id AND (x.text LIKE ? OR x.name LIKE ? OR x.candidate LIKE ?)) ";String q="%"+search+"%";args=new String[]{q,q,q};}
        sql+=" GROUP BY m.id ORDER BY m.date DESC";
        try(Cursor c=getReadableDatabase().rawQuery(sql,args)){while(c.moveToNext())out.add(new Memory(c.getLong(0),c.getLong(1),c.getString(2),c.getInt(3),c.getString(4)));}return out;
    }
    static String engineLabel(String engine){return "whisper".equals(engine)?"Whisper":"mixed".equals(engine)?"Whisper + Vosk":"Vosk";}
    synchronized String memoryEngine(long id){try(Cursor c=getReadableDatabase().rawQuery("SELECT engine FROM memories WHERE id=?",new String[]{String.valueOf(id)})){return c.moveToFirst()?c.getString(0):"vosk";}}
    synchronized List<Line> lines(long id){
        List<Line> out=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,seconds,text,name,candidate,candidate_kind FROM lines WHERE memory_id=? ORDER BY id",new String[]{String.valueOf(id)})){while(c.moveToNext())out.add(new Line(c.getLong(0),c.getLong(1),c.getString(2),c.getString(3),c.getString(4),c.getString(5)));}return out;
    }
    synchronized void correct(Line line,String text,String speaker,boolean clear){
        ContentValues v=new ContentValues();v.put("text",text);
        v.put("name",speaker==null?"Unknown speaker":speaker);
        if(speaker!=null||clear){v.putNull("candidate");v.putNull("candidate_kind");}
        else if(!text.equals(line.text)){
            NameDetector.Intro intro=NameDetector.find(text);
            if(intro!=null){v.put("candidate",intro.name);v.put("candidate_kind","intro");}
            else if("intro".equals(line.kind)){v.putNull("candidate");v.putNull("candidate_kind");}
        }
        getWritableDatabase().update("lines",v,"id=?",new String[]{String.valueOf(line.id)});
    }
    synchronized void rename(long id,String name){ContentValues v=new ContentValues();v.put("name",name);v.putNull("candidate");v.putNull("candidate_kind");getWritableDatabase().update("lines",v,"id=?",new String[]{String.valueOf(id)});}
    synchronized void confirmMatches(long memoryId,String candidate){ContentValues v=new ContentValues();v.put("name",candidate);v.putNull("candidate");v.putNull("candidate_kind");getWritableDatabase().update("lines",v,"memory_id=? AND candidate=? AND name=? AND candidate_kind IN ('high')",new String[]{String.valueOf(memoryId),candidate,"Unknown speaker"});}
    synchronized void deleteMemory(long id){SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{String[] a={String.valueOf(id)};db.delete("cloud_reviews","memory_id=?",a);db.delete("lines","memory_id=?",a);db.delete("memories","id=?",a);db.setTransactionSuccessful();}finally{db.endTransaction();}}
}
