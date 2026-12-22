package com.shivai.memory;

import java.util.*;

/** One spelling for English words in Hinglish transcripts. The recognisers write
 * the same word as vendor, vender or वेंडर; notes and search need one form.
 * Only words with five or more sounds are changed, so short Hindi words that
 * sound like English ones (कल, बस, पास, मेल) are never touched. */
final class EnglishWords {
    private static final String[] WORDS=("account accounts address admin advance agenda agreement agreements amount analysis approval approve approved "+
        "assignment attendance audit balance banking billing booking branch brand budget business calendar campaign cancel cancelled "+
        "candidate capital certificate challan challenge chapter checklist client clients collection commission committee company "+
        "complaint computer confirm confirmed contract contracts courier customer customers dashboard database deadline deadlines "+
        "dealer delivery department deposit design designer details develop developer development discount discussion distributor "+
        "document documents download draft electricity email employee employees engineer estimate expense expenses export factory "+
        "feedback finance finalize finalise followup forward franchise freelance function funding gateway government guarantee "+
        "hardware hospital hotel import incentive income increment insurance interest internet interview inventory investment "+
        "investor invoice invoices license licence limited loading location maintenance management manager marketing material "+
        "materials meeting meetings member members message minimum mobile monday tuesday wednesday thursday friday saturday sunday "+
        "january february march april august september october november december "+
        "network office officer online operation operations order orders outstanding package partner partners password payment "+
        "payments pending percent performance permission planning platform policy portal position presentation pressure price "+
        "printer priority problem process product production products professional profit program programme progress project "+
        "projects promotion proposal purchase quality quantity quarter quotation receipt record recruitment refund register "+
        "registration reminder renewal report reports request resource response result results return revenue review salary "+
        "sample samples schedule scheme screen section security server service services session settlement shipment shipping "+
        "software solution standard startup statement status stock storage strategy student subject submit supplier suppliers "+
        "support survey system target targets technical technology tender testing ticket timeline training transfer transport "+
        "travel update upload vendor vendors version video warehouse website workshop").split(" ");
    /** Real Hindi words that a sound match could mistake for an English one. */
    private static final Set<String> HINDI=new HashSet<>(Arrays.asList("मंडी","मंदी","सेवा","सामान","समान","पैसा","पैसे","समय","संदेश","प्रस्ताव","विभाग","बाजार","बाज़ार","मालिक","किराया","कीमत","सरकार","प्रबंधक","ग्राहक","दफ्तर"));
    /** Hindi-script spellings that do not sound like the English spelling
     * closely enough to be matched by sound (z written as ज, short words). */
    private static final Map<String,String> SPELLED=new HashMap<>();
    static{
        for(String row:("design:डिजाइन,डिज़ाइन,डिजायन,डिज़ायन,डिसाइन|invoice:इनवॉइस,इनवॉयस,इनवाइस,इनवॉइस,इन वॉयस,इन वॉइस,इन वाइस|monday:मंडे,मनडे,मन्डे|tuesday:ट्यूसडे,ट्यूज़डे,ट्यूजडे,टयूसडे|wednesday:वेडनेसडे,वेन्सडे,वेंसडे,वेडनसडे|thursday:थर्सडे,थर्स्डे,थरसडे|friday:फ्राइडे,फ्राईडे,फ्रायडे|saturday:सैटरडे,सेटरडे,सटरडे|sunday:संडे,सन्डे|budget:बजट|office:ऑफिस,ऑफ़िस,आफिस,आफ़िस|time:टाइम,टाईम|manager:मैनेजर,मेनेजर,मैनेज़र|approve:अप्रूव,एप्रूव|approved:अप्रूव्ड,अप्रूवड|presentation:प्रेजेंटेशन,प्रेज़ेंटेशन,प्रजेंटेशन,प्रेजेन्टेशन|launch:लॉन्च,लांच,लॉंच|payment:पेमेंट,वेमेंट,पेमेन्ट|team:टीम|plan:प्लान|file:फाइल,फ़ाइल|call:कॉल|email:ईमेल,इमेल|phone:फोन,फ़ोन|message:मैसेज,मेसेज|update:अपडेट|cost:कॉस्ट|sales:सेल्स|data:डेटा,डाटा|app:ऐप,एप,एप्प|offline:ऑफलाइन,ऑफ़लाइन|link:लिंक|share:शेयर|check:चेक|test:टेस्ट|final:फाइनल,फ़ाइनल|fix:फिक्स|issue:इश्यू,इशू|bank:बैंक|loan:लोन|rent:रेंट|order:ऑर्डर,आर्डर|deal:डील|madam:मैडम|okay:ओके|week:वीक|month:मंथ|year:ईयर").split("\\|")){String[] p=row.split(":");for(String f:p[1].split(","))SPELLED.put(plain(f),p[0]);}
    }
    private static String plain(String w){List<String> x=SoundKey.words(w);if(x.isEmpty())return w;StringBuilder b=new StringBuilder();for(String y:x)b.append(b.length()>0?" ":"").append(y);return b.toString();}
    private static final Map<String,List<String>> BY_SKELETON=new HashMap<>();
    private static final Set<String> KNOWN=new HashSet<>(Arrays.asList(WORDS));
    static{
        for(String w:WORDS){String k=skeleton(w);List<String> l=BY_SKELETON.get(k);if(l==null)BY_SKELETON.put(k,l=new ArrayList<>());l.add(w);}
    }
    static String skeleton(String w){return SoundKey.key(w).replaceAll("[aeiouy]","");}
    /** The listed English word this word is a spelling of, or null. */
    static String match(String word){
        String w=word.toLowerCase(Locale.ROOT);
        if(KNOWN.contains(w))return w;
        String listed=SPELLED.get(plain(word));if(listed!=null)return listed;
        if(HINDI.contains(word))return null;
        String k=skeleton(w);if(k.length()<4)return null;
        List<String> options=BY_SKELETON.get(k);if(options==null)return null;
        String found=null;
        for(String o:options)if(SoundKey.close(w,o)){if(found!=null&&!found.equals(o))return null;found=o;}
        return found;
    }
    /** Rewrite listed English words, including two Hindi-script words that
     * together spell one ("इन वॉयस" is invoice). Other words are kept as written. */
    static String normalise(String text){
        if(text==null||text.isEmpty())return text;
        String[] parts=text.split("(?<=\\s)|(?=\\s)");
        List<String> tokens=new ArrayList<>(Arrays.asList(parts));
        StringBuilder out=new StringBuilder();
        for(int i=0;i<tokens.size();i++){
            String t=tokens.get(i);
            if(t.trim().isEmpty()){out.append(t);continue;}
            String[] core=split(t);
            if(SoundKey.hindi(core[1])&&i+2<tokens.size()){
                String[] next=split(tokens.get(i+2));
                if(core[2].isEmpty()&&next[0].isEmpty()&&SoundKey.hindi(next[1])&&!HINDI.contains(core[1])&&!HINDI.contains(next[1])){
                    String joined=SPELLED.get(plain(core[1]+" "+next[1]));
                    if(joined!=null){out.append(core[0]).append(joined).append(next[2]);i+=2;continue;}
                }
            }
            String m=core[1].isEmpty()?null:match(core[1]);
            out.append(core[0]).append(m==null?core[1]:keepCase(core[1],m)).append(core[2]);
        }
        return out.toString();
    }
    private static String keepCase(String original,String word){
        return !original.isEmpty()&&Character.isUpperCase(original.charAt(0))?Character.toUpperCase(word.charAt(0))+word.substring(1):word;
    }
    /** Leading punctuation, the word, trailing punctuation. */
    private static String[] split(String t){
        int a=0,b=t.length();
        while(a<b&&!Character.isLetterOrDigit(t.charAt(a))&&Character.getType(t.charAt(a))!=Character.NON_SPACING_MARK)a++;
        while(b>a&&!Character.isLetterOrDigit(t.charAt(b-1))&&Character.getType(t.charAt(b-1))!=Character.NON_SPACING_MARK&&Character.getType(t.charAt(b-1))!=Character.COMBINING_SPACING_MARK)b--;
        return new String[]{t.substring(0,a),t.substring(a,b),t.substring(b)};
    }
    /** Space-separated sound skeletons of a text, for search in either script. */
    static String soundIndex(String text){
        StringBuilder s=new StringBuilder(" ");
        for(String w:SoundKey.words(text)){String t=searchToken(w);if(t!=null)s.append(t).append(' ');}
        return s.toString();
    }
    /** The listed English word, or else the sound skeleton; null for very short words. */
    static String searchToken(String word){
        String m=match(word);if(m!=null)return m;
        String k=skeleton(word.toLowerCase(Locale.ROOT));return k.length()>=2?k:null;
    }
}
