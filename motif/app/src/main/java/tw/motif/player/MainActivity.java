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
 private LinearLayout root,body,list; private TextView title,artist,time,play,heart,shuffle,repeat,status; private SeekBar seek; private TextView clock, dateLabel, endTime, quickHeart; private boolean champagne; private SkinDashboard skinDashboard; private Bitmap blueSkin,goldSkin; private int lastEffectiveLight=-1; private TextView lightStatus;
 private String page="首頁",filter=""; private boolean dragging=false,scanning=false,dead=false,initial=true;
 private int bg,panel,fg,muted,gold; private boolean scanReady=false, permissionAsked=false, autoPending=true, userInteracted=false; private ImageView artwork; private String artworkId=""; private int artworkGeneration=0; private final ExecutorService artIo=Executors.newSingleThreadExecutor(); private boolean mediaReceiverRegistered=false; private final BroadcastReceiver mediaReceiver=new BroadcastReceiver(){public void onReceive(Context c,Intent i){h.postDelayed(()->{if(!dead)scan(false);},800);h.postDelayed(()->{if(!dead)scan(false);},5000);}};
 private final Runnable tick=new Runnable(){public void run(){if(!dead){refresh();h.postDelayed(this,500);}}};
 @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);applyFullscreen();
 songs=Store.read(this,"library");theme();render();
 SessionToken token=new SessionToken(this,new ComponentName(this,PlaybackService.class));
 pending=new MediaController.Builder(this,token).buildAsync();pending.addListener(()->{if(dead)return;try{ctl=pending.get();ctl.addListener(new Player.Listener(){@Override public void onEvents(Player p,Player.Events e){refresh();}@Override public void onPlayerError(PlaybackException ex){if(status!=null)status.setText("無法播放，請重新掃描或選下一首");}});maybeStart();refresh();}catch(Exception e){if(status!=null)status.setText("播放服務連線失敗");}},command->h.post(command));h.post(tick);
 IntentFilter f=new IntentFilter();f.addAction(Intent.ACTION_MEDIA_MOUNTED);f.addAction(Intent.ACTION_MEDIA_UNMOUNTED);f.addAction(Intent.ACTION_MEDIA_REMOVED);f.addDataScheme("file");try{if(Build.VERSION.SDK_INT>=33)registerReceiver(mediaReceiver,f,Context.RECEIVER_EXPORTED);else registerReceiver(mediaReceiver,f);mediaReceiverRegistered=true;}catch(Exception ignored){} if(hasAudio()||!Store.prefs(this).getStringSet("trees",Collections.emptySet()).isEmpty())scan(false);else{scanReady=true;h.post(()->{if(!dead&&!permissionAsked){permissionAsked=true;permission();}});} }
 private void applyFullscreen(){
 Window w=getWindow();w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
 if(Build.VERSION.SDK_INT>=28){WindowManager.LayoutParams lp=w.getAttributes();lp.layoutInDisplayCutoutMode=Build.VERSION.SDK_INT>=30?WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS:WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;w.setAttributes(lp);}
 w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
 if(Build.VERSION.SDK_INT>=30){w.setDecorFitsSystemWindows(false);WindowInsetsController c=w.getInsetsController();if(c!=null){c.hide(WindowInsets.Type.systemBars());c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);}}
 }
 @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus&&!"搜尋".equals(page))applyFullscreen();}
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
 champagne="香檳金".equals(Store.prefs(this).getString("theme","石墨藍黑・冷銀藍"));
 bg=champagne?0xff18191a:0xff01070d;panel=champagne?0xff363330:0xff0b1e2e;fg=champagne?0xfff9f0e0:0xfff2f5f8;muted=champagne?0xffc2b9aa:0xffcfd2d6;gold=champagne?0xffffd99a:0xff729dbb;
 }
 private GradientDrawable glass(boolean active,int radius){
 int[] colors=active?(champagne?new int[]{0xffb49a73,0xff514437,0xff302d2b}:new int[]{0xff29465d,0xff0b1e2e,0xff08121c}):(champagne?new int[]{0xff4d4944,0xff292827,0xff373330}:new int[]{0xff29465d,0xff0b1e2e,0xff112536});
 GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,colors);g.setCornerRadius(dp(radius));g.setStroke(dp(1),active?gold:champagne?0xff726554:0xff729dbb);return g;
 }
 // Window-only brightness; never writes Android system settings.
 private boolean nightNow(){int hour=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);return hour>=18||hour<6;}
 private int effectiveLight(){SharedPreferences p=Store.prefs(this);boolean automatic=p.getBoolean("light_auto",false);return Math.max(20,Math.min(100,automatic?p.getInt(nightNow()?"light_night":"light_day",nightNow()?35:75):p.getInt("light_manual",65)));}
 private void applyPlayerLight(){int level=effectiveLight();if(level!=lastEffectiveLight){WindowManager.LayoutParams lp=getWindow().getAttributes();lp.screenBrightness=level/100f;getWindow().setAttributes(lp);lastEffectiveLight=level;}if(lightStatus!=null){String mode=Store.prefs(this).getBoolean("light_auto",false)?(nightNow()?"自動夜間":"自動日間"):"手動";lightStatus.setText(mode+" · "+level+"%");}}
 private void brightnessRow(LinearLayout parent,String name,String key,int initial){
 LinearLayout row=row();TextView label=txt(name,17,fg,true),value=txt("",16,fg,false);SeekBar slider=new SeekBar(this);slider.setMax(80);slider.setProgress(Math.max(0,Math.min(80,Store.prefs(this).getInt(key,initial)-20)));value.setText((slider.getProgress()+20)+"%");slider.setContentDescription(name);slider.setProgressTintList(android.content.res.ColorStateList.valueOf(gold));slider.setThumbTintList(android.content.res.ColorStateList.valueOf(gold));
 add(row,label,100,48,0);add(row,slider,0,48,1);add(row,value,55,48,0);add(parent,row,-1,-2,0);
 slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int v,boolean user){value.setText((v+20)+"%");if(user){Store.prefs(MainActivity.this).edit().putInt(key,v+20).apply();applyPlayerLight();if(skinDashboard!=null){skinDashboard.canvasView.invalidate();for(View target:skinDashboard.hits)target.invalidate();}}}});
 }
 private int decorLevel(){SharedPreferences p=Store.prefs(this);return Math.max(20,Math.min(100,p.getInt("decor_light",60)));}
 private int dimDecorColor(int color){if(champagne)return color;float f=decorLevel()/60f;return Color.argb(Color.alpha(color),Math.min(255,Math.round(Color.red(color)*f)),Math.min(255,Math.round(Color.green(color)*f)),Math.min(255,Math.round(Color.blue(color)*f)));}
 private ColorFilter decorFilter(){if(decorLevel()==60)return graphiteFilter;float f=decorLevel()/60f;ColorMatrix m=new ColorMatrix();m.setSaturation(.65f);m.postConcat(new ColorMatrix(new float[]{.54f*f,0,0,0,0,0,.60f*f,0,0,1,0,.08f*f,.52f*f,0,2,0,0,0,1,0}));return new ColorMatrixColorFilter(m);}
 private void brightnessSettings(LinearLayout content){
 add(content,txt("車機介面亮度（僅 bmusi）",19,fg,true),-1,-2,0);
 lightStatus=txt("",16,muted,false);add(content,lightStatus,-1,-2,0);
 Switch automatic=new Switch(this);automatic.setText("自動日夜亮度（06:00–18:00 日間）");automatic.setTextSize(17);automatic.setTextColor(fg);automatic.setChecked(Store.prefs(this).getBoolean("light_auto",false));add(content,automatic,-1,50,0);
 brightnessRow(content,"裝飾光效","decor_light",60);brightnessRow(content,"手動亮度","light_manual",65);brightnessRow(content,"日間亮度","light_day",75);brightnessRow(content,"夜間亮度","light_night",35);
 automatic.setOnCheckedChangeListener((b,on)->{Store.prefs(this).edit().putBoolean("light_auto",on).apply();applyPlayerLight();});
 add(content,button("恢復預設亮度",()->{Store.prefs(this).edit().remove("decor_light").remove("light_manual").remove("light_day").remove("light_night").putBoolean("light_auto",false).apply();applyPlayerLight();if(skinDashboard!=null)skinDashboard.showPanel();}),-1,48,0);
 add(content,txt("裝飾光效調整藍色主題的圖片光澤，不影響文字及專輯封面。手動／自動模式控制視窗亮度；部分車機韌體可能忽略視窗亮度設定。",14,muted,false),-1,-2,0);applyPlayerLight();
 }
 // Darken and desaturate only decorative blue artwork, leaving album art and live text unchanged.
 private final ColorFilter graphiteFilter=makeGraphiteFilter();
 private static ColorFilter makeGraphiteFilter(){
 ColorMatrix m=new ColorMatrix();m.setSaturation(.65f);
 // .60 luminance plus restrained blue/cyan bias; high blue values softened further.
 m.postConcat(new ColorMatrix(new float[]{.54f,0,0,0,0,0,.60f,0,0,1,0,.08f,.52f,0,2,0,0,0,1,0}));
 return new ColorMatrixColorFilter(m);
 }
 private ColorFilter midnightFilter(){return decorFilter();}
 private void navigate(String target){page=target;filter="";if(skinDashboard!=null)skinDashboard.showPanel();else render();}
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
 root=null;body=null;skinDashboard=new SkinDashboard(this);setContentView(skinDashboard);skinDashboard.showPanel();refresh();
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
 private Bitmap loadSkin(){
 Bitmap bitmap=champagne?goldSkin:blueSkin;
 if(bitmap==null)try(java.io.InputStream input=getAssets().open(champagne?"bmusi_gold.jpg":"bmusi_blue.jpg")){
 bitmap=BitmapFactory.decodeStream(input);if(champagne)goldSkin=bitmap;else blueSkin=bitmap;
 }catch(java.io.IOException ignored){}
 return bitmap;
 }
 // Image-based full screen dashboard. Only decorative pixels are baked in. Native, focusable controls sit over the artwork.
 private final class SkinDashboard extends FrameLayout {
 final DashboardCanvas canvasView;final ArrayList<View> hits=new ArrayList<>();final ArrayList<float[]> boxes=new ArrayList<>();final Bitmap skin;final LinearLayout inlinePanel;final ArrayList<View> homeOnly=new ArrayList<>();
 SkinDashboard(Context context){super(context);setBackgroundColor(bg);skin=loadSkin();canvasView=new DashboardCanvas(context);addView(canvasView,new FrameLayout.LayoutParams(-1,-1));artwork=new ImageView(context);
 hit("首頁",10,106,177,192,()->navigate("首頁"));
 hit("音樂庫",10,229,177,315,()->navigate("音樂庫"));
 hit("搜尋",10,352,177,438,()->navigate("搜尋"));
 hit("播放清單",10,475,177,561,()->navigate("播放清單"));
 hit("設定",10,598,177,684,()->navigate("設定"));
 hit("收藏目前歌曲",1046,344,1131,425,()->toggleFavorite());
 hit("目前播放清單",1161,344,1246,425,()->{page="播放清單";filter="queue";showPanel();});
 hit("隨機播放",39,552,245,679,()->{if(ctl!=null){ctl.setShuffleModeEnabled(!ctl.getShuffleModeEnabled());refresh();}});
 hit("上一首",263,552,462,679,()->{if(ctl!=null)ctl.seekToPreviousMediaItem();});
 hit("播放或暫停",501,535,661,693,()->playToggle());
 hit("下一首",698,552,883,679,()->{if(ctl!=null)ctl.seekToNextMediaItem();});
 hit("循環模式",900,552,1064,679,()->{if(ctl!=null){ctl.setRepeatMode((ctl.getRepeatMode()+1)%3);refresh();}});
 hit("我的最愛",1082,552,1248,679,()->toggleFavorite());
 seek=new SeekBar(context);seek.setMax(1000);seek.setPadding(0,0,0,0);seek.setProgressDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));seek.setThumb(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));seek.setThumbOffset(0);seek.setBackground(null);seek.setContentDescription("播放進度");
 seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
 public void onStartTrackingTouch(SeekBar b){dragging=true;}
 public void onProgressChanged(SeekBar b,int value,boolean user){if(user)canvasView.invalidate();}
 public void onStopTrackingTouch(SeekBar b){if(ctl!=null&&ctl.getDuration()>0)ctl.seekTo(ctl.getDuration()*b.getProgress()/1000);dragging=false;canvasView.invalidate();}
 });
 hits.add(seek);boxes.add(new float[]{335,456,1105,504});addView(seek,new FrameLayout.LayoutParams(1,1));homeOnly.add(hits.get(5));homeOnly.add(hits.get(6));homeOnly.add(seek);
 inlinePanel=col();inlinePanel.setPadding(dp(8),dp(4),dp(8),dp(4));inlinePanel.setBackground(shape(bg,12));addView(inlinePanel,new FrameLayout.LayoutParams(1,1));
 }
 void showPanel(){
 boolean home="首頁".equals(page);for(View v:homeOnly)v.setVisibility(home?View.VISIBLE:View.GONE);inlinePanel.removeAllViews();lightStatus=null;list=null;title=artist=time=play=heart=shuffle=repeat=status=clock=dateLabel=endTime=quickHeart=null;
 inlinePanel.setVisibility(home?View.GONE:View.VISIBLE);body=inlinePanel;if(!home){if("設定".equals(page))settings();else library();}requestLayout();canvasView.invalidate();for(View v:hits)v.invalidate();refresh();
 }
 private void hit(String desc,float left,float top,float right,float bottom,Runnable action){
 android.widget.Button b=new CrispButton(MainActivity.this,desc,left<180&&!(top>=528&&left>=30),top<528&&left>180);b.setText("");b.setContentDescription(desc);b.setBackgroundColor(Color.TRANSPARENT);b.setMinWidth(0);b.setMinHeight(0);b.setMinimumWidth(0);b.setMinimumHeight(0);b.setPadding(0,0,0,0);b.setFocusable(true);b.setOnClickListener(v->{action.run();canvasView.invalidate();});hits.add(b);boxes.add(new float[]{left,top,right,bottom});addView(b,new FrameLayout.LayoutParams(1,1));
 }
 float dockX(float x){float left=map(193,false);return left+(virtualWidth()-left)*x/1280f;}
 float virtualWidth(){return getHeight()>0?getWidth()*720f/getHeight():1280f;}
 float map(float x,boolean bottom){
 float width=virtualWidth(),center=bottom?580f:688f,half=bottom?85f:175f,dst=center*width/1280f;
 float safeHalf=Math.min(half,Math.min(dst,width-dst)*.72f),left=center-half,right=center+half;
 if(x<left)return x/left*(dst-safeHalf);
 if(x>right)return dst+safeHalf+(x-right)/(1280f-right)*(width-dst-safeHalf);
 return dst+(x-center)*safeHalf/half;
 }
 @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
 int w=r-l,h=b-t;canvasView.layout(0,0,w,h);float scale=h/720f;
 for(int n=0;n<hits.size();n++){float[] q=boxes.get(n);boolean lower=q[1]>=528&&q[0]>=30;int x1=Math.round((lower?dockX(q[0]):map(q[0],false))*scale),x2=Math.round((lower?dockX(q[2]):map(q[2],false))*scale),y1=Math.round(q[1]*scale),y2=Math.round(q[3]*scale);
 View v=hits.get(n);v.measure(MeasureSpec.makeMeasureSpec(Math.max(1,x2-x1),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(Math.max(1,y2-y1),MeasureSpec.EXACTLY));v.layout(x1,y1,x2,y2);}
 int x1=Math.round(map(201,false)*scale),x2=w-Math.round(12*scale),y1=Math.round(82*scale),y2=Math.round(522*scale);
 inlinePanel.measure(MeasureSpec.makeMeasureSpec(Math.max(1,x2-x1),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(Math.max(1,y2-y1),MeasureSpec.EXACTLY));inlinePanel.layout(x1,y1,x2,y2);
 }
 private final class CrispButton extends android.widget.Button {
 final String label;final boolean nav,quick;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
 CrispButton(Context context,String label,boolean nav,boolean quick){super(context);this.label=label;this.nav=nav;this.quick=quick;}
 void line(Canvas c,float... xy){Path a=new Path();a.moveTo(xy[0],xy[1]);for(int i=2;i<xy.length;i+=2)a.lineTo(xy[i],xy[i+1]);c.drawPath(a,p);}
 void glyph(Canvas c,String name,float x,float y,float size,int color,boolean favorite){
 c.save();c.translate(x,y);c.scale(size/48,size/48);p.setColor(color);p.setStrokeWidth(3.4f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.STROKE);
 switch(name){
 case "首頁":line(c,-21,-3,0,-21,21,-3);line(c,-15,-7,-15,20,-5,20,-5,6,5,6,5,20,15,20,15,-7);break;
 case "音樂庫":line(c,-10,11,-10,-18,17,-24,17,5);line(c,-10,-10,17,-16);p.setStyle(Paint.Style.FILL);c.drawOval(-25,7,-8,20,p);c.drawOval(2,1,19,14,p);break;
 case "搜尋":c.drawCircle(-4,-5,15,p);line(c,7,7,21,21);break;
 case "播放清單":case "目前播放清單":line(c,-20,-15,19,-15);line(c,-20,-2,4,-2);line(c,-20,11,1,11);p.setStyle(Paint.Style.FILL);Path q=new Path();q.moveTo(8,0);q.lineTo(23,10);q.lineTo(8,20);q.close();c.drawPath(q,p);break;
 case "設定":Path gear=new Path();for(int n=0;n<32;n++){double ang=n*Math.PI/16;float r=(n%4==0||n%4==3)?16:21;float px=(float)Math.cos(ang)*r,py=(float)Math.sin(ang)*r;if(n==0)gear.moveTo(px,py);else gear.lineTo(px,py);}gear.close();c.drawPath(gear,p);c.drawCircle(0,0,7,p);break;
 case "隨機播放":line(c,-22,-15,-12,-15,11,15,22,15);line(c,-22,15,-12,15,11,-15,22,-15);line(c,15,-22,22,-15,15,-8);line(c,15,8,22,15,15,22);break;
 case "循環模式":c.drawArc(-21,-15,21,15,185,175,false,p);c.drawArc(-21,-15,21,15,5,175,false,p);line(c,10,-22,21,-15,13,-7);line(c,-10,22,-21,15,-13,7);break;
 case "上一首":case "下一首":if(name.equals("上一首"))c.scale(-1,1);p.setStyle(Paint.Style.FILL);Path next=new Path();next.moveTo(-18,-20);next.lineTo(11,0);next.lineTo(-18,20);next.close();c.drawPath(next,p);c.drawRoundRect(14,-20,20,20,2,2,p);break;
 case "播放或暫停":p.setStyle(Paint.Style.FILL);if(ctl!=null&&ctl.getPlayWhenReady()){c.drawRoundRect(-15,-22,-5,22,2,2,p);c.drawRoundRect(5,-22,15,22,2,2,p);}else{Path tr=new Path();tr.moveTo(-17,-23);tr.lineTo(23,0);tr.lineTo(-17,23);tr.close();c.drawPath(tr,p);}break;
 case "收藏目前歌曲":case "我的最愛":Path h=new Path();h.moveTo(0,20);h.cubicTo(-41,-10,-16,-32,0,-13);h.cubicTo(16,-32,41,-10,0,20);h.close();if(favorite)p.setStyle(Paint.Style.FILL);c.drawPath(h,p);break;
 }p.setStyle(Paint.Style.FILL);c.restore();
 }
 @Override protected void onDraw(Canvas c){
 float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;boolean play=label.equals("播放或暫停");float u=Math.min(h/(nav?76f:quick?81f:play?158f:127f),w/(nav?150f:quick?81f:play?158f:165f));
 MediaItem m=ctl==null?null:ctl.getCurrentMediaItem();boolean fav=m!=null&&Store.favorites(MainActivity.this).contains(m.mediaId);int mode=ctl==null?Player.REPEAT_MODE_ALL:ctl.getRepeatMode();boolean selected=(label.contains("收藏")||label.equals("我的最愛"))&&fav||label.equals("隨機播放")&&ctl!=null&&ctl.getShuffleModeEnabled()||nav&&label.equals(page);
 int color=selected?gold:fg;
 if(play&&skin!=null){
 float d=Math.min(w,h)-2,cx=w/2,cy=h/2,rad=d/2;
 float sx=skin.getWidth()/1280f,sy=skin.getHeight()/720f;
 Rect src=new Rect(Math.round(504*sx),Math.round(537*sy),Math.round(656*sx),Math.round(689*sy));
 RectF dst=new RectF(cx-rad,cy-rad,cx+rad,cy+rad);
 int saved=c.save();Path circle=new Path();circle.addCircle(cx,cy,rad,Path.Direction.CW);c.clipPath(circle);
 p.setColor(Color.WHITE);p.setFilterBitmap(true);if(!champagne)p.setColorFilter(midnightFilter());c.drawBitmap(skin,src,dst,p);p.setColorFilter(null);
 // The previous image skin contains a clean illuminated orb; the playback glyph is rendered live.
 c.restoreToCount(saved);glyph(c,label,cx,cy,d*.43f,fg,false);return;
 }
 if(!nav||selected){RectF r=new RectF(1,1,w-1,h-1);if(play||quick){float d=Math.min(w,h)-2;r.set((w-d)/2,(h-d)/2,(w+d)/2,(h+d)/2);}float corner=play||quick?r.height()/2:Math.min(h*.24f,25*u);
 int top=champagne?0xff655a4d:0xff29465d,mid=champagne?0xff292726:0xff0b1e2e,bot=champagne?0xff494139:0xff112536;
 if(play){top=champagne?0xffd4ad77:0xffb4dfff;mid=champagne?0xff624727:0xff0b1e2e;bot=champagne?0xffc79858:0xff29465d;}
 if(selected||isPressed())top=champagne?0xffa88960:0xff29465d;
 p.setShader(new LinearGradient(r.left,r.top,r.right,r.bottom,new int[]{top,mid,bot},new float[]{0f,.53f,1f},Shader.TileMode.CLAMP));c.drawRoundRect(r,corner,corner,p);p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1,u*(play?2.1f:1.15f)));p.setColor(play||selected?gold:champagne?0xff8f7962:0xff729dbb);c.drawRoundRect(r,corner,corner,p);p.setStyle(Paint.Style.FILL);}
 String title=label.equals("循環模式")?(mode==Player.REPEAT_MODE_ONE?"單曲循環":mode==Player.REPEAT_MODE_ALL?"清單循環":"不循環"):label;
 if(quick||play){glyph(c,label,w/2,h/2,u*(play?68:40),color,fav);return;}
 p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));p.setTextSize(u*(nav?24:23));p.setTextAlign(nav?Paint.Align.LEFT:Paint.Align.CENTER);
 if(nav){glyph(c,label,w*.19f,h/2,u*35,color,false);p.setColor(color);c.drawText(title,w*.34f,h/2-(p.ascent()+p.descent())/2,p);}else{glyph(c,label,w/2,h*.34f,u*43,color,fav);p.setColor(color);c.drawText(title,w/2,h*.76f,p);}
 }
 }
 private final class DashboardCanvas extends View {
 final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
 final Typeface normal=Typeface.create("sans-serif",Typeface.NORMAL),medium=Typeface.create("sans-serif-medium",Typeface.NORMAL);
 DashboardCanvas(Context c){super(c);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
 void slice(Canvas c,int top,int bottom,boolean lower){
 int[] cuts=lower?new int[]{0,495,665,1280}:new int[]{0,513,863,1280};
 for(int k=0;k<cuts.length-1;k++){Rect src=new Rect(cuts[k],top,cuts[k+1],bottom);RectF dest=new RectF(map(cuts[k],lower),top,map(cuts[k+1],lower),bottom);c.drawBitmap(skin,src,dest,p);}
 }
 void text(Canvas c,String value,float x,float y,float size,int color,boolean bold,float max,Paint.Align alignment){
 p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);p.setTypeface(bold?medium:normal);p.setTextSize(size);p.setTextAlign(alignment);
 if(value==null)value="";if(max>0&&p.measureText(value)>max){String ell="…";int end=p.breakText(value,true,Math.max(0,max-p.measureText(ell)),null);value=value.substring(0,end)+ell;}
 c.drawText(value,x,y,p);
 }
 void heartIcon(Canvas c,float x,float y,float size,boolean selected){
 Path h=new Path();h.moveTo(x,y+size*.42f);h.cubicTo(x-size*.64f,y-size*.04f,x-size*.62f,y-size*.47f,x-size*.28f,y-size*.48f);h.cubicTo(x-size*.13f,y-size*.49f,x-size*.04f,y-size*.38f,x,y-size*.26f);h.cubicTo(x+size*.04f,y-size*.38f,x+size*.13f,y-size*.49f,x+size*.28f,y-size*.48f);h.cubicTo(x+size*.62f,y-size*.47f,x+size*.64f,y-size*.04f,x,y+size*.42f);h.close();
 p.setStyle(selected?Paint.Style.FILL:Paint.Style.STROKE);p.setStrokeWidth(2.7f);p.setStrokeJoin(Paint.Join.ROUND);p.setColor(selected?gold:fg);c.drawPath(h,p);p.setStyle(Paint.Style.FILL);
 }
 @Override protected void onDraw(Canvas c){
 if(getHeight()<=0||getWidth()<=0)return;float scale=getHeight()/720f;c.save();c.scale(scale,scale);float width=virtualWidth();p.setColor(Color.WHITE);p.setShader(null);
 c.drawColor(bg);if(skin!=null){int decorative=c.save();c.clipRect(map(193,false),0,width,528);if(!champagne)p.setColorFilter(midnightFilter());slice(c,0,528,false);p.setColorFilter(null);c.restoreToCount(decorative);}
 p.setShader(new LinearGradient(0,0,map(193,false),528,new int[]{champagne?0xff292726:0xff08121c,bg},null,Shader.TileMode.CLAMP));c.drawRect(0,0,map(193,false),528,p);p.setShader(null);
 p.setColor(champagne?0xff554b40:0xff29465d);c.drawRect(map(193,false)-1,0,map(193,false),528,p);
 p.setColor(bg);c.drawRect(0,528,width,720,p);
 p.setShader(new LinearGradient(0,0,map(193,false),720,new int[]{champagne?0xff292726:0xff08121c,bg},null,Shader.TileMode.CLAMP));c.drawRect(0,0,map(193,false),720,p);p.setShader(null);p.setColor(champagne?0xff554b40:0xff29465d);c.drawRect(map(193,false)-1,0,map(193,false),720,p);
 RectF dock=new RectF(dockX(12),535,dockX(1268),705);
 p.setShader(new LinearGradient(0,535,0,705,new int[]{champagne?0xff514b45:0xff29465d,champagne?0xff201f1e:0xff08121c,champagne?0xff39322b:0xff0b1e2e},null,Shader.TileMode.CLAMP));c.drawRoundRect(dock,35,35,p);p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);p.setColor(champagne?0xff8b7963:0xff49677c);c.drawRoundRect(dock,35,35,p);p.setStyle(Paint.Style.FILL);
 p.setColor(bg);c.drawRect(map(195,false),0,map(460,false),79,p);
 p.setShader(new LinearGradient(0,345,0,430,new int[]{champagne?0xff242322:0xff08121c,bg},null,Shader.TileMode.CLAMP));c.drawRect(map(1035,false),338,map(1260,false),430,p);p.setShader(null);
 p.setColor(champagne?gold:0xffb4dfff);c.drawRoundRect(map(210,false),13,map(260,false),65,10,10,p);text(c,"♫",(map(210,false)+map(260,false))/2,52,37,bg,true,0,Paint.Align.CENTER);text(c,"bmusi",map(275,false),51,34,fg,true,map(460,false)-map(275,false),Paint.Align.LEFT);
 MediaItem m=ctl==null?null:ctl.getCurrentMediaItem();boolean playing=ctl!=null&&ctl.isPlaying(),ready=ctl!=null&&ctl.getPlayWhenReady();boolean fav=m!=null&&Store.favorites(MainActivity.this).contains(m.mediaId),shuffled=ctl!=null&&ctl.getShuffleModeEnabled();int mode=ctl==null?Player.REPEAT_MODE_ALL:ctl.getRepeatMode();
 java.util.Date now=new java.util.Date();
 text(c,new java.text.SimpleDateFormat("HH:mm",Locale.TAIWAN).format(now),map(88,false),48,39,fg,true,map(173,false)-map(3,false),Paint.Align.CENTER);
 text(c,new java.text.SimpleDateFormat("M月d日 EEE",Locale.TAIWAN).format(now),map(88,false),80,19,muted,false,map(173,false)-map(3,false),Paint.Align.CENTER);
 String state=scanning?"掃描中":playing?"● 播放中":m==null?"○ 等待音樂":"Ⅱ 已暫停";
 text(c,state,map(1256,false),45,22,fg,false,map(1260,false)-map(1090,false),Paint.Align.RIGHT);
 String song=m==null?"尚未選擇音樂":Store.str(ctl.getMediaMetadata().title),by=m==null?"請加入本機音樂":Store.str(ctl.getMediaMetadata().artist);
 // The cover fills the circular center only. Decorative vinyl and the glow remain original generated pixels.
 Drawable art=artwork==null?null:artwork.getDrawable();
 if(art!=null&&art.getIntrinsicWidth()>0&&art.getIntrinsicHeight()>0){
 float cx=map(688,false),cy=203,radius=161f*.85f,aw=art.getIntrinsicWidth(),ah=art.getIntrinsicHeight(),factor=(radius*2+2)/Math.min(aw,ah);int hw=(int)Math.ceil(aw*factor/2),hh=(int)Math.ceil(ah*factor/2);
 p.setColor(0xff10131b);c.drawCircle(cx,cy,radius,p);int save=c.save();Path clip=new Path();clip.addCircle(cx,cy,radius,Path.Direction.CW);c.clipPath(clip);art.setBounds(Math.round(cx)-hw,Math.round(cy)-hh,Math.round(cx)+hw,Math.round(cy)+hh);art.draw(c);c.restoreToCount(save);
 }
 text(c,song,map(690,false),405,35,fg,true,map(1035,false)-map(335,false),Paint.Align.CENTER);
 text(c,by,map(690,false),447,23,muted,false,map(1035,false)-map(335,false),Paint.Align.CENTER);
 
 long duration=ctl==null?0:ctl.getDuration(),pos=ctl==null?0:ctl.getCurrentPosition();
 float progress=duration>0?(dragging&&seek!=null?seek.getProgress()/1000f:Math.min(1f,Math.max(0f,pos/(float)duration))):0f;
 float x1=map(335,false),x2=map(1105,false),xx=x1+(x2-x1)*progress,y=480;
 text(c,fmt(dragging&&duration>0?(long)(duration*progress):pos),map(318,false),487,22,muted,false,0,Paint.Align.RIGHT);
 text(c,fmt(duration),map(1132,false),487,22,muted,false,0,Paint.Align.LEFT);
 p.setColor(champagne?0xff64594d:0xff29465d);c.drawRoundRect(x1,y-4,x2,y+4,4,4,p);
 if(xx>x1){p.setShader(new LinearGradient(x1,y,Math.max(x1+1,xx),y,new int[]{champagne?0xffffe5b0:0xffb4dfff,gold,champagne?0xffb78948:0xff729dbb},null,Shader.TileMode.CLAMP));c.drawRoundRect(x1,y-4,xx,y+4,4,4,p);p.setShader(null);}
 p.setShader(new RadialGradient(xx-2,y-3,10,new int[]{0xfff2f5f8,champagne?gold:0xffb4dfff},null,Shader.TileMode.CLAMP));c.drawCircle(xx,y,10,p);p.setShader(null);
 c.restore();
 }
 }
 }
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
 private void loadArtwork(MediaItem m){if(artwork==null)return;String id=m==null?"":m.mediaId;if(id.equals(artworkId))return;artworkId=id;int g=++artworkGeneration;artwork.setImageDrawable(null);if(id.isEmpty())return;artIo.execute(()->{android.graphics.Bitmap bitmap=null;android.media.MediaMetadataRetriever retriever=new android.media.MediaMetadataRetriever();try{retriever.setDataSource(this,Uri.parse(id));byte[] bytes=retriever.getEmbeddedPicture();if(bytes!=null){android.graphics.BitmapFactory.Options opt=new android.graphics.BitmapFactory.Options();opt.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);opt.inSampleSize=1;while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>1000)opt.inSampleSize*=2;opt.inJustDecodeBounds=false;bitmap=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,opt);}}catch(Exception ignored){}finally{try{retriever.release();}catch(Exception ignored){}}final android.graphics.Bitmap result=bitmap;h.post(()->{if(!dead&&artwork!=null&&g==artworkGeneration){artwork.setImageBitmap(result);if(skinDashboard!=null)skinDashboard.canvasView.invalidate();}});});}
 private void library(){LinearLayout tools=row();if(page.equals("音樂庫")){add(tools,button("搜尋",()->{navigate("搜尋");}),0,48,1);add(tools,button("掃描本機",this::permission),0,48,1);add(tools,button("加入 USB／資料夾",this::chooseFolder),0,48,1);}else if(page.equals("搜尋")){EditText search=new EditText(this);search.setSingleLine();search.setTextColor(fg);search.setHintTextColor(muted);search.setTextSize(20);search.setHint("搜尋歌曲、歌手、專輯（停車時操作）");search.setText(filter);add(tools,search,-1,50,0);search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int count,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){filter=s.toString();populate();}public void afterTextChanged(Editable e){}});}else{add(tools,button("我的最愛",()->{filter="fav";populate();}),0,48,1);add(tools,button("目前播放清單",()->{filter="queue";populate();}),0,48,1);add(tools,button("全部歌曲",()->{filter="";populate();}),0,48,1);}add(body,tools,-1,-2,0);ScrollView scroll=new ScrollView(this);list=col();scroll.addView(list);add(body,scroll,-1,0,1);populate();}
 private void populate(){if(list==null)return;list.removeAllViews();List<Store.Song> selected=new ArrayList<>();String f=filter.toLowerCase(Locale.ROOT);Set<String> fav=Store.favorites(this);List<Store.Song> src=page.equals("播放清單")&&filter.equals("queue")&&ctl!=null?Store.queue(ctl):songs;for(Store.Song s:src){if(page.equals("播放清單")&&filter.equals("fav")&&!fav.contains(s.uri))continue;if(page.equals("搜尋")&&!(s.title+" "+s.artist+" "+s.album).toLowerCase(Locale.ROOT).contains(f))continue;selected.add(s);}if(selected.isEmpty()){add(list,txt("沒有歌曲。請至音樂庫掃描本機或加入資料夾。",18,muted,false),-1,-2,0);return;}for(int i=0;i<selected.size();i++){Store.Song s=selected.get(i);final int n=i;LinearLayout r=row();r.setBackground(shape(panel,10));TextView name=txt(s.title+"  ·  "+s.artist,17,fg,false);name.setSingleLine(true);name.setEllipsize(TextUtils.TruncateAt.END);name.setGravity(Gravity.CENTER_VERTICAL);name.setOnClickListener(v->{userInteracted=true;autoPending=false;setQueue(selected,n,0,true);refresh();});add(r,name,0,52,1);add(r,button(fav.contains(s.uri)?"♥":"♡",()->{Store.favorite(this,s.uri);populate();}),54,48,0);add(r,button("▶",()->{userInteracted=true;autoPending=false;setQueue(selected,n,0,true);page="首頁";render();}),54,48,0);add(list,r,-1,-2,0);}}
 private void settings(){ScrollView scroll=new ScrollView(this);LinearLayout content=col();scroll.addView(content);brightnessSettings(content);Switch auto=new Switch(this);auto.setText("啟動後自動播放（首次需授權音樂）");auto.setTextSize(19);auto.setTextColor(fg);auto.setChecked(Store.prefs(this).getBoolean("auto",true));auto.setOnCheckedChangeListener((b,v)->Store.prefs(this).edit().putBoolean("auto",v).apply());add(content,auto,-1,54,0);addToggle(content,"恢復上次歌曲","resumeSong",true);addToggle(content,"記憶上次播放進度","resumePosition",true);addToggle(content,"啟動音量保護（限制播放器初始增益）","volumeGuard",true);addToggle(content,"播放音量淡入","fadeIn",true);add(content,txt("介面主題",18,muted,true),-1,-2,0);LinearLayout themes=row();for(String t:new String[]{"石墨藍黑・冷銀藍","香檳金"})add(themes,button(t,()->{Store.prefs(this).edit().putString("theme",t).apply();theme();render();}),0,48,1);add(content,themes,-1,-2,0);LinearLayout vol=row();add(vol,txt("音樂音量",18,fg,true),-2,-2,0);android.media.AudioManager am=(android.media.AudioManager)getSystemService(AUDIO_SERVICE);SeekBar volume=new SeekBar(this);volume.setMax(am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC));volume.setProgress(am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC));volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}public void onProgressChanged(SeekBar b,int p,boolean user){if(user)try{am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,p,0);}catch(Exception ignored){}}});add(vol,volume,0,48,1);add(content,vol,-1,-2,0);add(content,txt("bmusi 1.4.1 · 本機音樂播放器\n開機自啟由安卓盒設定；方向盤控制取決於盒子是否傳送媒體按鍵。請停車後管理歌曲及設定。",15,muted,false),-1,-2,0);add(body,scroll,-1,0,1);}
 private void addToggle(LinearLayout content,String label,String key,boolean def){Switch sw=new Switch(this);sw.setText(label);sw.setTextSize(18);sw.setTextColor(fg);sw.setChecked(Store.prefs(this).getBoolean(key,def));sw.setOnCheckedChangeListener((b,v)->Store.prefs(this).edit().putBoolean(key,v).apply());add(content,sw,-1,54,0);}
 private void refresh(){applyPlayerLight();updateClock();if(skinDashboard!=null){skinDashboard.canvasView.invalidate();for(View v:skinDashboard.hits)v.invalidate();}if(ctl==null)return;MediaItem m=ctl.getCurrentMediaItem();loadArtwork(m);if(status!=null&&!scanning)status.setText(ctl.isPlaying()?"● 播放中":autoPending?"等待音樂來源":Store.prefs(this).getBoolean("auto",true)?"自動播放已啟用":"手動播放");if(title!=null)title.setText(m==null?"尚未選擇音樂":Store.str(ctl.getMediaMetadata().title));if(artist!=null)artist.setText(m==null?"先掃描或加入資料夾":Store.str(ctl.getMediaMetadata().artist));if(play!=null)play.setText(ctl.getPlayWhenReady()?"Ⅱ":"▶");if(heart!=null)heart.setText(m!=null&&Store.favorites(this).contains(m.mediaId)?"♥\n我的最愛":"♡\n我的最愛");if(heart!=null)heart.setTextColor(m!=null&&Store.favorites(this).contains(m.mediaId)?gold:fg);if(quickHeart!=null){quickHeart.setText(m!=null&&Store.favorites(this).contains(m.mediaId)?"♥":"♡");quickHeart.setTextColor(m!=null&&Store.favorites(this).contains(m.mediaId)?gold:fg);}if(shuffle!=null)shuffle.setTextColor(ctl.getShuffleModeEnabled()?gold:muted);if(repeat!=null){repeat.setText(ctl.getRepeatMode()==1?"↻\n單曲循環":ctl.getRepeatMode()==2?"↻\n清單循環":"↻\n不循環");repeat.setTextColor(ctl.getRepeatMode()==0?muted:gold);}long duration=ctl.getDuration(),pos=ctl.getCurrentPosition();if(time!=null)time.setText(fmt(pos));if(endTime!=null)endTime.setText(fmt(duration));if(seek!=null&&!dragging)seek.setProgress(duration>0?(int)Math.min(1000,pos*1000/duration):0);}
 private String fmt(long x){long sec=Math.max(0,x)/1000;return String.format(Locale.ROOT,"%02d:%02d",sec/60,sec%60);}
 @Override protected void onDestroy(){dead=true;h.removeCallbacksAndMessages(null);io.shutdownNow();if(mediaReceiverRegistered)try{unregisterReceiver(mediaReceiver);}catch(Exception ignored){}artIo.shutdownNow();if(pending!=null)MediaController.releaseFuture(pending);super.onDestroy();}
}
