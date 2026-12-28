package com.shaanguard.studyfocus

/** Exercise the production pure selection validator; Android SDK stubs only resolve UI types. */
fun main() {
    val expected=listOf("orbit","paper","koi","signal","after","pop")
    check(UiKit.STYLES==expected)
    check(UiKit.THEME_KEY=="theme_style")
    for(id in expected) check(UiKit.validateStyle(id)==id)
    for(id in listOf(null,"","none","Paper","paper ","THEME_STYLE","legacy","../../", "orbit\u0000", "🎨"))
        check(UiKit.validateStyle(id)=="orbit") { "Invalid/missing style must return original baseline: $id" }
    println("PASS 18 production-validator checks: 6 recognized themes, 10 invalid/missing fallback, ordered chooser and stable preference key.")
}
