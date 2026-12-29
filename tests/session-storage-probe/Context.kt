package android.content
class Context {
    val applicationContext get()=this
    val packageName="com.example.synthetic.focus"
    val contentResolver=Any()
    val shared=SharedPreferences()
    fun getSharedPreferences(name:String,mode:Int):SharedPreferences {
        check(name=="focus_settings"&&mode==MODE_PRIVATE)
        return shared
    }
    companion object { const val MODE_PRIVATE=0 }
}
class SharedPreferences {
    private val values=HashMap<String,Any?>()
    var failCommits=false
    @Synchronized fun getString(key:String,def:String?):String?=(values[key] as? String)?:def
    @Synchronized fun getLong(key:String,def:Long):Long=(values[key] as? Long)?:def
    @Synchronized fun getInt(key:String,def:Int):Int=(values[key] as? Int)?:def
    @Synchronized fun getBoolean(key:String,def:Boolean):Boolean=(values[key] as? Boolean)?:def
    fun edit()=Editor()
    inner class Editor {
        private val changes=HashMap<String,Any?>()
        private var erase=false
        fun putString(key:String,value:String?)=apply{changes[key]=value}
        fun putLong(key:String,value:Long)=apply{changes[key]=value}
        fun putInt(key:String,value:Int)=apply{changes[key]=value}
        fun putBoolean(key:String,value:Boolean)=apply{changes[key]=value}
        fun clear()=apply{erase=true}
        fun apply(){synchronized(this@SharedPreferences){if(erase)values.clear();values.putAll(changes)}}
        fun commit():Boolean {apply();return !failCommits}
    }
}
class ContentValues(capacity:Int=0) {
    val values=LinkedHashMap<String,Any?>()
    fun put(k:String,v:String?){values[k]=v}
    fun put(k:String,v:Long){values[k]=v}
    fun put(k:String,v:Int){values[k]=v}
}
