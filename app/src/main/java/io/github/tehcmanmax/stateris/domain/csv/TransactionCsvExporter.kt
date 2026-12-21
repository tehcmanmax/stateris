package io.github.tehcmanmax.stateris.domain.csv

import io.github.tehcmanmax.stateris.data.local.AssetEntity
import io.github.tehcmanmax.stateris.data.local.TransactionEntity
import io.github.tehcmanmax.stateris.domain.model.HoldingSummary
import io.github.tehcmanmax.stateris.domain.model.TransactionWay
import java.math.RoundingMode
import java.time.Instant
import java.time.format.DateTimeFormatter

/**
 * Exports the transaction ledger as CSV (the same layout the importer reads),
 * a holdings snapshot CSV, and a fill-in template.
 */
object TransactionCsvExporter {

    const val TRANSACTIONS_HEADER =
        "Date,Way,Base amount,Base currency (name),Base type,Quote amount,Quote currency (name),Exchange,Sent/Received from,Sent to,Fee amount,Fee currency (name),Broker,Notes,Sync Base Holding"

    const val HOLDINGS_HEADER =
        "Symbol,Name,Type,Quantity,Avg Buy Price (USD),Current Price (USD),Market Value (USD),Cost Basis (USD),Unrealized P/L (USD),Unrealized P/L (%),Realized P/L (USD),Income (USD),Fees Paid (USD),Allocation (%),24h Change (%),Source"

    fun exportTransactionsCsv(
        transactions: List<TransactionEntity>,
        assetsById: Map<String, AssetEntity>
    ): String {
        val sb = StringBuilder()
        sb.appendLine(TRANSACTIONS_HEADER)
        val sorted = transactions.sortedBy { it.timestampMillis }
        for (tx in sorted) {
            val asset = assetsById[tx.assetId]
            val symbol = asset?.symbol ?: tx.assetId.uppercase()
            val name = asset?.name ?: symbol
            val baseCurFormatted = if (name.equals(symbol, ignoreCase = true)) symbol else "$symbol ($name)"
            val baseType = asset?.type?.name ?: "CRYPTO"

            val sentFrom = tx.sentFrom ?: when (tx.way) {
                TransactionWay.AIRDROP -> "AIRDROP"
                TransactionWay.STAKING -> "STAKING"
                TransactionWay.MINING -> "MINING"
                TransactionWay.FORK -> "FORK"
                TransactionWay.DEPOSIT -> "OTHER_WALLET"
                TransactionWay.WITHDRAW, TransactionWay.TRANSFER -> "MY_WALLET"
                else -> ""
            }
            val sentTo = tx.sentTo ?: when (tx.way) {
                TransactionWay.DEPOSIT, TransactionWay.AIRDROP, TransactionWay.STAKING,
                TransactionWay.MINING, TransactionWay.FORK -> "MY_WALLET"
                TransactionWay.WITHDRAW -> "OTHER_WALLET"
                else -> ""
            }

            val row = listOf(
                DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(tx.timestampMillis)),
                tx.way.csvCode,
                tx.baseAmount,
                neutralizeCsvFormula(baseCurFormatted),
                baseType,
                tx.quoteAmount.orEmpty(),
                if (!tx.quoteAmount.isNullOrBlank()) tx.quoteCurrency.orEmpty() else "",
                neutralizeCsvFormula(tx.exchange.orEmpty()),
                neutralizeCsvFormula(sentFrom),
                neutralizeCsvFormula(sentTo),
                tx.feeAmount.orEmpty(),
                if (!tx.feeAmount.isNullOrBlank()) tx.feeCurrency.orEmpty() else "",
                neutralizeCsvFormula(tx.broker.orEmpty()),
                neutralizeCsvFormula(tx.notes.orEmpty()),
                tx.syncHolding.toString().lowercase()
            )
            sb.appendLine(row.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    fun exportHoldingsSnapshotCsv(holdings: List<HoldingSummary>): String {
        val sb = StringBuilder()
        sb.appendLine(HOLDINGS_HEADER)
        for (h in holdings) {
            val row = listOf(
                neutralizeCsvFormula(h.symbol),
                neutralizeCsvFormula(h.name),
                h.type.name,
                h.quantity.stripTrailingZeros().toPlainString(),
                h.averageBuyPriceUsd.setScale(6, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(),
                h.currentPriceUsd.setScale(6, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(),
                h.marketValueUsd.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                h.costBasisUsd.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                h.unrealizedPnlUsd.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                "%.2f".format(java.util.Locale.US, h.unrealizedPnlPct),
                h.realizedPnlUsd.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                h.totalIncomeUsd.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                h.totalFeesUsd.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                "%.2f".format(java.util.Locale.US, h.allocationPct),
                "%.2f".format(java.util.Locale.US, h.change24hPct),
                neutralizeCsvFormula(h.primarySource.orEmpty())
            )
            sb.appendLine(row.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    fun sampleTemplateCsv(): String = buildString {
        appendLine(TRANSACTIONS_HEADER)
        appendLine("2026-01-12T09:15:00Z,BUY,0.25,BTC (Bitcoin),CRYPTO,21250.00,USD,Kraken,,,12.50,USD,,Monthly DCA purchase,false")
        appendLine("2026-02-04T16:40:00Z,BUY,2.5,ETH (Ethereum),CRYPTO,7250.00,USD,Coinbase,,,8.00,USD,,Core ETH position,false")
        appendLine("2026-03-18T11:05:00Z,BUY,15,SOL (Solana),CRYPTO,2400.00,USD,Binance,,,2.40,USD,,Solana allocation,false")
        appendLine("2026-04-02T14:30:00Z,DEPOSIT,0.12,SOL (Solana),CRYPTO,20.40,USD,,STAKING,MY_WALLET,,,Validator staking reward,false")
        appendLine("2026-05-10T18:00:00Z,TRANSFER,0.25,BTC (Bitcoin),CRYPTO,,,,Kraken,Ledger Cold,0.0001,BTC,,Moved to self-custody,false")
        appendLine("2026-06-15T14:00:00Z,BUY,10,AAPL (Apple Inc.),STOCK,2120.00,USD,,,,,Interactive Brokers,Tech equity sleeve,false")
        appendLine("2026-08-20T12:00:00Z,DIVIDEND,10,AAPL (Apple Inc.),STOCK,2.50,USD,,,,,Interactive Brokers,Quarterly dividend,false")
    }

    private val formulaTriggerChars = setOf('=', '+', '-', '@', '\t', '\r')

    internal fun neutralizeCsvFormula(value: String): String {
        if (value.isEmpty()) return value
        val firstRaw = value[0]
        val firstTrimmed = value.trim().firstOrNull()
        return if (firstRaw in formulaTriggerChars || (firstTrimmed != null && firstTrimmed in formulaTriggerChars)) {
            "'$value"
        } else {
            value
        }
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
    }
}
