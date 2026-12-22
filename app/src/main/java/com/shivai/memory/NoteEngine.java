package com.shivai.memory;

import java.io.*;
import java.util.*;
import java.util.regex.*;

/** Tiny trained linear classifier with evidence-preserving extractive notes.
 *  No network, generative rewriting or unverified facts. */
final class NoteEngine {
    private static final Pattern TOKEN=Pattern.compile("[A-Za-z0-9\\u0900-\\u097F\\u200c\\u200d]+");
    private static final Pattern LEAD=Pattern.compile("(?iu)^(?:(?:um+|uh+|erm+|hmm+|actually|basically|you know|so anyway|i mean)\\b[\\s,;:.-]*)+");
    private static final Pattern HESITATION=Pattern.compile("(?iu)\\b(?:um+|uh+|erm+|hmm+)\\b[\\s,]*");
    private static final Pattern TIMING=Pattern.compile("(?iu)\\b(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday|tomorrow|tonight|next week|next month|by today|today|deadline|kal|aaj|somvaar)\\b|(?:सोमवार|मंगलवार|बुधवार|गुरुवार|शुक्रवार|शनिवार|रविवार|कल|आज|अंतिम तारीख|अगले महीने)");
    private static final Pattern SELF=Pattern.compile("(?iu)^(?:hello\\s+|hi\\s+)?(?:my name is|i am called|i'm called|mera naam|मेरा नाम)\\b");
    private final Map<String,double[]> weights = new HashMap<>();
    private String[] labels;
    private double[] bias;
    private static final Pattern CORRECTION=Pattern.compile("(?iu)^(?:no[, ]+|actually[, ]+|sorry[, ]+|instead[, ]+|rather[, ]+|correction\\b|wait[, ]+|make (?:it|that)\\b|scratch that\\b|let me correct\\b|i take that back\\b|change (?:it|that) to\\b|not [\\p{L}0-9]+[, ]+(?:but |it(?:'s| is) )?|i meant\\b|matlab\\b|mera matlab\\b|balki\\b|नहीं[, ]+|बल्कि\\b|nahi[, ]+)"); 
    private static final Pattern QUALIFIED=Pattern.compile("(?iu)\\b(?:maybe|might|could|possibly|probably|tentative|if|unless|assuming|provided that|not|never|no|don['’]t|won['’]t|cannot|nahi|nahin)\\b|नहीं|मत|शायद|अगर|यदि");
    private static final Pattern AMOUNT=Pattern.compile("(?iu)[0-9०-९]|(?<![\\p{L}\\p{M}])(?:rupees?|rs\\.?|inr|dollars?|thousand|lakhs?|crores?|hundred|रुपये|रुपए|रुपया|हजार|हज़ार|लाख|करोड़)(?![\\p{L}\\p{M}])");
    private static final Pattern ACTION_CUE=Pattern.compile("(?iu)\\b(?:please|need to|have to|must|should|will send|will submit|will review|will complete|will finish|will share|will arrange|follow up|make sure|remember to|kr dena|kar dena|bhej dena|karna hai|bhejna hai)\\b|कृपया|भेज देना|करना है|पूरा करना|(?:भेज|कर|दे|बता|बुला|बना|रख|मँगवा|मंगवा|करवा|बुक कर|ले) ?(?:देना|दो|दीजिए|दीजिएगा|लेना|लो)(?![\\p{L}\\p{M}])|[\\p{L}\\p{M}]+(?:ना|नी|ने) (?:है|हैं|होगा|होगी|पड़ेगा|पड़ेगी|चाहिए)(?![\\p{L}\\p{M}])(?! (?:कि|या|क्या))|\\b(?:bhej|kar|de|bata|bula|bana) (?:do|dena|dijiye|lena)\\b|\\b(?:dena|bhejna|karna|lena|bulana|banana) (?:hai|hoga|padega)\\b");
    /** Something expected that has not happened. */
    private static final Pattern PENDING=Pattern.compile("(?iu)(?:अभी तक|अब तक|still|yet|abhi tak|ab tak)(?![\\p{L}\\p{M}]).*(?:नहीं|not|nahi|pending)|(?:नहीं|not|nahi|haven't|hasn't).*(?:अभी तक|अब तक|yet|abhi tak)|(?<![\\p{L}\\p{M}])pending(?![\\p{L}\\p{M}])");
    private static final Pattern DECISION_CUE=Pattern.compile("(?iu)\\b(?:we agreed|we decided|we have decided|approved|finalized|finalised|confirmed|settled on|decided to|decided that|tay kiya|final kar diya)\\b|तय किया|तय हुआ|निर्णय लिया|मंजूर किया|मंज़ूर किया|(?:decide|final|finalize|approve|confirm) (?:किया|की|कर दिया|कर लिया|हुआ|हो गया|हो गई)");
    private static final Pattern FACT_CUE=Pattern.compile("(?iu)\\b(?:budget|cost|price|deadline|due date|meeting starts|meeting is|meeting at|status|issue|requirement|total|invoice)\\b|बजट|समय|रुपये|रुपए|समस्या|\\b(?:allerg(?:y|ic)|birthday|anniversary|appointment|medicine|prescription|blood group|emergency contact|flight|rent)\\b");
    private static final Pattern QUESTION=Pattern.compile("(?iu)[?？]$|^(?:what|when|where|why|who|how|is there|are we|can we|could we|should we|kya)\\b|^(?:क्या|कब|कहाँ|कहां|कौन|क्यों|कैसे|कितना|कितने|कितनी)(?![\\p{L}\\p{M}])|(?<![\\p{L}\\p{M}])(?:कब|कहाँ|कहां|कौन|क्यों|कैसे|कितना|कितने|कितनी|कौनसा|कौनसी) .{0,40}(?:है|हैं|होगा|होगी|करें|करेंगे)[.]?$");
    /** A change of value inside one sentence: "Monday, sorry, Tuesday". */
    private static final Pattern INLINE=Pattern.compile("(?iu)[, ]+(?:sorry|no wait|wait no|i mean|i meant|make that|or rather|scratch that|no no|nahi nahi|matlab|मतलब)[, ]+");
    private static final Pattern DAY=Pattern.compile("(?iu)\\b(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday|today|tomorrow|january|february|march|april|may|june|july|august|september|october|november|december|kal|aaj|som(?:vaa?r)|mangal(?:vaa?r)?|budh(?:vaa?r)|guru(?:vaa?r)|shukra(?:vaa?r)|shani(?:vaa?r)|ravi(?:vaa?r))\\b|(?:सोमवार|मंगलवार|बुधवार|गुरुवार|शुक्रवार|शनिवार|रविवार|कल|आज)|[0-9]{1,2}:[0-9]{2}|\\b[0-9]{1,2}\\s*(?:am|pm|baje)\\b");
    private static final Pattern SUBJECT=Pattern.compile("(?iu)([\\p{L}\\p{M}]+)?\\s*\\b(budget|cost|price|deadline|due date|meeting|launch|rent|salary|fee|fees|invoice|delivery|flight|appointment|interview|total|payment|discount|event|demo|review)\\b");
    private static final Set<String> PLAIN_WORDS=new HashSet<>(Arrays.asList("the a an our my your his her their this that is was and so now new final actually".split(" ")));
    private static final Set<String> ANOTHER=new HashSet<>(Arrays.asList("other","another","second","next","last","previous","old","first"));
    /** Seconds within which two values for one subject count as a change. */
    static final long CHANGE_WINDOW=15*60;
    static final String CHANGED="Changed value — review",CORRECTED="Correction — review earlier statement",SUPERSEDED="Earlier statement — review nearby correction";
    /** 'd' for a day, date or time, 'a' for an amount, 0 for neither. */
    static char valueType(String t){if(DAY.matcher(t).find())return 'd';for(String x:CriticalFacts.tokens(t))if(x.startsWith("#"))return 'a';return 0;}
    static List<String> values(String t,char type){
        List<String> out=new ArrayList<>();
        if(type=='d'){Matcher m=DAY.matcher(t);while(m.find())out.add(m.group().toLowerCase(Locale.ROOT).replaceAll("\\s+",""));}
        if(type=='a'||type=='d')for(String x:CriticalFacts.tokens(t))if(x.startsWith("#"))out.add(x);
        return out;
    }
    private static String[] subject(String t){
        Matcher m=SUBJECT.matcher(t);if(!m.find())return null;
        String before=m.group(1)==null?"":m.group(1).toLowerCase(Locale.ROOT);
        return new String[]{m.group(2).toLowerCase(Locale.ROOT),PLAIN_WORDS.contains(before)?"":before};
    }
    private static final Pattern ANCHOR=Pattern.compile("(?iu)(?<![\\p{L}\\p{M}])(?:we|we'll|we're|we've|us|our|you|your|let's|i'll|i will|i need|i have to|team|client|customer|vendor|boss|manager|project|report|meeting|deadline|budget|cost|price|payment|invoice|salary|rent|fee|fees|order|delivery|launch|release|app|server|design|plan|proposal|contract|document|file|email|call|office|account|sales|target|data|test|bug|issue|problem|risk|appointment|interview|booking|ticket|hum|humne|hamne|hamara|hamari|humara|humari|aap|aapko|tum|tumhe|हम|हमने|हमें|हमारा|हमारी|आप|आपको|तुम|तुम्हें|टीम|क्लाइंट|ग्राहक|प्रोजेक्ट|परियोजना|रिपोर्ट|मीटिंग|बैठक|बजट|लागत|कीमत|पेमेंट|भुगतान|बिल|किराया|ऑर्डर|डिलीवरी|लॉन्च|ऐप|सर्वर|डिजाइन|योजना|अनुबंध|फाइल|ईमेल|कॉल|ऑफिस|कार्यालय|समस्या|टेस्टिंग|काम|kaam|kam|paisa|paise|पैसे|पैसा)(?![\\p{L}\\p{M}])");
    static final class Prediction { final String label; final double score; final int matched;
        Prediction(String l,double s,int n){label=l;score=s;matched=n;}
    }
    static final class Note {
        final long lineId, seconds; final String category, text; final boolean timing; final double priority;
        Note(long id,long s,String c,String t,boolean d,double p){lineId=id;seconds=s;category=c;text=t;timing=d;priority=p;}
    }
    NoteEngine(InputStream source) throws IOException {
        try(BufferedReader in=new BufferedReader(new InputStreamReader(source,"UTF-8"))){
            String line=in.readLine();if(line==null)throw new IOException("Missing note model");
            String[] head=line.split("\\t");if(head.length!=5||!"shivai-notes-v1".equals(head[0]))throw new IOException("Invalid note model");
            labels=Arrays.copyOfRange(head,1,head.length);
            line=in.readLine();if(line==null||!line.startsWith("bias\t"))throw new IOException("Missing model intercept");
            bias=row(line);
            while((line=in.readLine())!=null){int tab=line.indexOf('\t');if(tab>0)weights.put(line.substring(0,tab),row(line));}
            if(weights.size()<100)throw new IOException("Incomplete note model");
        }
    }
    double[] row(String s)throws IOException{String[] v=s.split("\\t");if(v.length!=labels.length+1)throw new IOException("Invalid note weights");double[] r=new double[labels.length];try{for(int i=0;i<r.length;i++){r[i]=Double.parseDouble(v[i+1]);if(Double.isInfinite(r[i])||Double.isNaN(r[i]))throw new NumberFormatException();}}catch(NumberFormatException e){throw new IOException("Invalid model weight",e);}return r;}
    static List<String> words(String s){List<String> out=new ArrayList<>();Matcher m=TOKEN.matcher(s.toLowerCase(Locale.ROOT));while(m.find())out.add(m.group());return out;}
    Prediction predict(String text){
        double[] z=bias.clone();List<String> tokens=words(text);Set<String> features=new HashSet<>(tokens);
        for(int i=1;i<tokens.size();i++)features.add(tokens.get(i-1)+" "+tokens.get(i));
        int matched=0;
        for(String key:features){double[] w=weights.get(key);if(w==null)continue;matched++;for(int i=0;i<z.length;i++)z[i]+=w[i];}
        int top=0;for(int i=1;i<z.length;i++)if(z[i]>z[top])top=i;
        double sum=0;for(double v:z)sum+=Math.exp(v-z[top]);
        return new Prediction(labels[top],1.0/sum,matched);
    }
    static String clean(String input){
        String t=LEAD.matcher(input.trim()).replaceFirst("");
        // Drop conversational scaffolding, but keep maybe/probably/not and other qualifiers.
        t=t.replaceFirst("(?iu)^i was thinking that\\s+","").trim();
        t=HESITATION.matcher(t).replaceAll(" ").replaceAll("\\s+"," ").trim();
        if(t.isEmpty())return "";
        if(t.charAt(0)>='a'&&t.charAt(0)<='z')t=Character.toUpperCase(t.charAt(0))+t.substring(1);
        if(!t.matches("(?s).*[.!?।]$"))t+=".";
        return t;
    }
    Note note(long lineId,long seconds,String raw){
        if(raw==null)return null;String t=clean(raw);
        if(SELF.matcher(t).find()){
            // Remove only the introduction, never what follows it.
            String[] parts=t.split("[,;]\\s*",2);
            if(parts.length==2&&words(parts[1]).size()>=2)t=clean(parts[1].replaceFirst("(?iu)^(?:and|but|so|aur|lekin)\\s+",""));
            else if(words(t).size()<=6)return null;
        }
        List<String> tokens=words(t);
        Matcher fix=CORRECTION.matcher(raw.trim());
        // "Not Monday, Tuesday" corrects a value; "Not like hers" corrects nothing.
        boolean corrected=fix.find()&&(!fix.group().trim().toLowerCase(Locale.ROOT).startsWith("not ")||valueType(raw)!=0)||raw.trim().matches("(?iu)^i mean\\b.*")&&words(raw).size()<=6&&valueType(raw)!=0;
        if(!corrected){Matcher in=INLINE.matcher(raw);corrected=in.find()&&valueType(raw.substring(0,in.start()))!=0&&valueType(raw.substring(in.end()))!=0;}
        if(corrected)return new Note(lineId,seconds,CORRECTED,t,TIMING.matcher(t).find(),1.4);
        boolean timed=TIMING.matcher(t).find();
        if(CriticalFacts.conflictingCurrency(t))return new Note(lineId,seconds,"Conflicting currency — review",t,timed,1.4);
        if(AmountText.doubtful(t))return new Note(lineId,seconds,"Unclear amount — review",t,timed,1.4);
        boolean question=QUESTION.matcher(t).find();
        boolean action=ACTION_CUE.matcher(t).find(),decision=DECISION_CUE.matcher(t).find(),pending=PENDING.matcher(t).find(),fact=FACT_CUE.matcher(t).find()||pending||question&&SUBJECT.matcher(t).find();
        boolean qualified=QUALIFIED.matcher(t).find();
        if(tokens.size()>=3&&(action||decision||fact)){
            String category=question?"Open question":pending?"Key point":qualified?"Qualified statement — review":decision?"Possible decision":action?"Possible action":"Key point";
            return new Note(lineId,seconds,category,t,timed,1.05+(timed?.23:0));
        }
        if(tokens.size()<=4&&AMOUNT.matcher(t).find())return new Note(lineId,seconds,"Context needed",t,TIMING.matcher(t).find(),.9);
        if(tokens.size()<3){if(TIMING.matcher(t).find()||AMOUNT.matcher(t).find())return new Note(lineId,seconds,"Context needed",t,TIMING.matcher(t).find(),.9);return null;}
        Prediction p=predict(t);boolean timing=TIMING.matcher(t).find();
        // Without a clear cue the small model guesses on everyday sentences
        // ("It takes heat to bring out the odor"). It must also have something a
        // meeting note is about: a time, an amount, work, or the people present.
        if(!timing&&!AMOUNT.matcher(t).find()&&!ANCHOR.matcher(t).find())return null;
        // Avoid assigning a category solely from model priors or one matched token.
        if(p.matched<2){if(AMOUNT.matcher(t).find())return new Note(lineId,seconds,"Context needed",t,timing,.8);return null;}
        if("chatter".equals(p.label))return null;
        if(p.score<.46&&!timing)return null;
        boolean past=t.matches("(?iu)^(?:i|we|he|she|they)\\s+(?:had|was|were|went|ate|did|saw|came|got|met|took|enjoyed|watched|slept)\\b.*");
        if(past&&!timing&&!AMOUNT.matcher(t).find())return null;
        String category=p.score>=.53&&!past&&"action".equals(p.label)?"Possible action":
                        p.score>=.53&&"decision".equals(p.label)?"Possible decision":"Key point";
        if(question)category="Open question";
        else if(QUALIFIED.matcher(t).find())category="Qualified statement — review";
        return new Note(lineId,seconds,category,t,timing,p.score+(timing?.23:0)+("Key point".equals(category)?0:.12));
    }
    List<Note> notesForLine(long lineId,long seconds,String raw){
        List<Note> out=new ArrayList<>();
        if(raw==null)return out;
        for(String sentence:raw.split("(?<=[.!?।])\\s+|[\\r\\n]+")){
            String part=sentence.trim();
            NameDetector.Intro intro=NameDetector.find(part);
            if(intro!=null&&!intro.weakSyntax&&part.substring(0,intro.start).matches("(?iu)^(?:(?:hi|hello|hey|namaste|नमस्ते)[, ]*)?$")){
                // Keep subsequent content if a self-introduction is followed by further speech.
                part=part.substring(intro.end).replaceFirst("^[\\s,.;:।-]*(?iu:and\\s+|aur\\s+|है\\s*|hai\\s+)?","").trim();
            }
            Note n=note(lineId,seconds,part);if(n!=null)out.add(n);
        }
        return out;
    }
    static String group(Note n,boolean disputed){
        if(disputed||n.category.contains("review")||n.category.equals("Context needed")||n.category.equals("Open question"))return "Needs review";
        if(n.category.equals("Possible action"))return "Action items";
        if(n.category.equals("Possible decision"))return "Decisions";
        return "Key facts";
    }
    private static Note relabel(Note n,String category){return new Note(n.lineId,n.seconds,category,n.text,n.timing,n.priority);}
    static List<Note> select(List<Note> notes){
        // De-duplicate exact extracted evidence within the same line; do not merge speakers.
        List<Note> result=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(Note note:notes)if(seen.add(note.lineId+"\u001f"+note.text.trim().toLowerCase(Locale.ROOT)))result.add(note);
        // Keep all selected evidence; paginate the UI rather than hiding additional items.
        Collections.sort(result,(a,b)->Long.compare(a.seconds,b.seconds));
        // Do not silently treat an earlier statement as a confirmed commitment
        // when a nearby explicit correction may supersede it. Preserve both
        // pieces of evidence; the user resolves any ambiguity.
        for(int i=1;i<result.size();i++){
            Note correction=result.get(i);
            if(!correction.category.equals(CORRECTED))continue;
            // "No, make it 10 March" corrects the last date, not the last amount.
            char type=valueType(correction.text);int target=-1;
            for(int k=i-1;k>=0&&correction.seconds-result.get(k).seconds<=45;k--){
                Note earlier=result.get(k);if(earlier.category.equals(CORRECTED))continue;
                if(type!=0&&valueType(earlier.text)==type){target=k;break;}
            }
            if(target<0){int k=i-1;while(k>=0&&result.get(k).category.equals(CORRECTED))k--;if(k>=0&&correction.seconds-result.get(k).seconds<=45)target=k;}
            if(target<0)continue;
            Note earlier=result.get(target);
            if(!earlier.category.contains("review")&&!earlier.category.equals("Open question"))result.set(target,relabel(earlier,SUPERSEDED));
        }
        // The same subject given two different values within a few minutes, without
        // the word "correction". Each note is read once; only nearby notes are compared.
        int n=result.size();String[][] subjects=new String[n][];char[] types=new char[n];List<List<String>> vals=new ArrayList<>(n);
        for(int i=0;i<n;i++){String t=result.get(i).text;subjects[i]=subject(t);types[i]=subjects[i]==null?0:valueType(t);vals.add(types[i]==0?null:values(t,types[i]));}
        boolean[] changed=new boolean[n];
        for(int i=0;i<n;i++){
            String[] x=subjects[i];if(x==null||types[i]==0)continue;
            for(int k=i+1;k<n&&result.get(k).seconds-result.get(i).seconds<=CHANGE_WINDOW;k++){
                String[] y=subjects[k];
                if(y==null||types[k]!=types[i]||!x[0].equals(y[0])||!x[1].isEmpty()&&!y[1].isEmpty()&&!x[1].equals(y[1])||!x[1].equals(y[1])&&(ANOTHER.contains(x[1])||ANOTHER.contains(y[1])))continue;
                if(!vals.get(i).equals(vals.get(k))){changed[i]=true;changed[k]=true;}
            }
        }
        for(int i=0;i<n;i++){Note a=result.get(i);if(changed[i]&&!a.category.contains("review")&&!a.category.equals("Open question"))result.set(i,relabel(a,CHANGED));}
        return result;
    }
}

