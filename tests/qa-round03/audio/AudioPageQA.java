import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.content.res.AssetFileDescriptor;
import android.os.Build;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import java.time.Duration;
import java.util.*;
import java.nio.charset.StandardCharsets;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={30,35},qualifiers="w360dp-h640dp-port-mdpi")
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public class AudioPageQA {
 ActivityController<MainActivity> ctrl;
 MainActivity a;
 final SessionStore sessions=SessionStore.INSTANCE;
 final List<MediaPlayer> players=new ArrayList<>();
 int passed,total;
 SharedPreferences prefs(){return FocusStore.Companion.get(a).getPrefs();}
 @Before public void init() throws Exception {
   // Isolate fixture databases and Kotlin singletons across test methods in the
   // same Robolectric classloader. No user's app data or device is connected.
   android.app.Application fixture=RuntimeEnvironment.getApplication();
   java.lang.reflect.Field f=FocusStore.class.getDeclaredField("INSTANCE");f.setAccessible(true);
   Object fs=f.get(null);
   if(fs!=null){java.lang.reflect.Field hp=FocusStore.class.getDeclaredField("helper");hp.setAccessible(true);((android.database.sqlite.SQLiteOpenHelper)hp.get(fs)).close();}
   f.set(null,null);
   java.lang.reflect.Field lf=SessionStore.class.getDeclaredField("ledger");lf.setAccessible(true);
   Object old=lf.get(sessions);if(old!=null)((android.database.sqlite.SQLiteOpenHelper)old).close();lf.set(sessions,null);
   for(String name:new String[]{"cached","lastPrune"}) {java.lang.reflect.Field g=SessionStore.class.getDeclaredField(name);g.setAccessible(true);g.set(sessions,null);}
   java.lang.reflect.Field loaded=SessionStore.class.getDeclaredField("loaded");loaded.setAccessible(true);loaded.setBoolean(sessions,false);
   fixture.deleteDatabase("study_ledger_v1.db");fixture.deleteDatabase("focus_private.db");
   fixture.getSharedPreferences("focus_settings",0).edit().clear().commit();
   ShadowMediaPlayer.setMediaInfoProvider(d->new ShadowMediaPlayer.MediaInfo(8000,400));
   ShadowMediaPlayer.setCreateListener((p,sh)->players.add(p));
   ctrl=Robolectric.buildActivity(MainActivity.class).setup().windowFocusChanged(true);
   a=ctrl.get();
   shadowOf(a.getSystemService(AudioManager.class)).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
   prefs().edit().putBoolean("reflect",false).putBoolean("strict_focus",false).putInt("focus_sound",0).putInt("focus_sound_volume",60).apply();
 }
 @After public void tear(){try{ctrl.pause().stop().destroy();}catch(Exception ignored){}}
 void all(View v,List<View> found){if(v.getVisibility()!=View.VISIBLE)return;found.add(v);if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++)all(group.getChildAt(i),found);}}
 List<View> views(){List<View> v=new ArrayList<>();all(a.getWindow().getDecorView(),v);return v;}
 View button(String text){return views().stream().filter(v->v instanceof TextView&&text.contentEquals(((TextView)v).getText())&&v.isClickable()).findFirst().orElseThrow(()->new IllegalStateException("Missing button "+text+" labels="+views().stream().filter(v->v instanceof TextView).map(v->((TextView)v).getText().toString()).toList()));}
 void click(String text){button(text).performClick();}
 FocusAudioRoom room(){return (FocusAudioRoom)views().stream().filter(v->v instanceof FocusAudioRoom).findFirst().orElseThrow();}
 MediaPlayer last(){return players.isEmpty()?null:players.get(players.size()-1);}
 boolean released(MediaPlayer p){return p!=null&&shadowOf(p).getState()==ShadowMediaPlayer.State.END;}
 void t(boolean yes,String label){total++;if(yes)passed++;System.out.println("PAGE "+(yes?"PASS":"FAIL")+" api="+Build.VERSION.SDK_INT+" "+label);}
 void advance(long ms){shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
 void layout(){
   View decor=a.getWindow().getDecorView();decor.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(640,View.MeasureSpec.EXACTLY));decor.layout(0,0,360,640);
   ctrl.windowFocusChanged(true);
   Object attach=org.robolectric.util.ReflectionHelpers.getField(room(),"mAttachInfo");
   assertNotNull("fixture attached room",attach);
   org.robolectric.util.ReflectionHelpers.setField(attach,"mWindowVisibility",View.VISIBLE);
   for(View v:views())v.onVisibilityAggregated(true);
   shadowOf(Looper.getMainLooper()).idle();
 }
 void focus(){a.navigate("focus");layout();}
 void finish(){System.out.println("PAGE SUMMARY "+passed+"/"+total+" api="+Build.VERSION.SDK_INT);assertEquals(total,passed);}
 @Test public void actualControlsAndPhase() throws Exception {
   sessions.clearAll(a);
   t(sessions.start(a,"Pomodoro","Fixture study",1,1,2),"explicit timer plan starts");
   FocusSnapshot initial=sessions.snapshot(a);focus();t(room().available(),"focus page visible and initially silent");
   t(players.isEmpty(),"timer starting never auto-starts audio");
   click("Play soft rain");advance(450);MediaPlayer rain=last();
   t(rain!=null&&rain.isPlaying(),"actual explicit Play rain button starts loop");
   click("Sound options");click("Pink noise");advance(20);
   t(released(rain)&&players.size()==1&&prefs().getInt("focus_sound",-1)==1,"sound change stops old texture and saves selection without autoplay (released="+released(rain)+", players="+players.size()+", selected="+prefs().getInt("focus_sound",-1)+")");
   click("Play pink noise");advance(450);MediaPlayer pink=last();
   t(pink!=null&&pink!=rain&&pink.isPlaying(),"explicit newly selected sound starts");
   // Real timer phase transition; page stays attached, optional music not a timer switch.
   FocusAudioRoom before=room();
   long remain=sessions.snapshot(a).getPhase().getRemaining();
   ShadowSystemClock.advanceBy(Duration.ofMillis(remain+20));shadowOf(Looper.getMainLooper()).idle();
   FocusSnapshot rest=sessions.snapshot(a);
   t(rest!=null&&rest.getPhase().getRest()&&rest.getId().equals(initial.getId()),"real Pomodoro enters rest with timer identity intact");
   t(room()==before&&pink.isPlaying(),"optional ambient audio remains page-bound, not implicitly restarted by phase");
   click("Pause session");shadowOf(Looper.getMainLooper()).idle();layout();
   t(sessions.snapshot(a)!=null&&sessions.snapshot(a).getPaused(),"pause action during break remains functional");
   t(released(pink)&&room()!=before&&players.size()==2,"pause rebuild stops ambient loop and never auto restarts");
   click("Resume session");shadowOf(Looper.getMainLooper()).idle();layout();
   t(sessions.snapshot(a)!=null&&!sessions.snapshot(a).getPaused()&&sessions.snapshot(a).getId().equals(initial.getId())&&players.size()==2,"resume does not start another timer or ambience");
   click("Play pink noise");advance(450);MediaPlayer again=last();
   t(again.isPlaying(),"user may explicitly play after resume");
   a.navigate("today");shadowOf(Looper.getMainLooper()).idle();
   t(released(again)&&sessions.snapshot(a).getId().equals(initial.getId()),"leave focus page: sound stops but session continues");
   focus();t(players.size()==3&&room().available(),"returning to page never reopens ambient loop");
   click("Play pink noise");advance(450);MediaPlayer finalPlayer=last();FocusAudioRoom finalRoom=room();
   FocusSnapshot live=sessions.snapshot(a);
   long untilFinish=live.getPhase().getTotal()-live.getElapsed();
   ShadowSystemClock.advanceBy(Duration.ofMillis(untilFinish+60));shadowOf(Looper.getMainLooper()).idle();
   FocusEntry archived=sessions.entryById(a,initial.getId());
   t(sessions.snapshot(a)==null&&archived!=null&&archived.getStudy()==120_000L,"natural finish archives exactly two work minutes");
   shadowOf(Looper.getMainLooper()).idle();
   t(released(finalPlayer)&&!finalRoom.isAttachedToWindow(),"visible natural completion rebuild/dialog releases audio");
   finish();
 }
 @Test public void interruptedSliderAndAssets() throws Exception{
   sessions.clearAll(a);focus();click("Sound options");
   SeekBar v=(SeekBar)views().stream().filter(x->x instanceof SeekBar&&"Focus sound volume".contentEquals(x.getContentDescription())).findFirst().orElseThrow();
   SeekBar.OnSeekBarChangeListener l=shadowOf(v).getOnSeekBarChangeListener();
   l.onStartTrackingTouch(v);l.onProgressChanged(v,38,true);l.onProgressChanged(v,21,true);
   t(prefs().getInt("focus_sound_volume",-1)==60,"drag does not write every progress tick");
   a.navigate("today");shadowOf(Looper.getMainLooper()).idle();
   t(prefs().getInt("focus_sound_volume",-1)==21&&!v.isAttachedToWindow(),"interrupted drag saves last genuine value on detach");
   focus();click("Sound options");
   SeekBar v2=(SeekBar)views().stream().filter(x->x instanceof SeekBar&&"Focus sound volume".contentEquals(x.getContentDescription())).findFirst().orElseThrow();
   t(v2.getProgress()==21,"rebuilt page retains saved volume");
   // Inject ordinary keyboard/TalkBack callback on new room, then a late callback
   // from the detached old slider. The latter must not overwrite current preference.
   shadowOf(v2).getOnSeekBarChangeListener().onProgressChanged(v2,72,true);
   t(prefs().getInt("focus_sound_volume",-1)==72,"new keyboard/accessibility slider step persists");
   SeekBar.OnSeekBarChangeListener secondListener=shadowOf(v2).getOnSeekBarChangeListener();
   secondListener.onStartTrackingTouch(v2);secondListener.onProgressChanged(v2,55,true);
   click("Hide sound options");
   t(prefs().getInt("focus_sound_volume",-1)==55&&!v2.isShown(),"collapsing sound settings flushes unfinished drag even though room stays visible");
   secondListener.onProgressChanged(v2,11,true);secondListener.onStopTrackingTouch(v2);
   t(prefs().getInt("focus_sound_volume",-1)==55,"hidden slider callback cannot alter persisted volume");
   click("Sound options");
   secondListener.onProgressChanged(v2,72,true);
   t(prefs().getInt("focus_sound_volume",-1)==72,"keyboard step after expanding slider works again");
   l.onProgressChanged(v,18,true);l.onStopTrackingTouch(v);
   t(prefs().getInt("focus_sound_volume",-1)==72,"detached old slider callback cannot overwrite current volume");
   for(int id:new int[]{R.raw.quiet_rain,R.raw.pink_noise,R.raw.brown_noise}){
     try(AssetFileDescriptor d=a.getResources().openRawResourceFd(id);java.io.InputStream in=d.createInputStream()){
       byte[] header=in.readNBytes(12);
       t(d.getLength()>44&&new String(header,0,4,StandardCharsets.US_ASCII).equals("RIFF")&&new String(header,8,4,StandardCharsets.US_ASCII).equals("WAVE"),"linked offline WAV asset exposes actual file range/header");
     }
   }
   finish();
 }
 @Test public void recreationAndDestroyWhilePlaying() throws Exception {
   sessions.clearAll(a);
   t(sessions.start(a,"Countdown","Recreation fixture",3,5,1),"start timer before recreation");
   FocusSnapshot initial=sessions.snapshot(a);focus();
   click("Play soft rain");MediaPlayer preparing=last();assertNotNull(preparing);
   MediaPlayer.OnPreparedListener late=shadowOf(preparing).getOnPreparedListener();
   FocusAudioRoom oldRoom=room();
   // Change normal local theme preference and simulate Activity recreation, as the
   // app's actual theme action does. No user phone theme or setting is touched.
   prefs().edit().putString("theme_style","koi").commit();
   ctrl=ctrl.recreate();a=ctrl.get();a.navigate("focus");layout();
   t(released(preparing)&&!oldRoom.isAttachedToWindow()&&!oldRoom.available(),"theme recreation releases pending player and invalidates old room");
   t(sessions.snapshot(a)!=null&&sessions.snapshot(a).getId().equals(initial.getId()),"theme recreation preserves timer id");
   late.onPrepared(preparing);advance(450);
   t(players.size()==1&&released(preparing)&&room()!=oldRoom&&room().available(),"late prep cannot start old or new recreated page");
   click("Play soft rain");advance(450);MediaPlayer current=last();
   t(players.size()==2&&current!=preparing&&current.isPlaying(),"explicit play after recreation succeeds");
   FocusAudioRoom currentRoom=room();View stalePlay=button("Stop soft rain");
   ctrl.pause().stop().destroy();shadowOf(Looper.getMainLooper()).idle();
   t(released(current)&&!currentRoom.available()&&!currentRoom.isAttachedToWindow(),"Activity stop/destroy releases active media");
   stalePlay.performClick();advance(450);
   t(players.size()==2&&released(current)&&sessions.snapshot(a).getId().equals(initial.getId()),"destroyed room's old click cannot restart media; study ledger remains active");
   finish();
 }

}
