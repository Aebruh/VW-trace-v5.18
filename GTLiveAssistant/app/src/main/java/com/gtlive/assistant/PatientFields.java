package com.gtlive.assistant;
import java.util.*;
import java.util.regex.*;
/** Line-local, bounded patient fields. Independent reads of the same image
 * must not disagree on critical facts. This class never predicts hidden values. */
final class PatientFields {
 record Field(String name,String value,boolean invalid,boolean conflict){}
 private static final Pattern INC=Pattern.compile("(?i)\\bincisions?\\s*[:;\\-]?\\s*(\\d+)(?![\\d.,a-z])");
 private static final Pattern TEMP=Pattern.compile("(?i)\\btemp(?:erature)?\\s*[:;\\-]?\\s*(\\d+(?:[.,]\\d+)?)(?![\\d.,])");
 private static final Pattern BROKEN=Pattern.compile("(?i)(?<![a-z0-9.,])([0-9]+)\\s+broken\\b");
 private static final Pattern SHATTERED=Pattern.compile("(?i)(?<![a-z0-9.,])([0-9]+)\\s+shattered\\b");
 private static final Pattern PULSE=Pattern.compile("(?i)\\bpulse\\s*[:;\\-]?\\s*(extremely\\s+weak|strong|steady|weak)\\b");
 private static final Pattern STATUS=Pattern.compile("(?i)\\bstatus\\s*[:;\\-]?\\s*(heart\\s+stopped|near\\s+coma|coming\\s+to|unconscious|awake)\\b");
 static final String CONFLICT="observation conflict:";
 static boolean number(String s,double lo,double hi){
  if(s.length()>12)return false;
  try{double n=Double.parseDouble(s.replace(',','.'));return Double.isFinite(n)&&n>=lo&&n<=hi;}
  catch(NumberFormatException e){return false;}
 }
 static Field read(String raw,String name,Pattern p,double lo,double hi){
  Set<String> values=new LinkedHashSet<>();boolean invalid=false;
  for(String line:FieldRepair.normalize(raw).split("\\R")){
   // A value on the next visual line must be recovered by positioned OCR,
   // not by joining arbitrary neighboring lines or the stock row.
   Matcher m=p.matcher(line);
   while(m.find()){
    String v=m.group(1).toLowerCase(Locale.ROOT).replaceAll("\\s+"," ").replace(',','.');
    if(lo>=0&&!number(v,lo,hi)){invalid=true;continue;}
    if(lo>=0)v=java.math.BigDecimal.valueOf(Double.parseDouble(v)).stripTrailingZeros().toPlainString();
    values.add(v);
   }
  }
  return new Field(name,values.size()==1?values.iterator().next():"",invalid,values.size()>1);
 }
 static List<Field> inspect(String raw){return List.of(
  read(raw,"incisions",INC,0,12),read(raw,"temperature",TEMP,90,115),
  read(raw,"broken",BROKEN,0,24),read(raw,"shattered",SHATTERED,0,16),
  read(raw,"pulse",PULSE,-1,-1),read(raw,"status",STATUS,-1,-1));
 }
 static String issue(String raw){
  for(Field f:inspect(raw))if(f.conflict()||f.invalid())return f.name();
  String t=Engine.flat(raw);
  // Detect values invented by cross-row flattening, e.g. an empty incision
  // label followed by an inventory number on the next visual row.
  List<Field> fields=inspect(raw);
  if(fields.get(0).value().isEmpty()&&!Engine.inc(t).isEmpty())return "incisions";
  if(fields.get(2).value().isEmpty()&&!Engine.get(t,"(\\d+)\\s+broken").isEmpty())return "broken";
  if(fields.get(3).value().isEmpty()&&!Engine.get(t,"(\\d+)\\s+shattered").isEmpty())return "shattered";
  if(fields.get(1).value().isEmpty()&&!Engine.temp(t).isEmpty())return "temperature";
  return "";
 }
 static String reconcile(String primary,String secondary){
  List<Field>a=inspect(primary),b=inspect(secondary);
  for(int i=0;i<a.size();i++){
   Field x=a.get(i),y=b.get(i);
   if(x.conflict()||y.conflict()||x.invalid()&&(y.value().isEmpty()||!x.name().equals("incisions"))||!x.value().isEmpty()&&!y.value().isEmpty()&&!x.value().equals(y.value()))
    return primary+"\n"+CONFLICT+" "+x.name();
  }
  // Invalid primary values can be repaired only if the independent image
  // supplies a valid value. No agreement is inferred from an absent field.
  String merged=FieldRepair.mergeMissing(primary,secondary);
  String issue=issue(merged);
  return issue.isEmpty()?merged:merged+"\n"+CONFLICT+" "+issue;
 }
 static String conflict(String raw){return Engine.get(Engine.flat(raw),"observation conflict:\\s*(incisions|temperature|broken|shattered|pulse|status)");}
 static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 public static void main(String[] args){
  check(issue("Incisions: 175").equals("incisions"),"bad count");
  check(issue("Incisions:\n175\nStitches").equals("incisions"),"cross-row inventory");
  check(issue("Incisions: 0\nIncisions: 1").equals("incisions"),"conflicting primary");
  check(issue("Temp: 998.6").equals("temperature"),"bad temperature");
  check(issue("Bones: 99 shattered").equals("shattered"),"bad bone");
  check(conflict(reconcile("Incisions: 0","Incisions: 1")).equals("incisions"),"cross-pass count conflict");
  check(conflict(reconcile("Bones: 1 broken, 2 shattered","Bones: 1 broken, 1 shattered")).equals("shattered"),"cross-pass bone conflict");
  check(conflict(reconcile("Status: Unconscious","Status: Awake")).equals("status"),"cross-pass sedation conflict");
  check(conflict(reconcile("Pulse: Weak","Pulse: Strong")).equals("pulse"),"cross-pass pulse conflict");
  String fixed=reconcile("Incisions: 175\nPulse: Strong","Incisions: 0\nPulse: Strong");
  check(conflict(fixed).isEmpty()&&Engine.inc(Engine.flat(fixed)).equals("0"),"independent count repair");
  check(conflict(reconcile("Temp: 98.60","Temp: 98.6")).isEmpty(),"equivalent temperature");
  check(conflict(reconcile("Incisions: 188","Incisions: 174")).equals("incisions"),"no valid reread");
  String bones=reconcile("Incisions: 1","Incisions: 1\nBones: 2 broken, 1 shattered");
  check(conflict(bones).isEmpty()&&Engine.get(Engine.flat(bones),"(\\d+)\\s+shattered").equals("1"),"recover omitted bone row");
  var planner=new StableAdvice();
  String good="Surg-E\nDiagnosis: Broken Everything\nPulse: Strong Status: Unconscious\nTemp: 98.6\nIncisions: 1\nBones: 0 broken, 1 shattered\nPins Splint Stitches Scalpel Anesthetic Sponge\nGive up!";
  check(planner.nextAuto(good,false).equals("Pins"),"baseline remaining pin");
  String inconsistent=reconcile(good,good.replace("1 shattered","0 shattered"));
  check(planner.nextAuto(inconsistent,false).equals("Reading shattered"),"conflict rejected by live planner");
  check(planner.nextAuto(good,false).equals("Pins"),"memory preserved after disagreement");
  check(issue("Incisions: 1.5").equals("incisions"),"fractional incision");
  check(issue("Bones: 2.5 broken").equals("broken"),"fractional bone counter");
  check(issue("Incisions: 999999999999999999999").equals("incisions"),"overflow count");
  System.out.println("19 patient-field perception assertions passed");
 }
}
