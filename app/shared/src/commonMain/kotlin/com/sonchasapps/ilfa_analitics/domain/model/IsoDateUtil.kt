package com.sonchasapps.ilfa_analitics.domain.model

internal object IsoDateUtil {
    fun parseYmd(iso: String?): Triple<Int, Int, Int>? {
        val trimmed = iso?.trim().orEmpty()
        if (trimmed.length < 10) return null
        val y = trimmed.substring(0, 4).toIntOrNull() ?: return null
        if (trimmed[4] != '-' || trimmed[7] != '-') return null
        val m = trimmed.substring(5, 7).toIntOrNull() ?: return null
        val d = trimmed.substring(8, 10).toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return Triple(y, m, d)
    }

    fun daysFromEpoch(iso: String?): Long? {
        val (y, m, d) = parseYmd(iso) ?: return null
        return daysFromCivil(y, m, d)
    }

    fun subtractMonthsIso(iso: String, months: Int): String {
        val (y, m, d) = parseYmd(iso) ?: return "0000-01-01"
        val totalMonths = y * 12 + (m - 1) - months
        val targetYear = Math.floorDiv(totalMonths, 12)
        val targetMonth = Math.floorMod(totalMonths, 12) + 1
        val maxDay = daysInMonth(targetYear, targetMonth)
        val clampedDay = d.coerceAtMost(maxDay)
        return "%04d-%02d-%02d".format(targetYear, targetMonth, clampedDay)
    }

    fun formatRu(iso: String?): String {
        val (y, m, d) = parseYmd(iso) ?: return iso?.takeIf { it.isNotBlank() } ?: "Не указано"
        return "%02d.%02d.%04d".format(d, m, y)
    }

    fun ageYears(dobIso: String?, referenceIso: String): Int? {
        val (by, bm, bd) = parseYmd(dobIso) ?: return null
        val (ry, rm, rd) = parseYmd(referenceIso) ?: return null
        var age = ry - by
        if (rm < bm || (rm == bm && rd < bd)) age--
        return age.takeIf { it in 0..120 }
    }

    private fun daysInMonth(year: Int, month: Int): Int = when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
        else -> 30
    }

    // Howard Hinnant's civil-to-days algorithm (Gregorian calendar).
    private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
        val y = year - if (month <= 2) 1 else 0
        val era = if (y >= 0) y / 400 else (y - 399) / 400
        val yoe = y - era * 400
        val doy = (153 * (month + if (month > 2) -3 else 9) + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097L + doe - 719468L
    }
}
