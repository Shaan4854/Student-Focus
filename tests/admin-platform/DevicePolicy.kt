package android.app.admin
import android.content.ComponentName
open class DeviceAdminReceiver
class DevicePolicyManager{
 companion object{const val ACTION_ADD_DEVICE_ADMIN="android.app.action.ADD_DEVICE_ADMIN";const val EXTRA_DEVICE_ADMIN="android.app.extra.DEVICE_ADMIN";const val EXTRA_ADD_EXPLANATION="reason"}
 val active=mutableSetOf<ComponentName>();val removeCalls=mutableListOf<ComponentName>()
 var readFails=false;var removeFails=false
 fun isAdminActive(c:ComponentName):Boolean{if(readFails)throw IllegalStateException("read");return c in active}
 fun removeActiveAdmin(c:ComponentName){if(removeFails)throw IllegalStateException("remove");removeCalls.add(c)} // OS may defer actual removal.
}
