package com.gtlive.assistant;
import android.app.*;
import android.graphics.*;
import android.net.Uri;
import android.os.SystemClock;
import android.widget.*;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
/** Read-only perception check using the production OCR pipeline.
 * Import a cropped surgery dialog. No gestures, capture, upload or saved pixels. */
final class ScreenshotCheck {
 static void run(Activity activity,Uri uri){
  new Thread(()->{
   Bitmap image=null;
   try{
    ImageDecoder.Source source=ImageDecoder.createSource(activity.getContentResolver(),uri);
    image=ImageDecoder.decodeBitmap(source,(decoder,info,s)->{
     decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
     int w=info.getSize().getWidth(),h=info.getSize().getHeight();
     float scale=Math.min(1f,1800f/Math.max(w,h));
     decoder.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));
    });
    Bitmap frame=image;TextRecognizer recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    long start=SystemClock.elapsedRealtime();
    FocusedFields.read(recognizer,frame,frame,Runnable::run,0).addOnCompleteListener(Runnable::run,task->{
     String summary;
     try{
      if(!task.isSuccessful())throw new IllegalStateException("OCR failed");
      var observation=task.getResult();String raw=observation.raw(),t=Engine.flat(raw);
      long ocr=SystemClock.elapsedRealtime()-start;
      boolean panel=Engine.livePanel(raw)||Engine.forcedVisibility(raw)||t.contains("growpedia panel");
      String issue=PatientFields.conflict(raw);if(issue.isEmpty())issue=PatientFields.issue(raw);
      StringBuilder out=new StringBuilder("Panel recognized: "+panel+"\nOCR and field validation: "+ocr+" ms\n");
      var diagnosis=GameKnowledge.identify(t);out.append("Diagnosis: ").append(diagnosis==null?"unknown":diagnosis.name()).append('\n');
      for(var field:PatientFields.inspect(raw))out.append(field.name()).append(": ").append(field.value().isEmpty()?"unreadable":field.value()).append(field.invalid()||field.conflict()?" [invalid/conflicting]":"").append('\n');
      out.append("Validation issue: ").append(issue.isEmpty()?"none detected":issue).append("\n\nRecognized tools and located tiles:\n");
      if(panel)for(String tool:new java.util.TreeSet<>(Engine.available(raw))){
       long begin=SystemClock.elapsedRealtime();
       boolean located=ToolTarget.locate(observation.positioned(),frame,tool)!=null;
       out.append(tool).append(": ").append(located?"located":"not located").append(" (").append(SystemClock.elapsedRealtime()-begin).append(" ms)\n");
      }
      out.append("\nCompare against the original screenshot. A recognized field is not necessarily correct. No tool was used.");
      summary=out.toString();
     }catch(Exception e){summary="Screenshot check failed: "+e.getClass().getSimpleName();}
     finally{recognizer.close();frame.recycle();}
     show(activity,summary);
    });
   }catch(Exception e){if(image!=null&&!image.isRecycled())image.recycle();show(activity,"Unable to read screenshot.");}
  },"GT screenshot audit").start();
 }
 static void show(Activity a,String text){a.runOnUiThread(()->{
  if(a.isFinishing()||a.isDestroyed())return;
  TextView report=new TextView(a);report.setPadding(24,20,24,20);report.setText(text);report.setTextIsSelectable(true);
  ScrollView scroll=new ScrollView(a);scroll.addView(report);
  new AlertDialog.Builder(a).setTitle("Read-only screenshot check").setView(scroll).setPositiveButton("Close",null).show();
 });}
}
