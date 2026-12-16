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
  System.out.println("PASS: note extraction, English/Hindi sample cases, filler, negation, speaker tiers.");
 }
}
