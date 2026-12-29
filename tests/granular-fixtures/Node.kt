package android.view.accessibility
import android.graphics.Rect
class AccessibilityNodeInfo(val packageName:CharSequence?,val viewIdResourceName:String?=null,val rect:Rect=Rect(10,10,990,990), children:List<AccessibilityNodeInfo?> = emptyList(),val isVisibleToUser:Boolean=true,val isPassword:Boolean=false,val isEditable:Boolean=false,val isFocused:Boolean=false,val isSelected:Boolean=false,private val raw:CharSequence?=null,val className: CharSequence?=null,val isScrollable:Boolean=false,val windowId:Int=1,val isImportantForAccessibility:Boolean=true){
 val children=children.toMutableList()
 val text:CharSequence? get(){reads++;return raw}
 val childCount:Int get()=children.size
 var childRequests=0
 fun getChild(i:Int):AccessibilityNodeInfo?{childRequests++;return children.getOrNull(i)?.also{borrowed++}}
 fun getBoundsInScreen(out:Rect){out.set(rect)}
 fun recycle(){check(borrowed>0);borrowed--}
 companion object { var reads=0; var borrowed=0; @JvmStatic fun obtain(n:AccessibilityNodeInfo)=n.also{borrowed++} }
}
