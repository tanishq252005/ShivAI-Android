package com.shivai.memory;

import java.io.*;
import java.util.*;
import java.util.regex.*;

/** Tiny trained linear classifier with evidence-preserving extractive notes.
 *  No network, generative rewriting or unverified facts. */
final class NoteEngine {
    private static final Pattern TOKEN=Pattern.compile("[A-Za-z0-9\\u0900-\\u097F]+");
    private static final Pattern LEAD=Pattern.compile("(?iu)^(?:(?:um+|uh+|erm+|hmm+|actually|basically|you know|so anyway|i mean)\\b[\\s,;:.-]*)+");
    private static final Pattern HESITATION=Pattern.compile("(?iu)\\b(?:um+|uh+|erm+|hmm+)\\b[\\s,]*");
    private static final Pattern TIMING=Pattern.compile("(?iu)\\b(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday|tomorrow|tonight|next week|next month|by today|today|deadline|kal|aaj|somvaar)\\b|(?:सोमवार|मंगलवार|बुधवार|गुरुवार|शुक्रवार|शनिवार|रविवार|कल|आज|अंतिम तारीख|अगले महीने)");
    private static final Pattern SELF=Pattern.compile("(?iu)^(?:hello\\s+|hi\\s+)?(?:my name is|i am called|i'm called|mera naam|मेरा नाम)\\b");
    private final Map<String,double[]> weights = new HashMap<>();
    private String[] labels;
    private double[] bias;
    private static final Pattern CORRECTION=Pattern.compile("(?iu)^(?:no[, ]+|actually[, ]+|sorry[, ]+|instead[, ]+|rather[, ]+|correction\\b|wait[, ]+|make it\\b|नहीं[, ]+|बल्कि\\b|nahi[, ]+)"); 
    private static final Pattern QUALIFIED=Pattern.compile("(?iu)\\b(?:maybe|might|could|possibly|probably|tentative|if|unless|assuming|provided that|not|never|no|don['’]t|won['’]t|cannot|nahi|nahin)\\b|नहीं|मत|शायद|अगर|यदि");
    private static final Pattern AMOUNT=Pattern.compile("(?iu)(?:[0-9०-९]|rupees|rs\\.?|inr|dollars|thousand|lakh|crore|hundred|रुपये|रुपए|हजार|लाख)");
    private static final Pattern ACTION_CUE=Pattern.compile("(?iu)\\b(?:please|need to|have to|must|should|will send|will submit|will review|will complete|will finish|will share|will arrange|follow up|make sure|remember to|kr dena|kar dena|bhej dena|karna hai|bhejna hai)\\b|कृपया|भेज देना|करना है|पूरा करना");
    private static final Pattern DECISION_CUE=Pattern.compile("(?iu)\\b(?:we agreed|we decided|we have decided|approved|finalized|finalised|confirmed|settled on|decided to|decided that|tay kiya|final kar diya)\\b|तय किया|निर्णय लिया|मंजूर किया");
    private static final Pattern FACT_CUE=Pattern.compile("(?iu)\\b(?:budget|cost|price|deadline|due date|meeting starts|meeting is|meeting at|status|issue|requirement|total|invoice)\\b|बजट|समय|रुपये|रुपए|समस्या");
    private static final Pattern QUESTION=Pattern.compile("(?iu)[?？]$|^(?:what|when|where|why|who|how|is there|are we|can we|could we|should we|kya|क्या)\\b");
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
        List<String> tokens=words(t);if(SELF.matcher(t).find())return null;
        if(CORRECTION.matcher(raw.trim()).find())return new Note(lineId,seconds,"Correction — review earlier statement",t,TIMING.matcher(t).find(),1.4);
        boolean timed=TIMING.matcher(t).find();
        if(CriticalFacts.conflictingCurrency(t))return new Note(lineId,seconds,"Conflicting currency — review",t,timed,1.4);
        boolean question=QUESTION.matcher(t).find();
        boolean action=ACTION_CUE.matcher(t).find(),decision=DECISION_CUE.matcher(t).find(),fact=FACT_CUE.matcher(t).find();
        boolean qualified=QUALIFIED.matcher(t).find();
        if(tokens.size()>=3&&(action||decision||fact)){
            String category=question?"Open question":qualified?"Qualified statement — review":decision?"Possible decision":action?"Possible action":"Key point";
            return new Note(lineId,seconds,category,t,timed,1.05+(timed?.23:0));
        }
        if(tokens.size()<=4&&AMOUNT.matcher(t).find())return new Note(lineId,seconds,"Context needed",t,TIMING.matcher(t).find(),.9);
        if(tokens.size()<3){if(TIMING.matcher(t).find()||AMOUNT.matcher(t).find())return new Note(lineId,seconds,"Context needed",t,TIMING.matcher(t).find(),.9);return null;}
        Prediction p=predict(t);boolean timing=TIMING.matcher(t).find();
        // Avoid assigning a category solely from model priors or one matched token.
        if(p.matched<2){if(AMOUNT.matcher(t).find())return new Note(lineId,seconds,"Context needed",t,timing,.8);return null;}
        if("chatter".equals(p.label))return null;
        if(p.score<.46&&!timing)return null;
        String category=p.score>=.53&&"action".equals(p.label)?"Possible action":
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
            if(!correction.category.equals("Correction — review earlier statement"))continue;
            Note earlier=result.get(i-1);
            if(correction.seconds-earlier.seconds<=45 &&
                    !earlier.category.contains("review") &&
                    !earlier.category.equals("Open question")){
                result.set(i-1,new Note(earlier.lineId,earlier.seconds,
                        "Earlier statement — review nearby correction",
                        earlier.text,earlier.timing,earlier.priority));
            }
        }
        return result;
    }
}

