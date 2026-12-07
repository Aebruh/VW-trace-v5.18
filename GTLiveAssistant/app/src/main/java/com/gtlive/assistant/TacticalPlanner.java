package com.gtlive.assistant;
import java.util.*;
/** Observation-based sedation interval. No diagnosis-specific strategy. */
public final class TacticalPlanner {
 static final class Sedation {
  int low=-1,high=-1;String fingerprint="",last="",status="";
  boolean hyper=false;int previousInc=-1;String previousFeedback="";
  // Separate safety evidence from the heuristic numerical interval.
  boolean witnessedDose=false;int cutHighWater=-1,confirmedCuts=0;
  void reset(){low=high=-1;fingerprint=last=status=previousFeedback="";previousInc=-1;hyper=false;witnessedDose=false;cutHighWater=-1;confirmedCuts=0;}
  void observe(String raw){
   String t=Engine.flat(raw),st=Engine.status(t),f=AutoGate.fingerprint(raw);
   if(st.isEmpty()||f.isEmpty()){status="";return;}
   if(t.contains("patient is prepped for surgery")&&previousInc>0)reset();
   hyper|=t.contains("hyperactive");int cap=hyper?8:15,add=hyper?4:9;
   int n=Engine.inc(t).isEmpty()?-1:Integer.parseInt(Engine.inc(t));
   String feedback=Engine.get(t,"((?:you (?:made|mopped|stitched|splinted|scanned|sanitized|disinfected|used|fixed|pinned|gave|applied|failed|performed|end up inhaling)|the patient falls into)[^.]{0,90})");
   boolean changed=!fingerprint.isEmpty()&&ObservationEvidence.meaningfulChange(fingerprint,f);
   boolean fresh=changed&&!feedback.isEmpty()&&!feedback.equals(previousFeedback);
   boolean anesthesia=fresh&&(feedback.contains("falls into a deep sleep")||feedback.contains("gave")&&feedback.contains("anesthetic")||feedback.contains("inhaling"));
   String receipt=ObservationJournal.feedbackCode(t);
   boolean sleeping=st.equals("unconscious")||st.equals("unconsious");
   // Only a witnessed awake -> asleep transition with a successful dose
   // receipt can anchor the initial nine-turn bound. Never anchor on a
   // guessed status, stale feedback, or an already-unconscious patient.
   if(status.equals("awake")&&sleeping&&receipt.equals("anesthetic_success")&&n>=0&&n==previousInc){
    witnessedDose=true;cutHighWater=n;confirmedCuts=0;
   }else if(st.equals("awake")||st.equals("near coma")||fresh&&anesthesia||hyper){
    witnessedDose=false;cutHighWater=-1;confirmedCuts=0;
   }else if(witnessedDose&&sleeping&&n==cutHighWater+1&&n==previousInc+1&&
     receipt.equals("scalpel_success")){
    // Monotonic incision advance counts at most once. A repeated frame,
    // stock dropout, oscillating count, or skipped observation earns no credit.
    confirmedCuts++;cutHighWater=n;
   }else if(witnessedDose&&n>=0&&n>cutHighWater){
    witnessedDose=false;cutHighWater=-1;confirmedCuts=0;
   }
   if(anesthesia){
    last="Anesthetic";
    if(feedback.contains("inhaling")){if(low>=0)low=Math.max(0,low-1);if(high>=0)high=Math.max(0,high-1);}
    else if(low>=0&&high>=0){low=Math.min(cap,low+add);high=Math.min(cap,high+add);}
   }else if(fresh||changed&&previousInc>=0&&n>=0&&previousInc!=n){
    last="Other";if(low>=0)low=Math.max(0,low-1);if(high>=0)high=Math.max(0,high-1);
   }
   int lo,hi;
   switch(st){
    case "awake" -> {lo=0;hi=0;}
    case "coming to" -> {lo=1;hi=hyper?1:2;}
    case "near coma" -> {lo=hyper?7:14;hi=cap;}
    case "unconscious","unconsious" -> {lo=hyper?2:3;hi=hyper?6:13;}
    default -> {lo=-1;hi=-1;}
   }
   if(lo>=0){if(low<0||high<lo||low>hi){low=lo;high=hi;}else{low=Math.max(low,lo);high=Math.min(high,hi);}}
   else low=high=-1;
   if(status.equals("awake")&&(st.equals("unconscious")||st.equals("near coma"))&&!fresh)last="Anesthetic";
   fingerprint=f;previousFeedback=feedback;previousInc=n;status=st;
  }
  // Four verified cuts after a witnessed initial dose imply at most five
  // turns remain, under the published normal nine-turn rule. Use an extra
  // turn of margin rather than trusting an inferred low counter.
  void doseDispatched(){witnessedDose=false;cutHighWater=-1;confirmedCuts=0;last="Anesthetic";}
  boolean preventiveSafe(){return !hyper&&witnessedDose&&confirmedCuts>=4&&
   (status.equals("unconscious")||status.equals("unconsious"))&&!last.equals("Anesthetic");}
  boolean canRefresh(){return preventiveSafe()||
   (status.equals("awake")||status.equals("coming to"))&&!last.equals("Anesthetic")&&high>=0&&high<=(hyper?4:6);}
  Set<String> filter(Set<String> tools){Set<String> a=new HashSet<>(tools);if(!canRefresh())a.remove("Anesthetic");return a;}
 }

}