package com.gtlive.assistant;
import java.util.*;
import static com.gtlive.assistant.PracticePerceptionV1.*;
public final class PracticePerceptionV1Audit {
 static int checks=0;
 static void check(boolean ok,String label){checks++;if(!ok)throw new AssertionError(label);}
 static CropRead r(long id,Field f,String v,String text){return new CropRead(id,f,v,text);}
 static Value pair(Field f,String a,String b){
  return decode(1,List.of(r(1,f,"plain",a),r(1,f,"contrast",b))).get(f);
 }
 public static void main(String[] args){
  for(var c:GameKnowledge.CASES){
   var v=pair(Field.DIAGNOSIS,c.name(),c.name().toUpperCase(Locale.ROOT));
   check(v.verified()&&v.value().equals(c.name()),c.name());
  }
  check(pair(Field.STATUS,"Unconscious","unconscious").verified(),"status case normalization");
  check(pair(Field.STATUS,"Unconscious","Awake").quality()==Quality.CONFLICT,"conflicting sedation");
  check(pair(Field.STATUS,"Near coma","Coming to").quality()==Quality.CONFLICT,"opposite sedation windows");
  check(pair(Field.PULSE,"Weak","Strong").quality()==Quality.CONFLICT,"pulse conflict");
  check(pair(Field.INCISIONS,"2","2").value().equals("2"),"valid cut count");
  for(String bad:List.of("175","188","15","2.5","I","O","2 9","2\n19","2 broken"))
   check(pair(Field.INCISIONS,bad,bad).quality()==Quality.INVALID,"bad count "+bad);
  check(pair(Field.INCISIONS,"0","").quality()==Quality.SINGLE_READ,"missing second view");
  check(pair(Field.INCISIONS,"","").quality()==Quality.MISSING,"missing not zero");
  check(pair(Field.INCISIONS,"2","3").quality()==Quality.CONFLICT,"count disagreement");
  check(pair(Field.BROKEN,"1","").quality()==Quality.SINGLE_READ,"missing bone counter");
  check(pair(Field.BROKEN,"1","0").quality()==Quality.CONFLICT,"bone disagreement");
  check(pair(Field.SHATTERED,"0","0").verified(),"explicit zero");
  check(pair(Field.TEMPERATURE,"98.60","98.6").verified(),"temperature equivalence");
  check(pair(Field.TEMPERATURE,"998.6","98.6").quality()==Quality.INVALID,"bad temperature");
  check(pair(Field.TEMPERATURE,"98.6","99.6").quality()==Quality.CONFLICT,"temperature conflict");
  check(pair(Field.MODIFIER,"tough skin","hyperactive").quality()==Quality.CONFLICT,"modifier conflict");
  check(pair(Field.DIAGNOSIS,"Brain Tumor Broken Arm","Brain Tumor").quality()==Quality.INVALID,"ambiguous diagnosis");
  check(decode(2,List.of(r(1,Field.INCISIONS,"plain","2"),r(2,Field.INCISIONS,"contrast","2"))).get(Field.INCISIONS).quality()==Quality.SINGLE_READ,"stale image rejected");
  check(decode(1,List.of(r(1,Field.INCISIONS,"plain","2"),r(1,Field.INCISIONS,"plain","2"))).get(Field.INCISIONS).quality()==Quality.SINGLE_READ,"duplicate variant is not evidence");
  check(decode(1,List.of(r(1,Field.INCISIONS,"plain","2"),r(1,Field.INCISIONS,"plain","3"))).get(Field.INCISIONS).quality()==Quality.CONFLICT,"variant disagreement");
  var sample=List.of(r(1,Field.STATUS,"plain","unconscious"),r(1,Field.STATUS,"contrast","unconscious"),
    r(1,Field.INCISIONS,"plain","2"),r(1,Field.INCISIONS,"contrast","2"),
    r(1,Field.DIAGNOSIS,"plain","Brain Tumor"),r(1,Field.DIAGNOSIS,"contrast","Brain Tumor"));
  check(decode(1,sample).unresolved(Set.of(Field.STATUS,Field.INCISIONS)).isEmpty(),"field-specific agreement");
  check(decode(1,sample).unresolved(Set.of(Field.STATUS,Field.BROKEN)).equals(Set.of(Field.BROKEN)),"unresolved field identified");
  for(int i=0;i<10000;i++)decode(1,sample);
  long start=System.nanoTime();int iterations=100000,verified=0;
  for(int i=0;i<iterations;i++)if(decode(1,sample).get(Field.STATUS).verified())verified++;
  check(verified==iterations,"benchmark correctness");
  System.out.printf(Locale.ROOT,"Perception V1: %d assertions passed; %.3f us/observation for 6 supplied crop transcriptions (decoder only, no pixel reading/OCR).%n",checks,(System.nanoTime()-start)/1000.0/iterations);
 }
}
