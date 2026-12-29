package com.shaanguard.studyfocus

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.min

/** Two self-contained native leaves of the field notebook. No continuously running service. */
object FocusPages {
    private fun receipt(a:MainActivity,start:Long){
        a.refreshTop()
        val e=SessionStore.entries(a,1).firstOrNull()?.takeIf{it.start==start}?:return
        val u=a.ui;val body=u.body();body.setBackgroundColor(u.paper)
        if(u.style!="orbit")body.addView(u.art(118))
        u.gap(body,14);body.addView(u.tag(e.mode.uppercase(Locale.ROOT)+"  /  "+e.result.uppercase(Locale.ROOT),u.accent))
        u.gap(body,7);body.addView(u.heading(e.subject))
        u.gap(body,8);body.addView(u.text(clock(e.study,true),42,u.ink,720,true))
        body.addView(u.text("Work time saved on this device. Breaks and pauses excluded.",14,u.muted))
        AlertDialog.Builder(a).setTitle(if(e.result=="Completed")"Session complete" else "Session saved")
            .setView(u.scroll(body)).setPositiveButton("Done",null)
            .setNeutralButton("Insights"){_,_->a.navigate("insights")}.show()
    }

    private fun timerIntent(a:MainActivity,startWall:Long,sequence:Long):FocusSnapshot?{
        val current=SessionStore.snapshot(a)
        val seq=FocusStore.get(a).prefs.getLong("session_seq",0L)
        if(current!=null && FocusTimerIntent.matches(startWall,sequence,current.startWall,seq))return current
        a.refreshTop()
        notice(a,"The timer changed. Review it before continuing.")
        return null
    }
    private fun confirmStop(a:MainActivity,pausing:Boolean,startWall:Long,sequence:Long,commit:()->Unit){
        val prefs=FocusStore.get(a).prefs
        val current=timerIntent(a,startWall,sequence)?:return
        // Strict mode adds a reflection during active study, not breaks or paused work.
        // The independent reflection preference continues to work on its own.
        val strictWork=prefs.getBoolean(StrictFocus.PREF,false) && !current.paused && !current.phase.rest
        val reflect=prefs.getBoolean("reflect",false)||strictWork
        fun safeCommit(){if(timerIntent(a,startWall,sequence)!=null)commit()}
        if(pausing&&!reflect){safeCommit();return}
        val action=if(pausing)"Pause" else "End & save"
        val builder=AlertDialog.Builder(a).setTitle("$action?")
            .setMessage(if(pausing)"Focus-only rules switch off while paused." else "Only elapsed work time will be saved.")
            .setNegativeButton("Keep going",null).setPositiveButton(action){_,_->safeCommit()}
        if(reflect)builder.setNeutralButton("Stop now"){_,_->safeCommit()}
        val d=builder.show()
        if(!reflect)return
        val proceed=d.getButton(AlertDialog.BUTTON_POSITIVE)
        proceed.isEnabled=false
        d.getButton(AlertDialog.BUTTON_NEUTRAL).text=if(pausing)"Pause now" else "Save now"
        val timer=object:android.os.CountDownTimer(10000,1000){
            override fun onTick(ms:Long){proceed.text="Wait ${(ms+999)/1000}s"}
            override fun onFinish(){proceed.text=action;proceed.isEnabled=true}
        }
        d.setOnDismissListener{timer.cancel()};timer.start()
    }

    private fun history(a:MainActivity){
        val u=a.ui;val body=u.body();body.setBackgroundColor(u.paper)
        val scroll=u.scroll(body)
        val d=AlertDialog.Builder(a).setTitle("Study history").setView(scroll)
            .setNeutralButton("Newer",null).setPositiveButton("Older",null).setNegativeButton("Close",null).show()
        fun page(number:Int){
            val rows=SessionStore.entries(a,13,number*12)
            body.removeAllViews()
            body.addView(u.tag("PAGE ${number+1}  /  LAST 365 DAYS",u.accent))
            if(rows.isEmpty())body.addView(u.text("No saved sessions yet."))
            for(e in rows.take(12)){
                val time=Instant.ofEpochMilli(e.end).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
                u.lineItem(body,e.subject,"${e.day} · $time · ${e.mode}\n${clock(e.study,true)} work · ${e.result}")
            }
            scroll.scrollTo(0,0)
            d.getButton(AlertDialog.BUTTON_NEUTRAL).apply{isEnabled=number>0;setOnClickListener{page(number-1)}}
            d.getButton(AlertDialog.BUTTON_POSITIVE).apply{isEnabled=rows.size>12;setOnClickListener{page(number+1)}}
        }
        page(0)
    }
    const val EXPORT_REQUEST=6122
    private val modes=arrayOf("Countdown","Pomodoro","Stopwatch")
    private val W=LinearLayout.LayoutParams.MATCH_PARENT
    private val H=LinearLayout.LayoutParams.WRAP_CONTENT
    private fun amount(ms:Long):String {
        val minutes=ms/60000
        return when {
            ms==0L -> "0 min"
            minutes==0L -> "<1 min"
            minutes<60 -> "$minutes min"
            else -> "${minutes/60}h ${minutes%60}m"
        }
    }
    private fun clock(ms:Long,up:Boolean=false):String {
        val s=if(up)ms/1000 else ceil(ms/1000.0).toLong()
        return if(s<3600) String.format(Locale.ROOT,"%02d:%02d",s/60,s%60)
        else String.format(Locale.ROOT,"%d:%02d:%02d",s/3600,s/60%60,s%60)
    }
    private fun dateLabel(d:LocalDate)=d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    private fun notice(a:Activity,s:String){Toast.makeText(a,s,Toast.LENGTH_LONG).show()}
    private inline fun attempt(a:Activity,f:()->Unit) {
        try { f() }
        catch(e:IllegalArgumentException){notice(a,e.message?:"Check the values and try again.")}
        catch(e:RuntimeException){notice(a,"Couldn’t save this change. Your existing records haven’t been erased.")}
    }
    private fun field(u:UiKit, hintText:String, numeric:Boolean=false, text:String=""):EditText {
        return EditText(u.ctx).apply {
            isSingleLine=true;inputType=if(numeric) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            hint=hintText;setText(text);setTextSize(16f);setTextColor(u.ink);setHintTextColor(u.muted)
            u.pad(this,12,8);minimumHeight=u.dp(48)
            filters=arrayOf(InputFilter.LengthFilter(if(numeric)3 else 72));background=u.box(u.surface,9,u.line)
            contentDescription=hintText
        }
    }
    /** The adjustable 300-degree instrument is built from geometry, not static artwork.
     * In setup the ring is 1–180 minutes; dragging snaps to five. During a session it represents
     * the fraction completed in the current work/rest phase (12-hour cap for stopwatch). */
    private class OrbitRing(c:Context,val u:UiKit):View(c) {
        val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        private var shown=0f
        private var animation:android.animation.ValueAnimator?=null
        var tone=when(u.style){"signal"->u.c("#C0FF32");"after"->u.c("#FFD09C");else->u.skinHeroAccent}
        var adjustable=false
            set(v){field=v;isFocusable=v;isClickable=v;importantForAccessibility=if(v)IMPORTANT_FOR_ACCESSIBILITY_YES else IMPORTANT_FOR_ACCESSIBILITY_NO;invalidate()}
        var change:((Int)->Unit)?=null
        var committed:(()->Unit)?=null
        var selected=25
        private var dragging=false
        private val degreeStart=120f
        private val sweep=300f
        fun progress(f:Float,animated:Boolean=false) {
            val to=f.coerceIn(0f,1f)
            if(kotlin.math.abs(to-shown)<.000005f)return
            animation?.cancel()
            if(animated&&!u.economy&&isAttachedToWindow&&isShown&&android.animation.ValueAnimator.areAnimatorsEnabled()){
                animation=android.animation.ValueAnimator.ofFloat(shown,to).apply{
                    duration=240;interpolator=android.view.animation.DecelerateInterpolator()
                    addUpdateListener{shown=it.animatedValue as Float;invalidate()};start()
                }
            }else{shown=to;invalidate()}
        }
        private fun radius()=min(width,height)*.5f-u.dp(18)
        private var face:Bitmap?=null
        private val faceRect=RectF()
        private val arcRect=RectF()
        private var arcLight:Shader?=null
        private var cachedTone=0
        private var tickGeometry=FloatArray(37*4)
        private val handleMatrix=Matrix()
        private var studLight:Shader?=null
        private var studTone=0
        private fun tinted(color:Int,mix:Int,t:Float)=Color.rgb(
            (Color.red(color)*(1f-t)+Color.red(mix)*t).toInt().coerceIn(0,255),
            (Color.green(color)*(1f-t)+Color.green(mix)*t).toInt().coerceIn(0,255),
            (Color.blue(color)*(1f-t)+Color.blue(mix)*t).toInt().coerceIn(0,255))
        private fun materialFace(w:Int,h:Int){
            val r=radius();if(r<=u.dp(14))return
            val side=min(w,h);val cx=w*.5f;val cy=h*.5f
            val size=side.coerceAtMost(if(u.economy)384 else 768)
            face=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
            val bmp=face?:return
            val c=Canvas(bmp)
            c.scale(size.toFloat()/side,size.toFloat()/side)
            c.translate(side*.5f,side*.5f)
            val p=Paint(Paint.ANTI_ALIAS_FLAG)
            fun circle(rad:Float,shader:Shader){p.style=Paint.Style.FILL;p.shader=shader;c.drawCircle(0f,0f,rad,p);p.shader=null}
            val depth=u.dp(1).toFloat()
            // Real optical cues: a dark conical housing, polished directional bevel and satin ceramic.
            val baseR=r+u.dp(4)
            p.shader=RadialGradient(0f,u.dp(5).toFloat(),baseR+u.dp(8),
                intArrayOf(0xEA100E20.toInt(),0xA9100E20.toInt(),Color.TRANSPARENT),
                floatArrayOf(.65f,.89f,1f),Shader.TileMode.CLAMP)
            c.drawCircle(0f,u.dp(3).toFloat(),baseR+u.dp(7),p);p.shader=null
            circle(baseR,SweepGradient(0f,0f,intArrayOf(
                u.c("#332C53"),u.c("#201B38"),u.c("#151228"),u.c("#746A97"),
                u.c("#ABA1C6"),u.c("#5F557E"),u.c("#332C53")),
                floatArrayOf(0f,.19f,.34f,.59f,.74f,.86f,1f)))
            circle(r+u.dp(2),RadialGradient(-r*.30f,-r*.44f,r*1.65f,
                intArrayOf(u.c("#554C79"),u.c("#332B58"),u.c("#211B3D")),
                floatArrayOf(0f,.52f,1f),Shader.TileMode.CLAMP))
            circle(r-u.dp(7),LinearGradient(-r,-r,r,r,
                intArrayOf(u.c("#1D1934"),u.c("#50486F"),u.c("#211C3A")),
                floatArrayOf(0f,.50f,1f),Shader.TileMode.CLAMP))
            val disk=r-u.dp(12)
            circle(disk,RadialGradient(-disk*.31f,-disk*.42f,disk*1.65f,
                intArrayOf(u.c("#444064"),u.c("#312B51"),u.c("#211C36")),
                floatArrayOf(0f,.53f,1f),Shader.TileMode.CLAMP))
            // Sparse low-contrast micrograin is generated once, then baked into the cached face.
            val grain=Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888)
            val pixels=IntArray(96*96);val rand=java.util.Random(409219L)
            for(i in pixels.indices){
                val n=rand.nextInt(12)
                pixels[i]=if(rand.nextBoolean())Color.argb(n,255,255,255)else Color.argb(n,16,10,38)
            }
            grain.setPixels(pixels,0,96,0,0,96,96)
            p.shader=BitmapShader(grain,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT)
            p.alpha=155;c.drawCircle(0f,0f,disk,p);p.shader=null;p.alpha=255
            // Narrow grazing reflection protects the recess; no luminous glare crosses the readout.
            p.style=Paint.Style.STROKE;p.strokeWidth=depth.coerceAtLeast(1f);p.strokeCap=Paint.Cap.ROUND
            p.color=0x62D9D1F0;c.drawArc(-disk,-disk,disk,disk,204f,112f,false,p)
            p.color=0x99100D22.toInt();c.drawArc(-disk,-disk,disk,disk,20f,126f,false,p)
            p.strokeWidth=u.dp(9).toFloat();p.color=u.c("#211B36")
            c.drawArc(-r,-r,r,r,degreeStart,sweep,false,p)
            p.strokeWidth=u.dp(6).toFloat()
            p.shader=SweepGradient(0f,0f,intArrayOf(u.c("#4C4469"),u.c("#37304F"),u.c("#685F83"),u.c("#4C4469")),
                floatArrayOf(0f,.33f,.73f,1f))
            c.drawArc(-r,-r,r,r,degreeStart,sweep,false,p)
            p.shader=null;p.style=Paint.Style.STROKE;p.strokeWidth=(depth*.7f).coerceAtLeast(.8f)
            p.color=0x80C8BDEB.toInt()
            val outside=r+u.dp(4)
            c.drawArc(-outside,-outside,outside,outside,208f,108f,false,p)
            faceRect.set(cx-side*.5f,cy-side*.5f,cx+side*.5f,cy+side*.5f)
            arcRect.set(cx-r,cy-r,cx+r,cy+r)
            for(i in 0..36){
                val d=Math.toRadians((degreeStart+sweep*i/36).toDouble())
                val start=r+u.dp(8);val end=start+u.dp(if(i%6==0)7 else 3)
                val j=i*4
                tickGeometry[j]=cx+(start*kotlin.math.cos(d)).toFloat()
                tickGeometry[j+1]=cy+(start*kotlin.math.sin(d)).toFloat()
                tickGeometry[j+2]=cx+(end*kotlin.math.cos(d)).toFloat()
                tickGeometry[j+3]=cy+(end*kotlin.math.sin(d)).toFloat()
            }
            arcLight=null;studLight=null
        }
        override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
            super.onSizeChanged(w,h,oldw,oldh);face=null
            if(u.style=="orbit"&&w>0&&h>0)materialFace(w,h)
        }
        private fun isRound()=u.style=="orbit"||u.style=="paper"||u.style=="koi"
        private fun toneMix(a:Int,b:Int,t:Float)=tinted(a,b,t)
        private fun artPath(cv:Canvas,color:Int,build:Path.()->Unit){
            paint.style=Paint.Style.FILL;paint.color=color
            val p=Path().apply(build);cv.drawPath(p,paint)
        }
        private fun polygon(cv:Canvas,color:Int,vararg xy:Float){
            artPath(cv,color){moveTo(xy[0],xy[1]);for(j in 2 until xy.size step 2)lineTo(xy[j],xy[j+1]);close()}
        }
        private fun cloud(cv:Canvas,x:Float,y:Float,s:Float,color:Int){
            paint.color=color;paint.style=Paint.Style.FILL
            cv.drawCircle(x-s*.24f,y,s*.33f,paint);cv.drawCircle(x+s*.07f,y-s*.13f,s*.47f,paint)
            cv.drawCircle(x+s*.49f,y+s*.02f,s*.28f,paint);cv.drawRoundRect(x-s*.49f,y,x+s*.79f,y+s*.26f,s*.12f,s*.12f,paint)
        }
        private fun plane(cv:Canvas,x:Float,y:Float,deg:Float,sz:Float,color:Int){
            cv.save();cv.translate(x,y);cv.rotate(deg);cv.scale(sz/44f,sz/44f)
            polygon(cv,color,-26f,-11f,25f,-19f,9f,14f,0f,3f,-15f,15f,-9f,-1f)
            polygon(cv,u.c(if(u.dark)"#B3C4E0" else "#B9CAED"),-9f,-1f,25f,-19f,0f,3f,-15f,15f)
            paint.style=Paint.Style.STROKE;paint.color=u.c(if(u.dark)"#5E749F" else "#425E99");paint.strokeWidth=1.1f;paint.strokeJoin=Paint.Join.ROUND
            val path=Path().apply{moveTo(-26f,-11f);lineTo(25f,-19f);lineTo(9f,14f);lineTo(0f,3f);lineTo(-15f,15f);lineTo(-9f,-1f);close()}
            cv.drawPath(path,paint);cv.drawLine(-9f,-1f,25f,-19f,paint)
            cv.restore()
        }
        private fun fish(cv:Canvas,x:Float,y:Float,deg:Float,sz:Float){
            cv.save();cv.translate(x,y);cv.rotate(deg);cv.scale(sz/68f,sz/68f)
            val cream=u.c("#F5E8CE");val orange=u.c("#C94B34")
            artPath(cv,u.c("#E8D7BC")){moveTo(-12f,15f);quadTo(-32f,33f,-25f,53f);quadTo(-4f,40f,0f,24f);quadTo(14f,47f,29f,43f);quadTo(22f,25f,10f,14f);close()}
            artPath(cv,cream){moveTo(0f,-47f);cubicTo(-24f,-47f,-24f,-7f,-14f,10f);quadTo(4f,43f,13f,21f);cubicTo(22f,0f,22f,-41f,0f,-47f);close()}
            artPath(cv,orange){moveTo(-13f,-39f);quadTo(10f,-50f,14f,-30f);quadTo(6f,-18f,-4f,-25f);lineTo(-16f,-19f);quadTo(-22f,-31f,-13f,-39f);close()}
            artPath(cv,orange){moveTo(2f,-8f);quadTo(20f,-15f,15f,9f);quadTo(6f,21f,-6f,12f);quadTo(-15f,-5f,2f,-8f);close()}
            paint.style=Paint.Style.FILL;paint.color=u.c("#243D38");cv.drawCircle(-11f,-35f,2.6f,paint);cv.drawCircle(11f,-35f,2.6f,paint)
            paint.style=Paint.Style.STROKE;paint.strokeWidth=1.1f;paint.color=0x905F685A.toInt()
            cv.drawLine(0f,-15f,5f,25f,paint)
            cv.restore()
        }
        private fun leaf(cv:Canvas,x:Float,y:Float,s:Float,deg:Float,color:Int){
            cv.save();cv.translate(x,y);cv.rotate(deg)
            paint.style=Paint.Style.FILL;paint.color=color;cv.drawArc(-s,-s,s,s,18f,304f,true,paint)
            paint.strokeWidth=maxOf(1f,s/25);paint.style=Paint.Style.STROKE;paint.color=toneMix(color,Color.WHITE,.4f)
            for(i in 1..8){val d=Math.toRadians((25+i*35).toDouble());cv.drawLine(0f,0f,(kotlin.math.cos(d)*s*.8).toFloat(),(kotlin.math.sin(d)*s*.8).toFloat(),paint)}
            cv.restore()
        }
        private fun themeColor()=toneMix(u.skinHero,u.skinHeroInk,.16f)
        private fun drawRoundTheme(cv:Canvas,cx:Float,cy:Float,r:Float){
            val unit=min(width,height)/210f;val outline=toneMix(u.skinHero,u.skinHeroInk,.26f)
            paint.shader=null;paint.strokeCap=Paint.Cap.ROUND
            if(u.style=="paper"){
                val cloudColor=toneMix(u.skinHero,Color.WHITE,if(u.dark).16f else .68f)
                // Sky accents are outside the central readout; no fake altitude or airspeed.
                cloud(cv,cx-r*.93f,cy+r*.75f,r*.44f,cloudColor);cloud(cv,cx+r*.98f,cy-r*.74f,r*.40f,cloudColor)
                cloud(cv,cx+r*.98f,cy+r*.71f,r*.36f,cloudColor)
            }else{
                paint.style=Paint.Style.STROKE;paint.strokeWidth=1.05f*unit;paint.color=outline
                for(i in 1..4){cv.drawCircle(cx-r*1.08f,cy-r*.67f,r*(.18f+i*.13f),paint);cv.drawCircle(cx+r*1.03f,cy+r*.55f,r*(.17f+i*.12f),paint)}
                leaf(cv,cx-r*1.03f,cy+r*.60f,r*.27f,30f,u.c(if(u.dark)"#4F775D" else "#8BAB70"))
                leaf(cv,cx+r*1.02f,cy-r*.58f,r*.23f,260f,u.c(if(u.dark)"#45694B" else "#A8BF7D"))
            }
            val disk=toneMix(u.skinHero,if(u.dark)u.skinHeroInk else Color.WHITE,if(u.dark).05f else .36f)
            paint.style=Paint.Style.FILL;paint.color=disk;cv.drawCircle(cx,cy,r-u.dp(6),paint)
            paint.style=Paint.Style.STROKE;paint.strokeWidth=u.dp(2).toFloat();paint.color=outline
            cv.drawCircle(cx,cy,r-u.dp(6),paint)
            paint.strokeWidth=u.dp(5).toFloat();paint.color=themeColor()
            cv.drawArc(cx-r,cy-r,cx+r,cy+r,degreeStart,sweep,false,paint)
            if(shown>0){paint.strokeWidth=u.dp(5).toFloat();paint.color=tone;cv.drawArc(cx-r,cy-r,cx+r,cy+r,degreeStart,sweep*shown,false,paint)}
            for(i in 0..36){
                val deg=Math.toRadians((degreeStart+sweep*i/36).toDouble())
                paint.strokeWidth=u.dp(if(i%6==0)2 else 1).toFloat()
                paint.color=if(i/36f<=shown)tone else outline
                val a=r+u.dp(6);val b=a+u.dp(if(i%6==0)6 else 3)
                cv.drawLine(cx+(a*kotlin.math.cos(deg)).toFloat(),cy+(a*kotlin.math.sin(deg)).toFloat(),
                    cx+(b*kotlin.math.cos(deg)).toFloat(),cy+(b*kotlin.math.sin(deg)).toFloat(),paint)
            }
            val t=degreeStart+sweep*shown;val rad=Math.toRadians(t.toDouble())
            val px=cx+(r*kotlin.math.cos(rad)).toFloat();val py=cy+(r*kotlin.math.sin(rad)).toFloat()
            if(u.style=="paper")plane(cv,px,py,t+81f,r*.36f,u.c(if(u.dark)"#EDF2FF" else "#FFFFFF"))
            else fish(cv,px,py,t+180f,r*.47f)
        }
        private fun railY()=height*.86f
        private fun railInset()=u.dp(if(u.style=="signal")22 else 30).toFloat()
        private fun drawLinearTheme(cv:Canvas,cx:Float,cy:Float){
            val w=width.toFloat();val h=height.toFloat()
            val outline=themeColor();val left=railInset();val right=w-left;val y=railY()
            paint.style=Paint.Style.FILL;paint.shader=null
            when(u.style){
                "signal"->{
                    // Oscilloscope grid + actual progress rail. The grid is decoration, never a data graph.
                    paint.color=u.c(if(u.dark)"#121710" else "#172018");cv.drawRoundRect(0f,h*.025f,w,h*.93f,u.dp(8).toFloat(),u.dp(8).toFloat(),paint)
                    paint.style=Paint.Style.STROKE;paint.strokeWidth=.8f*resources.displayMetrics.density;paint.color=0x2457B942
                    for(i in 1..10){val x=w*i/11;cv.drawLine(x,h*.07f,x,h*.75f,paint)}
                    for(i in 1..5){val yy=h*.07f+(h*.63f)*i/6;cv.drawLine(left,yy,right,yy,paint)}
                    paint.color=u.c("#B3FF35");paint.strokeWidth=u.dp(2).toFloat()
                    val s=u.dp(15).toFloat();val m=u.dp(10).toFloat()
                    cv.drawLine(m,h*.10f,m+s,h*.10f,paint);cv.drawLine(m,h*.10f,m,h*.10f+s,paint)
                    cv.drawLine(w-m,h*.10f,w-m-s,h*.10f,paint);cv.drawLine(w-m,h*.10f,w-m,h*.10f+s,paint)
                }
                "after"->{
                    // Chunky retro alarm enclosure; display remains native text.
                    paint.color=u.c("#251B3B");cv.drawRoundRect(2f,h*.07f,w-2f,h*.97f,u.dp(8).toFloat(),u.dp(8).toFloat(),paint)
                    paint.color=u.c(if(u.dark)"#756090" else "#AFA2D3")
                    cv.drawRoundRect(1f,h*.025f,w-1f,h*.91f,u.dp(7).toFloat(),u.dp(7).toFloat(),paint)
                    paint.color=u.c("#2A2248")
                    cv.drawRoundRect(left*.45f,h*.095f,w-left*.45f,h*.73f,u.dp(5).toFloat(),u.dp(5).toFloat(),paint)
                    paint.style=Paint.Style.STROKE;paint.strokeWidth=u.dp(2).toFloat();paint.color=u.c("#171028")
                    cv.drawRoundRect(left*.45f,h*.095f,w-left*.45f,h*.73f,u.dp(5).toFloat(),u.dp(5).toFloat(),paint)
                    paint.style=Paint.Style.FILL;paint.color=u.c("#43375C")
                    cv.drawRect(left*.65f,h*.155f,w-left*.65f,h*.675f,paint)
                    paint.color=0x407163A0
                    cv.drawRect(left*.65f,h*.41f,w-left*.65f,h*.424f,paint)
                    // Hardware-like vent and warm buttons at corners of the clock.
                    paint.color=u.c("#5C507D")
                    for(i in 0..2){cv.drawRect(left*.40f+i*u.dp(5),h*.77f,left*.40f+i*u.dp(5)+u.dp(3),h*.82f,paint)}
                }
                "pop"->{
                    // Bold editorial print: dark offset keyline and a corner star.
                    paint.color=u.c("#2D173B")
                    cv.drawRoundRect(u.dp(3).toFloat(),u.dp(5).toFloat(),w-1f,h-1f,u.dp(14).toFloat(),u.dp(14).toFloat(),paint)
                    paint.color=u.skinHero;cv.drawRoundRect(1f,1f,w-u.dp(3),h-u.dp(5),u.dp(14).toFloat(),u.dp(14).toFloat(),paint)
                    paint.style=Paint.Style.STROKE;paint.strokeWidth=u.dp(2).toFloat();paint.color=u.c("#2D173B")
                    cv.drawRoundRect(1f,1f,w-u.dp(3),h-u.dp(5),u.dp(14).toFloat(),u.dp(14).toFloat(),paint)
                    cv.save();cv.translate(w-u.dp(29),u.dp(21).toFloat());cv.rotate(-14f)
                    val ss=u.dp(15).toFloat()
                    polygon(cv,u.c("#FFDD45"),0f,-ss,ss*.25f,-ss*.25f,ss,0f,ss*.25f,ss*.25f,0f,ss,-ss*.25f,ss*.25f,-ss,0f,-ss*.25f,-ss*.25f)
                    cv.restore()
                }
            }
            val track=when(u.style){"after"->u.c("#5C507D");"pop"->toneMix(u.skinHero,u.deep,.38f);else->u.c("#455244")}
            paint.style=Paint.Style.STROKE;paint.strokeCap=Paint.Cap.ROUND;paint.strokeWidth=u.dp(6).toFloat();paint.color=track
            cv.drawLine(left,y,right,y,paint)
            if(shown>0){paint.color=tone;paint.strokeWidth=u.dp(5).toFloat();cv.drawLine(left,y,left+(right-left)*shown,y,paint)}
            paint.strokeWidth=maxOf(1f,resources.displayMetrics.density*.65f);paint.color=if(u.style=="signal")u.c("#789965")else if(u.style=="after")u.c("#3B3157")else track
            for(i in 0..36){
                val x=left+(right-left)*i/36f;val len=if(i%6==0)u.dp(8) else u.dp(3)
                cv.drawLine(x,y-u.dp(7),x,y-u.dp(7)-len,paint)
            }
            if(adjustable){
                paint.style=Paint.Style.FILL;paint.color=tone
                cv.drawCircle(left+(right-left)*shown,y,u.dp(7).toFloat(),paint)
            }
        }
        override fun onDraw(cv:Canvas){
            val cx=width*.5f;val cy=height*.5f;val r=radius()
            if(r<=0)return
            if(u.style!="orbit"){
                if(isRound())drawRoundTheme(cv,cx,cy,r)else drawLinearTheme(cv,cx,cy)
                return
            }
            paint.shader=null;paint.style=Paint.Style.FILL
            if(face==null)materialFace(width,height)
            paint.isFilterBitmap=true
            face?.let{cv.drawBitmap(it,null,faceRect,paint)}
            paint.style=Paint.Style.STROKE;paint.strokeCap=Paint.Cap.ROUND
            if(shown>0){
                paint.strokeWidth=u.dp(8).toFloat()
                paint.color=tinted(tone,u.c("#211D43"),.53f)
                cv.drawArc(arcRect,degreeStart,sweep*shown,false,paint)
                if(arcLight==null||cachedTone!=tone){
                    cachedTone=tone
                    arcLight=LinearGradient(cx-r,cy-r,cx+r,cy+r,
                        intArrayOf(tinted(tone,Color.WHITE,.30f),tone,tinted(tone,u.deep,.20f)),
                        floatArrayOf(0f,.52f,1f),Shader.TileMode.CLAMP)
                }
                paint.strokeWidth=u.dp(5).toFloat();paint.shader=arcLight
                cv.drawArc(arcRect,degreeStart,sweep*shown,false,paint)
                paint.shader=null
            }
            for(i in 0..36){
                paint.strokeWidth=u.dp(if(i%6==0)2 else 1).toFloat()
                paint.color=if(i/36f<=shown)tone else if(i%6==0)u.c("#A199BC")else u.c("#746C95")
                val j=i*4
                cv.drawLine(tickGeometry[j],tickGeometry[j+1],tickGeometry[j+2],tickGeometry[j+3],paint)
            }
            val d=Math.toRadians((degreeStart+sweep*shown).toDouble())
            val x=cx+(r*kotlin.math.cos(d)).toFloat();val y=cy+(r*kotlin.math.sin(d)).toFloat()
            paint.style=Paint.Style.FILL
            paint.color=0xA516111F.toInt();cv.drawCircle(x,y+u.dp(2),u.dp(8).toFloat(),paint)
            paint.color=tinted(tone,u.deep,.30f);cv.drawCircle(x,y,u.dp(7).toFloat(),paint)
            if(studLight==null||studTone!=tone){
                studTone=tone;studLight=RadialGradient(-u.dp(2).toFloat(),-u.dp(2).toFloat(),u.dp(9).toFloat(),
                    intArrayOf(tinted(tone,Color.WHITE,.75f),tone,tinted(tone,u.deep,.36f)),
                    floatArrayOf(0f,.55f,1f),Shader.TileMode.CLAMP)
            }
            handleMatrix.setTranslate(x,y)
            studLight?.setLocalMatrix(handleMatrix)
            paint.shader=studLight;cv.drawCircle(x,y,u.dp(6).toFloat(),paint);paint.shader=null
            paint.color=u.deep;cv.drawCircle(x,y,u.dp(2).toFloat(),paint)
        }
        private fun setFromTouch(e:android.view.MotionEvent) {
            val m=if(!isRound()){
                val t=((e.x-railInset())/(width-2*railInset()).coerceAtLeast(1f)).coerceIn(0f,1f)
                kotlin.math.round(t*179f).toInt()+1
            }else {
                val theta=Math.toDegrees(kotlin.math.atan2((e.y-height*.5).toDouble(),(e.x-width*.5).toDouble()))
                val along=((theta-degreeStart+720.0)%360.0)
                val t=if(along>300.0){if(along>=330.0)0.0 else 1.0}else along/300.0
                (kotlin.math.round(t*36.0).toInt()*5).coerceIn(5,180)
            }
            if(m!=selected){selected=m;performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);change?.invoke(m)}
        }
        override fun onTouchEvent(e:android.view.MotionEvent):Boolean {
            if(!adjustable)return false
            when(e.actionMasked){
                android.view.MotionEvent.ACTION_DOWN->{
                    if(isRound()){
                        val dist=kotlin.math.hypot((e.x-width*.5).toDouble(),(e.y-height*.5).toDouble())
                        if(kotlin.math.abs(dist-radius())>u.dp(24))return false
                    }else if(kotlin.math.abs(e.y-railY())>u.dp(30))return false
                    dragging=true;parent?.requestDisallowInterceptTouchEvent(true);setFromTouch(e);return true
                }
                android.view.MotionEvent.ACTION_MOVE->if(dragging){setFromTouch(e);return true}
                android.view.MotionEvent.ACTION_UP,android.view.MotionEvent.ACTION_CANCEL->if(dragging){dragging=false;committed?.invoke();parent?.requestDisallowInterceptTouchEvent(false);if(e.actionMasked==android.view.MotionEvent.ACTION_UP)performClick();return true}
            }
            return super.onTouchEvent(e)
        }
        override fun performClick():Boolean{super.performClick();return true}
        override fun onInitializeAccessibilityNodeInfo(info:android.view.accessibility.AccessibilityNodeInfo){
            super.onInitializeAccessibilityNodeInfo(info)
            if(!adjustable)return
            info.className="android.widget.SeekBar";info.contentDescription="Work timer minutes"
            info.rangeInfo=android.view.accessibility.AccessibilityNodeInfo.RangeInfo.obtain(android.view.accessibility.AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,1f,180f,selected.toFloat())
            info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
            info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
            info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS)
        }
        override fun performAccessibilityAction(action:Int,args:android.os.Bundle?):Boolean{
            if(adjustable){
                val n=when(action){
                    android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD->selected+5
                    android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD->selected-5
                    android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id->args?.getFloat(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE)?.toInt()
                    else->null
                }
                if(n!=null){selected=n.coerceIn(1,180);change?.invoke(selected);committed?.invoke();return true}
            };return super.performAccessibilityAction(action,args)
        }
        fun suspendMotion(){animation?.cancel();animation=null}
        override fun onDetachedFromWindow(){suspendMotion();super.onDetachedFromWindow()}
    }
    /** This visible clock runs at 1Hz only while attached and actually visible. */
    private class VisibleTicker(c:Context):LinearLayout(c) {
        var repaint:(()->Boolean)?=null
        var leaving:(()->Unit)?=null
        private var visibleNow=false
        private val pulse=object:Runnable {
            override fun run(){
                if(!isAttachedToWindow||!visibleNow||!isShown)return
                if(repaint?.invoke()==true)postDelayed(this,1000L-android.os.SystemClock.elapsedRealtime()%1000L)
            }
        }
        private fun reschedule(){removeCallbacks(pulse);if(isAttachedToWindow&&visibleNow&&isShown)post(pulse)}
        override fun onAttachedToWindow(){super.onAttachedToWindow();reschedule()}
        override fun onVisibilityAggregated(isVisible:Boolean){super.onVisibilityAggregated(isVisible);if(visibleNow&&!isVisible)leaving?.invoke();visibleNow=isVisible;reschedule()}
        override fun onDetachedFromWindow(){removeCallbacks(pulse);if(visibleNow)leaving?.invoke();visibleNow=false;super.onDetachedFromWindow()}
    }
    private fun segmented(u:UiKit, labels:List<String>, initial:Int, choose:(Int)->Unit):LinearLayout{
        val row=u.horizontal();u.pad(row,3,3);row.background=u.box(u.surface,u.skinRound,u.line)
        val buttons=mutableListOf<TextView>();var selected=initial
        fun paint(){
            for((i,b)in buttons.withIndex()){
                b.isSelected=i==selected;b.setTextColor(if(i==selected)u.skinActionInk else u.ink)
                u.ripple(b,if(i==selected)u.skinAction else Color.TRANSPARENT,(u.skinRound-3).coerceAtLeast(5))
            }
        }
        labels.forEachIndexed{i,s->
            val b=u.text(s,14,u.ink,600).apply{
                gravity=Gravity.CENTER;textAlignment=View.TEXT_ALIGNMENT_CENTER;minimumHeight=u.dp(48)
                u.pad(this,4,9);isFocusable=true;setOnClickListener{u.tactile(this);selected=i;paint();choose(i)}
            }
            row.addView(b,LinearLayout.LayoutParams(0,H,1f));buttons.add(b)
        };paint();return row
    }
    private fun panel(u:UiKit)=u.column().apply{u.material(this,u.surface,u.skinRound,u.line,specular=.66f,grain=.44f);u.pad(this,15,14)}
    private fun buttonRow(u:UiKit,vararg buttons:View):LinearLayout=u.horizontal().apply{
        buttons.forEachIndexed{i,v->addView(v,LinearLayout.LayoutParams(0,H,1f).apply{if(i>0)marginStart=u.dp(7)})}
    }
    fun focus(a:MainActivity):View {
        val u=a.ui;val body=u.body()
        val prefs=FocusStore.get(a).prefs
        val snap=SessionStore.snapshot(a)
        val snapSequence=prefs.getLong("session_seq",0L)
        var mode=prefs.getString("draft_mode","Countdown")?.takeIf{it in modes}?:modes[0]
        var work=prefs.getInt("draft_work",25).coerceIn(1,180)
        var rest=prefs.getInt("draft_rest",5).coerceIn(1,30)
        var rounds=prefs.getInt("draft_rounds",4).coerceIn(1,8)
        var subject=prefs.getString("draft_subject","")?.take(72).orEmpty()
        fun saveDraft(){prefs.edit().putString("draft_mode",mode).putInt("draft_work",work).putInt("draft_rest",rest).putInt("draft_rounds",rounds).putString("draft_subject",subject).apply()}
        u.gap(body,5);body.addView(u.heading("Focus time"))
        u.gap(body,4);body.addView(u.text(if(snap==null)"Make room for the next small win." else "One task. A little more attention.",15,u.muted))
        u.gap(body,11)
        val linear=u.style in setOf("signal","after","pop")
        val stepper=u.style in setOf("after","pop")
        val dial=VisibleTicker(a).apply{orientation=LinearLayout.VERTICAL;u.material(this,u.skinHero,u.skinRound,specular=.82f,grain=.69f);u.pad(this,13,12,13,11)}
        val plate=u.tag("COUNTDOWN  /  READY",u.skinHeroInk);plate.gravity=Gravity.CENTER;plate.textAlignment=View.TEXT_ALIGNMENT_CENTER;dial.addView(plate)
        val gauge=FrameLayout(a)
        val gaugeHeight=if(a.resources.configuration.fontScale>1.45f)246 else if(linear)180 else 210
        dial.addView(gauge,LinearLayout.LayoutParams(W,u.dp(gaugeHeight)))
        val ring=OrbitRing(a,u)
        gauge.addView(ring,FrameLayout.LayoutParams(W,W))
        // Center digital readout uses real native scalable text. Ring provides separate adjustment.
        val readout=u.column().apply{gravity=Gravity.CENTER}
        val digitsInk=when(u.style){"after"->u.c("#FFD09C");"signal"->u.c("#D3FF8A");else->u.skinHeroInk}
        val digitsMuted=when(u.style){"after"->u.c("#FFE0C4");"signal"->u.c("#B2C9AE");else->u.skinHeroMuted}
        val numerals=u.text("25:00",46,digitsInk,750).apply{
            gravity=Gravity.CENTER;textAlignment=View.TEXT_ALIGNMENT_CENTER;letterSpacing=-.05f;maxLines=1
            when(u.style){
                "koi"->typeface=Typeface.create("serif",Typeface.NORMAL)
                "signal","after"->{typeface=Typeface.MONOSPACE;letterSpacing=-.04f}
                "pop"->typeface=Typeface.create("sans-serif-black",Typeface.BOLD)
            }
            setAutoSizeTextTypeUniformWithConfiguration(16,if(linear)62 else 48,1,android.util.TypedValue.COMPLEX_UNIT_SP)
        }
        readout.addView(numerals,LinearLayout.LayoutParams(W,u.dp(72)))
        val desc=u.text("minutes left",14,digitsMuted,500).apply{gravity=Gravity.CENTER;textAlignment=View.TEXT_ALIGNMENT_CENTER}
        readout.addView(desc)
        gauge.addView(readout,FrameLayout.LayoutParams(if(linear)W else u.dp(if(gaugeHeight>210)154 else 140),H,Gravity.CENTER).apply{if(linear){bottomMargin=u.dp(22);marginStart=u.dp(18);marginEnd=u.dp(18)}})
        val hint=u.text("",13,u.skinHeroMuted).apply{gravity=Gravity.CENTER;textAlignment=View.TEXT_ALIGNMENT_CENTER}
        dial.addView(hint);dial.clipToPadding=false
        val pomDots=u.horizontal().apply{gravity=Gravity.CENTER}
        dial.addView(pomDots);pomDots.visibility=View.GONE
        fun roundsBar(total:Int,completed:Int,restPhase:Boolean){
            pomDots.removeAllViews();pomDots.visibility=if(total>1)View.VISIBLE else View.GONE
            if(total<=1)return
            u.pad(pomDots,0,7,0,3)
            for(i in 0 until total){
                val marker=View(a);marker.background=u.box(if(i<completed)u.skinHeroAccent else if(i==completed&&!restPhase)u.skinHeroInk else u.line,4)
                pomDots.addView(marker,LinearLayout.LayoutParams(u.dp(15),u.dp(5)).apply{marginStart=u.dp(3);marginEnd=u.dp(3)})
            }
            pomDots.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        if(snap!=null) {
            val state=u.text(snap.subject,18,u.ink,650)
            body.addView(state);u.gap(body,7);body.addView(dial)
            var chartRound=-1;var chartRest=false
            val update:(FocusSnapshot)->Unit={s->
                val p=s.phase
                val text=when{s.paused->"PAUSED";p.rest->"REST";else->"IN FOCUS"}
                val suffix=if(s.mode=="Pomodoro")" • ${p.round} / ${s.rounds}" else " • ${s.mode.uppercase(Locale.ROOT)}"
                plate.text=text+suffix
                ring.tone=when(u.style){
                    "signal"->u.c(if(p.rest)"#F8D47B" else "#C0FF32")
                    "after"->u.c(if(p.rest)"#FFF1DE" else "#FFD09C")
                    "pop"->if(p.rest)u.c("#FFE23A")else u.skinHeroAccent
                    "orbit"->if(p.rest)u.peach else u.skinHeroAccent
                    else->if(p.rest)u.skinHeroInk else u.skinHeroAccent
                };plate.setTextColor(u.skinHeroInk)
                numerals.text=if(s.mode=="Stopwatch")clock(s.elapsed,true)else clock(p.remaining)
                desc.text=if(s.paused)"Timer paused" else if(s.mode=="Stopwatch")"Elapsed work" else "Time remaining"
                ring.progress(1f-p.remaining.toFloat()/p.length,chartRound==p.round&&chartRest==p.rest)
                hint.text=if(p.rest)"Take a breath. Focus-only rules are off." else "${amount(p.study)} work time • breaks excluded"
                if(chartRound!=p.round||chartRest!=p.rest){roundsBar(s.rounds,p.round-1+if(p.rest)1 else 0,p.rest);chartRound=p.round;chartRest=p.rest}
            }
            update(snap)
            dial.leaving={ring.suspendMotion();runCatching{SessionStore.checkpoint(a)};Unit}
            if(!snap.paused)dial.repaint={
                val latest=SessionStore.snapshot(a)
                if(latest==null){
                    dial.post{if(dial.isAttachedToWindow){receipt(a,snap.startWall)}}
                    false
                }else{update(latest);!latest.paused}
            }
            u.gap(body,9)
            body.addView(buttonRow(u,u.action(if(snap.paused)"Resume session" else "Pause session"){
                if(snap.paused){
                    if(timerIntent(a,snap.startWall,snapSequence)!=null)attempt(a){SessionStore.resume(a);a.refreshTop()}
                }else confirmStop(a,true,snap.startWall,snapSequence){attempt(a){SessionStore.pause(a);a.refreshTop()}}
            },u.action("End & save",false){
                confirmStop(a,false,snap.startWall,snapSequence){attempt(a){SessionStore.end(a);receipt(a,snap.startWall)}}
            }))
            if(u.style!="orbit"){u.gap(body,8);body.addView(u.art(if(u.style=="paper"||u.style=="koi")126 else 103))}
            u.gap(body,8);body.addView(u.text("The timer keeps time when you leave. No background alarm; timer time doesn’t prove study.",13,u.muted))
        } else {
            val customBtn=u.action("Timing · 25 min",false){}
            val subjectBtn=u.action("Subject · Study",false){}
            lateinit var redraw: (Boolean)->Unit
            val decrement=u.action("−1 min",false){work=(work-1).coerceAtLeast(1);redraw(true);saveDraft()}
            val increment=u.action("+1 min",false){work=(work+1).coerceAtMost(180);redraw(true);saveDraft()}
            val adjustments=buttonRow(u,decrement,increment)
            if(stepper){u.gap(dial,7);dial.addView(adjustments)}
            redraw={animated->
                if(mode=="Pomodoro")work=minOf(work,(1440-rest*(rounds-1))/rounds)
                plate.text=mode.uppercase(Locale.ROOT)+" • READY";plate.setTextColor(u.skinHeroInk)
                numerals.text=if(mode=="Stopwatch")"00:00" else clock(work*60000L)
                desc.text=when(mode){"Pomodoro"->"Work per round";"Stopwatch"->"Counts up";else->"Ready to focus"}
                ring.adjustable=mode!="Stopwatch"&&!stepper;ring.selected=work;ring.progress(if(mode=="Stopwatch")0f else work/180f,animated)
                hint.text=when(mode){"Pomodoro"->"$rounds rounds · $rest min rest";"Stopwatch"->"12-hour limit · stop when done";else->when{stepper->"Set your minutes with −1 or +1";linear->"Slide the scale to set minutes";else->"Drag the ring to set minutes"}}
                adjustments.visibility=if(stepper&&mode!="Stopwatch")View.VISIBLE else View.GONE
                roundsBar(if(mode=="Pomodoro")rounds else 1,0,false)
                customBtn.text=if(mode=="Pomodoro")"Timing · $work/$rest × $rounds" else "Timing · $work min"
                customBtn.visibility=if(mode=="Stopwatch")View.GONE else View.VISIBLE
                subjectBtn.text="Subject · "+subject.ifEmpty{"Study"}
            }
            ring.change={m->work=m;redraw(false)}
            ring.committed={saveDraft()}
            if(a.resources.configuration.fontScale>1.35f){
                val b=u.action("Choose mode · "+mode,false){}
                b.setOnClickListener{AlertDialog.Builder(a).setTitle("Timer mode").setSingleChoiceItems(modes,modes.indexOf(mode)){d,i->mode=modes[i];b.text="Choose mode · "+mode;redraw(true);saveDraft();d.dismiss()}.setNegativeButton("Cancel",null).show()}
                body.addView(b)
            }else body.addView(segmented(u,modes.toList(),modes.indexOf(mode)){i->mode=modes[i];redraw(true);saveDraft()})
            u.gap(body,9);body.addView(dial);u.gap(body,9)
            body.addView(u.action("Start session"){attempt(a){
                saveDraft();SessionStore.start(a,mode,subject,work,rest,rounds);a.refreshTop()
            }})
            u.gap(body,7);body.addView(buttonRow(u,customBtn,subjectBtn))
            subjectBtn.setOnClickListener{
                val form=u.column();u.pad(form,20,12);form.setBackgroundColor(u.paper)
                val ed=field(u,"Subject or task",false,subject);form.addView(ed);u.gap(form,7)
                val choices=(SessionStore.plans(a).map{it.subject}+SessionStore.timetable(a).map{it.subject}+listOf("Maths","English","Study")).distinct().take(6)
                choices.chunked(2).forEach{pair->form.addView(buttonRow(u,*pair.map{choice->u.action(choice,false){ed.setText(choice)}}.toTypedArray()));u.gap(form,5)}
                AlertDialog.Builder(a).setTitle("What are you studying?").setView(u.scroll(form)).setNegativeButton("Cancel",null)
                    .setPositiveButton("Apply"){_,_->subject=ed.text.toString().trim();redraw(true);saveDraft()}.show()
            }
            customBtn.setOnClickListener{
                val form=u.column();u.pad(form,20,12);val fields=ArrayList<EditText>();form.setBackgroundColor(u.paper)
                fun add(label:String,value:Int){form.addView(u.text(label,15,u.ink,600));u.gap(form,4);val ed=field(u,label,true,value.toString());fields.add(ed);form.addView(ed);u.gap(form,7)}
                add("Work minutes · 1 to 180",work)
                form.addView(buttonRow(u,*listOf(15,25,45,60).map{n->u.action("$n",false){fields[0].setText("$n")}}.toTypedArray()));u.gap(form,8)
                if(mode=="Pomodoro"){add("Break minutes · 1 to 30",rest);add("Work rounds · 1 to 8",rounds)}
                val dialog=AlertDialog.Builder(a).setTitle("Session timing").setView(u.scroll(form)).setNegativeButton("Cancel",null).setPositiveButton("Apply",null).create()
                dialog.setOnShowListener{dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                    val w=fields[0].text.toString().toIntOrNull()
                    val b=if(mode=="Pomodoro")fields[1].text.toString().toIntOrNull()else rest
                    val n=if(mode=="Pomodoro")fields[2].text.toString().toIntOrNull()else rounds
                    when{
                        w==null||w !in 1..180->fields[0].error="Enter 1–180"
                        b==null||b !in 1..30->fields[1].error="Enter 1–30"
                        n==null||n !in 1..8->fields[2].error="Enter 1–8"
                        mode=="Pomodoro"&&w*n+b*(n-1)>1440->fields[2].error="Keep the plan within one day"
                        else->{work=w;rest=b;rounds=n;redraw(true);saveDraft();dialog.dismiss()}
                    }
                }};dialog.show()
            }
            redraw(false)
        }
        addAmbience(a,u,body)
        u.lineItem(body,"Plan your week","Exams and weekly timetable",{a.navigate("plan")})
        return u.scroll(body)
    }
    fun planner(a:MainActivity):View {
        val u=a.ui;val body=u.body()
        val prefs=FocusStore.get(a).prefs
        val snap=SessionStore.snapshot(a)
        u.gap(body,5);body.addView(u.heading("Study plan"))
        u.gap(body,8)
        val slots=u.column()
        val planTab=prefs.getInt("focus_plan_tab",0).coerceIn(0,1)
        fun plan(i:Int){slots.removeAllViews();if(i==0)addPlanner(a,u,slots,snap==null)else addTimetable(a,u,slots,snap==null)}
        body.addView(segmented(u,listOf("Exams","Weekly plan"),planTab){i->prefs.edit().putInt("focus_plan_tab",i).apply();plan(i)})
        body.addView(slots);plan(planTab)
        return u.scroll(body)
    }
    /** Explicit audio controls, scoped to the visible Focus tab. */
    private fun addAmbience(a:MainActivity,u:UiKit,col:LinearLayout) {
        val prefs=FocusStore.get(a).prefs
        val titles=listOf("Soft rain","Pink noise","Brown noise")
        val descriptions=listOf("Light rainfall texture","Balanced, airy noise","Deeper, gentle rumble")
        val assets=intArrayOf(R.raw.quiet_rain,R.raw.pink_noise,R.raw.brown_noise)
        var selected=prefs.getInt("focus_sound",0).coerceIn(0,titles.lastIndex)
        val level=prefs.getInt("focus_sound_volume",FocusAudioGate.DEFAULT_VOLUME).coerceIn(0,100)
        val volumeDraft=FocusVolumeDraft(level)
        fun saveVolume(changed:Int?){if(changed!=null)prefs.edit().putInt("focus_sound_volume",changed).apply()}
        val room=FocusAudioRoom(a).apply{orientation=LinearLayout.VERTICAL
            u.material(this,u.surface,u.skinRound,u.line,specular=.66f,grain=.44f);u.pad(this,15,14)}
        val play=u.action("Play soft rain",false){}
        val status=u.text("",13,u.muted).apply{accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE}
        fun update(phase:FocusAudioGate.Phase){
            val title=titles[selected].lowercase(Locale.ROOT)
            play.text=when(phase){
                FocusAudioGate.Phase.IDLE->"Play $title"
                FocusAudioGate.Phase.PREPARING->"Cancel loading"
                FocusAudioGate.Phase.PLAYING->"Stop $title"
            }
            status.text=when(phase){
                FocusAudioGate.Phase.IDLE->descriptions[selected]+" · Not playing"
                FocusAudioGate.Phase.PREPARING->"Opening "+title+"…"
                FocusAudioGate.Phase.PLAYING->descriptions[selected]+" · Playing"
            }
        }
        val sound=FocusAudioPlayer(room,::update,{saveVolume(volumeDraft.finishTouch())}){notice(a,it)}
        sound.volume(level);update(sound.phase)
        play.setOnClickListener{if(sound.phase==FocusAudioGate.Phase.IDLE)sound.play(assets[selected])else sound.stop()}

        u.gap(col,11)
        val heading=u.horizontal();val txt=u.column()
        txt.addView(u.text("Focus sounds",17,u.ink,700));u.gap(txt,4)
        txt.addView(u.text("Offline ambience • no autoplay",13,u.muted));heading.addView(txt,LinearLayout.LayoutParams(0,H,1f))
        val symbol=u.text("≋",23,u.deep,700).apply{
            gravity=Gravity.CENTER;background=u.box(u.peach,14)
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        heading.addView(symbol,LinearLayout.LayoutParams(u.dp(42),u.dp(42)))
        room.addView(heading);u.gap(room,8)
        room.addView(segmented(u,listOf("Rain","Pink noise","Brown noise"),selected){i->
            if(i!=selected){
                selected=i;sound.stop();update(sound.phase)
                prefs.edit().putInt("focus_sound",i).apply()
            }
        });u.gap(room,6);room.addView(status);u.gap(room,7)
        val volumeLabel=u.text("Sound volume · $level%",14,u.ink,600)
        room.addView(volumeLabel)
        val volume=SeekBar(a).apply{
            max=100;progress=level;minimumHeight=u.dp(48);contentDescription="Focus sound volume"
            progressTintList=android.content.res.ColorStateList.valueOf(u.accent)
            thumbTintList=android.content.res.ColorStateList.valueOf(u.accent)
        }
        volume.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onProgressChanged(bar:SeekBar,value:Int,fromUser:Boolean){
                volumeLabel.text="Sound volume · $value%"
                sound.volume(value)
                if(fromUser)saveVolume(volumeDraft.change(value))
            }
            override fun onStartTrackingTouch(bar:SeekBar){volumeDraft.beginTouch()}
            override fun onStopTrackingTouch(bar:SeekBar){saveVolume(volumeDraft.finishTouch(bar.progress))}
        })
        room.addView(volume);room.addView(play);u.gap(room,5)
        room.addView(u.text("Play after starting your timer. Sound stops if this page is rebuilt, hidden, or the app loses focus.",13,u.muted))
        col.addView(room)
    }
    private fun addPlanner(a:MainActivity,u:UiKit,body:LinearLayout,idle:Boolean){
        val now=LocalDate.now();val plans=SessionStore.plans(a)
        u.gap(body,9)
        val blank=panel(u)
        blank.addView(u.text("Exam countdown",19,u.ink,700).apply{if(u.style!="orbit")typeface=u.displayFace()})
        u.gap(blank,5);blank.addView(u.text(if(plans.isEmpty())"Put your next exam on the horizon." else "Choose a subject and start its study block.",14,u.muted))
        if(plans.isEmpty()){
            if(u.style!="orbit"){u.gap(blank,5);blank.addView(u.art(90))}
            u.gap(blank,8);blank.addView(u.text("Set the date and a target work block. Your days remaining update automatically.",15,u.ink))
        }
        plans.forEach{p->
            val days=ChronoUnit.DAYS.between(now,p.day)
            val whenText=when{days==0L->"Today";days==1L->"Tomorrow";days>1->"$days days left";else->"Past exam"}
            u.gap(blank,10)
            val row=u.horizontal();u.pad(row,9,9);u.ripple(row,u.paper,16)
            val badge=u.column().apply{gravity=Gravity.CENTER;u.material(this,if(days in 0..7)u.peach else u.lavender,13,specular=.75f,grain=.48f);u.pad(this,6,9)}
            badge.addView(u.text(if(days>=0)days.toString() else "—",24,u.deep,750).apply{gravity=Gravity.CENTER;textAlignment=View.TEXT_ALIGNMENT_CENTER})
            badge.addView(u.text(if(days<0)"past" else if(days==1L)"day" else "days",11,u.deep,550).apply{gravity=Gravity.CENTER;textAlignment=View.TEXT_ALIGNMENT_CENTER})
            row.addView(badge,LinearLayout.LayoutParams(u.dp(74),H))
            val labels=u.column();u.pad(labels,11,4);labels.addView(u.text(p.subject,17,u.ink,650));u.gap(labels,5)
            labels.addView(u.text("$whenText · ${dateLabel(p.day)}\n${p.goalMinutes} min per block",13,u.muted))
            row.addView(labels,LinearLayout.LayoutParams(0,H,1f))
            val arrow=u.text("›",24,u.accent,700);row.addView(arrow)
            row.contentDescription="${p.subject}, $whenText, ${dateLabel(p.day)}, ${p.goalMinutes} minute study block"
            row.isFocusable=true;row.setOnClickListener{
                u.tactile(row)
                val options=if(idle)arrayOf("Start ${p.goalMinutes}-minute block","Delete plan")else arrayOf("Delete plan")
                AlertDialog.Builder(a).setTitle(p.subject).setItems(options){_,i->
                    if(idle&&i==0){attempt(a){SessionStore.start(a,"Countdown",p.subject,p.goalMinutes);a.navigate("focus")}}
                    else AlertDialog.Builder(a).setTitle("Delete this exam plan?").setMessage("Your session history will stay.")
                        .setNegativeButton("Cancel",null).setPositiveButton("Delete"){_,_->attempt(a){SessionStore.removePlan(a,p.id);a.refresh()}}.show()
                }.setNegativeButton("Close",null).show()
            };blank.addView(row)
        }
        body.addView(blank);u.gap(body,8);body.addView(u.action("Add exam plan",false){
            val form=u.column();form.setBackgroundColor(u.paper);u.pad(form,20,12)
            var due=now.plusDays(7)
            val subject=field(u,"Exam or subject");val goal=field(u,"Study block minutes",true,"25")
            val choose=u.action("Exam date · ${dateLabel(due)}",false){}
            choose.setOnClickListener{DatePickerDialog(a,{_,y,m,d->due=LocalDate.of(y,m+1,d);choose.text="Exam date · ${dateLabel(due)}"},due.year,due.monthValue-1,due.dayOfMonth).show()}
            for((label,v) in listOf("Exam or subject" to subject,"Target date" to choose,"Study block length (1–180 minutes)" to goal)){
                form.addView(u.text(label,15,u.ink,600));u.gap(form,4);form.addView(v);u.gap(form,8)
            }
            val dialog=AlertDialog.Builder(a).setTitle("New exam plan").setView(u.scroll(form)).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create()
            dialog.setOnShowListener{dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                val n=goal.text.toString().toIntOrNull()
                when{subject.text.isBlank()->subject.error="Add an exam or subject";n==null||n !in 1..180->goal.error="Enter 1–180";else->attempt(a){SessionStore.addPlan(a,subject.text.toString(),due,n);dialog.dismiss();a.refresh()}}
            }};dialog.show()
        })
    }
    private fun addTimetable(a:MainActivity,u:UiKit,body:LinearLayout,idle:Boolean) {
        val days=(1..7).map{java.time.DayOfWeek.of(it).getDisplayName(java.time.format.TextStyle.FULL,Locale.getDefault())}.toTypedArray()
        fun time(minute:Int)=java.time.LocalTime.of(minute/60,minute%60).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
        var selected=LocalDate.now().dayOfWeek.value
        val all=SessionStore.timetable(a)
        u.gap(body,10)
        val plan=panel(u);body.addView(plan)
        plan.addView(u.text("Your week",19,u.ink,700).apply{if(u.style!="orbit")typeface=u.displayFace()});u.gap(plan,6)
        plan.addView(u.text("Local time slots you start yourself. No alarms.",14,u.muted));u.gap(plan,8)
        val dayRow=u.horizontal();val tiles=mutableListOf<TextView>()
        val blocks=u.column()
        fun draw(){
            for((idx,t)in tiles.withIndex()){
                val sel=idx+1==selected;t.isSelected=sel
                t.setTextColor(if(sel)u.skinActionInk else u.ink);u.ripple(t,if(sel)u.skinAction else Color.TRANSPARENT,(u.skinRound-3).coerceAtLeast(5))
            }
            blocks.removeAllViews();u.gap(blocks,11)
            blocks.addView(u.text(days[selected-1],15,u.ink,700));u.gap(blocks,7)
            val list=all.filter{it.weekday==selected}
            if(list.isEmpty())blocks.addView(u.text("Nothing scheduled. Keep a free day or add a block.",14,u.muted))
            else list.forEach{p->
                val row=u.horizontal();u.pad(row,8,10);u.ripple(row,u.paper,14)
                val lead=u.column().apply{gravity=Gravity.CENTER;u.pad(this,4,0,8,0)}
                lead.addView(u.text(time(p.atMinute),14,u.accent,700));u.gap(lead,4);lead.addView(u.text("${p.length} min",12,u.muted))
                row.addView(lead,LinearLayout.LayoutParams(H,H))
                val bar=View(a);bar.background=u.box(u.peach,4);row.addView(bar,LinearLayout.LayoutParams(u.dp(4),u.dp(44)))
                val title=u.text(p.subject,17,u.ink,650);u.pad(title,10,4);row.addView(title,LinearLayout.LayoutParams(0,H,1f))
                val arrow=u.text("›",24,u.accent,600);row.addView(arrow)
                row.isFocusable=true;row.contentDescription="${days[p.weekday-1]}, ${time(p.atMinute)}, ${p.subject}, ${p.length} minutes"
                row.setOnClickListener{
                    val actions=if(idle)arrayOf("Start block now","Delete weekly slot")else arrayOf("Delete weekly slot")
                    AlertDialog.Builder(a).setTitle(p.subject).setItems(actions){_,idx->
                        if(idle&&idx==0)attempt(a){SessionStore.start(a,"Countdown",p.subject,p.length);a.navigate("focus")}
                        else AlertDialog.Builder(a).setTitle("Delete this weekly slot?").setNegativeButton("Cancel",null).setPositiveButton("Delete"){_,_->attempt(a){SessionStore.removeBlock(a,p.id);a.refresh()}}.show()
                    }.setNegativeButton("Close",null).show()
                };blocks.addView(row);u.gap(blocks,5)
            }
        }
        for(i in 1..7){
            val count=all.count{it.weekday==i}
            val label=days[i-1].take(1)
            val tile=u.text("$label\n$count",13,u.ink,650).apply{
                gravity=Gravity.CENTER;textAlignment=View.TEXT_ALIGNMENT_CENTER;minimumHeight=u.dp(52);u.pad(this,1,5)
                isFocusable=true;contentDescription="${days[i-1]}, $count scheduled blocks"
                setOnClickListener{u.tactile(this);selected=i;draw()}
            }
            dayRow.addView(tile,LinearLayout.LayoutParams(0,H,1f));tiles.add(tile)
        }
        plan.addView(dayRow);plan.addView(blocks);draw()
        u.gap(body,8);body.addView(u.action("Add weekly slot",false){
            var day=selected;var minute=16*60
            val form=u.column();form.setBackgroundColor(u.paper);u.pad(form,20,12)
            val subject=field(u,"Subject");val length=field(u,"Work minutes",true,"25")
            val date=u.action("Day · ${days[day-1]}",false){};val start=u.action("Start · ${time(minute)}",false){}
            date.setOnClickListener{AlertDialog.Builder(a).setTitle("Repeat every").setSingleChoiceItems(days,day-1){dialog,idx->day=idx+1;date.text="Day · ${days[idx]}";dialog.dismiss()}.setNegativeButton("Cancel",null).show()}
            start.setOnClickListener{android.app.TimePickerDialog(a,{_,h,m->minute=h*60+m;start.text="Start · ${time(minute)}"},minute/60,minute%60,android.text.format.DateFormat.is24HourFormat(a)).show()}
            for((label,v) in listOf("Subject" to subject,"Repeats on" to date,"Local start time" to start,"Minutes (1–180)" to length)){
                form.addView(u.text(label,15,u.ink,600));u.gap(form,4);form.addView(v);u.gap(form,8)
            }
            val dlg=AlertDialog.Builder(a).setTitle("Weekly study slot").setView(u.scroll(form)).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create()
            dlg.setOnShowListener{dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                val n=length.text.toString().toIntOrNull()
                when{subject.text.isBlank()->subject.error="Add a subject";n==null||n !in 1..180->length.error="Enter 1–180";else->attempt(a){SessionStore.addBlock(a,subject.text.toString(),day,minute,n);dlg.dismiss();a.refresh()}}
            }};dlg.show()
        })
    }
    fun insights(a:MainActivity):View {
        val u=a.ui;val body=u.body();val now=LocalDate.now()
        u.gap(body,5);body.addView(u.heading("Your rhythm"))
        u.gap(body,4);body.addView(u.text("Every logged minute, in view.",15,u.muted))
        val daily=SessionStore.lastWeek(a,now);val journal=SessionStore.entries(a,12)
        val total=daily.values.sum();val high=(daily.values.maxOrNull()?:0).coerceAtLeast(1)
        u.gap(body,11)
        val hero=panel(u)
        hero.addView(u.tag("LAST 7 DAYS",u.accent));u.gap(hero,5)
        hero.addView(u.text(amount(total),40,u.ink,740).apply{letterSpacing=-.045f;if(u.style!="orbit")typeface=u.displayFace()})
        hero.addView(u.text("Logged work timer • by finish date",13,u.muted))
        u.gap(hero,11)
        val graph=u.horizontal();graph.gravity=Gravity.BOTTOM
        val dateFmt=DateTimeFormatter.ofPattern("EEE",Locale.getDefault())
        var chosen=now;val labels=mutableListOf<Pair<LocalDate,TextView>>()
        val marks=mutableListOf<Pair<LocalDate,View>>()
        val dayRead=u.text("",15,u.ink,650)
        fun select(day:LocalDate){
            chosen=day
            dayRead.text="${if(day==now)"Today"else dateLabel(day)}  ·  ${amount(daily[day]?:0L)}"
            for((d,v) in labels){v.isSelected=d==chosen;v.setTextColor(if(d==chosen)u.accent else u.muted)}
            for((d,v) in marks){v.background=u.box(if(d==chosen)u.accent else u.lavender,if(u.style in setOf("after","signal"))2 else 7)}
        }
        for((day,ms)in daily){
            val col=u.column().apply{gravity=Gravity.CENTER_HORIZONTAL;u.pad(this,2,3);isFocusable=true
                contentDescription="${dateLabel(day)}, ${amount(ms)} logged work timer";u.ripple(this,Color.TRANSPARENT,12)
                setOnClickListener{u.tactile(this);select(day)}
            }
            val track=FrameLayout(a);track.background=u.box(u.soft,if(u.style in setOf("after","signal"))2 else 9)
            val mark=View(a);val height=if(ms==0L)2 else (93.0*ms/high).toInt().coerceAtLeast(3)
            track.addView(mark,FrameLayout.LayoutParams(W,u.dp(height),Gravity.BOTTOM))
            col.addView(track,LinearLayout.LayoutParams(W,u.dp(99)));marks.add(day to mark)
            val label=u.text(if(day==now)"Now" else day.format(dateFmt).take(2),12,u.muted,650).apply{
                gravity=Gravity.CENTER;textAlignment=View.TEXT_ALIGNMENT_CENTER
            };u.gap(col,5);col.addView(label);labels.add(day to label)
            graph.addView(col,LinearLayout.LayoutParams(0,H,1f))
        }
        hero.addView(graph);u.gap(hero,5)
        hero.addView(dayRead);u.gap(hero,5);hero.addView(u.text("Tap a day for its total. Empty bars = no work logged.",12,u.muted));select(now)
        body.addView(hero)
        val streak=SessionStore.streak(a,now)
        u.gap(body,8)
        u.lineItem(body,"$streak-day study streak","One minute per day. Today counts until midnight. Up to 365 days.")
        u.section(body,"Study by subject")
        val summary=u.column()
        fun breakdown(i:Int){
            val from=when(i){0->now;1->now.minusDays(6);else->now.withDayOfMonth(1)}
            summary.removeAllViews()
            val rows=SessionStore.subjects(a,from,now)
            u.gap(summary,8);summary.addView(u.text(if(rows.isEmpty())"No sessions in this period." else "Top subjects · by finish date",13,u.muted))
            val peak=rows.firstOrNull()?.second?.coerceAtLeast(1L)?:1L
            for((subject,time) in rows){
                u.gap(summary,9);summary.addView(u.text("$subject   ·   ${amount(time)}",15,u.ink,630))
                val track=FrameLayout(a);track.background=u.box(u.soft,4)
                val bar=android.graphics.drawable.ClipDrawable(u.box(u.accent,4),Gravity.START,android.graphics.drawable.ClipDrawable.HORIZONTAL)
                bar.level=(time*10000L/peak).toInt()
                track.addView(View(a).apply{background=bar},FrameLayout.LayoutParams(W,u.dp(6)))
                u.gap(summary,4);summary.addView(track)
            }
        }
        body.addView(segmented(u,listOf("Today","7 days","Month"),1){breakdown(it)})
        body.addView(summary);breakdown(1)
        val activeDays=daily.values.count{it>0L};val interv=FocusStore.get(a).interventionCountToday()
        u.gap(body,9)
        val milestones=u.horizontal()
        val meter=panel(u);u.material(meter,u.lime,u.skinRound,specular=.78f,grain=.47f);meter.addView(u.text("$activeDays / 7",26,u.deep,750))
        meter.addView(u.text("Days with logged work",13,u.deep,550))
        val stops=panel(u);u.material(stops,u.peach,u.skinRound,specular=.75f,grain=.43f);stops.addView(u.text("$interv",26,u.deep,750))
        stops.addView(u.text("Interventions today",13,u.deep,550))
        milestones.addView(meter,LinearLayout.LayoutParams(0,H,1f));milestones.addView(stops,LinearLayout.LayoutParams(0,H,1f).apply{marginStart=u.dp(8)})
        body.addView(milestones)
        u.gap(body,10)
        val reward=panel(u)
        val message=when{activeDays==7->"A full week logged!";total>=3600000L->"One hour or more logged.";total>0L->"Your first steps this week.";else->when(u.style){"paper"->"Ready for take-off?";"koi"->"Begin with one calm minute."; "signal"->"Start a focus signal."; "after"->"Your next study block awaits."; "pop"->"Make today count!";else->"Your first orbit starts here."}}
        if(u.style!="orbit"){reward.addView(u.art(if(total>0L)88 else 100));u.gap(reward,7)}
        reward.addView(u.text(message,19,u.ink,700).apply{if(u.style!="orbit")typeface=u.displayFace()});u.gap(reward,5)
        reward.addView(u.text(if(total>0L)"Local timer milestones, not a measure of learning."else"Complete a short focus block and its real time appears on the chart.",14,u.muted))
        if(total==0L){u.gap(reward,8);reward.addView(u.action("Start a focus block",false){a.navigate("focus")})}
        body.addView(reward)
        u.gap(body,9)
        body.addView(buttonRow(u,u.action("History",false){history(a)},u.action("Badges",false){a.badges(daily,FocusStore.get(a).rules())}))
        u.section(body,"Recent sessions")
        if(journal.isEmpty()){u.gap(body,9);body.addView(u.text("No finished sessions yet. Start a session in Focus; it appears here when it ends.",15,u.muted))}
        val tf=DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        for(e in journal){val tm=Instant.ofEpochMilli(e.end).atZone(ZoneId.systemDefault())
            u.lineItem(body,e.subject,"${e.day} · ${tm.format(tf)} · ${e.mode} · ${amount(e.study)} work · ${e.result}")
        }
        u.section(body,"Distraction pauses")
        val counts=FocusStore.get(a).interventionHistory()
        val values=daily.keys.map{(counts[it]?:0).toLong()}
        body.addView(WeekSparks(a,values,u.accent,u.soft).apply{
            contentDescription=daily.keys.zip(values).joinToString{(day,count)->"$day, $count"}
        },LinearLayout.LayoutParams(W,u.dp(54)))
        body.addView(u.text("${values.sum()} interventions in 7 days · oldest to newest",14,u.muted))
        u.section(body,"App usage today")
        val usageBody=u.column();body.addView(usageBody)
        u.gap(usageBody,8)
        usageBody.addView(u.text("From Android’s usage history. This is separate from study time and isn’t stored or exported.",14,u.muted))
        u.gap(usageBody,8)
        val loading=u.text("Reading Android’s local usage records…",15,u.muted);usageBody.addView(loading)
        val scroll=u.scroll(body)
        // Only query after this screen is actually attached. No repeating query, no observer.
        fun requestUsage(){
            Thread({
                val result=runCatching { UsageReader.today(a.applicationContext) }
                val rows=result.getOrNull()?.entries?.filter{it.value>0}?.sortedByDescending{it.value}?.take(8)?.map{entry->
                    val pm=a.packageManager
                    val label=runCatching{pm.getApplicationLabel(pm.getApplicationInfo(entry.key,0)).toString()}.getOrDefault(entry.key)
                    Triple(label,entry.key,entry.value)
                }
                a.runOnUiThread{
                    if(!scroll.isAttachedToWindow||a.isFinishing||a.isDestroyed)return@runOnUiThread
                    loading.text=when{
                        result.isFailure->"Android usage records are unavailable right now."
                        rows==null->"No Android usage data available. Usage Access is optional."
                        rows.isEmpty()->"No recorded foreground use is available for today."
                        else->"Top ${rows.size} by observed foreground time"
                    }
                    if(rows==null){
                        u.gap(usageBody,6);usageBody.addView(u.action("Open Usage Access settings",false){
                            try {a.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))}catch(e:RuntimeException){notice(a,"Open Usage Access from Android Settings.")}
                        })
                    }else rows.forEach{(label,_,ms)->u.lineItem(usageBody,label,amount(ms))}
                }
            },"focus-usage-read").start()
        }
        scroll.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v:View){v.removeOnAttachStateChangeListener(this);requestUsage()}
            override fun onViewDetachedFromWindow(v:View){}
        })
        u.section(body,"Your records")
        u.gap(body,8);body.addView(u.text("Finished timer records are kept for up to 365 days. Exam plans and weekly slots stay until deleted. Export includes all three; choose a location you trust.",14,u.muted))
        u.gap(body,9);body.addView(u.action("Export study records",false){
            val intent=Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                .putExtra(Intent.EXTRA_TITLE,"Study-Focus-${LocalDate.now()}.json")
            try{a.startActivityForResult(intent,EXPORT_REQUEST)}catch(e:RuntimeException){notice(a,"No document picker is available. Nothing was exported.")}
        })
        u.gap(body,6);body.addView(u.action("Delete saved sessions",false){
            AlertDialog.Builder(a).setTitle("Delete saved sessions?").setMessage("This removes your finished timer history. Exam plans, weekly slots, rules, and any running session stay. This can’t be undone.")
                .setNegativeButton("Cancel",null).setPositiveButton("Delete history"){_,_->attempt(a){SessionStore.clearHistory(a);a.refresh()}}.show()
        })
        return scroll
    }
    fun finishExport(a:MainActivity,requestCode:Int,resultCode:Int,data:Intent?):Boolean {
        if(requestCode!=EXPORT_REQUEST)return false
        val uri=data?.data
        if(resultCode!=Activity.RESULT_OK||uri==null)return true
        if(uri.scheme!="content"){notice(a,"Choose a file via Android’s document picker.");return true}
        val ctx=a.applicationContext
        Thread({
            val ok=runCatching{
                val bytes=SessionStore.exportJson(ctx).toByteArray(Charsets.UTF_8)
                val stream=ctx.contentResolver.openOutputStream(uri,"wt")?:error("No output stream")
                stream.use{it.write(bytes);it.flush()}
            }.isSuccess
            Handler(Looper.getMainLooper()).post{Toast.makeText(ctx,if(ok)"Study records exported." else "Export failed. Choose another location and try again.",Toast.LENGTH_LONG).show()}
        },"focus-record-export").start()
        return true
    }
}
