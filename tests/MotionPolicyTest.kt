package com.shaanguard.studyfocus

fun main(){
    var checks=0
    fun expect(ok:Boolean,why:String){check(ok){why};checks++}
    for(q in listOf(null,"high","balanced","light","unknown")){
        for(legacy in listOf(false,true))
            for(lowRam in listOf(false,true))
                for(saver in listOf(false,true))
                    for(reduce in listOf(false,true))
                        for(system in listOf(false,true)){
                            val p=MotionPolicy.resolve(q,legacy,lowRam,saver,reduce,system)
                            expect(p.reduced==(reduce||!system),"System and user reduced motion agree")
                            expect(p.animate==(!p.lightRendering&&!p.reduced),"Every decorative animation is gated")
                            expect((p.tier==RenderTier.SAVER)==saver,"Saver overrides any quality")
                            if(!saver&&(lowRam||legacy||q=="light"))expect(p.tier==RenderTier.LIGHT,"Low-RAM/legacy Light override")
                            if(!saver&&!lowRam&&!legacy&&q=="high")expect(p.tier==RenderTier.HIGH,"Preserve requested quality")
                            for(k in MotionKind.values()){
                                val ms=MotionPolicy.duration(k,p)
                                expect((ms==0L)==!p.animate,"Motion off snaps final, no delay or animator")
                                expect(ms in 0L..350L,"Finite bounded motion token")
                            }
                            for(height in listOf(48,56,80,100,126,150,176,220)){
                                val sample=MotionPolicy.sample(height,p)
                                expect(sample in setOf(1,2,4),"Only supported power-of-two samples")
                                if(height<=56)expect(sample==4,"Thumbs don't allocate full artwork")
                                if(p.lightRendering)expect(sample>=2,"Light/Saver never decode full artwork")
                            }
                        }
    }
    val high=MotionPolicy.resolve("high",false,false,false,false,true)
    val normal=MotionPolicy.resolve("balanced",false,false,false,false,true)
    val reduced=MotionPolicy.resolve("high",false,false,false,true,true)
    expect(MotionPolicy.sample(110,high)<MotionPolicy.sample(110,normal),"High differs from Balanced for medium art")
    expect(MotionPolicy.sample(110,high)==MotionPolicy.sample(110,reduced),"Reduce Motion preserves static quality")
    expect(MotionPolicy.duration(MotionKind.PRESS,normal)==80L,"Immediate press")
    expect(MotionPolicy.duration(MotionKind.RELEASE,normal)==150L,"Fast release")
    expect(MotionPolicy.duration(MotionKind.COMPLETE,normal)==300L,"Completion bounded")
    expect(MotionPolicy.accentKind(MotionReason.PRESET)==MotionKind.SELECTION,"Real preset event")

    val seq=MotionSequence()
    repeat(2000){
        val first=seq.begin();val second=seq.begin()
        expect(!seq.current(first)&&!seq.finish(first),"Stale animation may not settle a fresh destination")
        expect(seq.current(second)&&seq.finish(second),"Most recent animation finishes once")
        expect(!seq.finish(second),"Completion callback duplicate ignored")
        val third=seq.begin();seq.cancel()
        expect(!seq.current(third)&&!seq.finish(third),"Hide, detach or runtime policy cancellation invalidates callback")
    }

    val queue=SceneDecodeQueue<Int>(3,2)
    fun offer(key:String,v:Int)=queue.offer(key,v){a,b->a==b}
    expect(offer("art/1",1)&&offer("art/1",1),"Repeated identical request is coalesced")
    expect(queue.keyCount()==1&&queue.targetCount()==1,"No duplicate queued work")
    expect(queue.next()=="art/1","One drain picks unique key")
    expect(offer("art/1",2),"Same key arriving during decode shares result")
    expect(!offer("art/1",3),"Weak watcher fanout cap")
    expect(offer("art/2",4)&&offer("new/2",5),"Additional keys within cap")
    expect(!offer("over-cap/1",6),"Unique queued-key cap")
    queue.remove{it==2||it==4}
    expect(queue.targetCount()==2&&queue.keyCount()==2,"Detached/obsolete waiting targets removed")
    expect(queue.finish("art/1")==listOf(1),"In-flight decode returns only surviving generation")
    expect(queue.next()=="new/2","Canceled pending job never decoded")
    queue.remove{it==5}
    expect(queue.finish("new/2").isEmpty(),"Canceled in-flight output has no listener")
    expect(queue.next()==null&&queue.keyCount()==0,"No permanent idle worker/drain work")

    // Worst-case burst of repeated refreshes: bounded key count and coalesced snapshots.
    val burst=SceneDecodeQueue<Int>(30,32)
    repeat(3000){i->
        val key="scene/${i%30}"
        expect(burst.offer(key,i%60){a,b->a==b},"Coalescing matches repeated view/key")
    }
    expect(burst.keyCount()==30&&burst.targetCount()<=60,"3,000 burst requests cap at finite keys/targets")
    var decoded=0
    while(true){val key=burst.next()?:break;burst.finish(key);decoded++}
    expect(decoded==30,"At most one actual decode per unique key in synthetic burst")
    println("MOTION POLICY / INTERRUPTIONS / SCENE QUEUE PASS: $checks assertions")
}
