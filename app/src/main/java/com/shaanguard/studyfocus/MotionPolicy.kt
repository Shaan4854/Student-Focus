package com.shaanguard.studyfocus

/** Rendering detail and permission to use decorative motion are orthogonal. */
enum class RenderTier { HIGH, BALANCED, LIGHT, SAVER }
enum class MotionKind { PRESS, RELEASE, SELECTION, NAVIGATION, ENTER, START, PHASE, COMPLETE }
enum class MotionReason { PRESET, START, PHASE, COMPLETE }

data class MotionProfile(val tier:RenderTier,val reduced:Boolean) {
    val lightRendering get()=tier==RenderTier.LIGHT||tier==RenderTier.SAVER
    val animate get()=!lightRendering&&!reduced
    val label:String get()=when(tier){
        RenderTier.HIGH->"High quality"
        RenderTier.BALANCED->"Balanced"
        RenderTier.LIGHT->"Light rendering"
        RenderTier.SAVER->"Battery Saver"
    }
}

/** Deterministic and allocation-light policy, independent of View or Android services. */
object MotionPolicy {
    const val PREF_QUALITY="motion_quality"
    const val PREF_REDUCE="reduce_motion"
    const val PREF_HAPTICS="haptics_enabled"
    fun resolve(quality:String?,legacyEconomy:Boolean,lowRam:Boolean,saver:Boolean,
                reduce:Boolean,systemAnimators:Boolean):MotionProfile{
        val tier=when{
            saver->RenderTier.SAVER
            lowRam||legacyEconomy||quality=="light"->RenderTier.LIGHT
            quality=="high"->RenderTier.HIGH
            else->RenderTier.BALANCED
        }
        return MotionProfile(tier,reduce||!systemAnimators)
    }
    fun duration(kind:MotionKind,profile:MotionProfile):Long {
        if(!profile.animate)return 0L
        return when(kind){
            MotionKind.PRESS->80L
            MotionKind.RELEASE->150L
            MotionKind.SELECTION->160L
            MotionKind.NAVIGATION->200L
            MotionKind.ENTER->150L
            MotionKind.START->220L
            MotionKind.PHASE->190L
            MotionKind.COMPLETE->300L
        }
    }
    fun sample(heightDp:Int,profile:MotionProfile):Int=when{
        heightDp<=56->4
        profile.lightRendering&&heightDp<=100->4
        profile.lightRendering->2
        profile.tier==RenderTier.HIGH&&heightDp>96->1
        heightDp<=126->2
        else->1
    }
    fun accentKind(reason:MotionReason)=when(reason){
        MotionReason.PRESET->MotionKind.SELECTION
        MotionReason.START->MotionKind.START
        MotionReason.PHASE->MotionKind.PHASE
        MotionReason.COMPLETE->MotionKind.COMPLETE
    }
}

/** Only the newest finite request may settle a View; old completion callbacks do nothing. */
internal class MotionSequence {
    private var sequence=0L
    private var active:Long?=null
    fun begin():Long { val id=++sequence;active=id;return id }
    fun current(id:Long)=active==id
    fun finish(id:Long):Boolean{
        if(!current(id))return false
        active=null;return true
    }
    fun cancel(){active=null}
}
