package com.gtlive.assistant;
import java.io.*;
import java.util.*;
/** Sparse diagnosis-conditioned structural tablebase. Forward reachability
 * from documented initial bone counts, then reverse Dijkstra on that graph.
 * Exact only for modeled useful structural actions, not full server state.
 * Unobserved/variable/malady states are solved on demand, never invented. */
public final class ReachableTablebase {
 static final int MAGIC=0x47543231, INF=SurgeryTablebase.INF;
 record Key(int diagnosis,SurgeryTablebase.Profile profile){}
 record Arc(int from,int cost){}
 record Q(int id,int cost){}
 final Map<Key,Map<Integer,Integer>> book=new HashMap<>();
 private SurgeryTablebase dense;
 synchronized boolean precomputedReady(){return dense!=null;}
 synchronized void loadDense(InputStream in)throws IOException{
  SurgeryTablebase loaded=new SurgeryTablebase();loaded.load(in);dense=loaded;
 }
 static final Map<SurgeryTablebase.Profile,Map<Integer,Integer>> fallback=new HashMap<>();
 static int phase(GameKnowledge.Case c,SurgeryTablebase.Profile p){
  boolean depthOnly=c.name().equals("Nose Job")||c.name().equals("Broken Everything");
  return p.button()?p.required()==0?1:0:depthOnly?0:2;
 }
 static SurgeryTablebase.Profile profile(GameKnowledge.Case c,boolean tough){return new SurgeryTablebase.Profile(c.depth(),tough,c.fix());}
 static List<SurgeryTablebase.State> roots(GameKnowledge.Case c,SurgeryTablebase.Profile p){
  if(c.broken()<0||c.shattered()<0)return List.of();
  int b=c.broken(),s=c.shattered();
  List<SurgeryTablebase.State> roots=new ArrayList<>();
  for(boolean sleep:new boolean[]{false,true})roots.add(new SurgeryTablebase.State(0,b,s,phase(c,p),sleep));
  return roots;
 }
 static Map<Integer,Integer> generate(SurgeryTablebase.Profile p,Collection<SurgeryTablebase.State> roots){
  Set<Integer> seen=new HashSet<>();ArrayDeque<SurgeryTablebase.State> q=new ArrayDeque<>();
  Map<Integer,List<Arc>> reverse=new HashMap<>();
  for(var s:roots)if(s.valid()&&seen.add(s.id()))q.add(s);
  while(!q.isEmpty()){
   var s=q.remove();
   // Sleep can expire between useful moves; include that observable position
   // without pretending it is a voluntary zero-cost move in the solver.
   var awake=new SurgeryTablebase.State(s.n(),s.b(),s.s(),s.phase(),false);
   if(seen.add(awake.id()))q.add(awake);
   for(var e:SurgeryTablebase.edges(p,s)){
    int dest=e.next().id();
    reverse.computeIfAbsent(dest,k->new ArrayList<>()).add(new Arc(s.id(),e.cost()));
    if(seen.add(dest))q.add(e.next());
   }
  }
  Map<Integer,Integer> value=new HashMap<>();PriorityQueue<Q> todo=new PriorityQueue<>(Comparator.comparingInt(Q::cost));
  for(int id:seen)if(SurgeryTablebase.decode(id).goal()){value.put(id,0);todo.add(new Q(id,0));}
  while(!todo.isEmpty()){
   Q item=todo.poll();if(value.get(item.id)!=item.cost)continue;
   for(Arc a:reverse.getOrDefault(item.id,List.of())){
    int cost=item.cost+a.cost;
    if(cost<value.getOrDefault(a.from,INF)){value.put(a.from,cost);todo.add(new Q(a.from,cost));}
   }
  }
  // A forward-reachable state may still be a dead end. Keep only reachable
  // positions with a finite completion route. Verify all Bellman equations.
  for(int id:seen){
   var s=SurgeryTablebase.decode(id);int best=s.goal()?0:INF;
   if(!s.goal())for(var e:SurgeryTablebase.edges(p,s)){
    if(!seen.contains(e.next().id()))throw new AssertionError("forward closure");
    best=Math.min(best,e.cost()+value.getOrDefault(e.next().id(),INF));
   }
   if(value.getOrDefault(id,INF)!=best)throw new AssertionError("sparse Bellman "+s);
  }
  return value;
 }
 synchronized int value(GameKnowledge.Case c,SurgeryTablebase.Profile p,SurgeryTablebase.State s){
  if(p==null||p.depth()<0||p.depth()>5||s==null||!s.valid())return INF;
  if(c!=null){
   Key k=new Key(GameKnowledge.CASES.indexOf(c),p);
   if(p.equals(profile(c,p.tough()))){
    Map<Integer,Integer> row=book.get(k);
    if(row==null&&dense==null)row=book.computeIfAbsent(k,ignored->generate(p,roots(c,p)));
    if(row!=null){Integer hit=row.get(s.id());if(hit!=null)return hit;}
   }
  }
  // The full bounded structural abstraction is also generated and verified
  // before packaging. Out-of-book observations can use an indexed lookup
  // rather than constructing a graph on the device.
  if(dense!=null)return dense.value(p,s);
  // Real evidence outside the precomputed envelope is not discarded.
  // Compute only the structural graph reachable from the observed position.
  synchronized(fallback){
   Map<Integer,Integer> row=fallback.computeIfAbsent(p,ignored->new HashMap<>());
   Integer hit=row.get(s.id());if(hit!=null)return hit;
   Map<Integer,Integer> solved=generate(p,List.of(s));
   if(row.size()+solved.size()>50000)row.clear();
   row.putAll(solved);
   int v=solved.getOrDefault(s.id(),INF);row.put(s.id(),v);return v;
  }
 }
 void build(){
  for(GameKnowledge.Case c:GameKnowledge.CASES)for(boolean tough:new boolean[]{false,true}){
   var p=profile(c,tough);book.put(new Key(GameKnowledge.CASES.indexOf(c),p),generate(p,roots(c,p)));
  }
 }
 synchronized void write(OutputStream out)throws IOException{
  DataOutputStream d=new DataOutputStream(new BufferedOutputStream(out));d.writeInt(MAGIC);d.writeInt(book.size());
  for(var e:book.entrySet()){
   d.writeInt(e.getKey().diagnosis);d.writeInt(e.getKey().profile.id());d.writeInt(e.getValue().size());
   for(var v:e.getValue().entrySet()){d.writeInt(v.getKey());d.writeShort(v.getValue());}
  }
  d.flush();
 }
 synchronized void load(InputStream in)throws IOException{
  DataInputStream d=new DataInputStream(new BufferedInputStream(in));
  if(d.readInt()!=MAGIC)throw new IOException("Sparse tablebase format");
  int count=d.readInt();if(count<0||count>58)throw new IOException("Invalid count");
  Map<Key,Map<Integer,Integer>> loaded=new HashMap<>();
  for(int i=0;i<count;i++){
   int c=d.readInt(),p=d.readInt(),n=d.readInt();
   if(c<0||c>=GameKnowledge.CASES.size()||p<0||p>=SurgeryTablebase.PROFILES||n<0||n>SurgeryTablebase.N)throw new IOException("Invalid profile");
   Map<Integer,Integer> row=new HashMap<>();
   for(int j=0;j<n;j++){int id=d.readInt(),v=d.readUnsignedShort();if(id<0||id>=SurgeryTablebase.N||v>=INF)throw new IOException("Invalid state");row.put(id,v);}
   loaded.put(new Key(c,SurgeryTablebase.profile(p)),row);
  }
  if(d.read()!=-1)throw new IOException("Trailing bytes");
  book.clear();book.putAll(loaded);
 }
 public static void main(String[] args)throws Exception{
  ReachableTablebase t=new ReachableTablebase();t.build();
  int states=t.book.values().stream().mapToInt(Map::size).sum();
  System.out.println("Reachable structural book: "+states+" solvable modeled states across "+t.book.size()+" diagnosis/modifier entries; forward closure and Bellman checks passed");
  for(String name:List.of("Broken Arm","Brain Tumor","Massive Trauma","Broken Everything")){
   var c=GameKnowledge.identify(name.toLowerCase(Locale.ROOT));int n=0;
   for(boolean tough:new boolean[]{false,true})n+=t.book.get(new Key(GameKnowledge.CASES.indexOf(c),profile(c,tough))).size();
   System.out.println(name+": "+n+" reachable structural states");
  }
  if(args.length>0)try(OutputStream o=new FileOutputStream(args[0])){t.write(o);}
  ByteArrayOutputStream o=new ByteArrayOutputStream();t.write(o);ReachableTablebase copy=new ReachableTablebase();copy.load(new ByteArrayInputStream(o.toByteArray()));if(!copy.book.equals(t.book))throw new AssertionError("round trip");
 }
}