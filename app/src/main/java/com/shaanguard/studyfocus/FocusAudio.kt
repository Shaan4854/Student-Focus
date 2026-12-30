package com.shaanguard.studyfocus

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.LinearLayout

/** Exactly one page-bound player; Android decodes local assets. No service, wake lock,
 * audio capture, network, sync, timer or automatic restart. */
internal class FocusAudioRoom(private val activity:MainActivity):LinearLayout(activity) {
    var onHidden:(()->Unit)?=null
    private var listening=false
    private val lifecycle=object:Application.ActivityLifecycleCallbacks {
        override fun onActivityPaused(a:Activity){if(a===activity)onHidden?.invoke()}
        override fun onActivityStopped(a:Activity){if(a===activity)onHidden?.invoke()}
        override fun onActivityDestroyed(a:Activity){if(a===activity)onHidden?.invoke()}
        override fun onActivityResumed(a:Activity){}
        override fun onActivityCreated(a:Activity,state:Bundle?){}
        override fun onActivityStarted(a:Activity){}
        override fun onActivitySaveInstanceState(a:Activity,state:Bundle){}
    }
    fun available()=activity.focusAudioResumed()&&isAttachedToWindow&&isShown&&windowVisibility==View.VISIBLE&&hasWindowFocus()&&!activity.isFinishing&&!activity.isDestroyed
    override fun onAttachedToWindow(){
        super.onAttachedToWindow()
        if(!listening){activity.application.registerActivityLifecycleCallbacks(lifecycle);listening=true}
    }
    override fun onVisibilityAggregated(isVisible:Boolean){
        super.onVisibilityAggregated(isVisible)
        if(!isVisible)onHidden?.invoke()
    }
    override fun onWindowFocusChanged(hasWindowFocus:Boolean){
        super.onWindowFocusChanged(hasWindowFocus)
        if(!hasWindowFocus)onHidden?.invoke()
    }
    override fun onDetachedFromWindow(){
        onHidden?.invoke()
        if(listening){activity.application.unregisterActivityLifecycleCallbacks(lifecycle);listening=false}
        super.onDetachedFromWindow()
    }
}

internal class FocusAudioPlayer(
    private val room:FocusAudioRoom,
    private val onPhase:(FocusAudioGate.Phase)->Unit,
    private val afterHidden:()->Unit,
    private val onError:(String)->Unit
) {
    private val gate=FocusAudioGate()
    private val manager=room.context.getSystemService(AudioManager::class.java)
    private val attrs=AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private val main=Handler(Looper.getMainLooper())
    // Listen only during this explicit play attempt. A route warning is independent of focus loss.
    private var routeReceiver:BroadcastReceiver?=null
    private var player:MediaPlayer?=null
    private var focus:AudioFocusRequest?=null
    private var gain=FocusAudioGate.volume(FocusAudioGate.DEFAULT_VOLUME)
    val phase get()=gate.phase

    init { room.onHidden={stop();afterHidden()} }
    fun volume(value:Int){
        gain=FocusAudioGate.volume(value)
        if(phase==FocusAudioGate.Phase.PLAYING)
            runCatching { player?.setVolume(gain,gain) }.onFailure { stop() }
    }
    fun stop(){
        val wasActive=phase!=FocusAudioGate.Phase.IDLE
        gate.stop()
        val receiver=routeReceiver;routeReceiver=null
        if(receiver!=null)runCatching{room.context.unregisterReceiver(receiver)}
        val old=player;player=null
        runCatching{old?.release()}
        val request=focus;focus=null
        if(request!=null)runCatching{manager?.abandonAudioFocusRequest(request)}
        if(wasActive)onPhase(phase)
    }
    /** Only called by the Play control. Choosing a different sound or coming back to the
     * activity cannot call this method. Async preparation is invalidated on visibility loss. */
    fun play(resource:Int){
        val ticket=gate.begin(room.available())?:return
        onPhase(phase)
        try{
            val audio=manager?:error("Audio manager unavailable")
            val request=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs).setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener({change->
                    if(change<0&&gate.current(ticket))stop()
                },main).build()
            if(audio.requestAudioFocus(request)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
                stop();onError("Audio is busy. Try again when you’re ready.");return
            }
            focus=request
            val receiver=object:BroadcastReceiver(){
                override fun onReceive(context:Context,intent:Intent){
                    if(intent.action==AudioManager.ACTION_AUDIO_BECOMING_NOISY&&gate.current(ticket))stop()
                }
            }
            val filter=IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            if(Build.VERSION.SDK_INT>=33)room.context.registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED)
            else room.context.registerReceiver(receiver,filter)
            routeReceiver=receiver
            val p=MediaPlayer()
            player=p
            p.setAudioAttributes(attrs)
            val file=room.resources.openRawResourceFd(resource)?:error("Audio asset unavailable")
            file.use{p.setDataSource(it.fileDescriptor,it.startOffset,it.length)}
            p.setOnErrorListener{failed,_,_->
                if(gate.current(ticket)&&player===failed){
                    stop();onError("Audio couldn’t start. Your timer is unaffected.")
                }
                true
            }
            p.setOnPreparedListener{ready->
                if(gate.current(ticket)&&player===ready){
                    if(!gate.ready(ticket,room.available()))stop()
                    else try{
                        ready.isLooping=true
                        ready.setVolume(gain,gain)
                        ready.start();onPhase(phase)
                    }catch(_:Exception){stop();onError("Audio couldn’t start. Your timer is unaffected.")}
                }
            }
            p.prepareAsync()
        }catch(_:Exception){stop();onError("Audio couldn’t start. Your timer is unaffected.")}
    }
}
