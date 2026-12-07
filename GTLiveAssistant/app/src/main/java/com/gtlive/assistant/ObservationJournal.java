package com.gtlive.assistant;
import java.io.*;
import java.util.*;
/** Opt-in local log of native game observations, not an inferred action trace.
 * Never save pixels, player names, arbitrary OCR prose or unrelated screens.
 * Two matching observations reduce OCR noise; fast moves can be missed. */
final class ObservationJournal {
 static final String HEADER="session,observation,elapsed_ms,diagnosis,pulse,status,temp_f,incisions,broken,shattered,site,bleeding,visibility,fever_trend,modifier,tool_mask,skill_fail_pct,feedback,event";
 final File file; final long session=System.currentTimeMillis();final long start=System.nanoTime();
 String pending="",last="";int votes=0,index=0;
 ObservationJournal(File f){file=f;}
 static String observed(String raw,boolean green){
  String t=Engine.flat(FieldRepair.normalize(raw));
  if(t.contains("growpedia panel")||t.contains("miwamiwa")||!Engine.nativeTitle(t))return "";
  String event=t.contains("surgery failed")?"failed":t.contains("surgery successful")||t.contains("surgery complete")?"completed":"";
  String pulse=Engine.pulse(t),status=Engine.status(t),temp=Engine.temp(t),inc=Engine.inc(t);
  if(event.isEmpty()&&(pulse.isEmpty()||status.isEmpty()||temp.isEmpty()||inc.isEmpty()||Engine.available(raw).isEmpty()))return "";
  var c=GameKnowledge.identify(t);
  String b=Engine.get(t,"(\\d+)\\s+broken"),s=Engine.get(t,"(\\d+)\\s+shattered");
  String site=Engine.get(t,"operation site\\s*[:;]?\\s*(unsanitary|unclean|not sanitized|clean)");
  String bleed=Engine.rapid(t)?"rapid":t.contains("losing blood slowly")?"slow":t.contains("losing blood")?"medium":"not reported";
  String visibility=Engine.blind(t)?"blocked":t.contains("hard to see")||t.contains("harder to see")?"reduced":"not reported";
  String fever=Engine.fast(t)?"fast":Engine.rising(t)?"rising":"not reported";
  List<String> mods=new ArrayList<>();for(String m:List.of("tough skin","hyperactive","hemophiliac","antibiotic-resistant","absolutely filthy","vicious","love struck"))if(t.contains(m))mods.add(m);
  Set<String> tools=Engine.available(raw);List<String> labels=new ArrayList<>(tools);Collections.sort(labels);
  String fail=Engine.get(t,"skill\\s*fail\\s*\\(?\\s*(\\d+(?:\\.\\d+)?)\\s*%");
  String feedback=feedbackCode(t);
  return String.join(",",c==null?"unknown":c.name(),pulse,status,temp,inc,b,s,site,bleed,visibility,fever,String.join("|",mods),String.join("|",labels),fail,feedback,event);
 }
 static String feedbackCode(String t){
  String feedback="";
  String[][] messages={{"electrocuted yourself","defibrillator_fail"},{"eat the sponge","sponge_fail"},{"inhaling all the anesthetic","anesthetic_fail"},{"tied yourself up","stitches_fail"},{"nasty scar","scalpel_fail"},{"scanned the nurse","ultrasound_fail"},{"spilled antiseptic","antiseptic_fail"},{"screwed it up","fix_fail"},{"contaminated the sample","lab_fail"},{"wrong medication","antibiotics_fail"},{"spilled blood everywhere","transfusion_fail"},{"somehow cut the patient","splint_fail"},{"jabbed the pin","pins_fail"},{"clamp fell","clamp_fail"},{"clamped your nose","clamp_fail"},{"falls into a deep sleep","anesthetic_success"},{"clamped some blood vessels","clamp_success"},{"transfused several pints","transfusion_success"},{"used antibiotics","antibiotics_success"},{"disinfected the operating site","antiseptic_success"},{"performed lab work","lab_success"},{"stitched up","stitches_success"},{"pinned a shattered bone","pins_success"},{"splinted a broken bone","splint_success"},{"made an incision","scalpel_success"},{"stabbed the patient in a vital organ","overcut"},{"howls in their sleep","lupus_event"},{"guts burst","mold_event"},{"heart to stop","arrest_event"},{"screams and flails","awake_open"}};
  for(String[] m:messages)if(t.contains(m[0])){feedback=m[1];break;}
  return feedback;
 }
 synchronized void observe(String raw,boolean green)throws IOException{
  String row=observed(raw,green);if(row.isEmpty()){pending="";votes=0;return;}
  if(row.equals(last))return;
  if(!row.equals(pending)){pending=row;votes=1;return;}
  if(++votes<2)return;
  if(file.length()>2_000_000)return;
  try(Writer out=new BufferedWriter(new FileWriter(file,true))){
   if(file.length()==0)out.write(HEADER+"\n");
   out.write(session+","+(++index)+","+((System.nanoTime()-start)/1_000_000)+","+row+"\n");
  }last=row;pending="";votes=0;
 }
 public static void main(String[]args)throws Exception{
  File f=File.createTempFile("gt-observation",".csv");try{
   var j=new ObservationJournal(f);
   String raw="Surg-E\nDiagnosis: Brain Tumor\nPulse: Strong Status: Unconscious\nTemp: 98.84 Operation site: Clean\nIncisions: 4\nIt is becoming hard to see your work.\nAnesthetic Scalpel Stitches Sponge\nGive up!";
   j.observe(raw,false);if(f.length()!=0)throw new AssertionError("unconfirmed");
   j.observe(raw,false);j.observe(raw,false);
   String saved=new String(java.nio.file.Files.readAllBytes(f.toPath()));
   if(saved.split("\n").length!=2||!saved.contains("Brain Tumor,strong,unconscious,98.84,4")||saved.contains("Give up"))throw new AssertionError(saved);
   if(!observed("Unrelated browser text",false).isEmpty()||!observed("Growpedia panel\n"+raw,false).isEmpty())throw new AssertionError("source filter");
   System.out.println("Observation journal privacy, stable-frame and dedup checks passed");
  }finally{f.delete();}
 }
}