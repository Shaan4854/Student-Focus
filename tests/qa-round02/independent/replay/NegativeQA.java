import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import org.junit.*;import org.junit.runner.*;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.shadows.*;import org.robolectric.android.controller.*;import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="w360dp-h640dp-port-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class NegativeQA extends CalmQA{
 @Override public void matrix(){}
 @Test public void futureSchemaIsNotIdle() throws Exception {
 // Disposable fixture, never a real database. A future schema cannot be safely opened as v3.
 try(SQLiteDatabase db=app().openOrCreateDatabase("study_ledger_v1.db",0,null)){db.execSQL("CREATE TABLE future_record(s TEXT)");db.execSQL("INSERT INTO future_record VALUES('keep')");db.setVersion(4);}
 ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=ctl.get();layout(a,360,600);
 if(text(a,"Unavailable")==null)for(View v:all(a))if(!visibleText(v).isEmpty())System.out.println("QA-DEBUG "+visibleText(v));assertNotNull(text(a,"Unavailable"));assertNull(text(a,"Start session"));assertNull(prefix(a,"Subject ·"));assertFalse(need(text(a,"Timer unavailable"),"disabled primary").isEnabled());
 need(text(a,"Check timer"),"recovery link").performClick();layout(a,360,600);assertNotNull(text(a,"Timer unavailable"));assertNull(text(a,"Start 25 min"));
 try(SQLiteDatabase db=app().openOrCreateDatabase("study_ledger_v1.db",0,null);Cursor row=db.rawQuery("SELECT s FROM future_record",null)){assertEquals(4,db.getVersion());assertTrue(row.moveToFirst());assertEquals("keep",row.getString(0));}
 System.out.println("QA-NEGATIVE future schema: disabled Start; no false idle; recoverable timer screen; unknown schema and record preserved.");stop(ctl);
 }
 @Test public void savedRuleAndNoGrant(){
 assertTrue(FocusStore.Companion.get(app()).saveRule(new com.shaanguard.studyfocus.Rule(0L,"qa.fixture.optional","QA fixture","BLOCK",30,10,0,0,127,true,false,""))>0);
 prefs().edit().putBoolean("consented",true).putBoolean("protection_enabled",true).commit();
 ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup();MainActivity a=ctl.get();layout(a,360,600);
 View p=need(prefix(a,"Protection · "),"protection");String state=((TextView)p).getText().toString();assertFalse(state.contains("Blocking now"));assertFalse(state.contains("Active enforcement"));assertFalse(state.contains("Ready to check"));assertTrue(text(a,"Start session").isEnabled());
 need(desc(a,"Open settings"),"settings").performClick();layout(a,360,600);need(text(a,"View protection diagnostics"),"diagnostic shortcut").performClick();layout(a,360,600);
 AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();java.util.List<View> items=new java.util.ArrayList<>();collect(d.getWindow().getDecorView(),items);assertTrue(items.stream().anyMatch(v->visibleText(v).equals("Start local test")));d.dismiss();System.out.println("QA-NEGATIVE voluntary opt-in without Android service: "+state+"; Start unaffected; Settings diagnostics reachable.");stop(ctl);
 }
}
