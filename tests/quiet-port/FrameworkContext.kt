package android.content
import android.app.NotificationManager
import android.app.AlarmManager
import android.net.Uri
open class Context(val packageName:String="com.shaanguard.studyfocus.fixture"){
 companion object {const val MODE_PRIVATE=0}
 val prefs=Prefs();val nm=NotificationManager();val alarm=AlarmManager()
 val contentResolver=Resolver()
 val applicationContext get()=this
 @Suppress("UNCHECKED_CAST") fun<T>getSystemService(k:Class<T>):T?=when(k){NotificationManager::class.java->nm as T;AlarmManager::class.java->alarm as T;else->null}
 fun getSharedPreferences(name:String,mode:Int)=prefs
}
class Resolver {var boot=1}
class Prefs {
 val data=mutableMapOf<String,Any>()
 fun getString(key:String,d:String?)=data[key] as? String ?:d
 fun getInt(key:String,d:Int)=data[key] as? Int ?:d
 fun getLong(key:String,d:Long)=data[key] as? Long ?:d
 fun edit()=Editor()
 inner class Editor {
  val next=data.toMutableMap()
  fun clear()=apply{next.clear()}
  fun putString(k:String,v:String?)=apply{if(v==null)next.remove(k)else next[k]=v}
  fun putInt(k:String,v:Int)=apply{next[k]=v}
  fun putLong(k:String,v:Long)=apply{next[k]=v}
  fun commit():Boolean{data.clear();data.putAll(next);return true}
 }
}
data class ComponentName(val packageName:String,val name:String){ constructor(c:Context,k:Class<*>):this(c.packageName,k.name) }
class Intent(var action:String?=null){
 var data:Uri?=null
 var component:ComponentName?=null
 constructor(c:Context,k:Class<*>):this(){component=ComponentName(c,k)}
 fun setAction(a:String)=apply{action=a}
 fun setData(u:Uri)=apply{data=u}
 fun putExtra(k:String,v:String)=this
}
open class BroadcastReceiver {open fun onReceive(context:Context,intent:Intent){}}
