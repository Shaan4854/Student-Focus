package android.service.quicksettings
import android.app.PendingIntent
import android.content.*
class Tile {
 var label="";var contentDescription="";var state=0
 fun updateTile(){}
 companion object {const val STATE_INACTIVE=0}
}
open class TileService:Context(){
 val qsTile:Tile?=Tile();val isLocked=false
 open fun onStartListening(){};open fun onClick(){}
 fun unlockAndRun(r:Runnable)=r.run()
 fun startActivityAndCollapse(i:Intent){}
 fun startActivityAndCollapse(p:PendingIntent){}
}
