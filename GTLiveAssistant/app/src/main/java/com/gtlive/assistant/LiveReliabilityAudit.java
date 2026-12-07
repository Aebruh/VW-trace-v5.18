package com.gtlive.assistant;
/** Offline-only audit of reconstructed diagnostic frames and planner latency.
 * Does not simulate server outcomes or measure OCR/gesture latency. */
final class LiveReliabilityAudit {
 static String frame(String diagnosis,String pulse,String status,String temp,String inc,String bones,String feedback,String tools){
  return "Surg-E\nDiagnosis: "+diagnosis+"\nPulse: "+pulse+" Status: "+status+"\nTemp: "+temp+"\nIncisions: "+inc+"\n"+bones+"\n"+feedback+"\n"+tools+"\nGive up!";
 }
 static void require(boolean yes,String label){if(!yes)throw new AssertionError(label);}
 public static void main(String[]args){
  String noseTools="Anesthetic Antiseptic Lab Kit Scalpel Sponge Stitches Ultrasound";
  String nose=frame("Nose Job","Strong","Unconscious","98.6","0","","The patient falls into a deep sleep.",noseTools);
  var live=new StableAdvice();
  String normal=live.nextAuto(nose,false);require(!normal.equals("Stitches"),"V38 tap 543: no incision or bleeding");
  for(String bad:new String[]{"175","188","15","174"}){
   String corrupt=nose.replace("Incisions: 0","Incisions: "+bad);
   require(live.nextAuto(corrupt,false).equals("Reading incisions"),"Corrupt count "+bad);
  }
  String noseNoFeedback=frame("Nose Job","Strong","Unconscious","98.6","0","","",noseTools);
  require(!live.nextAuto(noseNoFeedback,false).equals("Stitches"),"V38 taps 558 and 597");
  String traumaTools="Anesthetic Antiseptic Lab Kit Scalpel Splint Sponge Stitches Transfusion";
  String t1=frame("Serious Trauma","Steady","Unconscious","100.76","0","Bones: 2 broken, 1 shattered","",traumaTools);
  String t2=frame("Serious Trauma","Steady","Unconscious","101.3","0","Bones: 1 broken, 1 shattered","You splinted a broken bone.",traumaTools);
  String t3=frame("Serious Trauma","Steady","Unconscious","101.3","0","Bones: 1 shattered","You splinted a broken bone.",traumaTools);
  live.reset();live.nextAuto(t1,false);live.nextAuto(t2,false);
  require(!live.nextAuto(t3,false).equals("Splint"),"Completed broken-bone objective");
  // Compare repeated identical evidence with cache disabled by resetting display.
  // Both loops use the same planner, not a comparison of real surgery speed.
  String pins=frame("Broken Everything","Strong","Unconscious","98.6","1","Bones: 0 broken, 1 shattered","","Pins Stitches Scalpel Splint Sponge Anesthetic Transfusion");
  live.reset();String expected=live.nextAuto(pins,false);require(expected.equals("Pins"),"Preserve last access");
  final int n=250;
  long start=System.nanoTime();
  for(int i=0;i<n;i++){live.resetDisplay();require(live.nextAuto(pins,false).equals(expected),"Cold decision mismatch");}
  long uncached=System.nanoTime()-start;
  live.reset();live.nextAuto(pins,false);long hits=live.memoHits;start=System.nanoTime();
  for(int i=0;i<n;i++)require(live.nextAuto(pins,false).equals(expected),"Memo decision mismatch");
  long cached=System.nanoTime()-start;
  require(live.memoHits-hits>=n-2,"Memo did not reuse identical observations");
  String changed=pins.replace("1 shattered","0 shattered");
  require(!live.nextAuto(changed,false).equals("Pins"),"Changed count invalidates cached pin");
  require(live.nextAuto("Surg-E\nSurgery successful",false).equals("Case ended"),"Terminal invalidates cache");
  System.out.printf(java.util.Locale.ROOT,"Offline reliability audit passed; %d identical-frame decisions: uncached %.3f ms, cached %.3f ms, %.2fx CPU-only speed ratio%n",n,uncached/1e6/n,cached/1e6/n,(double)uncached/Math.max(1,cached));
 }
}
