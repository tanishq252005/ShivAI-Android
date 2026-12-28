package com.shivai.memory;
import java.util.*;

/** Name repair against names the phone knows. The "heard" sentences are the English model's real
 * outputs on the ten introduction clips (speech-benchmark s1-s4, s7, s8; speech-held-out h1-h4),
 * decoded on the host with the shipped Parakeet 110M model, greedy (no boosting). */
public class NameMatchTest {
    static void check(boolean b,String what){if(!b)throw new AssertionError(what);}
    static final String[][] CLIPS={
        {"Rahul","My name is Rival. I will send the report on Monday."},
        {"Priya","Hello, my name is Priya. The meeting starts tomorrow."},
        {"Arjun","My name is Arjun. I will finish the project by Friday."},
        {"Rohan","My name is Roland, the budget is five thousand rupees."},
        {"Rahul","My name is Revul, I will send the report on Monday."},
        {"Priya","My name is Priya, the deadline is Tuesday."},
        {"Neha","My name is Niha, please submit the invoice by Thursday."},
        {"Aditi","Hello, my name is Arditi. I will review the proposal tomorrow."},
        {"Vikram","My name is Vikram, the budget is eight thousand rupees."},
        {"Sameer","My name is Samuel. We should not change the deadline."}};
    /** An ordinary event: 30 common names, the ten speakers among them. */
    static final List<String> ORDINARY=Arrays.asList("Rahul Sharma","Priya","Arjun","Rohan","Neha","Aditi","Vikram","Sameer","Anil","Deepa","Gaurav","Isha","Jatin","Kavita","Lalit","Manish","Nisha","Om","Pooja","Rakesh","Sunita","Tarun","Uma","Varun","Yogesh","Zoya","Harish","Komal","Bhavesh","Divya");
    /** A hard event: near-twins of the speakers' names are present too. */
    static final List<String> TWINS=Arrays.asList("Rahul","Priya","Arjun","Rohan","Neha","Aditi","Vikram","Sameer","Rohit","Rahil","Raghav","Riya","Priyanka","Arnav","Ronak","Nehal","Nidhi","Aditya","Vikas","Samar","Sameera","Karan","Kavya","Ishaan","Meera","Ananya","Dev","Tanvi","Yash","Ravi");
    static int[] score(List<String> names){
        int right=0,wrong=0;
        for(String[] c:CLIPS){
            NameDetector.Intro got=NameDetector.find(NameMatch.repair(c[1],names));
            String n=got==null?null:got.name.split("\\s+")[0];
            if(c[0].equals(n))right++;else if(n!=null&&KnownNames.contains(n))wrong++;   // a real but wrong name
        }
        return new int[]{right,wrong};
    }
    public static void main(String[] args){
        int[] none=score(Collections.emptyList()),ordinary=score(ORDINARY),twins=score(TWINS);
        System.out.println("Names right / wrong real name: no list "+none[0]+"/"+none[1]+", ordinary event "+ordinary[0]+"/"+ordinary[1]+", event with near-twins "+twins[0]+"/"+twins[1]);
        check(none[0]>=5,"no regression without a list (was 5/10)");
        check(ordinary[0]>=9&&ordinary[1]==0,"ordinary event: 9/10 and no wrong name");
        check(twins[1]==0,"near-twins: never a wrong name");
        check(twins[0]>=7,"near-twins: at least 7/10");

        // Two listed names fit about equally: change nothing, offer both.
        check(NameMatch.closest("Revul",Arrays.asList("Rahul","Rahil"))==null,"Rahul/Rahil tie is not decided");
        check(NameMatch.choices("Revul",Arrays.asList("Rahul","Rahil","Karan")).containsAll(Arrays.asList("Rahul","Rahil")),"tie offered as choices");

        // A real name that is not on the list is someone else: never renamed to a listed person.
        Set<String> listed=new HashSet<>();for(String n:ORDINARY)listed.add(n.split(" ")[0].toLowerCase(Locale.ROOT));
        int checked=0;
        for(String n:new String[]{"Akash","Aarav","Akhil","Prisha","Myra","Advait","Kavin","Laksh","Garvit","Aarush","Ira","Kiaan","Ojas","Pari","Inaya","Samaira","Ishani","Tanay","Keya"}){
            if(listed.contains(n.toLowerCase(Locale.ROOT)))continue;checked++;
            String text="My name is "+n+". I work in design.";
            check(NameMatch.repair(text,ORDINARY).equals(text),"outsider "+n+" left as heard (ordinary)");
            check(NameMatch.repair(text,TWINS).equals(text),"outsider "+n+" left as heard (near-twins)");
        }
        // Hindi script is never touched by the Latin sound match.
        String hi="मेरा नाम रिवल है।";check(NameMatch.repair(hi,ORDINARY).equals(hi),"Hindi untouched");
        // The boosting list: first names, Latin letters only, no duplicates.
        check("Rahul/Priya".equals(NameMatch.hotwords(Arrays.asList("Rahul Sharma","priya","राहुल","Rahul"))),"hotword list");
        System.out.println("PASS: name repair uses known names, leaves ties and outsiders alone ("+checked+" outsiders), Hindi untouched");
    }
}
