package com.shivai.memory;

import java.util.Objects;

/** Explicit review of exact, currently visible passages. A suggested cluster
 * is never an identity by itself; a correction applies only to reviewed rows. */
final class SpeakerReview {
    static final int MAX_BATCH=12;
    static final class Passage {
        final long id;
        final String key,kind,name,candidate,text,alternative,original;
        final boolean edited;
        Passage(long id,String key,String kind,String name,String candidate,String text,String alternative,String original,boolean edited){
            this.id=id;this.key=key;this.kind=kind;this.name=name;this.candidate=candidate;this.text=text;this.alternative=alternative;this.original=original;this.edited=edited;
        }
        boolean eligible(){
            if(id<=0||key==null||edited||!"Unknown speaker".equals(name)||alternative!=null||text==null||text.trim().isEmpty())return false;
            if(key.startsWith("person:"))return "high".equals(kind)&&candidate!=null;
            if(key.startsWith("session:"))return ("intro".equals(kind)||"intro_match".equals(kind))&&candidate!=null;
            return key.startsWith("unknown:")&&kind==null&&candidate==null;
        }
        boolean same(Passage current){
            return current!=null&&id==current.id&&current.eligible()&&eligible()
                &&Objects.equals(key,current.key)&&Objects.equals(kind,current.kind)
                &&Objects.equals(candidate,current.candidate)&&Objects.equals(text,current.text)
                &&Objects.equals(original,current.original);
        }
    }
    static boolean validName(String name){
        if(name==null||name.trim().isEmpty()||name.trim().length()>80||"Unknown speaker".equalsIgnoreCase(name.trim()))return false;
        for(int i=0;i<name.length();i++)if(Character.isISOControl(name.charAt(i)))return false;
        return true;
    }
}
