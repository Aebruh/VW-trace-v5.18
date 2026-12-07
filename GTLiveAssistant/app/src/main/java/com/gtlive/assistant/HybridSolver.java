package com.gtlive.assistant;
import java.util.*;
/** Hybrid tablebase + finite-horizon stochastic search for the Growtopia game.
 * Transition magnitudes below are explicit surrogate assumptions, not reverse
 * engineered server values. The tablebase handles structural costs exactly;
 * current observations always replace projections after an action. */
public final class HybridSolver {
 public static final ReachableTablebase TABLE=new ReachableTablebase();
 static final Set<String> STRUCT=Set.of("Scalpel","Stitches","Pins","Splint","Fix it","Anesthetic");
 public record Patient(int n,int b,int s,int phase,int sleep,int heat,int blood,int bleed,int sight,int dirty,boolean lab,int heart,boolean dead){
  SurgeryTablebase.State structural(){return new SurgeryTablebase.State(n,b,s,phase,sleep>2);}
  boolean won(){return !dead&&heart==0&&n==0&&b==0&&s==0&&phase==2&&bleed==0&&heat<=1004;}
 }
 public record Rules(SurgeryTablebase.Profile profile,boolean hyper,boolean fast,boolean resistant,double fail,GameKnowledge.Case diagnosis,boolean hemophiliac,boolean filthy,boolean vicious){
  public Rules(SurgeryTablebase.Profile p,boolean h,boolean f,boolean r,double fail){this(p,h,f,r,fail,null,false,false,false);}
 }
 record Option(String name,double value){}
 public record Choice(String action,double cost,String explanation){}
 static int clamp(int v,int lo,int hi){return Math.max(lo,Math.min(hi,v));}
 static Set<String> options(Patient x,Rules r){
  Set<String>a=new LinkedHashSet<>();
  if(x.dead||x.won())return a;
  if(x.sight==2){a.add("Sponge");return a;}
  if(x.heart>0){a.add("Defibrillator");if(x.sight==1&&x.heart>=2)a.add("Sponge");return a;}
  if(x.n>0&&x.sleep<=2){a.add("Anesthetic");return a;}
  if(x.blood<=18){a.add("Transfusion");return a;}
  if(x.bleed>=2&&x.n>=r.profile.gate()&&x.sleep>2&&x.blood<80){a.add("Clamp");if(x.sight>0)a.add("Sponge");if(x.blood<60)a.add("Transfusion");for(var e:SurgeryTablebase.edges(r.profile,x.structural()))if(e.action().equals("Stitches"))a.add("Stitches");return a;}
  if(x.heat>=1050){a.add(x.lab?"Antibiotics":"Lab Kit");return a;}
  for(var e:SurgeryTablebase.edges(r.profile,x.structural()))if(TABLE.value(r.diagnosis,r.profile,e.next())<SurgeryTablebase.INF)a.add(e.action());
  if(x.n>0&&x.sleep>2&&x.sleep<=(r.hyper?4:6)&&x.blood>40&&x.heat<1040&&TABLE.value(r.diagnosis,r.profile,x.structural())>x.sleep*100)a.add("Anesthetic");
  if(x.bleed>0&&x.n==0)a.add("Stitches");
  // The game permits a single incision and closure to eliminate existing
  // blood loss; consider this bridge in the risk model when appropriate.
  if(x.bleed>=2&&x.n==0&&x.phase==0&&x.sleep>2&&r.profile.required()>0)a.add("Scalpel");
  if(x.bleed>0&&x.n>=r.profile.gate())a.add("Clamp");
  if(x.sight>0)a.add("Sponge");
  if(x.blood<90)a.add("Transfusion");
  if(x.dirty>0&&x.n==0)a.add("Antiseptic");
  if(x.heat>1004||r.fast&&x.heat>990||x.heat>986&&x.n>0){
   a.add(x.lab?"Antibiotics":"Lab Kit");
  }
  return a;
 }
 // A failed scalpel can still cut; other failures can waste the move or
 // worsen the state. Outcome 0=success, 1=ordinary failure, 2=complication.
 static Patient step(Patient x,Rules r,String a,int outcome){return step(x,r,a,outcome,outcome==2);}
 static Patient step(Patient x,Rules r,String a,int outcome,boolean maladyEvent){
  int n=x.n,b=x.b,s=x.s,p=x.phase,sleep=x.sleep,heat=x.heat,blood=x.blood,bleed=x.bleed,sight=x.sight,dirty=x.dirty,heart=x.heart;
  boolean lab=x.lab,dead=x.dead;
  if(dead||x.won())return x;
  boolean success=outcome==0;
  if(success||a.equals("Scalpel")&&outcome!=0){
   switch(a){
    case "Scalpel" -> {if(sleep<=0)dead=true;else{n++;bleed=Math.min(3,bleed+1);if(p==0&&n>=r.profile.required())p=r.profile.button()?1:2;}}
    case "Stitches" -> {int before=n;if(n>0)n--;bleed=before==1?0:Math.max(0,bleed-2);}
    case "Pins" -> {if(s>0&&n>=1){s--;b++;}}
    case "Splint" -> {if(b>0)b--;}
    case "Fix it" -> {p=2;}
    case "Anesthetic" -> {sleep+=r.hyper?4:9;if(sleep>(r.hyper?8:15))dead=true;}
    case "Sponge" -> {sight=Math.max(0,sight-1);}
    case "Clamp" -> {bleed=Math.max(0,bleed-1);}
    case "Transfusion" -> {blood=Math.min(100,blood+55);}
    case "Antiseptic" -> {dirty=Math.max(0,dirty-1);}
    case "Lab Kit" -> {lab=true;}
    case "Antibiotics" -> {heat=Math.max(986,heat-(r.resistant?9:20));}
    case "Defibrillator" -> {heart=0;}
   }
  }
  if(outcome!=0){
   switch(a){
    case "Scalpel" -> bleed=Math.min(3,bleed+1);
    case "Pins" -> {bleed=Math.min(3,bleed+1);sight=Math.min(2,sight+1);if(r.diagnosis!=null&&r.diagnosis.name().equals("Ecto-Bones")&&(r.vicious||outcome==2))s++;}
    case "Splint" -> bleed=Math.min(3,bleed+1);
    case "Antibiotics" -> heat+=8;
    case "Anesthetic" -> sight=Math.min(2,sight+1);
    case "Transfusion" -> {sight=Math.min(2,sight+1);dirty=Math.min(3,dirty+1);}
   }
  }
  // Surrogate per-turn deterioration; no measured server probabilities.
  if(!a.equals("Anesthetic")||!success)sleep=Math.max(0,sleep-1);
  if(n>0&&sleep==0){bleed=3;sight=2;}
  blood-=bleed*(n>0?4:2)*(r.hemophiliac?2:1);
  if(r.filthy&&bleed>0)dirty=Math.min(3,dirty+1);
  if((n>0||bleed>0)&&dirty>=2)heat+=r.fast?7:3;
  if(r.fast&&heat>986)heat+=3;
  if(n>=3&&!a.equals("Sponge")&&(outcome==2||bleed>=2&&outcome==1))sight=Math.min(2,sight+1);
  if(heart>0)heart--;
  if(x.heart>0&&heart==0&&!(a.equals("Defibrillator")&&success))dead=true;
  // Qualitative special events from the community guide. Their frequency
  // is unknown; outcome 2 is an explicit stress scenario, not a calibrated rate.
  if(maladyEvent&&r.diagnosis!=null){switch(r.diagnosis.name()){
   case "Broken Heart" -> {if(heart==0&&!a.equals("Defibrillator"))heart=2;}
   case "Fatty-Liver" -> {if(sleep>0&&heart==0&&!a.equals("Defibrillator"))heart=2;}
   case "Brainworms" -> {if(p==2&&n>0)p=1;}
   case "Moldy Guts" -> sight=2;
   case "Lupus" -> {n++;bleed=Math.min(3,bleed+1);}
   case "Chaos Infection" -> {heat+=10;sleep=0;}
  }}
  if(blood<=0||heat>1100||n>12||b>24||s>16)dead=true;
  return new Patient(n,b,s,p,sleep,heat,clamp(blood,0,100),bleed,sight,dirty,lab,heart,dead);
 }
 static double terminal(Patient x,Rules r){
  if(x.dead)return 100000;
  if(x.won())return 0;
  int value=TABLE.value(r.diagnosis,r.profile,x.structural());
  if(value>=SurgeryTablebase.INF)return 25000;
  double heat=Math.max(0,x.heat-1004)/10.0;
  return value+ 1.6*Math.max(0,80-x.blood)+.18*Math.pow(Math.max(0,45-x.blood),2)
   +60*x.bleed+85*x.sight+4*x.dirty+20*heat+8*heat*heat
   +(x.heart>0?1000:0)+(x.n>0&&x.sleep<=2?90:0);
 }
 static double cost(Patient x,Rules r,String a,int depth,Map<Memo,Double> memo){
  double f=r.fail; // sensitivity increases under poor visibility, not exact game rate
  if(x.sight==1)f=Math.min(.95,f*5.0); // conservative documented upper bound
  // No tool-specific lower failure rate for Fix it is documented.
  double score=100+8*x.n+15*x.bleed;
  // Failure effects are tool-specific; complication split is a sensitivity assumption.
  double[] prob={1-f,f*.8,f*.2};
  for(int i=0;i<3;i++)if(prob[i]>0){
   Patient z=step(x,r,a,i);
   score+=prob[i]*value(z,r,depth-1,memo);
  }
  return score;
 }
 record Memo(Patient x,int depth){}
 static double value(Patient x,Rules r,int depth,Map<Memo,Double> memo){
  if(depth<=0||x.dead||x.won())return terminal(x,r);
  Memo key=new Memo(x,depth);Double old=memo.get(key);if(old!=null)return old;
  double best=Double.POSITIVE_INFINITY;
  for(String a:options(x,r))best=Math.min(best,cost(x,r,a,depth,memo));
  if(!Double.isFinite(best))best=terminal(x,r)+500;
  memo.put(key,best);return best;
 }
 record CacheKey(Patient patient,Rules rules,Set<String> visible,boolean unrestricted){}
 static final Map<CacheKey,Choice> CACHE=Collections.synchronizedMap(new LinkedHashMap<CacheKey,Choice>(2048,.75f,true){protected boolean removeEldestEntry(Map.Entry<CacheKey,Choice> e){return size()>8192;}});
 public static Choice solve(Patient x,Rules r,Set<String> visible){
  CacheKey key=new CacheKey(x,r,visible==null?Set.of():Set.copyOf(visible),visible==null);
  Choice cached=CACHE.get(key);if(cached!=null)return new Choice(cached.action,cached.cost,"Cached stochastic evaluation");
  Set<String> possible=options(x,r);if(visible!=null)possible.retainAll(visible);
  if(possible.isEmpty())return null;
  Map<Memo,Double> memo=new HashMap<>();
  String best="";double bestValue=Double.POSITIVE_INFINITY;
  for(String a:possible){double v=cost(x,r,a,2,memo);if(v<bestValue-1e-8||Math.abs(v-bestValue)<1e-8&&a.compareTo(best)<0){best=a;bestValue=v;}}
  Choice result=new Choice(best,bestValue,"Tablebase + 2-ply stochastic search; "+possible.size()+" legal moves");CACHE.put(key,result);return result;
 }
 static int number(String t,String regex){String a=Engine.get(t,regex);return a.isEmpty()?-1:Integer.parseInt(a);}
 /** Adapter only: uncertain observations never become a confident new state. */
 static Choice recommend(String raw,KnowledgePlanner.Context prior,KnowledgePlanner.Context ctx,boolean green){return recommend(raw,prior,ctx,green,null);}
 static Choice recommend(String raw,KnowledgePlanner.Context prior,KnowledgePlanner.Context ctx,boolean green,TacticalPlanner.Sedation sedation){
  raw=FieldRepair.normalize(raw);String t=Engine.flat(raw);Set<String>a=Engine.available(raw);
  if(Engine.visibilityBlocked(t,a)&&a.contains("Sponge"))return new Choice("Sponge",0,"Only visible access");
  String status=Engine.status(t),pulse=Engine.pulse(t),temp=Engine.temp(t),inc=Engine.inc(t);
  if(status.equals("heart stopped")&&a.contains("Defibrillator"))return new Choice("Defibrillator",0,t.contains("electrocuted yourself")?"Failed shock: heart still stopped; repeat verified emergency action":"Observed heart stop");
  if(pulse.equals("extremely weak")&&a.contains("Transfusion"))return new Choice("Transfusion",0,"Observed critical blood reserve");
  if(status.isEmpty()||pulse.isEmpty()||temp.isEmpty()||inc.isEmpty())return null;
  if(t.contains("not been diagnosed")||t.contains("undiagnosed")||t.contains("diagnosis: unknown"))return null;
  GameKnowledge.Case c=ctx.diagnosis();
  if(c==null&&!ctx.fixed())return null;
  int n=Integer.parseInt(inc),b=number(t,"(\\d+)\\s+broken"),s=number(t,"(\\d+)\\s+shattered");
  boolean tough=t.contains("tough skin"),nativeGame=Engine.nativeTitle(t);
  // Preserve a known positive shattered count when an OCR row disappears.
  if(s<0&&prior.shattered()>0&&prior.diagnosis()==ctx.diagnosis()&&!t.contains("you pinned a shattered bone")&&!t.contains("no shattered"))s=prior.shattered();
  String repaired=Engine.nativeEvidence(raw),u=Engine.flat(repaired);
  if(b<0)b=number(u,"(\\d+)\\s+broken");
  if(s<0)s=number(u,"(\\d+)\\s+shattered");
  if(b<0&&ctx.broken()>=0)b=ctx.broken();
  if(s<0&&ctx.shattered()>=0)s=ctx.shattered();
  if(c!=null&&c.broken()==0&&c.shattered()==0&&!t.contains("bones")){if(b<0)b=0;if(s<0)s=0;}
  // A fully observed native post-pin screen with no shattered count is zero
  // only when nativeEvidence can recognize the complete counter.
  if(b<0||s<0||n<0||n>12||b>24||s>16)return null;
  boolean depthOnly=c!=null&&(c.name().equals("Nose Job")||c.name().equals("Broken Everything"));
  boolean button=c!=null&&c.fix()||a.contains("Fix it")||ctx.unlocked()&&!ctx.fixed();
  int depth=c==null?0:c.depth();
  int phase=ctx.fixed()?2:a.contains("Fix it")||ctx.unlocked()&&(!tough||n>=2)?1:button?0:depthOnly&&!ctx.opened()&&n<Math.max(depth,tough?2:0)?0:2;
  if(depthOnly&&n>0&&a.contains("Pins")&&green&&!button)phase=2;
  // Treat depth as a hypothesis. A missing button at nominal depth may
  // indicate extra access or OCR loss. Explore an additional bounded depth
  // only while the native panel is complete, there is no green incision,
  // and the actual scalpel is available. Do not presume an unlocked repair.
  int required=tough?Math.max(2,depth):depth;
  // A lost tool label is not a reason to reverse structural progress.
  // On a calm, diagnosed patient with unfinished access, ask perception
  // to recover the required tool rather than opening and closing in a loop.
  if(nativeGame&&phase==0&&n<required&&!green&&
     (status.equals("unconscious")||status.equals("near coma"))&&pulse.equals("strong")&&
     Double.parseDouble(temp)<=100.4&&!Engine.rising(t)&&!Engine.blind(t)&&
     !t.contains("hard to see")&&!t.contains("harder to see")&&!t.contains("losing blood")&&
     !t.contains("nasty scar")&&!t.contains("hyperactive")&&!a.contains("Scalpel"))
   return new Choice("Find Scalpel",0,"Required access incomplete; recover missing tool label");
  if(phase==0&&n>=required&&button){
   if(nativeGame&&Engine.nativeComplete(raw)&&!green&&a.contains("Scalpel")&&n<Math.min(6,required+1)&&depth<5)depth++;
   else {
    if(Double.parseDouble(temp)>100.4&&a.contains("Antibiotics"))return new Choice("Antibiotics",0,"Reduce observed fever while verifying objective");
    if(Double.parseDouble(temp)>100.4&&a.contains("Lab Kit"))return new Choice("Lab Kit",0,"Unlock fever treatment while verifying objective");
    if((t.contains("losing blood")||t.contains("nasty scar"))&&a.contains("Clamp"))return new Choice("Clamp",0,"Preserve access and reduce bleeding while verifying objective");
    if(b>0&&a.contains("Splint"))return new Choice("Splint",0,"Complete observed bone objective while verifying main repair");
    return new Choice("Find Fix it",0,"Depth hypothesis exhausted; verify actual button");
   }
  }
  int sleep=switch(status){case "awake"->0;case "coming to"->2;case "near coma"->14;case "unconscious","unconsious"->5;default->0;};
  boolean hyper=t.contains("hyperactive");
  if(hyper&&sleep>4)sleep=status.equals("near coma")?7:3;
  if(sedation!=null&&sedation.low>=0){sleep=sedation.low;a=sedation.filter(a);}
  int blood=switch(pulse){case "strong"->95;case "steady"->70;case "weak"->40;default->15;};
  int bleed=Engine.rapid(t)?3:t.contains("losing blood slowly")?1:t.contains("losing blood")?2:t.contains("nasty scar")?2:0;
  int sight=t.contains("hard to see")||t.contains("harder to see")?1:0;
  int dirty=t.contains("unsanitary")?3:t.contains("unclean")?2:t.contains("not sanitized")?1:0;
  int heat=(int)Math.round(Double.parseDouble(temp)*10);
  if(heat<900||heat>1120)return null;
  Patient x=new Patient(n,b,s,phase,sleep,heat,blood,bleed,sight,dirty,ctx.lab()||a.contains("Antibiotics"),0,false);
  String rate=Engine.get(t,"skill\\s*fail\\s*\\(?\\s*(\\d+(?:\\.\\d+)?)\\s*%");
  double fail=t.contains("train-e")?0:rate.isEmpty()?.12:Math.max(.02,Math.min(.95,Double.parseDouble(rate)/100.0/(sight==1?5:1)));
  Rules r=new Rules(new SurgeryTablebase.Profile(depth,tough,button),hyper,Engine.fast(t),t.contains("antibiotic-resistant")||t.contains("antibiotic resistance"),fail,c,t.contains("hemophiliac"),t.contains("absolutely filthy"),t.contains("vicious"));
  Choice choice=nativeGame?PatternPolicy.recommend(x,r,a):SurvivalSearch.solve(x,r,a);
  if(choice!=null)return choice;
  if(x.won())return new Choice("Check completion",0,"All observed objectives satisfied");
  // Preserve the physical pin prerequisite even if the visible label is lost.
  if(s>0&&n>=r.profile.gate()&&sleep>2&&!a.contains("Pins"))return new Choice("Find Pins",0,"Shattered bones remain; recover required tool");
  return null;
 }
 public static void main(String[]args){
  var truck=new Rules(new SurgeryTablebase.Profile(2,false,false),false,false,false,0.0);
  var x=new Patient(1,0,4,2,5,986,95,0,0,0,true,0,false);
  var a=solve(x,truck,Set.of("Stitches","Scalpel","Pins","Splint"));
  if(a==null||!a.action.equals("Pins"))throw new AssertionError("truck preserve access "+a);
  var closed=new Patient(0,4,0,2,0,986,95,0,0,0,true,0,false);
  if(!solve(closed,truck,null).action.equals("Splint"))throw new AssertionError("closed bone repair");
  var blind=new Patient(3,4,0,2,5,986,70,1,2,3,true,2,false);
  if(!solve(blind,truck,null).action.equals("Sponge"))throw new AssertionError("visibility prerequisite");
  String nativeTrauma="Surg-E\nThe patient exhibits very tough skin. Possibly a superhero.\nPatient suffered serious trauma with a punctured lung.\nPulse: Steady Status: Unconscious\nTemp: 102.56 Operation site: Unsanitary\nIncisions: 2 Bones: 3 broken\nPatient's fever is climbing.\nYou mopped up the operating site.\nSponge Anesthetic Stitches Scalpel Antiseptic Lab Kit Transfusion Splint Pins Clamp\nGive up!";
  var context=new KnowledgePlanner.Context(GameKnowledge.identify(Engine.flat(nativeTrauma)),false,false,true,false,3,0);
  Choice observed=recommend(nativeTrauma,context,context,false);
  if(observed==null||observed.action.equals("Find Fix it")||observed.action.equals("Fix it"))throw new AssertionError("missing observed unlock "+observed);
  String arrest="Surg-E\nPulse: Weak Status: Heart stopped!\nIncisions: 5 Temp: 98.6\n[Skill Fail (12%)] You electrocuted yourself!\nDefibrillator Sponge";
  if(!recommend(arrest,context,context,false).action.equals("Defibrillator"))throw new AssertionError("observed failed shock");
  var scar=new Patient(4,0,0,0,7,986,65,3,1,0,false,0,false);
  var tumor=new Rules(new SurgeryTablebase.Profile(5,false,true),false,false,false,.12);
  Choice recovery=solve(scar,tumor,Set.of("Clamp","Scalpel","Sponge","Transfusion"));
  if(recovery==null||recovery.action.equals("Scalpel"))throw new AssertionError("deep cut risk recovery "+recovery);
  System.out.println("Three screenshot/complication regressions passed");
  var arrestState=new Patient(4,0,0,0,5,986,60,2,0,0,false,2,false);
  Patient failedShock=step(arrestState,tumor,"Defibrillator",1);
  if(failedShock.dead||failedShock.heart!=1||!solve(failedShock,tumor,null).action.equals("Defibrillator"))throw new AssertionError("failed shock transition");
  int trials=0,wins=0,timeout=0,dead=0,turns=0;
  Random rng=new Random(2401);
  // Seeded benchmark of the surrogate model, not a live game test. Include
  // all 29 cases, 3 assumed skill failure rates and tough skin variation.
  for(GameKnowledge.Case c:GameKnowledge.CASES)for(double f:new double[]{0,.08,.20})for(int j=0;j<40;j++){
   boolean tough=j%4==0,button=c.fix(),depthOnly=c.name().equals("Nose Job")||c.name().equals("Broken Everything");
   int phase=button?(c.depth()==0&&!tough?1:0):depthOnly?0:2;
   Rules r=new Rules(new SurgeryTablebase.Profile(c.depth(),tough,button),j%9==0,c.clues().contains("fast fever"),j%11==0,f,c,j%13==0,j%17==0,j%19==0);
   int b=Math.max(0,c.broken()),s=Math.max(0,c.shattered());
   if(c.broken()<0)b=j%4;if(c.shattered()<0)s=j%3;
   int initialBlood=c.clues().contains("weak pulse")?40:c.clues().contains("steady pulse")?70:95;
   int initialBleed=c.clues().contains("rapid bleeding")?3:c.clues().contains("slow bleeding")?1:c.clues().contains("bleeding")?2:0;
   Patient y=new Patient(0,b,s,phase,0,c.flu()?1040:990,initialBlood,initialBleed,c.clues().contains("poor sight")?1:0,c.clues().contains("dirty")?2:0,false,0,false);
   int k=0;for(;k<100&&!y.dead&&!y.won();k++){
    Choice z=solve(y,r,null);if(z==null)break;
    double draw=rng.nextDouble(),fail=Math.min(.95,f*(y.sight==1?5.0:1));
    y=step(y,r,z.action,draw>=fail?0:draw<fail*.2?2:1);
   }
   trials++;turns+=k;if(y.won())wins++;else if(y.dead)dead++;else timeout++;
  }
  System.out.printf(Locale.ROOT,"Surrogate benchmark: %d/%d won (%.2f%%), %d dead, %d incomplete, %.2f mean turns%n",wins,trials,100.0*wins/trials,dead,timeout,(double)turns/trials);
 }
}