import android.content.*;
import android.graphics.*;
import android.os.Build;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.security.MessageDigest;
import java.nio.ByteBuffer;
import com.shaanguard.studyfocus.MainActivity;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=30,qualifiers="en-rUS-w320dp-h533dp-port-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TabVisualQA {
 @Test public void barPixelsAndAvailableWidths() throws Exception {
  TabNameQA q=new TabNameQA(); RuntimeEnvironment.setFontScale(2f);
  for(String theme:new String[]{"orbit","paper","koi","signal","after","pop"})for(boolean night:new boolean[]{false,true}){
   RuntimeEnvironment.getApplication().getSharedPreferences("focus_settings",0).edit()
     .putString("theme_style",theme).putBoolean("dark",night).putBoolean("reduce_motion",true).commit();
   q.ctx=theme+"-"+(night?"midnight":"daylight");ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup();
   MainActivity a=c.get(); q.layout(a,320,533); q.choose(a,4); q.layout(a,320,533);
   View item=(View)q.tabs(a)[4].getParent();View bar=(View)((View)item.getParent()).getParent();
   Bitmap b=Bitmap.createBitmap(bar.getWidth(),bar.getHeight(),Bitmap.Config.ARGB_8888);
   bar.draw(new Canvas(b));int n=b.getWidth()*b.getHeight();int[] px=new int[n];b.getPixels(px,0,b.getWidth(),0,0,b.getWidth(),b.getHeight());
   ByteBuffer bytes=ByteBuffer.allocate(4*n);int first=px[0],different=0;
   for(int argb:px){bytes.putInt(argb);if(argb!=first)different++;}
   assertTrue("crop cannot be visually blank",different>=100);
   System.out.println("PIX|"+q.ctx+"|"+b.getWidth()+"x"+b.getHeight()+"|"+HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.array())));
   b.recycle();
   if(theme.equals("orbit")&&!night){
    // Detect every focus label actually reachable with this font and Android version,
    // rather than assuming a spelled example necessarily fits a real device.
    TreeSet<String> seen=new TreeSet<>();View original=item;
    for(int w=260;w<=440;w+=2){
     q.layout(a,w,533);TextView label=q.tabs(a)[2]; View root=(View)label.getParent();
     String shown=label.getText().toString(),expected=shown+(shown.equals("Focus")?"":", Focus");
     assertEquals(Boolean.getBoolean("qa.fixed")?expected:"Focus",String.valueOf(root.createAccessibilityNodeInfo().getContentDescription()));
     assertSame(original,q.tabs(a)[4].getParent());seen.add(shown);
    }System.out.println("SWEEP|api="+Build.VERSION.SDK_INT+"|widths=91|focusCaptions="+seen);
   }
   c.pause().stop().destroy();
  }
 }
}
