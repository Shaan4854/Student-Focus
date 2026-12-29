package com.shaanguard.studyfocus
import android.content.Context
import android.content.Prefs
object LocalRetention {fun boot(c:Context)="boot:41"}
class FocusStore(val prefs:Prefs) {
 companion object {const val RULES_REVISION="rules_revision";fun get(c:Context)=FocusStore(c.preferences)}
}
class UiKit(c:Context,d:Boolean){
 val style="orbit";val skinHeroInk=0;val skinHeroAccent=0;val skinHeroMuted=0
}
class FocusSnapshot(val paused:Boolean=false,val phase:Phase=Phase()) {
 class Phase(val completed:Boolean=false,val rest:Boolean=false,val remaining:Long=30000)
}
class GuardService{
 companion object{var connected=false;var visible:Long?=null
 fun attachedInterventionRuleId()=visible}
}
object UsageReader {var access=true;var fail=false
 fun hasAccess(c:Context):Boolean{if(fail)throw IllegalStateException("usage");return access}
}
