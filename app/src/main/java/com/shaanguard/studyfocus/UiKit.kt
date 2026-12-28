package com.shaanguard.studyfocus

import android.animation.ObjectAnimator
import android.animation.StateListAnimator
import android.animation.ValueAnimator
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
import android.view.animation.OvershootInterpolator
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
    private val spec=skins.getValue(style)
    private val p=if(dark)spec.night else spec.day
    fun c(value:String)=Color.parseColor(value)
    val skinName=spec.name; val skinGlyph=spec.glyph;val skinRound=spec.round
    val paper=c(p.paper);val surface=c(p.surface);val ink=c(p.ink);val muted=c(p.muted);val line=c(p.line)
    val accent=c(p.accent);val soft=c(p.soft);val deep=c(spec.darkInk);val lime=c(spec.bright);val peach=c(spec.peach);val lavender=c(spec.pale)
    val forest=c(spec.day.action);val warm=c(if(dark)"#FFD49B" else "#784315")
    val skinAction=c(p.action);val skinActionInk=c(p.actionInk);val skinHero=c(p.hero);val skinHeroInk=c(p.heroInk);val skinHeroMuted=c(p.heroMuted);val skinHeroAccent=c(p.heroAccent)
    val isGraphic=style=="signal"||style=="after"||style=="pop"
    private fun rounded(r:Int)=if(r>0 && (style=="signal"||style=="after"))minOf(r,skinRound) else r
    private fun actionRound()=when(style){"paper","koi","pop"->32;else->skinRound}
    fun displayFace(weight:Int=700)=when(style){
        "koi"->Typeface.create("serif",if(weight>=700)Typeface.BOLD else Typeface.NORMAL)
        "after","signal"->Typeface.create("monospace",if(weight>=700)Typeface.BOLD else Typeface.NORMAL)
        "pop"->Typeface.create("sans-serif-condensed",Typeface.BOLD)
        else->Typeface.create("sans-serif",if(weight>=700)Typeface.BOLD else Typeface.NORMAL)
    }
    fun art(height:Int=176):View=SkinScene(ctx,this).apply{
        layoutParams=LinearLayout.LayoutParams(-1,dp(height));importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    fun dp(n:Int):Int=(n*ctx.resources.displayMetrics.density+.5f).toInt()
    fun pad(v:View,l:Int,t:Int=l,r:Int=l,b:Int=t){v.setPadding(dp(l),dp(t),dp(r),dp(b))}
    fun box(fill:Int,radius:Int=0,stroke:Int?=null):GradientDrawable=GradientDrawable().apply{
        setColor(fill);cornerRadius=dp(rounded(radius)).toFloat();if(stroke!=null)setStroke(dp(1),stroke)
    }
    fun material(v:View,fill:Int,radius:Int=16,stroke:Int?=null,specular:Float=.65f,grain:Float=.45f){
        v.background=if(style=="orbit") MaterialSurface(fill,dp(rounded(radius)).toFloat(),stroke,ctx.resources.displayMetrics.density,specular,grain) else box(fill,rounded(radius),stroke?:(if(style=="pop"||style=="after")line else null))
    }
    fun backdrop(v:View) {
        // A continuous almost-matte canvas: coherent with the selected palette.
        v.background=if(style=="orbit")MaterialSurface(paper,0f,null,ctx.resources.displayMetrics.density,.28f,.30f,if(dark)0x12A19AC8 else 0x1A8DC9B7) else box(paper)
    }
    fun ripple(v:View,fill:Int=Color.TRANSPARENT,radius:Int=0,stroke:Int?=null){
        val base=if(Color.alpha(fill)==0||style!="orbit")box(fill,rounded(radius),stroke?:(if((style=="pop"||style=="after")&&Color.alpha(fill)>0)line else null)) else MaterialSurface(fill,dp(radius).toFloat(),stroke,ctx.resources.displayMetrics.density,.63f,.45f)
        v.background=RippleDrawable(ColorStateList.valueOf(if(dark)0x398F7FAC else 0x27604FB1),base,box(Color.WHITE,radius))
    }
    /** Operates on press/release, never runs while idle. Stock settings' animation scale is honored. */
    fun tactile(v:View){
        if(!ValueAnimator.areAnimatorsEnabled())return
        val states=StateListAnimator()
        val down=android.animation.AnimatorSet().apply{playTogether(ObjectAnimator.ofFloat(v,View.SCALE_X,.971f),ObjectAnimator.ofFloat(v,View.SCALE_Y,.971f));duration=90}
        val up=android.animation.AnimatorSet().apply{playTogether(ObjectAnimator.ofFloat(v,View.SCALE_X,1f),ObjectAnimator.ofFloat(v,View.SCALE_Y,1f));duration=190;interpolator=OvershootInterpolator(.7f)}
        states.addState(intArrayOf(android.R.attr.state_pressed,android.R.attr.state_enabled),down);states.addState(intArrayOf(),up);v.stateListAnimator=states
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
internal class OrbitSeed(context:Context):View(context){
    var progress:Float=0f
        set(v){field=v.coerceIn(0f,1f);invalidate()}
    var pose:Int=1
        set(i){field=i;invalidate()}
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
        if(!ValueAnimator.areAnimatorsEnabled())return
        animate().cancel();rotation=-6f;scaleX=.91f;scaleY=.91f
        animate().rotation(0f).scaleX(1f).scaleY(1f).setDuration(310).setInterpolator(OvershootInterpolator(1.2f)).start()
    }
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
internal class FieldIcon(context:Context,val name:String,val tint:Int):View(context){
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

/** Original native drawings of supplied concept motifs. Baked only when the actual view size changes. */
internal class SkinScene(context:Context,private val u:UiKit):View(context){
    private val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path=Path();private var baked:Bitmap?=null
    private val d=u.dark
    private fun color(s:String)=Color.parseColor(s)
    private fun fill(v:Int){p.shader=null;p.color=v;p.style=Paint.Style.FILL}
    private fun line(v:Int,w:Float=1.5f){p.shader=null;p.color=v;p.style=Paint.Style.STROKE;p.strokeWidth=w;p.strokeCap=Paint.Cap.ROUND;p.strokeJoin=Paint.Join.ROUND}
    private fun poly(c:Canvas,points:FloatArray,col:Int,outline:Int?=null,w:Float=2f){path.reset();path.moveTo(points[0],points[1]);for(i in 2 until points.size step 2)path.lineTo(points[i],points[i+1]);path.close();fill(col);c.drawPath(path,p);if(outline!=null){line(outline,w);c.drawPath(path,p)}}
    private fun rect(c:Canvas,x:Float,y:Float,w:Float,h:Float,col:Int){fill(col);c.drawRect(x,y,x+w,y+h,p)}
    private fun ellipse(c:Canvas,x:Float,y:Float,rx:Float,ry:Float,col:Int){fill(col);c.drawOval(x-rx,y-ry,x+rx,y+ry,p)}
    private fun spark(c:Canvas,x:Float,y:Float,r:Float,col:Int){poly(c,floatArrayOf(x,y-r,x+r*.22f,y-r*.22f,x+r,y,x+r*.22f,y+r*.22f,x,y+r,x-r*.22f,y+r*.22f,x-r,y,x-r*.22f,y-r*.22f),col)}
    override fun onSizeChanged(w:Int,h:Int,ow:Int,oh:Int){
        super.onSizeChanged(w,h,ow,oh);if(w<=0||h<=0)return
        val limit=minOf(1f,900f/w,700f/h)
        baked=Bitmap.createBitmap(max(1,(w*limit).toInt()),max(1,(h*limit).toInt()),Bitmap.Config.ARGB_8888).also{
            val c=Canvas(it);c.scale(it.width/400f,it.height/216f)
            when(u.style){"paper"->paper(c);"koi"->pond(c);"signal"->signal(c);"after"->desk(c);"pop"->pop(c);else->smallOrbit(c)}
        }
    }
    override fun onDraw(c:Canvas){super.onDraw(c);baked?.let{fill(Color.WHITE);p.isFilterBitmap=u.style!="after";c.drawBitmap(it,null,Rect(0,0,width,height),p);p.isFilterBitmap=true}}
    private fun cloud(c:Canvas,x:Float,y:Float,s:Float,col:Int){
        c.save();c.translate(x,y);c.scale(s,s);path.reset();path.moveTo(-42f,19f);path.cubicTo(-54f,0f,-20f,-5f,-21f,0f);path.cubicTo(-20f,-36f,22f,-26f,25f,-5f);path.cubicTo(52f,-16f,62f,19f,50f,19f);path.close();fill(col);c.drawPath(path,p);c.restore()
    }
    private fun paper(c:Canvas){
        val sky=if(d)color("#15234B") else color("#81BCFF");val pale=if(d)color("#445994") else color("#D6EDFF")
        p.shader=LinearGradient(0f,0f,0f,216f,sky,pale,Shader.TileMode.CLAMP);p.style=Paint.Style.FILL;c.drawRect(0f,0f,400f,216f,p);p.shader=null
        val cloud=if(d)color("#293C65") else color("#FFFDF1")
        val shade=if(d)color("#435788") else color("#B6D9F7")
        if(d){for(i in 0..29){ellipse(c,((i*73+19)%400).toFloat(),((i*i*7+15)%155).toFloat(),1.1f+(i%3)*.45f,1.1f+(i%3)*.45f,color("#FFEAA1"))};ellipse(c,341f,33f,18f,18f,color("#FFDB53"));ellipse(c,348f,26f,18f,18f,sky)}
        cloud(c,35f,66f,.78f,cloud);cloud(c,320f,28f,.48f,cloud);cloud(c,391f,111f,1.1f,shade)
        cloud(c,10f,205f,2.0f,shade);cloud(c,105f,208f,1.8f,cloud);cloud(c,207f,225f,1.95f,cloud);cloud(c,376f,199f,2.2f,cloud)
        spark(c,76f,49f,5f,if(d)color("#FFEAA1")else color("#194EB7"));spark(c,295f,103f,5f,color("#FFFDF1"))
        line(if(d)color("#B0BDD5")else color("#819DC6"),2f);p.pathEffect=DashPathEffect(floatArrayOf(6f,8f),0f)
        path.reset();path.moveTo(18f,149f);path.cubicTo(100f,134f,106f,181f,181f,128f);path.cubicTo(248f,92f,303f,127f,350f,49f);c.drawPath(path,p);p.pathEffect=null
        // Crisp paper folds; silhouette comes from the supplied sky/plane direction.
        val edge=color("#161C2D");c.save();c.translate(197f,95f);c.rotate(-9f)
        poly(c,floatArrayOf(-121f,-5f,136f,-75f,42f,76f,-2f,27f),color("#F7FBFC"),edge,3.2f)
        poly(c,floatArrayOf(-121f,-5f,136f,-75f,-2f,27f),color("#FFFCEF"),edge,2.5f)
        poly(c,floatArrayOf(-2f,27f,136f,-75f,9f,57f),color("#AFCDF8"),edge,2.5f)
        poly(c,floatArrayOf(9f,57f,-2f,27f,42f,76f),color("#E2EAF5"),edge,2.5f)
        c.restore()
        // A rolling paper edge at the bottom of the vignette.
        path.reset();path.moveTo(0f,193f);path.quadTo(50f,179f,81f,198f);path.quadTo(155f,186f,201f,205f);path.quadTo(295f,180f,400f,199f);path.lineTo(400f,216f);path.lineTo(0f,216f);path.close();fill(u.paper);c.drawPath(path,p)
    }
    private fun lily(c:Canvas,x:Float,y:Float,r:Float,angle:Float){
        c.save();c.translate(x,y);c.rotate(angle);val green=if(d)color("#41695E")else color("#7B9F89")
        fill(green);c.drawArc(-r,-r,r,r,22f,317f,true,p)
        line(if(d)color("#809B8B")else color("#C2D0A0"),.9f)
        for(i in 1..16){val a=(i*19+25)*PI/180;c.drawLine(0f,0f,(r*.93*cos(a)).toFloat(),(r*.93*sin(a)).toFloat(),p)};c.restore()
    }
    private fun fish(c:Canvas,x:Float,y:Float,rot:Float,scale:Float,warm:Boolean){
        c.save();c.translate(x,y);c.rotate(rot);c.scale(scale,scale)
        val base=if(warm)color("#E8714A")else color("#FFF4CD");val spot=if(warm)color("#FFF2C9")else color("#DD6542");val edge=if(d)color("#D6B8A3")else color("#995E4B")
        // flowing split tail and semi-transparent fins
        path.reset();path.moveTo(-5f,45f);path.cubicTo(-27f,57f,-38f,75f,-25f,90f);path.cubicTo(-17f,73f,2f,69f,4f,58f);path.cubicTo(22f,77f,38f,75f,31f,92f);path.cubicTo(48f,69f,25f,46f,5f,45f);path.close()
        fill(if(warm)color("#F0B59B")else color("#D6CDB1"));c.drawPath(path,p)
        ellipse(c,-24f,1f,17f,8f,if(warm)color("#EFA085")else color("#DDD8B9"));ellipse(c,22f,5f,16f,8f,if(warm)color("#EFA085")else color("#DDD8B9"))
        path.reset();path.moveTo(0f,-56f);path.cubicTo(-30f,-57f,-28f,-24f,-22f,-10f);path.cubicTo(-17f,14f,-12f,41f,-4f,60f);path.cubicTo(5f,51f,22f,19f,25f,-14f);path.cubicTo(33f,-39f,21f,-55f,0f,-56f);path.close()
        val body=path;fill(base);c.drawPath(body,p);c.save();c.clipPath(body)
        ellipse(c,-12f,-25f,17f,21f,spot);ellipse(c,15f,-2f,13f,18f,spot);ellipse(c,-7f,28f,11f,16f,spot)
        line(if(warm)0x51F9DFBE else 0x50945335,1f);for(j in 0..9)for(i in -2..2){val px=i*9f+(j%2)*4f;val py=-12+j*6f;c.drawArc(px-4f,py-4f,px+4f,py+4f,0f,180f,false,p)}
        c.restore();line(edge,1.25f);c.drawLine(0f,20f,2f,48f,p);ellipse(c,-16f,-38f,2.8f,4f,color("#263532"));ellipse(c,17f,-38f,2.8f,4f,color("#263532"));c.restore()
    }
    private fun pond(c:Canvas){
        c.drawColor(u.skinHero);val water=if(d)color("#68958E")else color("#99BBB0")
        for((x,y) in arrayOf(105f to 75f,315f to 152f,50f to 184f,370f to 38f)){for(k in 1..8){line((water and 0xFFFFFF) or ((155-k*11) shl 24),.9f);c.drawCircle(x,y,8f+k*k*1.45f,p)}}
        lily(c,13f,60f,43f,28f);lily(c,59f,16f,23f,100f);lily(c,392f,149f,32f,188f);lily(c,360f,202f,17f,230f)
        fish(c,158f,102f,28f,1.05f,false);fish(c,270f,97f,205f,.9f,true)
        for(i in 0..14){val x=((i*i*17+52)%395).toFloat();val y=((i*53+18)%210).toFloat();c.save();c.rotate((i*43).toFloat(),x,y);ellipse(c,x,y,4.3f,2.2f,color("#EF916F"));c.restore()}
    }
    private fun signal(c:Canvas){
        c.drawColor(u.skinHero);val g=if(d)color("#41493C")else color("#C4D2BB");val neon=if(d)color("#B3FF35")else color("#395C0A")
        line(g,.8f);for(i in 0..16)c.drawLine(i*25f,0f,i*25f,216f,p);for(i in 0..9)c.drawLine(0f,i*24f,400f,i*24f,p)
        line(if(d)0xFF859079.toInt()else 0xFF879680.toInt(),1.1f);c.drawLine(200f,0f,200f,216f,p);c.drawLine(0f,108f,400f,108f,p)
        for(i in 0..79){val a=i*2*PI/80;val x=(200+97*cos(a)).toFloat();val y=(108+34*sin(2*a)).toFloat();val rx=(43+15*sin(a)).toFloat();val ry=(62+12*cos(a)).toFloat()
            c.save();c.rotate((a*180/PI).toFloat()+38,x,y);line((neon and 0xffffff) or ((40+130*(.5+.5*cos(a+1.3))).toInt() shl 24),1.15f);c.drawOval(x-rx,y-ry,x+rx,y+ry,p);c.restore()}
        line(u.ink,1.7f);for(x in listOf(13f,386f))for(y in listOf(13f,203f)){c.drawLine(x-5,y,x+5,y,p);c.drawLine(x,y-5,x,y+5,p)}
    }
    private fun desk(c:Canvas){
        // Pixel art is deliberately quantized. No filtered scaling on playback.
        c.save();c.scale(2.5f,216f/105f)
        val top=if(d)color("#161E56")else color("#9469C7")
        fill(Color.WHITE);p.shader=LinearGradient(0f,0f,0f,83f,intArrayOf(top,if(d)color("#514F9C")else color("#FF8691"),if(d)color("#E58CA4")else color("#FFDD8D")),floatArrayOf(0f,.52f,1f),Shader.TileMode.CLAMP);c.drawRect(0f,0f,160f,93f,p);p.shader=null
        val sun=if(d)color("#FFF4DD")else color("#FFEA97");for(y in -8..8){val half=sqrt(64.0-y*y).toInt();rect(c,(106-half).toFloat(),(28+y).toFloat(),2*half+1f,1f,sun)}
        for(i in 0..25)rect(c,((i*61+14)%143+8).toFloat(),((i*i*7+9)%42).toFloat(),1f,1f,color("#FFF3CD"))
        val shades=arrayOf(if(d)color("#7F64AB")else color("#D07795"),if(d)color("#594B96")else color("#945886"),color("#563F79"))
        val lit=if(d)color("#AA84D5")else color("#FFAE74")
        for(j in 0..2){var x=0;var i=0;while(x<160){val w=6+(i*17+j*7)%13;val y=55+8*j-(i*11+j*3)%15;rect(c,x.toFloat(),y.toFloat(),w.toFloat(),90f-y,shades[j]);for(n in 0 until w/4)for(k in y+3 until 86 step 5)if((k+n+i)%3!=0)rect(c,(x+1+n*4).toFloat(),k.toFloat(),2f,2f,lit);x+=w+1;i++}}
        val edge=color("#251E44");rect(c,0f,0f,160f,5f,edge);rect(c,0f,0f,9f,82f,edge);rect(c,55f,0f,4f,83f,edge);rect(c,136f,0f,5f,83f,edge);rect(c,151f,0f,9f,83f,edge);rect(c,0f,79f,160f,6f,edge);rect(c,0f,85f,160f,20f,color("#7E4863"));rect(c,0f,85f,160f,3f,lit);rect(c,0f,102f,160f,3f,edge)
        // Books, cactus, lamp and a little pixel cat resting over a notebook.
        for(i in 0..2){rect(c,(13+i*4).toFloat(),(87-i*5).toFloat(),37f-i*4,5f,edge);rect(c,(15+i*4).toFloat(),(88-i*5).toFloat(),33f-i*4,3f,arrayOf(color("#FFB57E"),color("#E68987"),color("#F9C4AA"))[i])}
        poly(c,floatArrayOf(24f,70f,24f,62f,18f,62f,18f,50f,24f,50f,24f,55f,28f,55f,28f,42f,33f,42f,33f,59f,37f,59f,37f,52f,43f,52f,43f,64f,36f,64f,36f,70f),edge)
        rect(c,21f,69f,22f,12f,color("#C5615C"));rect(c,24f,70f,16f,3f,color("#FFCB84"))
        rect(c,130f,45f,5f,42f,edge);rect(c,122f,84f,18f,4f,edge);poly(c,floatArrayOf(111f,43f,117f,32f,130f,32f,137f,43f),edge);rect(c,116f,43f,16f,2f,color("#FFEC9A"))
        rect(c,110f,76f,17f,11f,color("#211E40"));rect(c,112f,78f,13f,8f,color("#F5C7A5"));rect(c,127f,78f,4f,7f,color("#F5C7A5"))
        rect(c,47f,94f,62f,7f,color("#FFD598"));rect(c,75f,95f,1f,5f,color("#BD655A"))
        poly(c,floatArrayOf(52f,89f,52f,76f,56f,76f,56f,65f,61f,65f,69f,72f,75f,72f,82f,65f,86f,65f,86f,73f,97f,73f,97f,77f,106f,77f,106f,92f,57f,92f),edge)
        poly(c,floatArrayOf(55f,88f,55f,78f,59f,78f,59f,70f,68f,75f,77f,75f,83f,70f,83f,76f,97f,76f,103f,82f,103f,89f),color("#EF8151"))
        rect(c,59f,82f,6f,1f,edge);rect(c,74f,82f,6f,1f,edge);rect(c,67f,85f,2f,1f,edge);rect(c,87f,78f,3f,6f,color("#B7564A"));rect(c,94f,79f,3f,4f,color("#B7564A"));rect(c,61f,87f,17f,3f,color("#FFE1AE"));c.restore()
    }
    private fun pop(c:Canvas){
        val hot=u.skinHero;val outline=color("#201335");val yellow=color("#FFDE39");val violet=color("#6454FF");val ivory=color("#FFFBE0")
        c.drawColor(hot)
        for(j in 0..19)for(i in 0..29)ellipse(c,i*14f+5f,j*11f+4f,1.05f,1.05f,0x35271332)
        // Comic sticker bursts and outline-matched original star mascot with headphones.
        ellipse(c,207f,200f,91f,6.5f,0x46201335)
        c.save();c.translate(202f,98f);c.rotate(-7f)
        line(outline,10f);path.reset();path.moveTo(-41f,36f);path.quadTo(-64f,76f,-103f,66f);c.drawPath(path,p);path.reset();path.moveTo(27f,39f);path.quadTo(34f,69f,75f,87f);c.drawPath(path,p);path.reset();path.moveTo(-62f,8f);path.quadTo(-89f,-9f,-107f,2f);c.drawPath(path,p);path.reset();path.moveTo(48f,-4f);path.quadTo(79f,22f,100f,-6f);c.drawPath(path,p)
        poly(c,floatArrayOf(-113f,59f,-97f,63f,-104f,83f,-129f,85f,-138f,75f,-131f,64f),violet,outline,3f);poly(c,floatArrayOf(60f,77f,80f,74f,96f,89f,119f,91f,121f,103f,70f,108f),violet,outline,3f)
        ellipse(c,-108f,-4f,15f,11f,ivory);ellipse(c,107f,-11f,15f,12f,ivory)
        val points=FloatArray(20);for(i in 0..9){val a=(i*36-90)*PI/180;val r=if(i%2==0)82f else 37f;points[2*i]=(r*cos(a)).toFloat();points[2*i+1]=(r*sin(a)).toFloat()};poly(c,points,yellow,outline,4f)
        line(outline,8.5f);c.drawArc(-44f,-48f,44f,37f,180f,180f,false,p);line(ivory,2f);c.drawArc(-36f,-42f,34f,20f,206f,67f,false,p)
        fill(violet);c.drawRoundRect(-52f,-10f,-32f,26f,8f,8f,p);c.drawRoundRect(32f,-10f,52f,26f,8f,8f,p);line(outline,3f);c.drawRoundRect(-52f,-10f,-32f,26f,8f,8f,p);c.drawRoundRect(32f,-10f,52f,26f,8f,8f,p)
        ellipse(c,-11f,-2f,4f,11f,outline);ellipse(c,13f,-2f,4f,11f,outline);line(outline,3f);c.drawArc(-14f,5f,20f,28f,5f,165f,false,p);c.restore()
        spark(c,53f,33f,11f,ivory);spark(c,347f,158f,15f,ivory);spark(c,320f,30f,5f,ivory)
        line(outline,2.5f);c.drawLine(330f,56f,339f,42f,p);c.drawLine(348f,62f,364f,54f,p);c.drawLine(34f,143f,18f,149f,p)
    }
    private fun smallOrbit(c:Canvas){
        c.drawColor(u.skinHero);line(color("#9687D0"),4f);c.save();c.rotate(-22f,200f,108f);c.drawOval(76f,72f,324f,142f,p);c.restore();ellipse(c,200f,108f,42f,42f,u.lime);ellipse(c,194f,102f,18f,9f,Color.WHITE);spark(c,297f,59f,6f,u.peach)
    }
}
