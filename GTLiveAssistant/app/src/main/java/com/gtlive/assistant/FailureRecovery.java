package com.gtlive.assistant;
import java.util.*;
/** Reassess an observed failed turn rather than blindly reissue it.
 * This is a qualitative safety interrupt, not a calibrated failure model. */
final class FailureRecovery {
 static String recommend(String raw,String candidate){
  String t=Engine.flat(raw),receipt=ObservationJournal.feedbackCode(t);
  Set<String> a=Engine.available(raw);
  if(!receipt.endsWith("_fail"))return candidate;
  String pulse=Engine.pulse(t),status=Engine.status(t);
  int n=Engine.num(Engine.inc(t));
  boolean reduced=t.contains("hard to see")||t.contains("harder to see");
  boolean bleeding=t.contains("losing blood")||t.contains("nasty scar");
  boolean rapid=Engine.rapid(t);
  if(Engine.blind(t)&&a.contains("Sponge"))return "Sponge";
  if(status.equals("heart stopped")&&a.contains("Defibrillator"))return "Defibrillator";
  if((pulse.equals("extremely weak")||pulse.equals("weak")&&rapid)&&a.contains("Transfusion"))return "Transfusion";
  if(n>0&&(status.equals("awake")||status.equals("coming to"))&&a.contains("Anesthetic"))return "Anesthetic";
  if(receipt.equals("anesthetic_fail")&&status.equals("near coma")&&candidate.equals("Anesthetic"))return "Reading status";
  // Reduce the observed complication before returning to the failed repair.
  if(reduced&&!receipt.equals("sponge_fail")&&a.contains("Sponge"))return "Sponge";
  if(bleeding&&n>=(t.contains("tough skin")?2:1)&&
     (rapid||receipt.equals("scalpel_fail")||receipt.equals("pins_fail"))&&
     a.contains("Clamp")&&!receipt.equals("clamp_fail")&&
     !pulse.equals("strong"))return "Clamp";
  return candidate;
 }
 static void check(String raw,String next,String want){String got=recommend(raw,next);if(!got.equals(want))throw new AssertionError(got+" expected "+want);}
 public static void main(String[]args){
  String base="Surg-E\nDiagnosis: Brain Tumor\nPulse: Steady Status: Unconscious\nTemp: 98.6\nIncisions: 4\nScalpel Clamp Sponge Anesthetic Transfusion Defibrillator Stitches\nGive up!";
  check(base+"\nYou made a nasty scar. Patient is losing blood.","Scalpel","Clamp");
  check(base+"\nYou made a nasty scar. It is becoming hard to see your work.","Scalpel","Sponge");
  check(base.replace("Steady","Extremely weak")+"\nYou made a nasty scar.","Scalpel","Transfusion");
  check(base.replace("Unconscious","Heart stopped")+"\nYou made a nasty scar.","Scalpel","Defibrillator");
  check(base.replace("Unconscious","Coming to")+"\nYou made a nasty scar.","Scalpel","Anesthetic");
  check(base+"\nYou made an incision.","Scalpel","Scalpel");
  System.out.println("6 skill-failure recovery fixtures passed");
 }
}
