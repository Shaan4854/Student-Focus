package android.widget
import android.app.PendingIntent
class RemoteViews(p:String,l:Int){
 fun setInt(id:Int,method:String,resource:Int){}
 fun setTextColor(id:Int,c:Int){}
 fun setImageViewResource(id:Int,r:Int){}
 fun setOnClickPendingIntent(id:Int,p:PendingIntent){}
}
