package com.gtlive.assistant;
import java.util.Set;
/** Stabilizes game-only recommendations across noisy OCR frames. */
public final class StableAdvice {
 private String shown="",pending="",state="";
 private final ReasoningBrain brain=new ReasoningBrain();
 public String reason(){return brain.reason();}
 private int votes=0;
 private long pendingSince=0;
 public boolean needsConfirmation(){return votes>0;}
 public void resetDisplay(){shown="";pending="";state="";votes=0;pendingSince=0;}
 public void reset(){resetDisplay();brain.reset();}
 static String signature(String raw,boolean green){
  String t=Engine.norm(raw).replaceAll("\\s+"," ");
  String pulse=Engine.pulse(t);
  String status=Engine.status(t);
  String inc=Engine.inc(t);
  String site=Engine.get(t,"operation site\\s*:\\s*(not sanitized|unsanitary|unclean|clean)");
  String temp=Engine.temp(t);
  if(pulse.isEmpty()||status.isEmpty()||inc.isEmpty()||temp.isEmpty())return "";
  String bones=Engine.get(t,"bones\\s*:\\s*(\\d+\\s+broken(?:\\s*,\\s*\\d+\\s+shattered)?)");
  String last=Engine.get(t,"((?:you(?:'ve| have)?\\s+(?:made|mopped|stitched|splinted|scanned|sanitized|cleaned|used|fixed|pinned|gave|applied|failed)|the patient falls into))");
  boolean ready=Engine.available(raw).contains("Fix it");
  int heat=(int)Math.floor(Double.parseDouble(temp)/2);
  return pulse+"|"+status+"|"+inc+"|"+site+"|"+bones+"|"+green+"|"+ready+"|"+heat+"|"+last+"|"+Engine.rapid(t)+"|"+Engine.fast(t)+"|"+Engine.blind(t)+"|"+TrainedPolicy.identify(t);
 }
 public String next(String raw,boolean green,long now){
  String sig=signature(raw,green);
  Set<String>a=Engine.available(raw);
  String candidate=brain.next(raw,green);
  if(a.contains(candidate)&&(Engine.urgent(raw,candidate)||brain.reason().startsWith("Interrupt:")||brain.reason().equals("Confirmed flu objective")||brain.reason().equals("Rapid fever clue before other diagnostic moves"))){shown=candidate;pending="";votes=0;state=sig;return shown;}
  if(candidate.equals("Case ended")){reset();return candidate;}
  if(sig.isEmpty()){shown="";state="";pending="";votes=0;return a.contains(candidate)?"Reading stats":candidate;}
  if(!a.contains(candidate)){shown="";pending="";votes=0;state=sig;return candidate;}
  boolean changed=!sig.equals(state);
  if(changed){shown="";state=sig;pending="";votes=0;}
  if(candidate.equals(shown)){pending="";votes=0;return shown;}
  if(!candidate.equals(pending)){pending=candidate;votes=1;pendingSince=now;}else votes++;
  if(votes>=2&&now-pendingSince>=35){shown=candidate;pending="";votes=0;return shown;}
  // Do not leave a stale recommendation on screen after a changed state.
  // Never retain a conflicting action when the reasoner changes its decision.
  return "Confirming";
 }
}