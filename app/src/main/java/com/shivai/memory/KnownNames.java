package com.shivai.memory;

import java.text.Normalizer;
import java.util.*;

/** Common Indian given names, including popular recent baby names. Used only to decide how much trust an unclear
 * introduction deserves; never to identify anyone. Unlisted names still work
 * when they are clearly introduced or written with a capital letter. */
final class KnownNames {
    private static final String LATIN_TEXT="aadhya aadvik aahan aakash aarav aarohi aarti aarush aaryan abdul abeer abhay abhijeet abhijit abhinav abhishek aditi aditya advait agastya ahana ahmed aisha ajay ajit akash akhil akhilesh akshay alka alok aman amar amisha amit amitabh amol amrit amrita anand ananya anika anil anirudh anish anita anjali anju ankit ankita ankur anmol anshul anuj anup anupama anurag anushka anvi aparna aradhya archana arhaan arjun armaan arnav arpit arti arun aruna arvind aryan aryav asha ashish ashok ashutosh ashwin ashwini asif atharv atul avinash avni ayaan ayan ayesha ayush babita bhanu bharat bharti bhavesh bhavna bhavya bhupesh bhushan bilal bindu chandan chandni charu chetan chirag daksh damini darsh darshan deep deepa deepak deepika deepti dev devansh devendra devika dhairya dhanush dharmendra dhriti dhruv dilip dinesh disha divya divyansh diya ekansh ekta esha faisal farhan fatima feroz ganesh garvit gaurav gauri gautam gayatri geeta girish gita gopal govind gurpreet hansika hardik hari harini harish harpreet harsh harsha harshit harshita hasan heena hema hemant himanshu hitesh hiyaan hridaan hrishikesh hrithik imran inaya indira indu ira irfan isha ishaan ishan ishani ishika ishita ivaan jagdish jai jash jaswant jatin jaya jayant jayesh jignesh jitendra jivika jyoti kabir kajal kalpana kamal kamlesh kanchan kanika karan karthik kartik kavin kavish kavita kavya keshav ketan keya khushbu khushi kiaan kiara kiran kirti kishore komal krish krishna krishnan kriti krunal kshitij kuldeep kumar kunal kush kusum kyra laksh lakshman lakshmi lakshya lalit lata lavanya laxmi lokesh madan madhav madhu madhuri mahendra mahesh mahi mahima malini mamta manan manav manish manisha manjeet manju manoj mansi maya mayank mayur meena meenakshi meera megha mehul milind minal mira mishka mohammad mohammed mohan mohini mohit moksh monika mridul mrinal mukesh mukul munish muskan myra nadeem naina naitik namrata nandini narayan narendra naresh naveen navika navin navya neel neelam neeraj neetu neha nidhi nikhil nikita nilesh nimisha niraj nirmala nirvaan nisha nishant nitesh nitin nitya nivaan ojas om omkar padma pallavi pankaj parag pari parth parul parv parvati pavan pawan payal pihu piyush pooja poonam prabhat pradeep pragya prakash pramod pranav pranjal prasad prashant pratap prateek pratham pratibha pratik praveen preeti prem prerna prisha priya priyanka priyansh priyanshi priyanshu puja puneet punit purvi pushpa rachna radha radhika raghav raghu raghuraj rahul raj raja rajat rajeev rajendra rajesh rajiv rajni raju rakesh rakhi ram raman ramesh ramya rana ranbir rani ranjan ranjit rashmi ravi ravindra reena rehaan rekha renu reshma reyaan reyansh ria rian richa riddhi ridhi ridhima rishabh rishi ritesh ritika ritu ritvik riya rohan rohini rohit roshan roshni ruchi rudra rudransh rupali saanvi sachin sagar sahil saif sakshi salman saloni samaira samarth sameer samir sana sandeep sandhya sangeeta sanjana sanjay sanjeev sapna sara sarita sarthak satish saurabh savita seema shah shahid shalini shanaya shankar shanti sharad sharma shashank shashi shaurya sheetal shilpa shiv shiva shivaay shivam shivani shivansh shlok shraddha shreya shruti shubham shweta siddharth simran singh siya smita sneha sonal sonali sonam sonia sourabh srinivas srishti subhash sudha sudhir sujata suman sumedh sumit sunil sunita suraj surbhi suresh surya sushant sushil sushma swapnil swati tanay tanish tanishq tanmay tanu tanuja tanvi tanya tara tarun tejas tejasvi trisha tulsi tushar tvisha uday uma umesh urvashi usha utkarsh vaibhav vaishali vamika vandana vansh vanya varsha varun vasudha vedant vedika veena venkat viaan vibha vidya vihaan vijay vikas vikash vikram vimal vinay vineet vinita vinod vipin vipul virat vishal vishnu vivaan vivek yamini yash yashika yashvi yogesh yug yusuf yuvan yuvraj zainab zara zeel zoya";
    private static final String[] LATIN=LATIN_TEXT.split(" ");
    private static final Set<String> NAMES=new HashSet<>();
    static{
        String latin=LATIN_TEXT;
        String hindi="आकाश आदित्य आदिति आयुष आरती अजय अमित अनिल अनीता अंजलि अंकित अर्जुन अरुण आशा अशोक अभिषेक भरत दीपक दीपिका दिनेश दिव्या गणेश गौरव गीता हरीश हिमांशु ईशा जय ज्योति करण कविता किरण कृष्णा लक्ष्मी मनीष मनोज मीरा मोहन मोहित मुकेश नेहा निखिल निशा नितिन पंकज पूजा प्रदीप प्रकाश प्रिया प्रियांशी प्रियंका राहुल राज राजेश राकेश राम रमेश रवि रवि रेखा रितु रोहन रोहित सचिन संदीप संगीता संजय सीमा शर्मा श्याम शिवम श्रेया सीता सिंह सुमित सुनील सुनीता सुरेश स्नेहा तनिष्क उमेश विजय विकास विक्रम विनोद विशाल विवेक योगेश रघुराज खुशी अमन कबीर";
        for(String n:(latin+" "+hindi).split(" "))NAMES.add(key(n));
    }
    static String key(String word){
        // Same name with or without joiners or nukta dots.
        return Normalizer.normalize(word==null?"":word,Normalizer.Form.NFD).replaceAll("[\\u200c\\u200d\\u093c]","").toLowerCase(Locale.ROOT);
    }
    static boolean contains(String word){
        if(NAMES.contains(key(word)))return true;
        // A name written in Devanagari counts if its Roman spelling is listed: राहुल is Rahul.
        if(!Roman.hasDevanagari(word))return false;
        String r=Roman.word(word).toLowerCase(Locale.ROOT);
        return NAMES.contains(r)||NAMES.contains(r.replace("aa","a").replace("ee","i").replace("ii","i").replace("oo","u").replace("uu","u"));
    }
    /** The listed Latin names, capitalised, for the English model to listen for when nothing more specific is known. */
    static List<String> latin(){List<String> out=new ArrayList<>();for(String n:LATIN)out.add(Character.toUpperCase(n.charAt(0))+n.substring(1));return out;}
    /** The one listed name that sounds like this word, written with a capital, or null.
     * An "r" that English speech models add after a vowel ("Arditi" for Aditi) is ignored;
     * a short name then has to sound exactly the same. */
    static String soundsLike(String word){
        if(word==null||contains(word))return null;
        String plain=key(word);if(SoundKey.key(plain).length()<3)return null;
        String[] forms={plain,plain.replaceAll("(?<=[aeiou])r(?=[^aeiouy])","")};
        String found=null;
        for(String n:NAMES){
            if(SoundKey.hindi(n))continue;
            String s=skeleton(n);boolean fit=false;
            for(String f:forms){
                if(!s.equals(skeleton(f)))continue;
                // Short names (Pria, Mona can be real) need an exact sound match after dropping the "r".
                if(s.length()>=3||s.length()==2&&!f.equals(plain)&&SoundKey.key(f).equals(SoundKey.key(n))){fit=true;break;}
            }
            if(!fit)continue;
            if(found!=null&&!found.equals(n))return null;found=n;
        }
        return found==null?null:Character.toUpperCase(found.charAt(0))+found.substring(1);
    }
    static String skeleton(String word){return SoundKey.key(key(word)).replaceAll("[aeiouy]","");}
}
