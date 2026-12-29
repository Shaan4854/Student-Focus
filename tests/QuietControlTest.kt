package com.shaanguard.studyfocus

// The real QuietControl is exercised through a deterministic port; OS APIs are not mocked
// as proof of retail-device DND behavior.
private class FakeQuiet : QuietPort {
    var current:QuietRecord?=null
    val own=linkedMapOf<String,QuietRule>()
    var supportedV=true
    var accessV=true
    var readFails=false
    var bootV=1
    var elapsedV=100L
    var wallV=1_000_000L
    var creates=0
    var activates=0
    var removes=0
    var schedules=0
    var cancels=0
    var createFails=false
    var removeFails=false
    var scheduleFails=false
    var activateFails=false
    var revokeWhenActivating=false
    var saveFailsAt=0
    var saves=0
    override fun supported()=supportedV
    override fun access()=accessV
    override fun record()=current
    override fun save(record:QuietRecord?):Boolean{
        saves++
        if(saves==saveFailsAt)return false
        current=record;return true
    }
    override fun rules():List<QuietRule>{check(accessV&&!readFails);return own.values.toList()}
    override fun create(token:String):String?{
        creates++
        if(createFails)return null
        val id="rule-"+creates
        own[id]=QuietRule(id,token,false);return id
    }
    override fun activate(id:String,token:String):Boolean{
        activates++
        if(revokeWhenActivating){accessV=false;return false}
        if(activateFails)return false
        check(own[id]?.token==token);own[id]=QuietRule(id,token,true);return true
    }
    override fun remove(id:String,token:String):Boolean{
        removes++
        if(removeFails)return false
        check(own[id]?.token==token);own.remove(id);return true
    }
    override fun schedule(record:QuietRecord):Boolean{schedules++;return !scheduleFails}
    override fun cancel(token:String){cancels++}
    override fun boot()=bootV
    override fun elapsed()=elapsedV
    override fun wall()=wallV
}

fun main(){
    val a="10000000-0000-4000-8000-000000000001"
    val b="10000000-0000-4000-8000-000000000002"
    var count=0
    fun test(label:String,ok:Boolean){check(ok){label};count++}
    fun setup():Pair<FakeQuiet,QuietControl>{val f=FakeQuiet();return f to QuietControl(f)}
    run{
        val(f,c)=setup()
        test("ready",c.status().canStart)
        f.supportedV=false;test("Android <35 never starts",!c.start(a)&&f.creates==0)
        f.supportedV=true;f.accessV=false
        test("optional access, no activation",!c.start(a)&&f.creates==0)
        f.accessV=true;f.readFails=true;test("uncertain read no activation",!c.start(a)&&f.creates==0)
    }
    run{
        val(f,c)=setup();f.own["another"]=QuietRule("another",null,true)
        test("unrelated rule not treated as quiet",c.status().canStart)
        test("start rejected malformed token",!c.start("fake")&&f.creates==0)
        test("start once",c.start(a)&&f.creates==1&&f.schedules==1&&f.activates==1)
        test("active reflects system state",c.status().actual==true)
        test("duplicate cannot extend/restart silently",!c.start(b)&&f.creates==1)
        val saved=f.current!!;test("25 minute target",saved.targetElapsed-saved.started==QuietControl.DURATION)
        f.elapsedV+=QuietControl.DURATION-1;f.wallV+=QuietControl.DURATION-1
        c.expiry(a);test("early alarm never stops",f.removes==0)
        c.expiry(b);test("forged/old token no effect",f.removes==0)
        f.elapsedV+=1;f.wallV+=1
        c.expiry(b);test("expired stale token still no effect",f.removes==0)
        c.expiry(a);test("expiry removes only owned rule",f.current==null&&f.own.keys==setOf("another")&&f.removes==1)
        test("start second",c.start(b))
        c.expiry(a);test("old token cannot affect new rule",c.status().actual==true&&f.removes==1)
        test("manual stop preserves unrelated Android mode",c.stop()&&f.own.keys==setOf("another")&&f.current==null)
    }
    run{
        val(f,c)=setup();test("start",c.start(a));val id=f.current!!.id!!
        f.own[id]=QuietRule(id,a,false);c.reconcile()
        test("external user stop not automatically reversed",c.status().actual==false&&f.activates==1&&f.removes==0)
        f.own[id]=QuietRule(id,a,null);test("unknown status distinguished",c.status().actual==null)
        c.reconcile();test("unknown state never activated again",f.activates==1)
        f.own.remove(id);c.reconcile();test("user-deleted rule metadata cleared",f.current==null&&f.activates==1)
    }
    run{
        val(f,c)=setup();test("start",c.start(a))
        f.bootV=2;c.reconcile();test("reboot detection removes expired quiet",f.current==null&&f.removes==1&&f.activates==1)
        f.bootV=-1;test("unknown boot refuses activation",!c.start(b)&&f.activates==1)
    }
    run{
        val(f,c)=setup();test("start",c.start(a))
        f.wallV-=60_000;f.elapsedV+=QuietControl.DURATION;c.reconcile()
        test("wall rollback does not extend monotonic expiry",f.current==null)
    }
    run{
        val(f,c)=setup();f.createFails=true
        test("creation failure no activation",!c.start(a)&&f.current==null&&f.activates==0)
    }
    run{
        val(f,c)=setup();f.saveFailsAt=1
        test("durable intent failure prevents OS mutation",!c.start(a)&&f.creates==0&&f.activates==0)
    }
    run{
        val(f,c)=setup();f.saveFailsAt=2
        test("persist ID failure rolls back created rule",!c.start(a)&&f.own.isEmpty()&&f.activates==0&&f.current==null)
    }
    run{
        val(f,c)=setup();f.scheduleFails=true
        test("cannot schedule => never activate",!c.start(a)&&f.activates==0&&f.own.isEmpty()&&f.current==null)
    }
    run{
        val(f,c)=setup();f.activateFails=true
        test("activation failure rolls back rule",!c.start(a)&&f.own.isEmpty()&&f.current==null)
    }
    run{
        val(f,c)=setup();f.revokeWhenActivating=true
        test("revocation mid-start retains recovery record",!c.start(a)&&f.current?.token==a&&f.own.isNotEmpty())
        test("cannot claim stop while access revoked",!c.stop()&&f.current!=null)
        f.accessV=true;test("manual recovery after regrant",c.stop()&&f.current==null&&f.own.isEmpty())
    }
    run{
        val(f,c)=setup();test("start",c.start(a));f.removeFails=true
        test("failed remove preserves recovery",!c.stop()&&f.current!=null)
        f.removeFails=false;test("retry explicit stop works",c.stop()&&f.current==null)
    }
    run{
        val(f,c)=setup();test("start",c.start(a));val id=f.current!!.id!!
        f.own[id]=QuietRule(id,null,true)
        test("unverified marker never removed",!c.stop()&&f.removes==0&&f.current!=null)
        c.reconcile();test("resume does not touch unknown ownership",f.removes==0&&f.activates==1)
    }
    run{
        val(f,c)=setup();f.own["orphan"]=QuietRule("orphan",a,true)
        f.own["other"]=QuietRule("other",null,true);c.reconcile()
        test("orphan recovery limited to exact feature rule",f.own.keys==setOf("other")&&f.removes==1&&f.activates==0)
    }
    run{
        val(f,c)=setup();f.current=QuietRecord(a,null,1,100,1000,1_001_000);f.own["pending"]=QuietRule("pending",a,false)
        c.reconcile();test("interrupted create cleaned, not activated",f.removes==1&&f.activates==0&&f.current==null)
    }
    run{
        val(f,c)=setup();f.supportedV=false
        test("reset on unsupported device harmless",c.stopForReset()&&f.removes==0)
        f.supportedV=true;f.accessV=false
        test("reset without known rule or access harmless",c.stopForReset()&&f.removes==0)
        f.accessV=true;test("reset scenario start",c.start(a));f.accessV=false
        test("reset cannot pretend revoked rule stopped",!c.stopForReset()&&f.current!=null&&f.removes==0)
        f.accessV=true;f.readFails=true
        test("reset cannot hide unreadable rule",!c.stopForReset()&&f.current!=null)
        f.readFails=false;test("reset verified own rule only",c.stopForReset()&&f.current==null&&f.own.isEmpty())
    }
    run{
        test("disabled rule can't be active",QuietControl.readActivation(false,false,1)==false)
        test("legacy raw true may be snoozed",QuietControl.readActivation(true,false,1)==null)
        test("legacy raw false uncertain too",QuietControl.readActivation(true,false,0)==null)
        test("user-managed actual true",QuietControl.readActivation(true,true,1)==true)
        test("user-managed actual false",QuietControl.readActivation(true,true,0)==false)
        test("unknown and error never active",QuietControl.readActivation(true,true,2)==null&&QuietControl.readActivation(true,true,3)==null)
    }
    println("PASS $count quiet-mode controller assertions")
}
