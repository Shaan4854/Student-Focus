package com.shaanguard.studyfocus

/** Bounded, coalescing request book. Caller synchronizes operations; one drain worker
 * takes keys, each key has a capped list of weak request targets. No timer/polling. */
internal class SceneDecodeQueue<T>(private val maxKeys:Int,private val maxTargets:Int) {
    private data class Job<T>(val targets:MutableList<T> = mutableListOf(),var running:Boolean=false)
    private val jobs=linkedMapOf<String,Job<T>>()
    fun offer(key:String,target:T,equal:(T,T)->Boolean):Boolean{
        val job=jobs[key]?:run{
            if(jobs.size>=maxKeys)return false
            Job<T>().also{jobs[key]=it}
        }
        if(job.targets.any{equal(it,target)})return true
        if(job.targets.size>=maxTargets)return false
        job.targets.add(target)
        return true
    }
    fun remove(drop:(T)->Boolean){
        val it=jobs.entries.iterator()
        while(it.hasNext()){
            val job=it.next().value
            job.targets.removeAll(drop)
            if(job.targets.isEmpty()&&!job.running)it.remove()
        }
    }
    fun next():String?{
        val e=jobs.entries.firstOrNull{!it.value.running&&it.value.targets.isNotEmpty()}?:return null
        e.value.running=true
        return e.key
    }
    fun finish(key:String):List<T> = jobs.remove(key)?.targets?.toList().orEmpty()
    fun hasTargets(key:String)=jobs[key]?.targets?.isNotEmpty()==true
    fun hasWaiting()=jobs.values.any{!it.running&&it.targets.isNotEmpty()}
    fun keyCount()=jobs.size
    fun targetCount()=jobs.values.sumOf{it.targets.size}
}
