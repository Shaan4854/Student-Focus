package android.provider
object Settings {
    object Global {
        const val BOOT_COUNT="boot_count"
        fun getInt(resolver:Any,name:String):Int {
            check(name==BOOT_COUNT)
            return com.shaanguard.studyfocus.FixtureClock.bootCount
        }
    }
}
