package com.shivai.memory;

/** Meeting codes: the server's id plus the private key, typed on the other phone. */
public final class MeetingCodeTest {
    public static void main(String[] a){
        int f=0;
        String[] p=MeetingCode.split("  abcdefghijkmnpqr-AAAA-BBBB-CCCC ");
        if(p==null||!p[0].equals("abcdefghijkmnpqr")||!p[1].equals("AAAA-BBBB-CCCC")){f++;System.out.println("  FAIL split");}
        if(MeetingCode.split("short-AAAA")!=null){f++;System.out.println("  FAIL short id");}
        if(!MeetingCode.code("abcdefghijkmnpqr","K").equals("abcdefghijkmnpqr-K")){f++;System.out.println("  FAIL code");}
        System.out.println(f==0?"MeetingCodeTest passed":"MeetingCodeTest: "+f+" failure(s)");if(f>0)System.exit(1);
    }
}
