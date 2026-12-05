package com.gtlive.assistant;
import java.util.*;
import java.util.regex.*;
/** Growtopia game rules only; not medical guidance. */
public final class Engine {
 static String get(String t,String p){Matcher m=Pattern.compile(p).matcher(t);return m.find()?m.group(1):"";}
 static int number(String s){return s.isEmpty()?0:Integer.parseInt(s);}
 static String normal(String s){return s.toLowerCase(Locale.ROOT).replace('’','\'').replaceAll("[\\t\\u00a0]+"," ");}
 static final String[] TOOLS={"Sponge","Anesthetic","Stitches","Scalpel","Ultrasound","Antiseptic","Lab Kit","Antibiotics","Transfusion","Splint","Pins","Clamp","Defibrillator","Fix it","Love Mallet"};
 static final Map<String,Integer> DEPTH=new LinkedHashMap<>();
 static {DEPTH.put("kidney failure",2);DEPTH.put("liver infection",2);DEPTH.put("brain tumor",5);DEPTH.put("brain tumour",5);DEPTH.put("lung tumor",1);DEPTH.put("lung tumour",1);DEPTH.put("heart attack",2);DEPTH.put("appendicitis",3);DEPTH.put("swallowed a world lock",2);DEPTH.put("herniated disc",3);DEPTH.put("damaged spine",3);DEPTH.put("broken everything",2);DEPTH.put("run over by a truck",2);DEPTH.put("serious head injury",1);DEPTH.put("serious trauma",2);DEPTH.put("massive trauma",3);DEPTH.put("nose job",1);DEPTH.put("torn punching muscle",1);DEPTH.put("gem cuts",2);DEPTH.put("broken heart",2);DEPTH.put("grumbleteeth",1);DEPTH.put("chicken feet",2);DEPTH.put("chaos infection",3);DEPTH.put("lupus",3);DEPTH.put("brainworms",2);DEPTH.put("moldy guts",2);DEPTH.put("ecto-bones",1);DEPTH.put("fatty-liver",3);DEPTH.put("fatty liver",3);DEPTH.put("broken arm",0);DEPTH.put("broken leg",1);}
 static String labelRegex(String tool){return "(?<![a-z])"+tool.toLowerCase(Locale.ROOT).replace(" ","\\s+")+"[!?.]?(?![a-z])";}
 static Set<String> available(String raw){
  Set<String> out=new HashSet<>();
  for(String line:normal(raw).split("\\n")){
   line=line.trim();
   // UI labels contain tool names and sometimes item counts, not prose.
   String remainder=line;
   Set<String> seen=new HashSet<>();
   for(String tool:TOOLS){Matcher m=Pattern.compile(labelRegex(tool)).matcher(line);if(m.find()){seen.add(tool);remainder=remainder.replaceAll(labelRegex(tool)," ");}}
   if(remainder.replaceAll("[0-9\\s!.,:|]","").isEmpty())out.addAll(seen);
  }
  return out;
 }
 static final class Choice {String tool;int score;Choice(String t,int s){tool=t;score=s;}}
 static void offer(List<Choice> a,Set<String> legal,String tool,int score){if(legal.contains(tool))a.add(new Choice(tool,score));}
 public static String advise(String raw){
  String t=normal(raw).replaceAll("\\s+"," ");
  Set<String> a=available(raw);
  String pulse=get(t,"pulse\\s*[:\\-]?\\s*(extremely weak|strong|steady|weak)");
  String status=get(t,"status\\s*[:\\-]?\\s*(heart\\s+stopped|near coma|coming to|unconscious|unconsious|awake)");
  String temp=get(t,"temp(?:erature)?\\s*[:\\-]?\\s*(\\d{2,3}(?:\\.\\d+)?)");
  String inc=get(t,"incisions?\\s*[:\\-]?\\s*(\\d+)");
  if(pulse.isEmpty()||status.isEmpty()||temp.isEmpty()||inc.isEmpty()||a.size()<2)return "Reading panel";
  int n=number(inc);double f=Double.parseDouble(temp);
  if(n>20||f<90||f>115)return "Check OCR";
  boolean awake=status.equals("awake"),coming=status.equals("coming to"),blind=t.contains("can't see what you are doing")||t.contains("cannot see what you are doing"),poor=t.contains("hard to see your work"),bleed=t.contains("patient is losing blood"),rapid=t.contains("losing blood quickly")||t.contains("losing blood very quickly"),rising=t.contains("fever is climbing")||t.contains("fever is slowly rising"),fastFever=t.contains("climbing rapidly");
  boolean dirty=t.matches(".*operation site\\s*:\\s*(not sanitized|unclean|unsanitary).*");
  int shattered=number(get(t,"(\\d+)\\s+shattered")),broken=number(get(t,"(\\d+)\\s+broken"));
  boolean unknown=t.contains("not been diagnosed")||t.contains("undiagnosed")||t.contains("diagnosis: unknown");
  String diagnosis="";for(String d:DEPTH.keySet())if(t.contains(d)){diagnosis=d;break;}
  boolean flu=t.contains("bird flu")||t.contains("turtle flu")||t.contains("monkey flu");
  boolean fixed=t.contains("problem has been fixed")||t.contains("problem has been repaired")||t.contains("successfully fixed")||t.contains("patient has been fixed")||t.contains("fixed the problem")||t.contains("problem is fixed")||t.contains("diagnosis has been fixed");
  boolean boneOnly=diagnosis.equals("broken arm")||diagnosis.equals("broken leg");
  boolean needFix=!fixed&&!boneOnly&&!flu&&!diagnosis.isEmpty();
  int depth=DEPTH.getOrDefault(diagnosis,1);if(t.contains("tough skin"))depth=Math.max(2,depth);
  boolean fix=a.contains("Fix it");
  String feverTool=a.contains("Antibiotics")?"Antibiotics":"Lab Kit";
  List<Choice> choices=new ArrayList<>();
  if(blind)return a.contains("Sponge")?"Sponge":"Check visibility";
  if(status.equals("heart stopped"))return a.contains("Defibrillator")?"Defibrillator":"Check game";
  if(t.contains("love struck"))offer(choices,a,"Love Mallet",1200);
  if(pulse.equals("extremely weak"))offer(choices,a,"Transfusion",1150);
  if(n>0&&awake)offer(choices,a,"Anesthetic",1100);
  if(f>=107)offer(choices,a,feverTool,1090);
  if(coming&&n>0&&(needFix||shattered>0||n>1))offer(choices,a,"Anesthetic",1050);
  if(poor)offer(choices,a,"Sponge",1000);
  if(pulse.equals("weak")&&(rapid||n>0))offer(choices,a,"Transfusion",970);
  if(rapid&&n==0)offer(choices,a,"Stitches",960);
  if(rapid&&n>0&&!fix&&needFix&&n<depth)offer(choices,a,"Clamp",920);
  if(f>103||(fastFever&&f>100.4))offer(choices,a,feverTool,910);
  if(unknown){
   if(f>100.4&&rising)offer(choices,a,feverTool,800);
   if(dirty&&n==0)offer(choices,a,"Antiseptic",730);
   offer(choices,a,"Ultrasound",720);
   offer(choices,a,"Lab Kit",600);
  }else{
   if(flu||((rising||f>100.4)&&f>98.7))offer(choices,a,feverTool,850);
   if(dirty&&n==0&&needFix)offer(choices,a,"Antiseptic",820);
   if(fix)offer(choices,a,"Fix it",780);
   if(shattered>0&&n>0)offer(choices,a,"Pins",770);
   if(broken>0&&shattered==0&&n==0)offer(choices,a,"Splint",755);
   if(shattered>0&&n==0){if(awake||coming)offer(choices,a,"Anesthetic",750);else offer(choices,a,"Scalpel",750);}
   if(needFix&&!fix&&n<depth){
    if(awake||coming)offer(choices,a,"Anesthetic",740);else offer(choices,a,"Scalpel",740);
   }
   if(n>0&&(fixed||boneOnly||n>=depth)&&shattered==0)offer(choices,a,"Stitches",710);
   if(broken>0&&shattered==0)offer(choices,a,"Splint",700);
   if(bleed&&n==0)offer(choices,a,"Stitches",690);
   if(f>100.4)offer(choices,a,feverTool,680);
  }
  if(choices.isEmpty())return "Check diagnosis";
  choices.sort((x,y)->Integer.compare(y.score,x.score));
  return choices.get(0).tool;
 }
}