package com.shaanguard.studyfocus

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.os.PowerManager
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import java.util.WeakHashMap
import kotlin.math.min

/** All new UI motion is optional, finite and independent of functional commits.
 * Native View property animation keeps layout stable. Owner calls stopAll on hide/pause. */
class NativeMotion(context:Context,private val style:String,private val color:Int) {
    private val prefs=FocusStore.get(context).prefs
    private val lowRam=context.getSystemService(ActivityManager::class.java)?.isLowRamDevice?:true
    private val power=context.getSystemService(PowerManager::class.java)
    private val density=context.resources.displayMetrics.density
    private val ease=PathInterpolator(.2f,0f,0f,1f)
    private data class Pose(val alpha:Float=1f,val x:Float=0f,val y:Float=0f,
                           val sx:Float=1f,val sy:Float=1f,val rotation:Float=0f) {
        fun apply(v:View){
            v.alpha=alpha;v.translationX=x;v.translationY=y;v.scaleX=sx;v.scaleY=sy;v.rotation=rotation
        }
    }
    private data class Track(val sequence:MotionSequence,val id:Long,val resting:Pose)
    private data class OverlayRun(val animator:ValueAnimator,val drawable:PulseAccent)
    private val sequences=WeakHashMap<View,MotionSequence>()
    private val tracks=WeakHashMap<View,Track>()
    private val installed=WeakHashMap<View,Boolean>()
    private val touchInstalled=WeakHashMap<View,Boolean>()
    private val pressed=WeakHashMap<View,Boolean>()
    private val pulses=WeakHashMap<View,OverlayRun>()
    private val attach=object:View.OnAttachStateChangeListener{
        override fun onViewAttachedToWindow(v:View){}
        override fun onViewDetachedFromWindow(v:View){cancel(v);if(pressed.remove(v)!=null)Pose().apply(v)}
    }

    fun profile():MotionProfile=MotionPolicy.resolve(
        runCatching{prefs.getString(MotionPolicy.PREF_QUALITY,"balanced")}.getOrNull(),
        runCatching{prefs.getBoolean("economy",false)}.getOrDefault(false),
        lowRam,power?.isPowerSaveMode?:true,
        runCatching{prefs.getBoolean(MotionPolicy.PREF_REDUCE,false)}.getOrDefault(false),
        ValueAnimator.areAnimatorsEnabled())

    private fun visible(v:View)=v.isAttachedToWindow&&v.isShown&&v.windowVisibility==View.VISIBLE&&v.hasWindowFocus()
    private fun observe(v:View){if(installed.put(v,true)==null)v.addOnAttachStateChangeListener(attach)}
    private fun stopPulse(v:View){
        val old=pulses.remove(v)?:return
        old.animator.removeAllUpdateListeners();old.animator.removeAllListeners();old.animator.cancel()
        v.overlay.remove(old.drawable)
    }
    /** Snap to defined resting state only when cancellation cannot be continued visually. */
    fun cancel(v:View){
        val old=tracks.remove(v)
        sequences[v]?.cancel()
        // View.animate() creates/caches an animator even for an untouched view.
        // Only cancel an animation this motion owner actually started.
        if(old!=null)v.animate().withEndAction(null).cancel()
        old?.resting?.apply(v)
        stopPulse(v)
        if(pressed.remove(v)!=null)Pose().apply(v)
    }
    fun stopAll(){
        (tracks.keys.toList()+pulses.keys.toList()+pressed.keys.toList()).distinct().forEach(::cancel)
    }

    private fun tween(v:View,kind:MotionKind,to:Pose,rest:Pose=to){
        // Invalidate older completion before canceling; move from the current
        // presentation. No property animator or new sequence for a snapped state.
        val old=tracks.remove(v)
        old?.sequence?.cancel()
        if(old!=null)v.animate().withEndAction(null).cancel()
        val time=MotionPolicy.duration(kind,profile())
        if(time==0L||!visible(v)){
            sequences[v]?.cancel();rest.apply(v);return
        }
        observe(v)
        val seq=sequences.getOrPut(v){MotionSequence()}
        val id=seq.begin()
        tracks[v]=Track(seq,id,rest)
        v.animate().alpha(to.alpha).translationX(to.x).translationY(to.y)
            .scaleX(to.sx).scaleY(to.sy).rotation(to.rotation)
            .setDuration(time).setInterpolator(ease).withEndAction{
                val current=tracks[v]
                if(current?.id==id&&current.sequence.finish(id)){
                    tracks.remove(v);to.apply(v)
                }
            }.start()
    }

    fun animate(view:View,kind:MotionKind,alpha:Float=1f,translationX:Float=0f,
                translationY:Float=0f,scaleX:Float=1f,scaleY:Float=1f,rotation:Float=0f){
        tween(view,kind,Pose(alpha,translationX,translationY,scaleX,scaleY,rotation))
    }
    /** Explicit navigation entry only. No attach/default-state animation. */
    fun enter(view:View){
        if(!profile().animate||!visible(view))return
        view.alpha=.85f
        animate(view,MotionKind.ENTER)
    }

    /** Ripple is native; touch observer never consumes input or changes click/keyboard actions. */
    fun tactile(view:View){
        if(touchInstalled.put(view,true)!=null)return
        observe(view)
        view.stateListAnimator=null
        view.setOnTouchListener{v,e->
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN->if(v.isEnabled&&profile().animate&&visible(v)){
                    pressed[v]=true;tween(v,MotionKind.PRESS,Pose(sx=.98f,sy=.98f),Pose())
                }
                MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->if(pressed.remove(v)!=null)
                    tween(v,MotionKind.RELEASE,Pose())
            }
            false
        }
    }
    /** Theme-specific visual acknowledgment; call only from a real event after state commit. */
    fun accent(view:View,reason:MotionReason){
        val profile=profile()
        if(!profile.animate||!visible(view)){cancel(view);return}
        val kind=MotionPolicy.accentKind(reason)
        if(style in setOf("koi","signal","after")){
            pulse(view,kind);return
        }
        val wasMoving=tracks.containsKey(view)
        if(!wasMoving)when(style){
            "orbit"->Pose(sx=.975f,sy=.975f,rotation=-3.5f).apply(view)
            "paper"->Pose(x=-5*density,y=density,rotation=-1.5f).apply(view)
            "pop"->Pose(x=-density,y=2*density,sx=.97f,sy=.97f).apply(view)
        }
        tween(view,kind,Pose())
    }

    private fun pulse(v:View,kind:MotionKind){
        if(v.width<=0||v.height<=0)return
        observe(v);stopPulse(v)
        val time=MotionPolicy.duration(kind,profile())
        if(time==0L)return
        val effect=PulseAccent(style,color,density)
        effect.setBounds(0,0,v.width,v.height)
        val animation=ValueAnimator.ofFloat(0f,1f)
        pulses[v]=OverlayRun(animation,effect)
        v.overlay.add(effect)
        animation.duration=time
        animation.interpolator=ease
        animation.addUpdateListener{
            if(!visible(v)){stopPulse(v);return@addUpdateListener}
            effect.progress=it.animatedValue as Float
        }
        animation.addListener(object:android.animation.AnimatorListenerAdapter(){
            override fun onAnimationEnd(animator:android.animation.Animator){if(pulses[v]?.animator===animator)stopPulse(v)}
        })
        animation.start()
    }

    /** A single bounded Canvas accent (no particles, layout or persistent invalidation). */
    private class PulseAccent(val theme:String,val color:Int,val density:Float):Drawable(){
        private val p=Paint(Paint.ANTI_ALIAS_FLAG)
        var progress=0f
            set(value){field=value;invalidateSelf()}
        override fun draw(c:Canvas){
            val w=bounds.width().toFloat();val h=bounds.height().toFloat()
            if(w<=0||h<=0)return
            val fade=1f-progress
            p.color=color
            when(theme){
                "koi"->{
                    p.style=Paint.Style.STROKE;p.strokeWidth=density*1.4f
                    p.alpha=(110*fade).toInt()
                    val r=min(w,h)*(.12f+.31f*progress)
                    c.drawCircle(w*.82f,h*.30f,r,p)
                    p.alpha=(58*fade).toInt()
                    c.drawCircle(w*.82f,h*.30f,r*.68f,p)
                }
                "signal"->{
                    p.style=Paint.Style.STROKE;p.strokeCap=Paint.Cap.ROUND;p.strokeWidth=2*density
                    p.alpha=(150*fade).toInt()
                    // Decorative short status sweep, not a fabricated target/progress value.
                    val x=w*.18f+progress*w*.45f
                    c.drawLine(x,h*.90f,(x+min(w*.14f,24*density)).coerceAtMost(w),h*.90f,p)
                }
                else->{
                    p.style=Paint.Style.FILL;p.alpha=(150*fade).toInt()
                    val size=3*density
                    c.drawRect(w-size*3,h*.12f,w-size,h*.12f+size,p)
                }
            }
        }
        override fun setAlpha(alpha:Int){}
        override fun setColorFilter(filter:ColorFilter?){}
        @Deprecated("Legacy Drawable opacity")override fun getOpacity()=PixelFormat.TRANSLUCENT
    }
}
