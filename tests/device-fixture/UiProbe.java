package org.focusqa.probe;
import android.app.*;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.os.*;
import android.view.accessibility.*;
import android.graphics.Rect;
import java.io.*;
/** Test-only UI observer/action injector on a disposable AOSP device. Does not suppress the real guard service. */
public final class UiProbe extends Instrumentation {
    private Bundle args; private UiAutomation ui;
    @Override public void onCreate(Bundle b){super.onCreate(b);args=b;start();}
    void out(String msg){Bundle b=new Bundle();b.putString("stream","\n"+msg+"\n");sendStatus(0,b);}
    private AccessibilityNodeInfo root(){for(int i=0;i<20;i++){AccessibilityNodeInfo n=ui.getRootInActiveWindow();if(n!=null)return n;SystemClock.sleep(100);}return null;}
    private String val(CharSequence s){return s==null?"":s.toString().trim();}
    private AccessibilityNodeInfo find(AccessibilityNodeInfo n,String key){
        if(n==null)return null; if((val(n.getText()).equalsIgnoreCase(key)||val(n.getContentDescription()).equalsIgnoreCase(key))&&n.isVisibleToUser())return n;
        for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo res=find(n.getChild(i),key);if(res!=null)return res;}return null;
    }
    private void dump(AccessibilityNodeInfo n,StringBuilder b){
        if(n==null)return;String t=val(n.getText()),c=val(n.getContentDescription());if(!t.isEmpty()||!c.isEmpty()) {Rect r=new Rect();n.getBoundsInScreen(r); b.append(t).append(" ~ ").append(c).append(" ").append(r.toShortString()).append(" | ");}
        for(int i=0;i<n.getChildCount();i++)dump(n.getChild(i),b);
    }
    private AccessibilityNodeInfo scrollable(AccessibilityNodeInfo n){
      if(n==null)return null;if(n.isScrollable()&&n.isVisibleToUser())return n;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo s=scrollable(n.getChild(i));if(s!=null)return s;}return null;
    }
    @Override public void onStart(){
      Bundle result=new Bundle();try{
        ui=getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        AccessibilityServiceInfo info=ui.getServiceInfo();info.flags|=AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;ui.setServiceInfo(info);
        String op=args.getString("op","dump"),key=args.getString("key",""); boolean ok=false;AccessibilityNodeInfo n=root();
        if(op.equals("dump")){StringBuilder b=new StringBuilder();for(AccessibilityWindowInfo w:ui.getWindows()){b.append("\nWINDOW ").append(w.getType()).append(": ");dump(w.getRoot(),b);}out(b.toString());ok=true;}
        else if(op.equals("tap")||op.equals("has")){
          AccessibilityNodeInfo target=null;
          for(int j=0;j<8;j++){target=find(root(),key);if(target!=null)break;SystemClock.sleep(150);}
          if(target==null && "yes".equals(args.getString("scroll"))){
            for(int j=0;j<7;j++){AccessibilityNodeInfo s=scrollable(root());if(s==null||!s.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD))break;
              SystemClock.sleep(350);target=find(root(),key);if(target!=null)break;}
          }
          if(op.equals("has"))ok=target!=null; else while(target!=null){if(target.isClickable()&&target.performAction(AccessibilityNodeInfo.ACTION_CLICK)){ok=true;break;}target=target.getParent();}
        }else if(op.equals("scroll")){AccessibilityNodeInfo s=scrollable(n);ok=s!=null&&s.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);}
        result.putString("stream","\n"+op+"("+key+")="+ok+"\n");finish(ok?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
      } catch(Throwable e){result.putString("stream","ERROR: "+e);finish(Activity.RESULT_CANCELED,result);}
    }
}
