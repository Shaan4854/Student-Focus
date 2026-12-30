import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import com.shaanguard.studyfocus.Rule;
import java.lang.reflect.Field;
import java.util.concurrent.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
@Config(
    sdk = 30,
    qualifiers = "en-rUS-w360dp-h640dp-port-mdpi",
    shadows = {WindowReturnQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class OpeningDelayJourney {
  final WindowReturnQA f = new WindowReturnQA();
  final String target = WindowReturnQA.APP,
      other = WindowReturnQA.OTHER,
      home = WindowReturnQA.HOME,
      pause = WindowReturnQA.PAUSE;
  ActivityController<MainActivity> ac;
  MainActivity a;
  static final WindowReturnQA.Page page = WindowReturnQA.Page.NO_BAR;

  String description(String name, int secs) {
    return name + " will be available after your " + secs + "-second opening pause.";
  }

  void settle() throws Exception {
    f.idle();
    f.flush();
    f.flush();
  }

  void enter(String pkg) throws Exception {
    f.entry(pkg, page);
    settle();
  }

  // Anchor to the input event, not the later frame in which attachment becomes visible.
  long targetEntry() throws Exception {
    long origin = SystemClock.elapsedRealtime();
    enter(target);
    return origin;
  }

  void advanceTo(long time) {
    long left = time - SystemClock.elapsedRealtime();
    assertTrue("fixture already passed observation deadline", left >= 0);
    f.advance(left);
  }

  void seed(int seconds) throws Exception {
    f.store.saveRule(
        new Rule(0, target, "Fixture", "DELAY", 30, seconds, 0, 0, 127, true, false, ""));
    settle();
  }

  @Before
  public void init() throws Exception {
    f.setup();
    f.store.clearRules();
    settle();
  }

  @After
  public void end() {
    try {
      if (ac != null) ac.pause().stop().destroy();
    } finally {
      f.end();
    }
  }

  void press(View v) throws Exception {
    assertNotNull(v);
    while (!v.isClickable()) {
      assertTrue(v.getParent() instanceof View);
      v = (View) v.getParent();
    }
    assertTrue(v.performClick());
    settle();
  }

  <T extends View> T first(View v, Class<T> type, String desc) {
    if (type.isInstance(v)
        && (desc == null
            || desc.contentEquals(
                v.getContentDescription() == null ? "" : v.getContentDescription())))
      return type.cast(v);
    if (v instanceof ViewGroup) {
      ViewGroup g = (ViewGroup) v;
      for (int i = 0; i < g.getChildCount(); i++) {
        T x = first(g.getChildAt(i), type, desc);
        if (x != null) return x;
      }
    }
    return null;
  }

  @Test
  public void rulesPickerValidatesBeforeSavingAndAppliesExactDelay() throws Exception {
    PackageManager pm = f.svc.getPackageManager();
    ResolveInfo ri = new ResolveInfo();
    ri.activityInfo = new ActivityInfo();
    ri.activityInfo.packageName = target;
    ri.activityInfo.name = target + ".FakeMain";
    ri.activityInfo.applicationInfo = pm.getApplicationInfo(target, 0);
    ri.nonLocalizedLabel = "Studio Notebook";
    shadowOf(pm)
        .addResolveInfoForIntent(
            new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), ri);
    ac =
        Robolectric.buildActivity(
                MainActivity.class, new Intent(f.svc, MainActivity.class).putExtra("tab", "rules"))
            .setup()
            .visible()
            .windowFocusChanged(true);
    a = ac.get();
    settle();
    press(f.find(a.getWindow().getDecorView(), "Pause before opening"));
    AlertDialog picker = ShadowAlertDialog.getLatestAlertDialog();
    assertTrue(picker.isShowing());
    Field jobs = MainActivity.class.getDeclaredField("workers");
    jobs.setAccessible(true);
    ((ExecutorService) jobs.get(a)).submit(() -> {}).get(8, TimeUnit.SECONDS);
    settle();
    EditText search =
        first(picker.getWindow().getDecorView(), EditText.class, "Search selectable apps");
    assertNotNull(search);
    search.setText(target);
    settle();
    ListView list = first(picker.getWindow().getDecorView(), ListView.class, null);
    assertNotNull(list);
    assertEquals("one eligible package", 1, list.getCount());
    assertTrue(
        list.performItemClick(
            list.getAdapter().getView(0, null, list), 0, list.getItemIdAtPosition(0)));
    settle();
    AlertDialog editor = ShadowAlertDialog.getLatestAlertDialog();
    assertNotSame(picker, editor);
    assertTrue(editor.isShowing());
    EditText seconds =
        first(
            editor.getWindow().getDecorView(), EditText.class, "Opening delay in seconds (1–3600)");
    assertNotNull(seconds);
    assertTrue(seconds.isShown());
    seconds.setText("0");
    press(editor.getButton(AlertDialog.BUTTON_POSITIVE));
    assertTrue(editor.isShowing());
    assertNotNull(seconds.getError());
    assertTrue(f.store.rules().isEmpty());
    seconds.setText("2");
    press(editor.getButton(AlertDialog.BUTTON_POSITIVE));
    assertFalse(editor.isShowing());
    assertEquals(1, f.store.rules().size());
    Rule saved = f.store.rules().get(0);
    assertEquals(target, saved.getPackageName());
    assertEquals("DELAY", saved.getMode());
    assertEquals(2, saved.getDelaySeconds());
    long entered = targetEntry();
    View old = f.shown(description(saved.getLabel(), 2));
    advanceTo(entered + 1999);
    assertSame(old, f.shown("Take a breath."));
    f.advance(1);
    f.detached(old);
    f.count(1);
  }

  @Test
  public void repeatSignalsDoNotExtendWaitOrRearmUntilRealReentry() throws Exception {
    seed(3);
    long entered = targetEntry();
    View v = f.shown(description("Fixture", 3));
    f.advance(1700);
    enter(target);
    assertSame(v, f.shown("Take a breath."));
    advanceTo(entered + 2999);
    assertSame(v, f.shown("Take a breath."));
    f.advance(1);
    f.detached(v);
    enter(target);
    f.absent();
    f.count(1);
    enter(other);
    enter(target);
    View again = f.shown("Take a breath.");
    assertNotSame(v, again);
    f.advance(3000);
    f.detached(again);
    f.count(2);
  }

  @Test
  public void staleRecoveryButtonCannotPauseNextOpeningAndOldDeadlineCannotReleaseIt()
      throws Exception {
    seed(3);
    enter(target);
    View first = f.shown(pause);
    View stale = f.find(first, pause);
    f.advance(2100);
    enter(other);
    f.detached(first);
    long entered = targetEntry();
    View newer = f.shown(pause);
    assertNotSame(first, newer);
    stale.performClick();
    settle();
    assertSame(newer, f.shown(pause));
    f.advance(900);
    assertSame(newer, f.shown(pause));
    advanceTo(entered + 2999);
    assertSame(newer, f.shown(pause));
    f.advance(1);
    f.detached(newer);
    f.count(2);
  }

  @Test
  public void homeAndPauseRemainAvailableDuringLongDelay() throws Exception {
    seed(3600);
    enter(target);
    f.tap(home);
    Intent i = shadowOf((Application) f.svc.getApplicationContext()).getNextStartedActivity();
    assertNotNull(i);
    assertEquals(Intent.ACTION_MAIN, i.getAction());
    assertTrue(i.hasCategory(Intent.CATEGORY_HOME));
    enter(other);
    enter(target);
    f.tap(pause);
    enter(target);
    f.absent();
    f.advance(10000);
    f.absent();
    f.count(2);
  }
}
