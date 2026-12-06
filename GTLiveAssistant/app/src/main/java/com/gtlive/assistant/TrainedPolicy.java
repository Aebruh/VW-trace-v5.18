package com.gtlive.assistant;
import java.util.*;
/** Experimental Growtopia game-only policy. Port of train.py's scoring function. */
public final class TrainedPolicy {
 static final double[] W={-2.165940996789911,-1.6959842665159948,1.6079985048338736,-1.1854981683107058,0.565070860635149,-2.4057143070743026,-1.5062627864400298,-1.8107438024249283,-2.530941358788232,3.2830862641787286,0.5838307289919542,-0.7214288828613634,2.0849708254501556,-0.21397601550072054};
 static final Set<String> FLU=Set.of("bird","turtle","monkey"), BONE=Set.of("arm","leg");
 static final Map<String,String> ACTION=Map.ofEntries(Map.entry("scan","Ultrasound"),Map.entry("lab","Lab Kit"),Map.entry("med","Antibiotics"),Map.entry("blood","Transfusion"),Map.entry("stitch","Stitches"),Map.entry("sponge","Sponge"),Map.entry("clean","Antiseptic"),Map.entry("sleep","Anesthetic"),Map.entry("cut","Scalpel"),Map.entry("fix","Fix it"),Map.entry("pin","Pins"),Map.entry("splint","Splint"),Map.entry("clamp","Clamp"),Map.entry("shock","Defibrillator"));
 static final Set<String> ALL=Set.copyOf(ACTION.values());
 static final class O {
  String k="?",mod="?";boolean g,awake,coming,lab,scan,fix,fixed;int n,b=100,bleed,d,v,br,sh,h;double t=98.6,f;
 }
 static String legal(Set<String>a,String action){String name=ACTION.get(action);return a.contains(name)?name:"Check "+name;}
 static void add(Map<String,Double>s,Set<String>a,String action,double score,int i){if(a.contains(ACTION.get(action)))s.put(action,score+W[i]);}
 static String rank(O o,Set<String>a){
  String k=o.k,mod=o.mod; boolean g=o.g,awake=o.awake,coming=o.coming,lab=o.lab,scan=o.scan,fix=o.fix,fixed=o.fixed,unknown=k.equals("?");
  int n=o.n,b=o.b,bleed=o.bleed,d=o.d,v=o.v,br=o.br,sh=o.sh,h=o.h;double t=o.t,f=o.f;
  if(h>0)return legal(a,"shock");
  if(v>=5)return legal(a,"sponge");
  if(b<14)return legal(a,"blood");
  if(t>=108||(t>=105.7&&f>=.6))return legal(a,lab?"med":"lab");
  if(n>0&&awake)return legal(a,"sleep");
  Map<String,Double>s=new LinkedHashMap<>();
  if(!lab&&(f>0||t>100.4))add(s,a,"lab",2+Math.max(0,t-100)*.9+f*3,12);
  if(lab&&t>100.4)add(s,a,"med",2+Math.max(0,t-100)*1.4+f*2,2);
  if(b<85)add(s,a,"blood",2+(85-b)*.12+bleed*.55,3);
  if(bleed>0&&n==0)add(s,a,"stitch",4+bleed*1.05+(65-b)*.035,4);
  if(v>=2)add(s,a,"sponge",1+v*1.35+Math.max(0,bleed-1)*.3,5);
  if(d>0&&!(mod.equals("filthy")&&n==0))add(s,a,"clean",1+d*.65+Math.min(2,f)+(n==0&&bleed==0?.8:0),6);
  if(unknown){
   if(!scan)add(s,a,"scan",6+(g?4:0)+(bleed>0?2:0)+W[1]*(bleed>0||f>0?1:0),0);
   if(!g&&!(t>102&&f>0)){
    if(awake||coming)add(s,a,"sleep",5,7);else add(s,a,"cut",6.2,8);
   }
  }else if(FLU.contains(k)){
   if(t>100.4||f>0)add(s,a,"med",10,2);
  }else if(BONE.contains(k)||fixed){
   if(sh>0&&n>0)add(s,a,"pin",11,11);
   if(sh>0&&n==0){if(awake||coming)add(s,a,"sleep",9,7);else add(s,a,"cut",9,8);}
   if(n>0&&sh==0)add(s,a,"stitch",11,9);
   if(br>0&&sh==0)add(s,a,"splint",11,11);
   if(bleed>0&&n==0)add(s,a,"stitch",10,4);
  }else if(k.equals("nose")){
   if(n>0)add(s,a,"stitch",11,9);else if(awake)add(s,a,"sleep",10,7);else add(s,a,"cut",10,8);
  }else if(fix){
   if(sh>0&&n>0)add(s,a,"pin",11,11);
   if(sh>0&&n==0){if(awake||coming)add(s,a,"sleep",9,7);else add(s,a,"cut",9,8);}
   if(n>0&&sh==0&&(!mod.equals("tough")||n>2))add(s,a,"stitch",9,9);
   add(s,a,"fix",mod.equals("tough")||n==0?10.2:8.5,10);
  }else{
   if(sh>0&&n>0)add(s,a,"pin",9,11);
   if(!g){if(awake||coming)add(s,a,"sleep",10,7);else add(s,a,"cut",10,8);}
  }
  if(n>0&&coming&&(!g||sh>0||n>1))add(s,a,"sleep",11,7);
  if(n>0&&bleed>=3)add(s,a,"clamp",5+bleed*.65+(65-b)*.03,13);
  String best="";double value=Double.NEGATIVE_INFINITY;
  for(Map.Entry<String,Double> e:s.entrySet())if(e.getValue()>value){best=e.getKey();value=e.getValue();}
  if(best.isEmpty())return "Check objective";
  return ACTION.get(best);
 }
 static String identify(String t){
  if(t.contains("not been diagnosed")||t.contains("undiagnosed")||t.contains("diagnosis: unknown"))return "?";
  if(t.matches(".*(?:broke (?:his|her|their) arm|broken arm).*"))return "arm";
  if(t.matches(".*(?:broke (?:his|her|their) leg|broken leg).*"))return "leg";
  String[][] aliases={{"bird","bird flu"},{"turtle","turtle flu"},{"monkey","monkey flu"},{"nose","nose job","self-esteem issues"},{"lung","lung tumor","lung tumour"},{"heart","heart attack"},{"brain","brain tumor","brain tumour"},{"liver","liver infection"},{"kidney","kidney failure"},{"appendix","appendicitis","appendix"},{"worldlock","swallowed a world lock","swallowed world lock"},{"spine","damaged spine","spine is damaged"},{"truck","run over by a truck","hit by a truck","run over by truck"},{"head","serious head injury"},{"massive","massive trauma"},{"trauma","serious trauma"}};
  for(String[] x:aliases)for(int j=1;j<x.length;j++)if(t.contains(x[j]))return x[0];
  return "";
 }
 static boolean fixed(String t){return t.contains("you cauterized it")||t.contains("you cauterised it")||t.contains("you repaired the disc")||t.contains("you repaired the disk")||t.contains("you treated the source of the infection")||t.contains("you excised the tumor")||t.contains("you excised the tumour")||t.contains("problem has been fixed")||t.contains("problem has been repaired")||t.contains("successfully fixed")||t.contains("patient has been fixed")||t.contains("fixed the problem")||t.contains("problem is fixed")||t.contains("diagnosis has been fixed")||t.contains("you fixed")||t.contains("problem was fixed");}
 static int depth(String k){return switch(k){case "arm","bird","turtle","monkey"->0;case "leg","nose","lung","kidney","head"->1;case "heart","liver","worldlock","truck","trauma"->2;case "spine","appendix","massive"->3;case "brain"->5;default->99;};}
 public static String advise(String raw,boolean green){
  String t=Engine.flat(raw);Set<String>a=Engine.available(raw);
  if(t.contains("surgery failed")||t.contains("surgery successful")||t.contains("surgery complete"))return "Case ended";
  String p=Engine.pulse(t),st=Engine.status(t),ts=Engine.temp(t),is=Engine.inc(t);
  if(a.isEmpty())return "Reading tools";
  if(st.equals("heart stopped"))return legal(a,"shock");
  if(Engine.blind(t))return legal(a,"sponge");
  if(p.equals("extremely weak"))return legal(a,"blood");
  if(ts.isEmpty()||is.isEmpty()||p.isEmpty()||st.isEmpty())return "Reading stats";
  O o=new O();o.n=Engine.num(is);o.t=Double.parseDouble(ts);if(o.n>20||o.t<90||o.t>115)return "Check OCR";
  o.k=identify(t);if(o.k.isEmpty())return Engine.advise(raw,green);
  o.awake=st.equals("awake");o.coming=st.equals("coming to");
  o.b=switch(p){case "strong"->100;case "steady"->72;case "weak"->42;case "extremely weak"->12;default->72;};
  o.bleed=Engine.rapid(t)?4:t.contains("losing blood slowly")?1:t.contains("losing blood")?2:0;
  o.f=Engine.fast(t)?1.2:Engine.rising(t)?.35:0;
  o.d=t.matches(".*operation site\\s*[:;]?\\s*unsanitary.*")?3:t.matches(".*operation site\\s*[:;]?\\s*unclean.*")?2:t.contains("not sanitized")?1:0;
  o.v=Engine.blind(t)?5:t.contains("hard to see your work")?3:0;
  o.mod=t.contains("tough skin")?"tough":t.contains("absolutely filthy")?"filthy":t.contains("hyperactive")?"hyper":t.contains("hemophiliac")?"hemo":t.contains("resistant")?"resistant":"?";
  o.lab=a.contains("Antibiotics")||t.contains("performed lab work")||t.contains("already did lab work")||t.contains("already performed lab work");
  o.scan=!o.k.equals("?")&&!o.k.equals("nose")&&!FLU.contains(o.k);
  o.fix=a.contains("Fix it");o.fixed=fixed(t);
  o.br=Engine.num(Engine.get(t,"(\\d+)\\s+broken"));o.sh=Engine.num(Engine.get(t,"(\\d+)\\s+shattered"));
  int goal=depth(o.k);if(o.mod.equals("tough")&&!BONE.contains(o.k)&&!FLU.contains(o.k))goal=Math.max(goal,2);
  o.g=green||o.n>=goal;
  // Adapter guards: real OCR is imperfect; never infer a cut from an uncertain zero-depth opening.
  if(o.n>0&&o.awake)return legal(a,"sleep");
  if(o.t>=104||(Engine.fast(t)&&o.t>=102))return legal(a,o.lab?"med":"lab");
  if(o.k.equals("?")&&o.n==0&&o.g&&o.bleed<3&&o.t<100.4)return legal(a,"scan");
  if(o.k.equals("?")&&o.n==0&&o.bleed>=3&&a.contains("Stitches")&&o.b>=42)return "Stitches";
  if(o.k.equals("?")&&o.n==0&&o.t<100.4&&o.bleed==0&&a.contains("Ultrasound"))return "Ultrasound";
  if(o.g&&!o.fix&&!o.fixed&&!BONE.contains(o.k)&&!FLU.contains(o.k)&&!o.k.equals("?")&&!o.k.equals("nose")&&o.sh==0&&o.t<=100.4&&o.bleed==0)return a.contains("Ultrasound")?"Ultrasound":"Check Fix it";
  if(o.lab){a=new HashSet<>(a);a.remove("Lab Kit");}
  return rank(o,a);
 }
 public static void main(String[] args){
  // Python policy opening outputs checked using identical modeled observations.
  O o=new O();o.g=true;o.awake=true;o.bleed=1;o.d=1;check("arm modeled opening",rank(o,ALL),"Ultrasound");
  o=new O();o.awake=true;o.t=104.6;o.f=1.2;o.d=2;o.v=3;o.g=true;check("bird modeled opening",rank(o,ALL),"Lab Kit");
  o=new O();o.awake=true;o.b=42;o.bleed=4;o.d=3;o.v=3;check("head modeled opening",rank(o,ALL),"Stitches");
  o=new O();o.awake=true;check("brain modeled opening",rank(o,ALL),"Ultrasound");
  String base="\nSponge Anesthetic Stitches Scalpel Ultrasound Antiseptic Lab Kit\nTransfusion";
  String unknown="The patient has not been diagnosed.\n";
  check("green zero OCR",advise(unknown+"Pulse: Strong Status: Awake\nTemp: 98.6 Operation site: Clean\nIncisions: 0"+base,true),"Ultrasound");
  check("fever OCR",advise(unknown+"Pulse: Strong Status: Awake\nTemp: 104.6 Operation site: Unclean\nIncisions: 0\nPatient's fever is climbing rapidly!"+base,true),"Lab Kit");
  check("broken arm objective",advise("Patient broke his arm.\nPulse: Strong Status: Awake\nTemp: 98.6 Operation site: Clean\nIncisions: 0 Bones: 1 broken\nSplint Stitches Sponge Anesthetic",true),"Splint");
  check("spine progress",advise("Patient's spine is damaged.\nPulse: Strong Status: Unconscious\nTemp: 100.4 Operation site: Clean\nIncisions: 2\nScalpel Stitches Sponge Anesthetic",false),"Scalpel");
  check("brain progress",advise("Patient suffers from a brain tumor.\nPulse: Strong Status: Unconscious\nTemp: 98.6 Operation site: Clean\nIncisions: 4\nScalpel Stitches Sponge Anesthetic",false),"Scalpel");
  System.out.println("9 trained-policy and OCR adapter fixtures passed");
 }
 static void check(String name,String got,String expected){if(!expected.equals(got))throw new AssertionError(name+": expected "+expected+" got "+got);}
}
