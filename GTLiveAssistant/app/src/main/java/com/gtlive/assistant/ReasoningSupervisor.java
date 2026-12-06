package com.gtlive.assistant;
import java.util.*;
/** Domain-specific reasoning supervisor. No network, external LLM or guessed consciousness.
 * Separates missing evidence from the choice of action. */
public final class ReasoningSupervisor {
 static final String[] STATES={"awake","coming to","unconscious","near coma","heart stopped"};
 static String stateWord(String s){
  String t=Engine.flat(FieldRepair.normalize(s)).replaceAll("[^a-z ]"," ").replaceAll("\\s+"," ").trim();
  Set<String> seen=new HashSet<>();
  for(String v:STATES)if(t.matches(".*\\b"+v+"\\b.*"))seen.add(v);
  if(t.contains("unconsious")||t.contains("unconsc ious"))seen.add("unconscious");
  if(seen.size()==1)return seen.iterator().next();
  if(!seen.isEmpty())return "";
  // Bounded edit-distance recovery only for long, distinctive status words.
  for(String word:t.split(" "))if(word.length()>=9&&distance(word,"unconscious")<=2)return "unconscious";
  return "";
 }
 static int distance(String a,String b){int[] d=new int[b.length()+1];for(int j=0;j<d.length;j++)d[j]=j;
  for(int i=1;i<=a.length();i++){int prev=d[0];d[0]=i;for(int j=1;j<d.length;j++){int old=d[j];d[j]=Math.min(Math.min(d[j]+1,d[j-1]+1),prev+(a.charAt(i-1)==b.charAt(j-1)?0:1));prev=old;}}return d[b.length()];}
 static String recoverStatus(String primary,String focused){
  primary=FieldRepair.normalize(primary);
  if(!Engine.status(Engine.flat(primary)).isEmpty())return primary;
  Set<String> candidates=new HashSet<>();
  for(String line:primary.split("\\n")){
   String t=Engine.flat(line);
   if(t.contains("pulse")||t.contains("status")||t.contains("statu")){
    String v=stateWord(line);if(!v.isEmpty())candidates.add(v);
   }
  }
  if(focused!=null&&!focused.isBlank()){
   String v=stateWord(focused);if(!v.isEmpty())candidates.add(v);
  }
  if(candidates.size()==1)return primary+"\nStatus: "+candidates.iterator().next();
  return primary;
 }
 public record Decision(String action,String reason){}
 static Decision review(String raw,String proposed,String reason){
  String t=Engine.flat(raw);Set<String>a=Engine.available(raw);String p=Engine.pulse(t),st=Engine.status(t),ns=Engine.inc(t),ts=Engine.temp(t);
  int n=ns.isEmpty()?-1:Integer.parseInt(ns);double temp=ts.isEmpty()?Double.NaN:Double.parseDouble(ts);
  boolean awake=st.equals("awake")||st.equals("coming to"),asleep=st.equals("unconscious")||st.equals("unconsious")||st.equals("near coma");
  boolean lab=a.contains("Antibiotics")||t.contains("performed lab work");
  boolean unknown=t.contains("not been diagnosed")||t.contains("undiagnosed")||t.contains("diagnosis: unknown");
  if(proposed.equals("Case ended"))return new Decision(proposed,reason);
  // Current objective and risk checks override an unsafe or stale proposal.
  if(Engine.blind(t)&&a.contains("Sponge"))return new Decision("Sponge","Supervisor: restore visibility");
  if(st.equals("heart stopped")&&a.contains("Defibrillator"))return new Decision("Defibrillator","Supervisor: heart stopped");
  if(p.equals("extremely weak")&&a.contains("Transfusion"))return new Decision("Transfusion","Supervisor: restore pulse");
  if(n>0&&awake&&a.contains("Anesthetic"))return new Decision("Anesthetic","Supervisor: interrupt for waking");
  if(unknown&&n==0&&Engine.rising(t)&&temp>=100.4&&a.contains(lab?"Antibiotics":"Lab Kit"))
   return new Decision(lab?"Antibiotics":"Lab Kit","Supervisor: treat observed fever before more diagnosis");
  if(a.contains(proposed)){
   if(proposed.equals("Scalpel")&&!asleep)return new Decision("Reading status","Supervisor: cutting requires confirmed game consciousness");
   return new Decision(proposed,reason);
  }
  // Independent progress path when the structural search cannot produce a move.
  // It must not invent a diagnosis, bone count, or sleep state.
  if(temp>=102.5&&Engine.rising(t)&&a.contains(lab?"Antibiotics":"Lab Kit"))return new Decision(lab?"Antibiotics":"Lab Kit","Supervisor: fever objective independent of missing field");
  if(unknown&&a.contains("Ultrasound"))return new Decision("Ultrasound","Supervisor: resolve unknown diagnosis");
  if(a.contains("Fix it")&&asleep&&n>=0)return new Decision("Fix it","Supervisor: visible unlocked objective");
  if(n==0&&Engine.rapid(t)&&a.contains("Stitches"))return new Decision("Stitches","Supervisor: initial bleeding");
  if(n==0&&awake&&p.equals("strong")&&GameKnowledge.identify(t)!=null&&GameKnowledge.identify(t).depth()>0&&a.contains("Anesthetic")&&!reason.contains("fixed"))
   return new Decision("Anesthetic","Supervisor: known opening prerequisite");
  return new Decision(proposed,"Evidence required: "+reason);
 }
 public static void main(String[]args){
  String a=recoverStatus("Pulse: Steady Statu: Unconsc ious\nIncisions: 1","");
  if(!Engine.status(Engine.flat(a)).equals("unconscious"))throw new AssertionError(a);
  String b=recoverStatus("Pulse: Strong\nIncisions: 0","Status: Awake");
  if(!Engine.status(Engine.flat(b)).equals("awake"))throw new AssertionError(b);
  String c=recoverStatus("Pulse: Strong\nIncisions: 0","Awake Unconscious");
  if(!Engine.status(Engine.flat(c)).isEmpty())throw new AssertionError("conflicting status");
  String d="Diagnosis: Brain Tumor\nPulse: Strong\nIncisions: 1\nScalpel Stitches";
  if(!review(d,"Scalpel","test").action.equals("Reading status"))throw new AssertionError("unverified cutting");
  String e="The patient has not been diagnosed.\nPulse: Strong Status: Awake\nIncisions: 0\nTemp: 101.6\nPatient's fever is climbing rapidly!\nYou performed lab work on the patient.\nAntibiotics Lab Kit Ultrasound";
  if(!review(e,"Reading diagnosis","test").action.equals("Antibiotics"))throw new AssertionError("fever fallback");
  System.out.println("5 independent reasoning supervisor assertions passed");
 }
}