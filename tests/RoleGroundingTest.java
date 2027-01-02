package com.shivai.memory;

import java.util.*;

/** Who's who keeps a role only when the quoted words show it and the right person said them. */
public class RoleGroundingTest {
    static int f=0;
    static void check(boolean ok,String what){if(!ok){f++;System.out.println("  FAIL "+what);}}
    public static void main(String[] a){
        List<String[]> t=Arrays.asList(
            new String[]{"Rahul","Hello everyone, main ShivAi ka founder hoon."},
            new String[]{"Priya","We invested in two health startups last year."},
            new String[]{"Priya","Rahul is a great guy, by the way Meera is our CTO."},
            new String[]{"Unknown speaker","मैं एक कंपनी में काम करता हूँ"},
            new String[]{"Aman","I love pizza and cricket."});
        check(RoleCheck.keep("Rahul",true,"Founder","main ShivAi ka founder hoon",t),"own stated role kept");
        check(RoleCheck.keep("Priya",true,"Investor","We invested in two health startups",t),"invested shows investor");
        check(RoleCheck.keep("Priya",true,"Investor","we invested in two health startups!",t),"punctuation differences tolerated");
        check(!RoleCheck.keep("Aman",true,"Founder","main ShivAi ka founder hoon",t),"someone else's words never become your role");
        check(!RoleCheck.keep("Aman",true,"Investor","I love pizza and cricket",t),"evidence that does not show the role is dropped");
        check(!RoleCheck.keep("Aman",true,"CEO","he sounds like a CEO",t),"words never said are dropped");
        check(!RoleCheck.keep("Nobody",true,"Founder","main ShivAi ka founder hoon",t),"an unknown speaker label is dropped");
        check(RoleCheck.keep("Meera",false,"CTO","Meera is our CTO",t),"a mentioned person may be backed by another speaker");
        check(!RoleCheck.keep("Meera",false,"Investor","Meera is our CTO",t),"but only for the role those words show");
        check(RoleCheck.keep("Unknown speaker",true,"Employee","मैं एक कंपनी में काम करता हूँ",t),"Hindi evidence of working somewhere");
        check(!RoleCheck.keep("Rahul",true,"Founder","founder",t)||RoleCheck.supported("founder",t),"single-word quote only if said");
        check(!RoleCheck.keep("Rahul",true,"","main ShivAi ka founder hoon",t),"empty role dropped");
        check(!RoleCheck.supported("ShivAi ka founder hoon and also the CEO of Google",t),"a true start with invented ending is dropped");
        check(RoleCheck.grounded("Head of Sales","I run sales at Acme")&&!RoleCheck.grounded("Mentor","I run sales at Acme"),"role words or signs must appear");
        System.out.println(f==0?"PASS: roles need quoted proof from the right speaker; guesses, borrowed quotes and invented endings are dropped":"RoleGroundingTest: "+f+" failure(s)");
        if(f>0)System.exit(1);
    }
}
