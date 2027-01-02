package com.shivai.memory;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import javax.crypto.*;
import javax.crypto.spec.*;

/** Password-protected copy of conversations and voice profiles. The password
 * is never stored; without it the file cannot be opened by anyone. */
final class BackupFile {
    static final int MIN_PASSWORD=10,ITERATIONS=600000,MAX_FILE=64*1024*1024,MAX_PLAIN=256*1024*1024;
    private static final byte[] MAGIC={'S','H','I','V','A','I','B',1};
    static final class Person {
        final long id;final String name,source;final List<double[]> samples;
        Person(long i,String n,String s,List<double[]> v){id=i;name=n;source=s;samples=v;}
    }
    static final class Line {
        final long seconds;final int segment;final boolean edited;final String text,name,candidate,kind,key,original,review;
        Line(long s,int g,boolean e,String text,String name,String candidate,String kind,String key,String original,String review){seconds=s;segment=g;edited=e;this.text=text;this.name=name;this.candidate=candidate;this.kind=kind;this.key=key;this.original=original;this.review=review;}
    }
    /** Identifies a conversation by its start time, language and exact words, so a restore
     * skips only true copies (two different talks with the same time and line count are both kept). */
    static String fingerprint(long date,String language,List<String> texts){
        try{java.security.MessageDigest d=java.security.MessageDigest.getInstance("SHA-256");
            d.update((date+"\u0000"+language+"\u0000"+texts.size()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            for(String t:texts){d.update((byte)0);d.update((t==null?"":t).getBytes(java.nio.charset.StandardCharsets.UTF_8));}
            StringBuilder b=new StringBuilder();for(byte x:d.digest())b.append(String.format("%02x",x));return b.toString();
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    static final class Memory {
        final long date;final String language,engine,state;final List<Line> lines;
        Memory(long d,String l,String e,String s,List<Line> rows){date=d;language=l;engine=e;state=s;lines=rows;}
    }
    static final class Data {
        final long owner;final List<Person> people;final List<Memory> memories;
        Data(long o,List<Person> p,List<Memory> m){owner=o;people=p;memories=m;}
    }
    private static SecretKeySpec key(char[] password,byte[] salt,int rounds)throws GeneralSecurityException{
        PBEKeySpec spec=new PBEKeySpec(password,salt,rounds,256);
        try{byte[] raw=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();SecretKeySpec k=new SecretKeySpec(raw,"AES");Arrays.fill(raw,(byte)0);return k;}
        finally{spec.clearPassword();}
    }
    private static void put(DataOutputStream out,String s)throws IOException{
        if(s==null){out.writeInt(-1);return;}byte[] b=s.getBytes(StandardCharsets.UTF_8);out.writeInt(b.length);out.write(b);
    }
    private static String get(DataInputStream in)throws IOException{
        int n=in.readInt();if(n==-1)return null;if(n<0||n>2*1024*1024)throw new IOException("Damaged backup");
        byte[] b=new byte[n];in.readFully(b);return new String(b,StandardCharsets.UTF_8);
    }
    private static String need(DataInputStream in)throws IOException{String s=get(in);if(s==null)throw new IOException("Damaged backup");return s;}
    private static int size(DataInputStream in,int max)throws IOException{int n=in.readInt();if(n<0||n>max)throw new IOException("Damaged backup");return n;}
    static byte[] seal(Data d,char[] password)throws IOException,GeneralSecurityException{return seal(d,password,ITERATIONS);}
    static byte[] seal(Data d,char[] password,int rounds)throws IOException,GeneralSecurityException{
        if(password==null||password.length<MIN_PASSWORD)throw new IllegalArgumentException("Password too short");
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(new GZIPOutputStream(buffer))){
            out.writeLong(d.owner);out.writeInt(d.people.size());
            for(Person p:d.people){out.writeLong(p.id);put(out,p.name);put(out,p.source);out.writeInt(p.samples.size());for(double[] v:p.samples){out.writeInt(v.length);for(double x:v)out.writeDouble(x);}}
            out.writeInt(d.memories.size());
            for(Memory m:d.memories){
                out.writeLong(m.date);put(out,m.language);put(out,m.engine);put(out,m.state);out.writeInt(m.lines.size());
                for(Line l:m.lines){out.writeLong(l.seconds);out.writeInt(l.segment);out.writeBoolean(l.edited);put(out,l.text);put(out,l.name);put(out,l.candidate);put(out,l.kind);put(out,l.key);put(out,l.original);put(out,l.review);}
            }
        }
        byte[] plain=buffer.toByteArray(),salt=new byte[16],iv=new byte[12];SecureRandom rng=new SecureRandom();rng.nextBytes(salt);rng.nextBytes(iv);
        try{
            ByteArrayOutputStream file=new ByteArrayOutputStream();DataOutputStream head=new DataOutputStream(file);
            head.write(MAGIC);head.writeInt(rounds);head.write(salt);head.write(iv);head.flush();byte[] header=file.toByteArray();
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key(password,salt,rounds),new GCMParameterSpec(128,iv));c.updateAAD(header);
            file.write(c.doFinal(plain));if(file.size()>MAX_FILE)throw new IOException("Backup too large");return file.toByteArray();
        }finally{Arrays.fill(plain,(byte)0);}
    }
    static byte[] read(InputStream in)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[65536];int n;
        while((n=in.read(b))!=-1){if(out.size()+n>MAX_FILE)throw new IOException("Not a ShivAi backup");out.write(b,0,n);}return out.toByteArray();
    }
    /** Limits memory use if a file expands far beyond its size. */
    private static final class Limited extends FilterInputStream {
        private long left=MAX_PLAIN;Limited(InputStream in){super(in);}
        private int took(int n)throws IOException{if(n>0&&(left-=n)<0)throw new IOException("Damaged backup");return n;}
        @Override public int read()throws IOException{int v=super.read();if(v>=0)took(1);return v;}
        @Override public int read(byte[] b,int o,int n)throws IOException{return took(super.read(b,o,n));}
    }
    static Data open(byte[] file,char[] password)throws IOException,GeneralSecurityException{
        final int header=MAGIC.length+4+16+12;
        if(file==null||file.length<header+16||file.length>MAX_FILE)throw new IOException("Not a ShivAi backup");
        for(int i=0;i<MAGIC.length;i++)if(file[i]!=MAGIC[i])throw new IOException("Not a ShivAi backup");
        int rounds=new DataInputStream(new ByteArrayInputStream(file,MAGIC.length,4)).readInt();if(rounds<1000||rounds>5000000)throw new IOException("Damaged backup");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key(password,Arrays.copyOfRange(file,MAGIC.length+4,MAGIC.length+20),rounds),new GCMParameterSpec(128,file,MAGIC.length+20,12));
        c.updateAAD(file,0,header);byte[] plain=c.doFinal(file,header,file.length-header);
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new Limited(new GZIPInputStream(new ByteArrayInputStream(plain)))))){
            long owner=in.readLong();List<Person> people=new ArrayList<>();
            for(int i=size(in,10000);i>0;i--){
                long id=in.readLong();String name=need(in),source=need(in);List<double[]> samples=new ArrayList<>();
                for(int k=size(in,5);k>0;k--){int n=size(in,512);if(n!=512)throw new IOException("Damaged backup");double[] v=new double[n];for(int j=0;j<n;j++)v[j]=in.readDouble();if(SpeakerMath.normalize(v)==null)throw new IOException("Damaged backup");samples.add(v);}
                people.add(new Person(id,name,"shared".equals(source)?"shared":"local",samples));
            }
            List<Memory> memories=new ArrayList<>();
            for(int i=size(in,100000);i>0;i--){
                long date=in.readLong();String language=need(in),engine=need(in),state=need(in);List<Line> lines=new ArrayList<>();
                for(int k=size(in,20000);k>0;k--)lines.add(new Line(in.readLong(),in.readInt(),in.readBoolean(),need(in),need(in),get(in),get(in),get(in),get(in),get(in)));
                memories.add(new Memory(date,language,engine,state,lines));
            }
            if(in.read()!=-1)throw new IOException("Damaged backup");
            return new Data(owner,people,memories);
        }finally{Arrays.fill(plain,(byte)0);}
    }
}
