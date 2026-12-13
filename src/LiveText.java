package tv.local.ukview;
import android.util.Xml;
import android.util.Log;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import androidx.media3.common.Timeline;
import androidx.media3.exoplayer.ExoPlayer;

// BBC's separate live TTML fragments use media timestamps relative to the DASH period.
final class LiveText {
 static class Line {long start,stop;String text;}
 final Map<Long,List<Line>> chunks=new ConcurrentHashMap<>();
 final String url; final long duration;
 final ExecutorService pool;
 final Set<Long> running=Collections.newSetFromMap(new ConcurrentHashMap<Long,Boolean>());
 volatile boolean stopped;long last=-1;int misses=0;
 LiveText(String template,ExecutorService pool){
  this.pool=pool;url=template;Matcher m=Pattern.compile("/t=([0-9]+)/").matcher(template);
  duration=m.find()?Math.max(500,Long.parseLong(m.group(1))):3840;
 }
 long ms(String stamp){
  if(stamp==null)return -1;
  String[] f=stamp.split(":");
  if(f.length!=3)return -1;
  return Long.parseLong(f[0])*3600000L+Long.parseLong(f[1])*60000L+Math.round(Double.parseDouble(f[2])*1000);
 }
 List<Line> parse(byte[] bytes)throws Exception{
  int pos=0;
  // Search inside the MP4 media data box. Header bytes may also contain '<'.
  while(pos+8<=bytes.length){
   int len=java.nio.ByteBuffer.wrap(bytes,pos,4).getInt();
   if(bytes[pos+4]=='m'&&bytes[pos+5]=='d'&&bytes[pos+6]=='a'&&bytes[pos+7]=='t'){
    pos+=8;break;
   }
   if(len<8||len>bytes.length-pos)return Collections.emptyList();
   pos+=len;
  }
  if(pos+4>bytes.length)return Collections.emptyList();
  XmlPullParser p=Xml.newPullParser();p.setInput(new ByteArrayInputStream(bytes,pos,bytes.length-pos),"UTF-8");
  ArrayList<Line> out=new ArrayList<>();StringBuilder words=new StringBuilder();Line line=null;
  for(int ev=p.next();ev!=1;ev=p.next()){
   if(ev==3&&"tt".equals(p.getName()))break;
   if(ev==2&&"p".equals(p.getName())){
    line=new Line();line.start=ms(p.getAttributeValue(null,"begin"));line.stop=ms(p.getAttributeValue(null,"end"));words.setLength(0);
   }else if(line!=null){
    if(ev==2&&"br".equals(p.getName()))words.append(' ');
    if(ev==4)words.append(p.getText());
    if(ev==3&&"p".equals(p.getName())){
     line.text=words.toString().replaceAll("\\s+"," ").trim();
     if(line.start>=0&&line.stop>line.start)out.add(line);line=null;
    }
   }
  }
  return out;
 }
 void load(long n){
  if(stopped||chunks.containsKey(n)||running.size()>=3||!running.add(n))return;
  pool.execute(()->{
   try{
    if(stopped)return;List<Line> lines=parse(Bbc.get(url.replace("$Number$",Long.toString(n))));
    if(!stopped)chunks.put(n,lines);
   }catch(Exception ex){if(!stopped){chunks.put(n,Collections.emptyList());Log.w("UKView","live caption fragment "+ex.getClass().getSimpleName());}}
   finally{running.remove(n);}
  });
 }
 String at(ExoPlayer player){
  Timeline t=player.getCurrentTimeline();if(t.isEmpty())return "";
  Timeline.Window w=t.getWindow(0,new Timeline.Window());
  long now=w.getPositionInFirstPeriodMs()+player.getCurrentPosition();
  long n=now/duration+1;
  if(n!=last){
   last=n;chunks.keySet().removeIf(k->k<n-1||k>n+4);
   if(chunks.containsKey(n)&&chunks.get(n).isEmpty())misses++;else misses=0;
  }
  load(n);load(n+1);load(n+2);
  List<Line> a=chunks.get(n);
  if(a!=null)for(Line line:a)if(now>=line.start&&now<line.stop)return line.text;
  return "";
 }
}
