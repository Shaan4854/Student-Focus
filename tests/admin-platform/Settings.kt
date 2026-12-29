package android.provider
import android.content.Resolver
object Settings{
 const val ACTION_ACCESSIBILITY_SETTINGS="android.settings.ACCESSIBILITY_SETTINGS"
 const val ACTION_USAGE_ACCESS_SETTINGS="android.settings.USAGE_ACCESS_SETTINGS"
 const val ACTION_SECURITY_SETTINGS="android.settings.SECURITY_SETTINGS"
 object Secure{
  const val ENABLED_ACCESSIBILITY_SERVICES="enabled_accessibility_services"
  fun getString(r:Resolver,k:String):String?{if(r.fail)throw IllegalStateException("setting");return r.selected}
 }
}
