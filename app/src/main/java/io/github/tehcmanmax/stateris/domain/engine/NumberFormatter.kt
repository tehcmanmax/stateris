package io.github.tehcmanmax.stateris.domain.engine

import io.github.tehcmanmax.stateris.domain.model.DisplayCurrency
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

object NumberFormatter {

    private val symbols = DecimalFormatSymbols(Locale.US)

    fun formatMoney(
        amountUsd: Double,
        currency: DisplayCurrency,
        rateFromUsd: Double,
        discreet: Boolean = false,
        showPlus: Boolean = false,
        compact: Boolean = false
    ): String {
        if (discreet) return "•••••"
        val converted = amountUsd * rateFromUsd
        if (!converted.isFinite()) return "${currency.symbol}0.00"
        val isNeg = converted < 0.0
        val absVal = abs(converted)
        val sign = when {
            isNeg -> "-"
            showPlus && absVal > 0.0 -> "+"
            else -> ""
        }
        if (currency.isCrypto) {
            val formatted = when {
                absVal == 0.0 -> "0"
                absVal >= 100.0 -> DecimalFormat("#,##0.##", symbols).format(absVal)
                absVal >= 1.0 -> DecimalFormat("#,##0.####", symbols).format(absVal)
                absVal >= 0.001 -> DecimalFormat("0.######", symbols).format(absVal)
                else -> DecimalFormat("0.########", symbols).format(absVal)
            }
            return "$sign${currency.symbol}$formatted"
        }
        if (compact && absVal >= 1_000.0) {
            val (scaled, suffix) = when {
                absVal >= 1_000_000_000_000.0 -> absVal / 1_000_000_000_000.0 to "T"
                absVal >= 1_000_000_000.0 -> absVal / 1_000_000_000.0 to "B"
                absVal >= 1_000_000.0 -> absVal / 1_000_000.0 to "M"
                else -> absVal / 1_000.0 to "K"
            }
            val pattern = if (scaled >= 100.0) "#,##0.#" else "#,##0.##"
            return "$sign${currency.symbol}${DecimalFormat(pattern, symbols).format(scaled)}$suffix"
        }
        val formatted = when {
            currency == DisplayCurrency.JPY && absVal >= 1.0 ->
                DecimalFormat("#,##0", symbols).format(absVal)
            absVal == 0.0 -> "0.00"
            absVal >= 1.0 -> DecimalFormat("#,##0.00", symbols).format(absVal)
            absVal >= 0.01 -> DecimalFormat("0.00##", symbols).format(absVal)
            absVal >= 0.0001 -> DecimalFormat("0.0000##", symbols).format(absVal)
            else -> DecimalFormat("0.000000##", symbols).format(absVal)
        }
        return "$sign${currency.symbol}$formatted"
    }

    fun formatMoney(
        amountUsd: BigDecimal,
        currency: DisplayCurrency,
        rateFromUsd: Double,
        discreet: Boolean = false,
        showPlus: Boolean = false,
        compact: Boolean = false
    ): String = formatMoney(
        amountUsd = amountUsd.toDouble(),
        currency = currency,
        rateFromUsd = rateFromUsd,
        discreet = discreet,
        showPlus = showPlus,
        compact = compact
    )

    fun formatPrice(
        priceUsd: Double,
        currency: DisplayCurrency,
        rateFromUsd: Double
    ): String {
        val converted = priceUsd * rateFromUsd
        if (!converted.isFinite() || converted == 0.0) return "${currency.symbol}0.00"
        val absVal = abs(converted)
        val sign = if (converted < 0) "-" else ""
        if (currency.isCrypto) {
            return "$sign${currency.symbol}${DecimalFormat("0.########", symbols).format(absVal)}"
        }
        val formatted = when {
            currency == DisplayCurrency.JPY && absVal >= 10.0 ->
                DecimalFormat("#,##0", symbols).format(absVal)
            absVal >= 1000.0 -> DecimalFormat("#,##0.00", symbols).format(absVal)
            absVal >= 1.0 -> DecimalFormat("#,##0.00", symbols).format(absVal)
            absVal >= 0.1 -> DecimalFormat("0.000#", symbols).format(absVal)
            absVal >= 0.001 -> DecimalFormat("0.0000##", symbols).format(absVal)
            absVal >= 0.000001 -> DecimalFormat("0.000000##", symbols).format(absVal)
            else -> BigDecimal.valueOf(absVal).setScale(10, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
        }
        return "$sign${currency.symbol}$formatted"
    }

    fun formatQuantity(qty: BigDecimal, symbol: String? = null, discreet: Boolean = false): String {
        if (discreet) return if (symbol != null) "••• $symbol" else "•••"
        val absVal = qty.abs()
        val scale = when {
            absVal.compareTo(BigDecimal.ZERO) == 0 -> 0
            absVal >= BigDecimal("100000") -> 0
            absVal >= BigDecimal("1000") -> 2
            absVal >= BigDecimal("1") -> 4
            absVal >= BigDecimal("0.001") -> 6
            else -> 8
        }
        val rounded = qty.setScale(scale, RoundingMode.HALF_UP).stripTrailingZeros()
        val text = if (absVal >= BigDecimal("1000")) {
            val pattern = if (scale == 0) "#,##0" else "#,##0.${"#".repeat(scale)}"
            DecimalFormat(pattern, symbols).format(rounded)
        } else {
            rounded.toPlainString()
        }
        return if (symbol.isNullOrBlank()) text else "$text $symbol"
    }

    fun formatPercent(pct: Double, showPlus: Boolean = true): String {
        if (!pct.isFinite()) return "0.00%"
        val sign = when {
            pct < 0.0 -> "-"
            showPlus && pct > 0.0 -> "+"
            else -> ""
        }
        val absPct = abs(pct)
        val pattern = when {
            absPct >= 1000.0 -> "#,##0"
            absPct >= 100.0 -> "0.#"
            else -> "0.00"
        }
        return "$sign${DecimalFormat(pattern, symbols).format(absPct)}%"
    }

    fun formatCompactNumber(value: Double): String {
        if (!value.isFinite() || value == 0.0) return "—"
        val absVal = abs(value)
        val (scaled, suffix) = when {
            absVal >= 1_000_000_000_000.0 -> value / 1_000_000_000_000.0 to "T"
            absVal >= 1_000_000_000.0 -> value / 1_000_000_000.0 to "B"
            absVal >= 1_000_000.0 -> value / 1_000_000.0 to "M"
            absVal >= 1_000.0 -> value / 1_000.0 to "K"
            else -> value to ""
        }
        return "${DecimalFormat("#,##0.##", symbols).format(scaled)}$suffix"
    }

    private val shortDateFmt = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
    private val dateTimeFmt = DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm", Locale.US)
    private val chartTimeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val chartDayTimeFmt = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.US)

    fun formatDate(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(shortDateFmt)

    fun formatDateTime(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(dateTimeFmt)

    fun formatChartTimestamp(millis: Long, spanMillis: Long): String {
        val zdt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        return when {
            spanMillis <= 86_400_000L -> zdt.format(chartTimeFmt)
            spanMillis <= 31L * 86_400_000L -> zdt.format(chartDayTimeFmt)
            else -> zdt.format(shortDateFmt)
        }
    }

    fun formatRelativeTime(millis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        if (millis <= 0L) return "Never"
        val diffSec = ((nowMillis - millis) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 15 -> "Just now"
            diffSec < 60 -> "${diffSec}s ago"
            diffSec < 3600 -> "${diffSec / 60}m ago"
            diffSec < 86_400 -> "${diffSec / 3600}h ago"
            else -> "${diffSec / 86_400}d ago"
        }
    }

    fun safeBigDecimal(raw: String?): BigDecimal {
        if (raw.isNullOrBlank()) return BigDecimal.ZERO
        return try {
            BigDecimal(raw.trim().replace(",", ""))
        } catch (_: Exception) {
            BigDecimal.ZERO
        }
    }
}
