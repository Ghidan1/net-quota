package com.ahmed.netquota.data

import java.time.LocalDate

/** Pure quota/period logic (unit-tested). */
object QuotaLogic {

    const val GB: Long = 1_000_000_000L

    /**
     * Period start date for [today] given monthly [resetDay] (1..28).
     * Example resetDay=15: on 2026-12-14 period started 2026-11-15;
     * on 2026-12-15 a new period starts 2026-12-15.
     */
    fun periodStart(today: LocalDate, resetDay: Int): LocalDate {
        val day = resetDay.coerceIn(1, 28)
        return if (today.dayOfMonth >= day) {
            today.withDayOfMonth(day)
        } else {
            today.minusMonths(1).withDayOfMonth(day)
        }
    }

    fun periodKey(today: LocalDate, resetDay: Int): String = periodStart(today, resetDay).toString()

    /** Bytes to add from a sampling step. Negative/zero deltas (counter reset) add nothing. */
    fun attributableDelta(previousTotal: Long, currentTotal: Long, onHomeNetwork: Boolean): Long {
        if (!onHomeNetwork) return 0L
        if (previousTotal < 0L) return 0L // first sample: baseline only
        val delta = currentTotal - previousTotal
        return if (delta > 0L) delta else 0L
    }

    fun isExhausted(usedBytes: Long, quotaBytes: Long): Boolean =
        quotaBytes > 0L && usedBytes >= quotaBytes

    fun remaining(usedBytes: Long, quotaBytes: Long): Long =
        (quotaBytes - usedBytes).coerceAtLeast(0L)

    fun fraction(usedBytes: Long, quotaBytes: Long): Float =
        if (quotaBytes <= 0L) 0f else (usedBytes.toFloat() / quotaBytes.toFloat()).coerceIn(0f, 1f)

    /** Human format with western digits: "1.25 GB" / "340 MB". Labels supplied by caller. */
    fun formatBytes(bytes: Long, gbLabel: String, mbLabel: String): String {
        return if (bytes >= GB) {
            String.format(java.util.Locale.US, "%.2f %s", bytes.toDouble() / GB, gbLabel)
        } else {
            String.format(java.util.Locale.US, "%.0f %s", bytes.toDouble() / 1_000_000.0, mbLabel)
        }
    }

    fun isValidRoomCode(code: String): Boolean = code.length == 6 && code.all { it.isDigit() }
}
