package com.example.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class MonthYear(
    val year: Int,
    val month: Int // 1..12
) {
    fun previous(steps: Int = 1): MonthYear {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, -steps)
        }
        return MonthYear(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun next(): MonthYear {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, 1)
        }
        return MonthYear(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun startMillis(): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun endMillis(): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, 1)
        }
        return cal.timeInMillis - 1L
    }

    fun formattedTitle(): String {
        val names = listOf(
            "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
            "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
        )
        return "${names[(month - 1).coerceIn(0, 11)]} $year"
    }

    fun shortLabel(): String {
        val names = listOf(
            "Ene", "Feb", "Mar", "Abr", "May", "Jun",
            "Jul", "Ago", "Sep", "Oct", "Nov", "Dic"
        )
        return names[(month - 1).coerceIn(0, 11)]
    }

    companion object {
        fun current(): MonthYear {
            val cal = Calendar.getInstance()
            return MonthYear(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
        }

        fun fromMillis(millis: Long): MonthYear {
            val cal = Calendar.getInstance().apply { timeInMillis = millis }
            return MonthYear(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
        }
    }
}

data class CurrencyOption(
    val symbol: String,
    val name: String,
    val code: String
)

object CurrencyCatalog {
    val options: List<CurrencyOption> = listOf(
        CurrencyOption(symbol = "Bs.", name = "Bolivianos", code = "BOB"),
        CurrencyOption(symbol = "$", name = "Dólares", code = "USD"),
        CurrencyOption(symbol = "CLP$", name = "Pesos chilenos", code = "CLP"),
        CurrencyOption(symbol = "€", name = "Euros", code = "EUR"),
        CurrencyOption(symbol = "S/", name = "Soles", code = "PEN"),
        CurrencyOption(symbol = "MX$", name = "Pesos mexicanos", code = "MXN"),
        CurrencyOption(symbol = "COL$", name = "Pesos colombianos", code = "COP"),
        CurrencyOption(symbol = "Q", name = "Quetzales", code = "GTQ")
    )

    fun labelFor(symbol: String): String {
        val match = options.firstOrNull { it.symbol == symbol }
        return if (match != null) "${match.name} (${match.symbol})" else symbol
    }
}

object FormatUtils {
    private val spanishLocale = Locale.forLanguageTag("es-ES")
    private val dateFormat = SimpleDateFormat("dd MMM yyyy", spanishLocale)
    private val shortDateFormat = SimpleDateFormat("dd MMM", spanishLocale)
    private val dateTimeFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", spanishLocale)
    private val isoDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun formatMoney(amount: Double, currencySymbol: String, showSign: Boolean = false): String {
        val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        val absFormatted = formatter.format(kotlin.math.abs(amount))
        val prefix = if (currencySymbol == "Bs." || currencySymbol == "S/") "$currencySymbol " else currencySymbol
        return when {
            amount < 0 -> "-$prefix$absFormatted"
            showSign && amount > 0 -> "+$prefix$absFormatted"
            else -> "$prefix$absFormatted"
        }
    }

    fun formatDate(millis: Long): String = dateFormat.format(Date(millis))

    fun formatShortDate(millis: Long): String = shortDateFormat.format(Date(millis))

    fun formatDateTime(millis: Long): String = dateTimeFormat.format(Date(millis))

    fun formatIsoDate(millis: Long): String = isoDateFormat.format(Date(millis))
}

object DateRangeUtils {

    fun startOfDayMillis(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun endOfDayMillis(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    fun utcPickerMillisToLocalDayStart(utcMillis: Long): Long {
        val utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcMillis
        }
        val local = Calendar.getInstance().apply {
            set(Calendar.YEAR, utc.get(Calendar.YEAR))
            set(Calendar.MONTH, utc.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utc.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return local.timeInMillis
    }

    fun localMillisToUtcPickerMillis(localMillis: Long): Long {
        val local = Calendar.getInstance().apply { timeInMillis = localMillis }
        val utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            set(Calendar.YEAR, local.get(Calendar.YEAR))
            set(Calendar.MONTH, local.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, local.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return utc.timeInMillis
    }

    fun lastNDaysRange(days: Int, referenceMillis: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val safeDays = days.coerceAtLeast(1)
        val end = endOfDayMillis(referenceMillis)
        val cal = Calendar.getInstance().apply {
            timeInMillis = referenceMillis
            add(Calendar.DAY_OF_YEAR, -(safeDays - 1))
        }
        val start = startOfDayMillis(cal.timeInMillis)
        return start to end
    }

    fun thisYearRange(referenceMillis: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val ref = Calendar.getInstance().apply { timeInMillis = referenceMillis }
        val year = ref.get(Calendar.YEAR)
        val startCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, Calendar.JANUARY)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val endCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 31)
        }
        return startOfDayMillis(startCal.timeInMillis) to endOfDayMillis(endCal.timeInMillis)
    }

    fun normalizeRange(firstMillis: Long, secondMillis: Long): Pair<Long, Long> {
        val min = minOf(firstMillis, secondMillis)
        val max = maxOf(firstMillis, secondMillis)
        return startOfDayMillis(min) to endOfDayMillis(max)
    }

    fun formatRangeLabel(startMillis: Long, endMillis: Long): String {
        return "${FormatUtils.formatDate(startMillis)} – ${FormatUtils.formatDate(endMillis)}"
    }
}

