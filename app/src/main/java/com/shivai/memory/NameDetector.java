package com.shivai.memory;

import java.util.*;
import java.util.regex.*;

/** Conservative self-introduction extraction. All results are suggestions, never enrollment. */
final class NameDetector {
    private static final Pattern EXPLICIT=Pattern.compile("(?iu)(?<![\\p{L}\\p{M}])(?:my\\s+name\\s+(?:is|['’]s)|my\\s+name['’]s|i\\s+am\\s+called|i['’]m\\s+called|call\\s+me|mera\\s+na+m(?:\\s+hai)?|मेरा\\s+नाम(?:\\s+है)?)\\s*[:,-]?\\s+");
    private static final Pattern MYSELF=Pattern.compile("(?iu)(?:^\\s*|[.!?।]\\s*|(?:hi|hello|hey|namaste)[, ]+)myself\\s+");
    private static final Pattern GREETING=Pattern.compile("(?iu)(?:^\\s*|[.!?।]\\s*)(?:hi|hello|hey|namaste|नमस्ते|good\\s+(?:morning|afternoon|evening))(?:\\s+(?:everyone|everybody|all|team|sir|madam|ma'am|guys))?[, !.-]*\\s+(?:i\\s+am|i['’]m|this\\s+is)\\s+");
    private static final Pattern BARE=Pattern.compile("(?iu)(?:^\\s*|[.!?।]\\s*)(?:i\\s+am|i['’]m|this\\s+is)\\s+");
    private static final Pattern HINGLISH=Pattern.compile("(?iu)(?:^\\s*|[.!?।]\\s*|(?:hi|hello|hey|namaste|namaskar|haan ji|ji haan|haan|ji|नमस्ते|नमस्कार|हाय|हेलो|हैलो|हलो|हाँ जी|जी हाँ|हाँ|जी)[, ]+)(?:main|mein|mai|मैं|मै)\\s+([\\p{L}\\p{M}\\u200c\\u200d]+(?:[ -][\\p{L}\\p{M}\\u200c\\u200d]+){0,2}?)\\s+(?:(?:bol|baat\\s+kar)\\s+rah[ai]\\s+|(?:बोल|बात\\s+कर)\\s+रह[ाी]\\s+)?(?:hoon|hun|hu|हूँ|हूं|हू)(?![\\p{L}\\p{M}])");
    private static final Pattern SPELLED=Pattern.compile("(?i)[a-z](?:[ .-]+[a-z]){2,15}(?=\\s*(?:$|[,;.!?]|(?:and|aur|hai|hoon|i\\s+(?:will|can|am|have))\\b))");
    private static final Pattern SPELL_FOLLOWUP=Pattern.compile("(?iu)^[,;.!?।\\s]*(?:spelled|spelt|(?:it['’]s|it\\s+is)\\s+spelled|i\\s+spell\\s+it|my\\s+name\\s+is\\s+spelled)\\s*[:,-]?\\s+([a-z](?:[ .-]+[a-z]){2,15})(?=\\s*(?:$|[,;.!?।]|(?:and|aur|i\\s+(?:will|can|am|have))\\b))");
    private static final Pattern WORD=Pattern.compile("[\\p{L}\\p{M}][\\p{L}\\p{M}\\u200c\\u200d'’.-]*");
    private static final Set<String> TITLES=new HashSet<>(Arrays.asList("dr","mr","mrs","ms","miss","prof","professor","shri","smt","er","adv","डॉ","श्री","श्रीमती"));
    /** Someone else's words, or a condition: not the speaker introducing themselves. */
    private static final Pattern REPORTED=Pattern.compile("(?iu)(?<![\\p{L}\\p{M}])(?:said|says?|saying|told|tells?|asked|asks?|wrote|writes?|thinks?|thought|claims?|claimed|believes?|if|that|when|whether|like|kaha|kehta|kehti|bola|boli|bolta|bolti|ki|agar|कहा|बोला|बोली|कि|अगर)[\\s,:\"“'‘]*$");
    private static final Set<String> LEAD_IN=new HashSet<>(Arrays.asList("hi hello hey namaste namaskar हाय हेलो हैलो हलो नमस्कार good morning afternoon evening everyone everybody all team sir madam guys so ok okay yes yeah well and um uh thank you thanks aur ji haan toh to actually नमस्ते जी हाँ हां और तो".split(" ")));
    private static final Set<String> STOP=new HashSet<>(Arrays.asList(("spelled spelt spell back later when please at on for if in after before and or but i we you he she they will would can could from am is are this that today tomorrow my your here working student hi hello thanks thank hai hoon hun aur main mein hu h nice meet good morning evening pleased glad a an the happy ready busy fine tired sorry hungry going trying looking feeling doing learning excited speaking talking meeting waiting recording calling starting stopping running studying watching listening sending making planning checking reviewing coming leaving sitting standing driving eating drinking confident sure confused interested available unavailable responsible concerned proud nervous late early online offline done finished named known not available there new unknown name someone nothing taxi doctor engineer manager founder developer teacher employee indian american okay ok बोल रहा रही से है हूँ हूं और मैं आज कल जी काम पढ़ रहा हूँ हूँगा हूं जीहां नमस्ते").split(" ")));
    // Everyday words after "call me", "main ... hoon" or "this is" describe a
    // state, place or time. They must never become a person or a voice alias.
    private static final Set<String> ORDINARY=new HashSet<>(Arrays.asList((
        "instead anyway quickly any every each over between next last this that these those then later once again asap immediately up whenever directly sometime sometimes anytime about regarding tonight now soon today first maybe if because since until till while around by with without from to via sir madam everyone everybody important urgent great awesome amazing outside inside home upstairs downstairs nearby alone free perfect correct wrong right true false serious normal "+
        "theek thik thek teek ghar pe par ko ka ke ki se tak ja jaa aa aaya aayi aaunga raha rahi rahe rha rhi rhe gaya gayi kar karta karti yahan yaha wahan waha idhar udhar andar bahar taiyaar taiyar tayyar tayar bhi hi nahi nahin khush dukhi sahi galat bilkul thoda bahut bohot abhi kal aaj saath sath aapke aapka tumhare tumhara uske unke mere hamare lekin raste market kaam pareshan bimar beemar thaka thaki akela akeli "+
        "list form file sheet register document invoice table record system computer website email account post certificate contract agreement bill receipt लिस्ट फॉर्म फाइल "+
        "monday tuesday wednesday thursday friday saturday sunday january february march june july august september october november december somvar somvaar mangalvar budhvar guruvar shukravar shanivar ravivar diwali holi eid christmas vegetarian vegan diabetic pregnant allergic missing wrongly misspelled misspelt incorrect absent listed printed written spelt included mentioned required removed added blank empty single married divorced retired unemployed sick unwell exhausted overwhelmed ill injured hurt worried scared afraid angry upset surprised shocked grateful thankful lucky unlucky certain unsure aware unaware familiar new old young tall short strong weak hopeful optimistic doubtful satisfied disappointed annoyed bored frustrated relaxed calm curious serious positive negative against ridiculous impossible possible fantastic wonderful terrible horrible strange weird interesting boring funny easy hard difficult simple complicated expensive cheap private public secret complete incomplete final optional mandatory necessary unnecessary english hindi muslim hindu christian sikh lawyer accountant designer driver nurse intern consultant director owner customer client patient tourist guest member volunteer business company office meeting report order invoice test mixed joking kidding serious "+
        "में साथ आपके आपका तुम्हारे उसके उनके मेरे हमारे लेकिन रास्ते काम ठीक घर पर पे को का के की तक जा आ आया आयी आई रहे गया गयी गई कर करता करती यहाँ यहां वहाँ वहां इधर उधर अंदर बाहर तैयार भी ही नहीं खुश दुखी सही गलत बिल्कुल बिलकुल थोड़ा बहुत अभी परेशान बीमार थका थकी अकेला अकेली ऑफिस").split(" ")));
    /** Hindi words that end a name: "मेरा नाम करण भाई ..." gives Karan, not "करण भाई". */
    private static final Set<String> HINDI_STOP=new HashSet<>(Arrays.asList("भाई मैं मै मेरा मेरी मेरे हूँ हूं हू हैं है और जी हम आप ये वो यह वह".split(" ")));
    private static boolean ordinary(String word){
        String w=word.toLowerCase(Locale.ROOT);
        String nfc=java.text.Normalizer.normalize(w,java.text.Normalizer.Form.NFC);
        // Speech models glue "है" to the next sound: "हैई", "हैाई".
        if(HINDI_STOP.contains(nfc)||nfc.startsWith("है"))return true;
        return STOP.contains(w)||ORDINARY.contains(w)||ORDINARY.contains(java.text.Normalizer.normalize(w,java.text.Normalizer.Form.NFC));
    }
    static final class Intro { final String name; final int start,end,nameStart,nameEnd; final boolean weakSyntax;
        Intro(String n,int s,int e,int ns){this(n,s,e,ns,e);}
        Intro(String n,int s,int e,int ns,int ne){this(n,s,e,ns,ne,false);}
        Intro(String n,int s,int e,int ns,int ne,boolean weak){name=n;start=s;end=e;nameStart=ns;nameEnd=ne;weakSyntax=weak;}
    }
    private static String display(String value) {
        StringBuilder b=new StringBuilder();
        for(String s:value.trim().split("\\s+")){if(b.length()>0)b.append(' ');b.append(Character.toUpperCase(s.charAt(0))).append(s.substring(1));}
        return b.toString();
    }
    /** Verbs that make what follows someone else's words, up to five words later:
     * "She told me, my name is Kritika". */
    private static final Set<String> REPORTING=new HashSet<>(Arrays.asList("said says saying told tells telling asked asks wrote writes thinks thought claims claimed believes believed replied answered announced kaha kehta kehti kahaa bola boli bolta bolti bataya batati batata कहा कहती कहता बोला बोली बोलता बताया बताती बताता".split(" ")));
    static boolean reported(String before){
        if(REPORTED.matcher(before).find())return true;
        int cut=-1;for(String stop:new String[]{".","!","?","।","\n"})cut=Math.max(cut,before.lastIndexOf(stop));
        String[] w=before.substring(cut+1).trim().split("[^\\p{L}\\p{M}]+");
        for(int i=Math.max(0,w.length-5);i<w.length;i++)if(REPORTING.contains(w[i].toLowerCase(Locale.ROOT)))return true;
        return false;
    }
    /** True when nothing but a greeting or filler comes before, within the sentence. */
    private static boolean leadIn(String text,int start){
        String before=text.substring(0,start);
        int cut=-1;for(String stop:new String[]{".","!","?","।",",",";",":","\n"})cut=Math.max(cut,before.lastIndexOf(stop));
        for(String w:before.substring(cut+1).trim().split("[^\\p{L}\\p{M}]+"))if(!w.isEmpty()&&!LEAD_IN.contains(w.toLowerCase(Locale.ROOT)))return false;
        return true;
    }
    private static Intro scan(String text, Pattern pattern, boolean requireBoundary){
        Matcher m=pattern.matcher(text);
        while(m.find()){
            if(reported(text.substring(0,m.start())))continue;
            if(pattern==EXPLICIT||pattern==MYSELF){
                Matcher spelled=SPELLED.matcher(text);spelled.region(m.end(),text.length());
                if(spelled.lookingAt()){
                    String joined=spelled.group().replaceAll("[ .-]","").toLowerCase(Locale.ROOT);
                    return new Intro(display(joined),m.start(),spelled.end(),m.end());
                }
            }
            Matcher w=WORD.matcher(text);w.region(m.end(),text.length());
            StringBuilder n=new StringBuilder();int end=m.end(),count=0,nameFrom=m.end();boolean boundary=false;
            while(count<3&&w.find()){
                String original=w.group(), token=original.replaceAll("[.]+$","");
                if(!text.substring(end,w.start()).matches("\\s*")){boundary=true;break;}
                if(count==0&&TITLES.contains(token.toLowerCase(Locale.ROOT))){end=w.end();if(end<text.length()&&text.charAt(end)=='.')end++;nameFrom=-1;continue;}
                if(token.isEmpty()||ordinary(token)){boundary=true;break;}
                if(nameFrom<0)nameFrom=w.start();
                // Recognize a deliberately spelled name, without removing the
                // hyphen from a normal compound name such as Anne-Marie.
                if(token.matches("(?i)^[a-z](?:[-.][a-z]){2,}$"))token=token.replaceAll("[-.]","").toLowerCase(Locale.ROOT);
                if(n.length()>0)n.append(' ');n.append(token);end=w.end();count++;
                if(original.endsWith(".")){boundary=true;break;}
            }
            if(end>=text.length()||text.substring(end).trim().matches("^[,;:!?।.].*"))boundary=true;
            // Greetings without explicit "name" require a clear boundary; do not guess long phrases.
            // "Call me ..." is usually a request to phone. Accept it only when the
            // clause ends straight after the name, and only as a weak suggestion.
            boolean request=pattern==EXPLICIT&&m.group().trim().matches("(?iu)call\\s+me[:,-]?");
            if(request&&!text.substring(end).trim().matches("(?s)^(?:[,;:!?।.].*)?$"))continue;
            if(count>0&&n.length()<=80&&(!requireBoundary||boundary||count<3))
                {
                String first=n.toString().split(" ")[0];
                boolean known=KnownNames.contains(first),capital=Character.isUpperCase(first.charAt(0));
                boolean clear=leadIn(text,m.start());
                // An unlisted lower-case word, or words before the introduction, is only a weak suggestion.
                return new Intro(display(n.toString()),m.start(),end,nameFrom,end,request||!clear||(!known&&!capital));
            }
        }
        return null;
    }
    static String spellingFollowup(String text){
        if(text==null)return null;
        Matcher spelling=SPELL_FOLLOWUP.matcher(text);
        if(!spelling.find())return null;
        return display(spelling.group(1).replaceAll("[ .-]","").toLowerCase(Locale.ROOT));
    }
    static boolean contradictory(String text){
        if(text==null)return false;Intro first=find(text);if(first==null)return false;
        int offset=first.end;
        // Never infer a single identity for two different introductions.
        // A spoken passage holds a few introductions at most; bound the work for long pasted text.
        for(int checked=0;checked<20&&offset<text.length();checked++){
            Intro next=find(text.substring(offset));if(next==null)break;
            if(!first.weakSyntax&&!next.weakSyntax&&!first.name.equalsIgnoreCase(next.name))return true;
            if(next.end<=0)break;offset+=next.end;
        }
        return false;
    }
    private static Intro earlier(Intro first,Intro next){
        return next!=null&&(first==null||next.start<first.start)?next:first;
    }
    static Intro find(String input){
        if(input==null)return null;
        Intro first=scan(input,EXPLICIT,false);
        first=earlier(first,scan(input,MYSELF,true));
        first=earlier(first,scan(input,GREETING,true));
        Intro bare=scan(input,BARE,true);
        if(bare!=null){
            String spoken=input.substring(bare.nameStart,bare.nameEnd).trim();
            // Vosk often produces lowercase. Only allow a weak suggestion for
            // an isolated one-word lower-case introduction, never a voice alias.
            boolean isolated=bare.name.indexOf(' ')==-1&&!spoken.toLowerCase(Locale.ROOT).endsWith("ing")&&input.substring(bare.end).trim().matches("[.!?।]*");
            boolean listed=!spoken.isEmpty()&&KnownNames.contains(spoken.split("\\s+")[0]);
            if(first==null&&!spoken.isEmpty()&&(Character.isUpperCase(spoken.charAt(0))||isolated&&listed))
                first=earlier(first,new Intro(bare.name,bare.start,bare.end,bare.nameStart,bare.nameEnd,true));
        }
        Matcher m=HINGLISH.matcher(input);
        while(m.find()){
            String value=m.group(1);boolean ok=true;
            for(String word:value.split("\\s+"))if(ordinary(word))ok=false;
            if(reported(input.substring(0,m.start())))ok=false;
            // "main ... hoon" also states moods, jobs and places: an unlisted
            // lower-case word is not offered as a name.
            if(ok&&!KnownNames.contains(value.split("[\\s-]+")[0])&&!Character.isUpperCase(value.charAt(0)))ok=false;
            if(ok&&value.length()<=80){first=earlier(first,new Intro(display(value),m.start(),m.end(),m.start(1),m.end(1)));break;}
        }
        // An adjacent, explicit letter-by-letter spelling can be offered as
        // a candidate even when the speech engine misheard the ordinary name.
        // A differing name is intentionally weak: no learned voice alias.
        if(first!=null){
            Matcher spelling=SPELL_FOLLOWUP.matcher(input.substring(first.end));
            if(spelling.find()){
                String letters=spelling.group(1).replaceAll("[ .-]","").toLowerCase(Locale.ROOT);
                String name=display(letters);
                if(!name.equalsIgnoreCase(first.name))
                    return new Intro(name,first.start,first.end+spelling.end(),first.end+spelling.start(1),first.end+spelling.end(1),true);
            }
        }
        return first;
    }
}
