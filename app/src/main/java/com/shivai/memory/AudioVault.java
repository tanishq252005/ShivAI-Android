package com.shivai.memory;

import java.io.*;
import java.security.*;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Temporary speech clips are encrypted with a key that exists only in memory.
 * If the app is closed or the phone restarts, leftover clips cannot be read. */
final class AudioVault {
    private static final SecureRandom RNG=new SecureRandom();
    private static final SecretKeySpec KEY=newKey();
    static final int OVERHEAD=28;
    private static SecretKeySpec newKey(){byte[] k=new byte[32];RNG.nextBytes(k);SecretKeySpec s=new SecretKeySpec(k,"AES");Arrays.fill(k,(byte)0);return s;}
    static void write(File file,byte[] pcm)throws IOException{
        byte[] iv=new byte[12];RNG.nextBytes(iv);
        try(OutputStream out=new FileOutputStream(file)){
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,KEY,new GCMParameterSpec(128,iv));
            out.write(iv);out.write(c.doFinal(pcm));
        }catch(GeneralSecurityException e){file.delete();throw new IOException("Cannot protect temporary audio",e);}
        catch(IOException e){file.delete();throw e;}
    }
    static byte[] read(File file)throws IOException{
        long size=file.length();if(size<=OVERHEAD||size>2*1024*1024)throw new IOException("Invalid PCM segment");
        byte[] all=new byte[(int)size];try(DataInputStream in=new DataInputStream(new FileInputStream(file))){in.readFully(all);}
        try{
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,KEY,new GCMParameterSpec(128,all,0,12));
            return c.doFinal(all,12,all.length-12);
        }catch(GeneralSecurityException e){throw new IOException("Temporary audio is not readable",e);}
    }
}
