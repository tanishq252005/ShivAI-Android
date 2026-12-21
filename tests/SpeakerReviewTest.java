package com.shivai.memory;
public class SpeakerReviewTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    static SpeakerReview.Passage p(long id,String key,String kind,String candidate,String words,String alt,boolean edited){
        return new SpeakerReview.Passage(id,key,kind,"Unknown speaker",candidate,words,alt,null,edited);
    }
    public static void main(String[] args){
        SpeakerReview.Passage a=p(1,"session:0","intro_match","Rahul","Send the report.",null,false);
        check(a.eligible()&&a.same(p(1,"session:0","intro_match","Rahul","Send the report.",null,false)));
        check(!a.same(p(2,"session:0","intro_match","Rahul","Send the report.",null,false)));
        check(!a.same(p(1,"session:0","intro_match","Rahul","Send another report.",null,false)));
        check(!a.same(p(1,"session:1","intro_match","Rahul","Send the report.",null,false)));
        check(!a.same(p(1,"session:0","intro_match","Rahul","Send the report.",null,true)));
        check(!p(1,"person:1","shared_match","Rahul","Send.",null,false).eligible());
        check(!p(1,"person:1","high","Rahul","Send.","Do not send.",false).eligible());
        check(p(1,"unknown:1",null,null,"Send.",null,false).eligible());
        check(SpeakerReview.validName("राहुल")&&!SpeakerReview.validName("Unknown speaker")&&!SpeakerReview.validName("A\nB"));
        System.out.println("PASS: explicit group review rejects stale, edited, disputed, ambiguous and shared matches");
    }
}
