package com.shivai.memory;
import java.io.*;
public class NoteEngineTest {
 static void check(boolean value,String msg){if(!value)throw new AssertionError(msg);}
 public static void main(String[] args)throws Exception{
  NoteEngine n=new NoteEngine(new FileInputStream(args[0]));
  NoteEngine.Note a=n.note(1,0,"um actually we should complete the project by friday");
  check(a!=null,"task selected");check(a.timing,"deadline detected");check(!a.text.toLowerCase().startsWith("um"),"filler removed");
  check(n.note(2,0,"hello how are you")==null,"chatter omitted");
  check(n.note(3,0,"my name is tanishq")==null,"introduction omitted from notes");
  check(n.notesForLine(3,0,"Hello, my name is Riya. I will send the testing report tomorrow.").size()>=1,"intro retains subsequent key point");
  check(n.note(4,0,"कृपया कल रिपोर्ट भेज देना")!=null,"Hindi task");
  check(n.note(5,0,"we decided to use a different theme")!=null,"decision selected");
  check(n.note(6,0,"the client reported a microphone issue")!=null,"fact selected");
  check(NoteEngine.clean("um we should not launch today").contains("not launch"),"negation preserved");
  check(SpeakerMath.tier(.83,.62,140)==2,"high match");
  check(SpeakerMath.tier(.73,.60,140)==1,"medium match");
  check(SpeakerMath.tier(.83,.80,140)==0,"ambiguous match rejected");
  check(SpeakerMath.tier(.92,.60,20)==0,"short sample rejected");
  check(n.note(7,0,"Please send the invoice by Thursday.").category.equals("Possible action"),"explicit action");
  check(n.note(8,0,"We agreed to approve the prototype.").category.equals("Possible decision"),"explicit decision");
  check(n.note(9,0,"The budget is eight thousand rupees.").category.equals("Key point"),"explicit financial fact");
  check(n.note(10,0,"Can we send the report tomorrow?").category.equals("Open question"),"question is not a task");
  check(n.note(11,0,"We should not change the deadline.").category.contains("review"),"negative commitment routed to review");
  check(NoteEngine.group(n.note(7,0,"Please send the invoice by Thursday."),true).equals("Needs review"),"disputed source not turned into action");
  check(NoteEngine.select(java.util.Arrays.asList(a,a)).size()==1,"dedupe same evidence only");
  check(NoteEngine.group(n.note(12,0,"If we get permission, we should launch tomorrow."),false).equals("Needs review"),"conditional action routed to review");
  NoteEngine.Note earlier=n.note(20,5,"We should meet Monday.");
  NoteEngine.Note later=n.note(21,9,"No, actually make it Tuesday.");
  java.util.List<NoteEngine.Note> corrected=NoteEngine.select(java.util.Arrays.asList(earlier,later));
  check(corrected.size()==2,"both evidence passages kept");
  check(NoteEngine.group(corrected.get(0),false).equals("Needs review"),"earlier statement flagged");
  check(corrected.get(0).lineId==20&&corrected.get(0).text.equals(earlier.text),"earlier source preserved");
  check(NoteEngine.group(corrected.get(1),false).equals("Needs review"),"correction review");
  NoteEngine.Note distant=n.note(22,70,"No, actually make it Tuesday.");
  check(NoteEngine.select(java.util.Arrays.asList(earlier,distant)).get(0).category.equals("Possible action"),"distant statement unchanged");
  check(NoteEngine.group(n.note(30,10,"The budget is $8000 rupees."),false).equals("Needs review"),"contradictory currency cannot become key fact");
  System.out.println("PASS: note extraction, English/Hindi sample cases, filler, negation, speaker tiers.");
 }
}

