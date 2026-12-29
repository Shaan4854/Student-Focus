import android.app.*;
import android.content.*;
import android.database.sqlite.SQLiteDatabase;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import com.shaanguard.studyfocus.Rule;
import org.junit.*;
import org.junit.runner.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;
import java.lang.reflect.*;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={30,35},qualifiers="w320dp-h533dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RuleEditorRecoveryNativeQA {
    Application app(){return RuntimeEnvironment.getApplication();}
    String visibleText(View v){return v instanceof TextView ? ((TextView)v).getText().toString():"";}
    void collect(View v,List<View> items){if(v.getVisibility()!=View.VISIBLE)return;items.add(v);if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)collect(g.getChildAt(i),items);}}
    View text(MainActivity a,String needle){List<View> rows=new ArrayList<>();collect(a.getWindow().getDecorView(),rows);for(View v:rows)if(visibleText(v).equals(needle))return v;return null;}
    View need(View v,String label){assertNotNull(label,v);return v;}
    void layout(MainActivity a,int w,int h){Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();View dec=a.getWindow().getDecorView();dec.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));dec.layout(0,0,w,h);}
    void stop(ActivityController<MainActivity> c){c.pause().stop().destroy();}

    // Robolectric creates a new isolated app/storage sandbox per test method; the Kotlin
    // singleton otherwise may still point at the previous fixture process context.
    @Before public void freshFixtureStore() throws Exception {
        Field instance=FocusStore.class.getDeclaredField("INSTANCE");instance.setAccessible(true);
        Object prior=instance.get(null);
        if(prior!=null){
            Field helper=FocusStore.class.getDeclaredField("helper");helper.setAccessible(true);
            ((android.database.sqlite.SQLiteOpenHelper)helper.get(prior)).close();
        }
        instance.set(null,null);
    }
    FocusStore fs(){return FocusStore.Companion.get(app());}
    Rule row(long id){return fs().rules().stream().filter(r->r.getId()==id).findFirst().orElseThrow();}
    long revision(){return fs().getPrefs().getLong("rules_revision",0L);}
    Rule copy(Rule old,boolean enabled,String target){return new Rule(old.getId(),old.getPackageName(),old.getLabel(),old.getMode(),old.getMinutes(),old.getDelaySeconds(),old.getStartMinute(),old.getEndMinute(),old.getDaysMask(),enabled,old.getDuringFocus(),target);}
    // Seed original-version rule rows in the disposable app DB through ordinary SQL.
    // Invalid now, accepted by the original looser grammar; no protected app data.
    void legacy(String pkg,String label,String mode,String target){
        try(SQLiteDatabase db=app().openOrCreateDatabase("focus_private.db",0,null)){
        ContentValues v=new ContentValues();
        v.put("pkg",pkg);v.put("label",label);v.put("mode",mode);
        v.put("minutes",30);v.put("delay_secs",10);v.put("start_min",1320);v.put("end_min",420);
        v.put("days",5);v.put("enabled",1);v.put("during_focus",1);v.put("target",target);
        db.insertOrThrow("rules",null,v);
        }
    }
    View inDialog(AlertDialog dlg,String exact){
        List<View> items=new ArrayList<>();collect(dlg.getWindow().getDecorView(),items);
        for(View v:items)if(visibleText(v).equals(exact))return v;
        return null;
    }
    View clickableParent(View v){while(v!=null&&!v.isClickable())v=v.getParent() instanceof View?(View)v.getParent():null;return need(v,"clickable rule row");}
    void tapRow(MainActivity a,String name){clickableParent(need(text(a,name),"rule "+name)).performClick();layout(a,320,533);}
    AlertDialog dialog(){return (AlertDialog)needDialog(ShadowAlertDialog.getLatestAlertDialog());}
    Dialog needDialog(Dialog d){assertNotNull(d);return d;}
    boolean unsupported(Rule r){return !ContentRules.INSTANCE.valid(r);}
    void noGrants(){assertFalse(fs().getPrefs().getBoolean("consented",false));assertFalse(fs().getPrefs().getBoolean("protection_enabled",false));}
    @Test public void legacyRecovery(){
        fs().clearRules();fs().getPrefs().edit().clear().commit();
        legacy("com.google.android.youtube","Old Handle","YT_ALLOW","@...");
        legacy("com.android.chrome","Old Domain","WEB_DENY","Kids.example");
        long neighbor=fs().saveRule(new Rule(0,"fixture.games","Other rule","BLOCK",20,10,0,0,127,true,false,""));
        Rule n=row(neighbor); List<Rule> legacy=new ArrayList<>();
        for(Rule r:fs().rules())if(r.getId()!=neighbor){assertTrue(unsupported(r));legacy.add(r);}
        RuntimeEnvironment.setFontScale(2.0f);
        int defects=0;
        for(Rule old:legacy){
            ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class,new Intent(app(),MainActivity.class).putExtra("tab","rules")).setup();
            MainActivity a=ctl.get();layout(a,320,533);
            tapRow(a,old.getLabel());
            AlertDialog d=dialog();
            CheckBox toggle=(CheckBox)inDialog(d,"Rule enabled");assertNotNull(toggle);assertTrue(toggle.isChecked());
            toggle.performClick();
            assertEquals("Turn off rule",d.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
            long before=revision();
            d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();layout(a,320,533);
            Rule current=row(old.getId()); boolean turnedOff=current.equals(copy(old,false,old.getTarget()));
            System.out.println("RULE-LEGACY "+RuntimeEnvironment.getApiLevel()+" "+old.getMode()+" off="+turnedOff+" revisionDelta="+(revision()-before)+" dialogShowing="+d.isShowing());
            if(!turnedOff){
                defects++;
                assertEquals(old,current);
                assertEquals(before,revision());
                assertTrue(d.isShowing());
                d.dismiss();stop(ctl);continue;
            }
            assertEquals(before+1,revision());
            assertEquals(n,row(neighbor));
            noGrants();
            assertTrue("Ordinary attempt to enable invalid target rejected",failsSave(copy(current,true,current.getTarget())));
            // Re-enable must not accept even a valid new target without a new field acknowledgment.
            tapRow(a,old.getLabel()+" · Off");
            AlertDialog edit=dialog();
            CheckBox offToggle=(CheckBox)inDialog(edit,"Rule enabled");assertNotNull(offToggle);assertFalse(offToggle.isChecked());offToggle.performClick();
            edit.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            assertFalse(row(old.getId()).getEnabled());assertEquals(before+1,revision());
            assertTrue(edit.isShowing());edit.dismiss();
            stop(ctl);
        }
        assertEquals("Invalid saved field rules must be revocable without changing target",0,defects);
    }
    @Test public void exactDisableOnly() throws Exception {
        Method release;
        try{release=FocusStore.class.getMethod("turnOffSavedRule",Rule.class);}
        catch(NoSuchMethodException noApi){org.junit.Assume.assumeTrue("before release API",false);return;}
        fs().clearRules();fs().getPrefs().edit().clear().commit();
        long id=fs().saveRule(new Rule(0,"com.android.chrome","Study sites","WEB_ALLOW",30,10,1320,420,5,true,true,"school.example"));
        long other=fs().saveRule(new Rule(0,"fixture.games","Other","BLOCK",30,10,0,0,127,true,false,""));
        Rule original=row(id), neighbor=row(other);
        long rev=revision();
        List<Rule> stale=List.of(
            new Rule(0,original.getPackageName(),original.getLabel(),original.getMode(),30,10,1320,420,5,true,true,original.getTarget()),
            new Rule(other,original.getPackageName(),original.getLabel(),original.getMode(),30,10,1320,420,5,true,true,original.getTarget()),
            new Rule(id,"com.microsoft.emmx",original.getLabel(),original.getMode(),30,10,1320,420,5,true,true,original.getTarget()),
            new Rule(id,original.getPackageName(),"Already renamed",original.getMode(),30,10,1320,420,5,true,true,original.getTarget()),
            new Rule(id,original.getPackageName(),original.getLabel(),"WEB_DENY",30,10,1320,420,5,true,true,original.getTarget()),
            new Rule(id,original.getPackageName(),original.getLabel(),original.getMode(),31,10,1320,420,5,true,true,original.getTarget()),
            new Rule(id,original.getPackageName(),original.getLabel(),original.getMode(),30,11,1320,420,5,true,true,original.getTarget()),
            new Rule(id,original.getPackageName(),original.getLabel(),original.getMode(),30,10,1321,420,5,true,true,original.getTarget()),
            new Rule(id,original.getPackageName(),original.getLabel(),original.getMode(),30,10,1320,421,5,true,true,original.getTarget()),
            new Rule(id,original.getPackageName(),original.getLabel(),original.getMode(),30,10,1320,420,7,true,true,original.getTarget()),
            new Rule(id,original.getPackageName(),original.getLabel(),original.getMode(),30,10,1320,420,5,true,false,original.getTarget()),
            copy(original,true,"other.example"),
            copy(original,false,original.getTarget()),
            neighbor
        );
        for(Rule r:stale){
            assertEquals(Boolean.FALSE,release.invoke(fs(),r));
            assertEquals(rev,revision());assertEquals(original,row(id));assertEquals(neighbor,row(other));
        }
        assertEquals(Boolean.TRUE,release.invoke(fs(),original));
        assertEquals(rev+1,revision());assertEquals(copy(original,false,original.getTarget()),row(id));assertEquals(neighbor,row(other));
        assertEquals(Boolean.FALSE,release.invoke(fs(),original));assertEquals(rev+1,revision());
        assertEquals(Boolean.FALSE,release.invoke(fs(),row(id)));assertEquals(rev+1,revision());
        fs().deleteRule(id);long postDelete=revision();
        assertEquals(Boolean.FALSE,release.invoke(fs(),original));assertEquals(postDelete,revision());
        noGrants();
        System.out.println("RULE-CAS "+RuntimeEnvironment.getApiLevel()+" 14 mismatches/absent/already-off revision idempotence + exact valid release passed");
    }
    boolean failsSave(Rule r){try{fs().saveRule(r);return false;}catch(IllegalArgumentException e){return true;}}
}
