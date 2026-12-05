package com.gtlive.assistant;
import java.util.Locale;import java.util.regex.*;
/** Game-only conservative text rules; no real-world medical use. */
public final class Engine {
 static String get(String t,String p){Matcher m=Pattern.compile(p).matcher(t);return m.find()?m.group(1):"";}
 public static String advise(String raw){String t=raw.toLowerCase(Locale.ROOT).replace('’','\'');
 String pulse=get(t,"pulse\\s*[:\\-]?\\s*(extremely weak|strong|steady|weak)");String status=get(t,"status\\s*[:\\-]?\\s*(heart\\s+stopped|near coma|coming to|unconscious|unconsious|awake)");String temp=get(t,"temp(?:erature)?\\s*[:\\-]?\\s*(\\d{2,3}(?:\\.\\d+)?)");String inc=get(t,"incisions?\\s*[:\\-]?\\s*(\\d+)");
 if(pulse.isEmpty()||status.isEmpty()||temp.isEmpty()||inc.isEmpty())return "Check screen / OCR";
 int n=Integer.parseInt(inc);double f=Double.parseDouble(temp);if(n>20||f<90||f>115)return "Check OCR values";
 if(t.contains("can't see what you are doing")||t.contains("cannot see what you are doing"))return "Sponge";
 if(status.matches("heart\\s+stopped"))return "Defibrillator";
 if(pulse.equals("extremely weak"))return "Transfusion";
 if(n>0&&(status.equals("awake")||status.equals("coming to")))return "Anesthetic";
 if(t.contains("losing blood quickly")||t.contains("losing blood very quickly"))return n>=2?"Clamp (check available)":"Stitches";
 if(t.contains("fever is climbing")||t.contains("fever is slowly rising")||f>100.4)return "Antibiotics / Lab Kit (if locked)";
 if(t.contains("hard to see your work"))return "Sponge";
 if(pulse.equals("weak"))return "Transfusion";
 if(t.contains("losing blood")&&n==0)return "Stitches";
 if(n==0&&(t.contains("operation site: unsanitary")||t.contains("operation site: unclean")||t.contains("operation site: not sanitized")))return "Antiseptic";
 if(t.contains("fix it!"))return "Fix it! (if enabled)";
 String shattered=get(t,"(\\d+)[ \t]+shattered");String broken=get(t,"(\\d+)[ \t]+broken");
 if(!shattered.isEmpty()&&Integer.parseInt(shattered)>0){if(n>0)return "Pins (if enabled)";return status.equals("awake")||status.equals("coming to")?"Anesthetic":"Scalpel (bone repair)";}
 if(t.contains("broken arm")||t.contains("broken leg")){if(n>0)return "Stitches";if(!broken.isEmpty()&&Integer.parseInt(broken)>0)return "Splint";}
 if(t.contains("diagnosis: unknown")||t.contains("diagnosis: undiagnosed"))return "Ultrasound / Lab Kit";
 return "Check diagnosis / available tools";
 }
}