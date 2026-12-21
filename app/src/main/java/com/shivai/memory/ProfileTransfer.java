package com.shivai.memory;

import java.io.*;
import java.security.*;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Offline, authenticated transfer format. No names or vectors in the clear.
 * The sender must deliver the randomly generated key through a separate trusted channel.
 * This proves file integrity, not the identity or consent of the person named inside. */
final class ProfileTransfer {
    static final int MAX_BYTES=32768, DIM=512, MAX_SAMPLES=5, KEY_BYTES=32;
    static final String MODEL_ID="campp-voxceleb:98daf9bcf1c8abf3db374fec4c27a5eda7c58705bb3f180d057b085a72a88bb5";
    private static final byte[] MAGIC={'S','H','I','V','A','I','P',1};
    private static final SecureRandom RNG=new SecureRandom();
    static final class Profile {
        final String name; final List<double[]> samples;
        Profile(String n,List<double[]> v){name=n;samples=v;}
    }
    static byte[] newKey(){byte[] key=new byte[KEY_BYTES];RNG.nextBytes(key);return key;}
    static String displayKey(byte[] key){
        if(key==null||key.length!=KEY_BYTES)throw new IllegalArgumentException("Invalid key");
        final char[] digits="0123456789ABCDEF".toCharArray();StringBuilder out=new StringBuilder();
        for(int i=0;i<key.length;i++){if(i>0&&i%4==0)out.append('-');out.append(digits[(key[i]&255)>>>4]).append(digits[key[i]&15]);}
        return out.toString();
    }
    static byte[] parseKey(String input){
        String s=input==null?"":input.replaceAll("[\\s-]","");
        if(!s.matches("[0-9A-Fa-f]{64}"))throw new IllegalArgumentException("Enter the complete transfer key.");
        byte[] key=new byte[KEY_BYTES];for(int i=0;i<key.length;i++)key[i]=(byte)Integer.parseInt(s.substring(i*2,i*2+2),16);return key;
    }
    private static void validName(String name){
        if(name==null||name.trim().isEmpty()||name.length()>80||name.replaceAll("(?<=\\p{M})[\\u200c\\u200d]","").matches("(?s).*[\\p{Cc}\\p{Cf}].*"))throw new IllegalArgumentException("Invalid profile name");
    }
    private static double[] validated(double[] sample){
        if(sample==null||sample.length!=DIM)throw new IllegalArgumentException("Invalid voice dimensions");
        double[] vector=SpeakerMath.normalize(sample);
        if(vector==null)throw new IllegalArgumentException("Invalid voice sample");
        return vector;
    }
    static byte[] seal(String name,List<double[]> samples,byte[] key)throws IOException,GeneralSecurityException{
        validName(name);if(samples==null||samples.isEmpty()||samples.size()>MAX_SAMPLES||key==null||key.length!=KEY_BYTES)throw new IllegalArgumentException("Invalid transfer");
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(buffer)){
            out.writeUTF(MODEL_ID);out.writeUTF(name.trim());out.writeByte(samples.size());
            for(double[] sample:samples){double[] v=validated(sample);for(double d:v)out.writeFloat((float)d);}
        }
        byte[] plaintext=buffer.toByteArray(),iv=new byte[12];RNG.nextBytes(iv);
        try{
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));
            cipher.updateAAD(MAGIC);byte[] encrypted=cipher.doFinal(plaintext);
            ByteArrayOutputStream envelope=new ByteArrayOutputStream();envelope.write(MAGIC);envelope.write(iv);envelope.write(encrypted);
            return envelope.toByteArray();
        }finally{Arrays.fill(plaintext,(byte)0);}
    }
    static byte[] readBounded(InputStream in)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;
        while((n=in.read(b))!=-1){if(n==0)continue;if(out.size()+n>MAX_BYTES)throw new IOException("Profile file is too large.");out.write(b,0,n);}
        return out.toByteArray();
    }
    static Profile open(byte[] envelope,byte[] key)throws IOException,GeneralSecurityException{
        if(envelope==null||envelope.length>MAX_BYTES||envelope.length<MAGIC.length+12+16||key==null||key.length!=KEY_BYTES)throw new IOException("Invalid profile file.");
        for(int i=0;i<MAGIC.length;i++)if(envelope[i]!=MAGIC[i])throw new IOException("Unknown profile format.");
        byte[] iv=Arrays.copyOfRange(envelope,MAGIC.length,MAGIC.length+12);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));cipher.updateAAD(MAGIC);
        byte[] plaintext=cipher.doFinal(envelope,MAGIC.length+12,envelope.length-MAGIC.length-12);
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(plaintext))){
            if(!MODEL_ID.equals(in.readUTF()))throw new IOException("Voice model differs; re-enroll on this device.");
            String name=in.readUTF();validName(name);
            int count=in.readUnsignedByte();if(count<1||count>MAX_SAMPLES)throw new IOException("Invalid sample count.");
            List<double[]> samples=new ArrayList<>();
            for(int i=0;i<count;i++){double[] v=new double[DIM];for(int j=0;j<DIM;j++)v[j]=in.readFloat();samples.add(validated(v));}
            if(in.read()!=-1)throw new IOException("Unexpected trailing profile data.");
            return new Profile(name,samples);
        }finally{Arrays.fill(plaintext,(byte)0);}
    }
}
