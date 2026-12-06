package com.gtlive.assistant;
import java.util.regex.*;
/** Narrow, field-local corrections. Never fabricate a missing value. */
public final class FieldRepair {
 static String normalize(String raw){
  String t=raw.replace('\u00a0',' ').replace('\u200b',' ').replace('：',':');
  t=t.replaceAll("(?i)\\bp[uü]l\\s*[s5][e3]\\b","Pulse")
     .replaceAll("(?i)\\b(?:stat\\s*[uü][s5]|sta\\s*tus|statu5)\\b","Status")
     .replaceAll("(?i)\\b(?:inc[i1l]s[i1l][o0]ns|incis\\s+ions|incisi\\s+ons|incision\\s+s|incis\\s*i\\s*ons)\\b","Incisions")
     .replaceAll("(?i)\\b(?:shatt\\s+ered|shat\\s+tered|shatlered|shaltered|shattercd|shatterecl)\\b","shattered")
     .replaceAll("(?i)\\b(?:br[o0]ken|bro\\s+ken)\\b","broken")
     .replaceAll("(?i)\\b(?:uncon\\s+scious|uncons\\s+cious|unconsious|unconsc[i1l][o0]us)\\b","Unconscious")
     .replaceAll("(?i)\\bcom[i1l]ng\\s+t[o0]\\b","Coming to")
     .replaceAll("(?i)\\b(?:str[o0]ng)\\b","Strong");
  // Restrict letter/digit repair to field values immediately next to known labels.
  Pattern fields=Pattern.compile("(?i)(\\b(?:temp(?:erature)?|incisions?)\\s*[:;\\-]?\\s*)([0-9OoIl|]{1,3}(?:[.,][0-9OoIl|]{1,3})?)(?=\\s|$)");
  Matcher m=fields.matcher(t);StringBuffer b=new StringBuffer();
  while(m.find())m.appendReplacement(b,Matcher.quoteReplacement(m.group(1)+digits(m.group(2))));m.appendTail(b);t=b.toString();
  m=Pattern.compile("(?i)(?<![a-z0-9])([0-9OoIl|]{1,2})(\\s*[,;:]?\\s*(?:broken|shattered)\\b)").matcher(t);b=new StringBuffer();
  while(m.find())m.appendReplacement(b,Matcher.quoteReplacement(digits(m.group(1))+" "+m.group(2).trim()));m.appendTail(b);
  return b.toString();
 }
 static String digits(String s){return s.replace('O','0').replace('o','0').replace('I','1').replace('l','1').replace('|','1');}
 public static void main(String[]args){
  String a=Engine.flat(normalize("Pu lse: Strong\nStatus: Awake\nTemp: IOI\nIncisi ons: O\nBones: 2 bro ken, l shatt ered"));
  if(!Engine.temp(a).equals("101")||!Engine.inc(a).equals("0")||!Engine.get(a,"(\\d+)\\s+shattered").equals("1"))throw new AssertionError(a);
  String b=Engine.flat(normalize("Temp: 98.84\nBones: 3 broken, 2 shattered\nStatus: Unconscious"));
  if(!Engine.temp(b).equals("98.84")||!Engine.status(b).equals("unconscious"))throw new AssertionError(b);
  if(!Engine.temp(normalize("Temp: unreadable")).isEmpty())throw new AssertionError("invented field");
  String c=Engine.flat(normalize("Bones: 0broken,4shattered"));if(!Engine.get(c,"(\\d+)\\s+shattered").equals("4"))throw new AssertionError(c);
  System.out.println("4 field repair assertions passed");
 }
}