package com.shivai.memory;
import java.nio.charset.StandardCharsets;
import java.util.*;
public class NameEvidenceTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    static NameEvidence.Span score(String t,String term,double conf){
        int at=t.indexOf(term);int from=t.substring(0,at).getBytes(StandardCharsets.UTF_8).length;
        return new NameEvidence.Span(from,from+term.getBytes(StandardCharsets.UTF_8).length,conf);
    }
    public static void main(String[] args){
        String a="My name is Rahul. I will send the report tomorrow.";
        check(NameEvidence.supported(a,Arrays.asList(score(a,"Rahul",.96))));
        check(!NameEvidence.supported(a,Arrays.asList(score(a,"Rahul",.40),score(a,"I will send the report",.99))));
        check(!NameEvidence.supported(a,Arrays.asList(score(a,"R",.99))));
        String hi="मेरा नाम राहुल है।";
        check(NameEvidence.supported(hi,Arrays.asList(score(hi,"राहुल",.9))));
        check(!NameEvidence.supported(hi,Collections.emptyList()));
        System.out.println("PASS: name-span confidence and Unicode coverage, no inference from whole sentence");
    }
}
