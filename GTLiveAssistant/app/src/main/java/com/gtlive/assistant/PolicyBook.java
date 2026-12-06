package com.gtlive.assistant;
import java.io.*;
import java.util.*;
/** Empirical state-action Monte Carlo policy book. Binned observable states
 * are intentionally not exact positions. Only visited state/action pairs
 * are stored; uncertain/unseen positions fall back to V27 search. */
public final class PolicyBook {
 static final int MAGIC=0x47545029;
 static final int MIN_VISITS=24;
 static final int MAX_STATES=250000;
 public static final PolicyBook GLOBAL=new PolicyBook();
 record Key(int diagnosis,int modifiers,int risk,int n,int b,int s,int phase,int sleep,int heat,int blood,int bleed,int sight,int dirt,int flags){}
 static final class Stats{int visits,wins,deaths,turns;void add(boolean w,boolean d,int t){visits++;if(w)wins++;if(d)deaths++;turns+=t;}}
 record Visit(Key key,String action,int turn){}
 record Result(int cases,int wins,int deaths,int incomplete,long turns){}
 final Map<Key,Map<String,Stats>> table=new HashMap<>();
 static Key key(HybridSolver.Patient x,HybridSolver.Rules r,boolean diagnosed){
  int mods=(r.profile().tough()?1:0)|(r.hyper()?2:0)|(r.hemophiliac()?4:0)|(r.filthy()?8:0)|(r.resistant()?16:0)|(r.vicious()?32:0);
  return new Key(GameKnowledge.CASES.indexOf(r.diagnosis()),mods,(int)Math.round(r.fail()*20),x.n(),x.b(),x.s(),x.phase(),x.sleep()==0?0:x.sleep()<=2?1:x.sleep()<=5?2:x.sleep()<=9?3:4,x.heat()<=1004?0:x.heat()<=1020?1:x.heat()<=1040?2:x.heat()<=1060?3:4,x.blood()<=18?0:x.blood()<=40?1:x.blood()<=70?2:3,x.bleed(),x.sight(),x.dirty(),(x.lab()?1:0)|(diagnosed?2:0)|(x.heart()<<2));
 }
 static double lower(Stats s){double n=s.visits,p=s.wins/n,z=1.96;return (p+z*z/(2*n)-z*Math.sqrt(p*(1-p)/n+z*z/(4*n*n)))/(1+z*z/n);}
 synchronized String best(Key k,Set<String> legal,int minimum){
  var actions=table.get(k);if(actions==null)return null;
  String best=null;double score=-1;double moves=Double.POSITIVE_INFINITY;
  for(var e:actions.entrySet()){Stats s=e.getValue();if(!legal.contains(e.getKey())||s.visits<minimum)continue;double v=lower(s),t=s.turns/(double)s.visits;if(v>score+1e-9||Math.abs(v-score)<1e-9&&t<moves){score=v;moves=t;best=e.getKey();}}
  return best;
 }
 synchronized void record(List<Visit> trace,boolean won,boolean dead,int turns){
  Set<String> seen=new HashSet<>();
  for(Visit v:trace){if(!seen.add(v.key.toString()+"|"+v.action))continue;
   if(!table.containsKey(v.key)&&table.size()>=MAX_STATES)continue;
   table.computeIfAbsent(v.key,k->new HashMap<>()).computeIfAbsent(v.action,a->new Stats()).add(won,dead,turns-v.turn);
  }
 }
 static String choose(TrainingSimulator sim,PolicyBook book,Random rng,boolean train){
  var legal=sim.policyLegal();if(legal.isEmpty())return "";
  var x=sim.state().patient();var r=sim.setup.rules();
  String baseline=sim.baseline();if(baseline.isEmpty())return "";
  if(!train&&TacticalPlanner.head(sim.setup.diagnosis())&&sim.setup.fail()<=TacticalPlanner.MAX_EXPERT_FAIL&&sim.setup.modifiers()==0)return TacticalPlanner.choose(sim);
  // Never explore over a final emergency opportunity or mandatory visibility.
  if(x.heart()>0||x.sight()==2||x.blood()<=18||!sim.state().diagnosed())return baseline;
  Key k=key(x,r,sim.state().diagnosed());
  Set<String> candidates=HybridSolver.options(x,r);candidates.retainAll(legal);candidates.add(baseline);
  if(train&&rng.nextDouble()<.20){List<String> a=new ArrayList<>(candidates);Collections.sort(a);return a.get(rng.nextInt(a.size()));}
  String trained=book.best(k,candidates,MIN_VISITS);
  return trained!=null?trained:baseline;
 }
 public Result run(int count,long seed,boolean training){
  Random r=new Random(seed);int won=0,dead=0,incomplete=0;long moves=0;
  for(int i=0;i<count;i++){
   var c=GameKnowledge.CASES.get(i%GameKnowledge.CASES.size());
   // Stratify by diagnosis, normal/tough, skill and individual modifiers.
   int j=i/GameKnowledge.CASES.size();int[] mods={0,1,2,4,8,16,32,3,5,12,17,33};
   int[] skills={0,50,100,100};int mod=mods[j%mods.length],skill=skills[(j/mods.length)%skills.length],buffs=(j/(mods.length*skills.length))%3;
   var setup=new TrainingSimulator.Setup(c,skill,buffs,mod,TrainingSimulator.Parameters.sample(r));
   var sim=new TrainingSimulator(setup,r.nextLong(),true);List<Visit> trace=new ArrayList<>();
   while(!sim.done()){
    String a=choose(sim,this,r,training);if(a.isEmpty())break;
    trace.add(new Visit(key(sim.state().patient(),setup.rules(),sim.state().diagnosed()),a,sim.state().turn()));
    sim.apply(a);
   }
   boolean w=sim.won(),d=sim.state().patient().dead();if(w)won++;else if(d)dead++;else incomplete++;moves+=sim.state().turn();
   if(training)record(trace,w,d,sim.state().turn());
  }
  return new Result(count,won,dead,incomplete,moves);
 }
 public synchronized int states(){return table.size();}
 public synchronized int qualified(){int n=0;for(var row:table.values())if(row.values().stream().anyMatch(s->s.visits>=MIN_VISITS))n++;return n;}
 synchronized void write(OutputStream out)throws IOException{
  DataOutputStream d=new DataOutputStream(new BufferedOutputStream(out));d.writeInt(MAGIC);d.writeInt(table.size());
  for(var row:table.entrySet()){Key k=row.getKey();for(int v:new int[]{k.diagnosis,k.modifiers,k.risk,k.n,k.b,k.s,k.phase,k.sleep,k.heat,k.blood,k.bleed,k.sight,k.dirt,k.flags})d.writeByte(v);
   d.writeByte(row.getValue().size());for(var a:row.getValue().entrySet()){d.writeUTF(a.getKey());Stats s=a.getValue();d.writeInt(s.visits);d.writeInt(s.wins);d.writeInt(s.deaths);d.writeInt(s.turns);}
  }d.flush();
 }
 synchronized void load(InputStream in)throws IOException{
  DataInputStream d=new DataInputStream(new BufferedInputStream(in));if(d.readInt()!=MAGIC)throw new IOException("policy format");
  int count=d.readInt();if(count<0||count>MAX_STATES)throw new IOException("policy count");
  Map<Key,Map<String,Stats>> loaded=new HashMap<>();
  for(int i=0;i<count;i++){int[] a=new int[14];for(int j=0;j<14;j++)a[j]=d.readByte();Key k=new Key(a[0],a[1],a[2],a[3],a[4],a[5],a[6],a[7],a[8],a[9],a[10],a[11],a[12],a[13]);
   int m=d.readUnsignedByte();if(m>15)throw new IOException("action count");Map<String,Stats> row=new HashMap<>();
   for(int j=0;j<m;j++){String name=d.readUTF();Stats s=new Stats();s.visits=d.readInt();s.wins=d.readInt();s.deaths=d.readInt();s.turns=d.readInt();if(s.visits<=0||s.wins<0||s.deaths<0||s.wins+s.deaths>s.visits||s.turns<0||!Arrays.asList(Engine.TOOLS).contains(name))throw new IOException("invalid outcome");row.put(name,s);}loaded.put(k,row);
  }if(d.read()!=-1)throw new IOException("trailing data");table.clear();table.putAll(loaded);
 }
 public static void main(String[] args)throws Exception{
  PolicyBook b=new PolicyBook();int count=args.length>1?Integer.parseInt(args[1]):8352;
  Result train=b.run(count,290101L,true);Result baseline=new PolicyBook().run(696,291201L,false),test=b.run(696,291201L,false);
  System.out.println("V29 domain-randomized training: "+train+"; unique observable bins="+b.states()+"; bins with >=24 visits on one action="+b.qualified());
  System.out.println("Independent surrogate holdout: baseline "+baseline+"; learned "+test);
  // All diagnoses must be present, and serialized book must round-trip.
  if(b.table.keySet().stream().map(Key::diagnosis).distinct().count()!=GameKnowledge.CASES.size())throw new AssertionError("diagnosis coverage");
  ByteArrayOutputStream out=new ByteArrayOutputStream();b.write(out);PolicyBook copy=new PolicyBook();copy.load(new ByteArrayInputStream(out.toByteArray()));if(copy.states()!=b.states()||copy.qualified()!=b.qualified())throw new AssertionError("book roundtrip");
  if(args.length>0)try(OutputStream f=new FileOutputStream(args[0])){b.write(f);}
 }
}