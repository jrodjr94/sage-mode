package com.sagemode;
import java.io.*; import java.lang.reflect.*; import java.util.*; import java.util.zip.*;
public class QuestionTest {
  static String s; static int i;
  static void ws(){while(Character.isWhitespace(s.charAt(i)))i++;}
  static Object val(){ws();char c=s.charAt(i);
    if(c=='{'){i++;Map<String,Object> m=new LinkedHashMap<>();ws();if(s.charAt(i)=='}'){i++;return m;}
      while(true){ws();String k=str();ws();i++;m.put(k,val());ws();if(s.charAt(i++)=='}')return m;}}
    if(c=='['){i++;List<Object> l=new ArrayList<>();ws();if(s.charAt(i)==']'){i++;return l;}
      while(true){l.add(val());ws();if(s.charAt(i++)==']')return l;}}
    if(c=='"')return str();
    if(s.startsWith("true",i)){i+=4;return true;} if(s.startsWith("false",i)){i+=5;return false;} if(s.startsWith("null",i)){i+=4;return null;}
    int j=i;while("+-.eE0123456789".indexOf(s.charAt(i))>=0)i++;return Double.valueOf(s.substring(j,i));}
  static String str(){StringBuilder b=new StringBuilder();i++;while(true){char c=s.charAt(i++);if(c=='"')return b.toString();
    if(c=='\\'){c=s.charAt(i++);switch(c){case 'n':b.append('\n');break;case 't':b.append('\t');break;case 'r':break;case 'b':break;case 'f':break;case 'u':b.append((char)Integer.parseInt(s.substring(i,i+4),16));i+=4;break;default:b.append(c);}}else b.append(c);}}
  static Object to(Object v,Type t)throws Exception{ if(v==null)return null;
    if(t instanceof ParameterizedType){Type[] a=((ParameterizedType)t).getActualTypeArguments();
      if(v instanceof List){List<Object> o=new ArrayList<>();for(Object x:(List<?>)v)o.add(to(x,a[0]));return o;}
      Map<String,Object> o=new LinkedHashMap<>();for(Map.Entry<?,?> x:((Map<?,?>)v).entrySet())o.put((String)x.getKey(),to(x.getValue(),a[1]));return o;}
    Class<?> c=(Class<?>)t; if(c==Object.class||c==String.class||c==boolean.class)return v;
    if(c==double.class)return v; if(c==int.class||c==Integer.class)return ((Double)v).intValue();
    if(c==int[].class){List<?> l=(List<?>)v;int[] r=new int[l.size()];for(int q=0;q<r.length;q++)r[q]=((Double)l.get(q)).intValue();return r;}
    Constructor<?> k=c.getDeclaredConstructor();k.setAccessible(true);Object o=k.newInstance();
    for(Map.Entry<?,?> x:((Map<?,?>)v).entrySet())try{Field f=c.getDeclaredField((String)x.getKey());f.setAccessible(true);f.set(o,to(x.getValue(),f.getGenericType()));}catch(NoSuchFieldException e){}
    return o;}
  public static void main(String[] a)throws Exception{
    s=new String(new GZIPInputStream(new FileInputStream(System.getProperty("kf","src/main/resources/com/sagemode/knowledge.json.gz"))).readAllBytes(),"UTF-8");
    SageKnowledge k=new SageKnowledge((SageKnowledge.Data)to(val(),SageKnowledge.Data.class));
    Map<String,Long> price=new HashMap<>(); // rough, made-up-but-plausible prices: for exercising the code only
    String[] pp={"big bones=290","bones=90","limpwurt root=200","coal=150","iron ore=100","law rune=120","nature rune=110","fire rune=5","cosmic rune=110","chaos rune=50","death rune=110","body rune=5","uncut sapphire=250","uncut emerald=450","uncut ruby=900","uncut diamond=2000","raw lobster=150","lobster=170","raw swordfish=250","swordfish=270","raw tuna=70","tuna=90","runite ore=11000","adamantite ore=900","mithril ore=140","gold ore=80","gold bar=90","iron bar=130","steel bar=450","yew logs=250","maple logs=20","willow logs=10","cowhide=130","leather=170","wine of zamorak=900","rune med helm=11000","body talisman=1200","giant key=20000","barronite shards=0","trout=15","salmon=30","raw trout=20","raw salmon=35","rune scimitar=15000","strength potion(4)=250","feather=3","clay=100","soft clay=130","copper ore=50","tin ore=60","rune essence=4","pure essence=2","steel arrow=8","mithril arrow=10","adamant arrow=40","rune arrow=60","anchovy pizza=700","pizza base=150","tomato=80","cheese=80","ball of wool=100","amulet of strength=1100","rune platebody=38000","rune platelegs=37000","rune full helm=20000","rune kiteshield=30000","rune chainbody=29000","rune 2h sword=37000","rune longsword=18000","rune battleaxe=24000","adamant platebody=9800","adamant scimitar=1400","anchovies=30","plain pizza=300","uncooked pizza=200","leather boots=50","maple shortbow=100","staff of fire=900","yew shortbow=300","runite bar=11500","cake=100","steel platebody=1100","mithril platebody=3000","leather gloves=40","ruby amulet=1000"};
    for(String x:pp){String[] y=x.split("=");price.put(y[0],Long.parseLong(y[1]));}
    boolean mem=Boolean.getBoolean("mem"); Set<String> done=new HashSet<>(Arrays.asList(System.getProperty("done","").split(";")));
    Map<String,Integer> lv=new HashMap<>(Map.of("Attack",51,"Strength",49,"Defence",50,"Hitpoints",47,"Prayer",49,"Ranged",38,"Magic",68,"Mining",53,"Fishing",58,"Woodcutting",53));
    String[] ex="Cooking=37,Smithing=57,Crafting=61,Firemaking=33,Runecraft=59,Agility=57,Herblore=55,Thieving=47,Fletching=55,Slayer=37,Hunter=60,Farming=46,Construction=45,Sailing=1".split(",");for(String x:ex)lv.put(x.split("=")[0],Integer.valueOf(x.split("=")[1]));
    InvocationHandler h=(o,m,g)->{switch(m.getName()){
      case "level":return lv.getOrDefault(Character.toUpperCase(((String)g[0]).charAt(0))+((String)g[0]).substring(1).toLowerCase(),1);
      case "combatLevel":return 63;case "totalLevel":return 1166;case "questPoints":return 30;case "membersWorld":return mem;
      case "questDone":return k.byTitle((String)g[0])==null||!"quest".equals(k.byTitle((String)g[0]).k)?null:(Object)done.contains(g[0]);
      case "location":return new int[]{3210,3465,0};case "whereAmI":return "[near Varrock]";case "playerName":return "Tester";case "skillLevel":{Integer z=lv.get(Character.toUpperCase(((String)g[0]).charAt(0))+((String)g[0]).substring(1).toLowerCase());return z==null?null:"Your "+g[0]+" level is "+z+".";}case "xpNeeded":{int z=lv.getOrDefault(g[0],1);long cur=SageSkills.xpFor(z)+(SageSkills.xpFor(z+1)-SageSkills.xpFor(z))/3;return SageSkills.xpFor((Integer)g[1])-cur;}case "xpToLevel":return "[xp to level "+g[0]+" "+g[1]+"]";case "questReadiness":return "[readiness "+((SageKnowledge.Entry)g[0]).t+"]";case "price":return "[price "+g[0]+"]";case "doableQuests":return "[doable]";case "items":return g[0].equals("bank")?new HashMap<>(Map.of("Coins",54000,"Rune scimitar",1,"Lobster",40)):g[0].equals("inventory")?new HashMap<>(Map.of("Trout",5)):new HashMap<>();case "gear":return new SageChat.Gear(75,"your rune scimitar and rune armour");
      case "priceOf":return price.getOrDefault(((String)g[0]).toLowerCase(),k.byTitle((String)g[0])!=null&&"Yes".equals(k.byTitle((String)g[0]).field("tradeable"))?200L:-1L);case "itemsValue":return -1L;case "lowestSkill":return "Runecraft (level 1)";default:return null;}};
    SageChat c=new SageChat();c.setToolbox((SageChat.Toolbox)Proxy.newProxyInstance(QuestionTest.class.getClassLoader(),new Class<?>[]{SageChat.Toolbox.class},h));
    s=new String(new FileInputStream("src/main/resources/com/sagemode/skills.json").readAllBytes(),"UTF-8");i=0;c.setSkills((SageSkills.Sheet)to(val(),SageSkills.Sheet.class)); Map<String,List<String>> syn=new HashMap<>();c.setMeaning(new SageMeaning(LanguageModel.read(new GZIPInputStream(new FileInputStream("src/main/resources/com/sagemode/language.bin.gz")),syn)));
    if(a.length==1&&a[0].startsWith("@")){a=java.nio.file.Files.readAllLines(java.nio.file.Paths.get(a[0].substring(1))).toArray(new String[0]); } for(String q:a){if(System.getProperty("fresh")!=null)c.reset();long t0=System.nanoTime();SageChat.Reply r=c.respond(q,k,false);System.out.println("> "+q+"  ["+(System.nanoTime()-t0)/1000000+"ms]\n  "+(r.navigate!=null?"[NAVIGATE "+r.navigate.t+" "+Arrays.deepToString(r.navigate.p.toArray())+" en="+r.navigate.en+" hint="+r.navigate.hint+"]":r.text));}
  }}
