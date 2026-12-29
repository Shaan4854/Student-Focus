package android.provider
import android.content.Resolver
object Settings {
 const val ACTION_AUTOMATIC_ZEN_RULE_SETTINGS="zen.rule"
 const val EXTRA_AUTOMATIC_ZEN_RULE_ID="rule"
 const val ACTION_SOUND_SETTINGS="sound"
 const val ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS="policy"
 object Global {const val BOOT_COUNT="boot";fun getInt(c:Resolver,k:String)=c.boot}
}
