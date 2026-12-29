import android.graphics.Rect;
import android.os.Build;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import com.shaanguard.studyfocus.GranularClassifier;
import com.shaanguard.studyfocus.GuardService;
import com.shaanguard.studyfocus.GuardDiagnosticProbe;
import com.shaanguard.studyfocus.GuardProbeReason;
import com.shaanguard.studyfocus.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAccessibilityNodeInfo;
import org.robolectric.shadows.ShadowAccessibilityService;
import org.robolectric.shadows.ShadowAccessibilityWindowInfo;
import static org.robolectric.Shadows.shadowOf;
import static org.junit.Assert.*;
import java.lang.reflect.Method;
import java.util.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=30,qualifiers="w360dp-h640dp-port-mdpi")
public class AndroidProofOriginQA {
    // Exercise actual private proof method in JVM; only Android window/node inputs are authored.
    // This is deliberately NOT a bound service, phone, installed retail app or overlay attachment.
    static final String yt="com.google.android.youtube", web="com.android.chrome";
    static Rect full,upper;
    static final int CURRENT_WINDOW=41, STALE_WINDOW=98;
    static AccessibilityNodeInfo origin(AccessibilityNodeInfo n,int id) {
        // Synthetic metadata only. Use Robolectric’s test APIs; don't set app internals.
        AccessibilityWindowInfo record=AccessibilityWindowInfo.obtain();
        shadowOf(record).setId(id);
        shadowOf(n).setAccessibilityWindowInfo(record);
        assertEquals("fixture must deliver explicit requested node origin",id,n.getWindowId());
        return n;
    }
    static AccessibilityNodeInfo node(String pkg,String id,Rect r,AccessibilityNodeInfo... children) {
        AccessibilityNodeInfo n=AccessibilityNodeInfo.obtain();n.setPackageName(pkg);
        if(id!=null)n.setViewIdResourceName(pkg+":id/"+id);
        n.setVisibleToUser(true);n.setBoundsInScreen(r);
        origin(n,CURRENT_WINDOW);
        ShadowAccessibilityNodeInfo sh=shadowOf(n);for(AccessibilityNodeInfo c:children)sh.addChild(c);return n;
    }
    static AccessibilityWindowInfo win(AccessibilityNodeInfo n) {
        AccessibilityWindowInfo w=AccessibilityWindowInfo.obtain();
        ShadowAccessibilityWindowInfo s=shadowOf(w);
        s.setType(AccessibilityWindowInfo.TYPE_APPLICATION);s.setFocused(true);s.setActive(true);
        s.setId(CURRENT_WINDOW);s.setRoot(n);s.setBoundsInScreen(full);
        assertEquals("fixture selected window id",CURRENT_WINDOW,w.getId());
        assertEquals("fixture selected window root origin preserved",n.getWindowId(),w.getRoot().getWindowId());
        return w;
    }
    static Rule rule(String p,String mode,String target){return new Rule(24L,p,"Fixture",mode,30,10,0,0,127,true,false,target);}
    static Method proof;
    static Object eval(GuardService s,String pkg,Rule r,AccessibilityWindowInfo... ws)throws Exception{
        ((ShadowAccessibilityService)shadowOf(s)).setWindows(Arrays.asList(ws)); return proof.invoke(s,pkg,Collections.singletonList(r),false);
    }
    static Object content(Object p)throws Exception{Method m=p.getClass().getDeclaredMethod("getContent");m.setAccessible(true);return m.invoke(p);}
    static void check(boolean good,String label){assertTrue(label,good);System.out.println("PLATFORM-PROOF PASS api="+Build.VERSION.SDK_INT+" "+label);}
    @Test public void windowsAndContentTogether()throws Exception{
        full=new Rect(0,0,360,600); upper=new Rect(0,0,360,125);
        GuardService s=Robolectric.buildService(GuardService.class).create().get();
        proof=GuardService.class.getDeclaredMethod("proof",String.class,List.class,boolean.class);proof.setAccessible(true);
        Rule clip=rule(yt,"SHORTS",""),site=rule(web,"WEB_DENY","distraction.test");
        Object p=eval(s,yt,clip,win(node(yt,null,full,node(yt,"reel_watch_player",full))));
        check(p!=null&&((GranularClassifier.Match)content(p)).getClip(),"single-window dedicated player");
        p=eval(s,yt,clip,win(node(yt,null,full,node(yt,"watch_player",full))));
        check(p!=null&&!((GranularClassifier.Match)content(p)).getClip(),"ordinary watch untouched");
        AccessibilityNodeInfo bar=node(web,"url_bar",new Rect(30,18,320,70));bar.setText("https://distraction.test/lesson");
        p=eval(s,web,site,win(node(web,null,full,node(web,"toolbar",upper,bar))));
        check(p!=null&&Long.valueOf(24).equals(((GranularClassifier.Match)content(p)).getRule()),"native visible display URL");
        // Android's own parcelable styled string, not the JVM test shims.
        final String ff="org.mozilla.firefox", raw="https://sub.distraction.test/unit", host="distraction.test";
        Rule ffRule=rule(ff,"WEB_DENY",host);
        AccessibilityNodeInfo value=node(ff,"mozac_browser_toolbar_url_view",new Rect(30,18,320,70));
        AccessibilityNodeInfo toolbar=node(ff,"mozac_browser_toolbar",upper,value);
        SpannableString rendered=new SpannableString(raw);
        rendered.setSpan(new ForegroundColorSpan(0xff778899),0,raw.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        rendered.setSpan(new ForegroundColorSpan(0xff222222),raw.indexOf(host),raw.indexOf(host)+host.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        value.setText(rendered);
        p=eval(s,ff,ffRule,win(node(ff,null,full,toolbar)));
        check(p!=null&&Long.valueOf(24).equals(((GranularClassifier.Match)content(p)).getRule()),"Firefox native two-span shown host");
        final boolean old="previous".equals(System.getProperty("studentfocus.test.contract","candidate"));
        value.setText(raw);
        p=eval(s,ff,ffRule,win(node(ff,null,full,toolbar)));
        check(p!=null&&(old?Long.valueOf(24).equals(((GranularClassifier.Match)content(p)).getRule()):((GranularClassifier.Match)content(p)).getRule()==null),"Firefox undecorated URL-shaped text "+(old?"previously treated as URL":"fails open"));
        AccessibilityNodeInfo page=node(web,null,full,node(web,"toolbar",upper,bar));page.setClassName("android.webkit.WebView");
        p=eval(s,web,site,win(node(web,null,full,page)));check(p!=null&&((GranularClassifier.Match)content(p)).getRule()==null,"page text is not URL");
        AccessibilityNodeInfo edit=node(web,"input",upper);edit.setEditable(true);edit.setFocused(true);
        p=eval(s,web,site,win(node(web,null,full,node(web,"toolbar",upper,bar),edit)));check(p!=null&&((GranularClassifier.Match)content(p)).getRule()==null,"focused editor untouched");
        AccessibilityWindowInfo normal=win(node(yt,null,full,node(yt,"reel_watch_player",full))),ime=win(node("example.ime",null,full));shadowOf(ime).setType(AccessibilityWindowInfo.TYPE_INPUT_METHOD);
        check(eval(s,yt,clip,normal,ime)==null,"IME veto even with target player");
        AccessibilityWindowInfo pip=win(node(yt,null,full,node(yt,"reel_watch_player",full)));shadowOf(pip).setPictureInPicture(true);
        check(eval(s,yt,clip,pip)==null,"picture-in-picture veto");
        check(eval(s,yt,clip,win(node(yt,null,full)),win(node("example.other",null,full)))==null,"multi-window veto");
        check(eval(s,yt,clip,win(node("example.other",null,full)))==null,"foreground package mismatch");
        check(eval(s,yt,clip)==null,"unavailable/empty window proof");
        // Separate Android object-path test: directly calls the compiled classifier; native
        // Android Rect / Node / selection flags. No physical landscape window is asserted.
        if(!old){
            Rect box=new Rect(83,47,2083,1047);
            AccessibilityNodeInfo narrow=node(yt,"reel_player_page_container",new Rect(843,100,1323,1000));
            AccessibilityNodeInfo selected=node(yt,"shorts_tab",new Rect(96,940,251,1031));selected.setSelected(true);
            AccessibilityNodeInfo alternate=node(yt,"subscription_tab",new Rect(110,400,270,510));alternate.setSelected(true);
            AccessibilityNodeInfo author=node(yt,"channel_handle",box);author.setText("@distract");
            AccessibilityNodeInfo owner=node(yt,"video_owner",box,author);
            List<Rule> rr=Arrays.asList(clip,rule(yt,"YT_DENY","@distract"));
            GranularClassifier g=GranularClassifier.INSTANCE;
            GranularClassifier.Match matched=g.classify(node(yt,null,box,narrow,selected,owner),box,yt,rr);
            check(matched.getClip()&&Long.valueOf(24).equals(matched.getRule()),"direct classifier: narrow selected player plus genuine owner");
            matched=g.classify(node(yt,null,box,narrow,selected,owner,node(yt,"watch_player",box)),box,yt,rr);
            check(!matched.getClip()&&matched.getRule()==null,"direct classifier: narrow player contradicts normal watch");
            matched=g.classify(node(yt,null,box,narrow,selected,owner,alternate),box,yt,rr);
            check(!matched.getClip()&&matched.getRule()==null,"direct classifier: two selected destinations cannot establish owner");
        }

    }

    static Object evalChecks(GuardService s,String pkg,List<Rule> rr,boolean capture,AccessibilityWindowInfo... ws)throws Exception{
        ((ShadowAccessibilityService)shadowOf(s)).setWindows(Arrays.asList(ws));
        return proof.invoke(s,pkg,rr,capture);
    }
    static GranularClassifier.Match match(Object p)throws Exception {
        assertNotNull("window proof should be established independently of selective matching",p);
        return (GranularClassifier.Match)content(p);
    }
    @Test public void explicitOriginMatrix() throws Exception {
        full=new Rect(0,0,360,600);upper=new Rect(0,0,360,125);
        GuardService s=Robolectric.buildService(GuardService.class).create().get();
        proof=GuardService.class.getDeclaredMethod("proof",String.class,List.class,boolean.class);proof.setAccessible(true);
        Rule clip=rule(yt,"SHORTS",""),site=rule(web,"WEB_DENY","distraction.test");
        final GuardDiagnosticProbe probe=GuardDiagnosticProbe.INSTANCE;
        try {
            probe.begin();
            Object p=evalChecks(s,yt,Collections.singletonList(clip),true,
                win(node(yt,null,full,node(yt,"reel_watch_player",full))));
            check(match(p).getClip()&&probe.getLatest()==GuardProbeReason.WAITING,"origin matching root and player, dedicated positive, no attachment claim");
            // Synthetic metadata inconsistency, not a claim that real Android reports this combination.
            probe.begin();
            AccessibilityNodeInfo staleRoot=origin(node(yt,null,full,node(yt,"reel_watch_player",full)),STALE_WINDOW);
            p=evalChecks(s,yt,Collections.singletonList(clip),true,win(staleRoot));
            check(p==null&&probe.getLatest()==GuardProbeReason.WINDOW_ID_MISMATCH,"wrong same-package root origin fails proof and records generic reason");
            probe.begin();
            p=evalChecks(s,yt,Collections.singletonList(clip),true,win(origin(node(yt,null,full),-1)));
            check(p==null&&probe.getLatest()==GuardProbeReason.WINDOW_ID_MISMATCH,"undefined node origin fails against explicit selected window");
            probe.begin();
            p=evalChecks(s,yt,Collections.emptyList(),true,win(origin(node(yt,null,full),STALE_WINDOW)));
            check(p==null&&probe.getLatest()==GuardProbeReason.WINDOW_ID_MISMATCH,"whole-app route also vetoes wrong-window root");
            probe.clear();
            p=evalChecks(s,yt,Collections.singletonList(clip),false,win(origin(node(yt,null,full),STALE_WINDOW)));
            check(p==null&&probe.getLatest()==null,"probe off remains off; rejection does not record metadata");
            p=evalChecks(s,yt,Collections.emptyList(),false,win(node(yt,null,full)));
            check(p!=null,"whole-app exact same-window ordinary positive preserved");
            p=eval(s,yt,clip,win(node(yt,null,full,origin(node(yt,"reel_watch_player",full),STALE_WINDOW))));
            check(!match(p).getClip(),"stale same-package marker cannot establish selective proof");
            p=eval(s,yt,clip,win(node(yt,null,full,node(yt,"reel_watch_player",full),
                origin(node(yt,"fixture_decor",full),STALE_WINDOW))));
            check(!match(p).getClip(),"mixed visible same-target branch invalidates selective proof");
            AccessibilityNodeInfo hidden=origin(node(yt,"fixture_decor",full),STALE_WINDOW);hidden.setVisibleToUser(false);
            p=eval(s,yt,clip,win(node(yt,null,full,node(yt,"reel_watch_player",full),hidden)));
            check(match(p).getClip(),"hidden stale decoration does not veto exact current marker");
            AccessibilityNodeInfo foreign=origin(node("fixture.foreign",null,full,node(yt,"watch_player",full)),STALE_WINDOW);
            AccessibilityNodeInfo unknown=origin(node(null,null,full,node(yt,"message_thread",full)),STALE_WINDOW);
            p=eval(s,yt,clip,win(node(yt,null,full,foreign,node(yt,"reel_watch_player",full),unknown)));
            check(match(p).getClip(),"irrelevant foreign/null-package wrappers remain excluded");
            AccessibilityNodeInfo bar=node(web,"url_bar",new Rect(30,18,320,70));bar.setText("https://distraction.test/path");
            p=eval(s,web,site,win(node(web,null,full,node(web,"toolbar",upper,bar))));
            check(Long.valueOf(24).equals(match(p).getRule()),"current native browser label positive");
            AccessibilityNodeInfo staleBar=origin(node(web,"url_bar",new Rect(30,18,320,70)),STALE_WINDOW);
            staleBar.setText("https://distraction.test/path");
            p=eval(s,web,site,win(node(web,null,full,node(web,"toolbar",upper,staleBar))));
            check(match(p).getRule()==null,"stale browser label cannot match current URL");
            AccessibilityNodeInfo bar2=node(web,"url_bar",new Rect(30,18,320,70));bar2.setText("https://distraction.test/path");
            p=eval(s,web,site,win(node(web,null,full,origin(node(web,"toolbar",upper,bar2),STALE_WINDOW))));
            check(match(p).getRule()==null,"stale browser toolbar cannot authorize label");
            Rule creator=rule(yt,"YT_DENY","@fixture_distracted");
            Rect ownerBox=new Rect(0,0,360,125),labelBox=new Rect(30,18,300,70);
            AccessibilityNodeInfo handle=node(yt,"channel_handle",labelBox);handle.setText("@fixture_distracted");
            p=eval(s,yt,creator,win(node(yt,null,full,node(yt,"video_owner",ownerBox,handle))));
            check(Long.valueOf(24).equals(match(p).getRule()),"current native creator field positive");
            AccessibilityNodeInfo staleHandle=origin(node(yt,"channel_handle",labelBox),STALE_WINDOW);staleHandle.setText("@fixture_distracted");
            p=eval(s,yt,creator,win(node(yt,null,full,node(yt,"video_owner",ownerBox,staleHandle))));
            check(match(p).getRule()==null,"wrong-window creator handle cannot match");
            Rule home=rule(yt,"YT_HOME","");
            AccessibilityNodeInfo tab=node(yt,"home_tab",new Rect(10,530,100,590));tab.setSelected(true);
            AccessibilityNodeInfo feed=node(yt,"body_feed",full);feed.setScrollable(true);
            p=eval(s,yt,home,win(node(yt,null,full,tab,feed)));
            check(match(p).getHome(),"same-window Home requires selected native feed");
            AccessibilityNodeInfo staleFeed=origin(node(yt,"body_feed",full),STALE_WINDOW);staleFeed.setScrollable(true);
            p=eval(s,yt,home,win(node(yt,null,full,tab,staleFeed)));
            check(!match(p).getHome(),"wrong-window feed cannot corroborate Home");
            Rect land=new Rect(83,47,2083,1047);
            AccessibilityNodeInfo narrow=node(yt,"reel_player_page_container",new Rect(843,100,1323,1000));
            AccessibilityNodeInfo sel=node(yt,"shorts_tab",new Rect(96,940,251,1031));sel.setSelected(true);
            GranularClassifier g=GranularClassifier.INSTANCE;
            check(g.classify(node(yt,null,land,narrow,sel),land,yt,Collections.singletonList(clip)).getClip(),"same-window landscape cue direct classifier positive");
            AccessibilityNodeInfo staleSel=origin(node(yt,"shorts_tab",new Rect(96,940,251,1031)),STALE_WINDOW);staleSel.setSelected(true);
            check(!g.classify(node(yt,null,land,narrow,staleSel),land,yt,Collections.singletonList(clip)).getClip(),"wrong-window selected nav cannot corroborate pillarbox");
        }finally{probe.clear();s.onDestroy();}
    }
}
