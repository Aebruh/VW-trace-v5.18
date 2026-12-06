package com.gtlive.assistant;
import java.util.*;
/** Game-only action ranking. Model assumptions are deliberately not claimed
 * to be calibrated server probabilities. Each legal action gets a projected
 * success outcome, a failed-tool outcome, and a remaining-route estimate.
 */
public final class MoveEvaluator {
 public record Score(String action,double value,double success,double failure,double route,String why){}
 public record Result(String action,String explanation,List<Score> ranked){}
 private record View(String text,String pulse,String status,int n,int b,int s,double temp,boolean awake,boolean asleep,boolean tough,boolean blind,boolean poor,boolean bleed,boolean rapid,boolean fast,boolean rising,boolean dirty,boolean lab,boolean fixed,boolean opened,boolean ready,boolean nativeGame,boolean unlocked,GameKnowledge.Case c,Set<String> tools){}
 static int count(String t,String p){String a=Engine.get(t,p);return a.isEmpty()?-1:Integer.parseInt(a);}
 static View view(String raw,KnowledgePlanner.Context ctx){
  raw=Engine.nativeEvidence(FieldRepair.normalize(raw));String t=Engine.flat(raw),p=Engine.pulse(t),st=Engine.status(t),ts=Engine.temp(t);
  Set<String>a=Engine.available(raw);GameKnowledge.Case c=GameKnowledge.identify(t);
  boolean unknown=t.contains("not been diagnosed")||t.contains("undiagnosed")||t.contains("diagnosis: unknown");
  if(c==null&&!unknown)c=ctx.diagnosis();
  int n=count(t,"incisions?\\s*[:;\\-]?\\s*(\\d+)"),b=count(t,"(\\d+)\\s+broken"),s=count(t,"(\\d+)\\s+shattered");
  if(c!=null&&c.broken()==0&&c.shattered()==0&&!t.contains("bones:")&&b<0&&s<0){b=0;s=0;}
  if(s<0&&ctx.shattered()>0&&!unknown)s=ctx.shattered();
  if(b<0&&s<0&&ctx.broken()==0&&ctx.shattered()==0&&!t.contains("bones:")&&!unknown){b=0;s=0;}
  return new View(t,p,st,n,b,s,ts.isEmpty()?Double.NaN:Double.parseDouble(ts),st.equals("awake")||st.equals("coming to"),st.equals("unconscious")||st.equals("unconsious")||st.equals("near coma"),t.contains("tough skin"),Engine.visibilityBlocked(t,a),t.contains("hard to see")||t.contains("harder to see"),t.contains("losing blood"),Engine.rapid(t),Engine.fast(t),Engine.rising(t),t.matches(".*operation site\\s*[:;]?\\s*(unsanitary|unclean|not sanitized).*"),ctx.lab()||a.contains("Antibiotics")||t.contains("performed lab work"),!unknown&&(ctx.fixed()||TrainedPolicy.fixed(t)||t.contains("now close the patient up")),!unknown&&ctx.opened(),a.contains("Fix it"),Engine.nativeTitle(t),!unknown&&ctx.unlocked(),c,a);
 }
 static int depth(View v){
  if(v.c==null)return -1;
  int d=v.c.depth();
  if(v.c.flu())return 0;
  if(v.tough&&(v.c.fix()||v.c.broken()!=0||v.c.shattered()!=0||d>0))d=Math.max(2,d);
  return d;
 }
 static boolean needAccess(View v){
  int d=depth(v);
  return v.s>0&&v.n<(v.tough?2:1)||v.tough&&v.b>0&&v.n<2||
   v.c!=null&&d>v.n&&!v.fixed&&!v.ready&&!(v.nativeGame&&v.unlocked&&!v.tough)&&(v.c.fix()||!v.opened&&(v.c.name().equals("Nose Job")||v.c.name().equals("Broken Everything")));
 }
 static Map<String,Double> routes(View v){
  if(v.c==null||v.c.flu()||v.n<0||v.n>12||v.b<0||v.s<0||v.b>16||v.s>16||v.status.isEmpty())return Map.of();
  KnowledgePlanner.State start=new KnowledgePlanner.State(v.n,v.b,v.s,v.fixed,v.ready||v.unlocked,v.opened||v.nativeGame&&v.tools.contains("Pins")&&v.s>0,v.asleep);
  return KnowledgePlanner.alternatives(start,v.c,v.tough,v.tools);
 }
 static boolean permitted(View v,String a,boolean proposed){
  if(v.blind&&v.tools.contains("Sponge"))return a.equals("Sponge");
  if(v.status.equals("heart stopped"))return a.equals("Defibrillator");
  if(v.blind)return false;
  if(v.pulse.equals("extremely weak")&&v.tools.contains("Transfusion"))return a.equals("Transfusion");
  if(v.n>0&&v.awake&&v.tools.contains("Anesthetic"))return a.equals("Anesthetic");
  if(v.n==0&&v.rapid&&v.tools.contains("Stitches")&&!v.pulse.equals("weak"))return a.equals("Stitches");
  // Universal structural invariant: never close the last required pin access.
  if(a.equals("Stitches")&&v.n>0&&v.s>0&&v.n<=(v.tough?2:1))return false;
  if(v.nativeGame&&v.s>0&&v.n>=0&&(v.c==null||!v.c.fix()||v.fixed||v.ready||v.unlocked)){
   int min=v.tough?2:1;
   if(v.asleep&&v.n>=min&&v.tools.contains("Pins")&&Set.of("Scalpel","Stitches","Pins","Splint","Fix it").contains(a))return a.equals(v.n>min&&v.tools.contains("Stitches")?"Stitches":"Pins");
   if(v.asleep&&v.n<min&&v.tools.contains("Scalpel")&&Set.of("Scalpel","Stitches","Pins","Splint","Fix it").contains(a))return a.equals("Scalpel");
  }
  // Native UI: once access has been established, close excess incisions
  // before ordinary repairs. Keep enough access for pins and tough skin.
  if(v.nativeGame&&v.n>0&&v.asleep&&(v.fixed||v.ready||v.unlocked)&&v.s>=0&&v.tools.contains("Stitches")){
   int keep=v.tough?((v.s>0||v.b!=0||!v.fixed)?2:0):(v.s>0?1:0);
   if(v.n>keep&&Set.of("Scalpel","Pins","Splint","Fix it","Stitches").contains(a))return a.equals("Stitches");
  }
  if(v.nativeGame&&v.asleep&&v.s>0&&v.n>=(v.tough?2:1)&&v.tools.contains("Pins")&&(v.fixed||v.ready||v.unlocked)&&Set.of("Scalpel","Splint","Fix it","Stitches","Pins").contains(a))return a.equals("Pins");
  return switch(a){
   case "Defibrillator" -> false;
   case "Sponge" -> v.poor;
   case "Anesthetic" -> v.awake&&(v.n>0||v.n>=0&&needAccess(v)||proposed);
   case "Scalpel" -> v.asleep&&v.n>=0&&(!v.fixed&&!v.ready&&!(v.nativeGame&&v.unlocked&&!v.tough)&&(needAccess(v)||proposed&&v.c!=null&&v.n<depth(v))||v.s>0&&v.n<(v.tough?2:1)||v.tough&&v.b>0&&v.n<2);
   case "Stitches" -> v.n==0&&v.bleed||v.n>0&&v.asleep&&(v.s<=0||v.n>(v.tough?2:1))&&
      (!v.tough||v.n>2||v.b==0&&v.s==0&&(!v.ready||v.fixed))&&
      (v.fixed||v.c!=null&&!v.c.fix()||v.rapid&&v.n>1&&!v.tools.contains("Clamp"));
   case "Pins" -> v.asleep&&v.n>=(v.tough?2:1)&&(v.s>0||v.s<0&&proposed);
   case "Splint" -> (v.b>0||v.b<0&&proposed)&&(!v.tough||v.n>=2&&v.asleep)&&(!v.nativeGame||v.tough||v.n==0||!v.tools.contains("Stitches"));
   case "Fix it" -> v.ready&&!v.fixed&&(v.asleep||v.nativeGame&&!v.tough&&v.n==0&&!v.status.isEmpty())&&v.n>=0&&(!v.tough||v.n>=2);
   case "Ultrasound" -> v.c==null&&!v.fixed;
   case "Lab Kit" -> !v.lab&&(v.fast||v.rising||v.temp>100.4||v.c!=null&&v.c.flu());
   case "Antibiotics" -> v.lab&&(v.temp>100.4||v.fast&&v.temp>=100||v.c!=null&&v.c.flu()&&(v.rising||Double.isNaN(v.temp)));
   case "Transfusion" -> v.pulse.equals("weak")||v.pulse.equals("steady")&&(v.rapid||v.bleed&&v.text.contains("hemophiliac"));
   case "Clamp" -> v.n>=(v.tough?2:1)&&v.bleed&&v.asleep;
   case "Antiseptic" -> v.dirty&&v.n==0&&!v.text.contains("absolutely filthy")&&!v.text.contains("you disinfected the operating site");
   case "Love Mallet" -> v.text.contains("love struck");
   default -> false;
  };
 }
 static Score score(View v,String a,Map<String,Double> routes,double best,String proposed,String reason){
  if(!permitted(v,a,a.equals(proposed)))return new Score(a,Double.NEGATIVE_INFINITY,0,0,Double.NaN,"prerequisite unmet or no objective benefit");
  double future=routes.getOrDefault(a,Double.NaN),progress=0,risk=0,failRisk=0;String why="";
  switch(a){
   case "Defibrillator" -> {progress=250;why="restart game heart";}
   case "Sponge" -> {progress=v.blind?240:v.n>=3?8:v.n>=1?30:16;why=v.blind?"restore mandatory visibility":"optional visibility; deep incisions reduce lasting benefit";}
   case "Anesthetic" -> {progress=v.n>0?210:44;why="enable safe opening or closure";}
   case "Scalpel" -> {progress=48;risk=4+(v.rapid?20:0)+(v.text.contains("hemophiliac")?5:0);failRisk=12;why="unlock required access";}
   case "Stitches" -> {progress=v.n==0?95:v.nativeGame&&(v.fixed||v.ready||v.unlocked)?85:50;risk=v.n>0&&v.s>0&&v.n<=(v.tough?2:1)?80:0;why="reduce bleeding and close access";}
   case "Pins" -> {progress=48+(v.s>0?4:0);risk=v.rapid?9:0;failRisk=8;why="convert shattered bone";}
   case "Splint" -> {progress=45;risk=v.n>0?8:0;why="remove broken bone";}
   case "Fix it" -> {progress=66;failRisk=6;why="complete unlocked main objective";}
   case "Ultrasound" -> {progress=48;risk=v.fast&&v.temp>=100.4&&!v.lab?20:0;why="reduce diagnosis uncertainty";}
   case "Lab Kit" -> {progress=v.c!=null&&v.c.flu()?85:v.fast?77:v.temp>=104?105:v.temp>100.4&&v.rising?58:25;why="unlock infection treatment / flu diagnosis";}
   case "Antibiotics" -> {progress=v.c!=null&&v.c.flu()?95:45+Math.max(0,Double.isFinite(v.temp)?v.temp-100.4:0)*14+(v.fast?24:0);why="reduce fever and future heat risk";}
   case "Transfusion" -> {progress=v.pulse.equals("extremely weak")?230:v.pulse.equals("weak")?v.rapid?115:68:29;why="restore blood reserve";}
   case "Clamp" -> {progress=v.rapid?72:24;why="reduce bleeding while preserving access";}
   case "Antiseptic" -> {progress=13+(depth(v)>=3?8:0);why="reduce future preparation risk";}
   case "Love Mallet" -> {progress=140;why="remove seasonal complication";}
  }
  // Compare completion costs, not independent per-tool rewards. An inverse
  // structural move which adds turns to the shortest path loses its advantage.
  if(Double.isFinite(future)&&Double.isFinite(best))risk+=Math.max(0,future-best)*(v.nativeGame?28:12);
  if(a.equals("Stitches")&&v.n>0&&!v.fixed&&v.c!=null&&v.c.fix()&&!(v.nativeGame&&(v.ready||v.unlocked)&&!v.tough))risk+=35;
  if(a.equals("Sponge")&&!v.blind&&v.fixed&&v.n>0)risk+=25;
  if(v.rapid&&v.n>0&&!Set.of("Stitches","Clamp","Transfusion","Fix it").contains(a))risk+=12;
  if(v.fast&&Double.isFinite(v.temp)&&v.temp>=102&&!Set.of("Lab Kit","Antibiotics").contains(a))risk+=25;
  if(v.poor&&!a.equals("Sponge"))risk+=4;
  // Conservative sensitivity model, not observed probabilities: 2%, 8%, 20%
  // failure scenarios. A failed move costs one turn and leaves objective unresolved.
  double cost=a.equals("Fix it")?0:2;
  double success=progress-risk-cost;
  double failure=-cost-risk*.5-8-failRisk;
  double value=.25*(.98*success+.02*failure)+.5*(.92*success+.08*failure)+.25*(.8*success+.2*failure);
  // The planner contributes a small tie-break only, not a veto.
  if(a.equals(proposed))value+=v.nativeGame&&Double.isFinite(future)?1:5;
  if(a.equals("Sponge")&&!v.blind&&v.n>=3&&v.text.contains("you mopped up the operating site"))value-=10;
  return new Score(a,value,success,failure,future,why);
 }
 static Result evaluate(String raw,String proposed,String reason,KnowledgePlanner.Context ctx){
  if(proposed.equals("Case ended"))return new Result(proposed,reason,List.of());
  View v=view(raw,ctx);Map<String,Double> routes=routes(v);
  double best=routes.values().stream().mapToDouble(Double::doubleValue).min().orElse(Double.NaN);
  List<Score> ranked=new ArrayList<>();
  for(String a:new TreeSet<>(v.tools))ranked.add(score(v,a,routes,best,proposed,reason));
  ranked.sort(Comparator.comparingDouble(Score::value).reversed().thenComparing(Score::action));
  if(ranked.isEmpty()||!Double.isFinite(ranked.get(0).value))return new Result(v.tools.contains(proposed)?"Reading evidence":proposed,"No verified beneficial action; "+reason,List.copyOf(ranked));
  Score winner=ranked.get(0);
  return new Result(winner.action,String.format(Locale.ROOT,"Eval %.1f: %s; %d considered",winner.value,winner.why,ranked.size()),List.copyOf(ranked));
 }
 static final String ALL="\nSponge Anesthetic Stitches Scalpel Ultrasound Antiseptic Lab Kit Antibiotics Transfusion Splint Pins Clamp Defibrillator Fix it Love Mallet";
 static void expect(String raw,String want){
  KnowledgePlanner p=new KnowledgePlanner();String proposed=p.next(raw,false);
  ReasoningSupervisor.Decision d=ReasoningSupervisor.review(raw,proposed,p.reason());
  Result r=evaluate(raw,d.action(),d.reason(),p.context());
  if(!r.action.equals(want))throw new AssertionError("Expected "+want+" got "+r.action+" "+r.ranked);
 }
 static final class StableSequence {
  static void check(){
   KnowledgePlanner p=new KnowledgePlanner();
   String prefix="Surg-E\nPulse: Strong Status: Unconscious\nTemp: 99.56 Operation site: Unsanitary\nIncisions: ";
   String tools="\nStitches Scalpel Sponge Anesthetic\nGive up!";
   for(int i=3;i>0;i--){
    String raw=prefix+i+(i==3?"\nYou repaired the disc!":"\nYou stitched up an incision.")+tools;
    String a=p.next(raw,false);
    Result r=evaluate(raw,a,p.reason(),p.context());
    if(!r.action.equals("Stitches")||r.ranked.stream().anyMatch(x->x.action.equals("Scalpel")&&Double.isFinite(x.value)))throw new AssertionError("reopening a completed objective "+r);
   }
   String newPatient="Surg-E\nThe patient has not been diagnosed.\nPulse: Strong Status: Awake\nTemp: 98.6 Operation site: Clean\nIncisions: 0\nUltrasound Sponge Anesthetic Scalpel\nGive up!";
   String next=p.next(newPatient,false);
   if(p.context().fixed()||!next.equals("Ultrasound"))throw new AssertionError("stale completed objective on next patient "+next);
   p.reset();
   String raw="Diagnosis: Brain Tumor\nPulse: Strong Status: Unconscious\nTemp: 98.6 Operation site: Clean\nIncisions: 4"+tools;
   Result r=evaluate(raw,p.next(raw,false),p.reason(),p.context());
   if(!r.action.equals("Scalpel")||r.ranked.stream().anyMatch(x->x.action.equals("Stitches")&&Double.isFinite(x.value)))throw new AssertionError("premature closure "+r);
  }
 }
 public static void main(String[] args){
  expect("Diagnosis: Brain Tumor\nPulse: Strong Status: Coming to\nTemp: 99 Operation site: Unsanitary\nIncisions: 4\nYou fixed the brain tumor! Now close the patient up."+ALL,"Anesthetic");
  expect("Diagnosis: Nose Job\nPulse: Strong Status: Awake\nTemp: 98.6 Operation site: Not sanitized\nIncisions: 0"+ALL.replace(" Fix it",""),"Anesthetic");
  expect("Diagnosis: Serious Head Injury\nPulse: Steady Status: Awake\nTemp: 99.4 Operation site: Unsanitary\nIncisions: 0\nPatient is losing blood!"+ALL.replace(" Fix it",""),"Stitches");
  expect("The patient has not been diagnosed.\nPulse: Strong Status: Awake\nTemp: 101.6\nIncisions: 0\nPatient's fever is climbing rapidly!\nYou performed lab work on the patient."+ALL.replace(" Fix it",""),"Antibiotics");
  expect("The patient has not been diagnosed.\nPulse: Strong Status: Awake\nTemp: 98.6\nIncisions: 0"+ALL.replace(" Fix it","").replace(" Antibiotics",""),"Ultrasound");
  expect("The patient has not been diagnosed.\nPulse: Strong Status: Awake\nTemp: 101.6\nIncisions: 0\nPatient's fever is climbing rapidly!"+ALL.replace(" Fix it","").replace(" Antibiotics",""),"Lab Kit");
  expect("Diagnosis: Broken Leg\nPulse: Strong Status: Unconscious\nTemp: 98.6\nIncisions: 1\nBones: 0 broken, 1 shattered"+ALL.replace(" Fix it",""),"Pins");
  expect("Diagnosis: Brain Tumor\nPulse: Strong Status: Unconscious\nTemp: 98.6\nIncisions: 5"+ALL,"Fix it");
  expect("Diagnosis: Heart Attack\nPulse: Strong Status: Heart stopped\nTemp: 98.6\nIncisions: 2"+ALL,"Defibrillator");
  expect("Surg-E\nPatient has a brain tumor, deep inside.\nPulse: Strong Status: Unconscious\nTemp: 98.6 Operation site: Unclean\nYou can't see what you are doing!\nIncisions: 4\nYou've made a neat incision.\n156\nSponge\nGive up!","Sponge");
  expect("Surg-E\nYou excised the tumor!\nPulse: Steady Status: Unconscious\nTemp: 101.3 Operation site: Unsanitary\nYou can't see what you are doing!\nIncisions: 5\nPatient is losing blood slowly.\nYou performed lab work on the patient, and have antibiotics at the ready.\n151\nSponge\nGive up!","Sponge");
  expect("Surg-E\nYou excised the tumor!\nPulse: Steady Status: Unconscious\nTemp: 99 Operation site: Unsanitary\nIt is becoming harder to see your work.\nIncisions: 5\nPatient is losing blood slowly.\nYou mopped up the operating site.\nSponge Stitches Scalpel Anesthetic Ultrasound Clamp\nGive up!","Stitches");
  String nativeTools="\nSponge Anesthetic Stitches Scalpel Antiseptic\nAntibiotics Transfusion Splint Pins Clamp\nGive up!";
  expect("Surg-E\nThe patient has an antibiotic-resistant infection.\nYou repaired the disc!\nPulse: Strong Status: Unconscious\nTemp: 99.56 Operation site: Unsanitary\nIncisions: 3\nYou mopped up the operating site."+nativeTools,"Stitches");
  expect("Surg-E\nYou treated the source of the infection!\nPulse: Steady Status: Unconscious\nTemp: 98.6 Operation site: Unsanitary\nIt is becoming hard to see your work.\nIncisions: 2\nYou've made a neat incision."+nativeTools,"Stitches");
  String nativeBlocked="Surg-E\nYou cauterized it.\nPulse: Steady Status: ";
  expect(nativeBlocked+"Unconscious\nTemp: 98.6 Operation site: Unsanitary\nYou can't see what you are doing!\nIncisions: 3\nYou shocked the patient back to life!\n105\nSponge\nGive up!","Sponge");
  expect(nativeBlocked+"Unconscious\nTemp: 101.3 Operation site: Unsanitary\nYou can't see what you are doing!\nIncisions: 3 Bones: 1 broken, 1 shattered\nPatient is losing blood slowly.\nPatient's fever is slowly rising.\nYou pinned a shattered bone together. Don't forget to splint it!\n110\nSponge\nGive up!","Sponge");
  expect(nativeBlocked+"Heart stopped!\nTemp: 99.56 Operation site: Unsanitary\nYou can't see what you are doing!\nIncisions: 3 Bones: 4 broken\nPatient is losing blood slowly.\nThe patient's heart has stopped!\n122\nSponge\nGive up!","Sponge");
  expect(nativeBlocked+"Unconscious\nTemp: 98.6 Operation site: Unsanitary\nIncisions: 3\nYou mopped up the operating site."+nativeTools,"Stitches");
  expect(nativeBlocked+"Unconscious\nTemp: 98.6 Operation site: Unsanitary\nIncisions: 3 Bones: 4 broken"+nativeTools,"Stitches");
  expect(nativeBlocked+"Unconscious\nTemp: 98.6 Operation site: Unsanitary\nIncisions: 0 Bones: 4 broken"+nativeTools,"Splint");
  expect(nativeBlocked+"Heart stopped!\nTemp: 98.6 Operation site: Unsanitary\nIncisions: 3\nDefibrillator"+nativeTools,"Defibrillator");
  expect(nativeBlocked+"Unconscious\nTemp: 98.6 Operation site: Unsanitary\nIncisions: 1 Bones: 1 broken, 1 shattered"+nativeTools,"Pins");
  expect("Surg-E\nDiagnosis: Massive Trauma\nPulse: Strong Status: Unconscious\nTemp: 98.6 Operation site: Clean\nIncisions: 3 Bones: 3 broken, 2 shattered\nFix it"+nativeTools,"Stitches");
  expect("Surg-E\nDiagnosis: Massive Trauma\nPulse: Strong Status: Unconscious\nTemp: 98.6 Operation site: Clean\nIncisions: 1 Bones: 3 broken, 2 shattered\nFix it"+nativeTools,"Pins");
  expect("Surg-E\nDiagnosis: Massive Trauma\nPulse: Strong Status: Unconscious\nTemp: 98.6 Operation site: Clean\nIncisions: 0 Bones: 5 broken\nFix it"+nativeTools,"Fix it");
  expect("Surg-E\nDiagnosis: Massive Trauma\nThe patient exhibits very tough skin.\nPulse: Strong Status: Unconscious\nTemp: 98.6 Operation site: Clean\nIncisions: 2 Bones: 0 broken, 0 shattered\nFix it"+nativeTools,"Fix it");
  KnowledgePlanner continuity=new KnowledgePlanner();
  String mt="Surg-E\nDiagnosis: Massive Trauma\nPulse: Strong Status: Unconscious\nTemp: 98.6 Operation site: Clean\nIncisions: ";
  String[] boneStates={"3 Bones: 3 broken, 2 shattered","2 Bones: 3 broken, 2 shattered","1 Bones: 3 broken, 2 shattered","1 Bones: 4 broken, 1 shattered","1 Bones: 5 broken","0 Bones: 5 broken"};
  String[] expected={"Stitches","Stitches","Pins","Pins","Stitches","Fix it"};
  for(int i=0;i<boneStates.length;i++){
   String raw=mt+boneStates[i]+"\nFix it"+nativeTools;
   Result r=evaluate(raw,continuity.next(raw,false),continuity.reason(),continuity.context());
   if(!r.action.equals(expected[i]))throw new AssertionError("Native closure sequence "+i+" "+r);
  }
  String truckNative="Surg-E\nPatient was run over by a truck.\nPulse: Steady Status: Unconscious\nTemp: 98.66 Operation site: Unsanitary\nIncisions: ";
  String truckTools="\nSponge Anesthetic Stitches Scalpel Antiseptic\nAntibiotics Transfusion Splint\nGive up!";
  expect(truckNative+"0 Bones: 4 shattered\nYou stitched up an incision."+truckTools,"Scalpel");
  expect(truckNative+"1 Bones: 4 shattered\nIt is becoming hard to see your work.\nYou've made a neat incision."+truckTools+"\nPins Clamp","Pins");
  expect(truckNative+"1 Bones: 4 shattered\n[Skill Fail (12%)] You somehow tied yourself up in stitches."+truckTools+"\nPins Clamp","Pins");
  expect(truckNative+"1 Bones: 4 broken"+truckTools+"\nPins Clamp","Stitches");
  expect(truckNative+"0 Bones: 4 broken"+truckTools,"Splint");
  StableSequence.check();
  // General structural property, independent of diagnosis name or native wording.
  for(GameKnowledge.Case disease:GameKnowledge.CASES){
   for(int remaining=1;remaining<=4;remaining++){
    for(boolean tough:new boolean[]{false,true}){
     int access=tough?2:1;
     String raw="Surg-E\nDiagnosis: "+disease.name()+"\n"+(tough?"The patient exhibits very tough skin.\n":"")+"Pulse: Strong Status: Unconscious\nTemp: 98.6 Operation site: Clean\nIncisions: "+access+" Bones: 0 broken, "+remaining+" shattered\nPins Stitches Scalpel Sponge Anesthetic Splint\nGive up!";
     var ctx=new KnowledgePlanner.Context(disease,true,false,true,false,0,remaining);
     Result r=evaluate(raw,"Stitches","adversarial proposed action",ctx);
     if(r.ranked.stream().anyMatch(x->x.action.equals("Stitches")&&Double.isFinite(x.value)))throw new AssertionError("Lost required access: "+disease.name()+" "+r);
    }
   }
  }
  int checks=0;
  for(GameKnowledge.Case c:GameKnowledge.CASES)for(String st:new String[]{"Awake","Coming to","Unconscious","Near coma","Heart stopped","unreadable"})for(int n:new int[]{0,1,2,5})for(String pulse:new String[]{"Strong","Weak","Extremely weak"}){
   String raw="Diagnosis: "+c.name()+"\nPulse: "+pulse+" Status: "+st+"\nTemp: 99.5 Operation site: Clean\nIncisions: "+n+"\nBones: "+Math.max(0,c.broken())+" broken, "+Math.max(0,c.shattered())+" shattered"+ALL.replace(" Fix it","");
   KnowledgePlanner.Context ctx=new KnowledgePlanner.Context(c,false,false,n>0,false,-1,-1);
   Result r=evaluate(raw,"Reading evidence","test",ctx);
   if(r.action.equals("Scalpel")&&!Set.of("Unconscious","Near coma").contains(st))throw new AssertionError("unverified incision");
   if(st.equals("Heart stopped")&&!r.action.equals("Defibrillator"))throw new AssertionError("missed emergency");
   if(st.equals("Near coma")&&r.action.equals("Anesthetic"))throw new AssertionError("excess sedation");
   if(r.ranked.size()!=14)throw new AssertionError("not all visible actions considered");
   checks++;
  }
  System.out.println("31 move preference fixtures, 11 objective-sequence checks and "+checks+" cross-state action ranking invariants passed");
 }
}