package io.github.tehcmanmax.stateris.domain.engine

import io.github.tehcmanmax.stateris.domain.model.DisplayCurrency
import java.math.BigDecimal
import java.math.MathContext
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
    private val MC = MathContext.DECIMAL128
    private val ONE_THOUSAND = BigDecimal("1000")
    private val ONE_MILLION = BigDecimal("1000000")
    private val ONE_BILLION = BigDecimal("1000000000")
    private val ONE_TRILLION = BigDecimal("1000000000000")
    private val ONE_HUNDRED = BigDecimal("100")
    private val POINT_ZERO_ONE = BigDecimal("0.01")
    private val POINT_ZERO_ZERO_ONE = BigDecimal("0.001")
    private val POINT_ZERO_ZERO_ZERO_ONE = BigDecimal("0.0001")

    fun safeDouble(value: Double, fallback: Double = 0.0): Double =
        if (value.isFinite()) value else fallback

    fun formatMoney(
        amountUsd: Double,
        currency: DisplayCurrency,
        rateFromUsd: Double,
        discreet: Boolean = false,
        showPlus: Boolean = false,
        compact: Boolean = false
    ): String {
        if (discreet) return "•••••"
        if (!amountUsd.isFinite() || !rateFromUsd.isFinite()) return "${currency.symbol}0.00"
        val converted = BigDecimal.valueOf(amountUsd).multiply(BigDecimal.valueOf(rateFromUsd), MC)
        return formatConvertedMoney(converted, currency, showPlus, compact)
    }

    fun formatMoney(
        amountUsd: BigDecimal,
        currency: DisplayCurrency,
        rateFromUsd: Double,
        discreet: Boolean = false,
        showPlus: Boolean = false,
        compact: Boolean = false
    ): String {
        if (discreet) return "•••••"
        if (!rateFromUsd.isFinite()) return "${currency.symbol}0.00"
        val converted = amountUsd.multiply(BigDecimal.valueOf(rateFromUsd), MC)
        return formatConvertedMoney(converted, currency, showPlus, compact)
    }

    private fun isFormattedZero(formatted: String): Boolean =
        formatted.none { it in '1'..'9' }

    private fun formatConvertedMoney(
        converted: BigDecimal,
        currency: DisplayCurrency,
        showPlus: Boolean,
        compact: Boolean
    ): String {
        val isNeg = converted.signum() < 0
        val absVal = converted.abs()
        fun signed(formatted: String, suffix: String = ""): String {
            val sign = when {
                isFormattedZero(formatted) -> ""
                isNeg -> "-"
                showPlus -> "+"
                else -> ""
            }
            return "$sign${currency.symbol}$formatted$suffix"
        }
        if (currency.isCrypto) {
            val formatted = when {
                absVal.signum() == 0 -> "0"
                absVal >= ONE_HUNDRED -> DecimalFormat("#,##0.##", symbols).format(absVal)
                absVal >= BigDecimal.ONE -> DecimalFormat("#,##0.####", symbols).format(absVal)
                absVal >= POINT_ZERO_ZERO_ONE -> DecimalFormat("0.######", symbols).format(absVal)
                else -> DecimalFormat("0.########", symbols).format(absVal)
            }
            return signed(formatted)
        }
        if (compact && absVal >= ONE_THOUSAND) {
            val (scaled, suffix) = when {
                absVal >= ONE_TRILLION -> absVal.divide(ONE_TRILLION, MC) to "T"
                absVal >= ONE_BILLION -> absVal.divide(ONE_BILLION, MC) to "B"
                absVal >= ONE_MILLION -> absVal.divide(ONE_MILLION, MC) to "M"
                else -> absVal.divide(ONE_THOUSAND, MC) to "K"
            }
            val pattern = if (scaled >= ONE_HUNDRED) "#,##0.#" else "#,##0.##"
            return signed(DecimalFormat(pattern, symbols).format(scaled), suffix)
        }
        val formatted = when {
            currency == DisplayCurrency.JPY && absVal >= BigDecimal.ONE ->
                DecimalFormat("#,##0", symbols).format(absVal)
            absVal.signum() == 0 -> "0.00"
            absVal >= BigDecimal.ONE -> DecimalFormat("#,##0.00", symbols).format(absVal)
            absVal >= POINT_ZERO_ONE -> DecimalFormat("0.00##", symbols).format(absVal)
            absVal >= POINT_ZERO_ZERO_ZERO_ONE -> DecimalFormat("0.0000##", symbols).format(absVal)
            else -> DecimalFormat("0.000000##", symbols).format(absVal)
        }
        return signed(formatted)
    }

    fun formatPrice(
        priceUsd: Double,
        currency: DisplayCurrency,
        rateFromUsd: Double
    ): String {
        if (!priceUsd.isFinite() || !rateFromUsd.isFinite()) return "${currency.symbol}0.00"
        val converted = priceUsd * rateFromUsd
        if (!converted.isFinite() || converted == 0.0) return "${currency.symbol}0.00"
        val absVal = abs(converted)
        if (currency.isCrypto) {
            val formatted = if (absVal >= 1e-8) {
                DecimalFormat("0.########", symbols).format(absVal)
            } else {
                BigDecimal.valueOf(absVal)
                    .round(MathContext(4, RoundingMode.HALF_UP))
                    .stripTrailingZeros()
                    .toPlainString()
            }
            val sign = if (converted < 0 && !isFormattedZero(formatted)) "-" else ""
            return "$sign${currency.symbol}$formatted"
        }
        val formatted = when {
            currency == DisplayCurrency.JPY && absVal >= 10.0 ->
                DecimalFormat("#,##0", symbols).format(absVal)
            absVal >= 1000.0 -> DecimalFormat("#,##0.00", symbols).format(absVal)
            absVal >= 1.0 -> DecimalFormat("#,##0.00", symbols).format(absVal)
            absVal >= 0.1 -> DecimalFormat("0.000#", symbols).format(absVal)
            absVal >= 0.001 -> DecimalFormat("0.0000##", symbols).format(absVal)
            absVal >= 0.000001 -> DecimalFormat("0.000000##", symbols).format(absVal)
            absVal >= 1e-10 -> BigDecimal.valueOf(absVal).setScale(10, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
            else -> BigDecimal.valueOf(absVal).round(MathContext(4, RoundingMode.HALF_UP)).stripTrailingZeros().toPlainString()
        }
        val sign = if (converted < 0 && !isFormattedZero(formatted)) "-" else ""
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
        val normalized = if (rounded.signum() == 0) BigDecimal.ZERO else rounded
        val text = if (absVal >= BigDecimal("1000")) {
            val pattern = if (scale == 0) "#,##0" else "#,##0.${"#".repeat(scale)}"
            DecimalFormat(pattern, symbols).format(normalized)
        } else {
            normalized.toPlainString()
        }
        return if (symbol.isNullOrBlank()) text else "$text $symbol"
    }

    fun formatPercent(pct: Double, showPlus: Boolean = true): String {
        if (!pct.isFinite()) return "0.00%"
        val absPct = abs(pct)
        val pattern = when {
            absPct >= 1000.0 -> "#,##0"
            absPct >= 100.0 -> "0.#"
            else -> "0.00"
        }
        val formatted = DecimalFormat(pattern, symbols).format(absPct)
        val sign = when {
            isFormattedZero(formatted) -> ""
            pct < 0.0 -> "-"
            showPlus && pct > 0.0 -> "+"
            else -> ""
        }
        return "$sign$formatted%"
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
        if (abs(scaled) < 0.005) return "0"
        val formatted = DecimalFormat("#,##0.##", symbols).format(abs(scaled))
        val sign = if (scaled < 0.0 && !isFormattedZero(formatted)) "-" else ""
        return "$sign$formatted$suffix"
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
        val trimmed = raw.trim()
        val normalized = when {
            trimmed.contains('.') && trimmed.contains(',') -> {
                val lastDot = trimmed.lastIndexOf('.')
                val lastComma = trimmed.lastIndexOf(',')
                if (lastComma > lastDot) {
                    trimmed.replace(".", "").replace(',', '.')
                } else {
                    trimmed.replace(",", "")
                }
            }
            trimmed.contains(',') -> {
                val commaCount = trimmed.count { it == ',' }
                if (commaCount == 1) {
                    val idx = trimmed.indexOf(',')
                    val before = trimmed.substring(0, idx)
                    val after = trimmed.substring(idx + 1)
                    val unsignedBefore = before.trimStart('-', '+')
                    val treatAsDecimal = after.length != 3 ||
                        unsignedBefore.isEmpty() ||
                        unsignedBefore == "0" ||
                        unsignedBefore.startsWith("0") ||
                        unsignedBefore.length > 3
                    if (treatAsDecimal) {
                        trimmed.replace(',', '.')
                    } else {
                        trimmed.replace(",", "")
                    }
                } else {
                    trimmed.replace(",", "")
                }
            }
            else -> trimmed
        }
        return try {
            BigDecimal(normalized)
        } catch (_: Exception) {
            BigDecimal.ZERO
        }
    }

    /**
     * Largest Remainder (Hamilton) method for percentage allocation so non-empty positive
     * allocations sum cleanly to 100.0% at [decimals] decimal places without rounding drift.
     */
    fun allocatePercentagesHamilton(values: List<BigDecimal>, decimals: Int = 2): List<Double> {
        if (values.isEmpty()) return emptyList()
        val sanitized = values.map { if (it.signum() > 0) it else BigDecimal.ZERO }
        val total = sanitized.fold(BigDecimal.ZERO) { acc, v -> acc.add(v, MC) }
        if (total.signum() <= 0) return List(values.size) { 0.0 }

        val safeDecimals = decimals.coerceIn(0, 6)
        val scaleFactor = BigDecimal.TEN.pow(safeDecimals).longValueExact()
        val totalUnits = 100L * scaleFactor
        val totalUnitsBd = BigDecimal.valueOf(totalUnits)

        val floors = LongArray(values.size)
        val remainders = Array(values.size) { BigDecimal.ZERO }
        var assigned = 0L

        for (i in sanitized.indices) {
            val v = sanitized[i]
            if (v.signum() <= 0) continue
            val exactUnits = v.multiply(totalUnitsBd, MC).divide(total, MC)
            val floorUnits = exactUnits.setScale(0, RoundingMode.FLOOR).longValueExact()
            floors[i] = floorUnits
            remainders[i] = exactUnits.subtract(BigDecimal.valueOf(floorUnits), MC)
            assigned += floorUnits
        }

        val leftover = (totalUnits - assigned).toInt()
        if (leftover > 0) {
            val order = sanitized.indices
                .filter { sanitized[it].signum() > 0 }
                .sortedWith(
                    compareByDescending<Int> { remainders[it] }
                        .thenByDescending { sanitized[it] }
                        .thenBy { it }
                )
            for (k in 0 until minOf(leftover, order.size)) {
                floors[order[k]] += 1L
            }
        }

        return List(values.size) { i ->
            BigDecimal.valueOf(floors[i], safeDecimals).toDouble()
        }
    }
}
