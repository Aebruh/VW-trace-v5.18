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
   Text result=first.getResult();String raw=ReasoningSupervisor.recoverStatus(LayoutReader.read(result),"");
   if(!Engine.status(Engine.flat(raw)).isEmpty())return Tasks.forResult(new Observation(result,raw));
   Rect anchor=null;
   for(Text.TextBlock b:result.getTextBlocks())for(Text.Line l:b.getLines()){
    Rect r=l.getBoundingBox();String t=Engine.flat(l.getText());
    if(r!=null&&(t.contains("pulse")||t.contains("status")||t.contains("statu:"))){
     if(anchor==null)anchor=new Rect(r);else if(Math.abs(anchor.centerY()-r.centerY())<Math.max(anchor.height(),r.height()))anchor.union(r);
    }
   }
   if(anchor==null)return Tasks.forResult(new Observation(result,raw));
   int h=Math.max(10,anchor.height()),top=Math.max(0,anchor.top-h/2),bottom=Math.min(original.getHeight(),anchor.bottom+h/2);
   if(bottom<=top)return Tasks.forResult(new Observation(result,raw));
   // Keep both independently recognized columns, without importing old state.
   Bitmap crop=Bitmap.createBitmap(original,0,top,original.getWidth(),bottom-top);
   float scale=Math.max(1f,Math.min(3f,2000f/crop.getWidth()));
   Bitmap enlarged=Bitmap.createScaledBitmap(crop,Math.round(crop.getWidth()*scale),Math.round(crop.getHeight()*scale),true);
   Bitmap focused=attempt%2==0?enlarged:CaptureService.enhance(enlarged,false);
   return recognizer.process(InputImage.fromBitmap(focused,0)).continueWith(executor,second->{
    try{
     String extra=second.isSuccessful()?second.getResult().getText():"";
     return new Observation(result,ReasoningSupervisor.recoverStatus(raw,extra));
    }finally{if(focused!=enlarged)focused.recycle();if(enlarged!=crop)enlarged.recycle();if(crop!=original)crop.recycle();}
   });
  });
 }
}