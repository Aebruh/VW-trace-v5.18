package com.gtlive.assistant;
import java.util.*;
/** Distinguish observed patient progress from OCR dropouts, changes in
 * formatting, or tool labels appearing/disappearing. No hidden-state guesses. */
final class ObservationEvidence {
 static String[] fields(String state){return state.split("\\|",-1);}
 static boolean structured(String state){return fields(state).length==12;}
 static boolean meaningfulChange(String old,String next){
  if(old.equals(next)||next.isEmpty())return false;
  if(!structured(old)||!structured(next))return true; // existing simulator fixtures
  String[] a=fields(old),b=fields(next);
  if(a[0].equals("unknown")&&!b[0].equals("unknown"))return true;
  // Valid, known observations at both ends. A dropout is not a change.
  for(int i:new int[]{1,2,3,4,5,6,7,8}){
   if(a[i].isEmpty()||b[i].isEmpty()||a[i].equals(b[i]))continue;
   if(i==5){try{if(Math.abs(Double.parseDouble(a[i])-Double.parseDouble(b[i]))<.005)continue;}catch(Exception ignored){continue;}}
   return true;
  }
  if(!b[9].isEmpty()&&!b[9].equals(a[9])&&!feedback(b[9]).isEmpty()&&!feedback(a[9]).equals(feedback(b[9])))return true;
  // An observed stock decrease on the same tool is evidence of consumption,
  // not proof the intended surgical objective succeeded.
  Map<String,Integer> x=stock(a[11]),y=stock(b[11]);
  for(String tool:x.keySet())if(y.containsKey(tool)&&y.get(tool)==x.get(tool)-1)return true;
  return false;
 }
 static String feedback(String s){
  String t=Engine.flat(s);
  if(t.contains("electrocuted yourself"))return "shock_failed";
  return Engine.get(t,"((?:you (?:made|mopped|stitched|splinted|scanned|sanitized|disinfected|used|fixed|pinned|gave|applied|failed|performed)|the patient falls into))");
 }
 static Map<String,Integer> stock(String text){
  Map<String,Integer> m=new HashMap<>();
  for(String entry:text.split(";"))for(String tool:Engine.TOOLS)
   if(entry.startsWith(tool)){String n=entry.substring(tool.length());if(n.matches("\\d{1,3}"))m.put(tool,Integer.parseInt(n));}
  return m;
 }
 static void check(boolean x,String message){if(!x)throw new AssertionError(message);}
 public static void main(String[]args){
  String a="Broken Everything||strong|unconscious|2|98.60|0|4|clean|you made an incision|[Pins, Scalpel]|Scalpel10;Pins8;";
  check(!meaningfulChange(a,a),"same state");
  check(!meaningfulChange(a,a.replace("|0|4|","|||")),"missing bones");
  check(!meaningfulChange(a,a.replace("98.60","98.6")),"temperature formatting");
  check(!meaningfulChange(a,a.replace("[Pins, Scalpel]","[Scalpel]")),"tool label dropout");
  check(!meaningfulChange(a,a.replace("Scalpel10;","")),"stock dropout");
  check(!meaningfulChange(a,a.replace("you made an incision","you made an incislon")),"feedback spelling");
  check(meaningfulChange(a,a.replace("|2|98","|1|98")),"incision change");
  check(meaningfulChange(a,a.replace("|0|4|","|1|3|")),"pin change");
  check(meaningfulChange(a,a.replace("unconscious","coming to")),"sedation change");
  check(meaningfulChange(a,a.replace("Pins8;","Pins7;")),"consumption evidence");
  check(meaningfulChange(a,a.replace("you made an incision","you pinned a shattered bone")),"new action feedback");
  check(meaningfulChange(a.replace("Broken Everything","unknown"),a),"diagnosis established");
  System.out.println("12 observation-progress evidence checks passed");
 }
}
