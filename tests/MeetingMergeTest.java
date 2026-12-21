package com.shivai.memory;

import java.util.*;

/** Several phones in one room, each knowing only its owner's voice. */
public final class MeetingMergeTest {
    private static void require(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static MeetingMerge.Line l(long s,String t,String owner){return new MeetingMerge.Line(s,t,null,owner,null,null);}
    private static final String[] PEOPLE={"Asha","Ravi","Meera","Kabir","Zoya"};
    private static final String[] TOPICS={"the launch date should move to the second week of March","our budget for travel is forty thousand rupees this quarter","please send the signed contract before Friday evening","I spoke with the printing vendor about new packaging samples","the website needs a faster checkout page for mobile users","we have not received payment from the northern region","training for the new staff begins on Tuesday morning","can someone book the conference hall for the annual event","the warehouse in Pune is running low on spare parts","let us keep the old logo until customers approve the change","design feedback from the client was mostly positive yesterday","I will prepare the hiring plan for two more engineers","electricity costs went up by twelve percent since June","the delivery partner lost three parcels last weekend","marketing wants a short video for the festival campaign"};
    /** One phone: own offset, weaker hearing of other people, misheard and missed words. */
    static List<MeetingMerge.Line> phone(int owner,int count,long offset,Random r){
        List<MeetingMerge.Line> out=new ArrayList<>();
        for(int i=0;i<count;i++){
            int who=i%PEOPLE.length;boolean mine=who==owner;
            if(!mine&&r.nextDouble()<.10)continue;
            StringBuilder s=new StringBuilder();
            for(String w:TOPICS[i%TOPICS.length].split(" ")){double p=r.nextDouble(),bad=mine?.03:.15;if(p<bad/2)continue;if(s.length()>0)s.append(' ');s.append(p<bad?"mumble":w);}
            long at=100+i*9+offset+r.nextInt(3)-1;
            if(at>=0)out.add(l(at,s.toString(),mine&&r.nextDouble()<.9?PEOPLE[owner]:null));
        }
        return out;
    }
    public static void main(String[] args)throws Exception{
        // Clocks differ, both phones hear everything.
        List<MeetingMerge.Line> a=Arrays.asList(l(5,"we should move the launch to March","Asha"),l(12,"the budget is eight thousand rupees",null),l(20,"please send the final contract today","Asha"));
        List<MeetingMerge.Line> b=Arrays.asList(l(47,"we should move the lunch to March",null),l(54,"the budget is eighty thousand rupees","Ravi"),l(62,"please send final contract today",null));
        MeetingMerge.Result m=MeetingMerge.merge(a,b);
        require(m!=null&&m.lines.size()==3&&m.matched==3&&m.offset==-42,"same meeting lined up without trusting clocks");
        require("Asha".equals(m.lines.get(0).owner)&&m.lines.get(0).text.contains("launch"),"owner's phone supplies her words");
        require("Ravi".equals(m.lines.get(1).owner)&&m.lines.get(1).text.contains("eighty"),"second owner's phone supplies his words");
        require(m.lines.get(1).alternative!=null&&m.lines.get(1).alternative.contains("eight thousand"),"different amounts kept for review");
        // Both phones claim the same passage.
        MeetingMerge.Result clash=MeetingMerge.merge(a,Arrays.asList(l(5,"we should move the launch to March","Ravi"),l(12,"the budget is eight thousand rupees",null),l(20,"please send the final contract today",null)));
        require(clash.conflicts==1&&clash.lines.get(0).conflict&&clash.lines.get(0).owner==null&&"Asha / Ravi".equals(clash.lines.get(0).suggested),"two claims never pick a winner");
        // User-confirmed name on one phone survives.
        MeetingMerge.Result named=MeetingMerge.merge(Arrays.asList(new MeetingMerge.Line(5,"we should move the launch to March","Priya",null,null,null),a.get(1),a.get(2)),b);
        require("Priya".equals(named.lines.get(0).confirmed),"confirmed name kept");
        // One long passage on one phone, two on the other.
        MeetingMerge.Result split=MeetingMerge.merge(a,Arrays.asList(l(5,"we should move the launch to March",null),l(12,"the budget is eight thousand rupees please send the final contract today",null)));
        require(split!=null&&split.lines.size()==3,"different passage breaks do not duplicate speech");
        // Short replies are not joined unless they are at the same moment.
        List<MeetingMerge.Line> x=new ArrayList<>(a),y=new ArrayList<>(a);x.add(l(30,"yes okay",null));y.add(l(40,"yes okay",null));
        require(MeetingMerge.merge(x,y).lines.size()==5,"separate short replies stay separate");
        require(MeetingMerge.merge(a,Arrays.asList(l(3,"the cricket match was exciting last night",null),l(9,"my sister is visiting us from Jaipur",null),l(15,"we cooked dinner together on Sunday evening",null)))==null,"different conversations are refused");
        // Five phones, combined one after another.
        Random r=new Random(41);int people=5,lines=60,right=0,wrong=0,unknown=0,runs=40,sizes=0,alone=0,aloneTotal=0,extra=0,refused=0;
        for(int run=0;run<runs;run++){
            List<List<MeetingMerge.Line>> phones=new ArrayList<>();for(int p=0;p<people;p++)phones.add(phone(p,lines,r.nextInt(240)-90,r));
            for(MeetingMerge.Line one:phones.get(0)){aloneTotal++;if(one.owner!=null)alone++;}
            List<MeetingMerge.Line> all=phones.get(0);
            for(int p=1;p<people;p++){MeetingMerge.Result step=MeetingMerge.merge(all,phones.get(p));if(step==null){refused++;continue;}all=step.lines;}
            sizes+=all.size();extra+=Math.max(0,all.size()-lines);
            for(MeetingMerge.Line one:all){
                int topic=-1;double best=0;for(int t=0;t<TOPICS.length;t++){double o=MeetingMerge.overlap(SpeechAccuracy.words(one.text),SpeechAccuracy.words(TOPICS[t]));if(o>best){best=o;topic=t;}}
                if(one.owner==null)unknown++;else if(topic>=0&&PEOPLE[topic%5].equals(one.owner))right++;else wrong++;
            }
        }
        double share=100.0*right/(right+wrong+unknown);
        System.out.printf(Locale.ROOT,"FIVE PHONES speaker known: one phone=%.0f%% combined=%.0f%% wrong=%d unknown=%d passages=%.1f/%d refused=%d%n",100.0*alone/aloneTotal,share,wrong,unknown,(double)sizes/runs,lines,refused);
        require(wrong==0&&refused==0&&share>=80&&Math.abs((double)sizes/runs-lines)<3,"five-phone combination");
        // Encrypted file.
        byte[] key=ProfileTransfer.newKey();MeetingTransfer.Meeting sent=new MeetingTransfer.Meeting("Asha","hi-in",Arrays.asList(new MeetingMerge.Line(7,"बजट आठ हज़ार रुपये है",null,"Asha",null,"alt"),b.get(0)));
        byte[] file=MeetingTransfer.seal(sent,key);MeetingTransfer.Meeting got=MeetingTransfer.open(file,key);
        require(got.lines.size()==2&&got.lines.get(0).text.equals("बजट आठ हज़ार रुपये है")&&"Asha".equals(got.owner)&&got.lines.get(1).owner==null,"round trip");
        require(!new String(file,"ISO-8859-1").contains("Asha"),"names are not readable in the file");
        int rejected=0;byte[] bad=file.clone();bad[file.length-3]^=1;
        for(byte[][] c:new byte[][][]{{bad,key},{file,ProfileTransfer.newKey()},{Arrays.copyOf(file,40),key},{new byte[0],key}})try{MeetingTransfer.open(c[0],c[1]);}catch(Exception e){rejected++;}
        require(rejected==4,"changed, cut or wrongly keyed files are refused");
        long t=System.nanoTime();MeetingMerge.merge(phone(0,400,0,r),phone(1,400,50,r));
        System.out.println("PASS: several phones combine into one conversation; one-hour merge ms="+(System.nanoTime()-t)/1000000);
    }
}
