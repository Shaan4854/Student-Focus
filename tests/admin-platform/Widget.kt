package android.appwidget
import android.content.*
import android.widget.RemoteViews
class AppWidgetManager{
 companion object {fun getInstance(c:Context)=AppWidgetManager()}
 fun getAppWidgetIds(c:ComponentName)=intArrayOf()
 fun updateAppWidget(id:Int,v:RemoteViews){}
}
open class AppWidgetProvider{open fun onUpdate(context:Context,appWidgetManager:AppWidgetManager,appWidgetIds:IntArray){}}
