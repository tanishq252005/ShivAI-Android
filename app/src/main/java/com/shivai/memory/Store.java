package com.shivai.memory;

import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import org.json.*;
import java.util.*;

final class Store extends SQLiteOpenHelper {
    static final class Person {
        long id; String name; double[] vector;
        Person(long i,String n,double[] v){id=i;name=n;vector=v;}
    }
    static final class Line {
        long id; long seconds; String text, name, candidate;
        Line(long id,long s,String t,String n,String c){this.id=id;seconds=s;text=t;name=n;candidate=c;}
    }
    static final class Memory {
        long id,date; String language; int count;
        Memory(long i,long d,String l,int c){id=i;date=d;language=l;count=c;}
    }
    Store(Context c){super(c,"shivai.db",null,1);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE people(id INTEGER PRIMARY KEY, name TEXT NOT NULL COLLATE NOCASE UNIQUE, vector TEXT NOT NULL)");
        db.execSQL("CREATE TABLE memories(id INTEGER PRIMARY KEY, date INTEGER NOT NULL, language TEXT NOT NULL)");
        db.execSQL("CREATE TABLE lines(id INTEGER PRIMARY KEY, memory_id INTEGER NOT NULL, seconds INTEGER NOT NULL, text TEXT NOT NULL, name TEXT NOT NULL, candidate TEXT)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){}
    static double[] vector(String raw){
        try {JSONArray a=new JSONArray(raw);double[] out=new double[a.length()];for(int i=0;i<out.length;i++)out[i]=a.getDouble(i);return SpeakerMath.normalize(out);}catch(Exception e){return null;}
    }
    synchronized List<Person> people() {
        List<Person> out=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,name,vector FROM people ORDER BY name",null)){
            while(c.moveToNext())out.add(new Person(c.getLong(0),c.getString(1),vector(c.getString(2))));
        }return out;
    }
    synchronized void savePerson(String name,double[] vec) throws JSONException {
        JSONArray a=new JSONArray();for(double d:vec)a.put(d);
        ContentValues v=new ContentValues();v.put("name",name);v.put("vector",a.toString());
        getWritableDatabase().insertWithOnConflict("people",null,v,SQLiteDatabase.CONFLICT_REPLACE);
    }
    synchronized void deletePerson(long id){getWritableDatabase().delete("people","id=?",new String[]{String.valueOf(id)});}
    synchronized long save(String lang,List<Line> lines){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            ContentValues m=new ContentValues();m.put("date",System.currentTimeMillis());m.put("language",lang);
            long id=db.insertOrThrow("memories",null,m);
            for(Line l:lines){ContentValues v=new ContentValues();v.put("memory_id",id);v.put("seconds",l.seconds);v.put("text",l.text);v.put("name",l.name);v.put("candidate",l.candidate);l.id=db.insertOrThrow("lines",null,v);}
            db.setTransactionSuccessful();return id;
        }finally{db.endTransaction();}
    }
    synchronized List<Memory> memories(String search){
        List<Memory> out=new ArrayList<>();
        String sql="SELECT m.id,m.date,m.language,COUNT(l.id) FROM memories m LEFT JOIN lines l ON l.memory_id=m.id ";
        String[] args=null;
        if(!search.trim().isEmpty()){sql+="WHERE EXISTS (SELECT 1 FROM lines x WHERE x.memory_id=m.id AND (x.text LIKE ? OR x.name LIKE ?)) ";args=new String[]{"%"+search+"%","%"+search+"%"};}
        sql+=" GROUP BY m.id ORDER BY m.date DESC";
        try(Cursor c=getReadableDatabase().rawQuery(sql,args)){while(c.moveToNext())out.add(new Memory(c.getLong(0),c.getLong(1),c.getString(2),c.getInt(3)));}return out;
    }
    synchronized List<Line> lines(long id){
        List<Line> out=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,seconds,text,name,candidate FROM lines WHERE memory_id=? ORDER BY id",new String[]{String.valueOf(id)})){while(c.moveToNext())out.add(new Line(c.getLong(0),c.getLong(1),c.getString(2),c.getString(3),c.getString(4)));}return out;
    }
    synchronized void rename(long id,String name){ContentValues v=new ContentValues();v.put("name",name);v.putNull("candidate");getWritableDatabase().update("lines",v,"id=?",new String[]{String.valueOf(id)});}
    synchronized void deleteMemory(long id){SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{String[] a={String.valueOf(id)};db.delete("lines","memory_id=?",a);db.delete("memories","id=?",a);db.setTransactionSuccessful();}finally{db.endTransaction();}}
}
