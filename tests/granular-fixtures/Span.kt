package android.text
/** JVM stub for Android's Spanned API; no bundled fake classes in the app. */
interface Spanned:CharSequence {
    fun <T> getSpans(start:Int,end:Int,type:Class<T>):Array<T>
    fun getSpanStart(tag:Any):Int
    fun getSpanEnd(tag:Any):Int
}
