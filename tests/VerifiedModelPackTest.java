package com.shivai.memory;
import java.io.*;
import java.nio.file.Files;
public class VerifiedModelPackTest {
    static final String HASH="ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        File f=File.createTempFile("shivai-model-test",".partial");
        try{
            VerifiedModelPack.copy(new ByteArrayInputStream(new byte[]{97,98,99}),f,3,HASH);check(Files.readAllBytes(f.toPath()).length==3);
            for(byte[] input:new byte[][]{{97,98},{97,98,100},{97,98,99,100}}){
                try{VerifiedModelPack.copy(new ByteArrayInputStream(input),f,3,HASH);throw new AssertionError("Bad pack accepted");}
                catch(IOException e){check(!f.exists());}
            }
        }finally{f.delete();}
        System.out.println("PASS: exact model hash, wrong contents, truncated and oversized pack rejection");
    }
}
