package com.shivai.memory;
import java.io.*;
import java.util.*;

public final class ProfileTransferTest {
    interface Attempt {void run()throws Exception;}
    static void rejects(Attempt op,String label)throws Exception{boolean rejected=false;try{op.run();}catch(Exception e){rejected=true;}if(!rejected)throw new AssertionError(label);}
    static void check(boolean b,String label){if(!b)throw new AssertionError(label);}
    public static void main(String[] args)throws Exception{
        double[] a=new double[512],b=new double[512];a[0]=1;b[2]=1;
        List<double[]> vectors=Arrays.asList(a,b);
        byte[] key=ProfileTransfer.newKey(),data=ProfileTransfer.seal("Consenting test profile",vectors,key);
        check(Arrays.equals(key,ProfileTransfer.parseKey(ProfileTransfer.displayKey(key))),"key round trip");
        ProfileTransfer.Profile p=ProfileTransfer.open(data,key);
        check(p.name.equals("Consenting test profile")&&p.samples.size()==2,"profile round trip");
        check(SpeakerMath.cosine(a,p.samples.get(0))>.999,"vector preserved");
        check(!new String(data,"ISO-8859-1").contains(p.name),"name not in plaintext");
        check(!Arrays.equals(data,ProfileTransfer.seal(p.name,vectors,key)),"fresh nonce");
        rejects(()->ProfileTransfer.open(data,ProfileTransfer.newKey()),"wrong key");
        byte[] changed=data.clone();changed[changed.length-1]^=1;
        rejects(()->ProfileTransfer.open(changed,key),"modified ciphertext");
        rejects(()->ProfileTransfer.open(Arrays.copyOf(data,data.length-8),key),"truncated file");
        rejects(()->ProfileTransfer.readBounded(new ByteArrayInputStream(new byte[ProfileTransfer.MAX_BYTES+1])),"oversized document");
        rejects(()->ProfileTransfer.seal("Invalid",Collections.singletonList(new double[2]),key),"invalid dimensions");
        rejects(()->ProfileTransfer.seal("Invalid",Collections.singletonList(new double[512]),key),"zero vector");
        double[] overflow=new double[512];overflow[0]=Double.MAX_VALUE;
        rejects(()->ProfileTransfer.seal("Invalid",Collections.singletonList(overflow),key),"overflowing vector");
        rejects(()->ProfileTransfer.parseKey("1234"),"weak/short key");
        System.out.println("PASS: encrypted profile round trip, wrong key, tamper, truncation, bounds and invalid vectors");
    }
}
