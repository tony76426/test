package tw.motif.player;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.audiofx.Equalizer;
import android.media.audiofx.Virtualizer;
import java.util.Arrays;
import android.os.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.*;
@androidx.media3.common.util.UnstableApi
public class PlaybackService extends MediaSessionService {
 private Equalizer eq; private Virtualizer space; private int effectSession=-1; private String effectKey=""; private MediaSession session; private ExoPlayer player; private final Handler h=new Handler(Looper.getMainLooper());
 private final Runnable effectsTick=new Runnable(){public void run(){if(player!=null){updateEffects();h.postDelayed(this,350);}}};
 private final Runnable save=new Runnable(){public void run(){if(player!=null)Store.savePosition(PlaybackService.this,player);h.postDelayed(this,2000);}};
 @Override public void onCreate(){super.onCreate();player=new ExoPlayer.Builder(this).build();player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),true);player.setHandleAudioBecomingNoisy(true);player.setWakeMode(C.WAKE_MODE_LOCAL);player.setVolume(1f);player.addListener(new Player.Listener(){@Override public void onIsPlayingChanged(boolean playing){if(playing){player.setVolume(1f);updateEffects();}} @Override public void onEvents(Player p,Player.Events e){if(e.contains(Player.EVENT_TIMELINE_CHANGED)||e.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)||e.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED)||e.contains(Player.EVENT_POSITION_DISCONTINUITY)||e.contains(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)||e.contains(Player.EVENT_REPEAT_MODE_CHANGED))Store.save(PlaybackService.this,p);}});
 PendingIntent pi=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
 session=new MediaSession.Builder(this,player).setSessionActivity(pi).setCallback(new MediaSession.Callback(){
 @Override public com.google.common.util.concurrent.ListenableFuture<java.util.List<MediaItem>> onAddMediaItems(MediaSession s,MediaSession.ControllerInfo c,java.util.List<MediaItem> items){java.util.List<MediaItem> resolved=new java.util.ArrayList<>();for(MediaItem m:items){android.net.Uri u=m.requestMetadata.mediaUri;if(u==null&&m.localConfiguration!=null)u=m.localConfiguration.uri;if(u!=null&&"content".equals(u.getScheme()))resolved.add(m.buildUpon().setUri(u).build());}return com.google.common.util.concurrent.Futures.immediateFuture(resolved);}
 }).build();h.post(save);h.post(effectsTick);}
 // Six reference bands are interpolated onto the equalizer bands reported by the device.
 private static final float[] FREQ={60,150,400,1000,4000,12000};
 private static final int[][] CURVES={
 {0,0,0,0,0,0},{2,1,-1,1,3,2},{4,2,-2,-1,3,4},{3,2,0,1,2,3},{2,0,0,0,2,3},
 {5,3,-2,-1,2,4},{6,4,1,0,-1,-2},{-3,-2,0,4,4,0},{3,1,-1,1,3,2},{1,0,-1,1,2,3},{2,0,-1,0,3,3}
 };
 private void releaseEffects(){if(eq!=null){try{eq.release();}catch(Exception ignored){}eq=null;}if(space!=null){try{space.release();}catch(Exception ignored){}space=null;}}
 private void effectStatus(String value){SharedPreferences p=Store.prefs(this);if(!value.equals(p.getString("eq_status","")))p.edit().putString("eq_status",value).apply();}
 private float gain(float hz,int[] curve){if(hz<=FREQ[0])return curve[0];for(int i=1;i<FREQ.length;i++)if(hz<=FREQ[i]){float x=(float)(Math.log(hz/FREQ[i-1])/Math.log(FREQ[i]/FREQ[i-1]));return curve[i-1]+x*(curve[i]-curve[i-1]);}return curve[curve.length-1];}
 private void updateEffects(){
 if(player==null)return;SharedPreferences p=Store.prefs(this);int mode=Math.max(0,Math.min(11,p.getInt("eq_mode",0)));int[] curve=mode==11?new int[6]:CURVES[mode].clone();if(mode==11)for(int i=0;i<6;i++)curve[i]=Math.max(-6,Math.min(6,p.getInt("eq_band_"+i,0)));
 int id=player.getAudioSessionId();String key=mode+":"+Arrays.toString(curve);
 if(id==effectSession&&key.equals(effectKey))return;
 releaseEffects();effectSession=id;effectKey=key;
 if(mode==0){effectStatus("原音 · 音效已關閉");return;}
 if(id<=0){effectStatus("等待有效音訊輸出，開始播放後套用音場");return;}
 boolean equalized=false,spatial=false;int bands=0;
 try{
 eq=new Equalizer(0,id);bands=eq.getNumberOfBands();short[] range=eq.getBandLevelRange();int peak=0;for(int g:curve)peak=Math.max(peak,g);
 for(short i=0;i<bands;i++){float hz=eq.getCenterFreq(i)/1000f;int mb=Math.round((gain(hz,curve)-peak)*100);eq.setBandLevel(i,(short)Math.max(range[0],Math.min(range[1],mb)));}
 equalized=eq.setEnabled(true)==0&&eq.getEnabled()&&eq.hasControl();
 if(!equalized){eq.release();eq=null;}
 }catch(Exception ex){if(eq!=null){try{eq.release();}catch(Exception ignored){}eq=null;}}
 if(mode>=8&&mode<=10)try{
 space=new Virtualizer(0,id);space.setStrength((short)(mode==8?250:mode==9?400:650));spatial=space.setEnabled(true)==0&&space.getEnabled()&&space.hasControl();
 if(!spatial){space.release();space=null;}
 }catch(Exception ex){if(space!=null){try{space.release();}catch(Exception ignored){}space=null;}}
 if(equalized||spatial)effectStatus((equalized?"EQ 已啟用（"+bands+" 頻段）":"EQ 不支援")+(mode>=8&&mode<=10?(spatial?" · 虛擬環繞已啟用":" · 環繞不支援，僅使用可用效果"):""));
 else effectStatus("此音訊輸出不支援選定音效；維持原音");
 }
 @Override public MediaSession onGetSession(MediaSession.ControllerInfo info){return session;}
 @Override public void onDestroy(){h.removeCallbacksAndMessages(null);releaseEffects();if(player!=null)Store.save(this,player);if(session!=null)session.release();if(player!=null)player.release();super.onDestroy();}
}
