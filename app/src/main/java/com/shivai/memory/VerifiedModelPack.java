package com.shivai.memory;

import java.io.*;
import java.security.*;

/** Only import the exact released, pinned model bytes. Never unpack arbitrary files. */
final class VerifiedModelPack {
    static void copy(InputStream input,File staging,long expectedSize,String sha256)throws IOException{
        if(input==null||expectedSize<=0)throw new IOException("Missing model pack");
        final MessageDigest digest;
        try{digest=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new IOException("Digest unavailable",e);}
        boolean trusted=false;
        try{
            long total=0;
            try(OutputStream out=new BufferedOutputStream(new FileOutputStream(staging))){
                byte[] buffer=new byte[65536];int n;
                while((n=input.read(buffer))!=-1){
                    if(n==0)continue;total+=n;if(total>expectedSize)throw new IOException("Unexpected model size");
                    digest.update(buffer,0,n);out.write(buffer,0,n);
                }
            }
            StringBuilder hex=new StringBuilder(64);
            for(byte b:digest.digest()){int v=b&255;hex.append(Character.forDigit(v>>>4,16));hex.append(Character.forDigit(v&15,16));}
            if(total!=expectedSize||!hex.toString().equalsIgnoreCase(sha256))throw new IOException("Model checksum mismatch");
            trusted=true;
        }finally{if(!trusted)staging.delete();}
    }
}
