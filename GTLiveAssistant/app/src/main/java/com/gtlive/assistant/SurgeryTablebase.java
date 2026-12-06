package com.gtlive.assistant;
import java.io.*;
import java.util.*;
/** Exact weighted shortest-path table for a bounded, deterministic abstraction
 * of the surgery game's structural objectives. Not a server probability table.
 * Generated offline by reverse Dijkstra; values are indexed densely. */
public final class SurgeryTablebase {
 public static final int MAX_N=12,MAX_B=24,MAX_S=16,INF=32767;
 static final int N=(MAX_N+1)*(MAX_B+1)*(MAX_S+1)*3*2, PROFILES=6*2*2;
 static final int MAGIC=0x47543235;
 public record Profile(int depth,boolean tough,boolean button){
  int id(){return depth*4+(tough?2:0)+(button?1:0);}
  int gate(){return tough?2:1;}
  int required(){return tough?Math.max(2,depth):depth;}
 }
 /** Phase 0: depth objective outstanding; 1: repair button unlocked;
  * 2: primary objective complete. Sleep is a structural abstraction. */
 public record State(int n,int b,int s,int phase,boolean sleep){
  int id(){return ((((n*(MAX_B+1)+b)*(MAX_S+1)+s)*3+phase)*2)+(sleep?1:0);}
  boolean valid(){return n>=0&&n<=MAX_N&&b>=0&&b<=MAX_B&&s>=0&&s<=MAX_S&&phase>=0&&phase<=2;}
  boolean goal(){return n==0&&b==0&&s==0&&phase==2;}
 }
 public record Edge(String action,State next,int cost){}
 static State decode(int i){boolean sleep=(i&1)!=0;i>>=1;int p=i%3;i/=3;int s=i%(MAX_S+1);i/=MAX_S+1;int b=i%(MAX_B+1);return new State(i/(MAX_B+1),b,s,p,sleep);}
 static Profile profile(int i){return new Profile(i/4,(i&2)!=0,(i&1)!=0);}
 static void add(List<Edge> a,String tool,State x,int cost){if(x.valid())a.add(new Edge(tool,x,cost+8*x.n));}
 public static List<Edge> edges(Profile p,State x){
  List<Edge> a=new ArrayList<>(6);
  if(!x.valid()||x.goal())return a;
  int n=x.n,b=x.b,s=x.s,phase=x.phase,g=p.gate();
  int needed=Math.max(phase==0?p.required():0,Math.max(s>0?g:0,p.tough&&(b>0||phase==1)?g:0));
  if(n<needed&&x.sleep){
   int nextPhase=phase==0&&n+1>=p.required()?(p.button?1:2):phase;
   add(a,"Scalpel",new State(n+1,b,s,nextPhase,true),110);
  }
  if(!x.sleep&&(n<needed||n>0))add(a,"Anesthetic",new State(n,b,s,phase,true),100);
  if(s>0&&n>=g&&x.sleep)add(a,"Pins",new State(n,b+1,s-1,phase,true),100);
  if(b>0&&(!p.tough||n>=g&&x.sleep))add(a,"Splint",new State(n,b-1,s,phase,x.sleep),100);
  if(phase==1&&p.button&&(!p.tough||n>=g&&x.sleep))add(a,"Fix it",new State(n,b,s,2,x.sleep),100);
  // A closure that removes still-required access is not useful: preserve the
  // prerequisite except when the risk layer explicitly chooses an emergency.
  int floor=Math.max(s>0?g:0,p.tough&&(b>0||phase==1)?g:0);
  if(phase==0)floor=Math.max(floor,p.required());
  if(n>floor&&x.sleep)add(a,"Stitches",new State(n-1,b,s,phase,true),100);
  // A phase-0 state at required depth is an observation contradiction, not an
  // opportunity to hallucinate an unlocked button.
  return a;
 }
 private final short[][] distances=new short[PROFILES][];
 private record Q(int id,int value){}
 static short[] generate(Profile p){
  int[] head=new int[N],from=new int[N*6],next=new int[N*6],cost=new int[N*6];Arrays.fill(head,-1);int count=0;
  for(int i=0;i<N;i++)for(Edge e:edges(p,decode(i))){
   int dest=e.next.id();from[count]=i;next[count]=head[dest];cost[count]=e.cost;head[dest]=count++;
  }
  int[] v=new int[N];Arrays.fill(v,INF);PriorityQueue<Q> q=new PriorityQueue<>(Comparator.comparingInt(Q::value));
  for(boolean sleep:new boolean[]{false,true}){int i=new State(0,0,0,2,sleep).id();v[i]=0;q.add(new Q(i,0));}
  while(!q.isEmpty()){
   Q x=q.poll();if(x.value!=v[x.id])continue;
   for(int k=head[x.id];k>=0;k=next[k]){
    int u=from[k],w=x.value+cost[k];
    if(w<v[u]){v[u]=w;q.add(new Q(u,w));}
   }
  }
  short[] d=new short[N];for(int i=0;i<N;i++)d[i]=(short)v[i];return d;
 }
 synchronized short[] table(Profile p){int id=p.id();if(distances[id]==null)distances[id]=generate(p);return distances[id];}
 public int value(Profile p,State s){return !s.valid()?INF:table(p)[s.id()]&0xffff;}
 public List<Edge> ranked(Profile p,State s){
  List<Edge> a=edges(p,s);a.removeIf(e->value(p,e.next)>=INF);
  a.sort(Comparator.comparingInt((Edge e)->e.cost+value(p,e.next)).thenComparing(Edge::action));return a;
 }
 public void write(OutputStream out)throws IOException{
  DataOutputStream d=new DataOutputStream(new BufferedOutputStream(out));d.writeInt(MAGIC);d.writeInt(N);d.writeInt(PROFILES);
  for(int i=0;i<PROFILES;i++)for(short v:table(profile(i)))d.writeShort(v);
  d.flush();
 }
 public synchronized void load(InputStream in)throws IOException{
  DataInputStream d=new DataInputStream(new BufferedInputStream(in));
  if(d.readInt()!=MAGIC||d.readInt()!=N||d.readInt()!=PROFILES)throw new IOException("Invalid tablebase format");
  short[][] loaded=new short[PROFILES][N];for(short[] row:loaded)for(int i=0;i<N;i++)row[i]=d.readShort();
  if(d.read()!=-1)throw new IOException("Unexpected tablebase data");
  for(int i=0;i<PROFILES;i++)distances[i]=loaded[i];
 }
 public static void main(String[] args)throws Exception{
  SurgeryTablebase t=new SurgeryTablebase();
  int finite=0,checked=0;
  for(int pi=0;pi<PROFILES;pi++){
   Profile p=profile(pi);short[] row=t.table(p);
   for(int i=0;i<N;i++){
    State x=decode(i);int v=row[i]&0xffff;
    if(x.goal()){if(v!=0)throw new AssertionError("goal");}
    else{
     int best=INF;for(Edge e:edges(p,x)){int dest=t.value(p,e.next);if(dest<INF)best=Math.min(best,e.cost+dest);}
     if(v!=best)throw new AssertionError("Bellman consistency "+p+" "+x+" "+v+" "+best);
    }
    checked++;if(v<INF)finite++;
   }
  }
  System.out.println("Tablebase: "+checked+" entries, "+finite+" finite routes; exhaustive Bellman check passed");
  if(args.length>0)try(OutputStream out=new FileOutputStream(args[0])){t.write(out);}
 }
}