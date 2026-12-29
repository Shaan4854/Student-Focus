package org.focusqa.themeprobe;
import android.app.*;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.os.*;
import android.view.accessibility.*;
import android.graphics.Bitmap;
import android.graphics.Rect;
import java.io.*;
import java.util.*;
/** Disposable AOSP test fixture only. Uses native UI controls; reads no app data files. */
public final class ThemeProbe extends Instrumentation {
    private static final String PKG="com.shaanguard.studyfocus.hardened.lab";
    private static final String ACT=PKG+"/com.shaanguard.studyfocus.MainActivity";
    private Bundle args; private UiAutomation ui;
    @Override public void onCreate(Bundle b){super.onCreate(b);args=b;start();}
    private void out(String msg){Bundle b=new Bundle();b.putString("stream","\n"+msg+"\n");sendStatus(0,b);}
    private static String val(CharSequence s){return s==null?"":s.toString().trim();}
    private AccessibilityNodeInfo root(){AccessibilityNodeInfo n=ui.getRootInActiveWindow(); if(n==null||!PKG.equals(val(n.getPackageName())))return null;return n;}
    private AccessibilityNodeInfo find(AccessibilityNodeInfo n,String key){
        if(n==null)return null;
        if((val(n.getText()).equalsIgnoreCase(key)||val(n.getContentDescription()).equalsIgnoreCase(key))&&n.isVisibleToUser())return n;
        for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo res=find(n.getChild(i),key);if(res!=null)return res;}
        return null;
    }
    private AccessibilityNodeInfo get(String key) throws Exception{
        long until=SystemClock.uptimeMillis()+45000;
        do {AccessibilityNodeInfo n=find(root(),key);if(n!=null)return n;SystemClock.sleep(350);}while(SystemClock.uptimeMillis()<until);
        throw new IOException("Actual native label absent: "+key+"; tree="+tree());
    }
    private void tap(String key) throws Exception{
        AccessibilityNodeInfo n=get(key);
        while(n!=null){if(n.isClickable()&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK)){out("CLICK "+key);return;}n=n.getParent();}
        throw new IOException("Native click unsuccessful "+key);
    }
    private String tree(){StringBuilder b=new StringBuilder();dump(root(),b);return b.toString();}
    private void dump(AccessibilityNodeInfo n,StringBuilder b){
        if(n==null)return;String t=val(n.getText()),c=val(n.getContentDescription());if(!t.isEmpty()||!c.isEmpty()){
            Rect r=new Rect();n.getBoundsInScreen(r);b.append(t).append(" ~ ").append(c).append(" ").append(r.toShortString()).append(" | ");
        }
        for(int i=0;i<n.getChildCount();i++)dump(n.getChild(i),b);
    }
    private String cmd(String command) throws Exception{
        try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command));ByteArrayOutputStream b=new ByteArrayOutputStream()){
            byte[] a=new byte[4096];int n;while((n=in.read(a))!=-1)b.write(a,0,n);return b.toString("UTF-8");
        }
    }
    private void openSettings() throws Exception {
        out(cmd("am force-stop "+PKG));
        out(cmd("am start -f 0x10008000 -n "+ACT+" --es tab settings"));
        get("Settings.");
    }
    private void mode(String mode,String name)throws Exception {get("Settings.");get(name);get(mode);}
    private void today(File dir,String key,String appearance,String headline)throws Exception{
        tap("Today");get(headline);get("Today, current tab");
        Bitmap im=ui.takeScreenshot();
        if(im==null)throw new IOException("No actual screen bitmap");
        ArrayList<Double> lum=new ArrayList<>();
        for(int y=140;y<Math.min(825,im.getHeight()-100);y+=7){int c=im.getPixel(3,y);lum.add((((c>>16)&255)+((c>>8)&255)+(c&255))/3.0);}
        Collections.sort(lum);double l=lum.get(lum.size()/2);
        boolean day=appearance.equals("day");
        if(!(day?l>160:l<100))throw new IOException("Expected "+appearance+" actual background luma "+l);
        String f="theme43-"+key+"-"+appearance;
        try(FileOutputStream file=new FileOutputStream(new File(dir,f+".png"))){im.compress(Bitmap.CompressFormat.PNG,100,file);}
        try(FileOutputStream file=new FileOutputStream(new File(dir,f+".txt"))){file.write(tree().getBytes("UTF-8"));}
        im.recycle();out("NATIVE TODAY "+key+" "+appearance+" median="+l);
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            ui=getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
            AccessibilityServiceInfo info=ui.getServiceInfo();info.flags|=AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;ui.setServiceInfo(info);
            String key=args.getString("key","");
            String[] nameAndHeadline;
            switch(key){
                case "koi":nameAndHeadline=new String[]{"Koi","Find your flow."};break;
                case "signal":nameAndHeadline=new String[]{"Signal","Find your signal."};break;
                case "after":nameAndHeadline=new String[]{"After School","Study time"};break;
                case "pop":nameAndHeadline=new String[]{"Pop Press","LOCK IN!"};break;
                case "paper":nameAndHeadline=new String[]{"Paper Skies","Ready for takeoff?"};break;
                case "orbit":nameAndHeadline=new String[]{"Little Orbit","Your orbit."};break;
                default:throw new IOException("Unknown key");
            }
            String name=nameAndHeadline[0],head=nameAndHeadline[1];
            File dir=getTargetContext().getFilesDir();if(dir==null)throw new IOException("Output not available");
            openSettings();
            if(find(root(),"Midnight")!=null){tap("Midnight theme");get("Daylight");}
            tap("Choose a visual theme");tap(name);mode("Daylight",name);
            today(dir,key,"day",head);
            tap("Open settings");mode("Daylight",name);tap("Midnight theme");mode("Midnight",name);
            today(dir,key,"night",head);
            openSettings();mode("Midnight",name);
            try(FileOutputStream file=new FileOutputStream(new File(dir,"theme43-"+key+"-persisted.txt"))){file.write(tree().getBytes("UTF-8"));}
            tap("Midnight theme");mode("Daylight",name);
            out("THEME_NATIVE_PAIR_PASS "+key+" and persisted across force-stop");
            result.putString("stream","\nTHEME_PASS="+key+"\n");finish(Activity.RESULT_OK,result);
        }catch(Throwable e){out("ERROR "+e.toString());
            result.putString("stream","\nTHEME_FAIL_OR_INCONCLUSIVE="+e+"\n");finish(Activity.RESULT_CANCELED,result);
        }
    }
}
