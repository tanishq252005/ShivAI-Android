package com.shivai.memory;

import java.text.Normalizer;
import java.util.*;

/** Common Indian given names. Used only to decide how much trust an unclear
 * introduction deserves; never to identify anyone. Unlisted names still work
 * when they are clearly introduced or written with a capital letter. */
final class KnownNames {
    private static final Set<String> NAMES=new HashSet<>();
    static{
        String latin="aadhya aakash aarav aarti aaryan abdul abhay abhijeet abhijit abhinav abhishek aditi aditya ahmed aisha ajay ajit akash akhil akhilesh akshay alka alok aman amar amisha amit amitabh amol amrit amrita anand ananya anil anirudh anish anita anjali anju ankit ankita ankur anmol anshul anuj anup anupama anurag anushka aparna archana arjun armaan arnav arpit arti aruna arun arvind aryan asha ashish ashok ashutosh ashwin ashwini asif atul avinash ayan ayesha ayush babita bhanu bharat bharti bhavesh bhavna bhavya bhupesh bhushan bilal bindu chandan chandni charu chetan chirag daksh damini darshan deep deepa deepak deepika deepti dev devansh devendra devika dhanush dharmendra dhruv dilip dinesh disha divya divyansh diya ekta esha faisal farhan fatima feroz ganesh gaurav gauri gautam gayatri geeta girish gita gopal govind gurpreet hansika hardik hari harini harish harpreet harsh harsha harshit harshita hasan heena hema hemant himanshu hitesh hrithik imran indira indu irfan isha ishaan ishan ishita jagdish jai jaswant jatin jaya jayant jayesh jignesh jitendra jyoti kabir kajal kalpana kamal kamlesh kanchan kanika karan karthik kartik kavita kavya keshav ketan khushbu khushi kiara kiran kirti kishore komal krishna krishnan kriti krunal kuldeep kumar kunal kusum lakshmi lakshman lalit lata lavanya laxmi lokesh madan madhav madhu madhuri mahendra mahesh mahima malini mamta manav manish manisha manju manjeet manoj mansi maya mayank mayur meena meenakshi meera megha mehul milind minal mira mohammad mohammed mohan mohini mohit monika mridul mukesh mukul munish muskan nadeem naina namrata nandini naresh narayan narendra naveen navin neelam neeraj neetu neha nidhi nikhil nikita nilesh nimisha niraj nirmala nisha nishant nitesh nitin nitya om omkar padma pallavi pankaj parag parth parul parvati pavan pawan payal piyush pooja poonam prabhat pradeep pragya prakash pramod pranav pranjal prasad prashant pratap prateek pratibha pratik praveen preeti prem prerna priya priyansh priyanshi priyanshu priyanka puja puneet punit purvi pushpa rachna radha radhika raghav raghu raghuraj rahul raj raja rajat rajeev rajendra rajesh rajiv rajni raju rakesh rakhi ram raman ramesh ramya rana rani ranjan ranjit rashmi ravi ravindra reena rekha renu reshma ria richa ridhi rishabh rishi ritesh ritika ritu riya rohan rohini rohit roshan roshni ruchi rudra rupali sachin sagar sahil saif sakshi salman saloni sameer samir sana sandeep sandhya sangeeta sanjana sanjay sanjeev sapna sarita sarthak satish saurabh savita seema shah shahid shalini shankar shanti sharad sharma shashank shashi sheetal shilpa shiv shiva shivam shivani shraddha shreya shruti shubham shweta siddharth simran singh smita sneha sonal sonali sonam sonia sourabh srinivas srishti subhash sudha sudhir sujata suman sumit sunil sunita suraj surbhi suresh surya sushant sushil sushma swapnil swati tanishq tanmay tanu tanuja tanvi tanya tara tarun tejas tushar tulsi uday uma umesh urvashi usha utkarsh vaibhav vaishali vandana vansh varsha varun vasudha vedant veena venkat vibha vidya vijay vikas vikash vikram vimal vinay vineet vinita vinod vipin vipul virat vishal vishnu vivek yamini yash yashika yogesh yusuf zainab zara zoya";
        String hindi="आकाश आदित्य आदिति आयुष आरती अजय अमित अनिल अनीता अंजलि अंकित अर्जुन अरुण आशा अशोक अभिषेक भरत दीपक दीपिका दिनेश दिव्या गणेश गौरव गीता हरीश हिमांशु ईशा जय ज्योति करण कविता किरण कृष्णा लक्ष्मी मनीष मनोज मीरा मोहन मोहित मुकेश नेहा निखिल निशा नितिन पंकज पूजा प्रदीप प्रकाश प्रिया प्रियांशी प्रियंका राहुल राज राजेश राकेश राम रमेश रवि रवि रेखा रितु रोहन रोहित सचिन संदीप संगीता संजय सीमा शर्मा श्याम शिवम श्रेया सीता सिंह सुमित सुनील सुनीता सुरेश स्नेहा तनिष्क उमेश विजय विकास विक्रम विनोद विशाल विवेक योगेश रघुराज खुशी अमन कबीर";
        for(String n:(latin+" "+hindi).split(" "))NAMES.add(key(n));
    }
    static String key(String word){
        // Same name with or without joiners or nukta dots.
        return Normalizer.normalize(word==null?"":word,Normalizer.Form.NFD).replaceAll("[\\u200c\\u200d\\u093c]","").toLowerCase(Locale.ROOT);
    }
    static boolean contains(String word){return NAMES.contains(key(word));}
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
