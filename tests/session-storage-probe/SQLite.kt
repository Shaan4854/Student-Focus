package android.database.sqlite
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Test-only bridge through actual Python host SQLite, not Android SQLite implementation. */
class SQLiteDatabase(name:String):AutoCloseable {
    private val dir=File(checkNotNull(System.getenv("FOCUS_TEST_SQL_DIR")))
    private val file=File(dir,name)
    val newFile=!file.exists()
    private val process=ProcessBuilder("python3","-u",checkNotNull(System.getenv("FOCUS_TEST_SQL_BRIDGE")),file.absolutePath).start()
    private val to=process.outputStream.bufferedWriter()
    private val from=process.inputStream.bufferedReader()
    private var successful=false
    val isReadOnly=false
    @Synchronized private fun sql(sql:String,args:List<Any?> = emptyList()):JSONObject {
        to.write(JSONObject().put("sql",sql).put("args",JSONArray(args)).toString());to.newLine();to.flush()
        val result=JSONObject(from.readLine()?:error("SQLite fixture terminated"))
        check(!result.has("error")){result.optString("error")+" for "+sql}
        return result
    }
    fun execSQL(sql:String){sql(sql)}
    fun execSQL(sql:String,args:Array<out Any?>){sql(sql,args.toList())}
    fun rawQuery(sql:String,args:Array<String>?):Cursor=Cursor(sql(sql,args?.toList()?:emptyList()).getJSONArray("rows"))
    fun query(table:String,cols:Array<String>,selection:String?,selectionArgs:Array<String>?,groupBy:String?,having:String?,orderBy:String?):Cursor {
        return rawQuery("SELECT "+cols.joinToString(",")+" FROM "+table+
            (selection?.let{" WHERE "+it}?:"")+(groupBy?.let{" GROUP BY "+it}?:"")+
            (having?.let{" HAVING "+it}?:"")+(orderBy?.let{" ORDER BY "+it}?:""),selectionArgs)
    }
    fun insertOrThrow(table:String,nullColumnHack:String?,values:ContentValues):Long=insert(table,values,"")
    fun insertWithOnConflict(table:String,nullColumnHack:String?,values:ContentValues,conflict:Int):Long {
        check(conflict==CONFLICT_REPLACE);return insert(table,values," OR REPLACE")
    }
    private fun insert(table:String,values:ContentValues,conflict:String):Long=sql(
        "INSERT"+conflict+" INTO "+table+"("+values.values.keys.joinToString(",")+") VALUES("+values.values.keys.joinToString(","){"?"}+")",
        values.values.values.toList()).getLong("lastrowid")
    fun delete(table:String,where:String?,args:Array<String>?):Int=sql("DELETE FROM "+table+(where?.let{" WHERE "+it}?:""),args?.toList()?:emptyList()).getInt("count")
    fun update(table:String,values:ContentValues,where:String?,args:Array<String>?):Int=sql(
        "UPDATE "+table+" SET "+values.values.keys.joinToString(","){"$it=?"}+(where?.let{" WHERE "+it}?:""),
        values.values.values.toList()+(args?.toList()?:emptyList())).getInt("count")
    fun beginTransaction(){successful=false;sql("BEGIN IMMEDIATE")}
    fun setTransactionSuccessful(){successful=true}
    fun endTransaction(){sql(if(successful)"COMMIT" else "ROLLBACK");successful=false}
    override fun close(){to.close();from.close();process.waitFor()}
    companion object {const val CONFLICT_REPLACE=5}
}
abstract class SQLiteOpenHelper(c:Context,private val name:String,factory:Any?,private val version:Int) {
    private var connection:SQLiteDatabase?=null
    @Synchronized fun open():SQLiteDatabase {
        connection?.let{return it}
        val db=SQLiteDatabase(name)
        if(db.newFile){onCreate(db);db.execSQL("PRAGMA user_version=$version")}
        else {
            val previous=db.rawQuery("PRAGMA user_version",null).use{check(it.moveToFirst());it.getInt(0)}
            if(previous!=version){onUpgrade(db,previous,version);db.execSQL("PRAGMA user_version=$version")}
        }
        onOpen(db);connection=db;return db
    }
    val writableDatabase get()=open()
    val readableDatabase get()=open()
    abstract fun onCreate(db:SQLiteDatabase)
    abstract fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int)
    open fun onOpen(db:SQLiteDatabase){}
    @Synchronized fun close(){connection?.close();connection=null}
}
