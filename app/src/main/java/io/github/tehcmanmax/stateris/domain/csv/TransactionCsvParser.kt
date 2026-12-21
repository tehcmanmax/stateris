package io.github.tehcmanmax.stateris.domain.csv

import io.github.tehcmanmax.stateris.domain.engine.MarketTickers
import io.github.tehcmanmax.stateris.domain.model.AssetType
import io.github.tehcmanmax.stateris.domain.model.CsvImportPreview
import io.github.tehcmanmax.stateris.domain.model.CsvImportWarning
import io.github.tehcmanmax.stateris.domain.model.ParsedCsvRow
import io.github.tehcmanmax.stateris.domain.model.TransactionWay
import java.math.BigDecimal
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * RFC-4180 transaction CSV parser. Accepts the Stateris column layout (also used by several other
 * portfolio trackers) as well as generic exchange exports, and skips instruction rows above the header.
 */
object TransactionCsvParser {

    private val bracketNameRegex = Regex("^(.+?)\\s*\\(([^)]+)\\)\\s*$")

    private val dateTimePatterns = listOf(
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
        DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm"),
        DateTimeFormatter.ofPattern("MM/dd/yyyy HH:mm:ss"),
        DateTimeFormatter.ofPattern("MM/dd/yyyy HH:mm"),
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"),
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"),
        DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss"),
        DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")
    )

    private val offsetDateTimePatterns = listOf(
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ssXXX"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss XXX"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ssxx"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss xx"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSSXXX"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mmXXX")
    )

    private val dateOnlyPatterns = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("yyyy/MM/dd"),
        DateTimeFormatter.ofPattern("MM/dd/yyyy"),
        DateTimeFormatter.ofPattern("dd/MM/yyyy"),
        DateTimeFormatter.ofPattern("dd.MM.yyyy")
    )

    fun parse(
        content: String,
        fileName: String,
        existingExternalIds: Set<String> = emptySet()
    ): CsvImportPreview {
        val cleanContent = content.removePrefix("\uFEFF")
        val delimiter = detectDelimiter(cleanContent)
        val rawRecords = parseRfc4180(cleanContent, delimiter)

        if (rawRecords.isEmpty()) {
            return CsvImportPreview(
                fileName = fileName,
                detectedFormat = "Empty",
                skippedHeaderLines = 0,
                rows = emptyList(),
                warnings = listOf(CsvImportWarning(1, "CSV file is empty.", "")),
                duplicateCount = 0,
                uniqueAssets = emptyList()
            )
        }

        // Locate header row (templates sometimes include instruction rows at the top)
        val headerIdx = findHeaderRowIndex(rawRecords)
        if (headerIdx < 0) {
            return CsvImportPreview(
                fileName = fileName,
                detectedFormat = "Unrecognized",
                skippedHeaderLines = 0,
                rows = emptyList(),
                warnings = listOf(
                    CsvImportWarning(
                        1,
                        "Could not find a recognized header row (expected columns like Date, Way/Type, Base amount, Base currency).",
                        rawRecords.firstOrNull()?.second?.joinToString(",")?.take(120).orEmpty()
                    )
                ),
                duplicateCount = 0,
                uniqueAssets = emptyList()
            )
        }

        val headerRow = rawRecords[headerIdx].second.map { normalizeHeader(it) }
        val col = headerRow.withIndex().associate { (i, h) -> h to i }

        val formatName = when {
            col.containsKey("way") && (col.containsKey("base currency (name)") || col.containsKey("base amount")) ->
                "Transaction CSV (base/quote columns)"
            else -> "Generic transaction CSV"
        }

        val iDate = findCol(col, "date", "timestamp", "time", "datetime", "utc date", "created at")
        val iWay = findCol(col, "way", "type", "side", "action", "transaction type", "operation")
        val iBaseAmt = findCol(col, "base amount", "amount", "quantity", "qty", "size", "volume", "received amount")
        val iBaseCur = findCol(col, "base currency (name)", "base currency", "currency", "asset", "symbol", "coin", "ticker", "base")
        val iBaseType = findCol(col, "base type", "asset type", "category", "class", "market type")
        val iQuoteAmt = findCol(col, "quote amount", "total", "costs/proceeds", "proceeds", "cost", "value", "fiat amount", "subtotal")
        val iUnitPrice = findCol(col, "price", "unit price", "rate", "execution price", "spot price")
        val iQuoteCur = findCol(col, "quote currency (name)", "quote currency", "costs/proceeds currency", "quote", "fiat currency", "price currency")
        val iExchange = findCol(col, "exchange", "platform", "venue", "source")
        val iSentFrom = findCol(col, "sent/received from", "sent from", "received from", "from", "from wallet")
        val iSentTo = findCol(col, "sent to", "to", "to wallet", "destination")
        val iFeeAmt = findCol(col, "fee amount", "fee", "commission", "network fee")
        val iFeeCur = findCol(col, "fee currency (name)", "fee currency", "commission asset", "fee asset")
        val iBroker = findCol(col, "broker")
        val iNotes = findCol(col, "notes", "note", "memo", "description", "comment")
        val iSync = findCol(
            col, "sync base holding", "sync quote holding", "sync holdings", "sync holding",
            "deduct from holding", "deduct from holdings"
        )

        val parsed = mutableListOf<ParsedCsvRow>()
        val warnings = mutableListOf<CsvImportWarning>()
        val seenKeys = existingExternalIds.toMutableSet()
        val uniqueAssets = linkedSetOf<String>()

        for (r in (headerIdx + 1) until rawRecords.size) {
            val (lineNo, fields) = rawRecords[r]
            if (fields.all { it.isBlank() }) continue

            fun get(idx: Int): String? = if (idx in fields.indices) fields[idx].trim().takeIf { it.isNotEmpty() } else null
            fun getText(idx: Int): String? = get(idx)?.let { unneutralizeCsvFormula(it) }?.takeIf { it.isNotEmpty() }

            val dateRaw = get(iDate)
            val wayRaw = get(iWay)
            val baseAmtRaw = get(iBaseAmt)
            val baseCurRaw = getText(iBaseCur)

            // Skip example/comment rows gracefully
            if (dateRaw?.startsWith("#") == true || dateRaw?.startsWith("//") == true) continue

            val timestamp = parseTimestamp(dateRaw)
            if (timestamp == null) {
                warnings.add(CsvImportWarning(lineNo, "Invalid or missing date: '${dateRaw.orEmpty()}'", fields.joinToString(",")))
                continue
            }

            if (baseCurRaw == null) {
                warnings.add(CsvImportWarning(lineNo, "Missing Base currency / asset symbol.", fields.joinToString(",")))
                continue
            }

            val baseAmtDec = parseNumber(baseAmtRaw, delimiter)
            if (baseAmtDec == null || baseAmtDec.compareTo(BigDecimal.ZERO) <= 0) {
                warnings.add(CsvImportWarning(lineNo, "Base amount must be > 0 (got '${baseAmtRaw.orEmpty()}').", fields.joinToString(",")))
                continue
            }

            val parsedWay = if (iWay >= 0) TransactionWay.parseOrNull(wayRaw) else TransactionWay.BUY
            if (parsedWay == null) {
                warnings.add(CsvImportWarning(lineNo, "Unknown transaction type '${wayRaw.orEmpty()}' — row skipped.", fields.joinToString(",")))
                continue
            }
            val exchange = getText(iExchange)
            val sentFrom = getText(iSentFrom)
            val sentTo = getText(iSentTo)
            val broker = getText(iBroker)
            val notes = getText(iNotes)
            // A negative amount on an incoming type (common in generic exports) is really an outflow.
            val isNegative = baseAmtRaw?.trim()?.startsWith("-") == true
            val way = resolveWay(parsedWay, sentFrom).let { w ->
                when {
                    !isNegative -> w
                    w == TransactionWay.BUY -> if (iWay >= 0) w else TransactionWay.SELL
                    w.addsQuantity -> TransactionWay.WITHDRAW
                    else -> w
                }
            }
            val (symbol, name) = splitCurrencyAndName(baseCurRaw)
            val baseType = AssetType.parse(get(iBaseType) ?: inferAssetType(symbol))

            val rawQuoteAmt = parseNumber(get(iQuoteAmt), delimiter)
            val rawUnitPrice = parseNumber(get(iUnitPrice), delimiter)
            val computedQuoteAmt = when {
                rawQuoteAmt != null && rawQuoteAmt > BigDecimal.ZERO -> rawQuoteAmt.stripTrailingZeros().toPlainString()
                rawUnitPrice != null && rawUnitPrice > BigDecimal.ZERO ->
                    rawUnitPrice.multiply(baseAmtDec).stripTrailingZeros().toPlainString()
                else -> null
            }

            val quoteCur = get(iQuoteCur)?.let { splitCurrencyAndName(it).first } ?: if (computedQuoteAmt != null) "USD" else null
            val feeAmt = parseNumber(get(iFeeAmt), delimiter)?.takeIf { it > BigDecimal.ZERO }?.stripTrailingZeros()?.toPlainString()
            val feeCur = get(iFeeCur)?.let { splitCurrencyAndName(it).first }
            val syncRaw = get(iSync)?.lowercase()
            val sync = syncRaw in setOf("true", "1", "yes", "y", "ja", "wahr")
            // With an explicit sync column, follow it. Without one, a crypto-for-crypto trade
            // must still move the paid coin (BTC spent on ETH), otherwise balances are overstated.
            val quoteIsCrypto = quoteCur != null && inferAssetType(quoteCur) == "CRYPTO"
            val affectsQuote = when {
                iSync >= 0 -> sync
                else -> quoteIsCrypto && (way == TransactionWay.BUY || way == TransactionWay.SELL)
            }

            val cleanBaseAmt = baseAmtDec.stripTrailingZeros().toPlainString()
            val dedupKey = buildDedupKey(
                timestampMillis = timestamp,
                way = way,
                symbol = legacyDedupSymbol(baseCurRaw),
                baseAmount = cleanBaseAmt,
                quoteAmount = computedQuoteAmt,
                quoteCurrency = quoteCur,
                sentFrom = sentFrom,
                sentTo = sentTo
            )
            val isDup = !seenKeys.add(dedupKey)
            uniqueAssets.add(symbol)

            parsed.add(
                ParsedCsvRow(
                    lineNumber = lineNo,
                    timestampMillis = timestamp,
                    way = way,
                    baseAmount = cleanBaseAmt,
                    baseSymbol = symbol,
                    baseName = name,
                    baseType = baseType,
                    quoteAmount = computedQuoteAmt,
                    quoteCurrency = quoteCur,
                    exchange = exchange,
                    sentFrom = sentFrom,
                    sentTo = sentTo,
                    feeAmount = feeAmt,
                    feeCurrency = feeCur,
                    broker = broker,
                    notes = notes,
                    syncBaseHolding = sync,
                    affectsQuoteHolding = affectsQuote && computedQuoteAmt != null && QuoteHoldingSyncMatcher.counterWayFor(way) != null,
                    dedupKey = dedupKey,
                    isDuplicate = isDup
                )
            )
        }

        val resolvedRows = QuoteHoldingSyncMatcher.suppressRepresentedQuoteSyncs(parsed)

        return CsvImportPreview(
            fileName = fileName,
            detectedFormat = formatName,
            skippedHeaderLines = headerIdx,
            rows = resolvedRows,
            warnings = warnings,
            duplicateCount = resolvedRows.count { it.isDuplicate },
            uniqueAssets = uniqueAssets.toList()
        )
    }

    fun splitCurrencyAndName(raw: String): Pair<String, String> = MarketTickers.splitSymbolAndName(raw)

    /**
     * Symbol as parsed before nested brackets were supported. Duplicate-detection keys keep using it
     * so re-importing a file that was imported with an older version still matches existing rows.
     */
    private fun legacyDedupSymbol(raw: String): String {
        val trimmed = raw.trim()
        val match = bracketNameRegex.matchEntire(trimmed)
        return (match?.groupValues?.get(1)?.trim() ?: trimmed).removeSuffix("*").uppercase()
    }

    fun buildDedupKey(
        timestampMillis: Long,
        way: TransactionWay,
        symbol: String,
        baseAmount: String,
        quoteAmount: String?,
        quoteCurrency: String?,
        sentFrom: String?,
        sentTo: String?
    ): String {
        val raw = listOf(
            (timestampMillis / 1000L).toString(),
            way.name,
            symbol.uppercase(),
            baseAmount,
            quoteAmount.orEmpty(),
            quoteCurrency?.uppercase().orEmpty(),
            sentFrom?.uppercase().orEmpty(),
            sentTo?.uppercase().orEmpty()
        ).joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        val hex = digest.take(16).joinToString("") { "%02x".format(it) }
        return "csv:$hex"
    }

    private fun resolveWay(base: TransactionWay, sentFrom: String?): TransactionWay {
        if (base == TransactionWay.DEPOSIT && sentFrom != null) {
            return when (sentFrom.trim().uppercase()) {
                "AIRDROP" -> TransactionWay.AIRDROP
                "MINING" -> TransactionWay.MINING
                "FORK" -> TransactionWay.FORK
                "STAKING", "STAKING_REWARD" -> TransactionWay.STAKING
                "DIVIDENDS", "DIVIDEND" -> TransactionWay.DIVIDEND
                else -> TransactionWay.DEPOSIT
            }
        }
        return base
    }

    private val fiatCodes = setOf(
        "USD", "EUR", "GBP", "CHF", "JPY", "CAD", "AUD", "NZD", "PLN", "SEK", "NOK", "DKK", "CZK", "HUF",
        "RON", "BGN", "TRY", "BRL", "MXN", "INR", "CNY", "HKD", "SGD", "KRW", "ZAR", "ILS", "AED", "UAH", "RUB"
    )

    private fun inferAssetType(symbol: String): String = when (symbol.uppercase()) {
        in fiatCodes -> "FIAT"
        in MarketTickers.commoditySymbols -> "COMMODITY"
        else -> "CRYPTO"
    }

    private fun normalizeHeader(raw: String): String =
        raw.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")

    private fun findCol(map: Map<String, Int>, vararg aliases: String): Int {
        for (alias in aliases) {
            map[alias]?.let { return it }
        }
        return -1
    }

    private fun findHeaderRowIndex(records: List<Pair<Int, List<String>>>): Int {
        val maxScan = minOf(records.size, 25)
        for (i in 0 until maxScan) {
            val cols = records[i].second.map { normalizeHeader(it) }.toSet()
            val hasDate = cols.any { it in setOf("date", "timestamp", "time", "datetime", "utc date") }
            val hasAmt = cols.any { it in setOf("base amount", "amount", "quantity", "qty", "size") }
            val hasCur = cols.any { it in setOf("base currency (name)", "base currency", "currency", "asset", "symbol", "coin", "ticker") }
            if (hasDate && (hasAmt || hasCur)) return i
        }
        return -1
    }

    private val formulaTriggerChars = setOf('=', '+', '-', '@', '\t', '\r')

    private fun unneutralizeCsvFormula(value: String): String {
        if (value.length >= 2 && value[0] == '\'') {
            val rest = value.substring(1)
            val firstRaw = rest[0]
            val firstTrimmed = rest.trimStart().firstOrNull()
            if (firstRaw in formulaTriggerChars || (firstTrimmed != null && firstTrimmed in formulaTriggerChars)) {
                return rest
            }
        }
        return value
    }

    private fun parseNumber(raw: String?, delimiter: Char = ','): BigDecimal? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim()
            .replace("$", "")
            .replace("€", "")
            .replace("£", "")
            .replace(" ", "")
        // Handle European decimal format like "1.234,56" vs US "1,234.56"
        val normalized = when {
            cleaned.contains(',') && cleaned.contains('.') -> {
                if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                    cleaned.replace(".", "").replace(",", ".")
                } else {
                    cleaned.replace(",", "")
                }
            }
            cleaned.contains(',') && cleaned.count { it == ',' } == 1 -> {
                val beforeComma = cleaned.substringBefore(',')
                val beforeDigits = beforeComma.trimStart('-', '+')
                val afterComma = cleaned.substringAfter(',')
                val isLeadingZeroOrEmpty = beforeDigits.isEmpty() || beforeDigits == "0" || beforeDigits.startsWith("0")
                if (delimiter != ';' && !isLeadingZeroOrEmpty && afterComma.length == 3 && beforeDigits.length <= 3) {
                    cleaned.replace(",", "")
                } else {
                    cleaned.replace(",", ".")
                }
            }
            else -> cleaned.replace(",", "")
        }
        return try {
            BigDecimal(normalized).abs()
        } catch (_: Exception) {
            null
        }
    }

    private fun parseTimestamp(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val s = raw.trim()
        // Epoch numeric seconds or millis
        s.toLongOrNull()?.let { num ->
            return if (num > 10_000_000_000L) num else num * 1000L
        }
        // ISO Instant / OffsetDateTime / ZonedDateTime
        runCatching { return Instant.parse(s).toEpochMilli() }
        runCatching { return OffsetDateTime.parse(s).toInstant().toEpochMilli() }
        runCatching { return ZonedDateTime.parse(s).toInstant().toEpochMilli() }
        // RFC 1123 / 2822
        runCatching { return ZonedDateTime.parse(s, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
        // "2023-06-01 19:31:54-04:00" (space instead of 'T', with offset)
        for (fmt in offsetDateTimePatterns) {
            runCatching { return OffsetDateTime.parse(s, fmt).toInstant().toEpochMilli() }
        }

        // Explicit UTC suffix, otherwise no zone: treat as the phone's local time.
        val isUtc = s.endsWith(" UTC") || s.endsWith(" GMT") || s.endsWith("Z")
        val zone: ZoneId = if (isUtc) ZoneOffset.UTC else ZoneId.systemDefault()
        val withoutUtc = s.removeSuffix(" UTC").removeSuffix(" GMT").removeSuffix("Z").trim()
        for (fmt in dateTimePatterns) {
            runCatching {
                return LocalDateTime.parse(withoutUtc, fmt).atZone(zone).toInstant().toEpochMilli()
            }
        }
        for (fmt in dateOnlyPatterns) {
            runCatching {
                return LocalDate.parse(withoutUtc, fmt).atStartOfDay(zone).toInstant().toEpochMilli()
            }
        }
        return null
    }

    private fun detectDelimiter(content: String): Char {
        val sampleLines = content.lineSequence().filter { it.isNotBlank() }.take(10).toList()
        var commas = 0
        var semis = 0
        var tabs = 0
        for (line in sampleLines) {
            var inQuotes = false
            for (ch in line) {
                when (ch) {
                    '"' -> inQuotes = !inQuotes
                    ',' -> if (!inQuotes) commas++
                    ';' -> if (!inQuotes) semis++
                    '\t' -> if (!inQuotes) tabs++
                }
            }
        }
        return when {
            semis > commas && semis >= tabs -> ';'
            tabs > commas && tabs > semis -> '\t'
            else -> ','
        }
    }

    private fun parseRfc4180(content: String, delimiter: Char): List<Pair<Int, List<String>>> {
        val records = mutableListOf<Pair<Int, List<String>>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var lineNumber = 1
        var rowStartLine = 1
        var i = 0
        val len = content.length

        while (i < len) {
            val ch = content[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < len && content[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    if (ch == '\n') lineNumber++
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> if (field.isEmpty()) inQuotes = true else field.append('"')
                    delimiter -> {
                        currentRow.add(field.toString())
                        field.clear()
                    }
                    '\r' -> {
                        if (i + 1 < len && content[i + 1] == '\n') i++
                        currentRow.add(field.toString())
                        field.clear()
                        records.add(rowStartLine to currentRow.toList())
                        currentRow.clear()
                        lineNumber++
                        rowStartLine = lineNumber
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.clear()
                        records.add(rowStartLine to currentRow.toList())
                        currentRow.clear()
                        lineNumber++
                        rowStartLine = lineNumber
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            records.add(rowStartLine to currentRow.toList())
        }
        return records
    }
}
