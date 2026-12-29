package android.content.pm
class PackageManager {var feature=true;var fail=false
 fun hasSystemFeature(name:String):Boolean{if(fail)throw IllegalStateException("feature");return feature}
 companion object{const val FEATURE_DEVICE_ADMIN="android.software.device_admin"}
}
data class ServiceInfo(val packageName:String,val name:String)
data class ResolveInfo(val serviceInfo:ServiceInfo?)
