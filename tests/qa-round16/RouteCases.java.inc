 // Built with the existing compiled UI fixture helpers (qa-round03/audio/AudioPageQA.java).
 void startPage(){
   sessions.clearAll(a);focus();
   String expected=System.getProperty("qa.locale");
   assertEquals(expected,a.getResources().getConfiguration().getLocales().get(0).toLanguageTag());
   assertTrue(room().available());
 }
 void route(){a.sendBroadcast(new android.content.Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY));advance(5);}
 int countReceivers(){
   return (int)shadowOf((android.app.Application)a.getApplication()).getRegisteredReceivers().stream()
     .filter(w->w.intentFilter.hasAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)).count();
 }
 @Test public void routeLossDuringPreparedPlayback(){
   startPage();click("Play soft rain");advance(450);MediaPlayer p=last();assertTrue(p.isPlaying());
   route();assertTrue("released on headphone route warning",released(p));
   assertNotNull(button("Play soft rain"));assertEquals(0,countReceivers());
 }
 @Test public void routeLossWhilePreparing(){
   startPage();click("Play soft rain");MediaPlayer p=last();MediaPlayer.OnPreparedListener old=shadowOf(p).getOnPreparedListener();
   route();assertTrue("release the preparing player when the route warning arrives",released(p));
   old.onPrepared(p);advance(450);assertTrue("late callback cannot reopen the released player",released(p));
   assertNotNull(button("Play soft rain"));assertEquals(1,players.size());
 }
 @Test public void routeLossDoesNotPauseStudy(){
   startPage();assertTrue(sessions.start(a,"Countdown","Fixture",10,5,1));focus();
   String id=sessions.snapshot(a).getId();click("Play soft rain");advance(450);route();
   assertEquals(id,sessions.snapshot(a).getId());assertFalse(sessions.snapshot(a).getPaused());assertTrue(released(last()));
 }
 @Test public void unrelatedBroadcastNotAStop(){
   startPage();click("Play soft rain");advance(450);
   a.sendBroadcast(new android.content.Intent("com.shaanguard.fixture.UNRELATED"));advance(5);
   assertTrue(last().isPlaying());assertNotNull(button("Stop soft rain"));
 }
 @Test public void releaseOnlyWhilePlaying(){
   startPage();assertEquals(0,countReceivers());click("Play soft rain");assertEquals(1,countReceivers());
   click("Cancel loading");assertEquals(0,countReceivers());click("Play soft rain");advance(450);
   assertEquals(1,countReceivers());click("Stop soft rain");assertEquals(0,countReceivers());
 }
 @Test public void stopStaysStoppedAndExplicitReplay(){
   startPage();click("Play soft rain");advance(450);route();route();advance(500);
   assertEquals(1,players.size());assertTrue(released(last()));click("Play soft rain");advance(450);
   assertEquals(2,players.size());assertTrue(last().isPlaying());
 }
 @Test public void navigationReleasesAndDenialLeavesNoListener(){
   startPage();click("Play soft rain");a.navigate("today");advance(20);
   assertEquals(0,countReceivers());assertTrue(released(last()));route();focus();
   shadowOf(a.getSystemService(AudioManager.class)).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED);
   click("Play soft rain");advance(450);assertEquals(1,players.size());assertEquals(0,countReceivers());
 }
 @Test public void oldRouteCallbackCannotStopNewPlay(){
   startPage();click("Play soft rain");advance(450);
   android.content.BroadcastReceiver old=shadowOf((android.app.Application)a.getApplication()).getRegisteredReceivers().stream()
      .filter(w->w.intentFilter.hasAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)).findFirst().orElseThrow().broadcastReceiver;
   click("Stop soft rain");click("Play soft rain");advance(450);
   old.onReceive(a,new android.content.Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY));assertTrue(last().isPlaying());assertEquals(1,countReceivers());
 }
}
