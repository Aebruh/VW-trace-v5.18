package com.gtlive.assistant;
import java.util.*;
import java.util.regex.*;
/** Advisory policy for the Growtopia minigame only. */
public final class Engine {
 static String get(String t,String p){Matcher m=Pattern.compile(p).matcher(t);return m.find()?m.group(1):"";}
 static int num(String s){return s.isEmpty()?0:Integer.parseInt(s);}
 static String norm(String s){return s.toLowerCase(Locale.ROOT).replace('’','\'').replaceAll("[\\t\\u00a0]+"," ").replace("incislons","incisions").replace("incis ions","incisions").replace("unc ons cious","unconscious");}
 static final String[] TOOLS={"Sponge","Anesthetic","Stitches","Scalpel","Ultrasound","Antiseptic","Lab Kit","Antibiotics","Transfusion","Splint","Pins","Clamp","Defibrillator","Fix it","Love Mallet"};
 static final Map<String,Integer> DEPTH=new LinkedHashMap<>();
 static {DEPTH.put("kidney failure",1);DEPTH.put("liver infection",2);DEPTH.put("brain tumor",5);DEPTH.put("brain tumour",5);DEPTH.put("lung tumor",1);DEPTH.put("lung tumour",1);DEPTH.put("heart attack",2);DEPTH.put("appendicitis",3);DEPTH.put("swallowed a world lock",2);DEPTH.put("herniated disc",3);DEPTH.put("damaged spine",3);DEPTH.put("spine is damaged",3);DEPTH.put("broken everything",2);DEPTH.put("run over by a truck",2);DEPTH.put("serious head injury",1);DEPTH.put("serious trauma",2);DEPTH.put("massive trauma",3);DEPTH.put("nose job",1);DEPTH.put("self-esteem issues",1);DEPTH.put("torn punching muscle",1);DEPTH.put("gem cuts",2);DEPTH.put("broken heart",2);DEPTH.put("grumbleteeth",1);DEPTH.put("chicken feet",2);DEPTH.put("chaos infection",3);DEPTH.put("lupus",3);DEPTH.put("brainworms",2);DEPTH.put("moldy guts",2);DEPTH.put("ecto-bones",0);DEPTH.put("fatty-liver",3);DEPTH.put("fatty liver",3);}
 static String label(String s){return "(?<![a-z])"+s.toLowerCase(Locale.ROOT).replace(" ","\\s+")+"[!?.]?(?![a-z])";}
 static Set<String> available(String raw){
  Set<String> out=new HashSet<>();
  if(raw.toLowerCase(Locale.ROOT).contains("growpedia panel")){
   for(String line:norm(raw).split("\\n"))if(line.startsWith("growpedia enabled:")){
    String enabled=line.substring("growpedia enabled:".length());
    for(String tool:TOOLS)if(Pattern.compile(label(tool)).matcher(enabled).find())out.add(tool);
   }
   return out;
  }
  for(String line:norm(raw).split("\\n")){
   // Expand unambiguous clipped labels in the game tool row only.
   String clipped=line.trim().replaceAll("[.\\u2026]+","").trim();
   String[][] aliases={{"anesth","Anesthetic"},{"ultraso","Ultrasound"},{"antisep","Antiseptic"},{"antibio","Antibiotics"},{"transfu","Transfusion"},{"defibri","Defibrillator"}};
   for(String[] pair:aliases)if(clipped.matches(pair[0]+"[a-z]{0,3}(?:\\s+\\d+)?"))out.add(pair[1]);
   // A tool row may contain multiple shortened labels, not just one.
   // Expand only on rows containing tool labels and no prose.
   String expanded=line;
   for(String[] pair:aliases)expanded=expanded.replaceAll("(?i)(?<![a-z])"+pair[0]+"[a-z]{0,3}(?:\\.{1,3}|…)?(?![a-z])",pair[1].toLowerCase(Locale.ROOT));
   String rest=expanded.trim();Set<String> seen=new HashSet<>();
   for(String tool:TOOLS)if(Pattern.compile(label(tool)).matcher(expanded).find()){seen.add(tool);rest=rest.replaceAll(label(tool)," ");}
   if(rest.replaceAll("[0-9\\s!.,:|…]","").isEmpty()||seen.size()>=2&&!line.matches(".*(?:patient|you |diagnosis|operation site|fever|blood).*"))out.addAll(seen);
  }
  return out;
 }
 static String legal(Set<String>a,String tool){return a.contains(tool)?tool:"Check "+tool;}
 static String choose(Set<String>a,String... tools){for(String s:tools)if(a.contains(s))return s;return "Check panel";}

 static String flat(String raw){return norm(raw).replaceAll("\\s+"," ");}
 static String pulse(String t){return get(t,"pulse\\s*[:;\\-]?\\s*(extremely\\s+weak|strong|steady|weak)");}
 static String status(String t){return get(t,"status\\s*[:;\\-]?\\s*(heart\\s+stopped|near\\s+coma|coming\\s+to|unconscious|unconsious|awake)");}
 static String inc(String t){return get(t,"incisions?\\s*[:;\\-]?\\s*(\\d+)");}
 static String temp(String t){return get(t,"temp(?:erature)?\\s*[:;\\-]?\\s*(\\d{2,3}(?:[.,]\\d+)?)").replace(',','.');}
 static boolean rapid(String t){return t.matches(".*losing\\s+blood\\s+(?:very\\s+)?quickly.*");}
 static boolean fast(String t){return t.matches(".*(?:fever|temperature).{0,28}climbing\\s+rapidly.*");}
 static boolean rising(String t){return fast(t)||t.matches(".*fever.{0,25}(?:climbing|rising).*");}
 static boolean blind(String t){return t.contains("can't see what you are doing")||t.contains("cannot see what you are doing")||t.contains("impossible to see anything");}
 static boolean nativeTitle(String t){return t.matches(".*\\b(?:surg|train)\\s*[-– ]\\s*e\\b.*");}
 static boolean nativeComplete(String raw){
  String t=flat(raw);
  return nativeTitle(t)&&!pulse(t).isEmpty()&&!status(t).isEmpty()&&!inc(t).isEmpty()&&!temp(t).isEmpty()&&available(raw).size()>=5;
 }
 // The native panel omits zero-valued bone fields, unlike the simulator.
 // Only infer omissions from a complete diagnosed panel; never from a
 // truncated counter or a visibility-blocked screen.
 static String nativeEvidence(String raw){
  String t=flat(raw);Set<String>a=available(raw);
  if(!nativeComplete(raw)||blind(t)||a.contains("Ultrasound")||t.contains("not been diagnosed"))return raw;
  String b=get(t,"(\\d+)\\s+broken"),s=get(t,"(\\d+)\\s+shattered");
  var diagnosis=GameKnowledge.identify(t);
  if(!t.contains("bones")&&b.isEmpty()&&s.isEmpty()&&diagnosis!=null&&diagnosis.broken()==0&&diagnosis.shattered()==0)return raw+"\nBones: 0 broken, 0 shattered";
  // A well-formed single-counter line with no trailing comma is native UI.
  for(String line:norm(raw).split("\\n")){
   if(b.isEmpty()&&line.matches(".*\\bbones\\s*:\\s*\\d+\\s+shattered\\s*"))return raw+"\n0 broken";
   if(s.isEmpty()&&line.matches(".*\\bbones\\s*:\\s*\\d+\\s+broken\\s*"))return raw+"\n0 shattered";
  }
  return raw;
 }
 static boolean visibilityBlocked(String t,Set<String>a){
  return blind(t)||nativeTitle(t)&&a.size()==1&&a.contains("Sponge")&&!inc(t).isEmpty();
 }
 static boolean livePanel(String raw){
  String t=flat(raw);
  boolean title=t.matches(".*\\b(?:surg|train)\\s*[-– ]\\s*e\\b.*");
  int anchors=(pulse(t).isEmpty()?0:1)+(status(t).isEmpty()?0:1)+(inc(t).isEmpty()?0:1)+(temp(t).isEmpty()?0:1);
  return title&&anchors>=2&&(t.contains("give up")||anchors>=3)&&!available(raw).isEmpty();
 }
 static boolean forcedVisibility(String raw){
  String t=flat(raw);Set<String>a=available(raw);
  boolean anchor=t.contains("give up")&&(t.contains("surg-e")||t.contains("train-e")||t.contains("incisions")||t.contains("pulse")||t.contains("status"));
  return anchor&&blind(t)&&a.contains("Sponge");
 }
 static boolean urgent(String raw,String candidate){
  String t=flat(raw), p=pulse(t), v=temp(t);double f=v.isEmpty()?98.6:Double.parseDouble(v);
  return candidate.equals("Defibrillator")||candidate.equals("Sponge")&&blind(t)||
   candidate.equals("Transfusion")&&(p.equals("extremely weak")||p.equals("weak")&&rapid(t))||
   candidate.equals("Stitches")&&rapid(t)||
   (candidate.equals("Lab Kit")||candidate.equals("Antibiotics"))&&(f>=104||fast(t)&&f>=102)||
   candidate.equals("Anesthetic")&&status(t).equals("awake")&&num(inc(t))>0;
 }
 public static String advise(String raw){return advise(raw,false);}
 public static String advise(String raw,boolean green){
  String t=flat(raw);Set<String>a=available(raw);
  String p=pulse(t),st=status(t),ts=temp(t),is=inc(t);
  if(a.isEmpty())return "Reading tools";
  // Urgent recommendations need only their relevant observed fields.
  if(st.equals("heart stopped"))return legal(a,"Defibrillator");
  if(blind(t))return legal(a,"Sponge");
  if(p.equals("extremely weak"))return legal(a,"Transfusion");
  if(ts.isEmpty()||is.isEmpty()||p.isEmpty()||st.isEmpty())return "Reading stats";
  int n=num(is);double f=Double.parseDouble(ts);
  if(n>20||f<90||f>115)return "Check OCR";
  boolean awake=st.equals("awake"),coming=st.equals("coming to"),sleep=st.equals("unconscious")||st.equals("unconsious")||st.equals("near coma");
  boolean bleed=t.contains("losing blood"),rapid=rapid(t),fast=fast(t),rising=rising(t);
  boolean dirty=t.matches(".*operation site\\s*[:;]?\\s*(not sanitized|unclean|unsanitary).*"),filthy=t.contains("absolutely filthy"),tough=t.contains("tough skin");
  boolean poor=t.contains("hard to see your work")||t.contains("harder to see your work");
  int shattered=num(get(t,"(\\d+)\\s+shattered")),broken=num(get(t,"(\\d+)\\s+broken"));
  boolean unknown=t.contains("not been diagnosed")||t.contains("undiagnosed")||t.contains("diagnosis: unknown");
  boolean boneOnly=t.matches(".*(?:broke (?:his|her|their) (?:leg|arm)|broken (?:leg|arm)).*");
  boolean flu=t.contains("bird flu")||t.contains("turtle flu")||t.contains("monkey flu");
  boolean fixed=t.contains("problem has been fixed")||t.contains("problem has been repaired")||t.contains("successfully fixed")||t.contains("patient has been fixed")||t.contains("fixed the problem")||t.contains("problem is fixed")||t.contains("diagnosis has been fixed")||t.contains("you fixed")||t.contains("problem was fixed");
  String diagnosis="";for(String d:DEPTH.keySet())if(t.contains(d)){diagnosis=d;break;}
  boolean nose=diagnosis.equals("nose job")||diagnosis.equals("self-esteem issues");
  boolean fix=a.contains("Fix it");
  String fever=a.contains("Antibiotics")?"Antibiotics":"Lab Kit";
  // Hard constraints take precedence over the resource heuristic.
  if(p.equals("weak")&&rapid&&a.contains("Transfusion"))return "Transfusion";
  if(n>0&&awake)return legal(a,"Anesthetic");
  if(f>=104||(fast&&f>=102))return legal(a,fever);
  if(rapid&&n==0&&a.contains("Stitches"))return "Stitches";
  if(t.contains("love struck"))return legal(a,"Love Mallet");
  if(flu)return f>100.4||rising?legal(a,fever):"Check completion";
  // No cutting in an unresolved zero-depth game objective.
  // Early information is worth one tool when the alternatives may waste moves.
  if(unknown){
   if(fast&&n==0&&f>=100.4)return legal(a,fever);
   if(n==0&&(green||bleed||p.equals("weak")||broken>0||shattered>0||t.contains("stabbed the patient in a vital organ"))){
    if(rapid&&a.contains("Stitches"))return "Stitches";
    return choose(a,"Ultrasound","Lab Kit");
   }
   if(green)return choose(a,"Ultrasound","Lab Kit");
   if(n>0&&coming)return legal(a,"Anesthetic");
   if(n>=3||rapid)return choose(a,"Ultrasound","Lab Kit");
   // Stable, apparently nonzero-depth opening: progress without an unnecessary scan.
   if(dirty&&!filthy&&n==0&&f>=100)return legal(a,"Antiseptic");
   if(awake||coming)return legal(a,"Anesthetic");
   if(sleep)return legal(a,"Scalpel");
   return "Check status";
  }
  if(boneOnly||fixed){
   if(shattered>0){if(n>0&&a.contains("Pins"))return "Pins";if(awake||coming)return legal(a,"Anesthetic");return legal(a,"Scalpel");}
   if(n>0||bleed)return legal(a,"Stitches");
   if(broken>0)return legal(a,"Splint");
   if(f>100.4)return legal(a,fever);
   return "Check completion";
  }
  if(fix){
   if(shattered>0){if(n>0&&a.contains("Pins"))return "Pins";if(n==0)return awake||coming?legal(a,"Anesthetic"):legal(a,"Scalpel");}
   if(n>0&&(!tough||n>2))return legal(a,"Stitches");
   if(tough&&broken>0&&a.contains("Splint"))return "Splint";
   return "Fix it";
  }
  if(nose&&n>0)return legal(a,"Stitches");
  if(diagnosis.isEmpty())return choose(a,"Ultrasound","Lab Kit");
  int depth=DEPTH.get(diagnosis);if(tough)depth=Math.max(2,depth);
  if(rapid&&n>0&&a.contains("Clamp"))return "Clamp";
  if(shattered>0&&n>0&&a.contains("Pins"))return "Pins";
  if(green&&a.contains("Ultrasound"))return "Ultrasound";
  // Do not exceed a confirmed depth or close before the objective becomes available.
  if(n>=depth)return choose(a,"Ultrasound");
  int remaining=2*Math.max(0,depth-n)+n+1+broken+shattered;
  if(f>100.4&&rising&&(f+(fast?1.0:0.3)*remaining>=106))return legal(a,fever);
  if(dirty&&!filthy&&n==0&&(remaining>=6||rising))return legal(a,"Antiseptic");
  if(poor&&remaining>=7&&n>0)return legal(a,"Sponge");
  if(awake||coming)return legal(a,"Anesthetic");
  return sleep?legal(a,"Scalpel"):"Check status";
 }
 // Regression fixtures transcribed from the player's screenshots.
 public static void main(String[] args){
  String web="Growpedia panel\nSurg-E\nThe patient has not been diagnosed.\nPulse: Strong Status: Awake\nTemp: 100.2 Operation site: Unclean\nIncisions: 0\nSponge Defibrillator Stitches Splint Fix it\nGrowpedia enabled: Anesthetic; Scalpel; Ultrasound; Antiseptic; Lab Kit;\nGrowpedia log count: 1";
  if(!available(web).equals(Set.of("Anesthetic","Scalpel","Ultrasound","Antiseptic","Lab Kit")))throw new AssertionError("Growpedia faded tools must not count");

  String tools="\nSponge Anesthetic Stitches Scalpel Ultrasound Antiseptic Lab Kit\nTransfusion";
  String unknown="The patient has not been diagnosed.\n";
  check("zero-depth suspected",unknown+"Pulse: Strong Status: Unconscious\nTemp: 98.6 Operation site: Clean\nIncisions: 0\nPatient is losing blood!\nYou stabbed the patient in a vital organ!"+tools,true,"Ultrasound");
  check("high fever",unknown+"Pulse: Strong Status: Awake\nTemp: 104.6 Operation site: Unclean\nIncisions: 0\nPatient's fever is climbing rapidly!"+tools,true,"Lab Kit");
  check("bird flu","Patient is showing signs of the bird flu.\nPulse: Strong Status: Awake\nTemp: 106.1 Operation site: Unclean\nIncisions: 0\nPatient's fever is climbing rapidly!\nAntibiotics Sponge Anesthetic Stitches",true,"Antibiotics");
  check("head injury opening",unknown+"Pulse: Weak Status: Awake\nTemp: 98.6 Operation site: Unclean\nIncisions: 0\nPatient is losing blood very quickly!"+tools,false,"Transfusion");
  check("head injury bleeding",unknown+"Pulse: Strong Status: Awake\nTemp: 98.6 Operation site: Unclean\nIncisions: 0\nPatient is losing blood very quickly!"+tools,false,"Stitches");
  check("broken arm","Patient broke his arm.\nPulse: Strong Status: Unconscious\nTemp: 98.6 Operation site: Not sanitized\nIncisions: 0 Bones: 1 broken\nPatient is losing blood slowly.\nSplint Stitches Sponge Anesthetic",true,"Stitches");
  check("spine","Patient's spine is damaged.\nPulse: Strong Status: Unconscious\nTemp: 100.4 Operation site: Clean\nIncisions: 2\nScalpel Stitches Anesthetic Sponge",false,"Scalpel");
  check("zero green clean",unknown+"Pulse: Strong Status: Awake\nTemp: 98.6 Operation site: Clean\nIncisions: 0"+tools,true,"Ultrasound");
  check("heart stop","Status: Heart stopped!\nDefibrillator Sponge",false,"Defibrillator");
  Set<String> clipped=available("Anesth...\nUltraso...\nAntisep...\nAntibio...\nTransfu...\nClamp\nLab Kit");
  if(!clipped.containsAll(Set.of("Anesthetic","Ultrasound","Antiseptic","Antibiotics","Transfusion","Clamp","Lab Kit")))throw new AssertionError("Clipped tool labels");
  if(!forcedVisibility("Surg-E\nIncisions: 4\nYou can't see what you are doing!\n156\nSponge\nGive up!"))throw new AssertionError("single-tool panel");
  if(forcedVisibility("You can't see what you are doing!\nSponge"))throw new AssertionError("not a panel");
  if(!livePanel("Surg-E\nYou treated the source of the infection!\nPulse: Steady\nTemp: 98.6\nIncisions: 2\nStitches Scalpel Sponge"))throw new AssertionError("live panel missing status");
  if(livePanel("Surg-E\nSponge\nGive up!"))throw new AssertionError("insufficient anchors");
  System.out.println("14 game-engine regressions passed");
 }
 static void check(String name,String raw,boolean green,String want){
  String got=advise(raw,green);if(!want.equals(got))throw new AssertionError(name+": expected "+want+" got "+got);
 }
}
