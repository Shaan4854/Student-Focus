package com.shaanguard.studyfocus

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Synthetic wall and elapsed clocks; production logic unchanged apart from these inputs. */
object FixtureClock {
    var wall=Instant.parse("2026-01-01T12:00:00Z").toEpochMilli()
    var elapsed=100_000L
    var bootCount=10
    fun advance(ms:Long){wall+=ms;elapsed+=ms}
    fun day():LocalDate=Instant.ofEpochMilli(wall).atZone(ZoneId.systemDefault()).toLocalDate()
}
