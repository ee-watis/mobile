package ua.kpi.ecodim.domain

import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val UK: Locale = Locale.forLanguageTag("uk-UA")
private val TIME = DateTimeFormatter.ofPattern("HH:mm")
private val DATE_TIME = DateTimeFormatter.ofPattern("dd.MM HH:mm")
private val MONTHS = listOf("січень", "лютий", "березень", "квітень", "травень", "червень",
    "липень", "серпень", "вересень", "жовтень", "листопад", "грудень")

fun Double.fmt(decimals: Int = 1): String {
    val s = String.format(UK, "%,.${decimals}f", this)
    // щоб округлення -0,04 не показувалося як «-0,0»
    return if (s.startsWith("-") && s.none { it in '1'..'9' }) s.drop(1) else s.replace('-', '−')
}

fun Double.fmtSigned(decimals: Int = 1): String = (if (this > 0) "+" else "") + fmt(decimals)
fun ZonedDateTime.time(): String = format(TIME)
fun ZonedDateTime.dateTime(): String = format(DATE_TIME)
fun YearMonth.title(): String = "${MONTHS[monthValue - 1]} $year"
fun YearMonth.short(): String = MONTHS[monthValue - 1].take(3)
