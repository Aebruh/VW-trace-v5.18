package com.gtlive.assistant;
import android.app.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
/** Native practice and batch training: no capture/accessibility required. */
final class TrainingLab {
 final Activity activity;final PolicyBook book=new PolicyBook();final Handler ui=new Handler(Looper.getMainLooper());
 TrainingSimulator sim;boolean busy,closed,loaded;final Random seeds=new Random();LinearLayout layout,tools;TextView stats,summary;Spinner cases,modifier;EditText skill,buffs,batch;CheckBox randomize,unknown;Button step,run,train,newCase;
 TrainingLab(Activity a){activity=a;}
 TextView text(String s){TextView t=new TextView(activity);t.setText(s);t.setPadding(6,8,6,8);layout.addView(t);return t;}
 Button button(String name,Runnable action){Button b=new Button(activity);b.setText(name);layout.addView(b);b.setOnClickListener(v->action.run());return b;}
 EditText number(String label,String value){text(label);EditText t=new EditText(activity);t.setInputType(2);t.setText(value);layout.addView(t);return t;}
 Spinner spinner(List<String> entries){Spinner s=new Spinner(activity);var a=new ArrayAdapter<String>(activity,android.R.layout.simple_spinner_dropdown_item,entries);s.setAdapter(a);layout.addView(s);return s;}
 int num(EditText t,int fallback,int min,int max){try{return Math.max(min,Math.min(max,Integer.parseInt(t.getText().toString())));}catch(Exception e){return fallback;}}
 void show(){
  ScrollView scroll=new ScrollView(activity);layout=new LinearLayout(activity);layout.setOrientation(1);layout.setPadding(22,10,22,18);scroll.addView(layout);
  text("Offline training lab • independent game surrogate\nNo OCR, overlay or accessibility permission. The mechanics are not yet calibrated against real gameplay. Simulated wins do not establish live accuracy.");
  List<String> names=new ArrayList<>();names.add("Random diagnosis");for(var c:GameKnowledge.CASES)names.add(c.name());cases=spinner(names);
  skill=number("Surgeon skill (0–100)","100");buffs=number("Failure-halving buffs (0–3)","0");
  modifier=spinner(List.of("Normal","Tough skin","Hyperactive","Hemophiliac","Absolutely filthy","Antibiotic resistance","Vicious malady","Tough + hyperactive"));
  unknown=new CheckBox(activity);unknown.setText("Start undiagnosed");unknown.setChecked(true);layout.addView(unknown);
  randomize=new CheckBox(activity);randomize.setText("Randomize deterioration and event rates");randomize.setChecked(true);layout.addView(randomize);
  newCase=button("New patient",this::start);
  stats=text("Loading policy database...");
  tools=new LinearLayout(activity);tools.setOrientation(1);layout.addView(tools);
  step=button("AI: next tool",this::aiStep);run=button("AI: finish current case",this::finish);
  batch=number("Additional training cases (1–5000)","500");
  train=button("Train on randomized cases",this::train);
  summary=text("Preparing built-in policy...");
  AlertDialog d=new AlertDialog.Builder(activity).setTitle("V31 Mechanics Calibration Lab").setView(scroll).setNegativeButton("Close",null).create();d.setOnDismissListener(x->closed=true);d.show();setBusy(true);
  new Thread(()->{
   String message;
   try(InputStream in=activity.getAssets().open("survival-v31.book")){book.load(in);message="Built-in policy: "+book.states()+" visited state bins; "+book.qualified()+" qualified bins.";}
   catch(Exception e){message="Built-in policy unavailable; baseline solver remains available.";}
   File local=new File(activity.getFilesDir(),"survival-v31-local.book");
   if(local.exists())try(InputStream in=new FileInputStream(local)){book.load(in);message="Local policy: "+book.states()+" visited bins; "+book.qualified()+" qualified.";}catch(Exception ignored){}
   String finalMessage=message;ui.post(()->{if(closed)return;summary.setText(finalMessage);loaded=true;setBusy(false);start();});
  },"policy-load").start();
 }
 void setBusy(boolean value){busy=value;newCase.setEnabled(!value);step.setEnabled(!value);run.setEnabled(!value);train.setEnabled(!value);}
 void start(){
  if(busy)return;int index=cases.getSelectedItemPosition()-1;if(index<0)index=seeds.nextInt(GameKnowledge.CASES.size());
  int[] mods={0,1,2,4,8,16,32,3};var p=randomize.isChecked()?TrainingSimulator.Parameters.sample(seeds):TrainingSimulator.Parameters.standard();
  sim=new TrainingSimulator(new TrainingSimulator.Setup(GameKnowledge.CASES.get(index),num(skill,100,0,100),num(buffs,0,0,3),mods[modifier.getSelectedItemPosition()],p),seeds.nextLong(),!unknown.isChecked());render();
 }
 void render(){
  if(sim==null)return;var s=sim.state();var x=s.patient();
  String diagnosis=s.diagnosed()?sim.setup.diagnosis().name():"Undiagnosed";
  stats.setText(diagnosis+" • turn "+s.turn()+"\nBlood "+x.blood()+" / 100   Temp "+(x.heat()/10.0)+"°F\nSleep "+x.sleep()+"   Heart deadline "+x.heart()+"\nIncisions "+x.n()+"   Broken "+(s.diagnosed()?x.b():"?")+"   Shattered "+(s.diagnosed()?x.s():"?")+"\nBleeding "+x.bleed()+"   Visibility "+(2-x.sight())+"   Dirt "+x.dirty()+"\n"+s.feedback()+(sim.done()?(sim.won()?"\nSUCCESS":x.dead()?"\nFAILED":"\nMOVE LIMIT"):""));
  tools.removeAllViews();
  Set<String> legal=sim.legal();LinearLayout row=null;int i=0;
  for(var t:GameKnowledge.TOOLS){
   if(i++%3==0){row=new LinearLayout(activity);row.setOrientation(0);tools.addView(row);}
   Button b=new Button(activity);b.setText(t.name());b.setTextSize(11);row.addView(b,new LinearLayout.LayoutParams(0,-2,1));b.setEnabled(!busy&&legal.contains(t.name()));b.setOnClickListener(v->{if(!busy&&sim.legal().contains(t.name())){sim.apply(t.name());render();}});
  }
  step.setEnabled(!busy&&!sim.done());run.setEnabled(!busy&&!sim.done());
 }
 void aiStep(){
  if(busy||sim==null||sim.done())return;setBusy(true);render();
  new Thread(()->{String a=PolicyBook.choose(sim,book,seeds,false);if(!a.isEmpty())sim.apply(a);ui.post(()->{if(closed)return;setBusy(false);render();});},"policy-step").start();
 }
 void finish(){
  if(busy||sim==null||sim.done())return;setBusy(true);render();
  new Thread(()->{while(!sim.done()){String a=PolicyBook.choose(sim,book,seeds,false);if(a.isEmpty())break;sim.apply(a);}ui.post(()->{if(closed)return;setBusy(false);render();});},"policy-case").start();
 }
 void train(){
  if(busy)return;int n=num(batch,500,1,5000);setBusy(true);render();summary.setText("Training "+n+" randomized cases...");
  new Thread(()->{
   String report;
   try{var r=book.run(n,seeds.nextLong(),true);
    File temp=new File(activity.getFilesDir(),"survival-v31-local.tmp"),dest=new File(activity.getFilesDir(),"survival-v31-local.book");
    try(OutputStream out=new FileOutputStream(temp)){book.write(out);}if(!temp.renameTo(dest))throw new IOException("could not save book");
    report="Training: "+r.wins()+"/"+r.cases()+" completed, "+r.deaths()+" deaths, "+r.incomplete()+" incomplete.\n"+book.states()+" visited bins; "+book.qualified()+" qualified. Saved locally.";
   }catch(Exception e){report="Training/save error: "+e.getMessage();}
   String result=report;ui.post(()->{if(closed)return;setBusy(false);summary.setText(result);render();});
  },"policy-train").start();
 }
}