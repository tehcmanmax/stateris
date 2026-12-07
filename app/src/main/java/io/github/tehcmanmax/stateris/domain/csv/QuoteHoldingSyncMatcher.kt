package io.github.tehcmanmax.stateris.domain.csv

import io.github.tehcmanmax.stateris.data.local.AssetEntity
import io.github.tehcmanmax.stateris.data.local.TransactionEntity
import io.github.tehcmanmax.stateris.domain.model.ParsedCsvRow
import io.github.tehcmanmax.stateris.domain.model.TransactionWay
import java.math.BigDecimal
import java.math.MathContext
import java.util.Locale
import kotlin.math.abs

/**
 * Detects when a trade row's quote-currency movement is already represented by a companion
 * transaction row at the same timestamp (e.g. synced counter-legs exported alongside the parent
 * trade, or Stateris's own CSV round-trip), so quote balances are not double-counted.
 */
object QuoteHoldingSyncMatcher {

    const val STATERIS_SYNC_NOTE_PREFIX = "Synced holding from "
    private const val EXTERNAL_SYNC_NOTE_PREFIX = "SYNC-BASE-HOLDINGS"
    private const val TIMESTAMP_TOLERANCE_MILLIS = 1_000L
    private val AMOUNT_TOLERANCE = BigDecimal("0.05")
    private val SYNC_NOTE_AMOUNT_TOLERANCE = BigDecimal("0.25")
    private val MC = MathContext.DECIMAL128

    private enum class SyncNoteMatch { MATCH, MISMATCH, NONE }

    private data class ParentTrade(
        val way: TransactionWay,
        val baseSymbol: String?,
        val quoteSymbol: String?,
        val quoteAmount: String?,
        val timestampMillis: Long
    )

    private data class CandidateLeg(
        val way: TransactionWay,
        val baseSymbol: String,
        val baseAmount: String,
        val timestampMillis: Long,
        val notes: String?
    )

    fun staterisSyncNote(parentWay: TransactionWay, parentAssetId: String): String =
        "$STATERIS_SYNC_NOTE_PREFIX${parentWay.label} $parentAssetId"

    fun counterWayFor(parentWay: TransactionWay): TransactionWay? = when (parentWay) {
        TransactionWay.BUY -> TransactionWay.WITHDRAW
        TransactionWay.SELL, TransactionWay.DIVIDEND -> TransactionWay.DEPOSIT
        else -> null
    }

    /**
     * Clears [ParsedCsvRow.affectsQuoteHolding] on any row whose quote movement is already present
     * as a separate companion row in [rows].
     */
    fun suppressRepresentedQuoteSyncs(rows: List<ParsedCsvRow>): List<ParsedCsvRow> {
        if (rows.size < 2) return rows
        return rows.mapIndexed { idx, row ->
            if (!row.affectsQuoteHolding || row.quoteCurrency.isNullOrBlank() || row.quoteAmount.isNullOrBlank()) {
                row
            } else if (hasCompanionInCsv(idx, row, rows)) {
                row.copy(affectsQuoteHolding = false)
            } else {
                row
            }
        }
    }

    /**
     * Identifies redundant auto-generated sync rows from earlier imports where the CSV already
     * contained the companion quote leg. Returns `(syntheticIdsToDelete, parentIdsToClearFlag)`.
     */
    fun findRedundantSyntheticSyncs(
        transactions: List<TransactionEntity>,
        assetsById: Map<String, AssetEntity>
    ): Pair<List<Long>, List<Long>> {
        val candidates = transactions.filter {
            it.externalTxId == null && it.notes?.startsWith(STATERIS_SYNC_NOTE_PREFIX) == true
        }
        if (candidates.isEmpty()) return emptyList<Long>() to emptyList()

        val byPortfolio = transactions.groupBy { it.portfolioId }
        val idsToDelete = linkedSetOf<Long>()
        val parentIdsToClear = linkedSetOf<Long>()

        for (synthetic in candidates) {
            val portfolioTxs = byPortfolio[synthetic.portfolioId].orEmpty()
            val syntheticSymbol = assetsById[synthetic.assetId]?.symbol ?: continue
            val parent = findMatchingParent(synthetic, syntheticSymbol, portfolioTxs) ?: continue
            val parentTrade = ParentTrade(
                way = parent.way,
                baseSymbol = assetsById[parent.assetId]?.symbol,
                quoteSymbol = parent.quoteCurrency,
                quoteAmount = parent.quoteAmount,
                timestampMillis = parent.timestampMillis
            )
            val hasOtherCompanion = portfolioTxs.any { other ->
                other.id != synthetic.id &&
                    other.id != parent.id &&
                    other.assetId == synthetic.assetId &&
                    other.notes?.startsWith(STATERIS_SYNC_NOTE_PREFIX) != true &&
                    isCompanionQuoteLeg(
                        parent = parentTrade,
                        candidate = CandidateLeg(
                            way = other.way,
                            baseSymbol = syntheticSymbol,
                            baseAmount = other.baseAmount,
                            timestampMillis = other.timestampMillis,
                            notes = other.notes
                        )
                    )
            }
            if (hasOtherCompanion) {
                idsToDelete.add(synthetic.id)
                parentIdsToClear.add(parent.id)
            }
        }

        return idsToDelete.toList() to parentIdsToClear.toList()
    }

    private fun findMatchingParent(
        synthetic: TransactionEntity,
        syntheticSymbol: String,
        portfolioTxs: List<TransactionEntity>
    ): TransactionEntity? = portfolioTxs.firstOrNull { parent ->
        parent.id != synthetic.id &&
            parent.syncHolding &&
            parent.timestampMillis == synthetic.timestampMillis &&
            counterWayFor(parent.way) == synthetic.way &&
            parent.quoteCurrency.equals(syntheticSymbol, ignoreCase = true) &&
            synthetic.notes == staterisSyncNote(parent.way, parent.assetId)
    }

    private fun hasCompanionInCsv(idx: Int, parent: ParsedCsvRow, rows: List<ParsedCsvRow>): Boolean {
        val parentTrade = ParentTrade(
            way = parent.way,
            baseSymbol = parent.baseSymbol,
            quoteSymbol = parent.quoteCurrency,
            quoteAmount = parent.quoteAmount,
            timestampMillis = parent.timestampMillis
        )
        return rows.indices.any { otherIdx ->
            otherIdx != idx && isCompanionQuoteLeg(
                parent = parentTrade,
                candidate = CandidateLeg(
                    way = rows[otherIdx].way,
                    baseSymbol = rows[otherIdx].baseSymbol,
                    baseAmount = rows[otherIdx].baseAmount,
                    timestampMillis = rows[otherIdx].timestampMillis,
                    notes = rows[otherIdx].notes
                )
            )
        }
    }

    private fun isCompanionQuoteLeg(parent: ParentTrade, candidate: CandidateLeg): Boolean {
        val quoteSymbol = parent.quoteSymbol?.takeIf { it.isNotBlank() } ?: return false
        if (!candidate.baseSymbol.equals(quoteSymbol, ignoreCase = true)) return false
        if (abs(candidate.timestampMillis - parent.timestampMillis) > TIMESTAMP_TOLERANCE_MILLIS) return false
        if (!matchesQuoteDirection(parent.way, candidate.way)) return false

        val noteMatch = classifySyncNote(candidate.notes?.trim().orEmpty(), parent.way, parent.baseSymbol, quoteSymbol)
        if (noteMatch == SyncNoteMatch.MISMATCH) return false

        val expected = parent.quoteAmount?.toBigDecimalOrNull()?.abs()
        val actual = candidate.baseAmount.toBigDecimalOrNull()?.abs()
        if (expected == null || actual == null || expected.signum() <= 0 || actual.signum() <= 0) {
            return noteMatch == SyncNoteMatch.MATCH
        }

        val relativeDiff = actual.subtract(expected, MC).abs().divide(expected, MC)
        val tolerance = if (noteMatch == SyncNoteMatch.MATCH) SYNC_NOTE_AMOUNT_TOLERANCE else AMOUNT_TOLERANCE
        return relativeDiff <= tolerance
    }

    private fun matchesQuoteDirection(parentWay: TransactionWay, candidateWay: TransactionWay): Boolean =
        when (parentWay) {
            TransactionWay.BUY -> candidateWay.removesQuantity
            TransactionWay.SELL, TransactionWay.DIVIDEND -> candidateWay.addsQuantity
            else -> false
        }

    private fun classifySyncNote(
        note: String,
        parentWay: TransactionWay,
        parentBaseSymbol: String?,
        parentQuoteSymbol: String
    ): SyncNoteMatch {
        if (note.isEmpty()) return SyncNoteMatch.NONE
        if (note.startsWith(STATERIS_SYNC_NOTE_PREFIX, ignoreCase = true)) {
            return if (note.startsWith("$STATERIS_SYNC_NOTE_PREFIX${parentWay.label} ", ignoreCase = true)) {
                SyncNoteMatch.MATCH
            } else {
                SyncNoteMatch.MISMATCH
            }
        }
        if (note.startsWith(EXTERNAL_SYNC_NOTE_PREFIX, ignoreCase = true)) {
            val normalized = note.uppercase(Locale.US).replace("*", "")
            if (parentBaseSymbol != null && normalized.contains("/")) {
                val expectedPair = "${parentBaseSymbol.uppercase(Locale.US)}/${parentQuoteSymbol.uppercase(Locale.US)}"
                return if (normalized.contains(expectedPair)) SyncNoteMatch.MATCH else SyncNoteMatch.MISMATCH
            }
            return SyncNoteMatch.MATCH
        }
        return SyncNoteMatch.NONE
    }
}
