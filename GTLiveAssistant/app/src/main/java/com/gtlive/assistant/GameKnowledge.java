package com.gtlive.assistant;
import java.util.*;
/** Growtopia game data. Source: https://growtopiawiki.com/w/Guide:Surgery
 * Exact stochastic server transitions are not public. Opening clues are qualitative.
 */
public final class GameKnowledge {
 public record Tool(String name,String requires,String effect,String failure,String waste,int units){}
 public static final List<Tool> TOOLS=List.of(
  new Tool("Defibrillator","heart stopped","restart heart","shock fails","heart running",1),
  new Tool("Sponge","visibility reduced","restore visibility","no improvement","visibility already clear",1),
  new Tool("Anesthetic","awake or waking; avoid near coma","extend sleep; 9 normal / 4 hyperactive","visibility can worsen","excess sedation",1),
  new Tool("Stitches","incision or bleeding","close one incision; reduce bleeding; last incision stops bleeding","no improvement","no incision and no bleeding",1),
  new Tool("Scalpel","asleep; outstanding depth or bone access","add one incision; increase bleeding","may add incision with extra bleeding","unneeded incision; awake is fatal",1),
  new Tool("Ultrasound","non-flu diagnosis not yet confirmed","reveal diagnosis, bones and modifier","scan misses","already diagnosed or flu/nose job",1),
  new Tool("Antiseptic","site not clean","improve cleanliness","no improvement","site clean",1),
  new Tool("Fix it","unlocked unresolved objective","resolve main diagnosis; can remain unlocked after closure except tough skin","objective remains","already fixed",0),
  new Tool("Lab Kit","lab not completed; fever or flu suspected","identify flu and unlock antibiotics","no progress","already completed",1),
  new Tool("Antibiotics","lab completed; fever or flu","reduce infection and temperature","may not improve","normal stable temperature without flu",1),
  new Tool("Transfusion","pulse below strong","restore blood supply","no improvement","strong pulse",1),
  new Tool("Splint","diagnosed; broken bone; tough skin gate","remove one broken bone","may not improve","no broken bones",1),
  new Tool("Pins","diagnosed; open incision; shattered bone","shattered -1; broken +1","may worsen bleeding; ecto-bones may add shatters","no shattered bones",1),
  new Tool("Clamp","open incision and bleeding; tough skin gate","reduce bleeding without closing","no improvement","not bleeding",1),
  new Tool("Love Mallet","love struck","remove seasonal modifier","no improvement","not love struck",1)
 );
 public record Modifier(String name,String effect){}
 public static final List<Modifier> MODIFIERS=List.of(
  new Modifier("Tough skin","Maintain two incisions for locked repair actions; do not close below required access early."),
  new Modifier("Hyperactive","Shorter sleep and waking window; re-evaluate after each move."),
  new Modifier("Hemophiliac","More blood loss per turn; preserve reserve."),
  new Modifier("Antibiotic resistance","Smaller temperature reduction; re-evaluate trend."),
  new Modifier("Absolutely filthy","Cleanliness degrades faster; preparation may be inefficient."),
  new Modifier("Love struck","Seasonal progressive sleep; mallet removes condition.")
 );
 public record Case(String name,int depth,boolean fix,boolean flu,int broken,int shattered,String clues,String special,String[] aliases){}
 static Case c(String name,int depth,boolean fix,boolean flu,int b,int s,String clues,String special,String... aliases){return new Case(name,depth,fix,flu,b,s,clues,special,aliases);}
 public static final List<Case> CASES=List.of(
  c("Broken Arm",0,false,false,1,0,"slow bleeding","bone only","broke his arm","broke her arm","broke their arm"),
  c("Broken Leg",1,false,false,1,1,"slow bleeding","bone only","broke his leg","broke her leg","broke their leg"),
  c("Bird Flu",0,false,true,0,0,"medium rising fever; poor sight","lab then infection"),
  c("Turtle Flu",0,false,true,0,0,"slight fast fever; poor sight","lab then infection"),
  c("Monkey Flu",0,false,true,0,0,"high fast fever","lab then infection"),
  c("Nose Job",1,false,false,0,0,"clean; explicit cosmetic objective","no scan","self-esteem issues"),
  c("Lung Tumor",1,true,false,0,0,"clean","","lung tumour"),
  c("Heart Attack",2,true,false,0,0,"clean",""),
  c("Brain Tumor",5,true,false,0,0,"clean","","brain tumour"),
  c("Liver Infection",2,true,false,0,0,"medium fever; dirty",""),
  c("Kidney Failure",1,true,false,0,0,"slight fever; dirty",""),
  c("Appendicitis",3,true,false,0,0,"slight fast fever; unsanitary","","appendix"),
  c("Swallowed a World Lock",2,true,false,0,0,"slight fast fever; dirty; poor sight","cuts worsen cleanliness and sight","swallowed world lock"),
  c("Damaged Spine",3,true,false,0,0,"near-fever stable temperature","","herniated disc","spine is damaged","you repaired the disc","you repaired the disk"),
  c("Broken Everything",2,false,false,0,4,"slow bleeding; dirty; poor sight","two-incision bone objective; use Fix it if actually shown","run over by a truck","run over by truck","hit by a truck","ran over by a truck","ran over a truck"),
  c("Serious Head Injury",1,true,false,0,0,"weak pulse; rapid bleeding; dirty; poor sight",""),
  c("Serious Trauma",2,true,false,2,1,"bleeding; dirty; poor sight","bone objective","punctured lung"),
  c("Massive Trauma",3,true,false,3,2,"steady pulse; rapid bleeding; dirty; poor sight","bone objective"),
  c("Torn Punching Muscle",1,true,false,0,0,"clean","","torn punching muscles"),
  c("Gem Cuts",2,true,false,0,0,"slow bleeding",""),
  c("Broken Heart",2,true,false,0,2,"high fast fever","frequent heart stops"),
  c("Grumbleteeth",1,true,false,0,1,"medium slow fever; poor sight",""),
  c("Chicken Feet",2,true,false,0,2,"slight fast fever; dirty",""),
  c("Chaos Infection",3,true,false,-1,0,"bleeding; high fast fever; poor sight","random state changes; vicious increases frequency"),
  c("Lupus",3,true,false,-1,-1,"weak pulse; near-fever; fast rise; slow bleeding","howling adds incisions; vicious changes bone pattern"),
  c("Brainworms",2,true,false,0,1,"bleeding; medium fever; poor sight","worms can reopen objective; vicious increases escape"),
  c("Moldy Guts",2,true,false,0,1,"medium fever; dirty; poor sight","burst blocks visibility; vicious persistent fever"),
  c("Ecto-Bones",0,true,false,6,2,"poor sight","fix unlocks on scan; pins can add shatters; vicious worsens","ecto bones"),
  c("Fatty-Liver",3,true,false,0,0,"medium fast fever","heart stops while asleep; vicious resistance","fatty liver")
 );
 public static Case identify(String text){
  if(text.contains("not been diagnosed")||text.contains("undiagnosed")||text.contains("diagnosis: unknown"))return null;
  // Prefer the more specific named diagnosis.
  Case best=null;int len=0;
  for(Case c:CASES){String n=c.name.toLowerCase(Locale.ROOT);if(text.contains(n)&&n.length()>len){best=c;len=n.length();}
   for(String a:c.aliases)if(text.contains(a)&&a.length()>len){best=c;len=a.length();}}
  return best;
 }
 public static String route(Case c,boolean tough){
  if(c.flu)return "Lab Kit > Antibiotics until complete";
  int access=tough?2:1;
  int d=Math.max(c.depth,c.shattered>0?access:0);
  if(tough&&(c.fix||c.broken!=0))d=Math.max(d,2);
  List<String> p=new ArrayList<>();
  if(c.clues.contains("bleeding"))p.add("Stop active bleeding if needed");
  if(c.clues.contains("fever")&&!c.clues.contains("stable"))p.add("Lab Kit / Antibiotics if heat requires");
  if(!c.name.equals("Nose Job"))p.add("Ultrasound");
  if(d>0){p.add("Anesthetic");p.add("Scalpel x"+d);}
  if(c.shattered>0)p.add("Pins x"+c.shattered);
  if(c.fix)p.add("Fix it");
  if(tough&&c.broken+c.shattered>0)p.add("Splint x"+(c.broken+c.shattered));
  if(d>0)p.add("Stitches x"+d);
  if(!tough&&c.broken+c.shattered>0)p.add("Splint x"+(c.broken+c.shattered));
  return String.join(" > ",p);
 }
 public static void main(String[]args){
  if(CASES.size()!=29||TOOLS.size()!=15)throw new AssertionError("Database coverage");
  for(Case c:CASES)if(identify(c.name.toLowerCase(Locale.ROOT))!=c||route(c,false).isEmpty())throw new AssertionError(c.name);
  System.out.println("29 diagnosis and 15 action records validated");
 }
}