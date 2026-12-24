package com.shivai.memory;

import java.util.Locale;

/** A meeting code: the server's id for the locked file, then the private key,
 * which only the two phones ever see. */
final class MeetingCode {
    private MeetingCode(){}
    static String code(String id,String key){return id+"-"+key;}
    /** @return {id, key}, or null if it is not a whole code */
    static String[] split(String code){
        String c=code.trim().replaceAll("\\s+","");
        if(c.length()<18||c.charAt(16)!='-')return null;
        String id=c.substring(0,16).toLowerCase(Locale.ROOT);
        if(!id.matches("[a-km-np-z2-9]{16}"))return null;
        return new String[]{id,c.substring(17)};
    }
}
