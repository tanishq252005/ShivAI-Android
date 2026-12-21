package com.shivai.memory;
import java.util.*;
final class CriticalFactsTest {
    private static void eq(String a,String b){if(!CriticalFacts.tokens(a).equals(CriticalFacts.tokens(b)))throw new AssertionError(a+" "+CriticalFacts.tokens(a)+" treated differently to "+b+" "+CriticalFacts.tokens(b));}
    private static void ne(String a,String b){if(CriticalFacts.tokens(a).equals(CriticalFacts.tokens(b)))throw new AssertionError("Facts incorrectly merged: "+a+" = "+b);}
    public static void main(String[] args){
        eq("five thousand rupees","5,000 rupees");
        eq("five thousand rupees","5 thousand rupees");
        eq("ten thousand rupees","10,000 rupees");
        eq("one hundred and twenty-five rupees","125 rupees");
        eq("two lakh","2,00,000");
        eq("५,००० रुपये","5000 रुपये");
        eq("We will meet Monday","We will meet monday");
        eq("My name is Rahul. I will send the report on Monday.","My name is Rahul, I will send the report on Monday.");
        ne("five thousand","fifty thousand");
        ne("5.25","525");ne("12:30","1230");ne("1,2","12");
        ne("five, six","eleven");ne("zero five","five");
        ne("not Monday","Monday");ne("can't go","can go");ne("Monday","Tuesday");
        ne("two lakh","two crore");
        eq("₹5000","five thousand rupees");
        eq("Rs. 5,000","5000 rupees");
        ne("eight thousand rupees","$8,000 rupees");
        ne("₹5 and $6","$5 and ₹6");
        ne("5 rupees 6","5 6 rupees");
        ne("before Monday","after Monday");
        ne("next Monday","Monday");

        if(CriticalFacts.claimCues("the budget is 5000 rupees").equals(CriticalFacts.claimCues("the picture is 5000 rupees")))throw new AssertionError("claim type lost");
        if(!CriticalFacts.conflictingCurrency("the cost is $8,000 rupees"))throw new AssertionError("two currencies on one amount");
        if(CriticalFacts.conflictingCurrency("5 rupees and 6 dollars"))throw new AssertionError("separate currency amounts");
        if(!CriticalFacts.sensitive("we agreed to approve the prototype"))throw new AssertionError("decision must be reviewed");
        System.out.println("PASS: numeric formatting, Indian grouping, dates, times and negation stay distinct");
    }
}
