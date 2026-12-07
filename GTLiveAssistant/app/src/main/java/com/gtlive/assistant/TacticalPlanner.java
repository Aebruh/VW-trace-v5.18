package com.gtlive.assistant;
import java.util.*;
/** Observation-based sedation interval. No diagnosis-specific strategy. */
public final class TacticalPlanner {
 static final class Sedation {
  int low=-1,high=-1;String fingerprint="",last="",status="";
  boolean hyper=false;int previousInc=-1;String previousFeedback="";
  void reset(){low=high=-1;fingerprint=last=status=previousFeedback="";previousInc=-1;hyper=false;}
  void observe(String raw){
   String t=Engine.flat(raw),st=Engine.status(t),f=AutoGate.fingerprint(raw);
   if(st.isEmpty()||f.isEmpty())return;
   if(t.contains("patient is prepped for surgery")&&previousInc>0)reset();
   hyper=t.contains("hyperactive");int cap=hyper?8:15,add=hyper?4:9;
   int n=Engine.inc(t).isEmpty()?-1:Integer.parseInt(Engine.inc(t));
   String feedback=Engine.get(t,"((?:you (?:made|mopped|stitched|splinted|scanned|sanitized|disinfected|used|fixed|pinned|gave|applied|failed|performed|end up inhaling)|the patient falls into)[^.]{0,90})");
   boolean changed=!fingerprint.isEmpty()&&ObservationEvidence.meaningfulChange(fingerprint,f);
   boolean fresh=changed&&!feedback.isEmpty()&&!feedback.equals(previousFeedback);
   boolean anesthesia=fresh&&(feedback.contains("falls into a deep sleep")||feedback.contains("gave")&&feedback.contains("anesthetic")||feedback.contains("inhaling"));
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
  // Until the turn estimator is calibrated, a low estimated counter alone
  // is not sufficient evidence to recommend another dose. Use the displayed
  // awake/waking status and keep the existing interval and receipt checks.
  boolean canRefresh(){return (status.equals("awake")||status.equals("coming to"))&&!last.equals("Anesthetic")&&high>=0&&high<=(hyper?4:6);}
  Set<String> filter(Set<String> tools){Set<String> a=new HashSet<>(tools);if(!canRefresh())a.remove("Anesthetic");return a;}
 }

}