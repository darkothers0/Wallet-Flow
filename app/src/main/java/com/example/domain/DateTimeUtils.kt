package com.example.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class TimeWindow(val label: String) {
    SEVEN_DAYS("7 Days"),
    ONE_MONTH("1 Month"),
    THREE_MONTHS("3 Months"),
    SIX_MONTHS("6 Months"),
    CURRENT_FY("Current FY"),
    CUSTOM("Custom")
}

data class DateRange(val startMillis: Long, val endMillis: Long)

object DateTimeUtils {
    private val indianLocale: Locale = Locale.Builder().setLanguage("en").setRegion("IN").build()
    private val utcTimeZone: TimeZone = TimeZone.getTimeZone("UTC")

    private val shortDateFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("dd MMM", indianLocale)
    }
    private val fullDateFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("dd MMM yyyy", indianLocale)
    }
    private val dateTimeFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("dd MMM, hh:mm a", indianLocale)
    }
    private val monthShortFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("MMM yy", indianLocale)
    }
    private val localCal = object : ThreadLocal<Calendar>() {
        override fun initialValue(): Calendar = Calendar.getInstance()
    }
    private val utcCal = object : ThreadLocal<Calendar>() {
        override fun initialValue(): Calendar = Calendar.getInstance(utcTimeZone)
    }

    fun windowRange(window: TimeWindow, nowMillis: Long = System.currentTimeMillis()): DateRange {
        val end = endOfDayMillis(nowMillis)
        val cal = Calendar.getInstance().apply { timeInMillis = startOfDayMillis(nowMillis) }
        val start = when (window) {
            TimeWindow.SEVEN_DAYS -> {
                cal.add(Calendar.DAY_OF_YEAR, -6)
                cal.timeInMillis
            }
            TimeWindow.ONE_MONTH -> {
                cal.add(Calendar.MONTH, -1)
                cal.timeInMillis
            }
            TimeWindow.THREE_MONTHS -> {
                cal.add(Calendar.MONTH, -3)
                cal.timeInMillis
            }
            TimeWindow.SIX_MONTHS -> {
                cal.add(Calendar.MONTH, -6)
                cal.timeInMillis
            }
            TimeWindow.CURRENT_FY -> {
                val month = cal.get(Calendar.MONTH)
                val fyStartYear = if (month >= Calendar.APRIL) {
                    cal.get(Calendar.YEAR)
                } else {
                    cal.get(Calendar.YEAR) - 1
                }
                cal.set(fyStartYear, Calendar.APRIL, 1, 0, 0, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val fyEndCal = Calendar.getInstance().apply {
                    set(fyStartYear + 1, Calendar.MARCH, 31, 23, 59, 59)
                    set(Calendar.MILLISECOND, 999)
                }
                return DateRange(cal.timeInMillis, fyEndCal.timeInMillis)
            }
            TimeWindow.CUSTOM -> {
                return currentMonthRange(nowMillis)
            }
        }
        return DateRange(start, end)
    }

    fun currentMonthRange(nowMillis: Long = System.currentTimeMillis()): DateRange {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        return DateRange(start, cal.timeInMillis)
    }

    fun startOfDayMillis(millis: Long): Long {
        val cal = localCal.get() ?: Calendar.getInstance()
        cal.timeInMillis = millis
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun endOfDayMillis(millis: Long): Long {
        val cal = localCal.get() ?: Calendar.getInstance()
        cal.timeInMillis = millis
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        return cal.timeInMillis
    }

    fun utcPickerMillisToLocalStartOfDay(utcMillis: Long): Long {
        val uCal = utcCal.get() ?: Calendar.getInstance(utcTimeZone)
        uCal.timeInMillis = utcMillis
        val lCal = localCal.get() ?: Calendar.getInstance()
        lCal.set(
            uCal.get(Calendar.YEAR),
            uCal.get(Calendar.MONTH),
            uCal.get(Calendar.DAY_OF_MONTH),
            0,
            0,
            0
        )
        lCal.set(Calendar.MILLISECOND, 0)
        return lCal.timeInMillis
    }

    fun localMillisToUtcPickerMillis(localMillis: Long): Long {
        val lCal = localCal.get() ?: Calendar.getInstance()
        lCal.timeInMillis = localMillis
        val uCal = utcCal.get() ?: Calendar.getInstance(utcTimeZone)
        uCal.set(
            lCal.get(Calendar.YEAR),
            lCal.get(Calendar.MONTH),
            lCal.get(Calendar.DAY_OF_MONTH),
            0,
            0,
            0
        )
        uCal.set(Calendar.MILLISECOND, 0)
        return uCal.timeInMillis
    }

    fun formatDateShort(millis: Long): String =
        (shortDateFormat.get() ?: SimpleDateFormat("dd MMM", indianLocale)).format(Date(millis))

    fun formatDateFull(millis: Long): String =
        (fullDateFormat.get() ?: SimpleDateFormat("dd MMM yyyy", indianLocale)).format(Date(millis))

    fun formatDateTime(millis: Long): String =
        (dateTimeFormat.get() ?: SimpleDateFormat("dd MMM, hh:mm a", indianLocale)).format(Date(millis))

    fun formatMonthShort(millis: Long): String =
        (monthShortFormat.get() ?: SimpleDateFormat("MMM yy", indianLocale)).format(Date(millis))

    fun isOverdue(dueDateMillis: Long?, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (dueDateMillis == null) return false
        return endOfDayMillis(dueDateMillis) < startOfDayMillis(nowMillis)
    }

    /**
     * Returns start-of-day millis for [desiredDay] (1..31) in the month offset by [monthOffset]
     * from ([baseYear], [baseMonth]), clamping to that month's last day (e.g. 28/29 in Feb, 30 in Apr).
     */
    fun monthDayStartMillis(baseYear: Int, baseMonth: Int, monthOffset: Int, desiredDay: Int): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.YEAR, baseYear)
            set(Calendar.MONTH, baseMonth)
            add(Calendar.MONTH, monthOffset)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        cal.set(Calendar.DAY_OF_MONTH, desiredDay.coerceIn(1, maxDay))
        return cal.timeInMillis
    }

    fun nextDueDateFromDayOfMonth(dueDayOfMonth: Int, nowMillis: Long = System.currentTimeMillis()): Long {
        val safeDay = dueDayOfMonth.coerceIn(1, 31)
        val todayStart = startOfDayMillis(nowMillis)
        val todayCal = Calendar.getInstance().apply { timeInMillis = todayStart }
        val year = todayCal.get(Calendar.YEAR)
        val month = todayCal.get(Calendar.MONTH)
        val thisMonthDue = monthDayStartMillis(year, month, 0, safeDay)
        return if (todayStart > thisMonthDue) {
            monthDayStartMillis(year, month, 1, safeDay)
        } else {
            thisMonthDue
        }
    }

    fun daysUntil(targetMillis: Long, nowMillis: Long = System.currentTimeMillis()): Int {
        val startNow = startOfDayMillis(nowMillis)
        val startTarget = startOfDayMillis(targetMillis)
        return ((startTarget - startNow) / 86_400_000L).toInt()
    }
}
