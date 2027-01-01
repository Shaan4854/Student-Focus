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
    private val committedStarts=java.util.WeakHashMap<MainActivity,String>()

    internal fun saveLaunchDraft(a:MainActivity,p:StudyLaunchPlan){
        FocusStore.get(a).prefs.edit()
            .putString("draft_mode",p.mode).putString("draft_subject",p.subject)
            .putInt("draft_work",p.work).putInt("draft_rest",p.rest).putInt("draft_rounds",p.rounds)
            .apply()
    }

    /** Only a successful ledger start triggers the next presentation. The store records the
     * exact configuration after commit; no duplicate session or success-only animation on failure. */
    internal fun startConfigured(a:MainActivity,p:StudyLaunchPlan):Boolean{
        return try {
            if(!SessionStore.start(a,p.mode,p.subject,p.work,p.rest,p.rounds)){
                notice(a,"A session is already running. Open the current timer.");false
            }else{
                runCatching{saveLaunchDraft(a,p)}
                runCatching{SessionStore.snapshot(a)?.id}.getOrNull()?.let{committedStarts[a]=it}
                true
            }
        }catch(e:RuntimeException){
            notice(a,"Couldn’t start this session. Review the current timer.");false
        }
    }

    internal fun chooseSubject(a:MainActivity,current:String,chosen:(String)->Unit){
        val u=a.ui
        val form=u.column();form.setBackgroundColor(u.paper);u.pad(form,20,12)
        val edit=field(u,"Subject or task",false,current)
        form.addView(edit);u.gap(form,7)
        val local=(runCatching{SessionStore.plans(a).map{it.subject}+SessionStore.timetable(a).map{it.subject}}.getOrDefault(emptyList())+
            listOfNotNull(StudyLaunchPlan.lastStarted(FocusStore.get(a).prefs.all)?.subject,"Independent study"))
            .filter{it.isNotBlank()}.distinct().take(6)
        if(local.isNotEmpty()){
            form.addView(u.text("From your study plans",13,u.muted))
            local.forEach{label->form.addView(u.action(label,false){edit.setText(label)});u.gap(form,4)}
        }
        AlertDialog.Builder(a).setTitle("What are you studying?").setView(u.scroll(form)).setNegativeButton("Cancel",null)
            .setPositiveButton("Apply"){_,_->chosen(edit.text.toString().trim().ifEmpty{"Independent study"})}.show()
    }

    private fun receipt(a:MainActivity,id:String){
        a.refreshTop()
        val e=runCatching{SessionStore.entryById(a,id)}.getOrNull()?:return
        val u=a.ui;val body=u.body();body.setBackgroundColor(u.paper)
        u.gap(body,7);body.addView(u.tag(e.mode.uppercase(Locale.ROOT)+"  /  "+e.result.uppercase(Locale.ROOT),u.accent))
        u.gap(body,7);body.addView(u.heading(e.subject))
        u.gap(body,5)
        val saved=u.text(clock(e.study,true),38,u.ink,720,true)
        body.addView(saved)
        body.addView(u.text("Work time saved on this device. Breaks and pauses excluded.",14,u.muted))
        val art=if(u.style=="orbit")OrbitSeed(a,u.motion).apply{importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;pose=2} else u.art(74)
        body.addView(art,LinearLayout.LayoutParams(W,u.dp(74)))
        val prefs=FocusStore.get(a).prefs
        val repeat=StudyLaunchPlan.lastStarted(prefs.all)?.takeIf{prefs.getString("last_started_id",null)==id && it.mode==e.mode && it.subject==e.subject}
        val d=AlertDialog.Builder(a).setTitle(if(e.result=="Completed")"Session complete" else "Session saved")
            .setView(u.scroll(body)).setPositiveButton("Done",null).create()
        repeat?.let{p->
            body.addView(u.action("Repeat · ${p.configurationLabel()}",false){
                if(startConfigured(a,p)){d.dismiss();a.refreshTop()}
            })
        }
        body.addView(u.action("View insights",false){d.dismiss();a.navigate("insights")})
        d.setOnShowListener{u.motion.accent(art,MotionReason.COMPLETE)}
        d.show()
    }

    private fun timerIntent(a:MainActivity,id:String,sequence:Long):FocusSnapshot?{
        val current=runCatching{SessionStore.snapshot(a)}.getOrNull()
        if(current!=null && FocusTimerIntent.matchesId(id,sequence,current.id,current.sequence))return current
        a.refreshTop()
        notice(a,"The timer changed. Review it before continuing.")
        return null
    }
    private fun confirmStop(a:MainActivity,pausing:Boolean,id:String,sequence:Long,commit:()->Unit){
        val prefs=FocusStore.get(a).prefs
        val current=timerIntent(a,id,sequence)?:return
        // Preserve immediate, voluntary release even in Strict focus.
        val strictWork=prefs.getBoolean(StrictFocus.PREF,false) && !current.paused && !current.phase.rest
        val reflect=prefs.getBoolean("reflect",false)||strictWork
        fun safeCommit(){if(timerIntent(a,id,sequence)!=null)commit()}
        if(pausing&&!reflect){safeCommit();return}
        val action=if(pausing)"Pause" else "End & save"
        val immediate=if(reflect){if(pausing)"Pause now" else "Save now"}else null
        var timer:android.os.CountDownTimer?=null
        val d=a.confirmForegroundChoice("$action?",
            if(pausing)"Focus-only rules switch off while paused." else "Only elapsed work time will be saved.",
            "Keep going",action,immediate,closed={timer?.cancel()}){safeCommit()}?:return
        if(!reflect)return
        val proceed=d.getButton(AlertDialog.BUTTON_POSITIVE)
        proceed.isEnabled=false
        timer=object:android.os.CountDownTimer(10000,1000){
            override fun onTick(ms:Long){proceed.text="Wait ${(ms+999)/1000}s"}
            override fun onFinish(){proceed.text=action;proceed.isEnabled=true}
        }
        timer.start()
    }

    /** At 200% or on narrow phones, stack rather than squeeze the critical controls. */
    private fun focusActions(u:UiKit,vararg actions:View):LinearLayout{
        val cfg=u.ctx.resources.configuration
        if(cfg.fontScale<=1.35f&&cfg.screenWidthDp>=340)return buttonRow(u,*actions)
        return u.column().apply{actions.forEachIndexed{i,v->if(i>0)u.gap(this,5);addView(v,LinearLayout.LayoutParams(W,H))}}
    }

    /** A stored study day belongs to the ledger, not necessarily to the zone in
     * which this row is read. Format the instant as one unit and label its offset
     * (including DST folds); never infer the unknown original time zone. */
    private class SessionFinishLabel(c:Context){
        private val tz=java.util.TimeZone.getDefault()
        private val zone=tz.toZoneId()
        private val time=android.text.format.DateFormat.getTimeFormat(c).apply{timeZone=tz}
        fun format(e:FocusEntry):String {
            val local=Instant.ofEpochMilli(e.end).atZone(zone)
            val day=local.toLocalDate().toString()
            val offset=local.offset.id.let{if(it=="Z")"UTC" else "UTC$it"}
            val studyDay=when {
                day==e.day -> ""
                SessionStore.storedDay(e.day)==null -> " · Study day unavailable"
                else -> " · Study day ${e.day}"
            }
            return "$day · ${time.format(java.util.Date(e.end))} $offset$studyDay"
        }
    }

    private fun history(a:MainActivity){
        val u=a.ui;val body=u.body();body.setBackgroundColor(u.paper)
        val scroll=u.scroll(body)
        val subject=field(u,"Exact subject (optional)").apply{
            // Keep the full optional accessibility label. On a narrow large-text
            // viewport the one-line hint would otherwise clip before '(optional)'.
            if(resources.configuration.fontScale>1.35f&&resources.configuration.screenWidthDp<360)
                hint="Exact subject"
        }
        val periods=arrayOf("All saved records","Last 7 days","This month")
        val modeNames=arrayOf("Any mode","Countdown","Pomodoro","Stopwatch")
        var pickedPeriod=0
        var pickedMode=0
        var appliedSubject:String?=null
        var appliedMode:String?=null
        var appliedFrom:LocalDate?=null
        var appliedThrough:LocalDate?=null
        val period=u.action(periods[0],false){}
        val mode=u.action(modeNames[0],false){}
        period.setOnClickListener{AlertDialog.Builder(a).setTitle("History period").setSingleChoiceItems(periods,pickedPeriod){d,i->
            pickedPeriod=i;period.text=periods[i];d.dismiss()
        }.setNegativeButton("Cancel",null).show()}
        mode.setOnClickListener{AlertDialog.Builder(a).setTitle("Timer mode").setSingleChoiceItems(modeNames,pickedMode){d,i->
            pickedMode=i;mode.text=modeNames[i];d.dismiss()
        }.setNegativeButton("Cancel",null).show()}
        body.addView(subject);u.gap(body,5);body.addView(focusActions(u,period,mode))
        val list=u.column()
        val newer=u.action("Newer",false){}
        val older=u.action("Older",false){}
        var pageIndex=0
        val label=u.tag("PAGE 1")
        fun page(number:Int){
            val safeNumber=number.coerceIn(0,Int.MAX_VALUE/12-1)
            val rows=runCatching{SessionStore.filteredEntries(a,appliedSubject,appliedMode,appliedFrom,appliedThrough,13,safeNumber*12)}.getOrNull()
            list.removeAllViews()
            label.text="PAGE ${safeNumber+1} · "+if(appliedFrom!=null)"FILTERED PERIOD" else "SAVED RECORDS"
            if(rows==null){
                list.addView(u.text("History is unavailable. Keep your records and try again.",14,u.muted))
                newer.isEnabled=false;older.isEnabled=false;return
            }
            if(rows.isEmpty())list.addView(u.text("No saved sessions match these filters.",14,u.muted))
            val finish=SessionFinishLabel(a)
            for(e in rows.take(12)){
                u.lineItem(list,e.subject,"${finish.format(e)} · ${e.mode}\n${clock(e.study,true)} work · ${e.result}"+if(e.clockChanged)" · device time changed" else "")
            }
            pageIndex=safeNumber
            newer.isEnabled=pageIndex>0
            older.isEnabled=rows.size>12&&pageIndex<Int.MAX_VALUE/12-1
        }
        newer.setOnClickListener{page(pageIndex-1)}
        older.setOnClickListener{page(pageIndex+1)}
        body.addView(u.action("Apply filters",false){
            appliedSubject=subject.text.toString().trim().takeIf{it.isNotEmpty()}
            appliedMode=modeNames[pickedMode].takeIf{pickedMode!=0}
            val today=LocalDate.now()
            appliedFrom=when(pickedPeriod){1->today.minusDays(6);2->today.withDayOfMonth(1);else->null}
            appliedThrough=if(pickedPeriod==0)null else today
            page(0)
        })
        val protectionRetention=runCatching{FocusStore.get(a).retentionDeferred()}.getOrNull()
        if(SessionStore.retentionDeferred(a)||protectionRetention==true)body.addView(u.text("Automatic expiry is deferred while device time is uncertain. Export or delete records yourself.",13,u.muted))
        if(protectionRetention==null)body.addView(u.text("Intervention retention status unavailable. Study records are separate.",13,u.muted))
        u.gap(body,6);body.addView(label);body.addView(list);body.addView(focusActions(u,newer,older))
        page(0)
        AlertDialog.Builder(a).setTitle("Study history").setView(scroll).setPositiveButton("Close",null).show()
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
        private var motionTarget=0f
        fun progress(f:Float,animated:Boolean=false) {
            val to=f.coerceIn(0f,1f)
            motionTarget=to
            animation?.cancel();animation=null
            if(kotlin.math.abs(to-shown)<.000005f){shown=to;invalidate();return}
            if(animated&&u.motion.profile().animate&&isAttachedToWindow&&isShown){
                animation=android.animation.ValueAnimator.ofFloat(shown,to).apply{
                    duration=MotionPolicy.duration(MotionKind.SELECTION,u.motion.profile());interpolator=android.view.animation.DecelerateInterpolator()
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
            if(m!=selected){selected=m;u.haptic(this,android.view.HapticFeedbackConstants.CLOCK_TICK);change?.invoke(m)}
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
        fun suspendMotion(){animation?.cancel();animation=null;shown=motionTarget;invalidate()}
        override fun onWindowFocusChanged(hasWindowFocus:Boolean){super.onWindowFocusChanged(hasWindowFocus);if(!hasWindowFocus)suspendMotion()}
        override fun onDetachedFromWindow(){suspendMotion();super.onDetachedFromWindow()}
    }
    /** This visible clock runs at 1Hz only while attached and actually visible. */
    private class VisibleTicker(c:Context):LinearLayout(c) {
        var repaint:(()->Boolean)?=null
        var leaving:(()->Unit)?=null
        private var visibleNow=false
        private val pulse=object:Runnable {
            override fun run(){
                if(!isAttachedToWindow||!visibleNow||!isShown||!hasWindowFocus())return
                if(repaint?.invoke()==true)postDelayed(this,1000L-android.os.SystemClock.elapsedRealtime()%1000L)
            }
        }
        private fun reschedule(){removeCallbacks(pulse);if(isAttachedToWindow&&visibleNow&&isShown&&hasWindowFocus())post(pulse)}
        override fun onAttachedToWindow(){super.onAttachedToWindow();reschedule()}
        override fun onVisibilityAggregated(isVisible:Boolean){super.onVisibilityAggregated(isVisible);if(visibleNow&&!isVisible)leaving?.invoke();visibleNow=isVisible;reschedule()}
        override fun onWindowFocusChanged(hasWindowFocus:Boolean){super.onWindowFocusChanged(hasWindowFocus);if(!hasWindowFocus&&visibleNow)leaving?.invoke();reschedule()}
        override fun onDetachedFromWindow(){removeCallbacks(pulse);if(visibleNow)leaving?.invoke();visibleNow=false;super.onDetachedFromWindow()}
    }
    private fun segmented(u:UiKit, labels:List<String>, initial:Int, bindSelection:(((Int)->Unit)->Unit)?=null, choose:(Int)->Unit):LinearLayout{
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
        };paint()
        // Synchronizing a retained choice is presentation only: do not fire choose(), write
        // preferences, trigger haptics, or imitate an extra user tap.
        bindSelection?.invoke{index->if(index in labels.indices && selected!=index){selected=index;paint()}}
        return row
    }
    private fun panel(u:UiKit)=u.column().apply{u.material(this,u.surface,u.skinRound,u.line,specular=.66f,grain=.44f);u.pad(this,15,14)}
    private fun buttonRow(u:UiKit,vararg buttons:View):LinearLayout=u.horizontal().apply{
        buttons.forEachIndexed{i,v->addView(v,LinearLayout.LayoutParams(0,H,1f).apply{if(i>0)marginStart=u.dp(7)})}
    }
    fun focus(a:MainActivity):View {
        val u=a.ui;val body=u.body()
        val prefs=FocusStore.get(a).prefs
        val snap=runCatching{SessionStore.snapshot(a)}.getOrElse{
            body.addView(u.heading("Timer unavailable"))
            body.addView(u.text("Your timer’s state could not be read. Review the current state before starting or stopping.",15,u.muted))
            body.addView(u.action("Check timer"){a.refreshTop()})
            return u.scroll(body)
        }
        var draft=StudyLaunchPlan.draft(prefs.all)
        val minimal=snap!=null&&prefs.getBoolean("focus_minimal",false)
        val cfg=a.resources.configuration
        val largeText=cfg.fontScale>1.35f
        val compact=cfg.screenWidthDp<340 || largeText
        val manualOnly=minimal || compact
        val linear=u.style in setOf("signal","after","pop")
        val stepper=u.style in setOf("after","pop")
        val title=u.text(if(snap==null)"Focus time" else snap.subject,26,u.ink,750).apply{
            typeface=u.displayFace(if(u.style=="koi")400 else 750)
            if(android.os.Build.VERSION.SDK_INT>=28)isAccessibilityHeading=true
        }
        body.addView(title);u.gap(body,7)

        val dial=VisibleTicker(a).apply{orientation=LinearLayout.VERTICAL;u.material(this,u.skinHero,u.skinRound,specular=.82f,grain=.69f);u.pad(this,12,10)}
        val plate=u.tag("",u.skinHeroInk).apply{gravity=Gravity.CENTER;textAlignment=View.TEXT_ALIGNMENT_CENTER}
        dial.addView(plate)
        val gauge=FrameLayout(a)
        val gaugeHeight=if(snap!=null)168 else if(linear)154 else 182
        dial.addView(gauge,LinearLayout.LayoutParams(W,if(manualOnly)H else u.dp(gaugeHeight)))
        val ring=OrbitRing(a,u)
        if(!manualOnly)gauge.addView(ring,FrameLayout.LayoutParams(W,W))
        val readout=u.column().apply{gravity=Gravity.CENTER}
        val digitsInk=when(u.style){"after"->u.c("#FFD09C");"signal"->u.c("#D3FF8A");else->u.skinHeroInk}
        val digitsMuted=when(u.style){"after"->u.c("#FFE0C4");"signal"->u.c("#B2C9AE");else->u.skinHeroMuted}
        val numerals=u.text("",42,digitsInk,750).apply{
            gravity=Gravity.CENTER;textAlignment=View.TEXT_ALIGNMENT_CENTER;letterSpacing=-.04f;maxLines=1
            when(u.style){"koi"->typeface=Typeface.create("serif",Typeface.NORMAL);"signal","after"->typeface=Typeface.MONOSPACE;"pop"->typeface=Typeface.create("sans-serif-black",Typeface.BOLD)}
            setAutoSizeTextTypeUniformWithConfiguration(16,if(manualOnly)54 else 44,1,android.util.TypedValue.COMPLEX_UNIT_SP)
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        readout.addView(numerals,LinearLayout.LayoutParams(W,u.dp(if(largeText)92 else 64)))
        val desc=u.text("",14,digitsMuted,500).apply{gravity=Gravity.CENTER;textAlignment=View.TEXT_ALIGNMENT_CENTER}
        readout.addView(desc)
        gauge.addView(readout,FrameLayout.LayoutParams(if(manualOnly||linear)W else u.dp(if(snap!=null)178 else 146),H,Gravity.CENTER).apply{
            if(linear&&!manualOnly){bottomMargin=u.dp(14);marginStart=u.dp(14);marginEnd=u.dp(14)}
        })
        val hint=u.text("",13,u.skinHeroMuted).apply{gravity=Gravity.CENTER;textAlignment=View.TEXT_ALIGNMENT_CENTER}
        dial.addView(hint);dial.clipToPadding=false
        val progress=ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal).apply{
            max=1000;progressTintList=android.content.res.ColorStateList.valueOf(u.skinHeroAccent)
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        progress.visibility=if(manualOnly&&snap!=null)View.VISIBLE else View.GONE
        if(manualOnly&&snap!=null){u.gap(dial,5);dial.addView(progress,LinearLayout.LayoutParams(W,u.dp(7)))}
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

        val protection=u.action("Protection",false){a.showProtectionDiagnostics()}
        var statusRules:List<Rule>?=null
        var statusRevision=Long.MIN_VALUE
        fun showStatus(current:FocusSnapshot?,known:Boolean=true):Long?{
            val revision=prefs.getLong(FocusStore.RULES_REVISION,0L)
            if(statusRules==null||revision!=statusRevision){
                statusRules=runCatching{FocusStore.get(a).rules()}.getOrNull();statusRevision=revision
            }
            val status=ProtectionStatus.read(a,statusRules,current,focusKnown=known,rulesReadRevision=statusRevision)
            val label="Protection · "+status.headline
            if(protection.text!=label)protection.text=label
            protection.contentDescription="$label. ${status.detail}. Open diagnostics."
            return status.nextBoundaryMillis
        }
        if(snap!=null) {
            body.addView(dial);u.gap(body,7)
            val pause=u.action(if(snap.paused)"Resume session" else "Pause session"){
                if(snap.paused){
                    attempt(a){
                        if(SessionStore.resumeIfCurrent(a,snap.id,snap.sequence))a.refreshTop()
                        else {a.refreshTop();notice(a,"The timer changed. Review the current session.")}
                    }
                }else confirmStop(a,true,snap.id,snap.sequence){attempt(a){
                    if(SessionStore.pauseIfCurrent(a,snap.id,snap.sequence))a.refreshTop()
                    else {a.refreshTop();notice(a,"The timer changed. Review the current session.")}
                }}
            }
            val end=u.action("End & save",false){
                confirmStop(a,false,snap.id,snap.sequence){attempt(a){
                    if(SessionStore.endIfCurrent(a,snap.id,snap.sequence))receipt(a,snap.id)
                    else {a.refreshTop();notice(a,"The timer changed. Review the current session.")}
                }}
            }
            body.addView(focusActions(u,pause,end));u.gap(body,6);body.addView(protection)
            var chartRound=-1;var chartRest=false
            var completing=false
            fun completeVisible(){
                if(completing)return
                completing=true
                dial.post{if(dial.isAttachedToWindow)receipt(a,snap.id)}
            }
            fun update(s:FocusSnapshot){
                val p=s.phase
                val phaseChanged=chartRound!=-1&&(chartRound!=p.round||chartRest!=p.rest)
                val text=when{s.paused->"PAUSED";p.rest->"REST";else->"IN FOCUS"}
                val suffix=if(s.mode=="Pomodoro")" • ${p.round} / ${s.rounds}" else " • ${s.mode.uppercase(Locale.ROOT)}"
                if(plate.text!=text+suffix)plate.text=text+suffix
                ring.tone=when(u.style){
                    "signal"->u.c(if(p.rest)"#F8D47B" else "#C0FF32")
                    "after"->u.c(if(p.rest)"#FFF1DE" else "#FFD09C")
                    "pop"->if(p.rest)u.c("#FFE23A")else u.skinHeroAccent
                    "orbit"->if(p.rest)u.peach else u.skinHeroAccent
                    else->if(p.rest)u.skinHeroInk else u.skinHeroAccent
                }
                val number=if(s.mode=="Stopwatch")clock(s.elapsed,true)else clock(p.remaining)
                if(numerals.text!=number)numerals.text=number
                desc.text=if(s.paused)"Timer paused" else if(s.mode=="Stopwatch")"Elapsed work" else "Time remaining"
                val fraction=(1f-p.remaining.toFloat()/p.length.coerceAtLeast(1L)).coerceIn(0f,1f)
                if(!manualOnly)ring.progress(fraction,false)
                if(manualOnly)progress.progress=(1000*fraction).toInt()
                val statusText=if(p.rest)"Take a breath. Focus-only rules are off." else "${amount(p.study)} work time • breaks excluded"
                if(hint.text!=statusText)hint.text=statusText
                if(chartRound!=p.round||chartRest!=p.rest){
                    roundsBar(s.rounds,p.round-1+if(p.rest)1 else 0,p.rest)
                    chartRound=p.round;chartRest=p.rest
                }
                if(phaseChanged){
                    runCatching{SessionStore.checkpoint(a)}
                    showStatus(s)
                    if(!manualOnly)u.motion.accent(ring,MotionReason.PHASE)
                }
            }
            update(snap)
            val startCue=committedStarts.remove(a)
            if(startCue==snap.id && !manualOnly){
                ring.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
                    override fun onViewAttachedToWindow(v:View){v.removeOnAttachStateChangeListener(this);v.post{
                        if(v.isAttachedToWindow&&runCatching{SessionStore.snapshot(a)?.id}.getOrNull()==snap.id)u.motion.accent(v,MotionReason.START)
                    }}
                    override fun onViewDetachedFromWindow(v:View){}
                })
            }
            dial.leaving={ring.suspendMotion();runCatching{SessionStore.checkpoint(a)};Unit}
            if(!snap.paused)dial.repaint={
                val read=runCatching{SessionStore.snapshot(a)}
                val latest=read.getOrNull()
                if(read.isFailure){
                    plate.text="TIMER UNAVAILABLE";numerals.text="—";hint.text="Review the timer before taking action."
                    pause.isEnabled=false;end.isEnabled=false;showStatus(null,false)
                    false
                }else if(latest==null){completeVisible();false}
                else if(latest.id!=snap.id||latest.sequence!=snap.sequence){
                    dial.post{if(dial.isAttachedToWindow)a.refreshTop()};false
                }else{
                    pause.isEnabled=true;end.isEnabled=true;update(latest)
                    if(!latest.paused)runCatching{SessionStore.checkpointVisible(a)}
                    !latest.paused
                }
            }
            showStatus(snap)
            a.bindLivePageRefresh{
                val result=runCatching{SessionStore.snapshot(a)}
                val current=result.getOrNull()
                if(result.isSuccess){
                    if(current==null)completeVisible()
                    else if(current.id!=snap.id||current.sequence!=snap.sequence||!pause.isEnabled)
                        dial.post{if(dial.isAttachedToWindow)a.refreshTop()}
                }else{pause.isEnabled=false;end.isEnabled=false;plate.text="TIMER UNAVAILABLE";numerals.text="—"}
                showStatus(current,result.isSuccess)
            }
            u.gap(body,6)
            body.addView(u.action(if(minimal)"Show standard view" else "Minimal session view",false){
                prefs.edit().putBoolean("focus_minimal",!minimal).apply();a.refreshTop()
            })
            if(!minimal){
                body.addView(u.text("The timer uses elapsed time when you leave. No guaranteed background alarm; saved work is timer time, not proof of attention.",13,u.muted))
            }
        }else{
            lateinit var redraw:(Boolean)->Unit
            var syncModeSelection:((Int)->Unit)?=null
            val modeButton=u.action("Choose timer mode",false){}
            fun selectMode(m:String){
                draft=StudyLaunchPlan.normalized(m,draft.subject,draft.work,draft.rest,draft.rounds)
                redraw(true);saveLaunchDraft(a,draft)
            }
            if(largeText||cfg.screenWidthDp<340){
                body.addView(modeButton)
                modeButton.setOnClickListener{
                    AlertDialog.Builder(a).setTitle("Timer mode").setSingleChoiceItems(modes,modes.indexOf(draft.mode)){d,i->
                        selectMode(modes[i]);d.dismiss()
                    }.setNegativeButton("Cancel",null).show()
                }
            }else body.addView(segmented(u,modes.toList(),modes.indexOf(draft.mode),{syncModeSelection=it}){i->selectMode(modes[i])})
            u.gap(body,6)
            val subjectBtn=u.action("",false){
                chooseSubject(a,draft.subject){name->draft=draft.withSubject(name);redraw(false);saveLaunchDraft(a,draft)}
            }
            body.addView(subjectBtn);u.gap(body,6);body.addView(dial);u.gap(body,6)

            val decrement=u.action("−1 min",false){draft=draft.withDuration(draft.work-1);redraw(true);saveLaunchDraft(a,draft)}
            val increment=u.action("+1 min",false){draft=draft.withDuration(draft.work+1);redraw(true);saveLaunchDraft(a,draft)}
            val adjustments=focusActions(u,decrement,increment)
            val presets=u.horizontal()
            val presetButtons=mutableListOf<Button>()
            listOf(15,25,45).forEachIndexed{i,m->
                val b=u.action("$m min",false){draft=draft.withDuration(m);redraw(true);saveLaunchDraft(a,draft)
                    if(!manualOnly)u.motion.accent(ring,MotionReason.PRESET)
                }.apply{setTextSize(14f);u.pad(this,3,6)}
                presetButtons.add(b)
                presets.addView(b,LinearLayout.LayoutParams(0,H,1f).apply{if(i>0)marginStart=u.dp(4)})
            }
            val primary=u.action("Start session"){
                if(startConfigured(a,draft))a.refreshTop()
            }
            // Keep the primary action next to its timer readout. Additional duration
            // choices may wrap or scroll on compact/large-text displays; they must
            // not consume the space before Start. All controls stay reachable.
            body.addView(primary)
            val durationControls=u.column()
            u.gap(durationControls,6);durationControls.addView(presets)
            if(manualOnly||stepper){u.gap(durationControls,4);durationControls.addView(adjustments)}
            body.addView(durationControls)
            val customBtn=u.action("",false){}
            body.addView(customBtn);u.gap(body,5);body.addView(protection)
            // Start is always for the displayed draft. A different saved setup is
            // offered separately, and always launches the exact configuration shown.
            var recent=StudyLaunchPlan.lastStarted(prefs.all)
            val repeatLast=u.action("",false){
                val plan=recent ?: return@action
                if(startConfigured(a,plan))a.refreshTop()
            }
            body.addView(repeatLast)
            redraw={animated->
                val mode=draft.mode;val work=draft.work;val rest=draft.rest;val rounds=draft.rounds
                val isStopwatch=mode=="Stopwatch"
                modeButton.text="Mode · "+mode
                subjectBtn.text="Subject · "+draft.subject
                subjectBtn.contentDescription="Change subject. "+draft.subject
                plate.text=mode.uppercase(Locale.ROOT)+" • READY"
                numerals.text=if(isStopwatch)"00:00" else clock(work*60_000L)
                desc.text=when(mode){"Pomodoro"->"Work per round";"Stopwatch"->"Counts up";else->"Ready to focus"}
                ring.adjustable=!manualOnly&&!stepper&&!isStopwatch
                ring.selected=work
                if(!manualOnly)ring.progress(if(isStopwatch)0f else work/180f,animated)
                hint.text=when(mode){"Pomodoro"->"$rounds rounds · $rest min rest";"Stopwatch"->"12-hour cap · stop when done";else->when{manualOnly||stepper->"Set minutes using the controls";linear->"Slide the scale to set minutes";else->"Drag the ring to set minutes"}}
                adjustments.visibility=if((manualOnly||stepper)&&!isStopwatch)View.VISIBLE else View.GONE
                presets.visibility=if(isStopwatch)View.GONE else View.VISIBLE
                durationControls.visibility=if(isStopwatch)View.GONE else View.VISIBLE
                presetButtons.forEachIndexed{i,b->
                    val minutes=listOf(15,25,45)[i];val selected=work==minutes
                    b.isSelected=selected;b.contentDescription="$minutes minutes"+if(selected)", selected" else ""
                    b.setTextColor(if(selected)u.skinActionInk else u.ink)
                    u.ripple(b,if(selected)u.skinAction else u.surface,u.skinRound,if(selected)null else u.line)
                }
                roundsBar(if(mode=="Pomodoro")rounds else 1,0,false)
                customBtn.text=if(mode=="Pomodoro")"Edit timing · $work/$rest × $rounds" else "Edit exact minutes · $work"
                customBtn.visibility=if(isStopwatch)View.GONE else View.VISIBLE
                primary.text=draft.startLabel()
                repeatLast.visibility=if(recent?.sameSession(draft)==false)View.VISIBLE else View.GONE
                repeatLast.text=recent?.let{"Repeat last · ${it.subject}\n${it.configurationLabel()}"}?:""

            }
            ring.change={m->draft=draft.withDuration(m);redraw(false)}
            ring.committed={saveLaunchDraft(a,draft)}
            customBtn.setOnClickListener{
                val mode=draft.mode
                val form=u.column();form.setBackgroundColor(u.paper);u.pad(form,20,12);val fields=ArrayList<EditText>()
                fun add(label:String,value:Int){form.addView(u.text(label,15,u.ink,600));u.gap(form,4);val ed=field(u,label,true,value.toString());fields.add(ed);form.addView(ed);u.gap(form,7)}
                add("Work minutes · 1 to 180",draft.work)
                if(mode=="Pomodoro"){add("Break minutes · 1 to 30",draft.rest);add("Work rounds · 1 to 8",draft.rounds)}
                val dialog=AlertDialog.Builder(a).setTitle("Session timing").setView(u.scroll(form)).setNegativeButton("Cancel",null).setPositiveButton("Apply",null).create()
                dialog.setOnShowListener{dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                    val w=fields[0].text.toString().toIntOrNull()
                    val b=if(mode=="Pomodoro")fields[1].text.toString().toIntOrNull()else draft.rest
                    val n=if(mode=="Pomodoro")fields[2].text.toString().toIntOrNull()else draft.rounds
                    when{
                        mode!=draft.mode->{dialog.dismiss();notice(a,"Timer mode changed. Reopen timing to edit the current mode.")}
                        w==null||w !in 1..180->fields[0].error="Enter 1–180"
                        b==null||b !in 1..30->fields[1].error="Enter 1–30"
                        n==null||n !in 1..8->fields[2].error="Enter 1–8"
                        mode=="Pomodoro"&&w*n+b*(n-1)>1440->fields[2].error="Keep the plan within one day"
                        else->{draft=StudyLaunchPlan.normalized(mode,draft.subject,w,b,n);redraw(true);saveLaunchDraft(a,draft);dialog.dismiss()}
                    }
                }};dialog.show()
            }
            redraw(false);showStatus(null)
            a.onLaunchDraftReturn={
                val stored=prefs.all
                val saved=StudyLaunchPlan.draft(stored)
                val last=StudyLaunchPlan.lastStarted(stored)
                if(saved!=draft || last!=recent){
                    draft=saved;recent=last;syncModeSelection?.invoke(modes.indexOf(saved.mode));redraw(false)
                }
            }
            a.bindLivePageRefresh{
                val result=runCatching{SessionStore.snapshot(a)}
                val current=result.getOrNull()
                primary.isEnabled=result.isSuccess&&current==null
                repeatLast.isEnabled=primary.isEnabled
                if(current!=null)dial.post{if(dial.isAttachedToWindow)a.refreshTop()}
                showStatus(current,result.isSuccess)
            }
        }
        addAmbience(a,u,body)
        if(snap==null||!minimal)u.lineItem(body,"Plan your week","Exams and weekly timetable",{a.navigate("plan")})
        return u.scroll(body)
    }
    fun planner(a:MainActivity):View {
        val u=a.ui;val body=u.body()
        val prefs=FocusStore.get(a).prefs
        u.gap(body,5);body.addView(u.heading("Study plan"))
        u.gap(body,8)
        val slots=u.column()
        val planTab=prefs.getInt("focus_plan_tab",0).coerceIn(0,1)
        fun plan(i:Int){
            a.onPlannerCalendarEvent=null
            val idle=SessionStore.snapshot(a)==null
            slots.removeAllViews();if(i==0)addPlanner(a,u,slots,idle)else addTimetable(a,u,slots,idle)
        }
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
        var appMuted=level==0
        fun updateStatus(phase:FocusAudioGate.Phase){
            val title=titles[selected].lowercase(Locale.ROOT)
            val message=when(phase){
                FocusAudioGate.Phase.IDLE->descriptions[selected]+" · Not playing"
                FocusAudioGate.Phase.PREPARING->"Opening "+title+"…"
                FocusAudioGate.Phase.PLAYING->descriptions[selected]+" · Playing"
            }
            // Report this app's control, never guess the phone's speaker/route volume.
            status.text=if(appMuted&&phase!=FocusAudioGate.Phase.PREPARING)
                "$message · App volume 0%. Raise it in Sound options." else message
        }
        fun update(phase:FocusAudioGate.Phase){
            val title=titles[selected].lowercase(Locale.ROOT)
            play.text=when(phase){
                FocusAudioGate.Phase.IDLE->"Play $title"
                FocusAudioGate.Phase.PREPARING->"Cancel loading"
                FocusAudioGate.Phase.PLAYING->"Stop $title"
            }
            updateStatus(phase)
        }
        val sound=FocusAudioPlayer(room,::update,{saveVolume(volumeDraft.finishTouch())}){notice(a,it)}
        sound.volume(level);update(sound.phase)
        play.setOnClickListener{if(sound.phase==FocusAudioGate.Phase.IDLE)sound.play(assets[selected])else sound.stop()}

        u.gap(col,11)
        val heading=u.horizontal();val txt=u.column()
        txt.addView(u.text("Focus sounds",17,u.ink,700));u.gap(txt,4)
        txt.addView(u.text("On this page only • no autoplay",13,u.muted));heading.addView(txt,LinearLayout.LayoutParams(0,H,1f))
        val symbol=u.text("≋",23,u.deep,700).apply{
            gravity=Gravity.CENTER;background=u.box(u.peach,14)
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        heading.addView(symbol,LinearLayout.LayoutParams(u.dp(42),u.dp(42)))
        room.addView(heading);u.gap(room,4)
        room.addView(status);room.addView(play)
        val details=u.column().apply{visibility=View.GONE}
        val showOptions=u.action("Sound options",false){}
        showOptions.setOnClickListener{
            val opening=details.visibility!=View.VISIBLE
            if(!opening)saveVolume(volumeDraft.finishTouch())
            details.visibility=if(opening)View.VISIBLE else View.GONE
            showOptions.text=if(opening)"Hide sound options" else "Sound options"
        }
        room.addView(showOptions);room.addView(details)
        fun selectSound(i:Int){
            if(i!=selected){
                selected=i;sound.stop();update(sound.phase)
                prefs.edit().putInt("focus_sound",i).apply()
            }
        }
        val config=a.resources.configuration
        if(config.fontScale>1.35f||config.screenWidthDp<340){
            val choose=u.action("Choose sound",false){}
            choose.setOnClickListener{AlertDialog.Builder(a).setTitle("Choose focus sound").setSingleChoiceItems(titles.toTypedArray(),selected){d,i->selectSound(i);d.dismiss()}.setNegativeButton("Cancel",null).show()}
            details.addView(choose)
        }else details.addView(segmented(u,listOf("Rain","Pink noise","Brown noise"),selected){selectSound(it)})
        u.gap(details,7)
        val volumeLabel=u.text("Sound volume · $level%",14,u.ink,600)
        details.addView(volumeLabel)
        val volume=SeekBar(a).apply{
            max=100;progress=level;minimumHeight=u.dp(48);contentDescription="Focus sound volume"
            progressTintList=android.content.res.ColorStateList.valueOf(u.accent)
            thumbTintList=android.content.res.ColorStateList.valueOf(u.accent)
        }
        fun acceptsVolume(bar:SeekBar)=room.available()&&bar.isAttachedToWindow&&bar.isShown
        volume.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onProgressChanged(bar:SeekBar,value:Int,fromUser:Boolean){
                if(fromUser&&!acceptsVolume(bar))return
                volumeLabel.text="Sound volume · $value%"
                sound.volume(value)
                // Announce crossing the mute boundary, not every volume increment.
                val muted=value==0
                if(muted!=appMuted){appMuted=muted;updateStatus(sound.phase)}
                if(fromUser)saveVolume(volumeDraft.change(value))
            }
            override fun onStartTrackingTouch(bar:SeekBar){if(acceptsVolume(bar))volumeDraft.beginTouch()}
            override fun onStopTrackingTouch(bar:SeekBar){
                // A late callback from an old hidden/detached SeekBar may not overwrite
                // a newer room's preference. On hide, the last eligible draft was flushed.
                saveVolume(volumeDraft.finishTouch(bar.progress.takeIf{acceptsVolume(bar)}))
            }
        })
        details.addView(volume);u.gap(details,5)
        details.addView(u.text("Sound stops if this page is rebuilt, hidden, or the app loses focus.",13,u.muted))
        col.addView(room)
    }
    /** Start the exact saved plan/slot shown; a stale row or running session must
     * never silently start a different subject or replace an existing timer. */
    private fun startExamBlock(a:MainActivity,p:ExamPlan){
        attempt(a){
            val current=SessionStore.plans(a).firstOrNull{it.id==p.id}
            if(current!=p){notice(a,"This exam plan changed. Review it before starting.");a.refresh();return@attempt}
            if(startConfigured(a,StudyLaunchPlan.normalized("Countdown",p.subject,p.goalMinutes,5,4)))a.navigate("focus")
            else if(SessionStore.snapshot(a)!=null)a.navigate("focus")
        }
    }
    private fun startWeeklyBlock(a:MainActivity,p:WeeklyBlock){
        attempt(a){
            val current=SessionStore.timetable(a).firstOrNull{it.id==p.id}
            if(current!=p){notice(a,"This weekly slot changed. Review it before starting.");a.refresh();return@attempt}
            if(startConfigured(a,StudyLaunchPlan.normalized("Countdown",p.subject,p.length,5,4)))a.navigate("focus")
            else if(SessionStore.snapshot(a)!=null)a.navigate("focus")
        }
    }
    // A posted Android click may run after another opens a child or withdraws the
    // draft. Bind writes to the actual visible editor/confirmation, not its old view.
    private class PlannerModal(private val a:Activity, private val parent:AlertDialog) {
        private var child:AlertDialog?=null
        init { parent.setOnDismissListener { child?.takeIf{it.isShowing}?.dismiss(); child=null } }
        private fun alive()=parent.isShowing && !a.isFinishing && !a.isDestroyed
        fun ready()=alive() && child?.isShowing!=true
        fun open(make:()->AlertDialog){ if(ready()) child=make() }
        fun owns(sender:android.content.DialogInterface)=alive() && child===sender && child?.isShowing==true
        fun ownsPicker(view:View)=alive() && child?.isShowing==true &&
            view.isAttachedToWindow && child?.window?.decorView===view.rootView
    }
    private fun editExamPlan(a:MainActivity,u:UiKit,p:ExamPlan?){
        val form=u.column();form.setBackgroundColor(u.paper);u.pad(form,20,12)
        var due=p?.day?:LocalDate.now().plusDays(7)
        val subject=field(u,"Exam or subject",false,p?.subject.orEmpty())
        val goal=field(u,"Study block minutes",true,(p?.goalMinutes?:25).toString())
        val choose=u.action("Exam date · ${dateLabel(due)}",false){}
        lateinit var modal:PlannerModal
        choose.setOnClickListener{modal.open{DatePickerDialog(a,{picker,y,m,d->if(!modal.ownsPicker(picker))return@DatePickerDialog;due=LocalDate.of(y,m+1,d);choose.text="Exam date · ${dateLabel(due)}"},due.year,due.monthValue-1,due.dayOfMonth).also{it.show()}}}
        for((label,v) in listOf("Exam or subject" to subject,"Target date" to choose,"Study block length (1–180 minutes)" to goal)){
            form.addView(u.text(label,15,u.ink,600));u.gap(form,4);form.addView(v);u.gap(form,8)
        }
        val builder=AlertDialog.Builder(a).setTitle(if(p==null)"New exam plan" else "Edit exam plan")
            .setView(u.scroll(form)).setNegativeButton("Cancel",null).setPositiveButton("Save",null)
        if(p!=null)builder.setNeutralButton("Delete",null)
        val dialog=builder.create();modal=PlannerModal(a,dialog)
        dialog.setOnShowListener{
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener{dialog.dismiss()}
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener save@{
                if(!modal.ready())return@save
                val n=goal.text.toString().toIntOrNull()
                when{
                    subject.text.toString().trim().length !in 1..72->subject.error="Enter a subject (1–72 characters)"
                    n==null||n !in 1..180->goal.error="Enter 1–180"
                    else->attempt(a){
                        if(p==null)SessionStore.addPlan(a,subject.text.toString(),due,n)
                        else SessionStore.updatePlan(a,p,subject.text.toString(),due,n)
                        dialog.dismiss();a.refresh()
                    }
                }
            }
            if(p!=null)dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener{modal.open{
                AlertDialog.Builder(a).setTitle("Delete this exam plan?").setMessage("Your session history will stay.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Delete"){sender,_->if(modal.owns(sender))attempt(a){
                        if(SessionStore.plans(a).firstOrNull{it.id==p.id}!=p){notice(a,"Plan changed. Review it before deleting.");dialog.dismiss();a.refresh();return@attempt}
                        SessionStore.removePlan(a,p.id);dialog.dismiss();a.refresh()
                    }}.show()}
            }
        }
        dialog.show()
    }
    private fun addPlanner(a:MainActivity,u:UiKit,body:LinearLayout,idle:Boolean){
        val now=LocalDate.now()
        val rows=try { SessionStore.examRows(a) } catch(_:android.database.sqlite.SQLiteException) {
            body.addView(u.text("Exam plans unavailable",19,u.ink,700))
            body.addView(u.text("The app couldn't read your saved exam plans. No plans were changed.",14,u.muted))
            body.addView(u.action("Retry",false){a.refresh()})
            return
        }
        val plans=rows.dated;val empty=plans.isEmpty()&&rows.undated.isEmpty()
        u.gap(body,9)
        val blank=panel(u)
        blank.addView(u.text("Exam countdown",19,u.ink,700).apply{if(u.style!="orbit")typeface=u.displayFace()})
        u.gap(blank,5)
        blank.addView(u.text(if(empty)"Put your next exam on the horizon." else if(plans.isEmpty())"Your saved exams need a date before you can use their countdowns." else "Start a saved study block or adjust its plan.",14,u.muted))
        if(empty){
            if(u.style!="orbit"){u.gap(blank,5);blank.addView(u.art(90))}
            u.gap(blank,8);blank.addView(u.text("Set the date and a target work block. Your days remaining update automatically.",15,u.ink))
        }
        if(!idle){
            u.gap(blank,8);blank.addView(u.action("Continue current timer",false){a.navigate("focus")})
            blank.addView(u.text("End the current session before starting a different block.",13,u.muted))
        }
        val datedLabels=ArrayList<Pair<ExamPlan,TextView>>(plans.size)
        fun countdown(p:ExamPlan,today:LocalDate):String {
            val days=ChronoUnit.DAYS.between(today,p.day)
            val whenText=when{days==0L->"Today";days==1L->"Tomorrow";days>1->"$days days left";else->"Past exam"}
            return "$whenText · ${dateLabel(p.day)}\n${p.goalMinutes} min per block"
        }
        plans.forEach{p->
            u.gap(blank,10)
            val item=u.column();u.material(item,u.paper,16,u.line);u.pad(item,11,10)
            item.addView(u.text(p.subject,18,u.ink,700))
            u.gap(item,3)
            val countdownLabel=u.text(countdown(p,now),14,u.muted)
            item.addView(countdownLabel);datedLabels.add(p to countdownLabel)
            u.gap(item,7)
            val launch=u.action("Start ${p.goalMinutes} min"){startExamBlock(a,p)}
            launch.contentDescription="Start ${p.goalMinutes} minute study block for ${p.subject}"
            val edit=u.action("Edit plan",false){editExamPlan(a,u,p)}
            edit.contentDescription="Edit exam plan for ${p.subject}"
            if(idle){item.addView(launch);u.gap(item,4)}
            item.addView(edit);blank.addView(item)
        }
        rows.undated.forEach { p ->
            u.gap(blank,10)
            val item=u.column();u.material(item,u.paper,16,u.line);u.pad(item,11,10)
            item.addView(u.text(p.subject,18,u.ink,700))
            item.addView(u.text("Date unavailable. Choose the correct exam date to use this plan.",14,u.muted))
            val repair=u.action("Choose exam date",false){}
            repair.contentDescription="Choose exam date for ${p.subject}"
            repair.setOnClickListener {
                if(!repair.isAttachedToWindow||!repair.isShown||a.isFinishing||a.isDestroyed)return@setOnClickListener
                lateinit var picker:DatePickerDialog
                picker=DatePickerDialog(a,{_,year,month,day->
                    if(picker.isShowing&&repair.isAttachedToWindow&&repair.isShown&&!a.isFinishing&&!a.isDestroyed){
                        attempt(a){SessionStore.correctExamDate(a,p,LocalDate.of(year,month+1,day));a.refresh()}
                    }
                },now.year,now.monthValue-1,now.dayOfMonth)
                picker.show();picker.getButton(AlertDialog.BUTTON_POSITIVE).text="Save date"
            }
            item.addView(repair);blank.addView(item)
        }
        body.addView(blank);u.gap(body,8)
        body.addView(u.action("Add exam plan",false){editExamPlan(a,u,null)})
        // This optional suggestion uses plans already fetched for this screen.
        // Selecting it configures the draft only; it never starts a session.
        val prefs=FocusStore.get(a).prefs
        if(plans.isEmpty())return
        val suggestions=u.column();body.addView(suggestions)
        val inputs=plans.map{ExplicitExamBlock(it.subject,it.day,it.goalMinutes)}
        var shown:ExplicitExamBlock?=null
        fun suggest(today:LocalDate){
            val proposal=if(idle && prefs.getBoolean(StudyLaunchPlan.SUGGEST_PREF,true))explicitUpcomingExam(today,inputs)else null
            if(proposal==shown)return
            shown=proposal;suggestions.removeAllViews()
            if(proposal==null)return
            u.gap(suggestions,6)
            u.lineItem(suggestions,"Suggested study block","${proposal.subject} · ${proposal.minutes} min",{
                AlertDialog.Builder(a).setTitle("Suggested study block").setMessage(proposal.reason(LocalDate.now()))
                    .setNegativeButton("Not now",null)
                    .setNeutralButton("Hide suggestions"){_,_->
                        prefs.edit().putBoolean(StudyLaunchPlan.SUGGEST_PREF,false).apply();a.refresh()
                    }
                    .setPositiveButton("Use this setup"){_,_->attempt(a){
                        val current=explicitUpcomingExam(LocalDate.now(),SessionStore.plans(a).map{ExplicitExamBlock(it.subject,it.day,it.goalMinutes)})
                        if(current!=proposal||SessionStore.snapshot(a)!=null){notice(a,"The plan or timer changed. Review it again.");a.refresh();return@attempt}
                        saveLaunchDraft(a,proposal.plan());a.navigate("today")
                    }}.show()
            })
        }
        var displayedDay=now
        suggest(now)
        a.onPlannerCalendarEvent={
            val today=LocalDate.now()
            if(today!=displayedDay){
                for((p,label) in datedLabels){
                    val message=countdown(p,today)
                    if(label.text.toString()!=message)label.text=message
                }
                suggest(today);displayedDay=today
            }
        }

    }
    private fun editWeeklySlot(a:MainActivity,u:UiKit,p:WeeklyBlock?,selected:Int){
        val names=(1..7).map{java.time.DayOfWeek.of(it).getDisplayName(java.time.format.TextStyle.FULL,Locale.getDefault())}.toTypedArray()
        val time=wallMinuteFormatter(a)
        var day=p?.weekday?:selected
        var minute=p?.atMinute?:16*60
        val form=u.column();form.setBackgroundColor(u.paper);u.pad(form,20,12)
        val subject=field(u,"Subject",false,p?.subject.orEmpty())
        val length=field(u,"Work minutes",true,(p?.length?:25).toString())
        val date=u.action("Day · ${names[day-1]}",false){}
        val start=u.action("Start · ${time(minute)}",false){}
        lateinit var modal:PlannerModal
        date.setOnClickListener{modal.open{AlertDialog.Builder(a).setTitle("Repeat every").setSingleChoiceItems(names,day-1){dialog,idx->if(!modal.owns(dialog))return@setSingleChoiceItems;day=idx+1;date.text="Day · ${names[idx]}";dialog.dismiss()}.setNegativeButton("Cancel",null).show()}}
        start.setOnClickListener{modal.open{android.app.TimePickerDialog(a,{picker,h,m->if(!modal.ownsPicker(picker))return@TimePickerDialog;minute=h*60+m;start.text="Start · ${time(minute)}"},minute/60,minute%60,android.text.format.DateFormat.is24HourFormat(a)).also{it.show()}}}
        for((label,v) in listOf("Subject" to subject,"Repeats on" to date,"Local start time" to start,"Minutes (1–180)" to length)){
            form.addView(u.text(label,15,u.ink,600));u.gap(form,4);form.addView(v);u.gap(form,8)
        }
        form.addView(u.text("This is a plan, not an alarm. Overlapping slots do not auto-start a timer.",13,u.muted))
        val builder=AlertDialog.Builder(a).setTitle(if(p==null)"New weekly slot" else "Edit weekly slot")
            .setView(u.scroll(form)).setNegativeButton("Cancel",null).setPositiveButton("Save",null)
        if(p!=null)builder.setNeutralButton("Delete",null)
        val dlg=builder.create();modal=PlannerModal(a,dlg)
        dlg.setOnShowListener{
            dlg.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener{dlg.dismiss()}
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener save@{
                if(!modal.ready())return@save
                val n=length.text.toString().toIntOrNull()
                when{
                    subject.text.toString().trim().length !in 1..72->subject.error="Enter a subject (1–72 characters)"
                    n==null||n !in 1..180->length.error="Enter 1–180"
                    else->attempt(a){
                        val chosenSubject=subject.text.toString();val chosenDay=day;val chosenMinute=minute
                        fun persist(){
                            attempt(a){
                                if(p==null)SessionStore.addBlock(a,chosenSubject,chosenDay,chosenMinute,n)
                                else SessionStore.updateBlock(a,p,chosenSubject,chosenDay,chosenMinute,n)
                                FocusStore.get(a).prefs.edit().putInt("focus_plan_day",chosenDay).apply()
                                dlg.dismiss();a.refresh()
                            }
                        }
                        val conflicts=SessionStore.timetable(a).count{it.id!=p?.id&&
                            PlannerOverlap.overlaps(chosenDay,chosenMinute,n,it.weekday,it.atMinute,it.length)}
                        if(conflicts==0)persist()
                        else modal.open{AlertDialog.Builder(a).setTitle("Overlapping study slots")
                            .setMessage("This slot overlaps $conflicts existing weekly slot(s). These are only plans; no timer starts automatically. Save anyway?")
                            .setNegativeButton("Adjust time",null).setPositiveButton("Save anyway"){sender,_->if(modal.owns(sender))persist()}.show()}
                    }
                }
            }
            if(p!=null)dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener{modal.open{
                AlertDialog.Builder(a).setTitle("Delete this weekly slot?").setMessage("Timer history will stay.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Delete"){sender,_->if(modal.owns(sender))attempt(a){
                        if(SessionStore.timetable(a).firstOrNull{it.id==p.id}!=p){notice(a,"Slot changed. Review it before deleting.");dlg.dismiss();a.refresh();return@attempt}
                        SessionStore.removeBlock(a,p.id);dlg.dismiss();a.refresh()
                    }}.show()}
            }
        };dlg.show()
    }
    private fun addTimetable(a:MainActivity,u:UiKit,body:LinearLayout,idle:Boolean) {
        val days=(1..7).map{java.time.DayOfWeek.of(it).getDisplayName(java.time.format.TextStyle.FULL,Locale.getDefault())}
        val shortDays=(1..7).map{java.time.DayOfWeek.of(it).getDisplayName(java.time.format.TextStyle.SHORT,Locale.getDefault())}
        val time=wallMinuteFormatter(a)
        val prefs=FocusStore.get(a).prefs
        var selected=prefs.getInt("focus_plan_day",LocalDate.now().dayOfWeek.value).coerceIn(1,7)
        val all=SessionStore.timetable(a)
        u.gap(body,10)
        val plan=panel(u);body.addView(plan)
        plan.addView(u.text("Your week",19,u.ink,700).apply{if(u.style!="orbit")typeface=u.displayFace()});u.gap(plan,6)
        plan.addView(u.text("Local time slots you start yourself. No alarms.",14,u.muted));u.gap(plan,8)
        if(!idle){
            plan.addView(u.action("Continue current timer",false){a.navigate("focus")});u.gap(plan,7)
        }
        val tiles=mutableListOf<TextView>()
        val blocks=u.column()
        fun draw(){
            for((idx,t)in tiles.withIndex()){
                val sel=idx+1==selected;t.isSelected=sel
                t.setTextColor(if(sel)u.skinActionInk else u.ink);u.ripple(t,if(sel)u.skinAction else Color.TRANSPARENT,(u.skinRound-3).coerceAtLeast(5))
                t.contentDescription="${days[idx]}, ${all.count{it.weekday==idx+1}} scheduled blocks"+(if(sel)", selected" else "")
            }
            blocks.removeAllViews();u.gap(blocks,11)
            blocks.addView(u.text(days[selected-1],15,u.ink,700));u.gap(blocks,7)
            val list=all.filter{it.weekday==selected}
            if(list.isEmpty())blocks.addView(u.text("Nothing scheduled. Keep a free day or add a block.",14,u.muted))
            else list.forEach{p->
                val item=u.column();u.material(item,u.paper,14,u.line);u.pad(item,10,9)
                item.addView(u.text(p.subject,17,u.ink,650));u.gap(item,3)
                item.addView(u.text("${time(p.atMinute)} · ${p.length} min",14,u.muted));u.gap(item,6)
                if(idle){
                    val launch=u.action("Start block now"){startWeeklyBlock(a,p)}
                    launch.contentDescription="Start ${p.length} minute block for ${p.subject}"
                    item.addView(launch);u.gap(item,4)
                }
                val edit=u.action("Edit slot",false){editWeeklySlot(a,u,p,selected)}
                edit.contentDescription="Edit weekly slot for ${p.subject}"
                item.addView(edit);blocks.addView(item);u.gap(blocks,5)
            }
        }
        // Keep the compact 4+3 layout unless requested scaled text needs wider
        // cells. Measure the longest localized day label using the actual face.
        val config=a.resources.configuration
        // The timetable lives in the inner slots column; account for the outer
        // padded page as well as the panel rather than overestimating the cells.
        var available=u.dp(config.screenWidthDp)
        var ancestor:View?=plan
        while(ancestor!=null){
            available-=ancestor.paddingLeft+ancestor.paddingRight
            ancestor=ancestor.parent as? View
        }
        val dayPaint=u.text("",14,u.ink,650).paint
        val dayWidth=shortDays.maxOf{dayPaint.measureText(it)}+u.dp(7)
        val columns=if(config.fontScale>1.35f)
            (4 downTo 1).firstOrNull{(available-u.dp(4)*(it-1))/it>=maxOf(u.dp(48).toFloat(),dayWidth)}?:1
            else 4
        val rows=when(columns){
            4->listOf(1..4,5..7)
            3->listOf(1..3,4..5,6..7)
            2->listOf(1..2,3..4,5..6,7..7)
            else->(1..7).map{it..it}
        }
        for(range in rows){
            val dayRow=u.horizontal()
            for(i in range){
                val count=all.count{it.weekday==i}
                val tile=u.text("${shortDays[i-1]}\n$count",14,u.ink,650).apply{
                    gravity=Gravity.CENTER;textAlignment=View.TEXT_ALIGNMENT_CENTER;minimumHeight=u.dp(54);minimumWidth=u.dp(48)
                    u.pad(this,3,6);isFocusable=true
                    setOnClickListener{u.tactile(this);selected=i;prefs.edit().putInt("focus_plan_day",i).apply();draw()}
                }
                dayRow.addView(tile,LinearLayout.LayoutParams(0,H,1f).apply{if(i>range.first)marginStart=u.dp(4)})
                tiles.add(tile)
            }
            plan.addView(dayRow);u.gap(plan,4)
        }
        plan.addView(blocks);draw()
        u.gap(body,8);body.addView(u.action("Add weekly slot",false){editWeeklySlot(a,u,null,selected)})
    }
    fun insights(a:MainActivity):View {
        val u=a.ui;val body=u.body();val zone=ZoneId.systemDefault();val now=LocalDate.now(zone)
        var calendarPicker:AlertDialog?=null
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
        val individualDayTargets=a.resources.configuration.screenWidthDp>=430&&a.resources.configuration.fontScale<=1.2f
        val dateFmt=DateTimeFormatter.ofPattern("EEE",Locale.getDefault())
        var chosen=now;val labels=mutableListOf<Pair<LocalDate,TextView>>()
        val marks=mutableListOf<Pair<LocalDate,View>>()
        val dayRead=u.text("",15,u.ink,650)
        fun select(day:LocalDate){
            chosen=day
            a.insightsHistoryDay=day.takeIf{it!=now}
            val count=runCatching{SessionStore.dayCount(a,day)}.getOrNull()
            val countLabel=when(count){null->"session count unavailable";1L->"1 session";else->"$count sessions"}
            dayRead.text="${if(day==now)"Today"else dateLabel(day)}  ·  ${amount(daily[day]?:0L)} · $countLabel"
            for((d,v) in labels){v.isSelected=d==chosen;v.setTextColor(if(d==chosen)u.accent else u.muted)}
            for((d,v) in marks){v.background=u.box(if(d==chosen)u.accent else u.lavender,if(u.style in setOf("after","signal"))2 else 7)}
        }
        for((day,ms)in daily){
            val col=u.column().apply{gravity=Gravity.CENTER_HORIZONTAL;u.pad(this,2,3);isFocusable=individualDayTargets
                if(individualDayTargets){
                    contentDescription="${dateLabel(day)}, ${amount(ms)} logged work timer";u.ripple(this,Color.TRANSPARENT,12)
                    setOnClickListener{u.tactile(this);select(day)}
                } else importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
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
        hero.addView(dayRead);u.gap(hero,5)
        if(!individualDayTargets){
            hero.addView(u.action("Select a day",false){
                val dates=daily.keys.toList()
                calendarPicker=AlertDialog.Builder(a).setTitle("Logged study by day").setSingleChoiceItems(
                    dates.map{"${dateLabel(it)} · ${amount(daily[it]?:0L)}"}.toTypedArray(),dates.indexOf(chosen)
                ){d,i->if(d===calendarPicker&&calendarPicker?.isShowing==true&&hero.isAttachedToWindow)select(dates[i]);d.dismiss()}.setNegativeButton("Cancel",null).show()
            })
        }
        hero.addView(u.text(if(individualDayTargets)"Tap a day for its total. Empty bars = no work logged." else "Select a day to read its total. Empty bars = no work logged.",12,u.muted))
        select(a.insightsHistoryDay?.takeIf{daily.containsKey(it)}?:now)
        body.addView(hero)
        val streak=SessionStore.streak(a,now)
        u.gap(body,8)
        u.lineItem(body,"$streak-day study streak","At least one recorded work minute per day. A new day starts at local midnight.")
        val completion=runCatching{SessionStore.resultCounts(a,now.minusDays(6),now)}.getOrNull()
        val completed=completion?.get("Completed")?:0
        val sessionCount=completion?.values?.sum()
        val completionLabel=when{
            sessionCount==null->"Completion counts unavailable"
            sessionCount==0->"No saved sessions this week"
            else->"$completed / $sessionCount timers completed naturally · ${(100L*completed/sessionCount).toInt()}%"
        }
        u.lineItem(body,completionLabel,"Last 7 days, saved timer records only. Manual stops, interruptions and stopwatch caps are different outcomes; not a measure of study success.")
        val planToday=runCatching{
            PlannedStudyMinutes.forDay(SessionStore.timetable(a).map{PlannedStudyMinutes.Slot(it.weekday,it.atMinute,it.length)},now.dayOfWeek.value)
        }.getOrNull()
        if(planToday!=null){
            // Only current template intentions, not attendance. A date-anchored
            // summary does not present yesterday as today if the screen stays open.
            val planned=planToday.minutes * 60_000L
            val detail="${dateLabel(now)} · ${planToday.weeklySlots} slots/week\n"+
                (if(planToday.overlapMinutes>0)"Plan: clock min, overlaps once. " else "Plan: clock min. ")+
                "Logged by finish date, not by slot."
            u.lineItem(body,"Plan ${amount(planned)} · Logged ${amount(daily.getValue(now))}",detail,{a.navigate("plan")})
        } else u.lineItem(body,"Plan comparison unavailable","Review your weekly plan. No planned minutes were inferred.",{a.navigate("plan")})
        val exam=runCatching{explicitUpcomingExam(now,SessionStore.plans(a).map{ExplicitExamBlock(it.subject,it.day,it.goalMinutes)})}.getOrNull()
        if(exam!=null)u.lineItem(body,"Next exam · ${exam.subject}","${dateLabel(exam.day)} · Your planned block: ${exam.minutes} min. No readiness estimate.",{a.navigate("plan")})
        u.section(body,"Study by subject")
        val summary=u.column()
        fun breakdown(i:Int){
            a.insightsSubjectPeriod=i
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
        if(a.resources.configuration.fontScale>1.35f||a.resources.configuration.screenWidthDp<340){
            val options=arrayOf("Today","7 days","Month")
            val selectPeriod=u.action("Subject totals · "+options[a.insightsSubjectPeriod],false){}
            selectPeriod.setOnClickListener{calendarPicker=AlertDialog.Builder(a).setTitle("Subject totals").setSingleChoiceItems(options,a.insightsSubjectPeriod){d,i->
                if(d===calendarPicker&&calendarPicker?.isShowing==true&&selectPeriod.isAttachedToWindow){
                    selectPeriod.text="Subject totals · "+options[i];breakdown(i)
                }
                d.dismiss()
            }.setNegativeButton("Cancel",null).show()}
            body.addView(selectPeriod)
        }else body.addView(segmented(u,listOf("Today","7 days","Month"),a.insightsSubjectPeriod){breakdown(it)})
        body.addView(summary);breakdown(a.insightsSubjectPeriod)
        val activeDays=daily.values.count{it>0L}
        val interv=runCatching{FocusStore.get(a).interventionCountToday()}.getOrNull()
        u.gap(body,9)
        val meter=panel(u);u.material(meter,u.lime,u.skinRound,specular=.78f,grain=.47f);meter.addView(u.text("$activeDays / 7",26,u.deep,750))
        meter.addView(u.text("Days with logged work",13,u.deep,550))
        val stops=panel(u);u.material(stops,u.peach,u.skinRound,specular=.75f,grain=.43f)
        if(interv!=null)stops.addView(u.text("$interv",26,u.deep,750))
        else stops.addView(u.text("Unavailable",19,u.deep,700))
        stops.addView(u.text("Interventions today",13,u.deep,550))
        body.addView(focusActions(u,meter,stops))
        u.gap(body,10)
        val reward=panel(u)
        val message=when{activeDays==7->"A full week logged!";total>=3600000L->"One hour or more logged.";total>0L->"Your first steps this week.";else->when(u.style){"paper"->"Ready for take-off?";"koi"->"Begin with one calm minute."; "signal"->"Start a focus signal."; "after"->"Your next study block awaits."; "pop"->"Make today count!";else->"Your first orbit starts here."}}
        if(u.style!="orbit"){reward.addView(u.art(if(total>0L)88 else 100));u.gap(reward,7)}
        reward.addView(u.text(message,19,u.ink,700).apply{if(u.style!="orbit")typeface=u.displayFace()});u.gap(reward,5)
        reward.addView(u.text(if(total>0L)"Local timer milestones, not a measure of learning."else"Complete a short focus block and its real time appears on the chart.",14,u.muted))
        if(total==0L){u.gap(reward,8);reward.addView(u.action("Start a focus block",false){a.navigate("focus")})}
        body.addView(reward)
        u.gap(body,9)
        body.addView(focusActions(u,u.action("History",false){history(a)},u.action("Badges",false){a.badges(daily,runCatching{FocusStore.get(a).rules()}.getOrNull())}))
        u.section(body,"Recent sessions")
        if(journal.isEmpty()){u.gap(body,9);body.addView(u.text("No finished sessions yet. Start a session in Focus; it appears here when it ends.",15,u.muted))}
        val finish=SessionFinishLabel(a)
        for(e in journal){
            u.lineItem(body,e.subject,"${finish.format(e)} · ${e.mode} · ${amount(e.study)} work · ${e.result}"+if(e.clockChanged)" · device time changed" else "")
        }
        u.section(body,"Distraction pauses")
        val counts=runCatching{FocusStore.get(a).interventionHistory()}.getOrNull()
        if(counts==null)body.addView(u.text("Intervention history unavailable. Study records are separate.",14,u.muted))
        else{
            val values=daily.keys.map{(counts[it]?:0).toLong()}
            body.addView(WeekSparks(a,values,u.accent,u.soft).apply{
                contentDescription=daily.keys.zip(values).joinToString{(day,count)->"$day, $count"}
            },LinearLayout.LayoutParams(W,u.dp(54)))
            body.addView(u.text("${values.sum()} interventions in 7 days · oldest to newest. Not linked to particular study sessions.",14,u.muted))
        }
        u.section(body,"App usage today")
        val usageBody=u.column();body.addView(usageBody)
        u.gap(usageBody,8)
        usageBody.addView(u.text("From Android’s usage history. This is separate from study time and isn’t stored or exported.",14,u.muted))
        u.gap(usageBody,8)
        val loading=u.text("Reading Android’s local usage records…",15,u.muted);usageBody.addView(loading)
        val scroll=u.scroll(body)
        // Reuse the existing foreground-only date/time receiver. Rebuild at most once
        // per real day/zone change so every date-dependent figure uses the same calendar.
        // A zone change on the same day can change finish times and the start of app usage.
        a.onPlannerCalendarEvent={
            val newZone=ZoneId.systemDefault()
            if(scroll.isAttachedToWindow && (zone!=newZone || now!=LocalDate.now(newZone)))a.refresh()
        }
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
                        u.gap(usageBody,6);usageBody.addView(u.action("About optional Usage Access",false){a.usageDisclosure()})
                    }else rows.forEach{(label,_,ms)->u.lineItem(usageBody,label,amount(ms))}
                }
            },"focus-usage-read").start()
        }
        scroll.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v:View){requestUsage()}
            override fun onViewDetachedFromWindow(v:View){
                v.removeOnAttachStateChangeListener(this);calendarPicker?.dismiss();calendarPicker=null
            }
        })
        u.section(body,"Your records")
        u.gap(body,8);body.addView(u.text("Finished timer records normally expire after 365 days. Exam plans and weekly slots stay until deleted. Export includes all three; choose a location you trust.",14,u.muted))
        if(runCatching{SessionStore.retentionDeferred(a)||FocusStore.get(a).retentionDeferred()}.getOrDefault(true))body.addView(u.text("Automatic expiry is deferred while device time is uncertain. You can export or delete records yourself.",14,u.muted))
        u.gap(body,9);body.addView(u.action("Export study records",false){
            val intent=Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                .putExtra(Intent.EXTRA_TITLE,"Study-Focus-${LocalDate.now()}.json")
            try{a.launchExportPicker(scroll,intent)}catch(e:RuntimeException){notice(a,"No document picker is available. Nothing was exported.")}
        })
        u.gap(body,6);body.addView(u.action("Delete saved sessions",false){
            a.confirmForegroundChoice("Delete saved sessions?","This removes your finished timer history. Exam plans, weekly slots, rules, and any running session stay. This can’t be undone.","Cancel","Delete history"){
                attempt(a){SessionStore.clearHistory(a);a.refresh()}
            }
        })
        return scroll
    }
    // Document providers may hand independent write offsets to two opens of one document.
    // An Activity can be recreated mid-write; retain only the exact URIs of active writers.
    private val writingArchives=java.util.concurrent.ConcurrentHashMap.newKeySet<android.net.Uri>()
    fun finishExport(a:MainActivity,requestCode:Int,resultCode:Int,data:Intent?):Boolean {
        if(requestCode!=EXPORT_REQUEST)return false
        val uri=data?.data
        if(resultCode!=Activity.RESULT_OK||uri==null)return true
        if(uri.scheme!="content"){notice(a,"Choose a file via Android’s document picker.");return true}
        val ctx=a.applicationContext
        if(!writingArchives.add(uri)){
            notice(a,"An export to this file is already in progress. Wait for it to finish, or choose another file.")
            return true
        }
        val writer=Runnable {
            val exported=try{runCatching{
                val archive=SessionStore.exportRecords(ctx)
                val bytes=archive.json.toByteArray(Charsets.UTF_8)
                val stream=ctx.contentResolver.openOutputStream(uri,"wt")?:error("No output stream")
                stream.use{it.write(bytes);it.flush()}
                archive
            }.getOrNull()}finally{writingArchives.remove(uri)}
            Handler(Looper.getMainLooper()).post{Toast.makeText(ctx,when{
                exported==null->"Export failed. Choose another location and try again."
                exported.hasWarnings->"Study records exported with warnings. Check the saved file."
                else->"Study records exported."
            },Toast.LENGTH_LONG).show()}
        }
        try{Thread(writer,"focus-record-export").start()}catch(e:RuntimeException){
            writingArchives.remove(uri)
            notice(a,"Export failed. Choose another location and try again.")
        }
        return true
    }
}
