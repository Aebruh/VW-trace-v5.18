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
 /** A response must be attributable to the tool that was dispatched.
  * Consumption confirms a turn, not a successful repair. Unrelated OCR
  * changes cannot authorize another tool. */
 static boolean responseFor(String action,String old,String next){
  if(old.equals(next)||next.isEmpty())return false;
  if(!structured(old)||!structured(next))return meaningfulChange(old,next);
  String[] a=fields(old),b=fields(next);
  if(!a[1].isEmpty()&&!b[1].isEmpty()&&!a[1].equals(b[1]))return true;
  var before=stock(a[11]);var after=stock(b[11]);
  if(before.containsKey(action)&&after.containsKey(action)&&after.get(action)==before.get(action)-1)return true;
  String oldFeedback=feedback(a[9]),newFeedback=feedback(b[9]);
  if(!newFeedback.equals(oldFeedback)&&belongs(action,newFeedback))return true;
  return switch(action){
   case "Scalpel" -> delta(a,b,4)==1;
   case "Stitches" -> delta(a,b,4)==-1||markerChanged(a,b,"bleed");
   case "Pins" -> delta(a,b,7)==-1&& (delta(a,b,6)==1||a[6].isEmpty()||b[6].isEmpty());
   case "Splint" -> delta(a,b,6)==-1;
   case "Ultrasound" -> a[0].equals("unknown")&&!b[0].equals("unknown");
   case "Anesthetic" -> statusRank(b[3])>statusRank(a[3])&&statusRank(a[3])>=0;
   case "Defibrillator" -> a[3].equals("heart stopped")&&!b[3].isEmpty()&&!b[3].equals("heart stopped");
   case "Transfusion" -> pulseRank(b[2])>pulseRank(a[2])&&pulseRank(a[2])>=0;
   case "Antibiotics" -> lower(a[5],b[5]);
   case "Antiseptic" -> !a[8].isEmpty()&&!b[8].isEmpty()&&!a[8].equals(b[8]);
   case "Sponge" -> markerChanged(a,b,"sight");
   case "Clamp" -> markerChanged(a,b,"bleed");
   default -> false;
  };
 }
 static int delta(String[] a,String[] b,int i){try{return Integer.parseInt(b[i])-Integer.parseInt(a[i]);}catch(Exception ignored){return Integer.MIN_VALUE;}}
 static int statusRank(String s){return switch(s){case "awake"->0;case "coming to"->1;case "unconscious","unconsious"->2;case "near coma"->3;default->-1;};}
 static int pulseRank(String s){return switch(s){case "extremely weak"->0;case "weak"->1;case "steady"->2;case "strong"->3;default->-1;};}
 static boolean lower(String a,String b){try{return Double.parseDouble(b)<Double.parseDouble(a)-.005;}catch(Exception ignored){return false;}}
 static String marker(String s,String label){return Engine.get(s,";"+label+"=([a-z_]+)");}
 static boolean markerChanged(String[]a,String[]b,String label){
  String x=marker(a[9],label),y=marker(b[9],label);
  // An absent warning is not automatically a resolved warning. Require an
  // explicitly observed improvement; otherwise use fresh receipt/stock.
  if(label.equals("sight"))return x.equals("blocked")&&y.equals("reduced");
  return x.equals("rapid")&&(y.equals("medium")||y.equals("slow"))||x.equals("medium")&&y.equals("slow");
 }
 static boolean belongs(String action,String f){
  return switch(action){
   case "Scalpel" -> f.equals("you made")||f.startsWith("scalpel_")||f.equals("overcut");
   case "Stitches" -> f.equals("you stitched")||f.startsWith("stitches_");
   case "Pins" -> f.equals("you pinned")||f.startsWith("pins_");
   case "Splint" -> f.equals("you splinted")||f.startsWith("splint_");
   case "Ultrasound" -> f.equals("you scanned")||f.startsWith("ultrasound_");
   case "Anesthetic" -> f.equals("the patient falls into")||f.startsWith("anesthetic_");
   case "Sponge" -> f.equals("you mopped")||f.startsWith("sponge_");
   case "Clamp" -> f.startsWith("clamp_");
   case "Transfusion" -> f.startsWith("transfusion_");
   case "Defibrillator" -> f.equals("shock_failed")||f.startsWith("defibrillator_");
   case "Antiseptic" -> f.equals("you sanitized")||f.equals("you disinfected")||f.startsWith("antiseptic_");
   case "Lab Kit" -> f.equals("you performed")||f.startsWith("lab_");
   case "Antibiotics" -> f.startsWith("antibiotics_");
   case "Fix it" -> f.equals("you fixed")||f.startsWith("fix_");
   case "Love Mallet" -> f.startsWith("mallet_");
   default -> false;
  };
 }
 static String feedback(String s){
  String t=Engine.flat(s);
  String code=Engine.get(t,";receipt=([a-z_]+)");if(!code.isEmpty())return code;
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
  check(!responseFor("Pins",a,a.replace("98.60","99.1")),"unrelated fever does not confirm pin");
  check(!responseFor("Pins",a,a.replace("Scalpel10;","Scalpel9;")),"unrelated stock");
  check(responseFor("Pins",a,a.replace("Pins8;","Pins7;")),"requested tool consumption");
  check(responseFor("Pins",a,a.replace("|0|4|","|1|3|")),"observed pin effect");
  check(responseFor("Scalpel",a,a.replace("|2|98","|3|98")),"observed incision effect");
  check(!responseFor("Scalpel",a,a.replace("|2|98","|1|98")),"wrong incision direction");
  check(responseFor("Pins",a,a.replace("you made an incision",";receipt=pins_fail")),"pin failure feedback");
  check(!responseFor("Splint",a,a.replace("you made an incision",";receipt=pins_fail")),"wrong tool failure feedback");
  String blind=a.replace("you made an incision",";sight=blocked;bleed=rapid");
  check(!responseFor("Sponge",blind,blind.replace("blocked","not_reported")),"missing sight warning is not success");
  check(!responseFor("Clamp",blind,blind.replace("rapid","not_reported")),"missing bleeding warning is not success");
  check(responseFor("Clamp",blind,blind.replace("rapid","slow")),"observed bleeding improvement");
  check(responseFor("Sponge",blind,blind.replace("blocked","reduced")),"observed visibility improvement");
  System.out.println("24 observation-progress and action-response evidence checks passed");
 }
}
