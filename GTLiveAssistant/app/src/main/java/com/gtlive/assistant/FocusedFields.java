package com.gtlive.assistant;
import android.graphics.*;
import com.google.android.gms.tasks.*;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import java.util.concurrent.Executor;
/** Runs independent, enlarged OCR on the current status row only when needed. */
public final class FocusedFields {
 record Observation(Text positioned,String raw){}
 static Task<Observation> read(TextRecognizer recognizer,Bitmap input,Bitmap original,Executor executor,int attempt){
  return recognizer.process(InputImage.fromBitmap(input,0)).continueWithTask(executor,first->{
   if(!first.isSuccessful())return Tasks.forException(first.getException()==null?new IllegalStateException("OCR failed"):first.getException());
   Text result=first.getResult();GrowpediaPanel.Panel web=GrowpediaPanel.read(result,original);if(web!=null)return Tasks.forResult(new Observation(result,web.raw()));String raw=ReasoningSupervisor.recoverStatus(LayoutReader.read(result),"");
   String flat=Engine.flat(raw);
   // Avoid expensive secondary OCR on unrelated screens. A partial native
   // panel can still be recovered from its title or multiple patient fields.
   int anchors=(Engine.pulse(flat).isEmpty()?0:1)+(Engine.status(flat).isEmpty()?0:1)+(Engine.inc(flat).isEmpty()?0:1)+(Engine.temp(flat).isEmpty()?0:1);
   if(!Engine.nativeTitle(flat)&&!flat.contains("give up")&&anchors<2)return Tasks.forResult(new Observation(result,raw));
   boolean needStatus=Engine.status(flat).isEmpty(),needInc=!FieldRepair.validIncision(Engine.inc(flat)),needPulse=Engine.pulse(flat).isEmpty(),needTemp=Engine.temp(flat).isEmpty();
   boolean needBones=flat.contains("bones")&&(Engine.get(flat,"(\\d+)\\s+broken").isEmpty()&&Engine.get(flat,"(\\d+)\\s+shattered").isEmpty()||flat.contains("shattered")&&Engine.get(flat,"(\\d+)\\s+shattered").isEmpty());
   String fieldIssue=PatientFields.issue(raw);
   var diagnosis=GameKnowledge.identify(flat);
   boolean possibleBoneCase=diagnosis!=null&&(diagnosis.broken()!=0||diagnosis.shattered()!=0);
   if(possibleBoneCase&&!flat.contains("bones")&&!Engine.visibilityBlocked(flat,Engine.available(raw)))needBones=true;
   if(!needStatus&&!needInc&&!needBones&&!needPulse&&!needTemp&&fieldIssue.isEmpty())return Tasks.forResult(new Observation(result,raw));
   Rect anchor=null,stats=null;
   for(Text.TextBlock b:result.getTextBlocks())for(Text.Line l:b.getLines()){
    Rect r=l.getBoundingBox();String t=Engine.flat(l.getText());
    if(r!=null&&(t.contains("pulse")||t.contains("status")||t.contains("temp:")||t.contains("incisions")||t.contains("bones:"))){if(stats==null)stats=new Rect(r);else stats.union(r);}
    if(r!=null&&(t.contains("pulse")||t.contains("status")||t.contains("statu:"))){
     if(anchor==null)anchor=new Rect(r);else if(Math.abs(anchor.centerY()-r.centerY())<Math.max(anchor.height(),r.height()))anchor.union(r);
    }
   }
   if(anchor==null&&!needInc&&!needBones&&!needPulse&&!needTemp&&fieldIssue.isEmpty())return Tasks.forResult(new Observation(result,raw));
   int h=anchor==null?24:Math.max(10,anchor.height());
   boolean wide=needInc||needBones||needTemp||needPulse||anchor==null||!fieldIssue.isEmpty();
   int top,bottom;
   if(stats!=null&&stats.height()<original.getHeight()*.5){top=Math.max(0,stats.top-h*2);bottom=Math.min(original.getHeight(),stats.bottom+h*3);}
   else{top=wide?0:Math.max(0,anchor.top-h/2);bottom=wide?Math.min(original.getHeight(),(int)(original.getHeight()*.72)):Math.min(original.getHeight(),anchor.bottom+h/2);}
   if(bottom<=top)return Tasks.forResult(new Observation(result,raw));
   // Keep both independently recognized columns, without importing old state.
   Bitmap crop=Bitmap.createBitmap(original,0,top,original.getWidth(),bottom-top);
   float scale=Math.max(1f,Math.min(3f,2400f/crop.getWidth()));
   Bitmap enlarged=Bitmap.createScaledBitmap(crop,Math.round(crop.getWidth()*scale),Math.round(crop.getHeight()*scale),true);
   Bitmap focused=attempt%2==0?enlarged:CaptureService.enhance(enlarged,false);
   return recognizer.process(InputImage.fromBitmap(focused,0)).continueWith(executor,second->{
    try{
     String extra=second.isSuccessful()?LayoutReader.read(second.getResult()):"";
     String merged=PatientFields.reconcile(raw,extra);
     return new Observation(result,merged);
    }finally{if(focused!=enlarged)focused.recycle();if(enlarged!=crop)enlarged.recycle();if(crop!=original)crop.recycle();}
   });
  });
 }
}