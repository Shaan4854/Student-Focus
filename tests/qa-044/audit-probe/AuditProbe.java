package org.focusqa.auditprobe;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.MotionEvent;
import android.view.InputDevice;
import android.view.accessibility.AccessibilityNodeInfo;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.regex.Pattern;

/**
 * Separate, debug/test-only fixture for sterile synthetic AOSP. Does NOT access app
 * files, settings, third-party windows, device owner or production permissions.
 * Host preflight requires independently verified target APK and disposable device.
 */
public final class AuditProbe extends Instrumentation {
    private static final String TARGET = "com.shaanguard.studyfocus.hardened.lab";
    private static final Pattern TAG = Pattern.compile("[a-zA-Z0-9._-]{1,80}");
    private Bundle args;
    private UiAutomation ui;
    @Override public void onCreate(Bundle b){super.onCreate(b);args=b;start();}
    private void line(String message){Bundle b=new Bundle();b.putString("stream","\n"+message+"\n");sendStatus(0,b);}
    private static String str(CharSequence s){return s==null?"":s.toString();}
    private AccessibilityNodeInfo ownRoot() {
        AccessibilityNodeInfo n=ui.getRootInActiveWindow();
        // Never inspect unrelated app content. Stock permission/launcher scenarios use a
        // separate synthetic system QA harness, not this app-only observer.
        return n!=null&&TARGET.equals(str(n.getPackageName()))?n:null;
    }
    private AccessibilityNodeInfo find(AccessibilityNodeInfo n,String label) {
        if(n==null||!TARGET.equals(str(n.getPackageName())))return null;
        if(n.isVisibleToUser()&&(label.equalsIgnoreCase(str(n.getText()).trim())||label.equalsIgnoreCase(str(n.getContentDescription()).trim())))return n;
        for(int i=0;i<n.getChildCount();i++){
            AccessibilityNodeInfo found=find(n.getChild(i),label);if(found!=null)return found;
        }
        return null;
    }
    private AccessibilityNodeInfo requireVisible(String label)throws Exception{
        long deadline=SystemClock.uptimeMillis()+30000;
        do{AccessibilityNodeInfo n=find(ownRoot(),label);if(n!=null)return n;SystemClock.sleep(250);}while(SystemClock.uptimeMillis()<deadline);
        throw new IOException("Candidate active native label not found: "+label);
    }
    private AccessibilityNodeInfo requireFind(String label)throws Exception{
        // Find only actual visible native target. Bounded scroll in the candidate page
        // handles controls below fold and preserved scroll offsets without guessed taps.
        for(boolean forward:new boolean[]{true,false}){
            for(int j=0;j<12;j++){
                AccessibilityNodeInfo n=find(ownRoot(),label);
                if(n!=null)return n;
                AccessibilityNodeInfo container=scrollable(ownRoot());
                if(container==null||!container.performAction(forward?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD))break;
                SystemClock.sleep(250);
            }
        }
        return requireVisible(label);
    }
    private AccessibilityNodeInfo scrollable(AccessibilityNodeInfo n) {
        if(n==null||!TARGET.equals(str(n.getPackageName())))return null;
        if(n.isVisibleToUser()&&n.isScrollable())return n;
        for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo r=scrollable(n.getChild(i));if(r!=null)return r;}
        return null;
    }
    private void scroll(boolean forward)throws Exception {
        AccessibilityNodeInfo n=scrollable(ownRoot());
        if(n==null||!n.performAction(forward?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD))
            throw new IOException("No visible candidate scroll path in requested direction");
        SystemClock.sleep(220);
    }
    private void tap(String label,boolean findInScroll)throws Exception {
        AccessibilityNodeInfo n=findInScroll?requireFind(label):requireVisible(label);
        while(n!=null&&TARGET.equals(str(n.getPackageName()))){
            if(n.isEnabled()&&n.isClickable()&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK)){line("CLICK "+label);return;}
            n=n.getParent();
        }
        throw new IOException("Visible candidate target not clickable/enabled: "+label);
    }
    private void burst(String label)throws Exception{
        AccessibilityNodeInfo n=requireVisible(label);
        while(n!=null&&TARGET.equals(str(n.getPackageName()))&&!n.isClickable())n=n.getParent();
        if(n==null||!n.isEnabled()||!n.isVisibleToUser())throw new IOException("No native enabled burst target");
        Rect r=new Rect();n.getBoundsInScreen(r);
        if(r.width()<=0||r.height()<=0)throw new IOException("No real screen bounds for burst target");
        // Three real tap gestures on the current visible button centre, no guessed coords.
        // Stop immediately if another package gains foreground. This is a legitimate
        // rapid-repeat UI test, not a direct call to production model.
        long start=SystemClock.uptimeMillis();
        for(int i=0;i<3;i++){
            if(ownRoot()==null)throw new IOException("Candidate left foreground during burst");
            long down=SystemClock.uptimeMillis();
            MotionEvent d=MotionEvent.obtain(down,down,MotionEvent.ACTION_DOWN,r.exactCenterX(),r.exactCenterY(),0);
            d.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            boolean ok=ui.injectInputEvent(d,true);d.recycle();
            if(!ok)throw new IOException("Native burst down failed "+i);
            SystemClock.sleep(12);
            MotionEvent u=MotionEvent.obtain(down,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,r.exactCenterX(),r.exactCenterY(),0);
            u.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            ok=ui.injectInputEvent(u,true);u.recycle();
            if(!ok)throw new IOException("Native burst up failed "+i);
            if(i<2)SystemClock.sleep(18);
        }
        line("ACTUAL_TOUCH_BURST "+label+" attempted=3 elapsed_device_ms="+(SystemClock.uptimeMillis()-start));
    }
    private AccessibilityNodeInfo editable(AccessibilityNodeInfo n,String name) {
        if(n==null||!TARGET.equals(str(n.getPackageName())))return null;
        String hint=android.os.Build.VERSION.SDK_INT>=26?str(n.getHintText()):"";
        if(n.isVisibleToUser()&&n.isEditable()&&n.isEnabled()&&
            (name.equalsIgnoreCase(hint.trim())||name.equalsIgnoreCase(str(n.getText()).trim())||name.equalsIgnoreCase(str(n.getContentDescription()).trim())))return n;
        for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo f=editable(n.getChild(i),name);if(f!=null)return f;}
        return null;
    }
    private void type(String pair)throws Exception{
        int at=pair.indexOf('=');
        if(at<=0)throw new IOException("Require editable label=synthetic value");
        String label=pair.substring(0,at), value=pair.substring(at+1);
        if(!value.matches("[A-Za-z0-9 ._-]{1,72}"))throw new IOException("Only bounded synthetic fixture text permitted");
        long deadline=SystemClock.uptimeMillis()+30000;
        do{
            AccessibilityNodeInfo n=editable(ownRoot(),label);
            if(n!=null){
                Bundle b=new Bundle();b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value);
                if(n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b)){
                    line("TYPED synthetic fixture into "+label);return;
                }
                throw new IOException("Actual editable fixture control rejected text");
            }
            SystemClock.sleep(250);
        }while(SystemClock.uptimeMillis()<deadline);
        throw new IOException("Visible editable candidate control not found: "+label);
    }
    private void enumerate(AccessibilityNodeInfo n,JSONArray out,String path,int depth)throws Exception{
        if(n==null||!TARGET.equals(str(n.getPackageName()))||depth>64||out.length()>=5000)return;
        Rect r=new Rect();n.getBoundsInScreen(r);
        JSONObject q=new JSONObject();
        q.put("path",path);
        q.put("class",str(n.getClassName()));q.put("text",str(n.getText()));
        q.put("desc",str(n.getContentDescription()));q.put("view_id",str(n.getViewIdResourceName()));
        q.put("left",r.left);q.put("top",r.top);q.put("right",r.right);q.put("bottom",r.bottom);
        q.put("visible",n.isVisibleToUser());q.put("clickable",n.isClickable());
        q.put("long_clickable",n.isLongClickable());q.put("focusable",n.isFocusable());
        q.put("focused",n.isFocused());q.put("accessibility_focused",n.isAccessibilityFocused());
        q.put("editable",n.isEditable());q.put("scrollable",n.isScrollable());q.put("enabled",n.isEnabled());
        q.put("checkable",n.isCheckable());q.put("checked",n.isChecked());q.put("selected",n.isSelected());
        if(android.os.Build.VERSION.SDK_INT>=28)q.put("heading",n.isHeading());
        if(android.os.Build.VERSION.SDK_INT>=30)q.put("state_desc",str(n.getStateDescription()));
        JSONArray actions=new JSONArray();
        for(AccessibilityNodeInfo.AccessibilityAction a:n.getActionList()){
            actions.put(new JSONObject().put("id",a.getId()).put("label",str(a.getLabel())));
        }
        q.put("actions",actions);out.put(q);
        for(int i=0;i<n.getChildCount();i++)enumerate(n.getChild(i),out,path+"/"+i,depth+1);
    }
    private File output(){return getTargetContext().getFilesDir();}
    private void capture(String tag)throws Exception{
        if(!TAG.matcher(tag).matches())throw new IOException("Invalid evidence tag");
        if(ownRoot()==null)throw new IOException("Expected candidate active, refusing unrelated capture");
        // Wait for normal finite transition and async artwork when possible. This is
        // a settled native frame capture, not a frame-time measurement.
        SystemClock.sleep(400);
        try{ui.waitForIdle(120L,2500L);}catch(java.util.concurrent.TimeoutException ignored){}
        if(ownRoot()==null)throw new IOException("Candidate no longer active after settling");
        File json=new File(output(),tag+".json"), png=new File(output(),tag+".png");
        if(json.exists()||png.exists())throw new IOException("Use a unique evidence tag");
        JSONArray nodes=new JSONArray();
        enumerate(ownRoot(),nodes,"0",0);
        if(nodes.length()==0||ownRoot()==null)throw new IOException("No actual candidate nodes");
        Bitmap im=ui.takeScreenshot();
        if(im==null||ownRoot()==null)throw new IOException("No actual candidate screenshot");
        DisplayMetrics dm=getTargetContext().getResources().getDisplayMetrics();
        Configuration c=getTargetContext().getResources().getConfiguration();
        JSONObject report=new JSONObject()
            .put("target",TARGET).put("tag",tag).put("sdk",android.os.Build.VERSION.SDK_INT)
            .put("density",dm.density).put("density_dpi",dm.densityDpi)
            .put("font_scale_fixture_configuration",c.fontScale)
            .put("configuration_screen_width_dp",c.screenWidthDp).put("configuration_screen_height_dp",c.screenHeightDp)
            .put("screenshot_width",im.getWidth()).put("screenshot_height",im.getHeight())
            .put("nodes",nodes);
        try(FileOutputStream f=new FileOutputStream(png)){if(!im.compress(Bitmap.CompressFormat.PNG,100,f))throw new IOException("Bitmap encoding failed");}
        im.recycle();
        try(FileOutputStream f=new FileOutputStream(json)){f.write(report.toString(2).getBytes("UTF-8"));}
        line("CAPTURED "+tag+" nodes="+nodes.length()+" density="+dm.density+" fontScale="+c.fontScale);
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            ui=getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
            AccessibilityServiceInfo info=ui.getServiceInfo();
            info.flags|=AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS|AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            ui.setServiceInfo(info);
            // Explicit semicolon-separated native steps. Only candidate package content
            // can be tapped/dumped. No arbitrary ADB/shell commands or app-private reads.
            String plan=args.getString("plan","");
            if(plan.isEmpty()||plan.length()>4000)throw new IOException("No bounded QA plan");
            String[] steps=plan.split(";",-1);
            if(steps.length>120)throw new IOException("QA plan too large");
            for(String step:steps){
                int i=step.indexOf(':');
                String op=i==-1?step:step.substring(0,i), val=i==-1?"":step.substring(i+1);
                switch(op){
                    case "tap":tap(val,false);break;
                    case "tapFind":tap(val,true);break;
                    case "type":type(val);break;
                    case "burst":burst(val);break;
                    case "expect":requireVisible(val);line("VISIBLE "+val);break;
                    case "expectFind":requireFind(val);line("VISIBLE "+val);break;
                    case "scrollForward":scroll(true);break;
                    case "scrollBackward":scroll(false);break;
                    case "capture":capture(val);break;
                    default:throw new IOException("Unknown test-only QA operation");
                }
            }
            result.putString("stream","\nAUDIT_PASS\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable e){
            result.putString("stream","\nAUDIT_FAIL_OR_INCONCLUSIVE "+e.toString()+"\n");
            finish(Activity.RESULT_CANCELED,result);
        }
    }
}
