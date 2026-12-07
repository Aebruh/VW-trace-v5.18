package com.gtlive.assistant;
import java.util.*;
import java.util.regex.*;
/** Conservative OCR normalization for isolated tool labels only.
 * No edit-distance guessing, no prose extraction, no arbitrary prefix matches. */
final class ToolLabels {
 static final Map<String,String> names=new HashMap<>();
 static {
  for(String t:Engine.TOOLS)names.put(t.toLowerCase(Locale.ROOT).replace(" ",""),t);
  names.put("anesth","Anesthetic");names.put("ultraso","Ultrasound");
  names.put("antisep","Antiseptic");names.put("antibio","Antibiotics");
  names.put("transfu","Transfusion");names.put("defibri","Defibrillator");
 }
 static String recognize(String raw){
  String t=raw.toLowerCase(Locale.ROOT).trim();
  if(t.length()>40)return "";
  // Stock is optional, but only at an isolated edge, never part of a word.
  t=t.replaceAll("^\\d{1,3}\\s+","").replaceAll("\\s+\\d{1,3}$","").trim();
  t=t.replaceAll("[.!?…]+$","").trim();
  if(!t.matches("[a-z0-9| ]+"))return "";
  t=t.replace(" ","");
  String exact=names.get(t);if(exact!=null)return exact;
  // Only well-known glyph confusions. All normalized candidates must agree.
  String repaired=t.replace('0','o').replace('1','i').replace('|','l').replace('5','s');
  exact=names.get(repaired);if(exact!=null)return exact;
  // OCR often reads lowercase L as uppercase I or digit 1.
  Set<String> matches=new HashSet<>();
  for(var e:names.entrySet()){
   String k=e.getKey();if(k.length()!=t.length())continue;
   boolean ok=true;
   for(int i=0;i<k.length();i++){
    char a=t.charAt(i),b=k.charAt(i);
    if(a==b)continue;
    if("il1|".indexOf(a)>=0&&"il".indexOf(b)>=0)continue;
    if(a=='0'&&b=='o'||a=='5'&&b=='s')continue;
    ok=false;break;
   }
   if(ok)matches.add(e.getValue());
  }
  return matches.size()==1?matches.iterator().next():"";
 }
 static boolean prose(String t){
  return Engine.flat(t).matches(".*(?:\\byou\\b|\\bpatient\\b|\\bdiagnosis\\b|\\bfever\\b|\\bblood\\b|operation site|\\bincisions\\b|\\bbones\\b|\\bwiki\\b|\\bguide\\b).*");
 }
 static void check(String raw,String want){
  String got=recognize(raw);if(!got.equals(want))throw new AssertionError(raw+" -> "+got+" expected "+want);
 }
 public static void main(String[]args){
  for(String t:Engine.TOOLS)check(t,t);
  check("Anesth...","Anesthetic");check("Ultraso…","Ultrasound");
  check("Sponge 175","Sponge");check("58 Stitches","Stitches");
  check("Sp1int","Splint");check("Sca1pel","Scalpel");check("P1ns","Pins");
  check("F1x it!","Fix it");check("Lab K1t","Lab Kit");
  check("St1tches","Stitches");check("Sp0nge","Sponge");check("Tran sfu...","Transfusion");
  check("You splinted a broken bone.","");check("Patient needs Stitches","");
  check("Scalpel Pins","");check("Sp","");check("anesthxyz","");check("175","");
  check("Sponge 175 188","");check("Pins are available","");
  if(!prose("You used a Sponge")||prose("Splint"))throw new AssertionError("prose gate");
  System.out.println("36 isolated tool-label and prose rejection checks passed");
 }
}
