 // Start the existing opt-in test from the actual Today dashboard, leave the dialog
 // via Android lifecycle, and return to the SAME open dialog, not to a new instance.
 ActivityController<MainActivity> mainCtl; AlertDialog d;
 View dr(){return d.getWindow().getDecorView();}
 TextView has(View v,String prefix){
  if(v instanceof TextView && ((TextView)v).getText().toString().startsWith(prefix))return (TextView)v;
  if(v instanceof ViewGroup){ViewGroup c=(ViewGroup)v;for(int j=0;j<c.getChildCount();j++){TextView t=has(c.getChildAt(j),prefix);if(t!=null)return t;}}return null;
 }
 void clickControl(TextView t){assertNotNull("missing actionable control",t);View v=t;while(!v.isClickable())v=(View)v.getParent();assertTrue(v.performClick());idle();}
 void openDialog(){
  mainCtl=Robolectric.buildActivity(MainActivity.class).setup().visible().windowFocusChanged(true);
  clickControl(has(mainCtl.get().getWindow().getDecorView(),"Protection · "));
  d=ShadowAlertDialog.getLatestAlertDialog();assertTrue(d.isShowing());
 }
 void arm(){openDialog();clickControl(text(dr(),"Start local test"));assertNotNull(text(dr(),"Waiting for a configured-app entry"));}
 void leave(){mainCtl.windowFocusChanged(false).pause().stop();}
 void back(){mainCtl.restart().start().resume().visible().windowFocusChanged(true);idle();assertTrue("same dialog is still open",d.isShowing());}
 void closeMain(){if(d!=null)d.dismiss();if(mainCtl!=null){mainCtl.pause().stop().destroy();mainCtl=null;}}
 @After public void closeMainAfterTest(){closeMain();}
 void shows(String expected){assertNotNull("returned dialog must show: "+expected,text(dr(),expected));}
 @Test public void completedSelectiveVisitVisibleWithoutManualRefresh()throws Exception{
  arm();leave();entry(Surface.SHORTS);shown(PAUSE);entry(Surface.OTHER_APP);absent();
  assertEquals(GuardProbeReason.OVERLAY_ATTACHED,GuardDiagnosticProbe.INSTANCE.getLatest());back();shows(GuardProbeReason.OVERLAY_ATTACHED.getMessage());
  clickControl(text(dr(),"Stop and clear test"));assertNull(GuardDiagnosticProbe.INSTANCE.getLatest());shows("Entry test off");
 }
 @Test public void ordinaryWatchReasonVisibleWithoutManualRefresh()throws Exception{
  arm();leave();entry(Surface.WATCH);absent();entry(Surface.OTHER_APP);checkCount(0);
  assertEquals(GuardProbeReason.SCREEN_NOT_MATCHED,GuardDiagnosticProbe.INSTANCE.getLatest());back();shows(GuardProbeReason.SCREEN_NOT_MATCHED.getMessage());
 }
 @Test public void interruptedTestShowsOffAndCanStartFresh()throws Exception{
  arm();leave();entry(Surface.WATCH);g.onInterrupt();assertNull(GuardDiagnosticProbe.INSTANCE.getLatest());back();shows("Entry test off");
  clickControl(text(dr(),"Start local test"));assertEquals(GuardProbeReason.WAITING,GuardDiagnosticProbe.INSTANCE.getLatest());
 }
 @Test public void unrelatedAppRemainsWaitingAndNeverIntervenes()throws Exception{
  arm();leave();entry(Surface.OTHER_APP);absent();checkCount(0);back();shows(GuardProbeReason.WAITING.getMessage());
 }
 @Test public void optOutDoesNotStartProbeOnResume()throws Exception{
  openDialog();leave();entry(Surface.WATCH);back();shows("Entry test off");assertNull(GuardDiagnosticProbe.INSTANCE.getLatest());checkCount(0);
 }
}
