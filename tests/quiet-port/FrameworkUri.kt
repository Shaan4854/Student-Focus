package android.net
data class Uri(val text:String){
 val lastPathSegment get()=text.substringAfterLast("/")
 class Builder {
  private var s="";private var a="";private val paths=mutableListOf<String>()
  fun scheme(v:String)=apply{s=v};fun authority(v:String)=apply{a=v}
  fun appendPath(v:String)=apply{paths.add(v)}
  fun build()=Uri("$s://$a/"+paths.joinToString("/"))
 }
}
