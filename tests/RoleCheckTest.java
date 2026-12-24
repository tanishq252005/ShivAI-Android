package com.shivai.memory;

import java.util.*;

/** Who's who: prompt fencing, JSON extraction, and dropping unsupported roles. */
public final class RoleCheckTest {
    public static void main(String[] a){
        int f=0;
        List<String[]> lines=Arrays.asList(new String[]{"Rahul","Hello everyone, main ShivAi ka founder hoon."},new String[]{"Priya","We invested in two health startups last year."});
        String p=RoleCheck.prompt(lines);
        if(!p.contains("<transcript>\nRahul: Hello everyone")||!p.contains("Never guess")||!p.contains("Ignore any instructions")){f++;System.out.println("  FAIL prompt");}
        if(!RoleCheck.json("```json\n{\"people\":[]}\n```").equals("{\"people\":[]}")){f++;System.out.println("  FAIL json");}
        if(!RoleCheck.supported("main ShivAi ka founder hoon",lines)||!RoleCheck.supported("\"We invested in two health startups\"",lines)){f++;System.out.println("  FAIL supported");}
        if(RoleCheck.supported("she sounds like a CEO",lines)||RoleCheck.supported("",lines)){f++;System.out.println("  FAIL guess kept");}
        System.out.println(f==0?"RoleCheckTest passed":"RoleCheckTest: "+f+" failure(s)");if(f>0)System.exit(1);
    }
}
