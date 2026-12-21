package io.github.tehcmanmax.stateris.domain.model

import java.math.BigDecimal

/**
 * Mirrors how the portfolio calculator moves quantities, so the import preview can show
 * what each asset's balance will change by before anything is written.
 */
object TransactionCsvBalances {

    fun netChanges(
        rows: List<ParsedCsvRow>,
        applyQuoteMovements: Boolean = true
    ): List<Pair<String, BigDecimal>> {
        val totals = linkedMapOf<String, BigDecimal>()
        fun add(symbol: String?, amount: BigDecimal) {
            if (symbol.isNullOrBlank() || amount.signum() == 0) return
            val key = symbol.uppercase()
            totals[key] = (totals[key] ?: BigDecimal.ZERO).add(amount)
        }

        for (row in rows) {
            applyRow(row, applyQuoteMovements, ::add)
        }
        return totals.entries
            .filter { it.value.signum() != 0 }
            .sortedBy { it.key }
            .map { it.key to it.value.stripTrailingZeros() }
    }

    private fun applyRow(
        row: ParsedCsvRow,
        applyQuoteMovements: Boolean,
        add: (String?, BigDecimal) -> Unit
    ) {
        val base = row.baseAmount.toBigDecimalOrNull()?.abs() ?: return
        val feeInBase = if (row.feeCurrency.equals(row.baseSymbol, ignoreCase = true)) {
            row.feeAmount?.toBigDecimalOrNull()?.abs() ?: BigDecimal.ZERO
        } else BigDecimal.ZERO

        when (row.way) {
            TransactionWay.SELL -> add(row.baseSymbol, base.negate())
            TransactionWay.WITHDRAW -> add(row.baseSymbol, base.add(feeInBase).negate())
            TransactionWay.TRANSFER -> add(row.baseSymbol, feeInBase.negate())
            TransactionWay.DIVIDEND -> Unit
            else -> if (row.way.addsQuantity) add(row.baseSymbol, base)
        }

        if (!applyQuoteMovements || !row.affectsQuoteHolding) return
        val quote = row.quoteAmount?.toBigDecimalOrNull()?.abs() ?: return
        when (row.way) {
            TransactionWay.BUY -> add(row.quoteCurrency, quote.negate())
            TransactionWay.SELL, TransactionWay.DIVIDEND -> add(row.quoteCurrency, quote)
            else -> Unit
        }
    }
}
