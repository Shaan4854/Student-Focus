import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.accessibilityservice.*;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Rect;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;

/**
 * Authored binder window metadata and address bar, never a live app. Production GuardService,
 * classifier, sqlite, event router, WindowManager attachment, and actionable controls are
 * exercised.
 */
@RunWith(RobolectricTestRunner.class)
@Config(
    sdk = 30,
    qualifiers = "en-rUS-w360dp-h640dp-port-mdpi",
    shadows = {WindowReturnQA.Binder.class})
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class WindowReturnQA {
  static final String APP = "org.example.studyfixture",
      BROWSER = "com.android.chrome",
      OTHER = "org.example.neutralfixture",
      SYS = "com.android.systemui";
  static final String WHOLE = "Fixture is on your focus list. You are always in control.",
      WEB = "Your website rule is on for Test browser.";
  static final String PAUSE = "Pause all protection for 5 min", HOME = "Return to my home screen";
  static Rect FULL, HALF, LOWER;
  static final int W = 41, FOREIGN = 88;
  static int activeReads, windowsReads;

  enum Shape {
    NONE,
    FULL,
    SPLIT,
    PIP,
    PIP_WITH_OTHER,
    STALE_ID,
    KEYBOARD
  }

  enum Page {
    DENY,
    STUDY,
    EDIT,
    NO_BAR
  }

  static Shape shape;
  static Page page;
  static String display, active;
  static AccessibilityServiceInfo info;

  static void state(String pkg, Shape next, Page site) {
    display = pkg;
    active = pkg;
    shape = next;
    page = site;
  }

  @Implements(AccessibilityService.class)
  public static class Binder extends ShadowAccessibilityService {
    @Implementation
    protected AccessibilityServiceInfo getServiceInfo() {
      return info;
    }

    @Implementation
    protected void setServiceInfo(AccessibilityServiceInfo next) {
      info = next;
    }

    @Implementation
    protected AccessibilityNodeInfo getRootInActiveWindow() {
      activeReads++;
      return shape == Shape.NONE || active == null ? null : root(active, W, FULL);
    }

    @Override
    @Implementation
    protected List<AccessibilityWindowInfo> getWindows() {
      windowsReads++;
      if (shape == Shape.NONE) return Collections.emptyList();
      boolean split = shape == Shape.SPLIT;
      boolean pip = shape == Shape.PIP || shape == Shape.PIP_WITH_OTHER;
      Rect r = split ? HALF : FULL;
      AccessibilityWindowInfo a = win(display, W, AccessibilityWindowInfo.TYPE_APPLICATION, pip, r);
      if (split || shape == Shape.PIP_WITH_OTHER)
        return Arrays.asList(
            a, win(OTHER, FOREIGN, AccessibilityWindowInfo.TYPE_APPLICATION, false, LOWER));
      if (shape == Shape.KEYBOARD)
        return Arrays.asList(
            a, win("org.example.ime", 67, AccessibilityWindowInfo.TYPE_INPUT_METHOD, false, LOWER));
      return Collections.singletonList(a);
    }
  }

  static AccessibilityNodeInfo node(
      String pkg, int id, String name, Rect r, AccessibilityNodeInfo... kids) {
    AccessibilityNodeInfo n = AccessibilityNodeInfo.obtain();
    n.setPackageName(pkg);
    n.setBoundsInScreen(r);
    n.setVisibleToUser(true);
    if (name != null) n.setViewIdResourceName(pkg + ":id/" + name);
    AccessibilityWindowInfo w = AccessibilityWindowInfo.obtain();
    shadowOf(w).setId(id);
    shadowOf(n).setAccessibilityWindowInfo(w);
    for (AccessibilityNodeInfo k : kids) shadowOf(n).addChild(k);
    return n;
  }

  static AccessibilityNodeInfo root(String pkg, int id, Rect bounds) {
    if (!BROWSER.equals(pkg) || page == Page.NO_BAR) return node(pkg, id, null, bounds);
    AccessibilityNodeInfo n = node(pkg, id, "url_bar", new Rect(30, 10, 325, 48));
    n.setText(page == Page.STUDY ? "https://study.example/lesson" : "https://games.example/play");
    if (page == Page.EDIT) {
      n.setEditable(true);
      n.setFocused(true);
    }
    return node(pkg, id, null, bounds, node(pkg, id, "toolbar", new Rect(0, 0, 360, 64), n));
  }

  static AccessibilityWindowInfo win(String pkg, int id, int type, boolean pip, Rect bounds) {
    AccessibilityWindowInfo w = AccessibilityWindowInfo.obtain();
    ShadowAccessibilityWindowInfo s = shadowOf(w);
    s.setId(id);
    s.setType(type);
    s.setActive(id == W);
    s.setFocused(id == W);
    s.setBoundsInScreen(bounds);
    s.setRoot(root(pkg, shape == Shape.STALE_ID && id == W ? FOREIGN : id, bounds));
    if (pip)
      try {
        AccessibilityWindowInfo.class
            .getMethod("setPictureInPicture", boolean.class)
            .invoke(w, true);
        assertTrue("binder fixture must express PiP", w.isInPictureInPictureMode());
      } catch (ReflectiveOperationException ex) {
        throw new AssertionError(ex);
      }
    return w;
  }

  ActivityController<Activity> ac;
  ServiceController<GuardService> sc;
  GuardService svc;
  FocusStore store;

  void idle() {
    shadowOf(Looper.getMainLooper()).idle();
  }

  void advance(long ms) {
    shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms));
  }

  void flush() throws Exception {
    Field f = GuardService.class.getDeclaredField("worker");
    f.setAccessible(true);
    ((ExecutorService) f.get(svc)).submit(() -> {}).get(10, TimeUnit.SECONDS);
    idle();
  }

  void install(String pkg, int uid) {
    PackageInfo p = new PackageInfo();
    p.packageName = pkg;
    p.applicationInfo = new ApplicationInfo();
    p.applicationInfo.packageName = pkg;
    p.applicationInfo.enabled = true;
    p.applicationInfo.uid = uid;
    shadowOf(svc.getPackageManager()).installPackage(p);
  }

  void signal(int type, String sender, int mask) throws Exception {
    AccessibilityEvent e = AccessibilityEvent.obtain(type);
    e.setPackageName(sender);
    if (type == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
      AccessibilityEvent.class.getMethod("setWindowChanges", int.class).invoke(e, mask);
      assertEquals(mask, e.getWindowChanges());
    }
    svc.onAccessibilityEvent(e);
    idle();
  }

  void change(int mask) throws Exception {
    signal(AccessibilityEvent.TYPE_WINDOWS_CHANGED, SYS, mask);
  }

  void content(String pkg) throws Exception {
    signal(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, pkg, 0);
    advance(210);
  }

  void entry(String pkg, Page site) throws Exception {
    state(pkg, Shape.FULL, site);
    signal(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, pkg, 0);
  }

  void count(int expected) throws Exception {
    flush();
    assertEquals("acknowledged attachment journal", expected, store.interventionCountToday());
  }

  View panel() throws Exception {
    Field f = GuardService.class.getDeclaredField("view");
    f.setAccessible(true);
    return (View) f.get(svc);
  }

  TextView find(View v, String label) {
    if (v instanceof TextView && label.contentEquals(((TextView) v).getText())) return (TextView) v;
    if (v instanceof ViewGroup) {
      ViewGroup g = (ViewGroup) v;
      for (int i = 0; i < g.getChildCount(); i++) {
        TextView z = find(g.getChildAt(i), label);
        if (z != null) return z;
      }
    }
    return null;
  }

  View shown(String label) throws Exception {
    View v = panel();
    assertNotNull("missing panel: " + label, v);
    assertTrue(v.isAttachedToWindow());
    assertTrue(v.isShown());
    TextView b = find(v, label);
    assertNotNull(label, b);
    assertTrue(b.isShown());
    return v;
  }

  void absent() throws Exception {
    assertNull("no active app guard view", panel());
  }

  void detached(View old) throws Exception {
    absent();
    assertFalse("previous panel remains attached", old.isAttachedToWindow());
    assertFalse(old.isShown());
  }

  void tap(String label) throws Exception {
    View v = shown(label);
    TextView b = find(v, label);
    assertTrue(b.isEnabled());
    assertTrue(b.performClick());
    idle();
    detached(v);
  }

  @Before
  public void setup() throws Exception {
    assertEquals("simulated platform", Integer.getInteger("window.qa.api").intValue(), Build.VERSION.SDK_INT);
    FULL = new Rect(0, 0, 360, 620);
    HALF = new Rect(0, 0, 360, 300);
    LOWER = new Rect(0, 320, 360, 620);
    state(OTHER, Shape.NONE, Page.STUDY);
    activeReads = windowsReads = 0;
    info = new AccessibilityServiceInfo();
    info.eventTypes =
        AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED | AccessibilityEvent.TYPE_WINDOWS_CHANGED;
    ac = Robolectric.buildActivity(Activity.class).setup().visible();
    idle();
    sc = Robolectric.buildService(GuardService.class).create();
    svc = sc.get();
    store = FocusStore.Companion.get(svc);
    install(APP, 14400);
    install(BROWSER, 14401);
    store.clearRules();
    store.clearInterventions();
    store
        .getPrefs()
        .edit()
        .remove("guard_pause_clock_v1")
        .putLong("pause_until_wall", 0L)
        .putBoolean("consented", true)
        .putBoolean("protection_enabled", true)
        .commit();
    store.saveRule(
        new com.shaanguard.studyfocus.Rule(
            0, APP, "Fixture", "BLOCK", 30, 10, 0, 0, 127, true, false, ""));
    store.saveRule(
        new com.shaanguard.studyfocus.Rule(
            0,
            BROWSER,
            "Test browser",
            "WEB_DENY",
            30,
            10,
            0,
            0,
            127,
            true,
            false,
            "games.example"));
    shadowOf(svc.getSystemService(PowerManager.class)).setIsInteractive(true);
    Method m = GuardService.class.getDeclaredMethod("onServiceConnected");
    m.setAccessible(true);
    m.invoke(svc);
    flush();
    idle();
    count(0);
  }

  @After
  public void end() {
    if (sc != null) sc.destroy();
    if (ac != null) ac.pause().stop().destroy();
  }

  @Test
  public void splitReleasesFullAppThenSingleRemovalCueRestoresItAndHomeWorks() throws Exception {
    entry(APP, Page.NO_BAR);
    View v = shown(WHOLE);
    count(1);
    state(APP, Shape.SPLIT, Page.NO_BAR);
    change(AccessibilityEvent.WINDOWS_CHANGE_ADDED);
    detached(v);
    advance(1200);
    absent();
    count(1);
    state(APP, Shape.FULL, Page.NO_BAR);
    change(AccessibilityEvent.WINDOWS_CHANGE_REMOVED);
    shown(WHOLE);
    count(2);
    tap(HOME);
    Intent i = shadowOf((Application) svc.getApplicationContext()).getNextStartedActivity();
    assertNotNull("Home intent recorded", i);
    assertEquals(Intent.ACTION_MAIN, i.getAction());
    assertTrue(i.hasCategory(Intent.CATEGORY_HOME));
    count(2);
  }

  @Test
  public void pipWithoutSecondListedWindowIsStillOpenAndPipOnlyExitRecovers() throws Exception {
    entry(APP, Page.DENY);
    View v = shown(WHOLE);
    state(APP, Shape.PIP, Page.DENY);
    change(AccessibilityEvent.WINDOWS_CHANGE_PIP);
    detached(v);
    advance(1200);
    absent();
    count(1);
    state(APP, Shape.FULL, Page.NO_BAR);
    change(AccessibilityEvent.WINDOWS_CHANGE_PIP);
    shown(WHOLE);
    tap(PAUSE);
    entry(BROWSER, Page.DENY);
    absent();
    count(2);
  }

  @Test
  public void expiredBrowserRetryDoesNotReadForeignContentOrBusyPoll() throws Exception {
    entry(BROWSER, Page.DENY);
    View v = shown(WEB);
    state(BROWSER, Shape.SPLIT, Page.DENY);
    change(AccessibilityEvent.WINDOWS_CHANGE_BOUNDS);
    detached(v);
    advance(1300);
    int wr = windowsReads, rr = activeReads;
    for (int i = 0; i < 8; i++) signal(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, OTHER, 0);
    advance(4000);
    assertEquals(wr, windowsReads);
    assertEquals(rr, activeReads);
    absent();
    count(1);
    state(BROWSER, Shape.FULL, Page.DENY);
    change(AccessibilityEvent.WINDOWS_CHANGE_BOUNDS);
    shown(WEB);
    count(2);
  }

  @Test
  public void splitReturnsToDifferentConfiguredAppNotOriginalRule() throws Exception {
    entry(APP, Page.NO_BAR);
    View v = shown(WHOLE);
    state(APP, Shape.SPLIT, Page.NO_BAR);
    change(AccessibilityEvent.WINDOWS_CHANGE_ADDED);
    detached(v);
    advance(1300);
    state(BROWSER, Shape.FULL, Page.STUDY);
    change(AccessibilityEvent.WINDOWS_CHANGE_REMOVED);
    absent();
    content(BROWSER);
    absent();
    count(1);
    state(BROWSER, Shape.FULL, Page.DENY);
    content(BROWSER);
    shown(WEB);
    assertNull(find(panel(), WHOLE));
    count(2);
  }

  @Test
  public void staleRootIdCannotPaintAfterSplitAndProofOnlyReturnsOnFreshCue() throws Exception {
    entry(BROWSER, Page.DENY);
    View v = shown(WEB);
    state(BROWSER, Shape.SPLIT, Page.DENY);
    change(AccessibilityEvent.WINDOWS_CHANGE_ADDED);
    detached(v);
    state(BROWSER, Shape.STALE_ID, Page.DENY);
    change(AccessibilityEvent.WINDOWS_CHANGE_REMOVED);
    advance(1300);
    absent();
    count(1);
    state(BROWSER, Shape.FULL, Page.DENY);
    change(AccessibilityEvent.WINDOWS_CHANGE_FOCUSED);
    shown(WEB);
    count(2);
  }

  @Test
  public void neutralForegroundAfterPipNeverUsesStaleTargetEventPackage() throws Exception {
    entry(BROWSER, Page.DENY);
    View v = shown(WEB);
    state(BROWSER, Shape.PIP_WITH_OTHER, Page.DENY);
    change(AccessibilityEvent.WINDOWS_CHANGE_PIP);
    detached(v);
    advance(1300);
    state(OTHER, Shape.FULL, Page.NO_BAR);
    signal(
        AccessibilityEvent.TYPE_WINDOWS_CHANGED,
        BROWSER,
        AccessibilityEvent.WINDOWS_CHANGE_REMOVED);
    absent();
    signal(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, BROWSER, 0);
    advance(1300);
    absent();
    count(1);
  }

  @Test
  public void returnToEditedOrMissingAddressDoesNotReusePreviousBlockedHost() throws Exception {
    entry(BROWSER, Page.DENY);
    View v = shown(WEB);
    state(BROWSER, Shape.SPLIT, Page.DENY);
    change(AccessibilityEvent.WINDOWS_CHANGE_ADDED);
    detached(v);
    state(BROWSER, Shape.FULL, Page.EDIT);
    change(AccessibilityEvent.WINDOWS_CHANGE_REMOVED);
    absent();
    state(BROWSER, Shape.KEYBOARD, Page.EDIT);
    change(AccessibilityEvent.WINDOWS_CHANGE_ADDED);
    advance(1300);
    absent();
    state(BROWSER, Shape.FULL, Page.NO_BAR);
    change(AccessibilityEvent.WINDOWS_CHANGE_REMOVED);
    absent();
    state(BROWSER, Shape.FULL, Page.STUDY);
    content(BROWSER);
    absent();
    count(1);
    state(BROWSER, Shape.FULL, Page.DENY);
    content(BROWSER);
    shown(WEB);
    count(2);
  }

  @Test
  public void titleOnlyCueDoesNotWakeExpiredSearchButActiveCueDoes() throws Exception {
    entry(APP, Page.NO_BAR);
    View v = shown(WHOLE);
    state(APP, Shape.SPLIT, Page.NO_BAR);
    change(AccessibilityEvent.WINDOWS_CHANGE_ADDED);
    detached(v);
    advance(1300);
    state(APP, Shape.FULL, Page.NO_BAR);
    int wr = windowsReads, rr = activeReads;
    change(AccessibilityEvent.WINDOWS_CHANGE_TITLE);
    absent();
    assertEquals(wr, windowsReads);
    assertEquals(rr, activeReads);
    change(AccessibilityEvent.WINDOWS_CHANGE_ACTIVE);
    shown(WHOLE);
    count(2);
  }

  @Test
  public void queuedBrowserContentCannotReattachOverNewSplitOrPausedProtection() throws Exception {
    entry(BROWSER, Page.STUDY);
    absent();
    state(BROWSER, Shape.FULL, Page.DENY);
    signal(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, BROWSER, 0);
    advance(95);
    absent();
    state(BROWSER, Shape.SPLIT, Page.DENY);
    change(AccessibilityEvent.WINDOWS_CHANGE_ADDED);
    advance(1300);
    absent();
    count(0);
    state(BROWSER, Shape.FULL, Page.DENY);
    change(AccessibilityEvent.WINDOWS_CHANGE_REMOVED);
    shown(WEB);
    count(1);
    signal(AccessibilityEvent.TYPE_VIEW_SELECTED, BROWSER, 0);
    tap(PAUSE);
    advance(450);
    absent();
    entry(APP, Page.NO_BAR);
    absent();
    count(1);
  }
}
