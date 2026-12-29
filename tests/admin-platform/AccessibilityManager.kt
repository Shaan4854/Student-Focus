package android.view.accessibility
import android.accessibilityservice.AccessibilityServiceInfo
class AccessibilityManager{
 var listed:List<AccessibilityServiceInfo>?=emptyList()
 var fail=false
 fun getEnabledAccessibilityServiceList(flags:Int):List<AccessibilityServiceInfo>?{if(fail)throw IllegalStateException("list");return listed}
}
