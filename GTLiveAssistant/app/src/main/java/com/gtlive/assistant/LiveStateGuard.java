package com.gtlive.assistant;
import java.util.*;
/** Observation-memory and structural safety layer. Missing OCR is never zero.
 * No action is issued here; the existing verified target gate remains in charge. */
final class LiveStateGuard {
 GameKnowledge.Case known;
 int broken=-1,shattered=-1,depthSeen=0;
 boolean tough,active;
 String why="";
 void reset(){known=null;broken=shattered=-1;depthSeen=0;tough=active=false;why="";}
 static int count(String t,String regex){String s=Engine.get(t,regex);return s.isEmpty()?-1:Integer.parseInt(s);}
 static int incision(String t){String s=Engine.inc(t);return s.isEmpty()?-1:Integer.parseInt(s);}
 static boolean fresh(String t,Set<String>a){
  return incision(t)==0&&Engine.status(t).equals("awake")&&
   (t.contains("patient is prepped for surgery")||
   (t.contains("not been diagnosed")||t.contains("undiagnosed"))&&a.contains("Ultrasound"));
 }
 static boolean terminal(String t){return t.contains("surgery failed")||t.contains("surgery successful")||t.contains("surgery complete");}
 String prepare(String raw,boolean green){
  String t=Engine.flat(FieldRepair.normalize(raw));var a=Engine.available(raw);
  if(terminal(t)){reset();return raw;}
  if(!Engine.nativeTitle(t)){return raw;}
  if(fresh(t,a))reset();
  var c=GameKnowledge.identify(t);
  if(c!=null&&known!=null&&c!=known)reset();
  if(c!=null)known=c;
  active=true;tough|=t.contains("tough skin");
  int n=incision(t);if(n>=0&&n<=12)depthSeen=Math.max(depthSeen,n);
  int b=count(t,"(\\d+)\\s+broken"),s=count(t,"(\\d+)\\s+shattered");
  // Counter omissions are common in these logs. Only explicitly observed
  // values or diagnosis profiles without a bone objective establish zero.
  int previousBroken=broken;
  // If the native panel provides the remaining shattered counter and confirms
  // the last splint, do not resurrect a completed ordinary bone objective.
  if(b<0&&previousBroken==1&&s>=0&&t.contains("splinted a broken bone")&&Engine.nativeComplete(raw))broken=0;
  // A single-bone case with a reported successful splint and omitted
  // counters is not permission to keep recommending repair. Mark the
  // objective uncertain until explicitly re-observed or the case ends.
  if(known!=null&&known.name().equals("Broken Arm")&&previousBroken==1&&b<0&&
     t.contains("splinted a broken bone"))broken=0;
  if(b>=0)broken=b;
  if(s>=0)shattered=s;
  if(known!=null&&known.name().equals("Broken Arm")&&shattered<0&&s<0)shattered=0;
  if(known!=null&&known.broken()==0&&known.shattered()==0&&broken<0&&shattered<0){broken=0;shattered=0;}
  // A fresh successful pin with corroborating changed counts may establish
  // the last shattered bone was repaired even when its counter disappears.
  // Without corroboration, retain the positive count and require a reread.
  if(s<0&&shattered==1&&previousBroken>=0&&b==previousBroken+1&&t.contains("pinned a shattered bone")&&
     a.contains("Splint")&&!a.contains("Pins")&&Engine.nativeComplete(raw))shattered=0;
  String enriched=raw;
  if(known!=null&&c==null&&!fresh(t,a)){
   enriched=enriched.replaceAll("(?i)the patient has not been diagnosed\\.?|\\bundiagnosed\\b|diagnosis\\s*:\\s*unknown"," ");
   enriched+="\nDiagnosis: "+known.name();
  }
  if(tough&&!t.contains("tough skin"))enriched+="\nTough skin";
  if(b<0&&broken>=0)enriched+="\n"+broken+" broken";
  if(s<0&&shattered>=0)enriched+="\n"+shattered+" shattered";
  return enriched;
 }
 String out(String action,String reason){why=reason;return action;}
 String pick(Set<String>a,String action,String reason){return out(a.contains(action)?action:"Find "+action,reason);}
 String guard(String raw,String proposed,boolean green){
  String t=Engine.flat(raw);var a=Engine.available(raw);
  if(terminal(t))return proposed;
  if(!Engine.nativeTitle(t))return active&&!t.contains("growpedia panel")&&!t.contains("miwamiwa")&&a.contains(proposed)?out("Reading panel title","Previously native panel; verify current title"):proposed;
  int n=incision(t);String pulse=Engine.pulse(t),status=Engine.status(t),ts=Engine.temp(t);
  double heat=ts.isEmpty()?Double.NaN:Double.parseDouble(ts);
  int gate=tough?2:1;
  boolean awake=status.equals("awake")||status.equals("coming to"),asleep=status.equals("unconscious")||status.equals("unconsious")||status.equals("near coma");
  boolean bleed=t.contains("losing blood")||t.contains("nasty scar"),rapid=Engine.rapid(t);
  if(Engine.visibilityBlocked(t,a))return pick(a,"Sponge","Visibility blocked");
  if(status.equals("heart stopped"))return pick(a,"Defibrillator","Observed cardiac emergency");
  if(pulse.equals("extremely weak")||pulse.equals("weak")&&rapid)return pick(a,"Transfusion","Observed blood emergency");
  if(n>0&&awake)return pick(a,"Anesthetic","Observed waking with open incision");
  if(heat>=104||Engine.fast(t)&&heat>=102)return pick(a,a.contains("Antibiotics")?"Antibiotics":"Lab Kit","Observed fever emergency");
  if(n<0||n>12)return out("Reading incisions","Missing or implausible incision count");
  if(proposed.equals("Stitches")&&n==0&&!bleed)return out(a.contains("Ultrasound")&&known==null?"Ultrasound":"Reading objective tools","No observed bleeding or incision to stitch");
  if(known==null&&proposed.equals("Scalpel"))return pick(a,"Ultrasound","Confirm diagnosis before cutting");
  // Do not infer that a cut is needed solely from a modifier when a
  // single ordinary bone remains. OCR tool labels do not prove activation.
  // Resolve contradictory access evidence explicitly instead of guessing.
  if(known!=null&&known.name().equals("Broken Arm")&&n==0&&shattered==0){
   if(broken==0&&(proposed.equals("Splint")||proposed.equals("Scalpel")||proposed.equals("Anesthetic"))){
    if(bleed)return pick(a,"Stitches","Reported last splint; address remaining bleeding");
    return out("Check completion","Reported last splint; verify terminal result");
   }
   if(broken==1&&(proposed.equals("Anesthetic")||proposed.equals("Scalpel")||proposed.equals("Splint"))){
    if(tough)return out("Check splint availability","Tough-skin access requires independent confirmation");
    return pick(a,"Splint","Single ordinary broken bone; no incision required");
   }
  }
  boolean boneCase=known!=null&&(known.broken()!=0||known.shattered()!=0)||shattered>0||broken>0;
  if(boneCase&&n>=0){
   if(shattered>0&&n>=gate){
    // Preserve access. A confirmed excess incision may be closed, but
    // closing the last usable incision is forbidden except a genuine emergency.
    if(proposed.equals("Stitches")&&n<=gate){
     if(rapid&&a.contains("Clamp"))return out("Clamp","Reduce bleeding without losing pin access");
     if(rapid&&(pulse.equals("weak")||pulse.equals("steady"))&&a.contains("Transfusion"))return out("Transfusion","Preserve pin access and restore reserve");
     if(asleep)return pick(a,"Pins","Outstanding shattered bone: preserve required access");
     return out("Reading status","Verify sedation before pin repair");
    }
    if(proposed.equals("Scalpel")&&known!=null&&known.name().equals("Broken Everything")&&depthSeen>=Math.max(known.depth(),gate))
     return pick(a,"Pins","Required opening already achieved");
   }
   if(shattered<0&&proposed.equals("Stitches")&&n>0&&n<=gate)return out("Reading bones","Missing shattered count is not zero");
   if(tough&&broken>0&&proposed.equals("Stitches")&&n<=2)return pick(a,"Splint","Preserve tough-skin repair access");
   if(proposed.equals("Pins")&&shattered<=0)return out("Reading bones","Positive shattered count required");
   if(proposed.equals("Splint")&&broken<0)return out("Reading bones","Positive broken count required");
   if(proposed.equals("Splint")&&broken==0&&shattered<=0)return out("Reading bones","No observed broken bone remains");
  }
  if(proposed.equals("Splint")&&broken==0&&shattered>0){
   if(n<gate)return pick(a,asleep?"Scalpel":"Anesthetic","Remaining shattered bone requires access");
   return pick(a,asleep?"Pins":"Anesthetic","Remaining shattered bone requires pins");
  }
  if(proposed.equals("Scalpel")&&(!asleep||status.isEmpty()))return out("Reading status","Never cut without observed sedation");
  return proposed;
 }
 static void checkMissing(String raw,LiveStateGuard g){
  String nativeText=Engine.nativeEvidence(raw);
  if(nativeText.contains("0 shattered")||nativeText.contains("0 broken"))throw new AssertionError("invented zero counters");
  String prepared=g.prepare(raw,false);
  if(!g.guard(prepared,"Pins",false).equals("Reading bones"))throw new AssertionError("unknown pin objective");
  if(!g.guard(prepared,"Splint",false).equals("Reading bones"))throw new AssertionError("unknown splint objective");
 }
 public static void main(String[] args){
  var g=new LiveStateGuard();String base="Surg-E\nPulse: Strong Status: Unconscious\nTemp: 98.84 Operation site: Clean\nIncisions: 1\n";
  String tools="\nStitches Scalpel Pins Splint Sponge Clamp Anesthetic Transfusion\nGive up!";
  String observed=base+"Diagnosis: Broken Everything\nBones: 1 broken, 2 shattered"+tools;
  g.prepare(observed,false);
  if(!g.guard(observed,"Stitches",false).equals("Pins"))throw new AssertionError("last incision closure");
  String missing=base+"Bones: 1 broken"+tools;
  String enriched=g.prepare(missing,false);
  if(!enriched.contains("Diagnosis: Broken Everything")||!enriched.contains("2 shattered")||!g.guard(enriched,"Stitches",false).equals("Pins"))throw new AssertionError("OCR dropout");
  String zero=base+"Diagnosis: Broken Everything\nBones: 1 broken, 0 shattered"+tools;
  g.prepare(zero,false);if(!g.guard(zero,"Stitches",false).equals("Stitches"))throw new AssertionError("legitimate closure");
  g.reset();
  String fresh="Surg-E\nThe patient has not been diagnosed.\nPulse: Strong Status: Awake\nTemp: 98.84\nIncisions: 0\nUltrasound Stitches Sponge\nGive up!";
  g.prepare(fresh,false);if(!g.guard(fresh,"Stitches",false).equals("Ultrasound"))throw new AssertionError("unnecessary zero incision stitch");
  g.prepare(observed,false);
  String heart=observed.replace("Unconscious","Heart stopped")+"\nDefibrillator";
  if(!g.guard(heart,"Stitches",false).equals("Defibrillator"))throw new AssertionError("emergency");
  g.prepare(fresh,false);if(g.known!=null||g.shattered>=0)throw new AssertionError("new patient reset");
  System.out.println("Six live observation and structural regression checks passed");
  // Reconstructed from six actual tap-request records in the V37 diagnostic
  // export. No private session ID, screenshots or arbitrary OCR text stored.
  // This is an observed-state regression, not a counterfactual game simulation.
  String[][] snapshots={
   {"267","Broken Everything","98.6","","2","",""},
   {"308","Broken Everything","98.6","","2","clean","reduced"},
   {"832","","99.5","","2","unsanitary",""},
   {"967","","98.6","1","1","clean","reduced"},
   {"1013","","98.6","","1","not sanitized",""},
   {"1062","","98.6","","1","clean",""}
  };
  String observedTools="\nAnesthetic Antibiotics Antiseptic Clamp Pins Scalpel Splint Sponge Stitches Transfusion\nGive up!";
  for(String[] row:snapshots){
   String raw="Surg-E\nPulse: Strong Status: Unconscious\nTemp: "+row[2]+"\nIncisions: 1";
   if(!row[1].isEmpty())raw+="\nDiagnosis: "+row[1];
   if(!row[3].isEmpty())raw+="\n"+row[3]+" broken";
   raw+="\n"+row[4]+" shattered";
   if(!row[5].isEmpty())raw+="\nOperation site: "+row[5];
   if(row[6].equals("reduced"))raw+="\nIt is becoming hard to see your work.";
   raw+=observedTools;
   g.reset();String prepared=g.prepare(raw,false);
   if(!g.guard(prepared,"Stitches",false).equals("Pins"))throw new AssertionError("Recorded premature closure "+row[0]);
   StableAdvice live=new StableAdvice();
   String actual=live.nextAuto(raw,false);
   if(actual.equals("Stitches"))throw new AssertionError("Full live planner premature closure "+row[0]);
  }
  // Observations 240 and 263: both counters disappeared while one incision
  // and the same diagnosis remained. Preserve the prior positive count.
  g.reset();
  String seen=base+"Diagnosis: Broken Everything\nBones: 1 broken, 2 shattered"+observedTools;
  g.prepare(seen,false);
  String dropout=base+"Diagnosis: Broken Everything\nOperation site: Not sanitized"+observedTools;
  String retained=g.prepare(dropout,false);
  if(g.shattered!=2||!g.guard(retained,"Stitches",false).equals("Pins"))throw new AssertionError("Recorded counter dropout 240-263");
  System.out.println("Seven recorded-observation regressions passed, including six full live decision checks");
  // V38 field-log snapshots: Nose Job reports 175, 188 and 15 incisions.
  for(int bad:new int[]{175,188,15,174}){
   g.reset();
   String invalid="Surg-E\nDiagnosis: Nose Job\nPulse: Strong Status: Unconscious\nTemp: 98.6\nIncisions: "+bad+observedTools;
   if(!g.guard(g.prepare(invalid,false),"Stitches",false).equals("Reading incisions"))throw new AssertionError("corrupt count "+bad);
   if(new StableAdvice().nextAuto(invalid,false).equals("Stitches"))throw new AssertionError("invalid count reached live planner "+bad);
  }
  g.reset();
  String trauma="Surg-E\nDiagnosis: Serious Trauma\nPulse: Steady Status: Unconscious\nTemp: 101.3\nIncisions: 0\n";
  g.prepare(trauma+"Bones: 1 broken, 1 shattered"+observedTools,false);
  String after=g.prepare(trauma+"Bones: 1 shattered\nYou splinted a broken bone."+observedTools,false);
  if(g.broken!=0||g.shattered!=1||!g.guard(after,"Splint",false).equals("Scalpel"))throw new AssertionError("confirmed last splint did not advance objective");
  System.out.println("Five V38 diagnostic corruption and completed-objective checks passed");
  g.reset();
  String absent=base+"Diagnosis: Broken Everything"+observedTools;
  checkMissing(absent,g);
  String boneFree=base+"Diagnosis: Brain Tumor"+observedTools;
  if(!Engine.nativeEvidence(boneFree).contains("0 shattered"))throw new AssertionError("known bone-free diagnosis");
  System.out.println("Missing-counter audit regressions passed");
 }
}
