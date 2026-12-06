package com.gtlive.assistant;
import android.content.Context;
import android.os.SystemClock;
import com.google.mediapipe.tasks.genai.llminference.LlmInference;
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession;
import java.io.File;
import java.util.List;
import java.util.concurrent.*;
/** Optional local model. Inference runs on a separate worker; stale decisions
 * are discarded. Game capture and the deterministic planner do not wait. */
final class LocalReasoner {
 final Context app;
 final ExecutorService worker=Executors.newSingleThreadExecutor();
 volatile boolean busy=false,closed=false,failed=false;
 volatile String completedKey="",completedAction="",requested="";
 volatile long completedAt=0,lastRequest=0;
 LlmInference engine;
 LocalReasoner(Context c){app=c.getApplicationContext();}
 static File model(Context c){return new File(c.getFilesDir(),"surgery-reasoner.task");}
 String choose(String raw,MoveEvaluator.Result evaluation,String fallback,int session){
  if(closed||failed||!model(app).isFile()||evaluation==null)return fallback;
  List<MoveEvaluator.Score> options=LanguageReview.candidates(evaluation,raw);
  if(options.size()<2)return fallback;
  String sig=AutoGate.fingerprint(raw);
  if(sig.isEmpty())return fallback;
  String key=session+"|"+sig+"|"+options.stream().map(MoveEvaluator.Score::action).toList();
  long now=SystemClock.elapsedRealtime();
  if(key.equals(completedKey)&&now-completedAt<=5000&&options.stream().anyMatch(s->s.action().equals(completedAction)))return completedAction;
  if(busy||key.equals(requested)||now-lastRequest<1500)return fallback;
  requested=key;lastRequest=now;busy=true;
  String prompt=LanguageReview.prompt(raw,evaluation,options);
  worker.execute(()->{
   try{
    if(closed)return;
    if(engine==null)engine=LlmInference.createFromOptions(app,LlmInference.LlmInferenceOptions.builder().setModelPath(model(app).getAbsolutePath()).setMaxTokens(2048).build());
    try(LlmInferenceSession s=LlmInferenceSession.createFromOptions(engine,LlmInferenceSession.LlmInferenceSessionOptions.builder().setTopK(1).setTemperature(0.0f).build())){
     s.addQueryChunk(prompt);
     String result=LanguageReview.choose(s.generateResponse(),options);
     if(!closed){completedAction=result;completedAt=SystemClock.elapsedRealtime();completedKey=key;}
    }
   }catch(Exception|LinkageError e){failed=true;}
   finally{busy=false;}
  });
  return fallback;
 }
 void close(){closed=true;worker.execute(()->{if(engine!=null){try{engine.close();}catch(Exception ignored){}engine=null;}});worker.shutdown();}
}