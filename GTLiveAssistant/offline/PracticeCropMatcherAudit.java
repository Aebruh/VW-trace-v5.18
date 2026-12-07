import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.Random;
import java.util.List;

/** Synthetic smoke test for the offline classifier; not a game screenshot test. */
public final class PracticeCropMatcherAudit {
 static final String[] LABELS={"Awake","Coming to","Unconscious","Near coma","Heart stopped","Strong","Steady","Weak","Extremely weak","0","1","2","3","4","5"};
 static BufferedImage draw(String label,int size,int dx,int dy,int tone,long seed,boolean noise){
  BufferedImage im=new BufferedImage(220,56,BufferedImage.TYPE_INT_RGB);
  Graphics2D g=im.createGraphics();
  g.setColor(new Color(25,45,70));g.fillRect(0,0,220,56);
  g.setFont(new Font(Font.MONOSPACED,Font.BOLD,size));
  g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
  g.setColor(new Color(tone,tone,tone));g.drawString(label,8+dx,35+dy);g.dispose();
  if(noise){Random r=new Random(seed);for(int i=0;i<25;i++){
    int x=r.nextInt(220),y=r.nextInt(56);
    int p=im.getRGB(x,y);int b=(p&255);if(b<100)im.setRGB(x,y,new Color(90,100,110).getRGB());
  }}
  return im;
 }
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 public static void main(String[]args){
  PracticeCropMatcher m=new PracticeCropMatcher();
  for(String l:LABELS)for(int size:List.of(18,20,22))m.add(l,draw(l,size,0,0,245,0,false));
  int correct=0,wrong=0,abstained=0,unknownAccepted=0;
  long time=0;
  for(String label:LABELS)for(int i=0;i<30;i++){
   var img=draw(label,18+i%5,i%7-3,i%3-1,200+i%50,i,true);
   long a=System.nanoTime();var result=m.classify(img,.20,.06);time+=System.nanoTime()-a;
   if(!result.accepted())abstained++;else if(result.label().equals(label))correct++;else wrong++;
  }
  for(String label:List.of("","garbage","999","Unknown","!@#","12.5")){
   if(m.classify(draw(label,20,0,0,240,0,false),.20,.06).accepted())unknownAccepted++;
  }
  System.out.printf(java.util.Locale.ROOT,"Synthetic offline crop audit: %d correct, %d wrong, %d abstained, %d unknown accepted; mean %.3f ms per crop. Not a real-game or phone benchmark.%n",correct,wrong,abstained,unknownAccepted,time/1e6/(LABELS.length*30));
  check(wrong==0,"accepted wrong synthetic label");
  check(unknownAccepted==0,"accepted out-of-vocabulary synthetic crop");
  check(correct>=LABELS.length*30*.8,"synthetic coverage below 80%");
 }
}
