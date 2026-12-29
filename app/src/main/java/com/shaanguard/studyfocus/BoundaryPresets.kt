package com.shaanguard.studyfocus

/** Editable schedule drafts; no permissions, writes or enforcement happen when selecting a preset. */
internal object BoundaryPresets {
    data class Draft(val focusOnly:Boolean,val window:Boolean,val start:Int,val end:Int,val days:Int) {
        val valid get() = days in 1..127 && start in 0..1439 && end in 0..1439 &&
            (!window || start != end)
        val overnight get()=window && end < start
        fun windowText(format:(Int)->String):String =
            if (!window) "all day" else if(start==end) "choose different times"
            else format(start)+"–"+format(end)+(if(overnight) " (+1 day)" else "")
        fun summary(daysLabel:String,format:(Int)->String):String =
            "$daysLabel · ${windowText(format)}"+(if(focusOnly)" · during active study" else "")
        fun apply(rule:Rule):Rule {
            require(valid)
            return rule.copy(duringFocus=focusOnly,startMinute=if(window)start else 0,
                endMinute=if(window)end else 0,daysMask=days)
        }
    }
    data class Template(val title:String,val draft:Draft)
    val duringStudy = Template("During study",Draft(true,false,9*60,17*60,127))
    val morning = Template("Morning",Draft(false,true,6*60,9*60,127))
    val bedtime = Template("Bedtime",Draft(false,true,22*60,7*60,127))
    val templates = listOf(duringStudy,morning,bedtime)
    fun fromRule(rule:Rule?):Draft = rule?.let {
        val hasWindow=it.startMinute!=it.endMinute
        Draft(it.duringFocus,hasWindow,if(hasWindow)it.startMinute else 9*60,
            if(hasWindow)it.endMinute else 17*60,it.daysMask)
    }?:Draft(false,false,9*60,17*60,127)
}
