package android.app
import android.content.*
open class Activity:Context(){
 val launches=mutableListOf<Intent>()
 var launchFailure:RuntimeException?=null
 var lastDialog:AlertDialog?=null
 fun startActivity(i:Intent){launchFailure?.let{throw it};launches.add(i)}
}
class PendingIntent{companion object{const val FLAG_IMMUTABLE=1;const val FLAG_UPDATE_CURRENT=2;fun getActivity(c:Context,n:Int,i:Intent,f:Int)=PendingIntent()}}
class AlertDialog(var caption:String="",var message:String="",val buttons:MutableMap<String,((Any?,Int)->Unit)?> = mutableMapOf()){
 fun click(label:String){buttons[label]?.invoke(null,0)}
 class Builder(val a:Activity){
  private val d=AlertDialog()
  fun setTitle(s:String)=apply{d.caption=s}
  fun setMessage(s:String)=apply{d.message=s}
  fun setNegativeButton(s:String,f:((Any?,Int)->Unit)?)=apply{d.buttons[s]=f}
  fun setPositiveButton(s:String,f:((Any?,Int)->Unit)?)=apply{d.buttons[s]=f}
  fun setNeutralButton(s:String,f:((Any?,Int)->Unit)?)=apply{d.buttons[s]=f}
  fun show()=d.also{a.lastDialog=d}
 }
}
