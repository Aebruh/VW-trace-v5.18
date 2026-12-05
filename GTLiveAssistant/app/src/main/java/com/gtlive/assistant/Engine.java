package com.gtlive.assistant;
import java.util.*;
import java.util.regex.*;
/** Advisory policy for the Growtopia minigame only. */
public final class Engine {
 static String get(String t,String p){Matcher m=Pattern.compile(p).matcher(t);return m.find()?m.group(1):"";}
 static int num(String s){return s.isEmpty()?0:Integer.parseInt(s);}
 static String norm(String s){return s.toLowerCase(Locale.ROOT).replace('’','\'').replaceAll("[\\t\\u00a0]+"," ");}
 static final String[] TOOLS={"Sponge","Anesthetic","Stitches","Scalpel","Ultrasound","Antiseptic","Lab Kit","Antibiotics","Transfusion","Splint","Pins","Clamp","Defibrillator","Fix it","Love Mallet"};
 static final Map<String,Integer> DEPTH=new LinkedHashMap<>();
 static {DEPTH.put("kidney failure",1);DEPTH.put("liver infection",2);DEPTH.put("brain tumor",5);DEPTH.put("brain tumour",5);DEPTH.put("lung tumor",1);DEPTH.put("lung tumour",1);DEPTH.put("heart attack",2);DEPTH.put("appendicitis",3);DEPTH.put("swallowed a world lock",2);DEPTH.put("herniated disc",3);DEPTH.put("damaged spine",3);DEPTH.put("spine is damaged",3);DEPTH.put("broken everything",2);DEPTH.put("run over by a truck",2);DEPTH.put("serious head injury",1);DEPTH.put("serious trauma",2);DEPTH.put("massive trauma",3);DEPTH.put("nose job",1);DEPTH.put("self-esteem issues",1);DEPTH.put("torn punching muscle",1);DEPTH.put("gem cuts",2);DEPTH.put("broken heart",2);DEPTH.put("grumbleteeth",1);DEPTH.put("chicken feet",2);DEPTH.put("chaos infection",3);DEPTH.put("lupus",3);DEPTH.put("brainworms",2);DEPTH.put("moldy guts",2);DEPTH.put("ecto-bones",0);DEPTH.put("fatty-liver",3);DEPTH.put("fatty liver",3);}
 static String label(String s){return "(?<![a-z])"+s.toLowerCase(Locale.ROOT).replace(" ","\\s+")+"[!?.]?(?![a-z])";}
 static Set<String> available(String raw){
  Set<String> out=new HashSet<>();
  for(String line:norm(raw).split("\\n")){
   String rest=line.trim();Set<String> seen=new HashSet<>();
   for(String tool:TOOLS)if(Pattern.compile(label(tool)).matcher(line).find()){seen.add(tool);rest=rest.replaceAll(label(tool)," ");}
   if(seen.size()>=2||rest.replaceAll("[0-9\\s!.,:|]","").isEmpty())out.addAll(seen);
  }
  return out;
 }
 static String legal(Set<String>a,String tool){return a.contains(tool)?tool:"Check "+tool;}
 static String choose(Set<String>a,String... tools){for(String s:tools)if(a.contains(s))return s;return "Check panel";}
 // Relative game tool units, not actual prices; uncalibrated risk heuristics.
 static String optionalPrep(Set<String>a,double f,boolean rising,boolean fast,boolean dirty,boolean filthy,boolean poor,int n,int depth,boolean unknown,boolean awake,boolean coming){
  int remaining=unknown?Math.max(4,9-n):Math.max(1,depth-n)*2+1+n;
  if(awake||coming)remaining++;
  double heat=fast?0.7:rising?0.25:dirty?0.15:0.0;
  double projected=f+heat*remaining;
  String best="";double bestValue=0;
  double feverRisk=Math.max(0,projected-103.5)*(fast?1.8:1.0);
  String fever=a.contains("Antibiotics")?"Antibiotics":"Lab Kit";
  double feverCost=a.contains("Antibiotics")?1.8:3.6;
  if(a.contains(fever)&&f>100.4&&feverRisk>feverCost){best=fever;bestValue=feverRisk-feverCost;}
  double cleanValue=dirty&&n==0&&!filthy?Math.max(0,remaining*0.32+(rising?1.0:0)-1.65):0;
  if(a.contains("Antiseptic")&&cleanValue>bestValue){best="Antiseptic";bestValue=cleanValue;}
  double visibilityValue=poor&&n>0?Math.max(0,remaining*0.20-1.5):0;
  if(a.contains("Sponge")&&visibilityValue>bestValue){best="Sponge";}
  return best;
 }
 public static String advise(String raw){return advise(raw,false);}
 public static String advise(String raw,boolean green){
  String t=norm(raw).replaceAll("\\s+"," ");
  Set<String>a=available(raw);
  String pulse=get(t,"pulse\\s*[:\\-]?\\s*(extremely weak|strong|steady|weak)");
  String status=get(t,"status\\s*[:\\-]?\\s*(heart\\s+stopped|near coma|coming to|unconscious|unconsious|awake)");
  String temp=get(t,"temp(?:erature)?\\s*[:\\-]?\\s*(\\d{2,3}(?:\\.\\d+)?)");
  String inc=get(t,"incisions?\\s*[:\\-]?\\s*(\\d+)");
  if(pulse.isEmpty()||status.isEmpty()||temp.isEmpty()||inc.isEmpty())return "Reading stats";
  if(a.isEmpty())return "Reading tools";
  int n=num(inc);double f=Double.parseDouble(temp);
  if(n>20||f<90||f>115)return "Check OCR";
  boolean awake=status.equals("awake"),coming=status.equals("coming to"),blind=t.contains("can't see what you are doing")||t.contains("cannot see what you are doing")||t.contains("impossible to see anything"),poor=t.contains("hard to see your work")||t.contains("harder to see your work"),bleed=t.contains("patient is losing blood"),rapid=t.contains("losing blood quickly")||t.contains("losing blood very quickly"),rising=t.contains("fever is climbing")||t.contains("fever is slowly rising"),fast=t.contains("climbing rapidly");
  boolean dirty=t.matches(".*operation site\\s*:\\s*(not sanitized|unclean|unsanitary).*"),filthy=t.contains("absolutely filthy"),tough=t.contains("tough skin");
  int shattered=num(get(t,"(\\d+)\\s+shattered")),broken=num(get(t,"(\\d+)\\s+broken"));
  boolean unknown=t.contains("not been diagnosed")||t.contains("undiagnosed")||t.contains("diagnosis: unknown");
  boolean boneOnly=t.contains("broke his leg")||t.contains("broke her leg")||t.contains("broke their leg")||t.contains("broke his arm")||t.contains("broke her arm")||t.contains("broke their arm")||t.contains("broken leg")||t.contains("broken arm");
  boolean flu=t.contains("bird flu")||t.contains("turtle flu")||t.contains("monkey flu");
  boolean fixed=t.contains("problem has been fixed")||t.contains("problem has been repaired")||t.contains("successfully fixed")||t.contains("patient has been fixed")||t.contains("fixed the problem")||t.contains("problem is fixed")||t.contains("diagnosis has been fixed")||t.contains("you fixed")||t.contains("problem was fixed");
  String diagnosis="";for(String d:DEPTH.keySet())if(t.contains(d)){diagnosis=d;break;}
  boolean nose=diagnosis.equals("nose job")||diagnosis.equals("self-esteem issues");
  boolean fix=a.contains("Fix it"), ready=green&&n>0;
  String fever=a.contains("Antibiotics")?"Antibiotics":"Lab Kit";
  boolean repair=unknown||(!boneOnly&&!flu&&!fixed&&!nose);
  int depth=DEPTH.getOrDefault(diagnosis,5);if(tough)depth=Math.max(2,depth);
  if(status.equals("heart stopped"))return legal(a,"Defibrillator");
  if(blind)return legal(a,"Sponge");
  if(t.contains("love struck"))return legal(a,"Love Mallet");
  if(pulse.equals("extremely weak")||(pulse.equals("weak")&&rapid))return legal(a,"Transfusion");
  if(n>0&&awake)return legal(a,"Anesthetic");
  if(f>=106||(f>103&&fast))return legal(a,fever);
  if(rapid&&n>0&&repair&&!fix&&!fixed&&a.contains("Clamp"))return "Clamp";
  if(rapid&&n==0&&a.contains("Stitches"))return "Stitches";
  if(flu)return legal(a,fever);
  // A yellow visibility warning is not a mandatory move. Finish short paths first.
  if(boneOnly||fixed){
   if(shattered>0){if(n>0&&a.contains("Pins"))return "Pins";if(awake||coming)return legal(a,"Anesthetic");return legal(a,"Scalpel");}
   if(n>0)return legal(a,"Stitches");
   if(broken>0&&a.contains("Splint"))return "Splint";
   if(bleed)return legal(a,"Stitches");
   if(f>100.4)return legal(a,fever);
   return "Check completion";
  }
  // Close after objective is unlocked; preserve two openings for tough-skin cases.
  if(fix){
   if(shattered>0){if(n>0&&a.contains("Pins"))return "Pins";if(n==0)return awake||coming?legal(a,"Anesthetic"):legal(a,"Scalpel");}
   if(n>0&&(!tough||n>2))return legal(a,"Stitches");
   if(tough&&broken>0&&a.contains("Splint"))return "Splint";
   return "Fix it";
  }
  if(ready&&a.contains("Ultrasound"))return "Ultrasound";
  // A diagnosis alone never permits closing an unfinished objective.
  if(unknown&&n==0&&broken>0&&shattered==0&&a.contains("Ultrasound"))return "Ultrasound";
  if(nose&&n>0)return legal(a,"Stitches");
  if(shattered>0&&n>0&&a.contains("Pins"))return "Pins";
  String prep=optionalPrep(a,f,rising,fast,dirty,filthy,poor,n,depth,unknown,awake,coming);
  if(!prep.isEmpty())return prep;
  if(awake||coming)return legal(a,"Anesthetic");
  if(ready&&a.contains("Lab Kit")&&unknown)return "Lab Kit";
  if(unknown&&n>=5)return choose(a,"Ultrasound","Lab Kit");
  if(!unknown&&n>=depth&&a.contains("Ultrasound"))return "Ultrasound";
  // Never stitch simply because the guessed incision target was reached.
  if(!unknown&&!diagnosis.isEmpty()&&n>depth+1)return "Check Fix it";
  if(ready&&!unknown&&!nose)return "Check Fix it";
  return legal(a,"Scalpel");
 }
}