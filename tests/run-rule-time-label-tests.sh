#!/usr/bin/env bash
set -euo pipefail
# The single-line production formatter is pure Java time. Extract it unchanged except
# for substituting a specific date for LocalDate.now() in the baseline expression.
# No system time, application data or Android device changes.
P="$(realpath "${1:-$(dirname "$0")/..}")"
K="${KOTLIN_CLI_JARS:?Pass pinned Kotlin compiler directory}"
LIB="$K/kotlin-stdlib-2.1.20.jar"
S="$P/app/src/main/java/com/shaanguard/studyfocus"
W=$(mktemp -d)
trap 'rm -f "$W/Label.kt" "$W/test.jar"; rmdir "$W"' EXIT
python3 - "$S/MainActivity.kt" "$W/Label.kt" <<'PY'
from pathlib import Path
import re,sys
source=Path(sys.argv[1]).read_text()
match=re.search(r'^    private fun stamp\(t:LocalTime\)=(.*)$',source,re.M)
if not match: raise SystemExit('Update test harness if stamp formatter is no longer a single-expression function')
expr=match.group(1).replace("LocalDate.now()", "today")
Path(sys.argv[2]).write_text('''package com.shaanguard.studyfocus
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.TimeZone
@Suppress("UNUSED_PARAMETER")
fun stamp(t:LocalTime,today:LocalDate)='''+expr+'''
fun main(){
    Locale.setDefault(Locale.US)
    TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
    val spring=LocalDate.parse("2027-03-14")
    val t=LocalTime.of(2,30)
    val actual=Rules.nextBoundary(Rule(packageName="org.fixture.app",mode="BLOCK",startMinute=150,endMinute=240,daysMask=127),
        spring.atTime(23,0).atZone(ZoneId.systemDefault()))
    check(actual?.toLocalDate()==spring.plusDays(1)&&actual?.toLocalTime()==t)
    val displayed=stamp(t,spring)
    println("Stored start minute 150 -> actual next boundary $actual; UI label $displayed")
    check(displayed.replace('\\u202f',' ').replace('\\u00a0',' ')=="2:30 AM") {
        "Configured local time was changed by today's DST gap"
    }
    println("PASS exact production label expression")
}
''')
PY
java -XX:ActiveProcessorCount=2 -Xmx512m -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 1.8 -classpath "$LIB" -d "$W/test.jar" "$S/Core.kt" "$W/Label.kt"
java -cp "$W/test.jar:$LIB" com.shaanguard.studyfocus.LabelKt
