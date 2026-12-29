package android.database
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
class Cursor(private val rows:JSONArray):AutoCloseable {
    private var index=-1
    fun moveToFirst():Boolean {index=0;return rows.length()>0}
    fun moveToNext():Boolean {index++;return index<rows.length()}
    fun isNull(n:Int)=rows.getJSONArray(index).isNull(n)
    fun getString(n:Int)=rows.getJSONArray(index).getString(n)
    fun getLong(n:Int)=rows.getJSONArray(index).getLong(n)
    fun getInt(n:Int)=rows.getJSONArray(index).getInt(n)
    override fun close(){}
}
object DatabaseUtils {
    fun longForQuery(db:SQLiteDatabase,sql:String,args:Array<String>):Long =
        db.rawQuery(sql,args).use{check(it.moveToFirst());it.getLong(0)}
}
