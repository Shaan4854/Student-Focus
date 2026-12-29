package android.content
import android.app.admin.DevicePolicyManager
import android.view.accessibility.AccessibilityManager
import android.content.pm.PackageManager
open class Context(val packageName:String="com.shaanguard.studyfocus.calm.preview.lab"){
 val policy=DevicePolicyManager();val accessibility=AccessibilityManager()
 val packageManager=PackageManager();val contentResolver=Resolver()
 var unavailableDpm=false;var failDpmLookup=false;var failAccessibilityLookup=false
 val applicationContext get()=this
 val preferences=Prefs()
 @Suppress("UNCHECKED_CAST") fun<T>getSystemService(k:Class<T>):T?=when(k){
  DevicePolicyManager::class.java->{if(failDpmLookup)throw IllegalStateException("lookup");if(unavailableDpm)null else policy as T}
  AccessibilityManager::class.java->{if(failAccessibilityLookup)throw IllegalStateException("lookup");accessibility as T}
  else->null
 }
 fun getString(id:Int)="Optional uninstall reminder"
}
typealias SharedPreferences=Prefs
class Prefs {
 val data=mutableMapOf<String,Any>()
 var fail=false
 fun getBoolean(k:String,d:Boolean):Boolean{if(fail)throw IllegalStateException("prefs");return data[k] as? Boolean?:d}
 fun getLong(k:String,d:Long):Long{if(fail)throw IllegalStateException("prefs");return data[k] as? Long?:d}
 fun getString(k:String,d:String?):String?=data[k]?.let{it as String}?:d
 fun edit()=Editor(this)
 class Editor(val p:Prefs){fun apply(){};fun putString(k:String,v:String)=apply{p.data[k]=v};fun putBoolean(k:String,v:Boolean)=apply{p.data[k]=v};fun putLong(k:String,v:Long)=apply{p.data[k]=v}}
}
class Resolver {var selected:String?="";var fail=false}
data class ComponentName(val packageName:String,val className:String){constructor(c:Context,k:Class<*>):this(c.packageName,k.name)}
class Intent(var action:String?=null){
 var component:ComponentName?=null;val extras=mutableMapOf<String,Any?>();var bits=0
 constructor(c:Context,k:Class<*>):this(){component=ComponentName(c,k)}
 fun setAction(a:String)=apply{action=a}
 fun putExtra(k:String,v:Any?)=apply{extras[k]=v}
 fun addFlags(flags:Int)=apply{bits=bits or flags}
 companion object {const val FLAG_ACTIVITY_CLEAR_TOP=1;const val FLAG_ACTIVITY_SINGLE_TOP=2;const val FLAG_ACTIVITY_NEW_TASK=4}
}
class ActivityNotFoundException:RuntimeException()
