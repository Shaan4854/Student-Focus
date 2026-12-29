package android.service.notification
import android.net.Uri
data class Condition(val id:Uri,val summary:String,val state:Int,val source:Int){
 companion object {const val STATE_TRUE=1;const val STATE_FALSE=0;const val SOURCE_USER_ACTION=1}
}
data class ZenPolicy(val choices:Map<String,Int>){
 companion object {const val PEOPLE_TYPE_ANYONE=1;const val PEOPLE_TYPE_STARRED=3;const val CONVERSATION_SENDERS_IMPORTANT=2}
 class Builder {
  private val c=mutableMapOf<String,Int>()
  private fun b(k:String,v:Boolean)=apply{c[k]=if(v)1 else 0}
  fun allowAlarms(v:Boolean)=b("alarms",v);fun allowCalls(v:Int)=apply{c["calls"]=v}
  fun allowRepeatCallers(v:Boolean)=b("repeat",v);fun allowMessages(v:Int)=apply{c["messages"]=v}
  fun allowConversations(v:Int)=apply{c["conversations"]=v};fun allowMedia(v:Boolean)=b("media",v)
  fun allowSystem(v:Boolean)=b("system",v);fun allowPriorityChannels(v:Boolean)=b("priority",v)
  fun allowReminders(v:Boolean)=b("reminders",v);fun allowEvents(v:Boolean)=b("events",v)
  fun showAllVisualEffects()=b("visible",true)
  fun build()=ZenPolicy(c.toMap())
 }
}
