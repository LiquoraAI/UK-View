package tv.local.ukview;
import android.content.*;
import android.graphics.*;
import android.util.LruCache;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import static tv.local.ukview.Bbc.*;

final class Store {
 final SharedPreferences p;
 final File dir;
 final ExecutorService images=Executors.newFixedThreadPool(3);
 final LruCache<String,Bitmap> ram=new LruCache<String,Bitmap>(16000){
  protected int sizeOf(String k,Bitmap v){return v.getByteCount()/1024;}
 };
 final Set<String> busy=Collections.newSetFromMap(new ConcurrentHashMap<String,Boolean>());
 Store(Context c){p=c.getSharedPreferences("local",0);dir=c.getCacheDir();}
 ArrayList<Item> load(String key){
  ArrayList<Item> r=new ArrayList<>();
  try{JSONArray a=new JSONArray(p.getString(key,"[]"));for(int i=0;i<a.length();i++)r.add(Item.from(a.getJSONArray(i)));}catch(Exception ignored){}
  return r;
 }
 void save(String key,List<Item> list){JSONArray a=new JSONArray();for(Item x:list)a.put(x.data());p.edit().putString(key,a.toString()).apply();}
 void record(String key,Item item,boolean toggle){
  ArrayList<Item> a=load(key);boolean removed=a.removeIf(v->v.id.equals(item.id));
  if(!removed||!toggle)a.add(0,item);
  if(key.equals("history")&&a.size()>40)a.remove(a.size()-1);
  save(key,a);
 }
 private final java.util.concurrent.atomic.AtomicInteger writes=new java.util.concurrent.atomic.AtomicInteger();
 private void trimArt(){
  File[] files=dir.listFiles((parent,name)->name.matches("art[0-9a-f]{1,8}"));
  if(files==null)return;
  long total=0;for(File file:files)total+=file.length();
  if(total<=128L*1024*1024)return;
  Arrays.sort(files,Comparator.comparingLong(File::lastModified));
  for(File file:files){
   long bytes=file.length();if(file.delete())total-=bytes;
   if(total<=112L*1024*1024)break;
  }
 }
 Bitmap photo(String link,boolean large,Runnable done){
  if(link.isEmpty())return null;
  String url=link.replace("{recipe}",large?"832x468":"384x216");
  Bitmap b=ram.get(url);
  if(b!=null)return b;
  if(!busy.add(url)||images.isShutdown())return null;
  images.execute(()->{
   try{
    File f=new File(dir,"art"+Integer.toHexString(url.hashCode()));
    byte[] bytes=f.isFile()?read(new FileInputStream(f),3000000):get(url);
    Bitmap pic=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
    if(pic!=null){
     ram.put(url,pic);
     if(!f.exists()){
      try(FileOutputStream out=new FileOutputStream(f)){out.write(bytes);}
      if(writes.getAndIncrement()%64==0)trimArt();
     }
     done.run();
    }else f.delete();
    busy.remove(url);
   }catch(Exception ignored){busy.remove(url);}
  });
  return null;
 }
}
