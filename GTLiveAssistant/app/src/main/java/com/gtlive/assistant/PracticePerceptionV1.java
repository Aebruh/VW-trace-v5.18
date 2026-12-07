package com.gtlive.assistant;
import java.util.*;
import java.util.regex.Pattern;

/** Evidence decoder for offline practice screenshots. It accepts individual
 * crop transcriptions, not flattened panel text. The image recognizer and
 * layout calibration are deliberately separate, not implemented here.
 * No capture, accessibility, gesture, server or live application integration. */
public final class PracticePerceptionV1 {
 public enum Field {
  DIAGNOSIS, STATUS, PULSE, TEMPERATURE, INCISIONS, BROKEN, SHATTERED,
  BLEEDING, SITE, VISIBILITY, MODIFIER, FEEDBACK
 }
 public enum Quality { VERIFIED, SINGLE_READ, MISSING, CONFLICT, INVALID }
 public record CropRead(long imageId,Field field,String variant,String text) {
  public CropRead { Objects.requireNonNull(field);Objects.requireNonNull(variant);Objects.requireNonNull(text); }
 }
 public record Value(Quality quality,String value) {
  public boolean verified(){return quality==Quality.VERIFIED;}
 }
 public record Observation(long imageId,Map<Field,Value> fields) {
  public Observation { fields=Map.copyOf(fields); }
  public Value get(Field field){return fields.getOrDefault(field,new Value(Quality.MISSING,""));}
  public Set<Field> unresolved(Set<Field> required){
   var missing=EnumSet.noneOf(Field.class);
   for(Field f:required)if(!get(f).verified())missing.add(f);
   return Collections.unmodifiableSet(missing);
  }
 }
 static final Pattern SPACES=Pattern.compile("\\s+");
 static final Pattern COUNT=Pattern.compile("[0-9]{1,2}");
 static final Pattern TEMP=Pattern.compile("[0-9]{2,3}(?:\\.[0-9]{1,3})?");
 static final Set<String> STATUS=Set.of("awake","coming to","unconscious","near coma","heart stopped");
 static final Set<String> PULSE=Set.of("strong","steady","weak","extremely weak");
 static final Set<String> BLEED=Set.of("none","slow","rapid","medium");
 static final Set<String> SITE=Set.of("clean","not sanitized","unsanitary","unclean");
 static final Set<String> SIGHT=Set.of("clear","reduced","blocked");
 static final Set<String> MODS=Set.of("none","tough skin","hyperactive","hemophiliac","antibiotic resistance","absolutely filthy","love struck","vicious");
 static final Map<String,String> DIAGNOSES=diagnoses();
 static Map<String,String> diagnoses(){
  Map<String,String> m=new HashMap<>();m.put("undiagnosed","undiagnosed");
  for(var c:GameKnowledge.CASES){m.put(c.name().toLowerCase(Locale.ROOT),c.name());for(String a:c.aliases())m.put(a.toLowerCase(Locale.ROOT),c.name());}
  return Map.copyOf(m);
 }
 static String normalize(String s){return SPACES.matcher(s.strip().toLowerCase(Locale.ROOT)).replaceAll(" ");}
 static String count(String s,int max){
  if(!COUNT.matcher(s).matches())return null;
  int n=Integer.parseInt(s);return n<=max?Integer.toString(n):null;
 }
 static String temperature(String s){
  if(!TEMP.matcher(s).matches())return null;
  var x=new java.math.BigDecimal(s);
  if(x.compareTo(java.math.BigDecimal.valueOf(90))<0||x.compareTo(java.math.BigDecimal.valueOf(115))>0)return null;
  return x.stripTrailingZeros().toPlainString();
 }
 static String canonical(Field field,String s){
  s=normalize(s);
  if(s.isEmpty())return "";
  return switch(field){
   case DIAGNOSIS -> DIAGNOSES.get(s);
   case STATUS -> STATUS.contains(s)?s:null;
   case PULSE -> PULSE.contains(s)?s:null;
   case TEMPERATURE -> temperature(s);
   case INCISIONS -> count(s,12);
   case BROKEN -> count(s,24);
   case SHATTERED -> count(s,16);
   case BLEEDING -> BLEED.contains(s)?s:null;
   case SITE -> SITE.contains(s)?s:null;
   case VISIBILITY -> SIGHT.contains(s)?s:null;
   case MODIFIER -> MODS.contains(s)?s:null;
   // Text is preserved as normalized evidence, not interpreted as a receipt.
   case FEEDBACK -> s.length()<=200?s:null;
  };
 }
 public static Observation decode(long imageId,List<CropRead> reads){
  var grouped=new EnumMap<Field,List<CropRead>>(Field.class);
  for(CropRead r:reads){
   if(r.imageId()!=imageId)continue;
   grouped.computeIfAbsent(r.field(),k->new ArrayList<>()).add(r);
  }
  var out=new EnumMap<Field,Value>(Field.class);
  for(Field field:Field.values()){
   var votes=new HashMap<String,String>();
   boolean invalid=false,conflict=false;
   for(CropRead read:grouped.getOrDefault(field,List.of())){
    if(read.variant().isBlank()){invalid=true;continue;}
    String val=canonical(field,read.text());
    if(val==null){invalid=true;continue;}
    if(val.isEmpty())continue;
    String existing=votes.putIfAbsent(read.variant(),val);
    if(existing!=null&&!existing.equals(val))conflict=true;
   }
   var values=new HashSet<>(votes.values());
   if(conflict||values.size()>1){out.put(field,new Value(Quality.CONFLICT,""));continue;}
   if(invalid){out.put(field,new Value(Quality.INVALID,""));continue;}
   if(values.isEmpty()){out.put(field,new Value(Quality.MISSING,""));continue;}
   // Same variant repeated cannot vote twice; two views may still share
   // recognition errors. VERIFIED here denotes agreement, not ground truth.
   out.put(field,new Value(votes.size()>=2?Quality.VERIFIED:Quality.SINGLE_READ,values.iterator().next()));
  }
  return new Observation(imageId,out);
 }
}
