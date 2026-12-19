package tv.local.ukview;
import java.util.*;
import org.json.*;
import static tv.local.ukview.Bbc.*;

// Run with org.json on the JVM classpath, alongside Bbc.java and Catalog.java.
public class CatalogTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 static Item first(Catalog.Rows rows){return rows.values().iterator().next().get(0);}
 static JSONObject letter(int n)throws Exception{
  return new JSONObject("{programmes:{a:{count:2,entities:[{props:{href:'/iplayer/episodes/show"+n+"/abc',title:'Alpha "+n+"'}}]}},pagination:{totalPages:2}}");
 }
 public static void main(String[] args)throws Exception{
  Catalog.Rows index=Catalog.open(first(Catalog.directory(true)),p->letter(p.endsWith("page=2")?2:1));
  check(index.values().iterator().next().size()==2);
  Catalog.Rows seasons=Catalog.open(first(index),p->new JSONObject("{header:{availableSlices:[{id:'s1',title:'First'},{id:'s2',title:'Second'}]}}"));
  Item second=seasons.values().iterator().next().get(1);
  Catalog.Rows episodes=Catalog.open(second,p->{
   check(p.equals("episodes/show1?seriesId=s2"));
   return new JSONObject("{entities:{results:[{episode:{id:'abc',title:{default:'Example'}}}]}}");
  });
  check(first(episodes).id.equals("abc")&&!first(episodes).series());
  Catalog.Rows merged=Catalog.search("alpha",p->p.startsWith("search")?new JSONObject("{entities:{results:[{id:'show1',type:'programme',title:'Alpha 1'}]}}"):letter(p.endsWith("page=2")?2:1));
  check(merged.get("alpha").size()==2);
  String json="{data:{row:{data:{promos:[{headline:'Film',url:'/iplayer/episode/film'}]}}}}";
  check(first(Catalog.sections(parse("window.__INITIAL_DATA__="+JSONObject.quote(json)+";"))).id.equals("film"));
 }
}
