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
   boolean needStatus=Engine.status(flat).isEmpty(),needInc=Engine.inc(flat).isEmpty();
   boolean needBones=flat.contains("bones")&&(Engine.get(flat,"(\\d+)\\s+broken").isEmpty()&&Engine.get(flat,"(\\d+)\\s+shattered").isEmpty()||flat.contains("shattered")&&Engine.get(flat,"(\\d+)\\s+shattered").isEmpty());
   if(!needStatus&&!needInc&&!needBones)return Tasks.forResult(new Observation(result,raw));
   Rect anchor=null;
   for(Text.TextBlock b:result.getTextBlocks())for(Text.Line l:b.getLines()){
    Rect r=l.getBoundingBox();String t=Engine.flat(l.getText());
    if(r!=null&&(t.contains("pulse")||t.contains("status")||t.contains("statu:"))){
     if(anchor==null)anchor=new Rect(r);else if(Math.abs(anchor.centerY()-r.centerY())<Math.max(anchor.height(),r.height()))anchor.union(r);
    }
   }
   if(anchor==null&&!needInc&&!needBones)return Tasks.forResult(new Observation(result,raw));
   int h=anchor==null?24:Math.max(10,anchor.height());
   int top=needInc||needBones?0:Math.max(0,anchor.top-h/2),bottom=needInc||needBones?Math.min(original.getHeight(),(int)(original.getHeight()*.61)):Math.min(original.getHeight(),anchor.bottom+h/2);
   if(bottom<=top)return Tasks.forResult(new Observation(result,raw));
   // Keep both independently recognized columns, without importing old state.
   Bitmap crop=Bitmap.createBitmap(original,0,top,original.getWidth(),bottom-top);
   float scale=Math.max(1f,Math.min(3f,2400f/crop.getWidth()));
   Bitmap enlarged=Bitmap.createScaledBitmap(crop,Math.round(crop.getWidth()*scale),Math.round(crop.getHeight()*scale),true);
   Bitmap focused=attempt%2==0?enlarged:CaptureService.enhance(enlarged,false);
   return recognizer.process(InputImage.fromBitmap(focused,0)).continueWith(executor,second->{
    try{
     String extra=second.isSuccessful()?second.getResult().getText():"";
     String merged=ReasoningSupervisor.recoverStatus(raw,needStatus?extra:"");
     String t=Engine.flat(FieldRepair.normalize(extra));
     if(needInc&&!Engine.inc(t).isEmpty())merged+="\nIncisions: "+Engine.inc(t);
     if(needBones&&t.contains("bones")){
      String b=Engine.get(t,"(\\d+)\\s+broken"),sh=Engine.get(t,"(\\d+)\\s+shattered");
      if(!b.isEmpty()&&Engine.get(Engine.flat(merged),"(\\d+)\\s+broken").isEmpty())merged+="\n"+b+" broken";
      if(!sh.isEmpty()&&Engine.get(Engine.flat(merged),"(\\d+)\\s+shattered").isEmpty())merged+="\n"+sh+" shattered";
     }
     return new Observation(result,merged);
    }finally{if(focused!=enlarged)focused.recycle();if(enlarged!=crop)enlarged.recycle();if(crop!=original)crop.recycle();}
   });
  });
 }
}