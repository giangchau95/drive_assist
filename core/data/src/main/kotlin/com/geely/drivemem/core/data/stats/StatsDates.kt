package com.geely.drivemem.core.data.stats

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Local-calendar date helpers shared by the stats screens (dates are "yyyy-MM-dd"). */
object StatsDates {
    private val EN = Locale("en", "US")

    fun dayFormat() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun format(ms: Long): String = dayFormat().format(Date(ms))

    fun calendar(day: String): Calendar {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        try {
            cal.time = dayFormat().parse(day)!!
        } catch (_: Exception) {
        }
        return cal
    }

    /** Local midnight of [day] and of the next day. */
    fun bounds(day: String): Pair<Long, Long> {
        val cal = calendar(day)
        val start = cal.timeInMillis
        cal.add(Calendar.DAY_OF_MONTH, 1)
        return start to cal.timeInMillis
    }

    fun addDays(day: String, days: Int): String {
        val cal = calendar(day)
        cal.add(Calendar.DAY_OF_MONTH, days)
        return dayFormat().format(cal.time)
    }

    /** [from]..[to] inclusive, oldest first; at most [max] days (the latest ones). */
    fun daysBetween(from: String, to: String, max: Int = 400): List<String> {
        if (from > to) return listOf(to)
        val out = ArrayList<String>()
        var d = to
        while (out.size < max) {
            out += d
            if (d <= from) break
            d = addDays(d, -1)
        }
        return out.asReversed()
    }

    /** Monday..Sunday of the week containing [day]. */
    fun weekDates(day: String): List<String> {
        val cal = calendar(day)
        cal.firstDayOfWeek = Calendar.MONDAY
        cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        val fmt = dayFormat()
        return List(7) { fmt.format(cal.time).also { cal.add(Calendar.DAY_OF_MONTH, 1) } }
    }

    fun monthDates(day: String): List<String> {
        val cal = calendar(day)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        val count = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val fmt = dayFormat()
        return List(count) { fmt.format(cal.time).also { cal.add(Calendar.DAY_OF_MONTH, 1) } }
    }

    fun shortLabel(day: String): String = try {
        SimpleDateFormat("d/M", Locale.US).format(dayFormat().parse(day)!!)
    } catch (_: Exception) {
        day
    }

    fun displayDate(day: String): String = try {
        if (com.geely.drivemem.core.model.AppLanguage.current == com.geely.drivemem.core.model.AppLanguage.Vietnamese) {
            val c = calendar(day)
            VI_WEEKDAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + ", ${c.get(Calendar.DAY_OF_MONTH)} tháng ${c.get(Calendar.MONTH) + 1}"
        } else SimpleDateFormat("EEEE, MMMM d", EN).format(dayFormat().parse(day)!!).replaceFirstChar { it.uppercase() }
    } catch (_: Exception) {
        day
    }

    fun weekLabel(dates: List<String>): String = try {
        val f = SimpleDateFormat(com.geely.drivemem.core.model.tx("MMM d", "d/M"), EN)
        val p = dayFormat()
        f.format(p.parse(dates.first())!!) + " - " + f.format(p.parse(dates.last())!!)
    } catch (_: Exception) {
        dates.first() + " - " + dates.last()
    }

    fun monthLabel(day: String): String =
        if (com.geely.drivemem.core.model.AppLanguage.current == com.geely.drivemem.core.model.AppLanguage.Vietnamese) {
            "Tháng " + SimpleDateFormat("M/yyyy", EN).format(calendar(day).time)
        } else SimpleDateFormat("MMMM yyyy", EN).format(calendar(day).time).replaceFirstChar { it.uppercase() }

    /** Sunday first, as Calendar.DAY_OF_WEEK counts. */
    private val VI_WEEKDAYS = listOf("Chủ nhật", "Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy")

    fun timeLabel(ms: Long): String = SimpleDateFormat("HH:mm", Locale.US).format(Date(ms))

    /** "1h 05m" or "12m". */
    fun duration(startMs: Long, endMs: Long): String {
        val s = maxOf(0L, (endMs - startMs) / 1000)
        val h = s / 3600
        val m = (s % 3600) / 60
        return if (h > 0) "${h}h ${if (m < 10) "0" else ""}${m}m" else "${m}m"
    }
}
