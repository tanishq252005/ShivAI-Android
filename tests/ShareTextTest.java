package com.shivai.memory;

import java.util.*;

public final class ShareTextTest {
    private static void require(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void main(String[] args){
        Map<String,List<String>> notes=new LinkedHashMap<>();
        notes.put("Action items",Arrays.asList("Send the report by Monday."));notes.put("Decisions",Collections.emptyList());
        String out=ShareText.build("21 Dec 2026",notes,Arrays.asList(
            new ShareText.Row(5,"Rahul",true,"I will send the report.",null),
            new ShareText.Row(65,"Priya",false,"The budget is 8,000.","The budget is 80,000."),
            new ShareText.Row(3725,"Unknown speaker",false,"मैं भेज दूँगा।"," ")));
        require(out.contains("Action items\n- Send the report by Monday."),"notes included");
        require(!out.contains("Decisions"),"empty groups omitted");
        require(out.contains("[00:05] Rahul: I will send the report."),"confirmed speaker plain");
        require(out.contains("[01:05] Priya (unconfirmed): The budget is 8,000.\n    Possible alternative: The budget is 80,000."),"uncertainty kept");
        require(out.contains("[1:02:05] Unknown speaker: मैं भेज दूँगा।\n")&&!out.trim().endsWith("alternative:"),"long recording time and Hindi text");
        System.out.println("PASS: shared text keeps warnings for unconfirmed names and disputed words");
    }
}
