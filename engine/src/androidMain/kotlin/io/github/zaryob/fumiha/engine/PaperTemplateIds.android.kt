package io.github.zaryob.fumiha.engine

import java.time.LocalDate

fun CalendarDate.toLocalDate(): LocalDate = LocalDate.of(year, month, day)

fun LocalDate.toCalendarDate(): CalendarDate = CalendarDate(year, monthValue, dayOfMonth)

/** [count] planner pages in a row, from the day or week of [start]. */
fun datedTemplates(kind: DatedPlanner, start: LocalDate, count: Int): List<String> =
    datedTemplates(kind, start.toCalendarDate(), count)
