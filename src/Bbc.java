package tv.local.ukview;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;


final class Bbc {
 static final String SITE="https://www.bbc.co.uk/iplayer/";
 static class Item {
  String id,name,sub,info,img,kind;
  Item(String id,String name,String sub,String info,String img,String kind){
   this.id=id;this.name=name;this.sub=sub;this.info=info;this.img=img;this.kind=kind;
  }
  boolean live(){return kind.equals("live");}
  boolean series(){return kind.equals("browse")||kind.equals("az")||kind.equals("season")|| kind.equals("programme")||kind.equals("group");}
  JSONArray data(){return new JSONArray().put(id).put(name).put(sub).put(info).put(img).put(kind);}
  static Item from(JSONArray a){return new Item(a.optString(0),a.optString(1),a.optString(2),a.optString(3),a.optString(4),a.optString(5));}
 }
 static final ArrayList<Item> channels=new ArrayList<>();
 static {
  String[] ids={"bbc_one_hd","bbc_two_england","bbc_news24","bbc_three_hd","bbc_four_hd","cbbc_hd","cbeebies_hd","bbc_parliament","bbc_alba","bbc_scotland"};
  String[] titles={"BBC One","BBC Two","BBC News","BBC Three","BBC Four","CBBC","CBeebies","BBC Parliament","BBC Alba","BBC Scotland"};
  String[] tag={"综合 · 剧集与娱乐","纪录片 · 人文与科学","新闻 · 国际时事","青春 · 喜剧与娱乐","文化 · 音乐与艺术","儿童节目","学龄前节目","议会与政治","苏格兰盖尔语","苏格兰频道"};
  for(int i=0;i<ids.length;i++)channels.add(new Item(ids[i],titles[i],tag[i],"播放时按上下键切台，按确定键设置字幕和画质。","","live"));
 }
 static String value(JSONObject o,String...keys){
  if(o!=null)for(String k:keys){Object v=o.opt(k);if(v instanceof String&&!v.equals(""))return (String)v;
   if(v instanceof JSONObject){String t=value((JSONObject)v,"default","small","medium","editorial","large","text");if(!t.isEmpty())return t;}}
  return "";
 }
 static byte[] read(InputStream in,int limit)throws IOException{
  try(InputStream stream=in;ByteArrayOutputStream b=new ByteArrayOutputStream()){
   byte[] block=new byte[16384];int n;while((n=stream.read(block))!=-1){if(b.size()+n>limit)throw new IOException("Size");b.write(block,0,n);}return b.toByteArray();
  }
 }
 static byte[] get(String url)throws Exception{
  URL u=new URL(url); if(!u.getProtocol().equals("https"))throw new IOException("HTTPS");
  HttpURLConnection c=(HttpURLConnection)u.openConnection();
  c.setConnectTimeout(6500);c.setReadTimeout(12500);c.setRequestProperty("User-Agent","UKView/1.0 Android TV");
  try{int status=c.getResponseCode();if(status!=200)throw new IOException("HTTP "+status);
   return read(c.getInputStream(),5000000);
  }finally{c.disconnect();}
 }
 static JSONObject page(String suffix)throws Exception{
  String s=new String(get(SITE+suffix),"UTF-8");
  return parse(s);
 }
 static JSONObject parse(String s)throws Exception{
  int start=s.indexOf("window.__INITIAL_DATA__=");
  if(start>=0){
   Object data=new JSONTokener(s.substring(start+"window.__INITIAL_DATA__=".length())).nextValue();
   return data instanceof JSONObject?(JSONObject)data:new JSONObject((String)data);
  }
  int i=s.indexOf("window.__IPLAYER_REDUX_STATE__");
  if(i>=0)i=s.indexOf('{',i);
  else{ i=s.indexOf("window.mediatorDefer=page(");if(i>=0)i=s.indexOf('{',i);}
  if(i<0)throw new IOException("页面未返回节目数据");
  JSONObject d=new JSONObject(new JSONTokener(s.substring(i)));
  for(String k:new String[]{"appStoreState","initialState"})if(d.has(k))return d.getJSONObject(k);
  return d;
 }
 static ArrayList<Item> items(String path)throws Exception{
  return entries(page(path).getJSONObject("entities"));
 }
 static ArrayList<Item> entries(JSONObject e)throws Exception{
  JSONArray a=e.optJSONArray("elements");if(a==null)a=e.optJSONArray("entities");if(a==null)a=e.optJSONArray("results");
  ArrayList<Item> list=new ArrayList<>();if(a==null)return list;
  for(int i=0;i<a.length();i++){
   JSONObject x=a.optJSONObject(i);if(x==null)continue;
   if(x.optJSONObject("episode")!=null)x=x.getJSONObject("episode");
   String id=value(x,"id"),name=value(x,"title"),type=value(x,"type");
   if(!id.matches("[0-9a-zA-Z_-]+")||name.isEmpty())continue;
   JSONObject img=x.optJSONObject("images");if(img==null)img=x.optJSONObject("image");
   String pic=value(img,"standard","default","promotional");
   if(!pic.startsWith("https://ichef.bbci.co.uk/"))pic="";
   String sub=value(x,"subtitle","editorial_subtitle");
   if(type.equals("programme"))sub="系列节目  ·  查看分集";
   list.add(new Item(id,name,sub,value(x,"synopses","synopsis"),pic,type.isEmpty()?"episode":type));
  }
  return list;
 }
 static class Stream {
  List<String> urls=new ArrayList<>();String sub="",liveText="";long time=System.currentTimeMillis();
 }
 static final Map<String,Stream> hot=new ConcurrentHashMap<>();
 static Stream resolve(Item x)throws Exception{
  Stream cached=hot.get(x.id);if(cached!=null&&System.currentTimeMillis()-cached.time<90000)return cached;
  String vid=x.id;
  if(!x.live()){
   JSONArray a=page("episode/"+x.id).optJSONArray("versions");vid="";
   for(int i=0;a!=null&&i<a.length();i++){
    JSONObject v=a.getJSONObject(i);String k=value(v,"kind");
    if(k.equals("audio-described")||k.equals("signed"))continue;
    vid=value(v,"id");if(k.equals("original"))break;
   }
   if(!vid.matches("[a-zA-Z0-9_-]+"))throw new IOException("未找到可用版本");
  }
  JSONObject doc=new JSONObject(new String(get("https://open.live.bbc.co.uk/mediaselector/6/select/version/2.0/mediaset/pc/vpid/"+vid+"/format/json/cors/1"),"UTF-8"));
  JSONArray media=doc.optJSONArray("media"); Stream s=new Stream();
  for(int i=0;media!=null&&i<media.length();i++){
   JSONObject m=media.getJSONObject(i);String kind=value(m,"kind");JSONArray links=m.optJSONArray("connection");
   for(int j=0;links!=null&&j<links.length();j++){
    JSONObject link=links.getJSONObject(j);String u=value(link,"href"),fmt=value(link,"transferFormat");
    if(!u.startsWith("https://"))continue;
    if(kind.startsWith("video")&&fmt.equals("dash")&&!s.urls.contains(u))s.urls.add(u);
    if(kind.startsWith("captions")&&fmt.equals("dash")&&u.contains("$Number$")&&s.liveText.isEmpty())s.liveText=u;
    if(kind.startsWith("captions")&&fmt.equals("plain")&&s.sub.isEmpty())s.sub=u;
   }
  }
  if(s.urls.isEmpty())throw new IOException("BBC 未提供可播放的视频流");
  hot.put(x.id,s);return s;
 }
}
