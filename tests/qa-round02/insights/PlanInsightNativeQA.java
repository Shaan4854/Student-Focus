import android.app.*;
import android.graphics.*;
import android.text.Layout;
import android.view.*;
import android.widget.*;
import com.shaanguard.studyfocus.*;
import org.junit.*;
import org.junit.runner.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import java.time.*;
import java.io.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={30,35},qualifiers="w320dp-h533dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PlanInsightNativeQA extends CalmQA {
    @Override public void matrix() {}
    private void checkTextLayout(TextView value,String id) {
        Layout l=value.getLayout();
        assertNotNull(id,l);
        assertTrue(id+" all characters represented",l.getLineEnd(l.getLineCount()-1)==value.getText().length());
        assertTrue(id+" no height clipping",value.getHeight()>=l.getHeight()+value.getTotalPaddingTop()+value.getTotalPaddingBottom());
        for(int i=0;i<l.getLineCount();i++){
            assertEquals(id+" no ellipses",0,l.getEllipsisCount(i));
            assertTrue(id+" text within width",l.getLineMax(i)<=l.getWidth()+2f);
        }
    }
    @Test public void smallPlanRow()throws Exception{
        SessionStore.INSTANCE.clearAll(app());
        int day=LocalDate.now().getDayOfWeek().getValue(); int prev=day==1?7:day-1;
        SessionStore.INSTANCE.addBlock(app(),"Physics",day,600,45);
        SessionStore.INSTANCE.addBlock(app(),"Maths",day,630,45);
        SessionStore.INSTANCE.addBlock(app(),"English",prev,1430,20);
        assertTrue(SessionStore.INSTANCE.start(app(),"Countdown","Sample",1,5,4));
        org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofSeconds(62));
        SessionStore.INSTANCE.snapshot(app());
        long work=SessionStore.INSTANCE.lastWeek(app(),LocalDate.now()).get(LocalDate.now());
        assertEquals("timer archived on this date",60000,work);
        for(float scale:new float[]{1.0f,2.0f}){
        RuntimeEnvironment.setFontScale(scale);
        for(String theme:new String[]{"paper","orbit","koi","signal","after","pop"})for(boolean dark:new boolean[]{false,true}){
            prefs().edit().putString("theme_style",theme).putBoolean("dark",dark).commit();
            ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity a=ctl.get();layout(a,320,533);
            assertTrue(need(desc(a,"Insights"),"Insights tab").performClick());
            layout(a,320,533);
            String id=RuntimeEnvironment.getApiLevel()+"/"+theme+"/"+dark+"/"+scale;
            TextView title=(TextView)need(text(a,"Plan 1h 25m · Logged 1 min"),id+" exact title");
            View row=title;
            while(row!=null&&!row.isClickable())row=row.getParent() instanceof View ? (View)row.getParent():null;
            row=need(row,id+" clickable plan row");
            TextView detail=(TextView)need(prefix(a,java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).format(LocalDate.now())+" · 3 slots/week"),id+" explicit date and slot count");
            assertTrue(detail.getText().toString().contains("clock min, overlaps once."));
            assertTrue(detail.getText().toString().contains("Logged by finish date, not by slot."));
            checkTextLayout(title,id+" title");checkTextLayout(detail,id+" detail");
            assertTrue("tap target "+id,row.getHeight()>=48&&row.getWidth()>=48&&row.isFocusable());
            if(theme.equals("paper")){
                Bitmap b=Bitmap.createBitmap(row.getWidth(),row.getHeight(),Bitmap.Config.ARGB_8888);
                row.draw(new Canvas(b));
                try(FileOutputStream f=new FileOutputStream("evidence/plan-"+RuntimeEnvironment.getApiLevel()+"-"+theme+"-"+dark+"-"+scale+".png")){b.compress(Bitmap.CompressFormat.PNG,100,f);}
                b.recycle();
            }
            assertTrue("plan opens",row.performClick());
            layout(a,320,533);
            assertNotNull("Plan destination",text(a,"Study plan"));
            assertNotNull("Weekly plan route",text(a,"Weekly plan"));
            assertNull(SessionStore.INSTANCE.snapshot(a));
            assertEquals(1,SessionStore.INSTANCE.entries(a,10,0).size());
            System.out.println("PLAN-ROW "+id+" font="+a.getResources().getConfiguration().fontScale+" height="+row.getHeight()+" titleLines="+title.getLineCount()+" detailLines="+detail.getLineCount()+" exact date and values; no clipping, action opens Plan");
            stop(ctl);
        }
        }
    }
}
