package tw.motif.player;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.DocumentsContract;
import android.text.*;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.*;
import java.util.concurrent.*;
@androidx.media3.common.util.UnstableApi
public class MainActivity extends Activity {
 private final Handler h=new Handler(Looper.getMainLooper());
 private final ExecutorService io=Executors.newSingleThreadExecutor();
 private ListenableFuture<MediaController> pending; private MediaController ctl;
 private List<Store.Song> songs=new ArrayList<>();
 private LinearLayout root,body,list; private TextView title,artist,time,play,heart,shuffle,repeat,status; private SeekBar seek; private TextView clock, dateLabel, endTime, quickHeart; private boolean champagne;
 private String page="首頁",filter=""; private boolean dragging=false,scanning=false,dead=false,initial=true;
 private int bg,panel,fg,muted,gold; private boolean scanReady=false, permissionAsked=false, autoPending=true, userInteracted=false; private ImageView artwork; private String artworkId=""; private int artworkGeneration=0; private final ExecutorService artIo=Executors.newSingleThreadExecutor(); private boolean mediaReceiverRegistered=false; private final BroadcastReceiver mediaReceiver=new BroadcastReceiver(){public void onReceive(Context c,Intent i){h.postDelayed(()->{if(!dead)scan(false);},800);h.postDelayed(()->{if(!dead)scan(false);},5000);}};
 private final Runnable tick=new Runnable(){public void run(){if(!dead){refresh();h.postDelayed(this,500);}}};
 @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);getWindow().getDecorView().setSystemUiVisibility(5894);
 songs=Store.read(this,"library");theme();render();
 SessionToken token=new SessionToken(this,new ComponentName(this,PlaybackService.class));
 pending=new MediaController.Builder(this,token).buildAsync();pending.addListener(()->{if(dead)return;try{ctl=pending.get();ctl.addListener(new Player.Listener(){@Override public void onEvents(Player p,Player.Events e){refresh();}@Override public void onPlayerError(PlaybackException ex){if(status!=null)status.setText("無法播放，請重新掃描或選下一首");}});maybeStart();refresh();}catch(Exception e){if(status!=null)status.setText("播放服務連線失敗");}},command->h.post(command));h.post(tick);
 IntentFilter f=new IntentFilter();f.addAction(Intent.ACTION_MEDIA_MOUNTED);f.addAction(Intent.ACTION_MEDIA_UNMOUNTED);f.addAction(Intent.ACTION_MEDIA_REMOVED);f.addDataScheme("file");try{if(Build.VERSION.SDK_INT>=33)registerReceiver(mediaReceiver,f,Context.RECEIVER_EXPORTED);else registerReceiver(mediaReceiver,f);mediaReceiverRegistered=true;}catch(Exception ignored){} if(hasAudio()||!Store.prefs(this).getStringSet("trees",Collections.emptySet()).isEmpty())scan(false);else{scanReady=true;h.post(()->{if(!dead&&!permissionAsked){permissionAsked=true;permission();}});} }
 private boolean hasAudio(){return checkSelfPermission(Build.VERSION.SDK_INT>=33?"android.permission.READ_MEDIA_AUDIO":Manifest.permission.READ_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED;}
 private void permission(){if(hasAudio())scan(true);else requestPermissions(new String[]{Build.VERSION.SDK_INT>=33?"android.permission.READ_MEDIA_AUDIO":Manifest.permission.READ_EXTERNAL_STORAGE},71);}
 @Override public void onRequestPermissionsResult(int req,String[] perms,int[] result){super.onRequestPermissionsResult(req,perms,result);if(req==71&&result.length>0&&result[0]==PackageManager.PERMISSION_GRANTED){scanReady=false;scan(true);}else if(req==71){scanReady=true;maybeStart();}}
 private void maybeStart(){if(ctl==null||!scanReady||!autoPending||userInteracted)return;if(!Store.prefs(this).getBoolean("auto",true)){autoPending=false;return;}if(ctl.getMediaItemCount()>0){autoPending=false;if(!ctl.getPlayWhenReady()){if(ctl.getPlaybackState()==Player.STATE_IDLE)ctl.prepare();if(ctl.getPlaybackState()==Player.STATE_ENDED)ctl.seekToDefaultPosition();ctl.play();}return;}if(songs.isEmpty())return;SharedPreferences p=Store.prefs(this);List<Store.Song> q=new ArrayList<>();Set<String> available=new HashSet<>();for(Store.Song song:songs)available.add(song.uri);if(p.getBoolean("resumeSong",true))for(Store.Song song:Store.read(this,"queue"))if(available.contains(song.uri))q.add(song);if(q.isEmpty())q=new ArrayList<>(songs);String last=p.getBoolean("resumeSong",true)?p.getString("last",""):"";long pos=0;int idx=0;for(int j=0;j<q.size();j++)if(q.get(j).uri.equals(last)){idx=j;if(p.getBoolean("resumePosition",true))pos=p.getLong("pos",0);break;}autoPending=false;setQueue(q,idx,pos,true);}
 @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);if(intent!=null&&Intent.ACTION_MAIN.equals(intent.getAction())&&Store.prefs(this).getBoolean("auto",true)){autoPending=true;userInteracted=false;maybeStart();}}
 @Override protected void onResume(){super.onResume();if(hasAudio()||!Store.prefs(this).getStringSet("trees",Collections.emptySet()).isEmpty())scan(false);if("自動".equals(Store.prefs(this).getString("theme","黑金"))){theme();render();}}
 private void setQueue(List<Store.Song> q,int idx,long pos,boolean start){if(ctl==null||q.isEmpty())return;List<MediaItem> items=new ArrayList<>();for(Store.Song s:q)items.add(s.item());ctl.setMediaItems(items,Math.max(0,Math.min(idx,items.size()-1)),Math.max(0,pos));ctl.setShuffleModeEnabled(Store.prefs(this).getBoolean("shuffle",false));ctl.setRepeatMode(Store.prefs(this).getInt("repeat",Player.REPEAT_MODE_ALL));ctl.prepare();if(start)ctl.play();else ctl.pause();refresh();}
 private void playToggle(){userInteracted=true;autoPending=false;if(ctl==null)return;if(ctl.getMediaItemCount()==0){if(!songs.isEmpty())setQueue(songs,0,0,true);else permission();return;}if(ctl.getPlayWhenReady())ctl.pause();else{if(ctl.getPlaybackState()==Player.STATE_IDLE)ctl.prepare();if(ctl.getPlaybackState()==Player.STATE_ENDED)ctl.seekToDefaultPosition();ctl.play();}refresh();}
 private void scan(boolean user){if(scanning)return;scanning=true;if(status!=null)status.setText("正在掃描音樂…");io.execute(()->{LinkedHashMap<String,Store.Song> map=new LinkedHashMap<>();String err="";try{if(hasAudio()){Uri base=MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;String[] cols={"_id","title","artist","album"};try(Cursor c=getContentResolver().query(base,cols,null,null,"title COLLATE NOCASE")){if(c!=null)while(c.moveToNext()){String id=ContentUris.withAppendedId(base,c.getLong(0)).toString();map.put(id,new Store.Song(id,nonempty(c.getString(1),"未命名歌曲"),nonempty(c.getString(2),"未知演出者"),nonempty(c.getString(3),"")));}}}for(String t:Store.prefs(this).getStringSet("trees",Collections.emptySet())){try{Uri tree=Uri.parse(t);walk(tree,DocumentsContract.getTreeDocumentId(tree),map,0,new HashSet<>());}catch(Exception e){err="部分資料夾無法讀取";}}}catch(Exception e){err="部分音樂無法讀取";}final String error=err;final List<Store.Song> found=new ArrayList<>(map.values());h.post(()->{if(dead)return;scanning=false;if(!found.isEmpty()||error.isEmpty()){songs=found;Store.write(this,"library",songs);}scanReady=true;maybeStart();if(page.equals("搜尋"))populate();else render();if(status!=null)status.setText((error.isEmpty()?"掃描完成":error)+" · "+songs.size()+" 首");if(user)Toast.makeText(this,"找到 "+songs.size()+" 首音樂",Toast.LENGTH_SHORT).show();});});}
 private static String nonempty(String v,String d){return v==null||v.trim().isEmpty()||v.equals("<unknown>")?d:v;}
 private void walk(Uri tree,String doc,Map<String,Store.Song> map,int depth,Set<String> seen){if(depth>24||map.size()>20000||!seen.add(doc))return;Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,doc);String[] cols={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE};try(Cursor c=getContentResolver().query(children,cols,null,null,null)){if(c==null)return;while(c.moveToNext()){String id=c.getString(0),name=nonempty(c.getString(1),"未命名歌曲"),mime=nonempty(c.getString(2),"");if(DocumentsContract.Document.MIME_TYPE_DIR.equals(mime))walk(tree,id,map,depth+1,seen);else if(mime.startsWith("audio/")||name.toLowerCase(Locale.ROOT).matches(".*\\.(mp3|flac|wav|aac|m4a|ogg|opus|wma|aiff|amr)$")){String u=DocumentsContract.buildDocumentUriUsingTree(tree,id).toString();map.put(u,new Store.Song(u,name,"本機資料夾",""));}}}}
 private void chooseFolder(){try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);startActivityForResult(i,72);}catch(Exception e){Toast.makeText(this,"此車機沒有可用的資料夾選擇器",Toast.LENGTH_LONG).show();}}
 @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==72&&result==RESULT_OK&&data!=null&&data.getData()!=null){Uri u=data.getData();try{getContentResolver().takePersistableUriPermission(u,data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION);Set<String> s=new HashSet<>(Store.prefs(this).getStringSet("trees",Collections.emptySet()));s.add(u.toString());Store.prefs(this).edit().putStringSet("trees",s).apply();scan(true);}catch(Exception e){Toast.makeText(this,"未取得持續讀取權限",Toast.LENGTH_LONG).show();}}}
 private int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
 private void theme(){
 champagne="香檳金".equals(Store.prefs(this).getString("theme","冰晶藍"));
 bg=champagne?0xff18191a:0xff101827;panel=champagne?0xff363330:0xff28354c;fg=champagne?0xfff9f0e0:0xfff1f5ff;muted=champagne?0xffc2b9aa:0xffb0bdd2;gold=champagne?0xffffd99a:0xff94bfff;
 }
 private GradientDrawable glass(boolean active,int radius){
 int[] colors=active?(champagne?new int[]{0xffb49a73,0xff514437,0xff302d2b}:new int[]{0xff647fbf,0xff344e83,0xff24324a}):(champagne?new int[]{0xff4d4944,0xff292827,0xff373330}:new int[]{0xff495975,0xff253148,0xff33435f});
 GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,colors);g.setCornerRadius(dp(radius));g.setStroke(dp(1),active?gold:champagne?0xff726554:0xff52627f);return g;
 }
 private void navigate(String target){page=target;filter="";render();}
 private TextView navButton(String icon,String label){
 TextView v=button(icon+"  "+label,()->navigate(label));v.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);v.setPadding(dp(8),0,dp(3),0);v.setTextSize(15);v.setBackground(page.equals(label)?glass(true,12):null);return v;
 }
 private void updateClock(){java.util.Date now=new java.util.Date();if(clock!=null)clock.setText(new java.text.SimpleDateFormat("HH:mm",Locale.TAIWAN).format(now));if(dateLabel!=null)dateLabel.setText(new java.text.SimpleDateFormat("M月d日 EEE",Locale.TAIWAN).format(now));}
 private class WaveView extends View {
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
 WaveView(Context c){super(c);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
 @Override protected void onDraw(Canvas c){
 float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
 int a=champagne?0xff1a1a1b:0xff0f192e,b=champagne?0xff33302c:0xff1c2947;
 p.setShader(new LinearGradient(0,0,w,h,new int[]{a,b,bg},null,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);p.setShader(null);
 p.setShader(new RadialGradient(w*.53f,h*.39f,Math.max(w,h)*.46f,new int[]{champagne?0x555b4b37:0x66405bba,0x00000000},null,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);p.setShader(null);
 for(int j=0;j<3;j++){
 Path wave=new Path();float y=h*(.31f+j*.15f);wave.moveTo(0,y);wave.cubicTo(w*.2f,y-h*.35f,w*.33f,y+h*.35f,w*.52f,y+h*.10f);wave.cubicTo(w*.74f,y-h*.04f,w*.82f,y-h*.33f,w,y-h*.14f);wave.lineTo(w,h);wave.lineTo(0,h);wave.close();
 p.setShader(new LinearGradient(0,y-h*.2f,0,h,new int[]{champagne?0x705e5141:0x70516cba,0x00151a22},null,Shader.TileMode.CLAMP));c.drawPath(wave,p);p.setShader(null);
 Path edge=new Path();edge.moveTo(0,y);edge.cubicTo(w*.2f,y-h*.35f,w*.33f,y+h*.35f,w*.52f,y+h*.10f);edge.cubicTo(w*.74f,y-h*.04f,w*.82f,y-h*.33f,w,y-h*.14f);
 p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));p.setColor(champagne?0x669b8568:0x665d82da);c.drawPath(edge,p);p.setStyle(Paint.Style.FILL);
 }
 }
 }
 private class SpectrumView extends View {
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final boolean mirror;
 SpectrumView(Context c,boolean m){super(c);mirror=m;setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
 @Override protected void onDraw(Canvas c){float w=getWidth(),h=getHeight();float[] bars={.04f,.08f,.13f,.2f,.36f,.22f,.5f,.32f,.73f,.92f,.55f,.33f,.12f};float step=w/(bars.length+1);
 for(int i=0;i<bars.length;i++){float x=step*(i+1),v=bars[mirror?bars.length-1-i:i]*h*.47f;p.setColor(gold);p.setAlpha(85+(int)(bars[mirror?bars.length-1-i:i]*140));float r=Math.max(dp(1),step*.12f);c.drawRoundRect(x-r,h/2-v,x+r,h/2+v,r,r,p);}p.setAlpha(255);}
 }
 private GradientDrawable shape(int c,int r){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(r));return d;}
 private LinearLayout col(){LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.VERTICAL);return x;}
 private LinearLayout row(){LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.HORIZONTAL);x.setGravity(Gravity.CENTER_VERTICAL);return x;}
 private TextView txt(String s,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(null,Typeface.BOLD);return v;}
 private TextView button(String s,Runnable action){TextView v=txt(s,18,fg,true);v.setGravity(Gravity.CENTER);v.setMinHeight(dp(48));v.setMaxLines(1);v.setEllipsize(TextUtils.TruncateAt.END);v.setPadding(dp(6),dp(4),dp(6),dp(4));v.setBackground(shape(panel,12));v.setOnClickListener(w->action.run());v.setFocusable(true);return v;}
 private void add(LinearLayout p,View v,int w,int height,float weight){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(w<0?w:dp(w),height<0?height:dp(height),weight);lp.setMargins(dp(4),dp(3),dp(4),dp(3));p.addView(v,lp);}
 private void render(){
 title=artist=time=play=heart=shuffle=repeat=status=clock=dateLabel=endTime=quickHeart=null;seek=null;list=null;artwork=null;artworkId="";artworkGeneration++;
 root=col();root.setPadding(dp(8),dp(5),dp(8),dp(7));root.setBackgroundColor(bg);setContentView(root);
 if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{Insets in=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(dp(8)+in.left,dp(5)+in.top,dp(8)+in.right,dp(7)+in.bottom);return i;});
 int sh=getResources().getConfiguration().screenHeightDp,sw=getResources().getConfiguration().screenWidthDp;
 boolean compact=sh<390;int railWidth=Math.max(96,Math.min(150,(int)(sw*.143f)));
 LinearLayout main=row();main.setGravity(Gravity.TOP);tight(root,main,-1,0,1,0,0);
 LinearLayout rail=col();rail.setPadding(dp(3),0,dp(5),0);rail.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{champagne?0xff292726:0xff1a263b,bg}));
 clock=txt("",compact?22:27,fg,true);clock.setGravity(Gravity.CENTER);tight(rail,clock,-1,-2,0,0,1);
 dateLabel=txt("",compact?10:13,muted,false);dateLabel.setGravity(Gravity.CENTER);tight(rail,dateLabel,-1,-2,0,0,1);
 String[] labels={"首頁","音樂庫","搜尋","播放清單","設定"},icons={"⌂","♫","⌕","☷","⚙"};
 for(int n=0;n<labels.length;n++){TextView v=navButton(icons[n],labels[n]);v.setMinHeight(0);tight(rail,v,-1,0,1,1,2);}
 tight(main,rail,railWidth,-1,0,0,0);
 FrameLayout surface=new FrameLayout(this);surface.addView(new WaveView(this),new FrameLayout.LayoutParams(-1,-1));LinearLayout content=col();content.setPadding(dp(10),dp(2),dp(5),0);surface.addView(content,new FrameLayout.LayoutParams(-1,-1));tight(main,surface,0,-1,1,0,0);
 LinearLayout top=row();TextView brand=txt("♫  bmusi",compact?19:24,fg,true);tight(top,brand,-2,-2,0,1,0);top.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));status=txt("離線音樂",12,muted,false);tight(top,status,-2,-2,0,1,0);tight(content,top,-1,compact?28:36,0,0,0);
 body=col();tight(content,body,-1,0,1,0,0);
 if(page.equals("首頁"))home();else if(page.equals("設定"))settings();else library();
 if(page.equals("首頁"))transport(compact);
 updateClock();refresh();
 }
 private TextView transportButton(String text,Runnable action,boolean primary,int size){
 TextView v=button(text,action);v.setSingleLine(false);v.setMaxLines(2);v.setMinHeight(0);v.setTextSize(size);v.setPadding(dp(3),0,dp(3),0);v.setBackground(glass(primary,primary?48:18));return v;
 }
 private void transport(boolean compact){
 LinearLayout bar=row();bar.setPadding(dp(5),dp(4),dp(5),dp(4));bar.setBackground(glass(false,22));int size=compact?13:17;
 shuffle=transportButton("⤨\n隨機播放",()->{if(ctl!=null){ctl.setShuffleModeEnabled(!ctl.getShuffleModeEnabled());refresh();}},false,size);
 TextView prev=transportButton("⏮\n上一首",()->{if(ctl!=null)ctl.seekToPreviousMediaItem();},false,size);
 play=transportButton("▶",this::playToggle,true,compact?34:44);play.setContentDescription("播放或暫停");
 TextView next=transportButton("⏭\n下一首",()->{if(ctl!=null)ctl.seekToNextMediaItem();},false,size);
 repeat=transportButton("↻\n清單循環",()->{if(ctl!=null){ctl.setRepeatMode((ctl.getRepeatMode()+1)%3);refresh();}},false,size);
 heart=transportButton("♡\n我的最愛",this::toggleFavorite,false,size);
 TextView[] items={shuffle,prev,play,next,repeat,heart};for(int i=0;i<items.length;i++)tight(bar,items[i],0,-1,i==2?.85f:1f,3,2);
 tight(root,bar,-1,compact?74:100,0,1,3);
 }
 private void toggleFavorite(){if(ctl!=null&&ctl.getCurrentMediaItem()!=null)Store.favorite(this,ctl.getCurrentMediaItem().mediaId);refresh();}
 private void tight(LinearLayout parent,View child,int width,int height,float weight,int horizontal,int vertical){
 LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(width<0?width:dp(width),height<0?height:dp(height),weight);
 lp.setMargins(dp(horizontal),dp(vertical),dp(horizontal),dp(vertical));parent.addView(child,lp);
 }
 private void home(){
 int sh=getResources().getConfiguration().screenHeightDp;boolean compact=sh<390;
 LinearLayout visual=row();visual.setGravity(Gravity.CENTER);
 tight(visual,new SpectrumView(this,false),0,-1,1,0,0);
 artwork=new VinylArtworkView(this);artwork.setContentDescription("黑膠唱盤與專輯封面");tight(visual,artwork,0,-1,1.45f,0,0);
 tight(visual,new SpectrumView(this,true),0,-1,1,0,0);
 tight(body,visual,-1,0,1,0,0);
 LinearLayout meta=row();LinearLayout names=col();names.setGravity(Gravity.CENTER);title=txt("尚未選擇音樂",compact?19:27,fg,true);title.setGravity(Gravity.CENTER);title.setSingleLine(true);title.setEllipsize(TextUtils.TruncateAt.END);tight(names,title,-1,-2,0,1,0);
 artist=txt("先掃描或加入資料夾",compact?12:16,muted,false);artist.setGravity(Gravity.CENTER);artist.setSingleLine(true);artist.setEllipsize(TextUtils.TruncateAt.END);tight(names,artist,-1,-2,0,1,0);
 tight(meta,names,0,-2,1,0,0);
 quickHeart=transportButton("♡",this::toggleFavorite,false,22);quickHeart.setContentDescription("收藏目前歌曲");tight(meta,quickHeart,48,48,0,3,0);
 TextView queue=transportButton("☷",()->{page="播放清單";filter="queue";render();},false,22);queue.setContentDescription("目前播放清單");tight(meta,queue,48,48,0,3,0);
 tight(body,meta,-1,compact?48:62,0,0,0);
 LinearLayout progress=row();time=txt("00:00",compact?11:14,muted,false);endTime=txt("00:00",compact?11:14,muted,false);time.setSingleLine(true);endTime.setSingleLine(true);tight(progress,time,-2,-2,0,3,0);
 seek=new SeekBar(this);seek.setMax(1000);seek.setProgressTintList(android.content.res.ColorStateList.valueOf(gold));seek.setThumbTintList(android.content.res.ColorStateList.valueOf(fg));seek.setContentDescription("播放進度");
 seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){dragging=true;}public void onProgressChanged(SeekBar b,int p,boolean user){}public void onStopTrackingTouch(SeekBar b){if(ctl!=null&&ctl.getDuration()>0)ctl.seekTo(ctl.getDuration()*b.getProgress()/1000);dragging=false;}});
 tight(progress,seek,0,-1,1,1,0);tight(progress,endTime,-2,-2,0,3,0);tight(body,progress,-1,compact?30:40,0,4,0);
 }
 private final class VinylArtworkView extends ImageView {
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
 VinylArtworkView(Context c){super(c);setScaleType(ScaleType.FIT_CENTER);}
 @Override protected void onDraw(Canvas c){
 float cx=getWidth()/2f,cy=getHeight()/2f,r=Math.min(cx,cy)*.87f;if(r<=1)return;
 p.setStyle(Paint.Style.FILL);p.setShader(new RadialGradient(cx,cy,r*1.14f,new int[]{0x00000000,0x00000000,champagne?0x55ffd293:0x5596bcff,0x00000000},new float[]{0f,.73f,.88f,1f},Shader.TileMode.CLAMP));c.drawCircle(cx,cy,r*1.14f,p);
 p.setShader(new SweepGradient(cx,cy,new int[]{0xff080b12,0xff202736,0xff68758a,0xff131820,0xff080b12,0xff252b35,0xff515e74,0xff080b12},null));c.drawCircle(cx,cy,r,p);p.setShader(null);
 p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1f,dp(1)*.55f));for(int k=0;k<31;k++){p.setColor(k%4==0?0x667e899b:0x334b566a);c.drawCircle(cx,cy,r*(.52f+k*.0145f),p);}
 p.setColor(gold);p.setStrokeWidth(dp(2));c.drawCircle(cx,cy,r*.99f,p);p.setStyle(Paint.Style.FILL);
 float label=r*.48f;p.setColor(0xff10131b);c.drawCircle(cx,cy,label+dp(3),p);
 Drawable art=getDrawable();
 int save=c.save();Path clip=new Path();clip.addCircle(cx,cy,label,Path.Direction.CW);c.clipPath(clip);
 if(art!=null&&art.getIntrinsicWidth()>0&&art.getIntrinsicHeight()>0){
 float aw=art.getIntrinsicWidth(),ah=art.getIntrinsicHeight(),scale=(label*2+2)/Math.min(aw,ah);int hw=(int)Math.ceil(aw*scale/2),hh=(int)Math.ceil(ah*scale/2);art.setBounds(Math.round(cx)-hw,Math.round(cy)-hh,Math.round(cx)+hw,Math.round(cy)+hh);art.draw(c);
 }else{
 p.setShader(new LinearGradient(0,cy-label,0,cy+label,new int[]{champagne?0xff837f90:0xff5269b5,champagne?0xffffc58b:0xfff5a0bb,0xff253c66},null,Shader.TileMode.CLAMP));c.drawCircle(cx,cy,label,p);p.setShader(null);Path mountains=new Path();mountains.moveTo(cx-label,cy+label*.3f);mountains.lineTo(cx-label*.4f,cy-label*.08f);mountains.lineTo(cx,cy+label*.22f);mountains.lineTo(cx+label*.45f,cy-label*.18f);mountains.lineTo(cx+label,cy+label*.3f);mountains.lineTo(cx+label,cy+label);mountains.lineTo(cx-label,cy+label);mountains.close();p.setColor(0xff263a58);c.drawPath(mountains,p);
 }
 c.restoreToCount(save);
 }
 }
 private void loadArtwork(MediaItem m){if(artwork==null)return;String id=m==null?"":m.mediaId;if(id.equals(artworkId))return;artworkId=id;int g=++artworkGeneration;artwork.setImageDrawable(null);if(id.isEmpty())return;artIo.execute(()->{android.graphics.Bitmap bitmap=null;android.media.MediaMetadataRetriever retriever=new android.media.MediaMetadataRetriever();try{retriever.setDataSource(this,Uri.parse(id));byte[] bytes=retriever.getEmbeddedPicture();if(bytes!=null){android.graphics.BitmapFactory.Options opt=new android.graphics.BitmapFactory.Options();opt.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);opt.inSampleSize=1;while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>1000)opt.inSampleSize*=2;opt.inJustDecodeBounds=false;bitmap=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);}}catch(Exception ignored){}finally{try{retriever.release();}catch(Exception ignored){}}final android.graphics.Bitmap result=bitmap;h.post(()->{if(!dead&&artwork!=null&&g==artworkGeneration)artwork.setImageBitmap(result);});});}
 private void library(){LinearLayout tools=row();if(page.equals("音樂庫")){add(tools,button("搜尋",()->{page="搜尋";filter="";render();}),0,48,1);add(tools,button("掃描本機",this::permission),0,48,1);add(tools,button("加入 USB／資料夾",this::chooseFolder),0,48,1);}else if(page.equals("搜尋")){EditText search=new EditText(this);search.setSingleLine();search.setTextColor(fg);search.setHintTextColor(muted);search.setTextSize(20);search.setHint("搜尋歌曲、歌手、專輯（停車時操作）");search.setText(filter);add(tools,search,-1,50,0);search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int count,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){filter=s.toString();populate();}public void afterTextChanged(Editable e){}});}else{add(tools,button("我的最愛",()->{filter="fav";populate();}),0,48,1);add(tools,button("目前播放清單",()->{filter="queue";populate();}),0,48,1);add(tools,button("全部歌曲",()->{filter="";populate();}),0,48,1);}add(body,tools,-1,-2,0);ScrollView scroll=new ScrollView(this);list=col();scroll.addView(list);add(body,scroll,-1,0,1);populate();LinearLayout mini=row();add(mini,button("⏮",()->{if(ctl!=null)ctl.seekToPreviousMediaItem();}),54,48,0);play=button("▶",this::playToggle);add(mini,play,58,48,0);add(mini,button("⏭",()->{if(ctl!=null)ctl.seekToNextMediaItem();}),54,48,0);title=txt("尚未播放",17,fg,true);title.setMaxLines(1);add(mini,title,0,48,1);add(body,mini,-1,-2,0);}
 private void populate(){if(list==null)return;list.removeAllViews();List<Store.Song> selected=new ArrayList<>();String f=filter.toLowerCase(Locale.ROOT);Set<String> fav=Store.favorites(this);List<Store.Song> src=page.equals("播放清單")&&filter.equals("queue")&&ctl!=null?Store.queue(ctl):songs;for(Store.Song s:src){if(page.equals("播放清單")&&filter.equals("fav")&&!fav.contains(s.uri))continue;if(page.equals("搜尋")&&!(s.title+" "+s.artist+" "+s.album).toLowerCase(Locale.ROOT).contains(f))continue;selected.add(s);}if(selected.isEmpty()){add(list,txt("沒有歌曲。請至音樂庫掃描本機或加入資料夾。",18,muted,false),-1,-2,0);return;}for(int i=0;i<selected.size();i++){Store.Song s=selected.get(i);final int n=i;LinearLayout r=row();r.setBackground(shape(panel,10));TextView name=txt(s.title+"  ·  "+s.artist,17,fg,false);name.setSingleLine(true);name.setEllipsize(TextUtils.TruncateAt.END);name.setGravity(Gravity.CENTER_VERTICAL);name.setOnClickListener(v->{userInteracted=true;autoPending=false;setQueue(selected,n,0,true);page="首頁";render();});add(r,name,0,52,1);add(r,button(fav.contains(s.uri)?"♥":"♡",()->{Store.favorite(this,s.uri);populate();}),54,48,0);add(r,button("▶",()->{userInteracted=true;autoPending=false;setQueue(selected,n,0,true);page="首頁";render();}),54,48,0);add(list,r,-1,-2,0);}}
 private void settings(){ScrollView scroll=new ScrollView(this);LinearLayout content=col();scroll.addView(content);Switch auto=new Switch(this);auto.setText("啟動後自動播放（首次需授權音樂）");auto.setTextSize(19);auto.setTextColor(fg);auto.setChecked(Store.prefs(this).getBoolean("auto",true));auto.setOnCheckedChangeListener((b,v)->Store.prefs(this).edit().putBoolean("auto",v).apply());add(content,auto,-1,54,0);addToggle(content,"恢復上次歌曲","resumeSong",true);addToggle(content,"記憶上次播放進度","resumePosition",true);addToggle(content,"啟動音量保護（限制播放器初始增益）","volumeGuard",true);addToggle(content,"播放音量淡入","fadeIn",true);add(content,txt("介面主題",18,muted,true),-1,-2,0);LinearLayout themes=row();for(String t:new String[]{"冰晶藍","香檳金"})add(themes,button(t,()->{Store.prefs(this).edit().putString("theme",t).apply();theme();render();}),0,48,1);add(content,themes,-1,-2,0);LinearLayout vol=row();add(vol,txt("音樂音量",18,fg,true),-2,-2,0);android.media.AudioManager am=(android.media.AudioManager)getSystemService(AUDIO_SERVICE);SeekBar volume=new SeekBar(this);volume.setMax(am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC));volume.setProgress(am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC));volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int p,boolean user){if(user)try{am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,p,0);}catch(Exception ignored){}}});add(vol,volume,0,48,1);add(content,vol,-1,-2,0);add(content,txt("bmusi 1.0.0 · 本機音樂播放器\n開機自啟由安卓盒設定；方向盤控制取決於盒子是否傳送媒體按鍵。請停車後管理歌曲及設定。",15,muted,false),-1,-2,0);add(body,scroll,-1,0,1);}
 private void addToggle(LinearLayout content,String label,String key,boolean def){Switch sw=new Switch(this);sw.setText(label);sw.setTextSize(18);sw.setTextColor(fg);sw.setChecked(Store.prefs(this).getBoolean(key,def));sw.setOnCheckedChangeListener((b,v)->Store.prefs(this).edit().putBoolean(key,v).apply());add(content,sw,-1,54,0);}
 private void refresh(){updateClock();if(ctl==null)return;MediaItem m=ctl.getCurrentMediaItem();loadArtwork(m);if(status!=null&&!scanning)status.setText(ctl.isPlaying()?"● 播放中":autoPending?"等待音樂來源":Store.prefs(this).getBoolean("auto",true)?"自動播放已啟用":"手動播放");if(title!=null)title.setText(m==null?"尚未選擇音樂":Store.str(ctl.getMediaMetadata().title));if(artist!=null)artist.setText(m==null?"先掃描或加入資料夾":Store.str(ctl.getMediaMetadata().artist));if(play!=null)play.setText(ctl.getPlayWhenReady()?"Ⅱ":"▶");if(heart!=null)heart.setText(m!=null&&Store.favorites(this).contains(m.mediaId)?"♥\n我的最愛":"♡\n我的最愛");if(heart!=null)heart.setTextColor(m!=null&&Store.favorites(this).contains(m.mediaId)?gold:fg);if(quickHeart!=null){quickHeart.setText(m!=null&&Store.favorites(this).contains(m.mediaId)?"♥":"♡");quickHeart.setTextColor(m!=null&&Store.favorites(this).contains(m.mediaId)?gold:fg);}if(shuffle!=null)shuffle.setTextColor(ctl.getShuffleModeEnabled()?gold:muted);if(repeat!=null){repeat.setText(ctl.getRepeatMode()==1?"↻\n單曲循環":ctl.getRepeatMode()==2?"↻\n清單循環":"↻\n不循環");repeat.setTextColor(ctl.getRepeatMode()==0?muted:gold);}long duration=ctl.getDuration(),pos=ctl.getCurrentPosition();if(time!=null)time.setText(fmt(pos));if(endTime!=null)endTime.setText(fmt(duration));if(seek!=null&&!dragging)seek.setProgress(duration>0?(int)Math.min(1000,pos*1000/duration):0);}
 private String fmt(long x){long sec=Math.max(0,x)/1000;return String.format(Locale.ROOT,"%02d:%02d",sec/60,sec%60);}
 @Override protected void onDestroy(){dead=true;h.removeCallbacksAndMessages(null);io.shutdownNow();if(mediaReceiverRegistered)try{unregisterReceiver(mediaReceiver);}catch(Exception ignored){}artIo.shutdownNow();if(pending!=null)MediaController.releaseFuture(pending);super.onDestroy();}
}
