package tv.local.ukview;
import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import android.net.Uri;
import android.util.Log;
import java.util.*;
import java.util.concurrent.*;
import java.net.URLEncoder;
import androidx.media3.common.*;
import androidx.media3.common.text.*;
import androidx.media3.exoplayer.*;
import androidx.media3.exoplayer.trackselection.*;
import androidx.media3.exoplayer.upstream.*;
import androidx.media3.datasource.*;
import androidx.media3.exoplayer.source.*;
import static tv.local.ukview.Bbc.*;

public class Home extends Activity {
 static final int WHITE=0xfffafafd, GREY=0xffb1b0bd, PINK=0xffff398b, BG=0xff0d0c13;
 final Handler ui=new Handler(Looper.getMainLooper());
 final ExecutorService net=Executors.newFixedThreadPool(4);
 LiveText liveText;
 final ExecutorService textPool=Executors.newFixedThreadPool(3);
 final Runnable updateCaption=new Runnable(){public void run(){
  if(player==null||liveText==null||!cc||destroyed)return;
  String next=liveText.at(player);
  if(!next.equals(caption)){
   if(caption.isEmpty()&&!next.isEmpty())Log.d("UKView","live cue "+next.length());
   caption=next;draw();
  }
  ui.postDelayed(this,180);
 }};
 void syncLive(){
  ui.removeCallbacks(updateCaption);
  if(liveText!=null){liveText.stopped=true;liveText=null;}
  if(cc&&stream!=null&&!stream.liveText.isEmpty()&&playingItem.live()&&player!=null&&!player.getCurrentTracks().containsType(C.TRACK_TYPE_TEXT)){
   liveText=new LiveText(stream.liveText,textPool);ui.post(updateCaption);
  }
 }
 Store store; Stage screen; SurfaceView video; ExoPlayer player;
 final String[] nav={"首页","直播","搜索","我的","分类","A–Z"};
 final int[] order={0,4,5,1,2,3};
 Catalog.Rows featured=new Catalog.Rows();
 void append(Catalog.Rows rows){for(String title:rows.keySet())add(title,rows.get(title));}
 final String[] controls={"暂停","字幕","画质","收藏","退出播放"};
 final int[] limits={0,396,540,720,1080,2160};
 final String[] qualities={"自动","流畅 396p","标清 540p","高清 720p","全高清 1080p","超高清 4K"};
 final int[] colors={0xffa41b31,0xff007a78,0xffac2437,0xff9d2980,0xff3f4494,0xff008e76,0xff986016,0xff455482,0xff277197,0xff42649d};
 ArrayList<Item> popular,results=new ArrayList<>();String query="",notice="",label="",caption="",error="",state="",waiting="",listError="";
 int maxQ=3;
 int tab=0,row=0,col=0,quality,choice=0,option=-1,seq=0,req=0,route=0,token=0;
 boolean loading=false,cc,bar=false,ready=false,hasText=false,ended=false,destroyed=false,playing=false;
 long started,loadAt; Item playingItem; Stream stream;
 String[] rowNames; List<List<Item>> lists=new ArrayList<>();
 class Place{ int r=row,c=col,t=tab;String title=label;List<List<Item>> data=lists;String[] names=rowNames; }
 ArrayDeque<Place> stack=new ArrayDeque<>();
 Runnable hide=()->{if(playing&&option<0&&error.isEmpty()&&player!=null&&player.isPlaying()){bar=false;draw();}};
 Runnable clear=()->{notice="";draw();};
 Runnable tick=new Runnable(){public void run(){
  if(destroyed)return;
  if(playing&&player!=null){if(bar||!ready)draw();if(player.isPlaying()&&player.getCurrentPosition()/1000%10==0)remember();}
  ui.postDelayed(this,950);
 }};
 public void onCreate(Bundle b){
  super.onCreate(b);store=new Store(this);cc=store.p.getBoolean("cc",true);quality=store.p.getInt("quality",0);
  FrameLayout lay=new FrameLayout(this);video=new SurfaceView(this);video.setVisibility(View.GONE);
  lay.addView(video,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));screen=new Stage();lay.addView(screen);setContentView(lay);
  immersive();popular=store.load("popular");mainTab(0);if(lists.size()>0)row=0;
  ui.post(tick);
 }
 // Use only the saved profile name. Cisco owns authentication and all prompts.
 static final String CISCO="com.cisco.anyconnect.vpn.android.avf";
 boolean connecting,visible,initial=true;
 long deadline;
 boolean vpnUp(){
  android.net.ConnectivityManager cm=getSystemService(android.net.ConnectivityManager.class);
  for(android.net.Network n:cm.getAllNetworks()){
   android.net.NetworkCapabilities c=cm.getNetworkCapabilities(n);
   if(c!=null&&c.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN))return true;
  }
  return false;
 }
 public void onStart(){
  super.onStart();visible=true;
  if(!connecting)beginVpn();
 }
 void beginVpn(){
  String name=store.p.getString("vpnProfile","").trim();
  if(name.isEmpty()||vpnUp()){
   if(initial)refresh();initial=false;return;
  }
  initial=false;
  connecting=true;deadline=SystemClock.elapsedRealtime()+90000;
  try{
   Uri target=new Uri.Builder().scheme("anyconnect").authority("connect").path("/")
     .appendQueryParameter("name",name).build();
   VpnLogin.arm(store.p,name);
   startActivity(new Intent(Intent.ACTION_VIEW,target).setPackage(CISCO));
   ui.postDelayed(checkVpn,900);
  }catch(ActivityNotFoundException|SecurityException ex){
   connecting=false;VpnLogin.stopLogin();note("无法打开 Cisco Secure Client");refresh();
  }
 }
 final Runnable checkVpn=new Runnable(){
  public void run(){
   if(!connecting||destroyed)return;
   if(vpnUp()){
    connecting=false;VpnLogin.stopLogin();
    if(!visible)startActivity(new Intent(Home.this,Home.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
    note("VPN 已连接");refresh();
   }else if(SystemClock.elapsedRealtime()>=deadline){
    connecting=false;VpnLogin.stopLogin();if(visible)note("VPN 未连接，请检查 Cisco");
   }else ui.postDelayed(this,750);
  }
 };
 void configureVpn(){
  EditText field=new EditText(this);field.setSingleLine();
  field.setText(store.p.getString("vpnProfile",""));field.setHint("Cisco 里保存的连接名称");field.selectAll();
  EditText pass=new EditText(this);pass.setSingleLine();pass.setSaveEnabled(false);
  pass.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
  pass.setInputType(129);pass.setHint(VpnLogin.saved(store.p)?"密码已加密保存，留空保留":"可选密码（仅用于 Cisco 登录辅助）");
  LinearLayout fields=new LinearLayout(this);fields.setOrientation(1);fields.addView(field);fields.addView(pass);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("启动时连接 AnyConnect").setView(fields)
   .setMessage("上方填写连接名称。密码仅保存在本机，关闭自动连接会清除密码。")
   .setNegativeButton("取消",null)
   .setNeutralButton("关闭自动连接",(d,w)->{VpnLogin.clear(store.p);store.p.edit().remove("vpnProfile").apply();connecting=false;VpnLogin.stopLogin();note("自动连接已关闭");})
   .setPositiveButton("保存",(d,w)->{
    String name=field.getText().toString().trim();
    String value=pass.getText().toString();pass.setText("");
    if(!value.isEmpty()&&!name.isEmpty()){
     try{VpnLogin.save(store.p,name,value);note("已加密保存");}
     catch(Exception e){note("密码保存失败");}
     return;
    }
    if(!name.equals(store.p.getString("vpnProfile","")))VpnLogin.clear(store.p);
    store.p.edit().putString("vpnProfile",name).apply();
    note(name.isEmpty()?"自动连接已关闭":"已保存，下次启动时生效");
   }).create();
  dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.show();
 }
 void immersive(){getWindow().getDecorView().setSystemUiVisibility(5894);}
 public void onWindowFocusChanged(boolean has){super.onWindowFocusChanged(has);if(has)immersive();}
 public void onStop(){visible=false;if(playing)closePlayer();super.onStop();}
 public void onDestroy(){destroyed=true;ui.removeCallbacksAndMessages(null);net.shutdownNow();textPool.shutdownNow();store.images.shutdownNow();super.onDestroy();}
 void draw(){if(!destroyed)screen.postInvalidateOnAnimation();}
 void note(String msg){notice=msg;ui.removeCallbacks(clear);ui.postDelayed(clear,2750);draw();}
 void refresh(){
  if(loading)return;loading=true;
  net.execute(()->{try{Catalog.countLetters(page("a-z/0-9"));}catch(Exception ignored){}});
  net.execute(()->{
   try{
    Catalog.Rows rows=Catalog.sections(page(""));
    ui.post(()->{
     if(destroyed||rows.isEmpty())return;
     featured=rows;
     if(tab==0&&stack.isEmpty()&&!playing&&waiting.isEmpty()){
      int r=row;Item old=selected();mainTab(0);if(r>=0&&old!=null)locate(old);
     }
    });
   }catch(Exception ignored){}
  });
  net.execute(()->{
   try{
    ArrayList<Item> fresh=items("group/most-popular");if(fresh.isEmpty())throw new Exception();
    ui.post(()->{loading=false;store.save("popular",fresh);
     boolean wasEmpty=popular.isEmpty();popular=fresh;
     if(!destroyed&&tab==0&&stack.isEmpty()&&label.isEmpty()&&!playing&&waiting.isEmpty()){
      Item old=selected();int r=row;mainTab(0);
      if(r<0)row=-1;
      else if(old!=null&&!wasEmpty)locate(old);else row=0;
      draw();
     }
    });
   }catch(Exception e){ui.post(()->{loading=false;if(tab==0)note("节目单加载失败，切回首页可重试");});}
  });
 }
 void locate(Item item){for(int i=0;i<lists.size();i++)for(int j=0;j<lists.get(i).size();j++)if(lists.get(i).get(j).id.equals(item.id)){row=i;col=j;return;}}
 void add(String title,List<Item> a){
  if(a.isEmpty())return;
  lists.add(a);rowNames=Arrays.copyOf(rowNames,lists.size());rowNames[lists.size()-1]=title;
 }
 void mainTab(int t){
  req++;tab=t;stack.clear();row=-1;col=0;label="";listError="";waiting="";lists=new ArrayList<>();rowNames=new String[0];
  if(t==0){
   add("热门点播",popular);ArrayList<Item> links=new ArrayList<>();
   for(List<Item> group:Catalog.directory(false).values())links.addAll(group);
   add("节目分类",links);add("直播频道",channels);
   add("最近观看",store.load("history"));append(featured);
  }else if(t>=4)append(Catalog.directory(t==5));
  else if(t==1)add("直播频道",channels);
  else if(t==2){
   Catalog.Rows found=new Catalog.Rows();found.split("搜索  ·  "+query,results,20);append(found);
  }
  else{add("我的收藏",store.load("stars"));add("最近观看",store.load("history"));}
  draw();
 }
 Item selected(){
  int r=Math.max(0,row);if(r>=lists.size())return null;
  List<Item> a=lists.get(r);return a.get(Math.min(col,a.size()-1));
 }
 boolean star(Item it){for(Item a:store.load("stars"))if(it.id.equals(a.id))return true;return false;}
 void saveStar(Item it){
  store.record("stars",it,true);note(star(it)?"已加入我的收藏":"已取消收藏");
  if(!playing&&tab==3&&stack.isEmpty()){mainTab(3);if(!lists.isEmpty())row=0;}
 }
 void search(){
  EditText field=new EditText(this);field.setSingleLine();field.setHint("输入英文节目名");field.setText(query);field.selectAll();
  field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
  AlertDialog d=new AlertDialog.Builder(this).setTitle("搜索 BBC 节目").setView(field).setNegativeButton("取消",null)
   .setPositiveButton("搜索",(v,w)->{String s=field.getText().toString().trim();if(!s.isEmpty()){query=s;results=new ArrayList<>();mainTab(2);fetchList(null);}}).create();
  field.setOnEditorActionListener((v,id,ev)->{if(id==EditorInfo.IME_ACTION_SEARCH||id==EditorInfo.IME_ACTION_DONE){d.getButton(-1).performClick();return true;}return false;});
  d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);d.show();field.requestFocus();
 }
 void fetchList(Item series){
  int n=++req;String q=query;
  waiting=series==null?"正在搜索  "+q:"正在加载  "+series.name;draw();
  net.execute(()->{
   try{
    Catalog.Rows found=series==null?Catalog.search(q,Bbc::page):Catalog.open(series,Bbc::page);
    ui.post(()->{if(n!=req||destroyed)return;waiting="";
     if(found.isEmpty()){note("当前没有节目，请换个分类或字母");return;}
     if(series==null){results=found.values().iterator().next();mainTab(2);}else{
      stack.push(new Place());lists=new ArrayList<>();rowNames=new String[0];label=series.name;append(found);
     }
     row=0;col=0;draw();
    });
   }catch(Exception e){ui.post(()->{if(n==req){waiting="";note("节目列表暂不可用，请稍后重试");}});}
  });
 }
 void restore(){
  Place p=stack.pop();row=p.r;col=p.c;tab=p.t;lists=p.data;rowNames=p.names;label=p.title;draw();
 }
 void enter(Item it){
  if(it.series()){fetchList(it);return;}
  if(!it.live()&&store.p.getLong("at"+it.id,0)>30000){
   new AlertDialog.Builder(this).setTitle(it.name).setItems(new String[]{"继续观看  "+time(store.p.getLong("at"+it.id,0)),"从头播放"},(d,i)->play(it,i==0)).show();
  }else play(it,false);
 }
 long resumeAt;
 void play(Item it,boolean resume){
  remember();stopEngine();int n=++seq;
  seekDirection=0;playing=true;playingItem=it;route=0;stream=null;bar=false;choice=0;option=-1;ended=false;
  ready=false;hasText=false;caption="";notice="";error="";state="正在获取节目";started=SystemClock.elapsedRealtime();
  resumeAt=resume?store.p.getLong("at"+it.id,0):0;
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);draw();
  net.execute(()->{
   try{Stream s=resolve(it);ui.post(()->{if(n==seq){stream=s;tune();}});}
   catch(Exception e){ui.post(()->{if(n==seq)fail(problem(e));});}
  });
 }
 String problem(Exception e){
  String v=e.getMessage();Log.w("UKView","Request "+e.getClass().getSimpleName());
  if(v!=null&&v.contains("403"))return "BBC 拒绝了请求，请检查地区和访问权限";
  if(e instanceof java.net.SocketTimeoutException)return "网络响应超时，请重试";
  return "暂时无法加载此节目，请检查网络或选择其他节目";
 }
 void fail(String err){stopEngine();error=err;bar=false;option=-1;ready=false;draw();}
 void stopEngine(){
  token++;ui.removeCallbacks(updateCaption);if(liveText!=null){liveText.stopped=true;liveText=null;}if(player!=null){player.release();player=null;}video.setVisibility(View.GONE);
 }
 void tune(){
  stopEngine();int mark=++token;state=route==0?"正在加载视频":"正在尝试备用线路";
  ready=false;hasText=false;caption="";loadAt=SystemClock.elapsedRealtime();draw();
  try{
   DefaultHttpDataSource.Factory http=new DefaultHttpDataSource.Factory().setUserAgent("UKView/1.0 Android TV").setConnectTimeoutMs(6500).setReadTimeoutMs(12000);
   DefaultBandwidthMeter meter=new DefaultBandwidthMeter.Builder(this).setInitialBitrateEstimate(4200000L).build();
   DefaultLoadControl load=new DefaultLoadControl.Builder().setBufferDurationsMs(16000,44000,1400,3300).setPrioritizeTimeOverSizeThresholds(true).build();
   player=new ExoPlayer.Builder(this).setBandwidthMeter(meter).setLoadControl(load).setMediaSourceFactory(new DefaultMediaSourceFactory(http)).build();
   video.setVisibility(View.VISIBLE);player.setVideoSurfaceView(video);
   player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),true);
   player.addListener(new Player.Listener(){
    public void onPlaybackStateChanged(int s){
     if(mark!=token)return;
     if(s==Player.STATE_READY){
      if(!ready){syncLive();warm();Log.i("UKView","ready "+playingItem.id+" "+(SystemClock.elapsedRealtime()-started)+"ms");store.record("history",playingItem,false);}
      ready=true;state="";
     }else if(s==Player.STATE_BUFFERING){state=ready?"正在缓冲":"正在加载视频";}
     else if(s==Player.STATE_ENDED){ended=true;bar=true;choice=0;store.p.edit().remove("at"+playingItem.id).apply();}
     draw();
    }
    public void onIsPlayingChanged(boolean on){if(mark==token&&on)timer();draw();}
    public void onTracksChanged(Tracks tracks){
     if(mark!=token)return;
     int max=0;
     for(Tracks.Group g:tracks.getGroups())if(g.getType()==C.TRACK_TYPE_VIDEO)
      for(int i=0;i<g.length;i++)if(g.isTrackSupported(i))max=Math.max(max,g.getTrackFormat(i).height);
     if(max>0){maxQ=1;while(maxQ+1<limits.length&&limits[maxQ+1]<=max)maxQ++;}
     if(option>=0)option=Math.min(option,maxQ);
     hasText=tracks.containsType(C.TRACK_TYPE_TEXT)||!stream.liveText.isEmpty();
     Log.i("UKView","text="+hasText+" selected="+tracks.isTypeSelected(C.TRACK_TYPE_TEXT));draw();
    }
    public void onCues(CueGroup group){
     if(mark!=token||liveText!=null)return;StringBuilder b=new StringBuilder();
     for(Cue c:group.cues)if(c.text!=null){if(b.length()>0)b.append('\n');b.append(c.text);}
     caption=b.toString();if(!caption.isEmpty())Log.d("UKView","cue "+caption.length());draw();
    }
    public void onVideoSizeChanged(VideoSize v){
     if(mark!=token||v.height==0||v.width==0)return;
     float ar=v.width*v.pixelWidthHeightRatio/v.height;int w=screen.getWidth(),h=screen.getHeight();
     if(w>h*ar)w=(int)(h*ar);else h=(int)(w/ar);
     video.setLayoutParams(new FrameLayout.LayoutParams(w,h,Gravity.CENTER));
     Log.i("UKView","video "+v.width+"x"+v.height);draw();
    }
    public void onPlayerError(PlaybackException e){
     if(mark!=token)return; Log.w("UKView","Player "+e.getErrorCodeName()+" "+(e.getCause()==null?"unknown":e.getCause().getClass().getSimpleName()));
     if(!playingItem.live()&&player.getCurrentPosition()>0)resumeAt=player.getCurrentPosition();
     ui.post(()->{if(mark!=token)return;if(++route<Math.min(3,stream.urls.size()))tune();else{hot.remove(playingItem.id);fail("视频暂时无法播放，请稍后重试");}});
    }
   });
   setTracks();
   MediaItem.Builder m=new MediaItem.Builder().setUri(stream.urls.get(route)).setMimeType(MimeTypes.APPLICATION_MPD);
   if(!stream.sub.isEmpty())m.setSubtitleConfigurations(Collections.singletonList(new MediaItem.SubtitleConfiguration.Builder(Uri.parse(stream.sub)).setMimeType(MimeTypes.APPLICATION_TTML).setLanguage("en").setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()));
   player.setMediaItem(m.build());if(resumeAt>0&&!playingItem.live())player.seekTo(resumeAt);
   player.prepare();player.play();
  }catch(Exception ex){Log.w("UKView","Init "+ex.getClass().getSimpleName());fail("播放器初始化失败");}
 }
 void warm(){
  if(!playingItem.live())return;int mark=seq;int j=0;
  for(int i=0;i<channels.size();i++)if(channels.get(i).id.equals(playingItem.id))j=i;
  for(int delta:new int[]{1,-1}){
   Item next=channels.get((j+channels.size()+delta)%channels.size());
   ui.postDelayed(()->{if(!destroyed&&playing&&seq==mark)net.execute(()->{try{resolve(next);}catch(Exception ignored){}});},delta==1?1000:2500);
  }
 }
 void setTracks(){
  if(player==null)return;
  int h=limits[quality];
  TrackSelectionParameters.Builder b=player.getTrackSelectionParameters().buildUpon().setPreferredTextLanguage("en").setSelectUndeterminedTextLanguage(true).setTrackTypeDisabled(C.TRACK_TYPE_TEXT,!cc)
    .setViewportSize(Integer.MAX_VALUE,Integer.MAX_VALUE,true).setMaxVideoSize(Integer.MAX_VALUE,h==0?Integer.MAX_VALUE:h).setForceHighestSupportedBitrate(h>0);
  player.setTrackSelectionParameters(b.build());
 }
 void toggle(){
  cc=!cc;store.p.edit().putBoolean("cc",cc).apply();caption="";setTracks();syncLive();note(!cc?"字幕已关闭":ready&&!hasText?"已开启 · 本节目暂无字幕":"英文字幕已开启");timer();
 }
 void timer(){ui.removeCallbacks(hide);ui.postDelayed(hide,4900);}
 void remember(){
  if(player==null||playingItem==null||playingItem.live()||!ready||ended)return;
  long pos=player.getCurrentPosition();if(pos<0)return;
  if(player.getDuration()>0&&player.getDuration()-pos<25000)pos=0;
  store.p.edit().putLong("at"+playingItem.id,pos).putLong("dur"+playingItem.id,player.getDuration()).apply();
 }
 void closePlayer(){
  remember();seq++;stopEngine();playing=false;caption="";notice="";error="";bar=false;
  getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  if(tab==3&&stack.isEmpty()){mainTab(3);if(!lists.isEmpty())row=0;}
  else if(tab==0&&stack.isEmpty()){int r=row;Item x=selected();mainTab(0);if(r>=0&&x!=null)locate(x);}
  draw();
 }
 void pause(){if(player==null)return;if(ended){play(playingItem,false);return;}
  if(player.getPlayWhenReady())player.pause();else player.play();bar=true;choice=0;timer();draw();}
 void channel(int dir){
  int p=channels.indexOf(playingItem);if(p<0)for(int i=0;i<channels.size();i++)if(channels.get(i).id.equals(playingItem.id))p=i;
  Item it=channels.get((p+dir+channels.size())%channels.size());play(it,false);if(tab==1||tab==0)locate(it);
 }
 long lastSeek;int seekDirection;
 void seek(int s){if(player==null||playingItem.live())return;
  long now=SystemClock.elapsedRealtime();
  if(s==seekDirection&&now-lastSeek<650)return;
  lastSeek=now;seekDirection=s;
  long t=Math.max(0,player.getCurrentPosition()+s*1000L);if(player.getDuration()>0)t=Math.min(t,Math.max(0,player.getDuration()-1000));
  player.seekTo(t);note((s>0?"＋":"−")+Math.abs(s)+" 秒    "+time(t));}
 boolean keys(int k){
  boolean ok=k==23||k==66||k==160,back=k==4||k==111,left=k==21,right=k==22,up=k==19,down=k==20;
  if(playing){
   if(back){if(option>=0){option=-1;timer();}else if(bar&&!ended)bar=false;else closePlayer();return true;}
   if(k==175||k==31||k==82){toggle();return true;}
   if(playingItem.live()&&(k==166||k==167)){channel(k==166?1:-1);return true;}
   if(!error.isEmpty()){if(ok)play(playingItem,true);else if(playingItem.live()&&(up||down))channel(up?1:-1);return true;}
   if(k==85||k==126||k==127||k==62){pause();return true;}
   if(k==86){closePlayer();return true;}
   if(option>=0){
    if(left||up)option=Math.max(0,option-1);if(right||down)option=Math.min(maxQ,option+1);
    if(ok){quality=option;store.p.edit().putInt("quality",quality).apply();option=-1;setTracks();note(quality==0?"已切换为自动画质":"优先 "+qualities[quality]+" · 以节目可用档位为准");timer();}
    return true;
   }
   if(bar){
    timer();if(left)choice=Math.max(0,choice-1);if(right)choice=Math.min(4,choice+1);
    if(up||down)bar=false;
    if(ok)switch(choice){case 0:pause();break;case 1:toggle();break;case 2:option=Math.min(maxQ,quality);break;case 3:saveStar(playingItem);break;case 4:closePlayer();}
    return true;
   }
   if(playingItem.live()&&(up||down)){channel(up?1:-1);return true;}
   if((left||right)&&!playingItem.live()){seek(right?10:-10);return true;}
   if(ok||up||down||left||right){bar=true;choice=0;timer();}return true;
  }
  if(back){
   if(!waiting.isEmpty()){req++;waiting="";}else if(!stack.isEmpty())restore();
   else if(row>=0){row=-1;col=0;}else if(tab!=0)mainTab(0);else finish();return true;
  }
  if(!waiting.isEmpty())return true;
  if(row<0){
   if(k==82){configureVpn();return true;}
   if(left||right){int pos=0;while(order[pos]!=tab)pos++;int t=order[Math.max(0,Math.min(order.length-1,pos+(right?1:-1)))];if(t!=tab){mainTab(t);if(t==0&&popular.isEmpty())refresh();}}
   if(ok&&tab==2){search();return true;}
   if(ok&&tab==0&&popular.isEmpty())refresh();
   if((ok||down)&&!lists.isEmpty()){row=0;col=0;}else if(down&&tab==2)search();return true;
  }
  if(k==82){saveStar(selected());return true;}
  if(left||right)col=Math.max(0,Math.min(lists.get(row).size()-1,col+(right?1:-1)));
  if(up||down){if(up&&row==0&&!stack.isEmpty()){restore();return true;}
   int r=Math.max(-1,Math.min(lists.size()-1,row+(up?-1:1)));if(r!=row){row=r;col=0;}}
  if(ok)enter(selected());
  else if(selected()!=null&&selected().live()){
   Item focus=selected();ui.postDelayed(()->{
    if(!destroyed&&!playing&&selected()==focus)net.execute(()->{try{resolve(focus);}catch(Exception ignored){}});
   },550);
  }
  return true;
 }
 public boolean dispatchKeyEvent(KeyEvent event){
  int k=event.getKeyCode();
  if(k==24||k==25||k==164||k==26||k==3||k==187||k==0)return super.dispatchKeyEvent(event);
  if(event.getAction()==0&&(event.getRepeatCount()==0||k==21||k==22)){keys(k);draw();}
  return true;
 }
 static String time(long ms){long s=Math.max(0,ms/1000);return String.format(Locale.US,"%02d:%02d",s/60,s%60);}
 class Stage extends View{
  Canvas c; Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  Typeface bold=Typeface.create("sans-serif",Typeface.BOLD),mid=Typeface.create("sans-serif-medium",0);
  Stage(){super(Home.this);setFocusable(true);setFocusableInTouchMode(true);requestFocus();}
  void rect(float x,float y,float w,float h,float r,int color){p.setColor(color);c.drawRoundRect(x,y,x+w,y+h,r,r,p);}
  void grad(float x,float y,float w,float h,boolean vert,int...cols){
   p.setShader(new LinearGradient(x,y,vert?x:x+w,vert?y+h:y,cols,null,Shader.TileMode.CLAMP));p.setAlpha(255);
   c.drawRect(x,y,x+w,y+h,p);p.setShader(null);
  }
  void font(int size,int color,boolean b){p.setTextSize(size);p.setColor(color);p.setTypeface(b?bold:mid);}
  String trim(String text,int w){if(p.measureText(text)<=w)return text;return text.substring(0,p.breakText(text,true,Math.max(1,w-p.measureText("…")),null)).trim()+"…";}
  void text(String s,float x,float y,int size,int color,boolean b,int w){
   font(size,color,b);c.drawText(trim(s,w),x,y,p);
  }
  void center(String s,float x,float y,int size,int color,boolean b,int w){
   font(size,color,b);s=trim(s,w);c.drawText(s,x-p.measureText(s)/2,y,p);
  }
  List<String> wrap(String text,int width,int count){
   ArrayList<String> lines=new ArrayList<>();String rest=text.replaceAll("\\s+"," ").trim();
   while(!rest.isEmpty()&&lines.size()<count){
    int n=p.breakText(rest,true,width,null);if(n<=0)break;
    if(n<rest.length()&&rest.lastIndexOf(' ',n)>n/2)n=rest.lastIndexOf(' ',n);
    lines.add(lines.size()==count-1?trim(rest,width):rest.substring(0,n));
    rest=rest.substring(n).trim();
   }
   return lines;
  }
  void subtitles(String s){
   final int size=60, maxWidth=1660, gap=79;
   font(size,WHITE,false);p.setTypeface(Typeface.DEFAULT);
   List<String> lines=wrap(s,maxWidth,3);
   int y=(bar?772:996)-(lines.size()-1)*gap;
   for(String t:lines){
    float w=p.measureText(t);
    rect(960-w/2-18,y-61,w+36,78,7,0xe6000000);
    p.setColor(WHITE);c.drawText(t,960-w/2,y,p);
    y+=gap;
   }
  }
  void triangle(int x,int y,int size,int color){
   Path t=new Path();t.moveTo(x,y-size);t.lineTo(x+size*1.6f,y);t.lineTo(x,y+size);t.close();p.setColor(color);c.drawPath(t,p);
  }
  void photo(Bitmap b,int x,int y,int w,int h){
   float s=Math.max(w/(float)b.getWidth(),h/(float)b.getHeight());float dx=(s*b.getWidth()-w)/2,dy=(s*b.getHeight()-h)/2;
   p.setAlpha(255);c.save();c.clipRect(x,y,x+w,y+h);c.drawBitmap(b,null,new RectF(x-dx,y-dy,x+w+dx,y+h+dy),p);c.restore();
  }
  int index(Item a){for(int i=0;i<channels.size();i++)if(channels.get(i).id.equals(a.id))return i;return 0;}
  void liveArt(Item a,int x,int y,int w,int h){
   int clr=colors[index(a)];c.save();c.clipRect(x,y,x+w,y+h);
   grad(x,y,w,h,false,clr,0xff201a30);
   p.setColor(0x19ffffff);c.drawCircle(x+w*.93f,y+h*.95f,h*.98f,p);p.setColor(0x25ffffff);c.drawCircle(x+w*.94f,y+h*.92f,h*.67f,p);
   c.restore();
  }
  void head(){
   text("UK",76,78,45,WHITE,true,80);triangle(147,61,18,PINK);text("VIEW",186,78,44,WHITE,true,154);
   for(int j=0;j<order.length;j++){
    int i=order[j],x=460+200*j;
    if(i==tab&&row<0)rect(x-69,29,138,65,32,PINK);
    center(nav[i],x,73,33,i==tab?WHITE:0xffcac9d4,i==tab,138);
    if(i==tab&&row>=0)rect(x-22,92,44,5,3,PINK);
   }
   Calendar now=Calendar.getInstance();text(String.format(Locale.US,"%02d:%02d",now.get(11),now.get(12)),1745,74,36,WHITE,false,140);
  }
  void hero(Item x){
   if(x.live()){
    liveArt(x,620,0,1300,590);center(x.name,1430,308,90,WHITE,true,800);
   }else{
    Bitmap b=store.photo(x.img,true,this::postInvalidate);
    if(b==null)b=store.photo(x.img,false,this::postInvalidate);
    if(b!=null)photo(b,669,-26,1251,704);else grad(630,0,1290,650,false,BG,0xff3b1d44,0xff181930);
   }
   grad(615,0,685,675,false,BG,BG,0x900d0c13,0x000d0c13);
   grad(0,0,1920,218,true,0xd90d0c13,0x000d0c13);
   grad(0,350,1920,267,true,0x000d0c13,0xc70d0c13,BG);rect(0,615,1920,465,0,BG);
   rect(80,154,7,26,2,PINK);
   text(x.live()?"正在直播    /    LIVE":x.kind.equals("browse")?"分类    /    COLLECTIONS":x.kind.equals("az")?"节目索引    /    A–Z":x.series()?"系列节目    /    SERIES":"精选点播    /    ON DEMAND",102,177,25,PINK,true,760);
   int size=77;font(size,WHITE,true);if(p.measureText(x.name)>875)size=57;
   text(x.name,75,265,size,WHITE,true,920);
   text(x.sub.isEmpty()?"BBC iPlayer":x.sub,81,316,31,WHITE,false,836);
   font(29,0xffcdccd6,false);int y=364;for(String line:wrap(x.info,818,2)){c.drawText(line,81,y,p);y+=39;}
   rect(80,432,215,63,32,row>=0?PINK:0xff34333d);triangle(107,463,12,WHITE);
   text(row<0?"浏览节目":x.live()?"观看直播":x.kind.equals("browse")||x.kind.equals("az")?"浏览节目":x.series()?"查看分集":store.p.getLong("at"+x.id,0)>30000?"继续观看":"立即播放",141,475,29,WHITE,true,144);
   text(row<0?"菜单键设置 VPN":"确定键打开    ·    菜单键收藏",321,473,25,GREY,false,530);
  }
  void rail(int r,int y){
   List<Item>a=lists.get(r);boolean active=row==r;
   text(rowNames[r],80,y,35,WHITE,true,1250);
   if(active)text((col+1)+"  /  "+a.size(),1718,y,26,GREY,false,150);
   int start=active?Math.max(0,Math.min(col-2,a.size()-5)):0;
   for(int i=start;i<Math.min(a.size(),start+5);i++){
    Item x=a.get(i);int l=80+(i-start)*356,t=y+26,w=335,h=x.live()?148:188;
    boolean f=active&&i==col;if(f)rect(l-7,t-7,w+14,h+14,15,PINK);
    Path clip=new Path();clip.addRoundRect(new RectF(l,t,l+w,t+h),10,10,Path.Direction.CW);c.save();c.clipPath(clip);
    if(x.live()){
     liveArt(x,l,t,w,h);center(x.name,l+w/2,t+91,36,WHITE,true,w-18);
     rect(l+15,t+14,11,11,6,PINK);text("LIVE",l+34,t+28,20,WHITE,true,64);
    }else{
     grad(l,t,w,h,false,0xff282637,0xff423047,0xff272237);
     Bitmap b=x.kind.equals("season")?null:store.photo(x.img,false,this::postInvalidate);if(b!=null)photo(b,l,t,w,h);
     else if(x.kind.equals("az")||x.kind.equals("browse")||x.kind.equals("season")){
      int tint=colors[i%colors.length];grad(l,t,w,h,true,tint,0xff191728);
      center(x.name,l+w/2,t+109,x.kind.equals("az")?66:34,WHITE,true,w-24);
     }else center(x.name,l+w/2,t+101,23,0xffded8e0,true,w-30);
     if(store.p.getLong("at"+x.id,0)>30000){rect(l,t+h-6,w,6,0,0x99000000);rect(l,t+h-6,Math.min(1,store.p.getLong("at"+x.id,0)/(float)Math.max(1,store.p.getLong("dur"+x.id,3600000)))*w,6,0,PINK);}
    }
    c.restore();if(!x.live())text(!label.isEmpty()&&!x.sub.isEmpty()&&x.kind.equals("episode")&&x.name.equals(a.get(0).name)&&a.size()>1&&a.get(1).name.equals(x.name)?x.sub:x.name,l,t+h+42,27,f?WHITE:0xffceccd4,f,w);
   }
  }
  void home(){
   c.drawColor(BG);
   Item item=selected();
   if(item!=null){
    hero(item);int r=Math.max(0,row);rail(r,558);
    if(r+1<lists.size())rail(r+1,lists.get(r).get(0).live()?809:875);
    else{rect(80,900,1760,2,0,0xff282731);text("左右选择节目     ·     上键返回导航     ·     确定键打开",81,977,28,GREY,false,1350);}
   }else{
    grad(0,0,1920,800,true,0xff211829,BG);
    center(tab==2?"搜索节目":"我的片单",960,434,61,WHITE,true,1700);
    center(tab==2?"按确定键输入英文节目名":"播放过或收藏的节目会显示在这里",960,531,34,GREY,false,1500);
    if(tab==2){rect(831,600,258,75,38,PINK);center("开始搜索",960,650,32,WHITE,true,250);}
   }
   head();if(!waiting.isEmpty()){c.drawColor(0x990d0c13);message(waiting,530);}
   else if(loading&&popular.isEmpty()&&tab==0)message("正在更新热门节目",967);
  }
  void message(String msg,int y){font(29,WHITE,true);float w=Math.min(1640,p.measureText(msg)+90);rect(960-w/2,y-53,w,80,40,0xf22b2837);center(msg,960,y,29,WHITE,true,1550);}
  void playerUI(){
   if(!ready){
    c.drawColor(BG);if(playingItem.live())liveArt(playingItem,0,0,1920,1080);
    else{Bitmap b=store.photo(playingItem.img,true,this::postInvalidate);if(b!=null)photo(b,0,0,1920,1080);}
    c.drawColor(0xb5000000);center(playingItem.name,960,465,63,WHITE,true,1700);
    center(error.isEmpty()?state:error,960,564,35,WHITE,false,1700);
    if(error.isEmpty()){rect(821,634,280,5,3,0x60ffffff);rect(821+((SystemClock.elapsedRealtime()-started)/7%210),634,70,5,3,PINK);postInvalidateDelayed(32);}
    else center("确定键重试     ·     返回键退出",960,665,30,GREY,false,1450);
    if(!error.isEmpty())return;
   }else if(!state.isEmpty())message(state,540);
   if(cc&&!caption.isEmpty())subtitles(caption);
   if(!bar)return;
   grad(0,0,1920,250,true,0xe5090810,0x00090810);grad(0,735,1920,345,true,0x00090810,0xe5090810,0xff090810);
   text(playingItem.name,78,95,46,WHITE,true,1190);
   text(playingItem.live()?"直播    ·    上下键切台":"点播    ·    左右键快进 / 后退 10 秒",80,149,28,0xffd6d4e0,false,1230);
   Format vf=player==null?null:player.getVideoFormat();
   if(vf!=null&&vf.height>0)center(vf.height+"p   "+(vf.frameRate>0?Math.round(vf.frameRate)+" fps":""),1700,89,29,WHITE,true,320);
   if(player!=null&&!playingItem.live()&&player.getDuration()>0){
    long pos=player.getCurrentPosition(),dur=player.getDuration();text(time(pos)+"   /   "+time(dur),80,826,28,WHITE,false,780);
    rect(80,851,1760,7,3,0x66ffffff);rect(80,851,1760f*pos/dur,7,3,PINK);
   }
   if(option>=0){
    for(int i=0;i<=maxQ;i++){
     int x=960-((maxQ+1)*296)/2+i*296;rect(x,913,278,86,16,i==option?PINK:0xff2c2936);
     center(qualities[i],x+139,967,30,WHITE,true,266);
    }return;
   }
   for(int i=0;i<5;i++){
    String s=controls[i];
    if(i==0)s=ended?"重新播放":player==null||player.getPlayWhenReady()?"暂停":"继续播放";
    if(i==1)s="字幕  "+(cc?(ready&&!hasText?"暂无":"开"):"关");
    if(i==2)s="画质  "+qualities[Math.min(maxQ,quality)];
    if(i==3&&star(playingItem))s="已收藏";
    int x=80+i*355;rect(x,913,333,86,17,i==choice?PINK:0xff2c2936);center(s,x+166,968,30,WHITE,true,320);
   }
  }
  protected void onDraw(Canvas canvas){
   c=canvas;c.save();c.scale(getWidth()/1920f,getHeight()/1080f);
   if(playing)playerUI();else home();
   if(!notice.isEmpty())message(notice,playing?249:945);c.restore();
  }
 }
}
