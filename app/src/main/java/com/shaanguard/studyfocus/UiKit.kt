package com.shaanguard.studyfocus

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.*
import kotlin.math.*

private data class SkinPalette(val paper:String,val surface:String,val ink:String,val muted:String,val line:String,val accent:String,val soft:String,
    val action:String,val actionInk:String,val hero:String,val heroInk:String,val heroMuted:String,val heroAccent:String)
private data class SkinSpec(val name:String,val glyph:String,val darkInk:String,val bright:String,val peach:String,val pale:String,val round:Int,
    val day:SkinPalette,val night:SkinPalette)
private val skins=linkedMapOf(
    "orbit" to SkinSpec("Little Orbit","orbit","#232047","#C9F4C7","#FFD6A0","#DDD7FE",17,
        SkinPalette("#F6F4FC","#FFFFFF","#222044","#5C5874","#DDD9EA","#5444C8","#EBE7FF","#5444C8","#FFFFFF","#232047","#FFFFFF","#EEE9FF","#C9F4C7"),
        SkinPalette("#171627","#242239","#F6F3FF","#C4C0D9","#46425B","#C2B7FF","#373050","#C2B7FF","#232047","#232047","#FFFFFF","#EEE9FF","#C9F4C7")),
    "paper" to SkinSpec("Paper Skies","plane","#161C2D","#FFDA54","#FFD8C8","#E3ECFC",22,
        SkinPalette("#FAF7ED","#FFFEF9","#161C2D","#616776","#DEDED6","#194EB7","#E3ECFC","#FFDA54","#161C2D","#D6EDFF","#161C2D","#3A536B","#194EB7"),
        SkinPalette("#131B31","#1D2944","#FDF7E9","#B0BDD5","#36425D","#B7D2FF","#293F65","#FFDA54","#161C2D","#15234B","#FDF7E9","#C3D4F6","#FFDA54")),
    "koi" to SkinSpec("Koi","fish","#153B38","#CFEDDD","#FFD6B8","#E3ECE2",22,
        SkinPalette("#F7F6EC","#FFFEF8","#153B38","#556863","#CDD7C9","#A5351E","#E3ECE2","#134842","#FFFAF0","#E3ECE2","#153B38","#395953","#A5351E"),
        SkinPalette("#0C2729","#173638","#F3F4DA","#B8CEC0","#355454","#FFA888","#204747","#FFC4A4","#292419","#204747","#F3F4DA","#CDDFD5","#FFC4A4")),
    "signal" to SkinSpec("Signal","wave","#151911","#C0FF32","#DFE6CF","#DCE8CE",10,
        SkinPalette("#F0F3EC","#FFFFFF","#151911","#566054","#C5CFC3","#395C0A","#E4F0D9","#C0FF32","#11150C","#EEF3E9","#151911","#566054","#395C0A"),
        SkinPalette("#101210","#191C19","#F2F5EC","#ACB2A9","#343834","#C0FF32","#252F1E","#C0FF32","#11150C","#191C19","#F2F5EC","#ACB2A9","#B3FF35")),
    "after" to SkinSpec("After School","pixelcat","#332755","#E9D8FA","#FFD19D","#F5DCC5",7,
        SkinPalette("#FFF0DA","#FFF9ED","#332755","#715674","#967994","#533A93","#E9D8FA","#5742A1","#FFF6EA","#FFF9ED","#332755","#715674","#533A93"),
        SkinPalette("#211D3D","#2F2850","#FFF2E1","#D3C1DC","#635782","#FFD19D","#443366","#FFBA8E","#261D42","#2F2850","#FFF2E1","#D3C1DC","#FFD19D")),
    "pop" to SkinSpec("Pop Press","popstar","#241134","#FFDE39","#FF9AC6","#EADFFD",16,
        SkinPalette("#FFF9E7","#FFFEF4","#241134","#604C62","#2D173B","#4630BD","#EADFFD","#4532DD","#FFFFFF","#FF9AC6","#241134","#503058","#241134"),
        SkinPalette("#1E1132","#30204A","#FFFBE7","#DDCBE9","#766096","#FFABD0","#46345B","#FFE23A","#241134","#AB8AFA","#241134","#34244C","#241134"))
)

/** The six art directions share native controls and real state, not HTML or demo data. */
class UiKit(val ctx: Context,val dark:Boolean,styleId:String?=null) {
    companion object {
        val STYLES=listOf("orbit","paper","koi","signal","after","pop")
        const val THEME_KEY="theme_style"
        fun validateStyle(id:String?):String=if(id in STYLES)id!! else "orbit"
    }
    val style=validateStyle(styleId?:FocusStore.get(ctx).prefs.getString(THEME_KEY,null))
    // Policy is evaluated per interaction, not captured once at construction.
    val economy get()=motion.profile().lightRendering
    val reducedMotion get()=motion.profile().reduced
    private val spec=skins.getValue(style)
    private val p=if(dark)spec.night else spec.day
    fun c(value:String)=Color.parseColor(value)
    val skinName=spec.name; val skinGlyph=spec.glyph;val skinRound=spec.round
    val paper=c(p.paper);val surface=c(p.surface);val ink=c(p.ink);val muted=c(p.muted);val line=c(p.line)
    val accent=c(p.accent);val soft=c(p.soft);val deep=c(spec.darkInk);val lime=c(spec.bright);val peach=c(spec.peach);val lavender=c(spec.pale)
    val forest=c(spec.day.action);val warm=c(if(dark)"#FFD49B" else "#784315")
    val skinAction=c(p.action);val skinActionInk=c(p.actionInk);val skinHero=c(p.hero);val skinHeroInk=c(p.heroInk);val skinHeroMuted=c(p.heroMuted);val skinHeroAccent=c(p.heroAccent)
    val isGraphic=style=="signal"||style=="after"||style=="pop"
    val motion=NativeMotion(ctx,style,accent)
    private fun rounded(r:Int)=if(r>0 && (style=="signal"||style=="after"))minOf(r,skinRound) else r
    private fun actionRound()=when(style){"paper","koi","pop"->32;else->skinRound}
    fun displayFace(weight:Int=700)=when(style){
        "koi"->Typeface.create("serif",if(weight>=700)Typeface.BOLD else Typeface.NORMAL)
        "after","signal"->Typeface.create("monospace",if(weight>=700)Typeface.BOLD else Typeface.NORMAL)
        "pop"->Typeface.create("sans-serif-condensed",Typeface.BOLD)
        else->Typeface.create("sans-serif",if(weight>=700)Typeface.BOLD else Typeface.NORMAL)
    }
    fun art(height:Int=176,animateEntrance:Boolean=false):View=(if(style=="orbit") OrbitalSky(ctx,dark) else SkinScene(ctx,this,height,animateEntrance)).apply{
        layoutParams=LinearLayout.LayoutParams(-1,dp(height));importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    fun dp(n:Int):Int=(n*ctx.resources.displayMetrics.density+.5f).toInt()
    fun pad(v:View,l:Int,t:Int=l,r:Int=l,b:Int=t){v.setPadding(dp(l),dp(t),dp(r),dp(b))}
    fun box(fill:Int,radius:Int=0,stroke:Int?=null):GradientDrawable=GradientDrawable().apply{
        setColor(fill);cornerRadius=dp(rounded(radius)).toFloat();if(stroke!=null)setStroke(dp(1),stroke)
    }
    fun material(v:View,fill:Int,radius:Int=16,stroke:Int?=null,specular:Float=.65f,grain:Float=.45f){
        v.background=if(style=="orbit"&&!economy) MaterialSurface(fill,dp(rounded(radius)).toFloat(),stroke,ctx.resources.displayMetrics.density,specular,grain) else box(fill,rounded(radius),stroke?:(if(style=="pop"||style=="after")line else null))
    }
    fun backdrop(v:View) {
        // A continuous almost-matte canvas: coherent with the selected palette.
        v.background=if(style=="orbit"&&!economy)MaterialSurface(paper,0f,null,ctx.resources.displayMetrics.density,.28f,.30f,if(dark)0x12A19AC8 else 0x1A8DC9B7) else box(paper)
    }
    fun ripple(v:View,fill:Int=Color.TRANSPARENT,radius:Int=0,stroke:Int?=null){
        val base=if(economy||Color.alpha(fill)==0||style!="orbit")box(fill,rounded(radius),stroke?:(if((style=="pop"||style=="after")&&Color.alpha(fill)>0)line else null)) else MaterialSurface(fill,dp(radius).toFloat(),stroke,ctx.resources.displayMetrics.density,.63f,.45f)
        v.background=RippleDrawable(ColorStateList.valueOf(if(dark)0x398F7FAC else 0x27604FB1),base,box(Color.WHITE,radius))
    }
    /** No state-change animation at attach. Motion observes actual user touch only. */
    fun tactile(v:View){motion.tactile(v)}
    fun haptic(v:View,kind:Int){
        if(FocusStore.get(ctx).prefs.getBoolean(MotionPolicy.PREF_HAPTICS,true))
            v.performHapticFeedback(kind)
    }
    fun column()=LinearLayout(ctx).apply{orientation=LinearLayout.VERTICAL}
    fun horizontal()=LinearLayout(ctx).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
    fun text(s:CharSequence,sp:Int=16,color:Int=ink,weight:Int=400,mono:Boolean=false)=TextView(ctx).apply{
        text=s;setTextColor(color);setTextSize(TypedValue.COMPLEX_UNIT_SP,sp.toFloat());val family=if(mono)Typeface.MONOSPACE else Typeface.create("sans-serif",0)
        typeface=if(Build.VERSION.SDK_INT>=28)Typeface.create(family,weight,false) else Typeface.create(if(!mono&&weight>=500)"sans-serif-medium" else if(mono)"monospace" else "sans-serif",if(weight>=700)Typeface.BOLD else Typeface.NORMAL)
        includeFontPadding=false;setLineSpacing(dp(1).toFloat(),1f);textAlignment=View.TEXT_ALIGNMENT_VIEW_START
    }
    fun tag(s:String,color:Int=muted)=text(s,12,color,720,mono=style!="orbit" && style!="koi" && style!="pop").apply{letterSpacing=.05f}
    fun heading(s:String)=text(s,if(style=="pop")36 else 34,ink,780).apply{if(style!="orbit"&&style!="paper")typeface=displayFace(if(style=="koi")400 else 780);letterSpacing=if(style=="after")-.06f else -.045f;if(Build.VERSION.SDK_INT>=28)isAccessibilityHeading=true}
    fun section(col:LinearLayout,s:String){gap(col,15);col.addView(text(if(style=="pop")s.uppercase() else s.lowercase().replaceFirstChar{it.titlecase()},16,ink,720).apply{if(style!="orbit"&&style!="paper")typeface=displayFace();letterSpacing=-.015f;if(Build.VERSION.SDK_INT>=28)isAccessibilityHeading=true});gap(col,6)}
    fun gap(col:LinearLayout,dp:Int){col.addView(Space(ctx),LinearLayout.LayoutParams(1,this.dp(dp)))}
    fun divider(col:LinearLayout){col.addView(View(ctx).apply{setBackgroundColor(line);importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO},LinearLayout.LayoutParams(-1,dp(1)))}
    fun action(s:String,primary:Boolean=true,onClick:()->Unit):Button=Button(ctx).apply{
        isAllCaps=false;text=s;setTextSize(TypedValue.COMPLEX_UNIT_SP,16f);typeface=Typeface.create("sans-serif-medium",0);minWidth=0;minimumWidth=0
        minHeight=dp(49);minimumHeight=dp(49);stateListAnimator=null;setTextColor(if(primary)skinActionInk else accent);pad(this,13,10)
        ripple(this,if(primary)skinAction else surface,if(primary)actionRound() else skinRound,if(primary&&style=="paper")deep else if(primary)null else line);tactile(this);setOnClickListener{onClick()}
    }
    fun symbol(name:String,fg:Int,bg:Int,size:Int=38)=FrameLayout(ctx).apply{
        material(this,bg,size/3,specular=.85f,grain=.38f);importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        addView(FieldIcon(context,name,fg),FrameLayout.LayoutParams(dp((size*.56).toInt()),dp((size*.56).toInt()),Gravity.CENTER))
    }
    fun lineItem(col:LinearLayout,title:String,sub:String,action:(()->Unit)?=null,trailing:String="›"){
        val glyph=when {title.contains("Theme",true)->"moon";title.contains("data",true)||title.contains("Privacy",true)->"leaf";title.contains("Admin",true)||title.contains("protection",true)||title.contains("access",true)->"shield";title.contains("Export",true)||title.contains("shortcuts",true)->"out";title.contains("timer",true)||title.contains("Pause",true)->"focus";title.contains("plan",true)||title.contains("Schedule",true)->"calendar";else->"rules"}
        val outer=horizontal();pad(outer,11,10);outer.minimumHeight=dp(58)
        val emblem=symbol(glyph,deep,if(glyph=="shield")lime else if(glyph=="moon")peach else lavender,34)
        outer.addView(emblem,LinearLayout.LayoutParams(dp(34),dp(34)))
        val labels=column();pad(labels,10,0,1,0);labels.addView(text(title,16,ink,650));if(sub.isNotBlank()){gap(labels,3);labels.addView(text(sub,13,muted))}
        outer.addView(labels,LinearLayout.LayoutParams(0,-2,1f));ripple(outer,surface,skinRound,if(dark||style!="orbit")line else null)
        if(action!=null){val arrow=text(trailing,22,accent,600);pad(arrow,5,0,1,0);arrow.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;outer.addView(arrow);tactile(outer);outer.isFocusable=true;outer.setOnClickListener{action()}}
        col.addView(outer);gap(col,5)
    }
    fun scroll(body:LinearLayout)=ScrollView(ctx).apply{isFillViewport=false;clipToPadding=false;isVerticalScrollBarEnabled=false;backdrop(this);addView(body)}
    fun body()=column().apply{pad(this,18,4,18,20)}
}

/** A reusable static, pre-baked 128px micrograin. Only shader matrices and bounds vary. */
internal object FineGrain {
    val bitmap:Bitmap by lazy {
        val size=128;val pixels=IntArray(size*size);val random=java.util.Random(0x446C0FL)
        for(i in pixels.indices){
            val value=random.nextInt(31)-15
            pixels[i]=(abs(value) shl 24) or (if(value>=0)0xFFFFFF else 0)
        }
        Bitmap.createBitmap(pixels,size,size,Bitmap.Config.ARGB_8888).apply{setHasAlpha(true)}
    }
    fun shader(scale:Float):BitmapShader=BitmapShader(bitmap,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT).apply{
        val matrix=Matrix();matrix.setScale(scale,scale);setLocalMatrix(matrix)
    }
}
/** Material model: top-left diffuse light, faint grazing sheen, matte micrograin and a soft
 * inset bevel. No RenderScript, dynamic bitmap, animation or per-frame allocation. */
internal class MaterialSurface(private val base:Int,private val radius:Float,private val edge:Int?,
                               private val density:Float,private val specular:Float,private val grain:Float,private val ambientTint:Int?=null):Drawable(){
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val area=RectF();private val inset=RectF()
    private var light:LinearGradient?=null;private var reflection:RadialGradient?=null;private var bevel:LinearGradient?=null;private var ambient:RadialGradient?=null
    private val grit=FineGrain.shader((density/1.5f).coerceAtLeast(.6f))
    private var opacity=255
    private fun tint(to:Int,amount:Float):Int {
        fun channel(a:Int,b:Int)=(a+(b-a)*amount).roundToInt().coerceIn(0,255)
        return Color.rgb(channel(Color.red(base),Color.red(to)),channel(Color.green(base),Color.green(to)),channel(Color.blue(base),Color.blue(to)))
    }
    override fun onBoundsChange(bounds:Rect){
        area.set(bounds);val w=area.width();val h=area.height();if(w<1f||h<1f)return
        inset.set(area);inset.inset(density*.52f,density*.52f)
        val luminous=Color.red(base)*.2126f+Color.green(base)*.7152f+Color.blue(base)*.0722f
        val shadow=if(luminous>180) .046f else .105f
        light=LinearGradient(area.left,area.top,area.right,area.bottom,
            intArrayOf(tint(Color.WHITE,.095f*specular),base,tint(0xff19142e.toInt(),shadow*specular)),floatArrayOf(0f,.48f,1f),Shader.TileMode.CLAMP)
        reflection=RadialGradient(area.left+w*.18f,area.top-h*.02f,max(w,h)*.76f,
            intArrayOf((specular*25f).toInt().coerceIn(0,255) shl 24 or 0xFFFFFF,0x00FFFFFF),null,Shader.TileMode.CLAMP)
        ambient=ambientTint?.let{RadialGradient(area.right,area.bottom,max(w,h)*.76f,intArrayOf(it,it and 0x00FFFFFF),null,Shader.TileMode.CLAMP)}
        bevel=LinearGradient(area.left,area.top,area.right,area.bottom,
            intArrayOf(0x73FFFFFF,0x13FFFFFF,0x300F102E),floatArrayOf(0f,.28f,1f),Shader.TileMode.CLAMP)
    }
    override fun draw(canvas:Canvas){
        if(area.isEmpty)return
        paint.style=Paint.Style.FILL;paint.color=base;paint.alpha=opacity;paint.shader=light;canvas.drawRoundRect(area,radius,radius,paint)
        paint.shader=reflection;canvas.drawRoundRect(area,radius,radius,paint)
        if(ambient!=null){paint.shader=ambient;canvas.drawRoundRect(area,radius,radius,paint)}
        paint.shader=grit;paint.alpha=(opacity*grain).toInt().coerceIn(0,255);canvas.drawRoundRect(area,radius,radius,paint)
        paint.shader=null;paint.alpha=opacity
        if(radius>0f&&!inset.isEmpty){
            paint.style=Paint.Style.STROKE;paint.strokeWidth=density*.75f;paint.shader=bevel;paint.alpha=(opacity*specular).toInt().coerceIn(0,255)
            canvas.drawRoundRect(inset,(radius-density*.52f).coerceAtLeast(0f),(radius-density*.52f).coerceAtLeast(0f),paint)
            paint.shader=null
            if(edge!=null){paint.color=edge;paint.alpha=opacity;paint.strokeWidth=density;canvas.drawRoundRect(inset,radius,radius,paint)}
        }
        paint.style=Paint.Style.FILL;paint.shader=null;paint.alpha=opacity
    }
    override fun setAlpha(alpha:Int){opacity=alpha;invalidateSelf()}
    override fun setColorFilter(filter:ColorFilter?){paint.colorFilter=filter;invalidateSelf()}
    @Deprecated("Legacy Drawable opacity")override fun getOpacity()=PixelFormat.TRANSLUCENT
    override fun getOutline(outline:Outline){outline.setRoundRect(bounds,radius);outline.alpha=opacity/255f}
}
/** Original planet nursery. The limelight and seeds are drawn from geometry, never downloaded. */
internal class OrbitSeed(context:Context,private val ownerMotion:NativeMotion?=null):View(context){
    private var fallbackMotion:NativeMotion?=null
    private fun activeMotion()=ownerMotion?:fallbackMotion
    var progress:Float=0f
        set(v){val next=v.coerceIn(0f,1f);if(field!=next){field=next;invalidate()}}
    var pose:Int=1
        set(i){if(field!=i){field=i;invalidate()}}
    private val p=Paint(Paint.ANTI_ALIAS_FLAG);private val path=Path();private val rect=RectF()
    private val mint=Color.rgb(200,242,187);private val leaf=Color.rgb(119,193,153);private val blue=Color.rgb(65,51,128);private val dark=Color.rgb(43,39,74)
    // Cached analytic ceramic and optic material gradients, anchored to the original seed.
    private val bodyLight=RadialGradient(49f,43f,87f,intArrayOf(0xfff4ffda.toInt(),0xffd7f3bf.toInt(),mint,0xff86c7a7.toInt(),0xff639c91.toInt()),floatArrayOf(0f,.28f,.56f,.85f,1f),Shader.TileMode.CLAMP)
    private val leafBack=LinearGradient(42f,18f,66f,40f,0xffa5ebb4.toInt(),0xff4d967a.toInt(),Shader.TileMode.CLAMP)
    private val leafFront=LinearGradient(78f,12f,64f,42f,intArrayOf(0xffedffb3.toInt(),0xffc8f297.toInt(),0xff78b67f.toInt()),floatArrayOf(0f,.48f,1f),Shader.TileMode.CLAMP)
    private val visorGlass=LinearGradient(47f,57f,77f,81f,intArrayOf(0xff605879.toInt(),0xff23213f.toInt(),0xff171b38.toInt(),0xff413757.toInt()),floatArrayOf(0f,.36f,.75f,1f),Shader.TileMode.CLAMP)
    private val shadow=RadialGradient(72.5f,105.5f,8f,intArrayOf(0x70312B60,0x00312B60),null,Shader.TileMode.CLAMP).apply{
        val matrix=Matrix();matrix.setScale(5.4f,1f,72.5f,105.5f);setLocalMatrix(matrix)
    }
    private val bodyGrain=FineGrain.shader(.8f)
    private val orbitMetal=LinearGradient(5f,54f,140f,92f,intArrayOf(0xff6e64a8.toInt(),0xffe2d4ff.toInt(),0xff9284d9.toInt(),0xffb8a8ff.toInt()),floatArrayOf(0f,.35f,.64f,1f),Shader.TileMode.CLAMP)
    private val moonLight=RadialGradient(-1.7f,-2f,7.2f,intArrayOf(0xfffff4d9.toInt(),0xffffc88b.toInt(),0xffca8562.toInt()),floatArrayOf(0f,.42f,1f),Shader.TileMode.CLAMP)
    private fun fill(color:Int){p.style=Paint.Style.FILL;p.color=color}
    private fun stroke(color:Int,w:Float){p.style=Paint.Style.STROKE;p.strokeWidth=w;p.strokeCap=Paint.Cap.ROUND;p.strokeJoin=Paint.Join.ROUND;p.color=color}
    private fun star(c:Canvas,x:Float,y:Float,k:Float,color:Int){fill(color);path.reset();path.moveTo(x,y-k);path.quadTo(x+.4f,y-.4f,x+k,y);path.quadTo(x+.4f,y+.4f,x,y+k);path.quadTo(x-.4f,y+.4f,x-k,y);path.quadTo(x-.4f,y-.4f,x,y-k);c.drawPath(path,p)}
    override fun onDraw(c:Canvas){
        val scale=min(width/144f,height/126f);if(scale<=0f)return
        c.save();c.translate((width-scale*144)/2,(height-scale*126)/2);c.scale(scale,scale)
        star(c,14f,47f,4f,Color.rgb(239,207,155));star(c,122f,28f,5.2f,mint);star(c,99f,111f,3.4f,Color.WHITE)
        fill(Color.WHITE);p.shader=shadow;c.drawOval(29f,98f,116f,113f,p);p.shader=null
        c.save();c.rotate(-16f,74f,73f);stroke(0x888B83D1.toInt(),1.3f);c.drawOval(5f,54f,140f,92f,p);c.restore()
        c.save();c.rotate(if(pose==0)-12f else if(pose==2)8f else -5f,72f,70f)
        // Plump seed silhouette, slightly uneven like a ceramic figurine.
        path.reset();path.moveTo(40f,47f);path.cubicTo(57f,32f,85f,34f,100f,45f);path.cubicTo(118f,57f,117f,83f,104f,94f);path.cubicTo(87f,109f,58f,106f,43f,95f);path.cubicTo(26f,85f,24f,62f,40f,47f);path.close()
        fill(Color.WHITE);p.shader=bodyLight;c.drawPath(path,p);p.shader=bodyGrain;p.alpha=75;c.drawPath(path,p);p.shader=null;p.alpha=255
        stroke(0x60FFFFE0,.95f);c.drawPath(path,p)
        stroke(0x44FFFFEC,2.7f);c.drawArc(35f,41f,99f,102f,211f,66f,false,p)
        // Soft edge bounce from the lavender orbital track.
        stroke(0x4BC0B4EC,1.8f);c.drawArc(35f,40f,111f,103f,20f,76f,false,p)
        // Antenna leaves grow out of one notch; back leaf and raised front leaf shade differently.
        path.reset();path.moveTo(64f,40f);path.cubicTo(49f,39f,42f,25f,42f,18f);path.cubicTo(57f,17f,67f,24f,66f,40f);path.close();fill(Color.WHITE);p.shader=leafBack;c.drawPath(path,p);p.shader=null
        path.reset();path.moveTo(65f,40f);path.cubicTo(65f,21f,78f,12f,91f,12f);path.cubicTo(88f,29f,79f,39f,65f,40f);path.close();fill(Color.WHITE);p.shader=leafFront;c.drawPath(path,p);p.shader=null
        stroke(0x96719269.toInt(),.9f);c.drawLine(67f,36f,82f,20f,p)
        // The visor and its reflections stay stable as the seed changes its pose.
        fill(0x50407264);c.drawRoundRect(46f,58.9f,98f,80f,11f,11f,p)
        fill(Color.WHITE);p.shader=visorGlass;c.drawRoundRect(47f,58f,97f,78f,10f,10f,p);p.shader=null
        stroke(0x77D8DFC9,1.1f);c.drawArc(48f,59f,96f,77f,191f,103f,false,p)
        fill(Color.rgb(225,255,215));if(pose==2){stroke(Color.rgb(225,255,215),2.5f);c.drawArc(56f,64f,64f,73f,190f,160f,false,p);c.drawArc(80f,64f,88f,73f,190f,160f,false,p)}else{c.drawRoundRect(58f,62f,62f,72f,2f,2f,p);c.drawRoundRect(81f,62f,85f,72f,2f,2f,p)}
        fill(Color.rgb(249,180,159));c.drawOval(40f,75f,49f,79f,p);c.drawOval(96f,74f,104f,78f,p)
        stroke(0x94647857.toInt(),1.5f);c.drawArc(65f,77f,77f,86f,30f,110f,false,p)
        fill(Color.WHITE);p.alpha=160;c.drawOval(40f,50f,50f,54f,p);p.alpha=255
        c.restore()
        // Foreground pass across the same ellipse gives genuine occlusion.
        c.save();c.rotate(-16f,74f,73f);rect.set(5f,54f,140f,92f);stroke(0x853B4038.toInt(),2.8f);c.drawArc(rect,15f,140f,false,p)
        stroke(Color.WHITE,2.3f);p.shader=orbitMetal;c.drawArc(rect,15f,140f,false,p);p.shader=null
        stroke(0xCDE7DEFF.toInt(),.62f);c.drawArc(rect,25f,56f,false,p)
        val a=(32.0+pose*22.0+progress*195.0)*Math.PI/180.0
        val sx=(72.5+67.5*cos(a)).toFloat();val sy=(73+19*sin(a)).toFloat()
        c.save();c.translate(sx,sy);fill(0x50433557);c.drawCircle(.6f,.9f,5.5f,p);fill(Color.WHITE);p.shader=moonLight;c.drawCircle(0f,0f,5f,p);p.shader=null;c.restore();c.restore();c.restore()
    }
    fun greet(){
        val motion=activeMotion()?:NativeMotion(context,"orbit",0xFFC9F4C7.toInt()).also{fallbackMotion=it}
        motion.accent(this,MotionReason.PRESET)
    }
    override fun onWindowFocusChanged(hasFocus:Boolean){
        super.onWindowFocusChanged(hasFocus)
        if(!hasFocus)activeMotion()?.cancel(this)
    }
    override fun onDetachedFromWindow(){activeMotion()?.cancel(this);super.onDetachedFromWindow()}
}
/** Purpose-built one-shot landing pad graphic, without animators or frame callbacks. */
internal class OrbitalSky(c:Context,private val midnight:Boolean=false):View(c){
    private val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var shader:Shader?=null;private var lighting:Shader?=null;private var lowLight:Shader?=null
    private val grit=FineGrain.shader((resources.displayMetrics.density/1.5f).coerceAtLeast(.6f))
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
        if(w<=0||h<=0)return
        shader=LinearGradient(0f,0f,w.toFloat(),h*.90f,(if(midnight)intArrayOf(0xFF221E3C.toInt(),0xFF302954.toInt(),0xFF474073.toInt())else intArrayOf(0xFF282344.toInt(),0xFF393065.toInt(),0xFF574B91.toInt())),floatArrayOf(0f,.52f,1f),Shader.TileMode.CLAMP)
        lighting=RadialGradient(w*.79f,h*.13f,maxOf(w,h)*.66f,intArrayOf(0x329C9BDE,0x189A9BCD,0x009E9BD9),floatArrayOf(0f,.37f,1f),Shader.TileMode.CLAMP)
        lowLight=RadialGradient(w*.16f,h*1.20f,maxOf(w,h)*.78f,intArrayOf(0x48130F33,0x00130F33),null,Shader.TileMode.CLAMP)
    }
    override fun onDraw(c:Canvas){
        val w=width.toFloat();val h=height.toFloat();if(w<=0f||h<=0f)return
        p.style=Paint.Style.FILL;p.color=Color.WHITE;p.shader=shader;c.drawRect(0f,0f,w,h,p)
        p.shader=lighting;c.drawRect(0f,0f,w,h,p);p.shader=lowLight;c.drawRect(0f,0f,w,h,p)
        p.shader=grit;p.alpha=144;c.drawRect(0f,0f,w,h,p);p.shader=null;p.alpha=255
        p.style=Paint.Style.STROKE;p.strokeWidth=resources.displayMetrics.density*.85f;p.color=0x426D64A5
        for(i in 0..2)c.drawOval(w*.44f-i*w*.17f,-h*.56f-i*h*.08f,w*1.38f+i*w*.03f,h*.87f+i*h*.16f,p)
        p.strokeWidth=resources.displayMetrics.density*.48f;p.color=0x15E8DBFC
        for(i in 0..2)c.drawOval(w*.44f-i*w*.17f-2f,-h*.56f-i*h*.08f,w*1.38f+i*w*.03f-2f,h*.87f+i*h*.16f,p)
    }
}
internal class FieldIcon(context:Context,val name:String,tint:Int):View(context){
    var tint:Int=tint
        set(value){if(field!=value){field=value;invalidate()}}
    private val p=Paint(Paint.ANTI_ALIAS_FLAG);private val path=Path()
    override fun onDraw(c:Canvas){
        val s=min(width,height)/24f;c.save();c.translate((width-s*24)/2,(height-s*24)/2);c.scale(s,s)
        p.style=Paint.Style.STROKE;p.color=tint;p.strokeWidth=1.8f;p.strokeCap=Paint.Cap.ROUND;p.strokeJoin=Paint.Join.ROUND
        fun ln(a:Int,b:Int,x:Int,y:Int)=c.drawLine(a.toFloat(),b.toFloat(),x.toFloat(),y.toFloat(),p)
        when(name){
            "plane"->{path.reset();path.moveTo(2f,6f);path.lineTo(22f,3f);path.lineTo(16f,22f);path.lineTo(10f,13f);path.close();c.drawPath(path,p);ln(10,13,22,3)}
            "fish"->{c.save();c.rotate(-25f,12f,12f);c.drawOval(5f,3f,18f,16f,p);path.reset();path.moveTo(9f,15f);path.lineTo(4f,21f);path.lineTo(16f,21f);path.lineTo(14f,15f);c.drawPath(path,p);p.style=Paint.Style.FILL;c.drawCircle(10f,7f,1.5f,p);c.restore()}
            "wave"->{for(k in 0..3){ln(1+k*5,19,8+k*5,5)}}
            "pixelcat"->{path.reset();path.moveTo(4f,8f);path.lineTo(4f,3f);path.lineTo(9f,7f);path.lineTo(15f,7f);path.lineTo(20f,3f);path.lineTo(20f,20f);path.lineTo(4f,20f);path.close();c.drawPath(path,p);ln(8,12,8,15);ln(16,12,16,15);ln(11,17,13,17)}
            "popstar"->{path.reset();for(i in 0..9){val a=(i*36-90)*PI/180;val r=if(i%2==0)10.5 else 4.8;val x=12+(cos(a)*r).toFloat();val y=12+(sin(a)*r).toFloat();if(i==0)path.moveTo(x,y)else path.lineTo(x,y)};path.close();c.drawPath(path,p)}
            "orbit","today"->{c.save();c.rotate(-28f,12f,12f);c.drawOval(1.4f,7f,22.6f,17f,p);c.restore();p.style=Paint.Style.FILL;c.drawCircle(12f,12f,5.3f,p);c.drawCircle(20f,5f,1.6f,p)}
            "shield","rules"->{path.reset();path.moveTo(12f,2.5f);path.lineTo(20.8f,6f);path.lineTo(19.7f,13.8f);path.quadTo(18.6f,18.7f,12f,21.4f);path.quadTo(5.3f,18.7f,4.2f,13.8f);path.lineTo(3.2f,6f);path.close();c.drawPath(path,p);ln(8,12,11,15);ln(11,15,16,9)}
            "focus"->{c.drawCircle(12f,13.4f,8f,p);ln(9,2,15,2);ln(12,3,12,5);ln(12,13,15,9)}
            "insights"->{c.drawLine(3f,20f,21f,20f,p);c.drawRoundRect(4f,11f,7f,17f,1.3f,1.3f,p);c.drawRoundRect(10f,5f,13f,17f,1.3f,1.3f,p);c.drawRoundRect(16f,8f,19f,17f,1.3f,1.3f,p)}
            "settings"->{c.drawCircle(12f,12f,7f,p);c.drawCircle(12f,12f,2.3f,p);for(i in 0..7){c.save();c.rotate(i*45f,12f,12f);ln(12,3,12,5);c.restore()}}
            "moon"->{c.drawArc(4f,3f,21f,21f,12f,258f,false,p);c.drawArc(10f,0f,26f,17f,55f,142f,false,p)}
            "leaf"->{path.reset();path.moveTo(5f,19f);path.quadTo(1f,5f,20f,3f);path.quadTo(22f,19f,5f,19f);path.close();c.drawPath(path,p);ln(6,18,15,9)}
            "calendar"->{c.drawRoundRect(3f,5f,21f,21f,3f,3f,p);ln(7,3,7,7);ln(17,3,17,7);ln(3,10,21,10);ln(7,14,11,14)}
            "spark"->{path.reset();path.moveTo(12f,1.8f);path.quadTo(13.4f,10.3f,22f,12f);path.quadTo(13.4f,13.4f,12f,22.2f);path.quadTo(10.2f,13.4f,2f,12f);path.quadTo(10.2f,10.3f,12f,1.8f);path.close();c.drawPath(path,p)}
            "out"->{ln(5,18,18,5);ln(8,5,18,5);ln(18,5,18,15)}
            else->{ln(4,12,20,12);ln(12,4,12,20)}
        }
        c.restore()
    }
}
internal class WeekSparks(context:Context,private val values:List<Long>,private val foreground:Int,private val track:Int):View(context){
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c:Canvas){val n=values.size;if(n==0)return;val spacing=resources.displayMetrics.density*3f;val bw=(width-(n-1)*spacing)/n
        val peak=(values.maxOrNull()?:0L).coerceAtLeast(1L);for(i in 0 until n){val x=i*(bw+spacing);p.color=track;c.drawRoundRect(x,height*.89f,x+bw,height.toFloat(),2f,2f,p);if(values[i]>0){val y=height*(1-values[i]/peak.toFloat());p.color=foreground;c.drawRoundRect(x,y,x+bw,height.toFloat(),3f,3f,p)}}
    }
}

/** Original scenes exported from the five Student Focus concepts. Cache holds no Views. */
internal object SceneCache {
    // Ten packaged scene names × three subsampling levels. Keep the proven texture
    // cache bound; deduplicate misses and run one drain job, never one task per view.
    private val cache=object:android.util.LruCache<String,Bitmap>(2304*1024){
        override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount
    }
    private data class Target(val view:java.lang.ref.WeakReference<SkinScene>,val generation:Long)
    private val queue=SceneDecodeQueue<Target>(30,32)
    private val lock=Any()
    private val loader=java.util.concurrent.ThreadPoolExecutor(
        0,1,5L,java.util.concurrent.TimeUnit.SECONDS,java.util.concurrent.ArrayBlockingQueue<Runnable>(1))
    private var draining=false
    private var trimGeneration=0L
    // A completed decode still occupies its existing running key until main-thread
    // delivery. There is one coalesced callback, not one retained Bitmap per job
    // that has already escaped the bounded request book.
    private val ready=linkedMapOf<String,Bitmap?>()
    private val main=android.os.Handler(android.os.Looper.getMainLooper())
    private var delivery:Runnable?=null
    // Called only under lock. A canceled last target must release its pending
    // completion rather than waiting for a possibly delayed UI callback.
    private fun discardEmptyReady(){
        val it=ready.entries.iterator()
        while(it.hasNext()){
            val key=it.next().key
            if(!queue.hasTargets(key)){queue.finish(key);it.remove()}
        }
        if(ready.isEmpty()){delivery?.let{main.removeCallbacks(it)};delivery=null}
    }
    fun trim(){synchronized(lock){
        trimGeneration++;cache.evictAll()
        queue.remove{it.view.get()==null};discardEmptyReady()
    }}
    fun cancel(view:SkinScene){synchronized(lock){
        queue.remove{it.view.get()==null||it.view.get()===view};discardEmptyReady()
    }}
    private fun scheduleDelivery(){
        if(delivery!=null||ready.isEmpty())return
        lateinit var task:Runnable
        task=Runnable{
            val batch=synchronized(lock){
                if(delivery!==task)return@Runnable
                delivery=null
                val completed=ready.map{(key,bitmap)->bitmap to queue.finish(key)}
                ready.clear()
                completed
            }
            for((result,targets) in batch){
                targets.forEach{target->target.view.get()?.let{view->
                    if(result!=null)view.present(result,target.generation)
                    else view.decodeFailed(target.generation)
                }}
            }
        }
        delivery=task
        if(!main.post(task)){
            delivery=null
            ready.keys.forEach{queue.finish(it)};ready.clear()
        }
    }
    fun load(ctx:Context,file:String,sample:Int,view:SkinScene,generation:Long):Boolean{
        if(sample !in setOf(1,2,4)||file !in scenes)return false
        val key="$file/$sample"
        val cached=cache.get(key)
        if(cached!=null){view.present(cached,generation);return true}
        val app=ctx.applicationContext
        synchronized(lock){
            queue.remove{it.view.get()==null};discardEmptyReady()
            val found=cache.get(key)
            if(found!=null){view.present(found,generation);return true}
            val target=Target(java.lang.ref.WeakReference(view),generation)
            if(!queue.offer(key,target){old,next->old.generation==next.generation&&old.view.get()===next.view.get()})return false
            if(!draining&&queue.hasWaiting()){
                draining=true
                // Only one drain Runnable can be outstanding; no per-request executor backlog.
                loader.execute{drain(app)}
            }
        }
        return true
    }
    private val scenes=setOf("paper","koi","signal","after","pop").flatMap{listOf(it+"_day",it+"_night")}.toSet()
    private fun drain(app:Context){
        while(true){
            val (key,epoch)=synchronized(lock){
                queue.remove{it.view.get()==null};discardEmptyReady()
                val next=queue.next()
                if(next==null){draining=false;return}
                next to trimGeneration
            }
            val file=key.substringBefore('/')
            val sample=key.substringAfter('/').toInt()
            val result=cache.get(key)?:try{
                app.assets.open("scenes/$file.webp").use{
                    BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})
                }
            }catch(_:java.io.IOException){null}catch(_:OutOfMemoryError){trim();null}
            synchronized(lock){
                if(result!=null&&epoch==trimGeneration)cache.put(key,result)
                queue.remove{it.view.get()==null};discardEmptyReady()
                if(queue.hasTargets(key)){ready[key]=result;scheduleDelivery()}
                else queue.finish(key)
            }
        }
    }
}

internal class SkinScene(ctx:Context,private val ui:UiKit,private val dpHeight:Int,
                         private var animateEntrance:Boolean=false):View(ctx){
    private val brush=Paint(if(ui.style=="after")0 else Paint.FILTER_BITMAP_FLAG)
    private val dst=RectF()
    private var picture:Bitmap?=null
    private var generation=0L
    private var pending=false
    private fun requestScene(){
        if(!isAttachedToWindow||windowVisibility!=View.VISIBLE||!isShown||picture!=null||pending)return
        val file=ui.style+if(ui.dark)"_night" else "_day"
        val ticket=++generation
        pending=true
        if(!SceneCache.load(context,file,MotionPolicy.sample(dpHeight,ui.motion.profile()),this,ticket))pending=false
    }
    override fun onAttachedToWindow(){super.onAttachedToWindow();requestScene()}
    override fun onVisibilityAggregated(isVisible:Boolean){
        super.onVisibilityAggregated(isVisible)
        if(isVisible)requestScene() else{
            generation++;pending=false;SceneCache.cancel(this);ui.motion.cancel(this)
        }
    }
    fun decodeFailed(ticket:Long){if(ticket==generation)pending=false}
    fun present(bitmap:Bitmap,ticket:Long){
        if(ticket!=generation)return
        pending=false
        if(!isAttachedToWindow||windowVisibility!=View.VISIBLE||!isShown||picture!=null)return
        picture=bitmap;updateGeometry();invalidate()
        // Never animate a routine data refresh; callers opt in for a meaningful event.
        if(animateEntrance){animateEntrance=false;ui.motion.enter(this)}
    }
    override fun onDetachedFromWindow(){
        generation++;pending=false;SceneCache.cancel(this);ui.motion.cancel(this);picture=null
        super.onDetachedFromWindow()
    }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){super.onSizeChanged(w,h,oldw,oldh);updateGeometry()}
    private fun updateGeometry(){
        val b=picture?:return
        if(width<=0||height<=0)return
        // Preserve the same baseline art composition, computed only when size/image changes.
        val scale=min(width*1.04f/b.width,height*1.08f/b.height)
        val x=(width-b.width*scale)/2f;val y=(height-b.height*scale)/2f
        dst.set(x,y,width-x,height-y)
    }
    override fun onDraw(canvas:Canvas){
        val b=picture?:return
        if(dst.isEmpty)updateGeometry()
        canvas.drawBitmap(b,null,dst,brush)
    }
}
