package tv.local.ukview;
import java.util.*;
import org.json.*;
import static tv.local.ukview.Bbc.*;

final class Catalog {
 static final String[] categories={"drama-and-soaps 剧集","films 电影","documentaries 纪录片","comedy 喜剧","science-and-nature 科学与自然","sport 体育","news 新闻","entertainment 娱乐","history 历史","music 音乐","food 美食","lifestyle 生活","arts 艺术","archive 经典回顾","cbbc 儿童","cbeebies 幼儿","scotland 苏格兰","wales 威尔士","northern-ireland 北爱尔兰"};
 static final String alphabet="abcdefghijklmnopqrstuvwxyz";
 static class Rows extends LinkedHashMap<String,ArrayList<Item>> {
  void row(String title,ArrayList<Item> data){
   if(data.isEmpty())return;
   if(title.isEmpty())title="精选推荐";
   String key=title;int i=1;
   while(containsKey(key))key=title+" · "+(++i);
   put(key,data);
  }
  void split(String title,ArrayList<Item> data,int width){
   for(int i=0;i<data.size();i+=width){
    int end=Math.min(i+width,data.size());
    row(title+(data.size()>width?"    "+(i+1)+"–"+end+" / "+data.size():""),new ArrayList<>(data.subList(i,end)));
   }
  }
 }
 static volatile Map<String,Integer> counts=Collections.emptyMap();
 static void countLetters(JSONObject page){
  JSONObject letters=page.optJSONObject("programmes");if(letters==null)return;
  Map<String,Integer> next=new HashMap<>();
  for(Iterator<String> it=letters.keys();it.hasNext();){
   String k=it.next();JSONObject group=letters.optJSONObject(k);
   if(group!=null&&group.has("count"))next.put(k,group.optInt("count"));
  }
  if(!next.isEmpty())counts=next;
 }
 static Rows directory(boolean az){
  Rows rows=new Rows();ArrayList<Item> all=new ArrayList<>();
  if(az){
   for(int i=0;i<=26;i++){
    String letter=i==26?"0-9":alphabet.substring(i,i+1);
    Integer count=counts.get(letter);
    all.add(new Item(letter,letter.toUpperCase(Locale.ROOT),"BBC iPlayer  ·  A–Z"+(count==null?"":"    "+count+" 个节目"),"按英文标题首字母浏览，数字开头的节目在 0-9。","","az"));
   }
  }else for(String entry:categories){
   String[] p=entry.split(" ",2);
   all.add(new Item(p[0],p[1],p[0].replace('-',' ').toUpperCase(Locale.ROOT),"浏览 BBC 编辑精选专题，更多节目可从 A–Z 查找。","","browse"));
  }
  rows.split(az?"节目索引":"节目分类",all,az?9:5);
  return rows;
 }
 static void links(JSONArray links,Map<String,Item> out){
  for(int i=0;links!=null&&i<links.length();i++){
   JSONObject x=links.optJSONObject(i);if(x==null)continue;
   if(x.optJSONObject("props")!=null)x=x.optJSONObject("props");
   String[] parts=value(x,"href","url").split("[/?#]");
   if(parts.length<4||!parts[1].equals("iplayer")||!parts[3].matches("[a-zA-Z0-9_-]+"))continue;
   String kind=parts[2].equals("episodes")?"programme":parts[2];
   if(!Arrays.asList("episode","programme","group").contains(kind))continue;
   String name=value(x,"headline","title"),pic=value(x,"imageTemplate");
   if(name.isEmpty())continue;
   if(pic.isEmpty())pic=value(x.optJSONObject("image"),"src");
   if(!pic.startsWith("https://ichef.bbci.co.uk/"))pic="";
   out.put(parts[3],new Item(parts[3],name,kind.equals("episode")?"单集点播":"系列节目",value(x,"synopsis","summary","description"),pic,kind));
  }
 }
 static Rows sections(JSONObject d)throws Exception{
  Rows rows=new Rows();JSONArray bundles=d.optJSONArray("bundles");
  for(int i=0;bundles!=null&&i<bundles.length();i++){
   JSONObject b=bundles.getJSONObject(i);
   ArrayList<Item> a=entries(b);
   a.removeIf(it->!it.kind.equals("episode")&&!it.series());
   rows.row(value(b,"title"),a);
  }
  JSONObject data=d.optJSONObject("data");
  if(data!=null)for(Iterator<String> keys=data.keys();keys.hasNext();){
   JSONObject block=data.optJSONObject(keys.next());if(block==null)continue;
   JSONObject v=block.optJSONObject("data");if(v==null)continue;
   Map<String,Item> cards=new LinkedHashMap<>();links(v.optJSONArray("promos"),cards);
   rows.row(value(v,"title"),new ArrayList<>(cards.values()));
  }
  return rows;
 }
 interface Loader {JSONObject load(String path)throws Exception;}
 static Rows search(String query,Loader loader)throws Exception{
  String q=query.toLowerCase(Locale.ROOT).trim();
  Rows rows=new Rows();if(q.isEmpty())return rows;
  LinkedHashMap<String,Item> matches=new LinkedHashMap<>();
  Exception failed=null;
  try{
   JSONObject d=loader.load("search?q="+java.net.URLEncoder.encode(query,"UTF-8"));
   for(Item it:entries(d.getJSONObject("entities")))matches.put(it.id,it);
  }catch(Exception e){failed=e;}
  String first=q.substring(0,1);
  if(first.matches("[0-9]"))first="0-9";
  if(first.matches("[a-z]|0-9"))try{
   Item letter=new Item(first,first,"","","","az");
   for(List<Item> line:open(letter,loader).values())for(Item it:line)
    if(it.name.toLowerCase(Locale.ROOT).contains(q))matches.putIfAbsent(it.id,it);
  }catch(Exception secondary){if(failed!=null)throw failed;}
  else if(failed!=null)throw failed;
  rows.row(query,new ArrayList<>(matches.values()));
  return rows;
 }
 static Rows open(Item item,Loader loader)throws Exception{
  if(item.kind.equals("browse"))return sections(loader.load("browse/"+item.id));
  boolean az=item.kind.equals("az");
  if(az&&Integer.valueOf(0).equals(counts.get(item.id)))return new Rows();
  String path=az?"a-z/"+item.id:item.kind.equals("group")?"group/"+item.id:"episodes/"+item.id;
  Rows rows=new Rows();LinkedHashMap<String,Item> all=new LinkedHashMap<>();
  for(int n=1;n<=100;n++){
   JSONObject d=loader.load(path+(n==1?"":(path.contains("?")?"&":"?")+"page="+n));
   JSONObject h=d.optJSONObject("header"),pg=d.optJSONObject("pagination");
   JSONArray slices=h==null?null:h.optJSONArray("availableSlices");
   if(n==1&&item.kind.equals("programme")&&slices!=null&&slices.length()>1){
    ArrayList<Item> seasons=new ArrayList<>();
    for(int j=0;j<slices.length();j++){
     JSONObject x=slices.getJSONObject(j);String id=value(x,"id");
     if(id.matches("[a-zA-Z0-9_-]+"))seasons.add(new Item(item.id+"?seriesId="+id,value(x,"title"),item.name,value(h,"subtitle"),item.img,"season"));
    }
    if(!seasons.isEmpty()){rows.row(item.name+"  ·  选择季",seasons);return rows;}
   }
   int before=all.size();
   if(az){
    countLetters(d);
    links(d.getJSONObject("programmes").getJSONObject(item.id).optJSONArray("entities"),all);
   }
   else for(Item x:entries(d.getJSONObject("entities")))all.put(x.id,x);
   if(before==all.size()||pg==null||pg.optInt("totalPages",1)<=n)break;
  }
  rows.split(item.name,new ArrayList<>(all.values()),az?20:24);
  return rows;
 }
}
