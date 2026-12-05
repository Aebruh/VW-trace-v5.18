package com.gtlive.assistant;
import java.util.Set;
/** Stabilizes game-only recommendations across noisy OCR frames. */
public final class StableAdvice {
 private String shown="",pending="",state="";
 private int votes=0;
 private long pendingSince=0;
 public boolean needsConfirmation(){return votes>0;}
 public void reset(){shown="";pending="";state="";votes=0;pendingSince=0;}
 static String signature(String raw,boolean green){
  String t=Engine.norm(raw).replaceAll("\\s+"," ");
  String pulse=Engine.get(t,"pulse\\s*[:\\-]?\\s*(extremely weak|strong|steady|weak)");
  String status=Engine.get(t,"status\\s*[:\\-]?\\s*(heart\\s+stopped|near coma|coming to|unconscious|unconsious|awake)");
  String inc=Engine.get(t,"incisions?\\s*[:\\-]?\\s*(\\d+)");
  String site=Engine.get(t,"operation site\\s*:\\s*(not sanitized|unsanitary|unclean|clean)");
  String temp=Engine.get(t,"temp(?:erature)?\\s*[:\\-]?\\s*(\\d{2,3}(?:\\.\\d+)?)");
  if(pulse.isEmpty()||status.isEmpty()||inc.isEmpty()||temp.isEmpty())return "";
  String bones=Engine.get(t,"bones\\s*:\\s*(\\d+\\s+broken(?:\\s*,\\s*\\d+\\s+shattered)?)");
  String last=Engine.get(t,"((?:you(?:'ve| have)?\\s+(?:made|mopped|stitched|splinted|scanned|sanitized|cleaned|used|fixed|pinned|gave|applied|failed)|the patient falls into))");
  boolean ready=Engine.available(raw).contains("Fix it");
  int heat=(int)Math.floor(Double.parseDouble(temp)/2);
  return pulse+"|"+status+"|"+inc+"|"+site+"|"+bones+"|"+green+"|"+ready+"|"+heat+"|"+last;
 }
 public String next(String raw,boolean green,long now){
  String sig=signature(raw,green);
  if(sig.isEmpty()){reset();return "Reading panel";}
  Set<String>a=Engine.available(raw);
  String candidate=Engine.advise(raw,green);
  if(!a.contains(candidate)){shown="";pending="";votes=0;state=sig;return candidate;}
  String t=Engine.norm(raw).replaceAll("\\s+"," ");
  boolean urgent=(candidate.equals("Defibrillator")&&t.contains("heart stopped"))||
    (candidate.equals("Transfusion")&&t.contains("extremely weak"))||
    (candidate.equals("Sponge")&&(t.contains("can't see what you are doing")||t.contains("cannot see what you are doing")))||
    (candidate.equals("Anesthetic")&&t.matches(".*status\\s*:\\s*awake.*")&&!Engine.get(t,"incisions?\\s*:\\s*([1-9]\\d*)").isEmpty());
  if(urgent){shown=candidate;pending="";votes=0;state=sig;return shown;}
  boolean changed=!sig.equals(state);
  if(changed){shown="";state=sig;pending="";votes=0;}
  if(candidate.equals(shown)){pending="";votes=0;return shown;}
  if(!candidate.equals(pending)){pending=candidate;votes=1;pendingSince=now;}else votes++;
  if(votes>=2&&now-pendingSince>=35){shown=candidate;pending="";votes=0;return shown;}
  // Do not leave a stale recommendation on screen after a changed state.
  if(!shown.isEmpty()&&a.contains(shown))return shown;
  return "Confirming";
 }
}