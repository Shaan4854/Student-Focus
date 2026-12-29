import android.app.Activity;
import android.content.Context;
import android.media.AudioManager;
import android.media.AudioFocusRequest;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Looper;
import android.view.View;
import com.shaanguard.studyfocus.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import java.lang.reflect.*;
import java.time.Duration;
import java.util.*;
import kotlin.Unit;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={30,35},qualifiers="w360dp-h640dp-port-mdpi")
public class AudioLifecycleQA {
    static final FocusAudioGate.Phase IDLE=FocusAudioGate.Phase.IDLE, PREP=FocusAudioGate.Phase.PREPARING, PLAY=FocusAudioGate.Phase.PLAYING;
    int checks,failed,hidden;
    final List<FocusAudioGate.Phase> phases=new ArrayList<>();
    final List<String> errors=new ArrayList<>();
    ActivityController<MainActivity> ctrl;
    MainActivity a;
    FocusAudioRoom room;
    FocusAudioPlayer sound;
    ShadowAudioManager audio;
    final int rain=R.raw.quiet_rain,pink=R.raw.pink_noise,brown=R.raw.brown_noise;

    @Before public void setup(){
      ShadowMediaPlayer.setMediaInfoProvider(d->new ShadowMediaPlayer.MediaInfo(8_000,400));
      ctrl=Robolectric.buildActivity(MainActivity.class).create().start().resume();
      a=ctrl.get();
      audio=shadowOf(a.getSystemService(AudioManager.class));
      audio.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
      room=new FocusAudioRoom(a);
      a.setContentView(room);
      sound=new FocusAudioPlayer(room,p->{phases.add(p);return Unit.INSTANCE;},()->{hidden++;return Unit.INSTANCE;},e->{errors.add(e);return Unit.INSTANCE;});
      ctrl.visible().windowFocusChanged(true);
      shadowOf(Looper.getMainLooper()).idle();
      // Robolectric's plain Activity window remains GONE despite ActivityController.visible().
      // Set only synthetic platform visibility proof; actual FocusAudioRoom.available and
      // lifecycle callbacks are unchanged and Android hasWindowFocus comes from the controller.
      setVisibleProof();
      System.out.println("ROOM attached="+room.isAttachedToWindow()+" shown="+room.isShown()+" visibility="+room.getWindowVisibility()+" focus="+room.hasWindowFocus());
    }
    @After public void cleanup(){try {sound.stop();}catch(Exception ignored){}try {ctrl.pause().stop().destroy();}catch(Exception ignored){}}
    void check(boolean ok,String what){checks++;if(!ok)failed++;System.out.println("AUDIO "+(ok?"PASS":"FAIL")+" api="+Build.VERSION.SDK_INT+" "+what);}
    void finish(){System.out.println("AUDIO SUMMARY "+(checks-failed)+"/"+checks+" api="+Build.VERSION.SDK_INT);assertEquals(0,failed);}
    Object privateValue(Object o,String field) throws Exception {Field f=o.getClass().getDeclaredField(field);f.setAccessible(true);return f.get(o);}
    MediaPlayer player() throws Exception {return (MediaPlayer)privateValue(sound,"player");}
    AudioFocusRequest request() throws Exception{return (AudioFocusRequest)privateValue(sound,"focus");}
    void setVisibleProof(){
      Object attach=org.robolectric.util.ReflectionHelpers.getField(room,"mAttachInfo");
      assertNotNull("Fixture attached View",attach);
      org.robolectric.util.ReflectionHelpers.setField(attach,"mWindowVisibility",View.VISIBLE);
      room.onVisibilityAggregated(true);
    }
    void waitPrepared(){shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(450));}
    boolean released(MediaPlayer p){return p!=null&&shadowOf(p).getState()==ShadowMediaPlayer.State.END;}
    AudioManager.OnAudioFocusChangeListener listener(AudioFocusRequest r) throws Exception {
        Method m=AudioFocusRequest.class.getDeclaredMethod("getOnAudioFocusChangeListener");m.setAccessible(true);return (AudioManager.OnAudioFocusChangeListener)m.invoke(r);
    }
    @Test public void audioGenerationsAndFocus() throws Exception{
      check(room.available(),"visible bound/focused room");
      check(sound.getPhase()==IDLE&&player()==null&&request()==null,"no autoplay on attachment");
      sound.play(rain);MediaPlayer first=player();AudioFocusRequest firstRequest=request();
      check(sound.getPhase()==PREP&&first!=null&&firstRequest!=null,"explicit play obtains one request and asynchronous player (errors="+errors+")");
      if(first==null) {
        // Diagnostic positive control against Android's shadow APIs: no assumption
        // about the application's caught media exception.
        try {
          MediaPlayer probe=new MediaPlayer();
          probe.setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
          try(android.content.res.AssetFileDescriptor fd=room.getResources().openRawResourceFd(rain)){probe.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());}
          probe.prepareAsync();probe.release();System.out.println("DIAGNOSTIC shadow data path accepted");
        }catch(Exception e){System.out.println("DIAGNOSTIC shadow data path failed: "+e);e.printStackTrace(System.out);}
      }
      assertNotNull("fixture media startup",first);
      MediaPlayer.OnPreparedListener stale=shadowOf(first).getOnPreparedListener();
      sound.play(pink);check(first==player()&&sound.getPhase()==PREP,"second play during prepare cannot replace player");
      sound.volume(23);waitPrepared();
      check(sound.getPhase()==PLAY&&first.isPlaying()&&first.isLooping(),"current prepare starts intended loop");
      check(Math.abs(shadowOf(first).getLeftVolume()-.23f)<.0001&&Math.abs(shadowOf(first).getRightVolume()-.23f)<.0001,"latest prepare-time stereo volume applied");
      listener(firstRequest).onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK);
      check(sound.getPhase()==IDLE&&player()==null&&request()==null&&released(first),"transient duck event releases (not simply lowering sound)");
      listener(firstRequest).onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN);waitPrepared();
      check(sound.getPhase()==IDLE&&player()==null,"focus regain never auto restarts");
      sound.play(pink);MediaPlayer second=player();waitPrepared();
      check(second!=first&&sound.getPhase()==PLAY&&second.isPlaying(),"next explicit action starts fresh player");
      stale.onPrepared(first);listener(firstRequest).onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS);
      check(sound.getPhase()==PLAY&&player()==second&&second.isPlaying(),"stale prepared + stale focus-loss cannot disrupt next player");
      sound.volume(0);check(shadowOf(second).getLeftVolume()==0f&&shadowOf(second).getRightVolume()==0f,"mute slider silent without starting new player");
      sound.stop();sound.stop();
      check(sound.getPhase()==IDLE&&released(second)&&request()==null,"repeated stop releases once and clears focus");
      audio.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED);
      sound.play(brown);check(sound.getPhase()==IDLE&&player()==null&&errors.size()==1,"denied focus reports unavailable without preparing/looping");
      audio.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
      sound.play(brown);MediaPlayer third=player();waitPrepared();
      check(sound.getPhase()==PLAY&&third!=null&&third.isPlaying(),"retry after denial only by explicit action");
      shadowOf(third).invokeErrorListener(MediaPlayer.MEDIA_ERROR_UNKNOWN,0);
      check(sound.getPhase()==IDLE&&released(third)&&errors.size()==2&&request()==null,"current decoder error releases resources and reports without timer effect");
      finish();
    }
    @Test public void roomPauseWindowAndDetach() throws Exception{
      check(room.available(),"room visible before pause");
      sound.play(rain);MediaPlayer first=player();assertNotNull(first);
      MediaPlayer.OnPreparedListener stale=shadowOf(first).getOnPreparedListener();
      // Paused callback deliberately precedes window-focus loss (a legitimate order).
      ctrl.pause();
      check(sound.getPhase()==IDLE&&released(first)&&request()==null,"pause during preparation immediately releases player");
      check(!room.available(),"paused room no longer permits playback even if still attached and focused");
      sound.play(pink);
      check(sound.getPhase()==IDLE&&player()==null,"stale queued Play after pause cannot acquire focus or prepare");
      if(player()!=null)sound.stop();
      stale.onPrepared(first);waitPrepared();
      check(sound.getPhase()==IDLE&&player()==null,"old prepare after pause ignored");
      ctrl.resume().windowFocusChanged(true);setVisibleProof();waitPrepared();
      check(room.available()&&sound.getPhase()==IDLE,"resuming visible page does not autoplay");
      sound.play(brown);MediaPlayer second=player();waitPrepared();
      check(sound.getPhase()==PLAY&&second!=null&&second.isPlaying(),"explicit play after resume works");
      ctrl.windowFocusChanged(false);
      check(sound.getPhase()==IDLE&&released(second)&&!room.available(),"window focus loss stops and disallows playback");
      ctrl.windowFocusChanged(true);setVisibleProof();waitPrepared();
      check(room.available()&&sound.getPhase()==IDLE,"modal dismissal does not auto restart");
      sound.play(rain);MediaPlayer third=player();waitPrepared();
      room.setVisibility(View.GONE);room.onVisibilityAggregated(false);
      check(sound.getPhase()==IDLE&&released(third)&&!room.available(),"hidden ancestor/page stops sound");
      room.setVisibility(View.VISIBLE);setVisibleProof();waitPrepared();
      check(sound.getPhase()==IDLE&&room.available(),"visible again requires explicit action");
      sound.play(brown);MediaPlayer fourth=player();assertNotNull(fourth);
      a.setContentView(new View(a));waitPrepared();
      check(!room.isAttachedToWindow()&&sound.getPhase()==IDLE&&released(fourth)&&request()==null,"theme/page rebuild detaches old room and releases pending audio");
      sound.play(rain);check(sound.getPhase()==IDLE&&player()==null,"detached callback cannot acquire new audio focus");
      finish();
    }
}
