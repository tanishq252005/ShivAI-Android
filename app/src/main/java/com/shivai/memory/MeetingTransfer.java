package com.shivai.memory;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Encrypted copy of one phone's transcript for combining with another phone.
 * Contains words and names. Never audio or voice features. */
final class MeetingTransfer {
    static final int MAX_BYTES=4*1024*1024,MAX_LINES=3000,MAX_TEXT=20000;
    private static final byte[] MAGIC={'S','H','I','V','A','I','M',1};
    private static final SecureRandom RNG=new SecureRandom();
    static final class Meeting {
        final String owner,language;final List<MeetingMerge.Line> lines;
        Meeting(String o,String l,List<MeetingMerge.Line> rows){owner=o;language=l;lines=rows;}
    }
    private static void put(DataOutputStream out,String s)throws IOException{
        if(s==null){out.writeInt(-1);return;}
        byte[] b=s.getBytes(StandardCharsets.UTF_8);if(b.length>MAX_TEXT*4||s.length()>MAX_TEXT)throw new IOException("Passage too long");
        out.writeInt(b.length);out.write(b);
    }
    private static String get(DataInputStream in,int max)throws IOException{
        int n=in.readInt();if(n==-1)return null;if(n<0||n>max*4||n>in.available())throw new IOException("Invalid text");
        byte[] b=new byte[n];in.readFully(b);String s=new String(b,StandardCharsets.UTF_8);
        if(s.length()>max)throw new IOException("Invalid text");return s;
    }
    private static String name(String s)throws IOException{if(s!=null&&!SpeakerReview.validName(s))throw new IOException("Invalid name");return s;}
    static byte[] seal(Meeting m,byte[] key)throws IOException,GeneralSecurityException{
        if(m.lines.isEmpty()||m.lines.size()>MAX_LINES||key==null||key.length!=ProfileTransfer.KEY_BYTES)throw new IllegalArgumentException("Invalid conversation");
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(buffer)){
            put(out,m.owner);put(out,m.language);out.writeInt(m.lines.size());
            for(MeetingMerge.Line l:m.lines){out.writeLong(l.seconds);put(out,l.text);put(out,l.confirmed);put(out,l.owner);put(out,l.suggested);put(out,l.alternative);out.writeBoolean(l.conflict);}
        }
        byte[] plain=buffer.toByteArray(),iv=new byte[12];RNG.nextBytes(iv);
        try{
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));c.updateAAD(MAGIC);
            ByteArrayOutputStream file=new ByteArrayOutputStream();file.write(MAGIC);file.write(iv);file.write(c.doFinal(plain));
            if(file.size()>MAX_BYTES)throw new IOException("Conversation too long to share");
            return file.toByteArray();
        }finally{Arrays.fill(plain,(byte)0);}
    }
    static byte[] read(InputStream in)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[16384];int n;
        while((n=in.read(b))!=-1){if(out.size()+n>MAX_BYTES)throw new IOException("File is too large");out.write(b,0,n);}
        return out.toByteArray();
    }
    static Meeting open(byte[] file,byte[] key)throws IOException,GeneralSecurityException{
        if(file==null||file.length>MAX_BYTES||file.length<MAGIC.length+28||key==null||key.length!=ProfileTransfer.KEY_BYTES)throw new IOException("Invalid conversation file");
        for(int i=0;i<MAGIC.length;i++)if(file[i]!=MAGIC[i])throw new IOException("Not a ShivAi conversation file");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,Arrays.copyOfRange(file,MAGIC.length,MAGIC.length+12)));c.updateAAD(MAGIC);
        byte[] plain=c.doFinal(file,MAGIC.length+12,file.length-MAGIC.length-12);
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(plain))){
            String owner=name(get(in,80)),language=get(in,16);if(language==null)throw new IOException("Missing language");
            int count=in.readInt();if(count<1||count>MAX_LINES)throw new IOException("Invalid length");
            List<MeetingMerge.Line> lines=new ArrayList<>();
            for(int i=0;i<count;i++){
                long s=in.readLong();if(s<0||s>7*86400)throw new IOException("Invalid time");
                String text=get(in,MAX_TEXT);if(text==null||text.trim().isEmpty())throw new IOException("Empty passage");
                lines.add(new MeetingMerge.Line(s,text,name(get(in,80)),name(get(in,80)),get(in,400),get(in,MAX_TEXT),in.readBoolean()));
            }
            if(in.read()!=-1)throw new IOException("Unexpected data");
            return new Meeting(owner,language,lines);
        }finally{Arrays.fill(plain,(byte)0);}
    }
}
