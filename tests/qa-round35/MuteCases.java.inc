 // Extract the real helper methods from R3; the app and its live region are unmodified in the baseline.
 void beginPage(){
   sessions.clearAll(a);assertTrue(sessions.start(a,"Countdown","Fixture",10,5,1));focus();
   assertTrue(room().available());assertEquals(System.getProperty("qa.locale"),a.getResources().getConfiguration().getLocales().get(0).toLanguageTag());
 }
 String status(){
   return views().stream().filter(v->v instanceof TextView&&v.getAccessibilityLiveRegion()==View.ACCESSIBILITY_LIVE_REGION_POLITE&&isInRoom(v))
     .map(v->((TextView)v).getText().toString()).findFirst().orElseThrow();
 }
 boolean isInRoom(View v){for(ViewParent p=v.getParent();p!=null;p=p.getParent())if(p==room())return true;return false;}
 SeekBar slider(){return (SeekBar)views().stream().filter(v->v instanceof SeekBar&&"Focus sound volume".contentEquals(v.getContentDescription())).findFirst().orElseThrow();}
 void key(int code){SeekBar v=slider();v.requestFocus();assertTrue(v.onKeyDown(code,new KeyEvent(KeyEvent.ACTION_DOWN,code)));}
 void lowerToZero(){
   click("Sound options");slider().setKeyProgressIncrement(100);key(KeyEvent.KEYCODE_DPAD_LEFT);
   assertEquals(0,slider().getProgress());assertEquals(0,prefs().getInt("focus_sound_volume",-1));
 }
 void hint(String phase){String s=status();assertTrue("Expected "+phase+" and 0% with a recovery control; was: "+s,
     s.contains(phase)&&s.contains("0%")&&s.contains("Sound options"));}
 @Test public void idleZeroSurvivesReturningWithAVisibleFix(){
   beginPage();lowerToZero();click("Hide sound options");a.navigate("today");focus();
   assertTrue(players.isEmpty());assertNotNull(button("Play soft rain"));assertNotNull(button("Sound options"));hint("Not playing");
 }
 @Test public void zeroFromPriorSessionShowsWhyPlayerIsSilent(){
   beginPage();lowerToZero();a.navigate("today");focus();click("Play soft rain");advance(450);
   assertTrue(last().isPlaying());assertEquals(0f,shadowOf(last()).getLeftVolume(),.001f);assertNotNull(button("Stop soft rain"));hint("Playing");
 }
 @Test public void restoringLocalGainDoesNotRestartOrChangeSystemVolume(){
   beginPage();AudioManager am=a.getSystemService(AudioManager.class);int systemLevel=am.getStreamVolume(AudioManager.STREAM_MUSIC);
   click("Play soft rain");advance(450);MediaPlayer p=last();String id=sessions.snapshot(a).getId();lowerToZero();hint("Playing");
   slider().setKeyProgressIncrement(25);key(KeyEvent.KEYCODE_DPAD_RIGHT);assertEquals(25,prefs().getInt("focus_sound_volume",-1));
   assertTrue(status().contains("Playing"));assertFalse(status().contains("0%"));assertSame(p,last());assertTrue(p.isPlaying());
   assertEquals(1,players.size());assertEquals(.25f,shadowOf(p).getLeftVolume(),.001f);assertEquals(systemLevel,am.getStreamVolume(AudioManager.STREAM_MUSIC));
   assertEquals(id,sessions.snapshot(a).getId());assertFalse(sessions.snapshot(a).getPaused());
 }
 @Test public void focusLossDuringMutedPrepareDoesNotStartAfterGain() throws Exception{
   beginPage();lowerToZero();click("Hide sound options");String id=sessions.snapshot(a).getId();click("Play soft rain");
   MediaPlayer old=last();MediaPlayer.OnPreparedListener late=shadowOf(old).getOnPreparedListener();
   android.media.AudioFocusRequest req=shadowOf(a.getSystemService(AudioManager.class)).getLastAudioFocusRequest().audioFocusRequest;
   java.lang.reflect.Method m=android.media.AudioFocusRequest.class.getDeclaredMethod("getOnAudioFocusChangeListener");m.setAccessible(true);
   AudioManager.OnAudioFocusChangeListener listener=(AudioManager.OnAudioFocusChangeListener)m.invoke(req);
   listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT);late.onPrepared(old);listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN);advance(450);
   assertTrue(released(old));assertEquals(1,players.size());assertNotNull(button("Play soft rain"));
   assertEquals(id,sessions.snapshot(a).getId());assertFalse(sessions.snapshot(a).getPaused());hint("Not playing");
 }
 @Test public void ordinaryVolumeAndSystemMuteDoNotFalselyClaimZeroAppVolume(){
   beginPage();AudioManager am=a.getSystemService(AudioManager.class);am.setStreamVolume(AudioManager.STREAM_MUSIC,0,0);
   click("Play soft rain");advance(450);assertTrue(last().isPlaying());assertEquals(.6f,shadowOf(last()).getLeftVolume(),.001f);
   assertTrue(status().contains("Playing"));assertFalse(status().contains("0%"));click("Stop soft rain");
   assertTrue(released(last()));assertTrue(status().contains("Not playing"));assertFalse(status().contains("0%"));
 }
}
