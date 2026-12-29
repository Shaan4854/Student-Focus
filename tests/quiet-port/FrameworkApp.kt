package android.app
import android.content.*
import android.net.Uri
import android.service.notification.*
open class Activity:Context(){fun startActivity(i:Intent){}}
class AlertDialog {
 class Builder(a:Activity) {
  fun setTitle(s:String)=this;fun setMessage(s:String)=this
  fun setNegativeButton(s:String,f:((Any?,Int)->Unit)?)=this
  fun setPositiveButton(s:String,f:((Any?,Int)->Unit)?)=this
  fun setNeutralButton(s:String,f:((Any?,Int)->Unit)?)=this
  fun show()=AlertDialog()
 }
}
class AutomaticZenRule(var conditionId:Uri?,var configurationActivity:ComponentName?,var isEnabled:Boolean,
 var interruptionFilter:Int,var zenPolicy:ZenPolicy?,var manual:Boolean=true){
 class Builder(n:String,u:Uri){
  val r=AutomaticZenRule(u,null,true,0,null)
  fun setConfigurationActivity(c:ComponentName)=apply{r.configurationActivity=c}
  fun setEnabled(v:Boolean)=apply{r.isEnabled=v}
  fun setManualInvocationAllowed(v:Boolean)=apply{r.manual=v}
  fun setInterruptionFilter(v:Int)=apply{r.interruptionFilter=v}
  fun setZenPolicy(v:ZenPolicy)=apply{r.zenPolicy=v}
  fun build()=r
 }
}
class NotificationManager {
 companion object {const val INTERRUPTION_FILTER_PRIORITY=2}
 var isNotificationPolicyAccessGranted=true
 var userManaged=true
 val entries=linkedMapOf<String,AutomaticZenRule>()
 val states=mutableMapOf<String,Int>()
 val activations=mutableListOf<String>()
 val removals=mutableListOf<String>()
 var queryFails=false
 var beforeActivation:(()->Unit)?=null
 val automaticZenRules:Map<String,AutomaticZenRule> get(){check(isNotificationPolicyAccessGranted&&!queryFails);return entries.toMap()}
 fun areAutomaticZenRulesUserManaged()=userManaged
 fun getAutomaticZenRuleState(id:String):Int{check(isNotificationPolicyAccessGranted);return states[id]?:0}
 fun addAutomaticZenRule(r:AutomaticZenRule):String{check(isNotificationPolicyAccessGranted);val id="r"+(entries.size+1)+"-"+System.nanoTime();entries[id]=r;states[id]=0;return id}
 fun getAutomaticZenRule(id:String):AutomaticZenRule?{check(isNotificationPolicyAccessGranted);return entries[id]}
 fun setAutomaticZenRuleState(id:String,c:Condition){check(isNotificationPolicyAccessGranted);check(id in entries);activations.add(id);states[id]=c.state}
 fun removeAutomaticZenRule(id:String):Boolean{check(isNotificationPolicyAccessGranted);removals.add(id);states.remove(id);return entries.remove(id)!=null}
}
class PendingIntent(val intent:Intent,val key:String,val flags:Int){
 companion object {
  const val FLAG_UPDATE_CURRENT=1;const val FLAG_IMMUTABLE=2;const val FLAG_NO_CREATE=4
  val live=mutableMapOf<String,PendingIntent>()
  fun getBroadcast(c:Context,n:Int,i:Intent,flags:Int):PendingIntent?{
   val k=c.packageName+"|"+i.action+"|"+i.data
   if(flags and FLAG_NO_CREATE!=0)return live[k]
   return live.getOrPut(k){PendingIntent(i,k,flags)}
  }
 }
 fun cancel(){live.remove(key)}
}
class AlarmManager {
 companion object {const val ELAPSED_REALTIME=3}
 val alarms=mutableMapOf<String,PendingIntent>()
 var onSchedule:(()->Unit)?=null
 fun set(type:Int,deadline:Long,pi:PendingIntent?){check(type==ELAPSED_REALTIME);checkNotNull(pi);alarms[pi.key]=pi;onSchedule?.invoke()}
 fun cancel(pi:PendingIntent){alarms.remove(pi.key)}
}
