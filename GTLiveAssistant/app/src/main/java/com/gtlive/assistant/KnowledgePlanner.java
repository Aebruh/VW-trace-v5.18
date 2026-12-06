package com.gtlive.assistant;
import java.util.*;
/** Game-only receding-horizon planner. Exact stochastic rates are not modeled.
 * The structural search is deterministic; risk interrupts are conservative estimates.
 */
public final class KnowledgePlanner {
 private GameKnowledge.Case known;
 private boolean fixed,unlocked,opened,lab,opening;
 private int lastBroken=-1,lastShattered=-1,absentBones=0;
 private boolean sawBoneRepair=false,wasUndiagnosed=false;
 private String why="";
 public void reset(){known=null;fixed=unlocked=opened=lab=opening=false;lastBroken=lastShattered=-1;absentBones=0;sawBoneRepair=wasUndiagnosed=false;why="";}
 public String reason(){return why;}
 record Context(GameKnowledge.Case diagnosis,boolean fixed,boolean unlocked,boolean opened,boolean lab,int broken,int shattered){}
 Context context(){return new Context(known,fixed,unlocked,opened,lab,lastBroken,lastShattered);}
 static double routeCost(List<String> route){double v=0;for(String a:route)v+=a.equals("Scalpel")?1.35:a.equals("Fix it")?.25:1;return v;}
 static Map<String,Double> alternatives(State start,GameKnowledge.Case c,boolean tough,Set<String> first){
  Map<String,Double> result=new HashMap<>();Set<String> all=new HashSet<>(Arrays.asList(Engine.TOOLS));
  for(Edge e:edges(start,c,tough)){if(!first.contains(e.tool))continue;List<String> rest=plan(e.next,c,tough,all);if(goal(e.next,c)||!rest.isEmpty())result.merge(e.tool,e.cost+routeCost(rest),Math::min);}
  return result;
 }
 private String out(String action,String reason){why=reason;return action;}
 private String pick(Set<String>a,String action,String reason){return out(a.contains(action)?action:"Find "+action,reason);}
 record State(int n,int b,int s,boolean fixed,boolean unlocked,boolean opened,boolean sleeping){}
 private record Node(State state,double cost,List<String> path){}
 record Edge(String tool,State next,double cost){}
 static boolean goal(State x,GameKnowledge.Case c){
  return x.n==0&&x.b==0&&x.s==0&&(!c.fix()||x.fixed)&&(!(c.name().equals("Nose Job")||c.name().equals("Broken Everything"))||x.opened);
 }
 static List<Edge> edges(State x,GameKnowledge.Case c,boolean tough){
  List<Edge> e=new ArrayList<>();
  int gate=tough?2:1;
  boolean depthOnly=c.name().equals("Broken Everything")||c.name().equals("Nose Job");
  int depth=c.fix()?Math.max(c.depth(),tough?2:0):depthOnly?Math.max(c.depth(),tough?2:0):0;
  int target=Math.max(!x.fixed&&c.fix()&&!x.unlocked?depth:0,x.s>0?gate:0);
  if(tough&&x.b>0)target=Math.max(target,2);
  if(depthOnly&&!x.opened)target=Math.max(target,depth);
  boolean access=x.n>=gate;
  if(x.n<target&&x.sleeping)e.add(new Edge("Scalpel",new State(x.n+1,x.b,x.s,x.fixed,x.unlocked||(c.fix()&&x.n+1>=depth),x.opened||!depthOnly||x.n+1>=depth,true),1.35));
  if(!x.sleeping&&x.n<target)e.add(new Edge("Anesthetic",new State(x.n,x.b,x.s,x.fixed,x.unlocked,x.opened,true),1));
  if(x.s>0&&access)e.add(new Edge("Pins",new State(x.n,x.b+1,x.s-1,x.fixed,x.unlocked,x.opened,x.sleeping),1));
  if(x.b>0&&(!tough||x.n>=2))e.add(new Edge("Splint",new State(x.n,x.b-1,x.s,x.fixed,x.unlocked,x.opened,x.sleeping),1));
  if(c.fix()&&!x.fixed&&x.unlocked&&(!tough||x.n>=2))e.add(new Edge("Fix it",new State(x.n,x.b,x.s,true,false,x.opened,x.sleeping),0.25));
  // Closing is allowed, but the search prices reopening and lost access automatically.
  if(x.n>0&&x.sleeping&&(x.s==0||x.n>gate))e.add(new Edge("Stitches",new State(x.n-1,x.b,x.s,x.fixed,x.unlocked&&(!tough||x.n-1>=2),x.opened,true),1));
  if(x.n>0&&!x.sleeping)e.add(new Edge("Anesthetic",new State(x.n,x.b,x.s,x.fixed,x.unlocked,x.opened,true),1));
  return e;
 }
 static List<String> plan(State start,GameKnowledge.Case c,boolean tough,Set<String> first){
  PriorityQueue<Node> q=new PriorityQueue<>(Comparator.comparingDouble(Node::cost).thenComparing(n->String.join("|",n.path)));
  Map<State,Double> seen=new HashMap<>();
  q.add(new Node(start,0,List.of()));int visits=0;
  while(!q.isEmpty()&&visits++<4000){
   Node n=q.poll();
   if(seen.getOrDefault(n.state,Double.POSITIVE_INFINITY)<=n.cost)continue;
   seen.put(n.state,n.cost);
   if(goal(n.state,c))return n.path;
   for(Edge e:edges(n.state,c,tough)){
    if(n.path.isEmpty()&&!first.contains(e.tool))continue;
    double cost=n.cost+e.cost;
    if(cost>=seen.getOrDefault(e.next,Double.POSITIVE_INFINITY))continue;
    List<String> p=new ArrayList<>(n.path);p.add(e.tool);q.add(new Node(e.next,cost,p));
   }
  }
  return List.of();
 }
 static int count(String t,String regex){String v=Engine.get(t,regex);return v.isEmpty()?-1:Integer.parseInt(v);}
 public String next(String raw,boolean green){
  raw=Engine.nativeEvidence(FieldRepair.normalize(raw));String t=Engine.flat(raw);Set<String>a=Engine.available(raw);
  boolean end=t.contains("surgery failed")||t.contains("surgery successful")||t.contains("surgery complete");
  if(end){reset();return out("Case ended","Result detected");}
  boolean prepped=t.contains("patient is prepped for surgery");
  if(prepped&&!opening)reset();opening=prepped;
  boolean undiagnosed=t.contains("not been diagnosed")||t.contains("undiagnosed")||t.contains("diagnosis: unknown");
  if(undiagnosed&&!wasUndiagnosed&&(known!=null||fixed||opened||lab)){reset();opening=prepped;}
  wasUndiagnosed=undiagnosed;
  GameKnowledge.Case c=undiagnosed?null:GameKnowledge.identify(t);
  if(c!=null&&known!=null&&c!=known){reset();opening=prepped;}
  if(c!=null)known=c;c=undiagnosed?null:known;
  String st=Engine.status(t),pulse=Engine.pulse(t),ts=Engine.temp(t),ns=Engine.inc(t);
  int n=ns.isEmpty()?-1:Integer.parseInt(ns);
  double temp=ts.isEmpty()?Double.NaN:Double.parseDouble(ts);
  int b=count(t,"(\\d+)\\s+broken"),s=count(t,"(\\d+)\\s+shattered");
  boolean tough=t.contains("tough skin"),hyper=t.contains("hyperactive"),ready=a.contains("Fix it");
  boolean bleed=t.contains("losing blood"),rapid=Engine.rapid(t)||t.contains("losing blood very rapidly");
  boolean fast=Engine.fast(t),rising=Engine.rising(t),poor=t.contains("hard to see")||t.contains("harder to see");
  boolean dirty=t.matches(".*operation site\\s*[:;]?\\s*(unclean|unsanitary|not sanitized).*");
  boolean asleep=st.equals("unconscious")||st.equals("unconsious")||st.equals("near coma");
  if(n>0&&(c==null||!c.name().equals("Broken Everything")||n>=Math.max(c.depth(),tough?2:0)||Engine.nativeTitle(t)&&a.contains("Pins")&&s>0))opened=true;
  // The simulator hides the entire bone row once both counts reach zero.
  // Distinguish that transition from a visible but incomplete bone row.
  boolean boneRow=t.matches(".*bones\\s*[:;].*")||b>=0||s>=0;
  boolean panelComplete=n>=0&&!pulse.isEmpty()&&!st.isEmpty()&&!Double.isNaN(temp)&&a.size()>=5;
  boolean splinted=t.contains("you splinted a broken bone")||t.contains("you splinted the broken bone");
  if(splinted)sawBoneRepair=true;
  if(boneRow){absentBones=0;if(b>=0)lastBroken=b;if(s>=0)lastShattered=s;}
  else if(panelComplete){absentBones=Math.min(10,absentBones+1);}
  else absentBones=0;
  if(!boneRow&&panelComplete&&((splinted&&lastBroken==1&&lastShattered==0)||lastBroken==0&&lastShattered==0||splinted&&absentBones>=3&&lastBroken<0&&lastShattered<0)){
   b=s=0;lastBroken=lastShattered=0;
  }
  // A missing complete row differs from a partially recognized count. In
  // MiwaMiwa, once repairs have been observed, repeated complete panel reads
  // with the bone row absent support the zero-count interpretation.
  if(!boneRow&&panelComplete&&absentBones>=4&&sawBoneRepair&&t.contains("miwamiwa")&&t.contains("give up")&&n>=0){
   b=s=0;lastBroken=lastShattered=0;
  }
  if(ready)unlocked=true;

  if(t.contains("now close the patient up")||TrainedPolicy.fixed(t)||t.contains("you fixed the"))fixed=true;
  if(t.contains("worms")&&(t.contains("escaped")||t.contains("escape back"))){fixed=false;unlocked=ready;}
  if(tough&&n<2&&!ready)unlocked=false;
  if(a.contains("Antibiotics")||t.contains("performed lab work")||t.contains("already did lab work"))lab=true;
  if(lab)a.remove("Lab Kit");
  if(Engine.visibilityBlocked(t,a)||a.size()==1&&a.contains("Sponge"))return pick(a,"Sponge","Interrupt: visibility blocks game actions");
  if(st.equals("heart stopped"))return pick(a,"Defibrillator","Interrupt: heart stopped");
  if(pulse.equals("extremely weak"))return pick(a,"Transfusion","Interrupt: critical pulse");
  if(t.contains("love struck")&&a.contains("Love Mallet"))return out("Love Mallet","Interrupt: seasonal objective");
  if(n>0&&(st.equals("awake")||st.equals("coming to")||t.contains("patient is coming to!")))
   return pick(a,"Anesthetic","Interrupt: waking with open incisions");
  if(pulse.equals("weak")&&rapid&&a.contains("Transfusion"))return out("Transfusion","Interrupt: rapid blood loss");
  if(temp>=104||fast&&temp>=102)return pick(a,lab?"Antibiotics":"Lab Kit","Interrupt: fever risk");
  if(c!=null&&c.flu()){
   if(!lab)return pick(a,"Lab Kit","Confirmed flu objective");
   if(Double.isNaN(temp)||temp>100.4||rising)return pick(a,"Antibiotics","Confirmed flu objective");
   return out("Check completion","Flu temperature objective met");
  }
  if(n==0&&rapid)return pick(a,"Stitches","Interrupt: initial rapid bleeding");
  if(n==0&&bleed&&c!=null&&(c.name().equals("Serious Head Injury")||c.name().equals("Serious Trauma")||c.name().equals("Massive Trauma"))&&a.contains("Stitches"))return out("Stitches","Interrupt: stop initial trauma bleeding before opening");
  if(c!=null&&c.name().equals("Broken Everything")&&ready&&!fixed)return pick(a,"Fix it","Visible optional objective button");
  // Bone access must not be closed while a shattered bone still requires it.
  if(Engine.nativeTitle(t)&&s>0&&n>=0&&(c==null||!c.fix()||fixed||unlocked)){
   int min=tough?2:1;
   if(n>min&&asleep&&a.contains("Stitches"))return out("Stitches","Native: reduce only excess bone access");
   if(n>=min&&asleep&&a.contains("Pins"))return out("Pins","Native: preserve access and convert shattered bones");
   if(n<min&&asleep&&a.contains("Scalpel"))return out("Scalpel","Native: establish required bone access");
   if(n<min&&!asleep&&a.contains("Anesthetic")&&(st.equals("awake")||st.equals("coming to")))return out("Anesthetic","Native: prepare bone access");
  }
  // In the native UI ordinary Fix it remains unlocked after closure.
  // Preserve the access needed for pins or tough skin; reduce excess depth first.
  if(Engine.nativeTitle(t)&&!undiagnosed&&n>=0){
   int gate=tough?2:1;
   if(n>gate&&s>0&&asleep&&(fixed||unlocked)&&a.contains("Stitches"))return out("Stitches","Native: reduce excess access before pins");
   if(n>=gate&&s>0&&asleep&&a.contains("Pins")&&(fixed||unlocked))return out("Pins","Native: resolve shattered bones before closing");
   if(n>0&&s==0&&asleep&&(fixed||unlocked)&&(!tough||n>2||fixed&&b==0)&&a.contains("Stitches"))return out("Stitches","Native: close before ordinary splints and Fix it");
   if(n==0&&s==0&&!tough&&ready&&!fixed)return out("Fix it","Native: unlocked repair after closure");
   if(n==0&&b>0&&!tough&&a.contains("Splint"))return out("Splint","Native: ordinary splint needs no incision");
  }
  if(c==null&&fixed&&!undiagnosed){
   if(s>0&&n>=(tough?2:1)&&asleep&&a.contains("Pins"))return out("Pins","Repair confirmed shattered bone after objective");
   if(n>0&&asleep&&s<=0&&a.contains("Stitches"))return out("Stitches","Explicit completed objective; close remaining incisions");
   if(n==0&&b>0&&a.contains("Splint")&&!tough)return out("Splint","Finish remaining confirmed bone repair");
   if(n==0&&bleed&&a.contains("Stitches"))return out("Stitches","Finish remaining bleeding");
   if(n==0&&temp>100.4)return pick(a,lab?"Antibiotics":"Lab Kit","Finish temperature objective");
   if(n==0)return out("Check completion","Main objective repaired; verify final outcome");
  }
  if(c==null){
   // Stabilize the observed fever after a successful lab before selecting the next diagnostic test.
   if(lab&&a.contains("Antibiotics")&&(temp>=100.4&&rising||fast&&temp>=100))return out("Antibiotics","Diagnostic reasoning: lab unlocked infection treatment; address rising fever");
   // Opening symptoms narrow the plausible diagnoses, but do not invent a precise label.
   if((fast||rising&&temp>=100.4)&&!lab&&a.contains("Lab Kit"))return out("Lab Kit","Rapid fever clue before other diagnostic moves");
   if(n==0&&bleed&&!rapid&&!pulse.equals("weak")&&a.contains("Stitches"))return out("Stitches","Likely bone or minor injury: stop initial bleeding");
   if(a.contains("Ultrasound"))return out("Ultrasound",green?"Confirm zero-depth or ready objective":"Ambiguous diagnosis: resolve before irreversible cut");
   if(!lab&&a.contains("Lab Kit")&&rising)return out("Lab Kit","Resolve fever clue");
   return out("Reading diagnosis","Insufficient evidence for an irreversible action");
  }
  // Field-local recovery: a reversible preparation or diagnostic action can
  // advance the game even if an unrelated count was not recognized.
  if(n==0&&rising&&temp>=100.4&&a.contains(lab?"Antibiotics":"Lab Kit")&&(!pulse.isEmpty()||st.equals("awake")))
   return out(lab?"Antibiotics":"Lab Kit","Partial observation: rising temperature before open objective");
  if(n>=0&&(b<0||s<0)&&poor&&a.contains("Sponge")&&!pulse.equals("weak"))
   return out("Sponge","Partial observation: improve visibility while recovering bone count");
  if(n==0&&c.fix()&&c.depth()>0&&!fixed&&!unlocked&&st.equals("awake")&&(pulse.equals("strong")||pulse.equals("steady"))&&(b<0||s<0)&&!fast&&temp<100.4)
   return out("Anesthetic","Partial observation: known depth requires preparation regardless of bone count");
  if(n<0||n>20)return out("Reading incisions","Required structural field");
  // A diagnosed open-depth objective has a legal first step independently of
  // whether the full search has enough data to enumerate later actions.
  if(n==0&&c.fix()&&c.depth()>0&&!fixed&&!unlocked&&st.equals("awake")&&
     (pulse.equals("strong")||pulse.equals("steady"))&&!bleed&&!poor&&temp<=100.4&&
     (!dirty||t.contains("you disinfected the operating site"))&&a.contains("Anesthetic"))
   return out("Anesthetic","Prepare diagnosed open-depth objective");
  // Plan the prefix common to every plausible bone count. Do not require an
  // exact count until an action actually depends on it.
  boolean depthOnly=c.name().equals("Broken Everything")||c.name().equals("Nose Job");
  int requiredDepth=Math.max(c.depth(),tough&&(c.fix()||c.broken()!=0||c.shattered()!=0)?2:0);
  boolean needsDepth=(c.fix()&&!fixed&&!unlocked&&!ready||depthOnly&&!opened)&&n<requiredDepth;
  if((b<0||s<0)&&needsDepth&&(pulse.equals("strong")||pulse.equals("steady")||pulse.equals("weak")&&!bleed)&&!st.isEmpty()&&!Double.isNaN(temp)){
   if(st.equals("awake")||st.equals("coming to"))return pick(a,"Anesthetic","Partial observation: common objective prefix; bone count can wait");
   if(asleep)return pick(a,"Scalpel","Partial observation: known required depth; bone count can wait");
  }
  if((b<0||s<0)&&ready&&!fixed&&a.contains("Fix it")&&asleep)return out("Fix it","Partial observation: explicitly unlocked main objective");
  if((b<0||s<0)&&n>=0&&!pulse.isEmpty()&&!st.isEmpty()&&!Double.isNaN(temp)){
   int gate=tough?2:1;
   if(s>0){
    if(n>=gate&&a.contains("Pins")&&asleep)return out("Pins","Partial observation: confirmed shattered bone");
    if(n<gate&&asleep&&a.contains("Scalpel"))return out("Scalpel","Partial observation: access for confirmed shattered bone");
    if(n<gate&&!asleep&&a.contains("Anesthetic"))return out("Anesthetic","Partial observation: prepare confirmed bone objective");
   }
   if(s==0&&b>0&&(!tough||n>=2)&&a.contains("Splint"))return out("Splint","Partial observation: confirmed broken bone");
   if(s==0&&n>0&&asleep&&(fixed||!c.fix())&&a.contains("Stitches")&&(!tough||b==0))
    return out("Stitches","Partial observation: no shattered bones, close access");
  }
  // A high fever remains a valid objective even when a bone count is missing.
  if((b<0||s<0)&&temp>=102.5&&rising&&a.contains(lab?"Antibiotics":"Lab Kit"))
   return out(lab?"Antibiotics":"Lab Kit","Partial observation: reduce high fever while recovering counts");
  if(b<0){if(c.broken()==0&&c.shattered()==0)b=0;else return out("Reading bones","Bone count required");}
  if(s<0){if(c.shattered()==0)s=0;else if(b==0&&t.contains("no broken or shattered bones"))s=0;else return out("Reading bones","Shattered count required");}
  if(b>30||s>30)return out("Reading bones","Implausible OCR count");
  if(pulse.isEmpty()||st.isEmpty()||Double.isNaN(temp))return out("Reading "+(pulse.isEmpty()?"pulse":st.isEmpty()?"status":"temperature"),"Missing risk field: retry image recognition");
  if(pulse.equals("weak")&&bleed&&a.contains("Transfusion"))return out("Transfusion","Restore reserve before further moves");
  if(rapid&&n>0&&!fixed&&!ready&&a.contains("Clamp")&&(!tough||n>=2))return out("Clamp","Preserve access while reducing rapid bleeding");
  if(n==0&&bleed&&a.contains("Stitches")&&!(s>0&&asleep))return out("Stitches","Remaining bleeding");
  if(fixed&&n==0&&b==0&&s==0&&temp>100.4)return pick(a,lab?"Antibiotics":"Lab Kit","Finish temperature objective");
  if(!c.fix()&&n==0&&b==0&&s==0&&temp>100.4)return pick(a,lab?"Antibiotics":"Lab Kit","Finish temperature objective");
  int remaining=Math.max(0,c.depth()-n)+n+b+2*s+(c.fix()&&!fixed?1:0);
  if(rising&&temp>100.4&&temp+(fast?0.8:0.25)*Math.max(1,remaining)>=105)return pick(a,lab?"Antibiotics":"Lab Kit","Estimated heat risk across remaining actions");
  if(poor&&remaining>=5&&a.contains("Sponge"))return out("Sponge","Reduce skill-fail risk on long plan");
  if(dirty&&n==0&&!asleep&&remaining>=5&&!t.contains("absolutely filthy")&&!t.contains("you disinfected the operating site")&&a.contains("Antiseptic"))return out("Antiseptic","Prepare longer objective");
  // Respect the actual visible unlock; do not invent a usable button on the current frame.
  boolean hasUnlock=unlocked||ready;
  if(c.fix()&&!fixed&&n>=Math.max(c.depth(),tough?2:0)&&!hasUnlock){
   return out("Reading Fix it","At documented depth but no observed objective button");
  }
  if(tough&&n<2)hasUnlock=false;
  Set<String> first=new HashSet<>(a);
  if(!asleep)first.remove("Scalpel");
  if(st.equals("near coma")||asleep)first.remove("Anesthetic");
  // The visible incision color is advisory, not a reason to veto a known required depth.
  if(green&&n>0&&n>=c.depth()&&!ready&&s==0&&!(tough&&b>0)&&!c.name().equals("Nose Job"))first.remove("Scalpel");
  State start=new State(n,b,s,fixed,hasUnlock,opened,asleep);
  List<String> route=plan(start,c,tough,first);
  if(!route.isEmpty())return out(route.get(0),c.name()+": "+String.join(" > ",route.subList(0,Math.min(4,route.size())))+(route.size()>4?" ...":""));
  if(goal(start,c)){
   if(bleed)return pick(a,"Stitches","Finish bleeding objective");
   if(temp>100.4)return pick(a,lab?"Antibiotics":"Lab Kit","Finish temperature objective");
   return out("Check completion","All observed objectives satisfied");
  }
  return out("Reading objective tools","No legal structural route from observed game state");
 }
 public static void main(String[]args){
  int tests=0;Set<String> tools=new HashSet<>();for(GameKnowledge.Tool t:GameKnowledge.TOOLS)tools.add(t.name());
  for(GameKnowledge.Case c:GameKnowledge.CASES){
   if(c.flu())continue;
   for(boolean tough:new boolean[]{false,true}){
    int b=Math.max(0,c.broken()),s=Math.max(0,c.shattered());
    State st=new State(0,b,s,false,c.fix()&&c.depth()==0&&!tough,false,false);
    List<String> p=plan(st,c,tough,tools);
    if(p.isEmpty()&&!goal(st,c))throw new AssertionError("No route "+c.name()+" tough="+tough);
    for(String action:p){
     Edge chosen=null;for(Edge e:edges(st,c,tough))if(e.tool.equals(action)){chosen=e;break;}
     if(chosen==null)throw new AssertionError("Illegal edge "+action);
     st=chosen.next;
    }
    if(!goal(st,c))throw new AssertionError("Unfinished route "+c.name());
    tests++;
   }
  }
  KnowledgePlanner k=new KnowledgePlanner();
  String t="\nSponge Anesthetic Stitches Scalpel Ultrasound Antiseptic Lab Kit Transfusion Splint Pins Antibiotics";
  String leg="Diagnosis: Broken Leg\nPulse: Strong Status: ";
  String common="\nTemp: 98.6 Operation site: Clean\n";
  eq(k.next(leg+"Awake"+common+"Incisions: 0\nBones: 0 broken, 1 shattered"+t,true),"Anesthetic");
  eq(k.next(leg+"Unconscious"+common+"Incisions: 0\nBones: 0 broken, 1 shattered"+t,true),"Scalpel");
  eq(k.next(leg+"Unconscious"+common+"Incisions: 1\nBones: 0 broken, 1 shattered"+t,true),"Pins");
  eq(k.next(leg+"Unconscious"+common+"Incisions: 1\nBones: 1 broken, 0 shattered"+t,true),"Splint","Stitches");
  eq(k.next(leg+"Awake"+common+"Incisions: 0\nBones: 1 broken, 0 shattered"+t,true),"Splint");
  k.reset();
  String brain="Diagnosis: Brain Tumor\nPulse: Strong Status: ";
  eq(k.next(brain+"Coming to"+common+"Incisions: 4\nYou fixed the brain tumor! Now close the patient up."+t,true),"Anesthetic");
  eq(k.next(brain+"Unconscious"+common+"Incisions: 4"+t,true),"Stitches");
  eq(k.next(brain+"Unconscious\nTemp: 105 Operation site: Clean\nIncisions: 3"+t,true),"Antibiotics");
  k.reset();
  eq(k.next("Diagnosis: Turtle Flu\nPulse: Strong Status: Awake\nIncisions: 0\nAntibio...\nSponge",false),"Antibiotics");
  k.reset();
  eq(k.next("Diagnosis: Massive Trauma\nPulse: Strong\nTemp: 101 Operation site: Unclean\nIncisions: 0\nBones: 3 broken, 2 shattered\nPatient's fever is climbing."+t,false),"Antibiotics");
  k.reset();
  eq(k.next("The patient has not been diagnosed.\nPulse: Strong Status: Awake\nTemp: 101.4\nIncisions: 0\nPatient's fever is climbing.\nLab Kit Ultrasound Sponge",false),"Lab Kit");
  k.reset();
  eq(k.next("Diagnosis: Serious Trauma\nPulse: Strong Status: Awake\nTemp: 98.84 Operation site: Unsanitary\nIncisions: 0\nBones: 2 broken\nIt is becoming hard to see your work.\nYou scanned the patient. Diagnosis: Serious Trauma."+t,false),"Sponge");
  k.reset();
  eq(k.next("Diagnosis: Serious Trauma\nPulse: Strong Status: Awake\nTemp: 98.84 Operation site: Clean\nIncisions: 0\nBones: 2 broken"+t,false),"Anesthetic");
  k.reset();
  String screen="\nSponge Anesth... Stitches Scalpel Ultraso... Antisep...\nLab Kit Transfu... Splint";
  eq(k.next("The patient is a hemophiliac.\nDiagnosis: Brain Tumor\nPulse: Strong Status: Awake\nTemp: 98.6 Operation site: Clean\nIncisions: 0\nYou disinfected the operating site."+screen,false),"Anesthetic");
  k.reset();
  String trauma="Diagnosis: Massive Trauma\nPulse: Steady Status: Unconscious\nTemp: 103.16 Operation site: Unclean\nIncisions: 3\n";
  k.next(trauma+"Bones: 1 broken, 0 shattered\nYou fixed the massive trauma! Now close the patient up."+screen+"\nPins Clamp",true);
  eq(k.next(trauma+"Patient is losing blood!\nPatient's fever is slowly rising.\nYou splinted a broken bone."+screen+"\nPins Clamp",true),"Lab Kit","Stitches");
  k.reset();
  String truck="Diagnosis: Broken Everything\nPulse: Strong Status: Unconscious\nTemp: 99 Operation site: Unsanitary\nIncisions: ";
  eq(k.next(truck+"0\nBones: 0 broken, 4 shattered\nPatient's fever is slowly rising.\nYou gave the patient anesthetic."+screen,false),"Scalpel");
  eq(k.next(truck+"1\nBones: 0 broken, 4 shattered"+screen+"\nPins",false),"Scalpel","Pins");
  k.reset();
  String missing="\nSponge Anesth... Stitches Scalpel Ultraso... Antisep...\nLab Kit Transfu... Splint";
  eq(k.next("Diagnosis: Broken Everything\nPulse: Strong Status: Awake\nTemp: 98.6 Operation site: Unsanitary\nIncisions: 0\nBones: 0 broken, unreadable\nYou mopped up the operating site."+missing,false),"Anesthetic");
  eq(k.next("Diagnosis: Broken Everything\nPulse: Strong Status: Unconscious\nTemp: 99 Operation site: Unsanitary\nIncisions: 0\nBones: 0 broken, unreadable\nYou gave the patient anesthetic."+missing,false),"Scalpel");
  k.reset();
  eq(k.next("Diagnosis: Serious Trauma\nPulse: Strong Status: Unconscious\nTemp: 99 Operation site: Unsanitary\nIncisions: 0\nBones: 2 broken, unreadable\nYou gave the patient anesthetic."+missing,false),"Scalpel");
  eq(k.next("Diagnosis: Serious Trauma\nPulse: Strong Status: Unconscious\nTemp: 99.2 Operation site: Unsanitary\nIncisions: 1\nBones: unreadable"+missing,false),"Scalpel");
  eq(k.next("Diagnosis: Serious Trauma\nPulse: Strong Status: Unconscious\nTemp: 99.4 Operation site: Unsanitary\nIncisions: 2\nBones: unreadable"+missing+"\nFix it",true),"Fix it");
  k.reset();
  k.next("Diagnosis: Serious Trauma\nPulse: Strong Status: Awake\nTemp: 98.6 Operation site: Clean\nIncisions: 0\nBones: 2 broken, 1 shattered"+t,false);
  eq(k.next("The patient has not been diagnosed.\nPulse: Strong Status: Unconscious\nTemp: 99.32 Operation site: Unsanitary\nIncisions: 2\nYou made an incision."+t,false),"Ultrasound");
  k.reset();
  k.next("MiwaMiwa\nDiagnosis: Broken Everything\nPulse: Strong Status: Unconscious\nTemp: 99 Operation site: Clean\nIncisions: 2\nBones: 2 broken, 0 shattered\nYou splinted a broken bone."+t+"\nGive up!",true);
  String gone="MiwaMiwa\nDiagnosis: Broken Everything\nPulse: Strong Status: Unconscious\nTemp: 99 Operation site: Clean\nIncisions: 2\nYou mopped up the operating site."+t+"\nGive up!";
  for(int i=0;i<3;i++)eq(k.next(gone,true),"Reading bones");
  eq(k.next(gone,true),"Stitches");
  k.reset();
  String unknown="The patient exhibits very tough skin. Possibly a superhero.\nThe patient has not been diagnosed.\nPulse: Strong Status: Awake\nTemp: ";
  String unknownTools="\nIncisions: 0\nSponge Anesth... Stitches Scalpel Ultraso... Antisep...\nLab Kit Transfu...";
  eq(k.next(unknown+"101.6 Operation site: Unclean\nPatient's fever is climbing rapidly!"+unknownTools,false),"Lab Kit");
  eq(k.next(unknown+"101.6 Operation site: Unclean\nPatient's fever is climbing rapidly!\nYou performed lab work on the patient, and have antibiotics at the ready."+unknownTools+"\nAntibio...",false),"Antibiotics");
  eq(k.next(unknown+"99.2 Operation site: Unclean\nYou used antibiotics to reduce the patient's infection."+unknownTools+"\nAntibio...",false),"Ultrasound");
  k.reset();
  eq(k.next(unknown+"98.6 Operation site: Not sanitized"+unknownTools,false),"Ultrasound");
  k.reset();
  String head="Diagnosis: Serious Head Injury\nPulse: Steady Status: Awake\nTemp: 99.4 Operation site: Unsanitary\nIncisions: 0\nPatient is losing blood!\nPatient's fever is climbing.\nYou mopped up the operating site.";
  eq(k.next(head+t,false),"Stitches");
  k.reset();
  eq(k.next("Diagnosis: Nose Job\nPulse: Strong Status: Awake\nTemp: 98.6 Operation site: Not sanitized\nIncisions: 0\nThe patient wants a nose job."+screen,false),"Anesthetic");
  System.out.println(tests+" complete deterministic game-plan simulations and 33 observation assertions passed");
 }
 static void eq(String got,String... want){if(!Arrays.asList(want).contains(got))throw new AssertionError("Expected "+Arrays.toString(want)+" got "+got);}
}