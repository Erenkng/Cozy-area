import java.nio.file.*;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/**
 * Metin kurallarının referans uygulaması. Kotlin'e çevirirken davranışı koru.
 * Çalıştır: javac -encoding UTF-8 TextRules.java && java TextRules ../testler
 *
 * norm   : arama anahtarı (Türkçe i/ı, aksan, noktalama)
 * clean  : YouTube başlığındaki "(Official Video)" gibi ekleri atar, remix ve canlı gibi sözleri korur
 * split  : başlık + kanal adından sanatçı ve şarkı
 * vid    : metnin içinden YouTube video kimliği
 * list   : metnin içinden liste kimliği (yalnız YouTube linkiyse)
 */
public class TextRules {
 static String norm(String s){s=s.replace('İ','i').replace('I','ı').toLowerCase(Locale.ROOT);
  s=Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{Mn}+","");return s.replace('ı','i').replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
 static int F=Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE;
 static Pattern KEEP=Pattern.compile("remix|live|canlı|akustik|acoustic|cover|sped up|slowed|feat|ft\\.|demo|versiyon|version|edit|remaster(?!ed in 4k)",F);
 static Pattern[] R={
 Pattern.compile("\\s*[\\(\\[]\\s*(?:the\\s+)?(?:official|offical|resmi)?\\s*(?:music|lyrics?|audio|video|klip|clip|visualizer|performance)*\\s*(?:official|video|audio|klip|clip|lyrics?|visualizer|şarkı sözleri|sözleri)\\s*(?:video|klip|clip|hd|4k)?\\s*[\\)\\]]",F),
 Pattern.compile("\\s*[\\(\\[]\\s*(?:hd|hq|4k|1080p|60\\s?fps|remastered in 4k)\\s*[\\)\\]]",F),
 Pattern.compile("\\s*[\\|•]\\s*(?:official|resmi|lyrics?|şarkı sözleri|sözleri).*$",F),
 Pattern.compile("^[\\s\"“”']+|[\\s\"“”']+$",F),Pattern.compile("\\s{2,}",F)};
 static String clean(String t){for(int i=0;i<R.length;i++){Matcher m=R[i].matcher(t);StringBuilder b=new StringBuilder();int p=0;while(m.find()){b.append(t,p,m.start());b.append(KEEP.matcher(m.group()).find()?m.group():(i==4?" ":""));p=m.end();}b.append(t.substring(p));t=b.toString();}return t.trim();}
 static String[] split(String t,String ch){t=clean(t);String c=Pattern.compile("\\s*-\\s*Topic$|VEVO$|\\s+(?:Official|Resmi)$",F).matcher(ch).replaceAll("").trim();
  String[] m=t.split("\\s+[-–—]\\s+",2);if(m.length==2){String a=m[0].trim(),b=m[1].replaceAll("^[ \"“”]+|[ \"“”]+$","");return norm(b).equals(norm(c))?new String[]{b,a}:new String[]{a,b};}return new String[]{c,t};}
 static String vid(String s){Matcher m=Pattern.compile("(?:youtu\\.be/|youtube\\.com/(?:watch\\?(?:[^\\s#]*&)?v=|shorts/|embed/|live/)|music\\.youtube\\.com/watch\\?(?:[^\\s#]*&)?v=)([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])").matcher(s);return m.find()?m.group(1):null;}
 static String list(String s){if(!Pattern.compile("(?:youtube\\.com|youtu\\.be)/").matcher(s).find())return null;Matcher m=Pattern.compile("[?&]list=([A-Za-z0-9_-]{13,})").matcher(s);return m.find()?m.group(1):null;}
 static List<String[]> rows(Path p) throws Exception {
  List<String[]> out=new ArrayList<>();List<String> l=Files.readAllLines(p);
  for(int i=1;i<l.size();i++)out.add(l.get(i).split("\t",-1));return out;}
 static int bad=0,n=0;
 static void eq(String a,String b,String in){n++;if(!Objects.equals(a==null?"":a,b)){bad++;System.out.println("KALDI "+in+" => "+a+" beklenen "+b);}}
 public static void main(String[] x) throws Exception {
  Path d=Path.of(x[0]);
  for(String[] c:rows(d.resolve("baslik.tsv"))){String[] r=split(c[0],c[1]);eq(r[0],c[2],c[0]);eq(r[1],c[3],c[0]);}
  for(String[] c:rows(d.resolve("arama.tsv")))eq(norm(c[0]),c[1],c[0]);
  for(String[] c:rows(d.resolve("link.tsv"))){eq(vid(c[0]),c[1],c[0]);eq(list(c[0]),c[2],c[0]);}
  System.out.println(n+" kontrol, "+bad+" kaldı");
 }
}
