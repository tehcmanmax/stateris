package io.github.tehcmanmax.stateris.data.repository

import androidx.room.withTransaction
import io.github.tehcmanmax.stateris.BuildConfig
import io.github.tehcmanmax.stateris.data.local.AssetEntity
import io.github.tehcmanmax.stateris.data.local.PortfolioEntity
import io.github.tehcmanmax.stateris.data.local.PortfolioSnapshotEntity
import io.github.tehcmanmax.stateris.data.local.PriceAlertEntity
import io.github.tehcmanmax.stateris.data.local.PriceHistoryCacheEntity
import io.github.tehcmanmax.stateris.data.local.StaterisDatabase
import io.github.tehcmanmax.stateris.data.local.TrackedWalletEntity
import io.github.tehcmanmax.stateris.data.local.TransactionEntity
import io.github.tehcmanmax.stateris.data.local.WalletTokenStateEntity
import io.github.tehcmanmax.stateris.data.preferences.UserPreferencesRepository
import io.github.tehcmanmax.stateris.data.remote.LiveQuote
import io.github.tehcmanmax.stateris.data.remote.MarketDataService
import io.github.tehcmanmax.stateris.data.remote.WalletSyncService
import io.github.tehcmanmax.stateris.domain.csv.QuoteHoldingSyncMatcher
import io.github.tehcmanmax.stateris.domain.csv.TransactionCsvExporter
import io.github.tehcmanmax.stateris.domain.csv.TransactionCsvParser
import io.github.tehcmanmax.stateris.domain.engine.MarketTickers
import io.github.tehcmanmax.stateris.domain.engine.NumberFormatter
import io.github.tehcmanmax.stateris.domain.engine.PortfolioCalculator
import io.github.tehcmanmax.stateris.domain.model.AlertCondition
import io.github.tehcmanmax.stateris.domain.model.AssetType
import io.github.tehcmanmax.stateris.domain.model.BackupAlert
import io.github.tehcmanmax.stateris.domain.model.BackupAsset
import io.github.tehcmanmax.stateris.domain.model.BackupIntegrity
import io.github.tehcmanmax.stateris.domain.model.BackupPayload
import io.github.tehcmanmax.stateris.domain.model.BackupPortfolio
import io.github.tehcmanmax.stateris.domain.model.BackupTransaction
import io.github.tehcmanmax.stateris.domain.model.BackupWallet
import io.github.tehcmanmax.stateris.domain.model.Blockchain
import io.github.tehcmanmax.stateris.domain.model.ChartPoint
import io.github.tehcmanmax.stateris.domain.model.CsvImportPreview
import io.github.tehcmanmax.stateris.domain.model.MarketDataHealth
import io.github.tehcmanmax.stateris.domain.model.ParsedCsvRow
import io.github.tehcmanmax.stateris.domain.model.TimeRange
import io.github.tehcmanmax.stateris.domain.model.TransactionWay
import io.github.tehcmanmax.stateris.domain.model.WalletSyncResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.math.BigDecimal
import java.time.Instant

data class TriggeredAlertEvent(
    val alertId: Long,
    val symbol: String,
    val assetName: String,
    val condition: AlertCondition,
    val targetValue: Double,
    val currentPriceUsd: Double,
    val change24hPct: Double
)

data class InflowNotificationEvent(
    val walletLabel: String,
    val chain: Blockchain,
    val symbol: String,
    val amount: BigDecimal,
    val valueUsd: Double
)

class StaterisRepository(
    private val db: StaterisDatabase,
    val prefs: UserPreferencesRepository,
    private val marketService: MarketDataService,
    private val walletService: WalletSyncService
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val refreshMutex = Mutex()
    private val seedMutex = Mutex()

    /** Crypto assets already looked up on CoinGecko this session, so a miss is not retried every refresh. */
    private val geckoLookupAttempted = mutableSetOf<String>()

    private val _marketHealth = MutableStateFlow(MarketDataHealth())
    val marketHealth: StateFlow<MarketDataHealth> = _marketHealth.asStateFlow()

    private val _isRefreshingPrices = MutableStateFlow(false)
    val isRefreshingPrices: StateFlow<Boolean> = _isRefreshingPrices.asStateFlow()

    private val _syncingWalletIds = MutableStateFlow<Set<Long>>(emptySet())
    val syncingWalletIds: StateFlow<Set<Long>> = _syncingWalletIds.asStateFlow()

    val portfolios: Flow<List<PortfolioEntity>> = db.portfolioDao().observeAll()
    val assets: Flow<List<AssetEntity>> = db.assetDao().observeAll()
    val watchlist: Flow<List<AssetEntity>> = db.assetDao().observeWatchlist()
    val transactions: Flow<List<TransactionEntity>> = db.transactionDao().observeAll()
    val wallets: Flow<List<TrackedWalletEntity>> = db.trackedWalletDao().observeAll()
    val alerts: Flow<List<PriceAlertEntity>> = db.priceAlertDao().observeAll()

    fun observeAsset(assetId: String): Flow<AssetEntity?> = db.assetDao().observeById(assetId)
    fun observeTransactionsByAsset(assetId: String): Flow<List<TransactionEntity>> =
        db.transactionDao().observeByAsset(assetId)
    fun observeTransactionsByWallet(walletId: Long): Flow<List<TransactionEntity>> =
        db.transactionDao().observeByWallet(walletId)
    fun observeAlertsByAsset(assetId: String): Flow<List<PriceAlertEntity>> =
        db.priceAlertDao().observeByAsset(assetId)
    fun observeSnapshots(portfolioId: Long, sinceMillis: Long): Flow<List<PortfolioSnapshotEntity>> =
        db.portfolioSnapshotDao().observeSince(portfolioId, sinceMillis)

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        seedMutex.withLock {
            db.withTransaction {
                if (db.portfolioDao().count() == 0) {
                    db.portfolioDao().insert(
                        PortfolioEntity(
                            name = "Main Portfolio",
                            colorHex = 0xFF3B82F6L,
                            iconName = "vault",
                            isDefault = true
                        )
                    )
                }
                if (db.assetDao().count() < SeedAssets.initialCatalog.size) {
                    db.assetDao().insertIgnore(SeedAssets.initialCatalog)
                }
            }
            repairDuplicateSyncedHoldings()
            updateBtcEthHealthFromDb()
        }
    }

    suspend fun createPortfolio(name: String, colorHex: Long = 0xFF3B82F6L): Long =
        withContext(Dispatchers.IO) {
            db.portfolioDao().insert(
                PortfolioEntity(name = name.trim(), colorHex = colorHex, isDefault = false)
            )
        }

    suspend fun renamePortfolio(portfolio: PortfolioEntity, newName: String) =
        withContext(Dispatchers.IO) {
            db.portfolioDao().update(portfolio.copy(name = newName.trim()))
        }

    suspend fun deletePortfolio(portfolio: PortfolioEntity) = withContext(Dispatchers.IO) {
        if (db.portfolioDao().count() <= 1) return@withContext
        db.portfolioDao().delete(portfolio)
        if (prefs.current().selectedPortfolioId == portfolio.id) {
            prefs.setSelectedPortfolio(0L)
        }
    }

    suspend fun getDefaultPortfolioId(): Long = withContext(Dispatchers.IO) {
        ensureSeeded()
        db.portfolioDao().getAll().first().id
    }

    suspend fun toggleWatchlist(assetId: String) = withContext(Dispatchers.IO) {
        val asset = db.assetDao().getById(assetId) ?: return@withContext
        db.assetDao().setWatchlisted(assetId, !asset.isWatchlisted)
    }

    suspend fun ensureAssetExists(asset: AssetEntity) = withContext(Dispatchers.IO) {
        db.assetDao().insertIgnore(asset)
    }

    suspend fun createCustomAsset(
        symbol: String,
        name: String,
        type: AssetType,
        priceUsd: Double,
        contractAddress: String? = null,
        blockchain: Blockchain? = null
    ): AssetEntity = withContext(Dispatchers.IO) {
        val cleanSym = symbol.trim().uppercase()
        val trimmedContract = contractAddress?.trim()?.takeIf { it.isNotEmpty() }
        val storedContract = if (trimmedContract != null && blockchain?.isEvm == true) {
            trimmedContract.lowercase()
        } else {
            trimmedContract
        }
        val id = if (trimmedContract != null && blockchain != null) {
            "token:${blockchain.llamaSlug}:${trimmedContract.lowercase()}"
        } else {
            "custom:${cleanSym.lowercase()}:${System.currentTimeMillis()}"
        }
        val entity = AssetEntity(
            id = id,
            symbol = cleanSym,
            name = name.trim().ifEmpty { cleanSym },
            type = type,
            contractAddress = storedContract,
            blockchain = blockchain,
            currentPriceUsd = priceUsd.coerceAtLeast(0.0),
            isCustom = trimmedContract == null,
            accentColor = blockchain?.accentHex ?: SeedAssets.deterministicColor(cleanSym),
            lastUpdatedMillis = System.currentTimeMillis()
        )
        db.assetDao().upsert(entity)
        entity
    }

    suspend fun updateCustomAssetPrice(assetId: String, newPriceUsd: Double) = withContext(Dispatchers.IO) {
        db.assetDao().updateMarketQuote(id = assetId, priceUsd = newPriceUsd.coerceAtLeast(0.0), change24hPct = null)
    }

    suspend fun saveTransaction(tx: TransactionEntity, isEdit: Boolean = false): Long =
        withContext(Dispatchers.IO) {
            val id = db.withTransaction {
                if (isEdit && tx.id > 0L) {
                    val existing = db.transactionDao().getById(tx.id)
                    if (existing != null) {
                        deleteCompanionQuoteSyncLeg(existing)
                    }
                    db.transactionDao().update(tx)
                    if (tx.syncHolding && !tx.quoteAmount.isNullOrBlank() && !tx.quoteCurrency.isNullOrBlank()) {
                        applyQuoteHoldingSync(tx)
                    }
                    tx.id
                } else {
                    val inserted = db.transactionDao().insertIgnore(tx)
                    if (inserted > 0L && tx.syncHolding && !tx.quoteAmount.isNullOrBlank() && !tx.quoteCurrency.isNullOrBlank()) {
                        applyQuoteHoldingSync(tx)
                    }
                    inserted
                }
            }
            recordCurrentPortfolioSnapshots()
            id
        }

    suspend fun getTransactionById(id: Long): TransactionEntity? = withContext(Dispatchers.IO) {
        db.transactionDao().getById(id)
    }

    suspend fun deleteTransaction(id: Long) = withContext(Dispatchers.IO) {
        db.withTransaction {
            val existing = db.transactionDao().getById(id)
            db.transactionDao().deleteById(id)
            if (existing != null) {
                deleteCompanionQuoteSyncLeg(existing)
            }
        }
        recordCurrentPortfolioSnapshots()
    }

    private suspend fun deleteCompanionQuoteSyncLeg(existing: TransactionEntity) {
        if (!existing.syncHolding || existing.quoteCurrency.isNullOrBlank()) return
        val expectedWay = QuoteHoldingSyncMatcher.counterWayFor(existing.way) ?: return
        val expectedNote = QuoteHoldingSyncMatcher.staterisSyncNote(existing.way, existing.assetId)
        val expectedAmt = NumberFormatter.safeBigDecimal(existing.quoteAmount).abs()
        val companion = db.transactionDao().getByPortfolioAscending(existing.portfolioId).firstOrNull { candidate ->
            candidate.id != existing.id &&
                candidate.externalTxId == null &&
                candidate.timestampMillis == existing.timestampMillis &&
                candidate.way == expectedWay &&
                candidate.notes == expectedNote &&
                candidate.quoteCurrency.equals(existing.quoteCurrency, ignoreCase = true) &&
                (expectedAmt <= BigDecimal.ZERO || NumberFormatter.safeBigDecimal(candidate.baseAmount).abs().compareTo(expectedAmt) == 0)
        }
        if (companion != null) {
            db.transactionDao().deleteById(companion.id)
        }
    }

    private suspend fun applyQuoteHoldingSync(tx: TransactionEntity) {
        val quoteSym = tx.quoteCurrency?.uppercase() ?: return
        val quoteAmt = NumberFormatter.safeBigDecimal(tx.quoteAmount).abs()
        if (quoteAmt <= BigDecimal.ZERO) return
        val quoteAsset = resolveOrCreateAsset(quoteSym, quoteSym, inferAssetType(quoteSym))
        val counterWay = QuoteHoldingSyncMatcher.counterWayFor(tx.way) ?: return
        val counterTx = TransactionEntity(
            portfolioId = tx.portfolioId,
            assetId = quoteAsset.id,
            way = counterWay,
            baseAmount = quoteAmt.stripTrailingZeros().toPlainString(),
            quoteCurrency = quoteSym,
            exchange = tx.exchange,
            broker = tx.broker,
            notes = QuoteHoldingSyncMatcher.staterisSyncNote(tx.way, tx.assetId),
            timestampMillis = tx.timestampMillis,
            syncHolding = false
        )
        db.transactionDao().insertIgnore(counterTx)
    }

    // -------------------------------------------------------------------------
    // Market Data Refresh & History
    // -------------------------------------------------------------------------
    suspend fun refreshMarketCatalog(force: Boolean = false) = withContext(Dispatchers.IO) {
        val last = _marketHealth.value.lastPriceRefreshMillis
        if (!force && System.currentTimeMillis() - last < 45_000L) return@withContext

        refreshMutex.withLock {
            _isRefreshingPrices.value = true
            try {
                val currentPrefs = prefs.current()
                val fx = marketService.fetchFxRates()
                _marketHealth.update { it.copy(fxRatesFromUsd = fx.ratesFromUsd, lastFxSource = fx.sourceLabel) }

                // 1. Refresh top market catalog (CoinGecko -> GitHub Pages CDN -> CoinPaprika)
                val catalogBatch = marketService.fetchTopCryptoMarkets(currentPrefs, limit = 100)
                if (catalogBatch.discoveredAssets.isNotEmpty()) {
                    val existing = db.assetDao().getAll().associateBy { it.id }
                    val merged = catalogBatch.discoveredAssets.map { fresh ->
                        val prev = existing[fresh.id]
                        if (prev != null) {
                            fresh.copy(
                                isWatchlisted = prev.isWatchlisted,
                                binanceSymbol = prev.binanceSymbol ?: fresh.binanceSymbol,
                                coinPaprikaId = prev.coinPaprikaId ?: fresh.coinPaprikaId,
                                sparkline7d = fresh.sparkline7d.ifEmpty { prev.sparkline7d }
                            )
                        } else fresh
                    }
                    db.assetDao().upsertAll(merged)
                }

                repairAssetIdentities()

                // 2. Refresh active holdings & watchlisted assets using high-quota Binance + DefiLlama + Yahoo
                val activeAssets = (db.assetDao().getActiveAndWatched() + db.assetDao().getAll().filter { it.type != AssetType.CRYPTO })
                    .distinctBy { it.id }
                val (firstQuotes, liveSource) = marketService.refreshAssetQuotes(activeAssets, fx.ratesFromUsd)
                val liveQuotes = firstQuotes + resolveUnpricedCrypto(activeAssets, firstQuotes.keys, fx.ratesFromUsd)
                val now = System.currentTimeMillis()
                for ((id, q) in liveQuotes) {
                    db.assetDao().updateMarketQuote(
                        id = id,
                        priceUsd = q.priceUsd,
                        change24hPct = q.change24hPct,
                        high24hUsd = q.high24hUsd,
                        low24hUsd = q.low24hUsd,
                        volume24hUsd = q.volume24hUsd,
                        marketCapUsd = q.marketCapUsd,
                        rank = q.rank,
                        supply = q.supply,
                        imageUrl = q.imageUrl,
                        updatedAt = now
                    )
                    if (q.sparkline7d.isNotEmpty()) {
                        db.assetDao().updateSparkline(id, q.sparkline7d)
                    }
                }

                val combinedSource = listOf(catalogBatch.sourceLabel, liveSource)
                    .filter { it.isNotBlank() && it != "Offline cache" && it != "Cached" }
                    .distinct()
                    .joinToString(" · ")
                    .ifEmpty { "Cached" }

                updateBtcEthHealthFromDb(now, combinedSource)
                recordCurrentPortfolioSnapshots()
            } finally {
                _isRefreshingPrices.value = false
            }
        }
    }

    suspend fun getAssetPriceHistory(asset: AssetEntity, range: TimeRange, force: Boolean = false): List<ChartPoint> =
        withContext(Dispatchers.IO) {
            val ttl = when (range) {
                TimeRange.H1, TimeRange.D1 -> 3L * 60_000L
                TimeRange.W1, TimeRange.M1 -> 20L * 60_000L
                else -> 2L * 3_600_000L
            }
            val cached = db.priceHistoryCacheDao().get(asset.id, range.name)
            val now = System.currentTimeMillis()
            if (!force && cached != null && now - cached.fetchedAtMillis < ttl) {
                val parsed = decodeChartPoints(cached.pointsJson)
                if (parsed.size >= 2) return@withContext parsed
            }
            val live = marketService.fetchPriceHistory(
                asset = asset,
                range = range,
                prefs = prefs.current(),
                fxRatesFromUsd = _marketHealth.value.fxRatesFromUsd
            )
            if (live.size >= 2) {
                db.priceHistoryCacheDao().upsert(
                    PriceHistoryCacheEntity(asset.id, range.name, encodeChartPoints(live), now)
                )
                return@withContext live
            }
            cached?.let { decodeChartPoints(it.pointsJson) } ?: emptyList()
        }

    suspend fun searchAssets(query: String, includeRemote: Boolean = true): List<AssetEntity> =
        withContext(Dispatchers.IO) {
            val q = query.trim()
            if (q.isEmpty()) return@withContext db.assetDao().getAll().take(60)
            val local = db.assetDao().searchLocal(q)
            if (!includeRemote || q.length < 2) return@withContext local
            val remote = runCatching { marketService.searchRemoteAssets(q, prefs.current()) }.getOrDefault(emptyList())
            val seen = local.map { it.id }.toMutableSet()
            val extra = remote.filter { seen.add(it.id) }
            if (extra.isNotEmpty()) {
                db.assetDao().insertIgnore(extra)
            }
            local + extra
        }

    // -------------------------------------------------------------------------
    // Tracked Watch-Only Wallets & Automatic Inflow Detection
    // -------------------------------------------------------------------------
    suspend fun addWallet(
        portfolioId: Long,
        label: String,
        blockchain: Blockchain,
        address: String,
        autoSync: Boolean = true,
        notifyOnInflow: Boolean = true
    ): Long = withContext(Dispatchers.IO) {
        val entity = TrackedWalletEntity(
            portfolioId = portfolioId,
            label = label.trim().ifEmpty { "${blockchain.displayName} Wallet" },
            blockchain = blockchain,
            address = address.trim(),
            autoSyncEnabled = autoSync,
            notifyOnInflow = notifyOnInflow
        )
        db.trackedWalletDao().insert(entity)
    }

    suspend fun updateWallet(wallet: TrackedWalletEntity) = withContext(Dispatchers.IO) {
        db.trackedWalletDao().update(wallet)
    }

    suspend fun deleteWallet(walletId: Long, removeAutoTransactions: Boolean) = withContext(Dispatchers.IO) {
        db.withTransaction {
            if (removeAutoTransactions) {
                db.transactionDao().deleteAutoDetectedByWallet(walletId)
            }
            db.trackedWalletDao().deleteById(walletId)
        }
        recordCurrentPortfolioSnapshots()
    }

    suspend fun syncWallet(
        walletId: Long
    ): Pair<WalletSyncResult, List<InflowNotificationEvent>> = withContext(Dispatchers.IO) {
        val wallet = db.trackedWalletDao().getById(walletId)
            ?: return@withContext WalletSyncResult(
                walletId, "Unknown", Blockchain.ETHEREUM, 0, 0, 0, BigDecimal.ZERO, "None", "Wallet not found"
            ) to emptyList()

        _syncingWalletIds.update { it + walletId }
        try {
            val currentPrefs = prefs.current()
            val prevStates = db.walletTokenStateDao().getByWallet(walletId).associateBy { it.tokenKey }
            val isFirstSync = wallet.lastSyncedMillis == 0L

            val output = walletService.syncWallet(wallet, prevStates, currentPrefs)

            // Fetch live USD prices for any newly encountered contract tokens via DefiLlama
            val contracts = (output.transactions.mapNotNull { it.contractAddress } +
                output.tokenBalances.mapNotNull { it.contractAddress }).distinct()
            val contractPrices = marketService.fetchContractPricesUsd(wallet.blockchain, contracts)

            val (syncResult, inflowAlerts) = db.withTransaction {
                val nativeAsset = db.assetDao().getById(wallet.blockchain.nativeAssetId)
                    ?: resolveOrCreateAsset(wallet.blockchain.nativeSymbol, wallet.blockchain.displayName, AssetType.CRYPTO)

                var newInflows = 0
                var newOutflows = 0
                val detectedAlerts = mutableListOf<InflowNotificationEvent>()

                for (dtx in output.transactions) {
                    val asset = if (dtx.contractAddress == null) {
                        nativeAsset
                    } else {
                        resolveOrCreateTokenAsset(
                            chain = wallet.blockchain,
                            contract = dtx.contractAddress,
                            symbol = dtx.symbol,
                            name = dtx.tokenName,
                            decimals = dtx.decimals,
                            imageUrl = dtx.imageUrl,
                            priceUsdHint = contractPrices[dtx.contractAddress.lowercase()]?.first ?: dtx.unitPriceUsdHint
                        )
                    }

                    val effectivePriceUsd = when {
                        dtx.unitPriceUsdHint != null && dtx.unitPriceUsdHint > 0.0 -> dtx.unitPriceUsdHint
                        asset.currentPriceUsd > 0.0 -> asset.currentPriceUsd
                        else -> 0.0
                    }
                    val estimatedUsd = dtx.amount.toDouble() * effectivePriceUsd

                    // Dust filter for tiny spam token inflows when price is known (always allow native coin)
                    if (dtx.contractAddress != null &&
                        currentPrefs.dustFilterUsd > 0.0 &&
                        effectivePriceUsd > 0.0 &&
                        estimatedUsd < currentPrefs.dustFilterUsd
                    ) {
                        continue
                    }

                    val entity = TransactionEntity(
                        portfolioId = wallet.portfolioId,
                        assetId = asset.id,
                        way = dtx.way,
                        baseAmount = dtx.amount.stripTrailingZeros().toPlainString(),
                        quoteAmount = if (estimatedUsd > 0.0) "%.2f".format(java.util.Locale.US, estimatedUsd) else null,
                        quoteCurrency = if (estimatedUsd > 0.0) "USD" else null,
                        unitPriceUsd = if (effectivePriceUsd > 0.0) BigDecimal.valueOf(effectivePriceUsd).stripTrailingZeros().toPlainString() else null,
                        feeAmount = dtx.feeAmount?.stripTrailingZeros()?.toPlainString(),
                        feeCurrency = dtx.feeSymbol,
                        exchange = wallet.label,
                        sentFrom = if (dtx.way == TransactionWay.DEPOSIT) dtx.counterparty ?: "ON_CHAIN" else wallet.label,
                        sentTo = if (dtx.way == TransactionWay.DEPOSIT) wallet.label else dtx.counterparty ?: "OTHER_WALLET",
                        notes = dtx.notes,
                        timestampMillis = dtx.timestampMillis,
                        walletId = wallet.id,
                        externalTxId = dtx.externalTxId,
                        txHash = dtx.txHash,
                        isAutoDetected = true,
                        isPending = dtx.isPending
                    )

                    val insertedId = db.transactionDao().insertIgnore(entity)
                    if (insertedId == -1L && !dtx.isPending) {
                        db.transactionDao().confirmPendingByExternalId(
                            extId = dtx.externalTxId,
                            ts = dtx.timestampMillis,
                            notes = dtx.notes
                        )
                    }
                    if (insertedId > 0L) {
                        if (dtx.way == TransactionWay.DEPOSIT) {
                            newInflows++
                            if (!isFirstSync && wallet.notifyOnInflow) {
                                detectedAlerts.add(
                                    InflowNotificationEvent(
                                        walletLabel = wallet.label,
                                        chain = wallet.blockchain,
                                        symbol = asset.symbol,
                                        amount = dtx.amount,
                                        valueUsd = estimatedUsd
                                    )
                                )
                            }
                        } else if (dtx.way == TransactionWay.WITHDRAW) {
                            newOutflows++
                        }
                    }
                }

                // Persist latest token states for RPC delta tracking & wallet value display
                var estWalletValueUsd = 0.0
                val newStates = output.tokenBalances.map { tb ->
                    val a = if (tb.contractAddress == null) nativeAsset
                    else resolveOrCreateTokenAsset(
                        chain = wallet.blockchain,
                        contract = tb.contractAddress,
                        symbol = tb.symbol,
                        name = tb.name,
                        decimals = tb.decimals,
                        imageUrl = tb.imageUrl,
                        priceUsdHint = contractPrices[tb.contractAddress.lowercase()]?.first
                    )
                    estWalletValueUsd += tb.balance.toDouble() * a.currentPriceUsd
                    WalletTokenStateEntity(
                        walletId = wallet.id,
                        tokenKey = tb.tokenKey,
                        assetId = a.id,
                        symbol = a.symbol,
                        balance = tb.balance.stripTrailingZeros().toPlainString(),
                        updatedAt = System.currentTimeMillis()
                    )
                }
                if (newStates.isNotEmpty()) {
                    db.walletTokenStateDao().upsertAll(newStates)
                }

                val totalTxCount = db.transactionDao().countByWallet(wallet.id)
                val statusText = when {
                    newInflows > 0 && newOutflows > 0 -> "+$newInflows in, $newOutflows out synced"
                    newInflows > 0 -> "+$newInflows new inflow${if (newInflows == 1) "" else "s"} added"
                    newOutflows > 0 -> "$newOutflows outflow${if (newOutflows == 1) "" else "s"} synced"
                    else -> "Up to date"
                }

                db.trackedWalletDao().update(
                    wallet.copy(
                        lastSyncedMillis = System.currentTimeMillis(),
                        lastSyncedBlock = maxOf(wallet.lastSyncedBlock, output.latestBlock),
                        lastNativeBalance = output.nativeBalance.stripTrailingZeros().toPlainString(),
                        lastEstimatedValueUsd = estWalletValueUsd,
                        detectedTxCount = totalTxCount,
                        lastProvider = output.providerUsed,
                        lastSyncStatus = statusText,
                        lastError = null
                    )
                )

                WalletSyncResult(
                    walletId = wallet.id,
                    walletLabel = wallet.label,
                    blockchain = wallet.blockchain,
                    newInflows = newInflows,
                    newOutflows = newOutflows,
                    totalSyncedTokens = newStates.size,
                    nativeBalance = output.nativeBalance,
                    providerUsed = output.providerUsed
                ) to detectedAlerts
            }
            recordCurrentPortfolioSnapshots()

            syncResult to inflowAlerts
        } catch (e: Throwable) {
            val msg = e.message?.take(140) ?: "Sync failed"
            db.trackedWalletDao().update(
                wallet.copy(
                    lastSyncStatus = "Sync error",
                    lastError = msg
                )
            )
            WalletSyncResult(
                walletId = wallet.id,
                walletLabel = wallet.label,
                blockchain = wallet.blockchain,
                newInflows = 0,
                newOutflows = 0,
                totalSyncedTokens = 0,
                nativeBalance = NumberFormatter.safeBigDecimal(wallet.lastNativeBalance),
                providerUsed = wallet.lastProvider ?: "None",
                error = msg
            ) to emptyList()
        } finally {
            _syncingWalletIds.update { it - walletId }
        }
    }

    suspend fun syncAllWallets(autoOnly: Boolean = false): Pair<List<WalletSyncResult>, List<InflowNotificationEvent>> =
        withContext(Dispatchers.IO) {
            val list = if (autoOnly) db.trackedWalletDao().getAutoSyncEnabled() else db.trackedWalletDao().getAll()
            val results = mutableListOf<WalletSyncResult>()
            val alerts = mutableListOf<InflowNotificationEvent>()
            for (w in list) {
                val (res, evs) = syncWallet(w.id)
                results.add(res)
                alerts.addAll(evs)
            }
            results to alerts
        }

    // -------------------------------------------------------------------------
    // Price Alerts
    // -------------------------------------------------------------------------
    suspend fun addPriceAlert(
        assetId: String,
        condition: AlertCondition,
        targetValue: Double,
        repeating: Boolean = false
    ): Long = withContext(Dispatchers.IO) {
        db.priceAlertDao().insert(
            PriceAlertEntity(assetId = assetId, condition = condition, targetValue = targetValue, repeating = repeating)
        )
    }

    suspend fun toggleAlert(alert: PriceAlertEntity) = withContext(Dispatchers.IO) {
        db.priceAlertDao().update(alert.copy(enabled = !alert.enabled))
    }

    suspend fun deleteAlert(id: Long) = withContext(Dispatchers.IO) {
        db.priceAlertDao().deleteById(id)
    }

    suspend fun evaluatePriceAlerts(): List<TriggeredAlertEvent> = withContext(Dispatchers.IO) {
        val enabled = db.priceAlertDao().getEnabled()
        if (enabled.isEmpty()) return@withContext emptyList()
        val assetsById = db.assetDao().getAll().associateBy { it.id }
        val now = System.currentTimeMillis()
        val triggered = mutableListOf<TriggeredAlertEvent>()

        for (alert in enabled) {
            val asset = assetsById[alert.assetId] ?: continue
            if (asset.currentPriceUsd <= 0.0) continue
            // Cooldown of 4 hours for repeating alerts
            if (alert.repeating && now - alert.lastTriggeredMillis < 4L * 3_600_000L) continue
            val hit = when (alert.condition) {
                AlertCondition.ABOVE -> asset.currentPriceUsd >= alert.targetValue
                AlertCondition.BELOW -> asset.currentPriceUsd <= alert.targetValue
                AlertCondition.CHANGE_24H_UP -> asset.change24hPct >= alert.targetValue
                AlertCondition.CHANGE_24H_DOWN -> asset.change24hPct <= -kotlin.math.abs(alert.targetValue)
            }
            if (hit) {
                triggered.add(
                    TriggeredAlertEvent(
                        alertId = alert.id,
                        symbol = asset.symbol,
                        assetName = asset.name,
                        condition = alert.condition,
                        targetValue = alert.targetValue,
                        currentPriceUsd = asset.currentPriceUsd,
                        change24hPct = asset.change24hPct
                    )
                )
                db.priceAlertDao().update(
                    alert.copy(
                        enabled = alert.repeating,
                        lastTriggeredMillis = now
                    )
                )
            }
        }
        triggered
    }

    // -------------------------------------------------------------------------
    // CSV Import / Export & Full JSON Backup / Restore
    // -------------------------------------------------------------------------
    suspend fun previewCsvImport(content: String, fileName: String): CsvImportPreview =
        withContext(Dispatchers.IO) {
            val existingIds = db.transactionDao().getAllExternalIds().toSet()
            TransactionCsvParser.parse(content, fileName, existingIds)
        }

    /**
     * Imports parsed rows in a single database transaction, so a failure leaves nothing half-imported.
     * [applyQuoteMovements] moves the currency that was paid/received (per row) alongside the base asset.
     */
    suspend fun commitCsvImport(
        rows: List<ParsedCsvRow>,
        requestedPortfolioId: Long,
        skipDuplicates: Boolean,
        applyQuoteMovements: Boolean
    ): Int = withContext(Dispatchers.IO) {
        ensureSeeded()
        // The screen may hold an id from before "Clear all data" recreated the portfolios.
        val portfolioId = db.portfolioDao().getById(requestedPortfolioId)?.id
            ?: db.portfolioDao().getAll().first().id
        var inserted = 0
        db.withTransaction {
            for (row in rows) {
                if (skipDuplicates && row.isDuplicate) continue
                val asset = resolveOrCreateAsset(row.baseSymbol, row.baseName, row.baseType)
                val moveQuote = applyQuoteMovements && row.affectsQuoteHolding
                val tx = TransactionEntity(
                    portfolioId = portfolioId,
                    assetId = asset.id,
                    way = row.way,
                    baseAmount = row.baseAmount,
                    quoteAmount = row.quoteAmount,
                    quoteCurrency = row.quoteCurrency,
                    feeAmount = row.feeAmount,
                    feeCurrency = row.feeCurrency,
                    exchange = row.exchange,
                    sentFrom = row.sentFrom,
                    sentTo = row.sentTo,
                    broker = row.broker,
                    notes = row.notes,
                    syncHolding = moveQuote,
                    timestampMillis = row.timestampMillis,
                    externalTxId = if (skipDuplicates) row.dedupKey else null
                )
                val id = db.transactionDao().insertIgnore(tx)
                if (id > 0L) {
                    inserted++
                    if (moveQuote) applyQuoteHoldingSync(tx)
                }
            }
        }
        recordCurrentPortfolioSnapshots()
        inserted
    }

    suspend fun exportTransactionsCsv(portfolioId: Long): String = withContext(Dispatchers.IO) {
        val txs = if (portfolioId == 0L) db.transactionDao().getAllAscending()
        else db.transactionDao().getByPortfolioAscending(portfolioId)
        val assetsById = db.assetDao().getAll().associateBy { it.id }
        TransactionCsvExporter.exportTransactionsCsv(txs, assetsById)
    }

    suspend fun exportHoldingsCsv(portfolioId: Long): String = withContext(Dispatchers.IO) {
        val txs = if (portfolioId == 0L) db.transactionDao().getAllAscending()
        else db.transactionDao().getByPortfolioAscending(portfolioId)
        val assetsById = db.assetDao().getAll().associateBy { it.id }
        val method = prefs.current().costBasisMethod
        val summary = PortfolioCalculator.computeSummary(txs, assetsById, method, _marketHealth.value.fxRatesFromUsd)
        TransactionCsvExporter.exportHoldingsSnapshotCsv(summary.holdings)
    }

    suspend fun exportFullJsonBackup(): String = withContext(Dispatchers.IO) {
        val trackedWallets = db.trackedWalletDao().getAll()
        val walletById = trackedWallets.associateBy { it.id }
        val unsignedPayload = BackupPayload(
            exportedAtIso = Instant.now().toString(),
            appVersion = BuildConfig.VERSION_NAME,
            portfolios = db.portfolioDao().getAll().map {
                BackupPortfolio(it.id, it.name, it.colorHex, it.iconName, it.isDefault, it.createdAt)
            },
            assets = db.assetDao().getActiveAndWatched().map {
                BackupAsset(
                    id = it.id, symbol = it.symbol, name = it.name, type = it.type.name,
                    coinGeckoId = it.coinGeckoId, binanceSymbol = it.binanceSymbol, yahooSymbol = it.yahooSymbol,
                    contractAddress = it.contractAddress, blockchain = it.blockchain?.name, imageUrl = it.imageUrl,
                    currentPriceUsd = it.currentPriceUsd, isWatchlisted = it.isWatchlisted,
                    isCustom = it.isCustom, accentColor = it.accentColor
                )
            },
            transactions = db.transactionDao().getAllAscending().map {
                val wallet = it.walletId?.let { wid -> walletById[wid] }
                BackupTransaction(
                    portfolioId = it.portfolioId, assetId = it.assetId, way = it.way.name,
                    baseAmount = it.baseAmount, quoteAmount = it.quoteAmount, quoteCurrency = it.quoteCurrency,
                    unitPriceUsd = it.unitPriceUsd, feeAmount = it.feeAmount, feeCurrency = it.feeCurrency,
                    feeUsd = it.feeUsd, exchange = it.exchange, sentFrom = it.sentFrom, sentTo = it.sentTo,
                    broker = it.broker, notes = it.notes, syncHolding = it.syncHolding,
                    timestampMillis = it.timestampMillis, walletId = it.walletId,
                    externalTxId = it.externalTxId, isAutoDetected = it.isAutoDetected,
                    txHash = it.txHash,
                    walletAddress = wallet?.address,
                    walletBlockchain = wallet?.blockchain?.name
                )
            },
            wallets = trackedWallets.map {
                BackupWallet(it.portfolioId, it.label, it.blockchain.name, it.address, it.autoSyncEnabled, it.notifyOnInflow)
            },
            alerts = db.priceAlertDao().getAll().map {
                BackupAlert(it.assetId, it.condition.name, it.targetValue, it.enabled, it.repeating)
            }
        )
        val payload = unsignedPayload.copy(
            integritySha256 = BackupIntegrity.computeChecksum(unsignedPayload)
        )
        json.encodeToString(BackupPayload.serializer(), payload)
    }

    suspend fun importFullJsonBackup(rawJson: String): Int = withContext(Dispatchers.IO) {
        val payload = json.decodeFromString(BackupPayload.serializer(), rawJson)
        BackupIntegrity.verify(payload)

        val count = db.withTransaction {
            val portfolioIdMap = mutableMapOf<Long, Long>()
            val existingPortfolios = db.portfolioDao().getAll()

            for (bp in payload.portfolios) {
                val match = existingPortfolios.firstOrNull { it.name.equals(bp.name, ignoreCase = true) }
                val mappedId = match?.id ?: db.portfolioDao().insert(
                    PortfolioEntity(name = bp.name, colorHex = bp.colorHex, iconName = bp.iconName, isDefault = bp.isDefault)
                )
                portfolioIdMap[bp.id] = mappedId
            }
            val fallbackPortfolioId = db.portfolioDao().getAll().firstOrNull()?.id
                ?: db.portfolioDao().insert(
                    PortfolioEntity(
                        name = "Main Portfolio",
                        colorHex = 0xFF3B82F6L,
                        iconName = "vault",
                        isDefault = true
                    )
                )

            for (ba in payload.assets) {
                val entity = AssetEntity(
                    id = ba.id, symbol = ba.symbol, name = ba.name, type = AssetType.parse(ba.type),
                    coinGeckoId = ba.coinGeckoId, binanceSymbol = ba.binanceSymbol, yahooSymbol = ba.yahooSymbol,
                    contractAddress = ba.contractAddress,
                    blockchain = ba.blockchain?.let { n -> Blockchain.entries.firstOrNull { it.name == n } },
                    imageUrl = ba.imageUrl, currentPriceUsd = ba.currentPriceUsd,
                    isWatchlisted = ba.isWatchlisted, isCustom = ba.isCustom, accentColor = ba.accentColor
                )
                db.assetDao().insertIgnore(entity)
                if (ba.isWatchlisted) db.assetDao().setWatchlisted(ba.id, true)
            }

            val existingWallets = db.trackedWalletDao().getAll()
            val walletIdByChainAddress = existingWallets.associate {
                (it.blockchain to it.address.trim().lowercase()) to it.id
            }.toMutableMap()
            val walletIdByAddress = existingWallets.associate {
                it.address.trim().lowercase() to it.id
            }.toMutableMap()

            for (bw in payload.wallets) {
                val chain = Blockchain.entries.firstOrNull { it.name == bw.blockchain } ?: continue
                val normalizedAddress = bw.address.trim().lowercase()
                val key = chain to normalizedAddress
                if (!walletIdByChainAddress.containsKey(key)) {
                    val insertedWalletId = db.trackedWalletDao().insert(
                        TrackedWalletEntity(
                            portfolioId = portfolioIdMap[bw.portfolioId] ?: fallbackPortfolioId,
                            label = bw.label, blockchain = chain, address = bw.address.trim(),
                            autoSyncEnabled = bw.autoSyncEnabled, notifyOnInflow = bw.notifyOnInflow
                        )
                    )
                    walletIdByChainAddress[key] = insertedWalletId
                    walletIdByAddress.putIfAbsent(normalizedAddress, insertedWalletId)
                }
            }

            var insertedCount = 0
            for (bt in payload.transactions) {
                if (db.assetDao().getById(bt.assetId) == null) continue
                val normalizedAddr = bt.walletAddress?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
                val resolvedChain = bt.walletBlockchain?.let { name ->
                    Blockchain.entries.firstOrNull { it.name == name }
                }
                val resolvedWalletId = normalizedAddr?.let { addr ->
                    if (resolvedChain != null) {
                        walletIdByChainAddress[resolvedChain to addr]
                    } else {
                        walletIdByAddress[addr]
                    }
                }
                val remappedExternalTxId = if (resolvedWalletId != null && bt.externalTxId != null) {
                    bt.externalTxId.replaceFirst(Regex("^w:\\d+:"), "w:$resolvedWalletId:")
                } else {
                    bt.externalTxId
                }
                val id = db.transactionDao().insertIgnore(
                    TransactionEntity(
                        portfolioId = portfolioIdMap[bt.portfolioId] ?: fallbackPortfolioId,
                        assetId = bt.assetId, way = TransactionWay.parse(bt.way),
                        baseAmount = bt.baseAmount, quoteAmount = bt.quoteAmount, quoteCurrency = bt.quoteCurrency,
                        unitPriceUsd = bt.unitPriceUsd, feeAmount = bt.feeAmount, feeCurrency = bt.feeCurrency,
                        feeUsd = bt.feeUsd, exchange = bt.exchange, sentFrom = bt.sentFrom, sentTo = bt.sentTo,
                        broker = bt.broker, notes = bt.notes, syncHolding = bt.syncHolding,
                        timestampMillis = bt.timestampMillis, walletId = resolvedWalletId,
                        externalTxId = remappedExternalTxId, txHash = bt.txHash,
                        isAutoDetected = bt.isAutoDetected
                    )
                )
                if (id > 0L) insertedCount++
            }

            val existingAlertKeys = db.priceAlertDao().getAll()
                .map { Triple(it.assetId, it.condition, it.targetValue) }
                .toMutableSet()
            for (al in payload.alerts) {
                if (db.assetDao().getById(al.assetId) == null) continue
                val cond = AlertCondition.entries.firstOrNull { it.name == al.condition } ?: AlertCondition.ABOVE
                val alertKey = Triple(al.assetId, cond, al.targetValue)
                if (existingAlertKeys.add(alertKey)) {
                    db.priceAlertDao().insert(
                        PriceAlertEntity(
                            assetId = al.assetId,
                            condition = cond,
                            targetValue = al.targetValue,
                            enabled = al.enabled,
                            repeating = al.repeating
                        )
                    )
                }
            }
            insertedCount
        }
        repairDuplicateSyncedHoldings()
        recordCurrentPortfolioSnapshots()
        count
    }

    // -------------------------------------------------------------------------
    // Demo Portfolio & Wipe Data
    // -------------------------------------------------------------------------
    suspend fun loadDemoPortfolio() = withContext(Dispatchers.IO) {
        ensureSeeded()
        val mainId = getDefaultPortfolioId()
        val stocksId = db.portfolioDao().getAll().firstOrNull { it.name == "Equities & ETFs" }?.id
            ?: db.portfolioDao().insert(PortfolioEntity(name = "Equities & ETFs", colorHex = 0xFF10B981L, iconName = "chart"))

        val day = 86_400_000L
        val now = System.currentTimeMillis()
        val demoTxs = listOf(
            TransactionEntity(portfolioId = mainId, assetId = "bitcoin", way = TransactionWay.BUY, baseAmount = "0.42", quoteAmount = "26880.00", quoteCurrency = "USD", feeAmount = "24.50", feeCurrency = "USD", exchange = "Kraken", notes = "Core cold-storage BTC accumulation", timestampMillis = now - 260 * day, externalTxId = "demo:btc:1"),
            TransactionEntity(portfolioId = mainId, assetId = "bitcoin", way = TransactionWay.BUY, baseAmount = "0.18", quoteAmount = "14940.00", quoteCurrency = "USD", feeAmount = "14.90", feeCurrency = "USD", exchange = "Kraken", notes = "DCA tranche #2", timestampMillis = now - 95 * day, externalTxId = "demo:btc:2"),
            TransactionEntity(portfolioId = mainId, assetId = "bitcoin", way = TransactionWay.TRANSFER, baseAmount = "0.60", feeAmount = "0.00012", feeCurrency = "BTC", sentFrom = "Kraken", sentTo = "Ledger Cold Vault", notes = "Moved to hardware wallet", timestampMillis = now - 90 * day, externalTxId = "demo:btc:3"),
            TransactionEntity(portfolioId = mainId, assetId = "ethereum", way = TransactionWay.BUY, baseAmount = "5.5", quoteAmount = "14575.00", quoteCurrency = "USD", feeAmount = "18.00", feeCurrency = "USD", exchange = "Coinbase", notes = "Long-term ETH stack", timestampMillis = now - 210 * day, externalTxId = "demo:eth:1"),
            TransactionEntity(portfolioId = mainId, assetId = "ethereum", way = TransactionWay.STAKING, baseAmount = "0.145", quoteAmount = "442.25", quoteCurrency = "USD", exchange = "Lido", sentFrom = "STAKING", sentTo = "MY_WALLET", notes = "Staking yield", timestampMillis = now - 28 * day, externalTxId = "demo:eth:2"),
            TransactionEntity(portfolioId = mainId, assetId = "solana", way = TransactionWay.BUY, baseAmount = "48", quoteAmount = "6144.00", quoteCurrency = "USD", feeAmount = "6.15", feeCurrency = "USD", exchange = "Binance", notes = "SOL position", timestampMillis = now - 160 * day, externalTxId = "demo:sol:1"),
            TransactionEntity(portfolioId = mainId, assetId = "solana", way = TransactionWay.SELL, baseAmount = "12", quoteAmount = "2460.00", quoteCurrency = "USD", feeAmount = "2.46", feeCurrency = "USD", exchange = "Binance", notes = "Trimmed profit", timestampMillis = now - 40 * day, externalTxId = "demo:sol:2"),
            TransactionEntity(portfolioId = mainId, assetId = "chainlink", way = TransactionWay.BUY, baseAmount = "240", quoteAmount = "3480.00", quoteCurrency = "USD", feeAmount = "4.20", feeCurrency = "USD", exchange = "Coinbase", notes = "Oracle infra bet", timestampMillis = now - 130 * day, externalTxId = "demo:link:1"),
            TransactionEntity(portfolioId = mainId, assetId = "usd-coin", way = TransactionWay.DEPOSIT, baseAmount = "6500", quoteAmount = "6500.00", quoteCurrency = "USD", exchange = "Base Vault", sentFrom = "MY_WALLET", sentTo = "Base Vault", notes = "Dry powder reserve", timestampMillis = now - 20 * day, externalTxId = "demo:usdc:1"),
            TransactionEntity(portfolioId = mainId, assetId = "arbitrum", way = TransactionWay.AIRDROP, baseAmount = "1250", quoteAmount = "900.00", quoteCurrency = "USD", sentFrom = "AIRDROP", sentTo = "MY_WALLET", notes = "Ecosystem airdrop", timestampMillis = now - 180 * day, externalTxId = "demo:arb:1"),
            TransactionEntity(portfolioId = stocksId, assetId = "fund:VOO", way = TransactionWay.BUY, baseAmount = "18", quoteAmount = "8820.00", quoteCurrency = "USD", feeAmount = "1.00", feeCurrency = "USD", broker = "Interactive Brokers", notes = "S&P 500 index core", timestampMillis = now - 220 * day, externalTxId = "demo:voo:1"),
            TransactionEntity(portfolioId = stocksId, assetId = "stock:NVDA", way = TransactionWay.BUY, baseAmount = "35", quoteAmount = "3850.00", quoteCurrency = "USD", feeAmount = "1.00", feeCurrency = "USD", broker = "Interactive Brokers", notes = "AI semiconductor holding", timestampMillis = now - 150 * day, externalTxId = "demo:nvda:1"),
            TransactionEntity(portfolioId = stocksId, assetId = "fund:VOO", way = TransactionWay.DIVIDEND, baseAmount = "18", quoteAmount = "31.40", quoteCurrency = "USD", broker = "Interactive Brokers", notes = "Quarterly ETF dividend", timestampMillis = now - 14 * day, externalTxId = "demo:voo:div")
        )
        db.transactionDao().insertAllIgnore(demoTxs)
        prefs.setOnboardingComplete(true)
        recordCurrentPortfolioSnapshots()
    }

    suspend fun clearAllUserData() = withContext(Dispatchers.IO) {
        db.withTransaction {
            db.priceAlertDao().deleteAll()
            db.transactionDao().deleteAll()
            db.trackedWalletDao().deleteAll()
            db.portfolioSnapshotDao().deleteAll()
            db.portfolioDao().deleteAll()
            db.portfolioDao().insert(
                PortfolioEntity(
                    name = "Main Portfolio",
                    colorHex = 0xFF3B82F6L,
                    iconName = "vault",
                    isDefault = true
                )
            )
        }
        prefs.setSelectedPortfolio(0L)
        ensureSeeded()
    }

    // -------------------------------------------------------------------------
    // Internal Helpers
    // -------------------------------------------------------------------------
    /**
     * Removes redundant auto-generated quote sync rows left by earlier imports where the CSV
     * already included the companion counter-leg, so existing ledgers fix themselves on upgrade.
     */
    private suspend fun repairDuplicateSyncedHoldings() {
        val repaired = db.withTransaction {
            val allTxs = db.transactionDao().getAllAscending()
            if (allTxs.size < 2) return@withTransaction false
            val assetsById = db.assetDao().getAll().associateBy { it.id }
            val (deleteIds, clearParentIds) = QuoteHoldingSyncMatcher.findRedundantSyntheticSyncs(allTxs, assetsById)
            if (deleteIds.isEmpty()) return@withTransaction false
            for (id in deleteIds) {
                db.transactionDao().deleteById(id)
            }
            val byId = allTxs.associateBy { it.id }
            for (parentId in clearParentIds) {
                byId[parentId]?.let { db.transactionDao().update(it.copy(syncHolding = false)) }
            }
            true
        }
        if (repaired) {
            recordCurrentPortfolioSnapshots()
        }
    }

    /**
     * Fixes assets created by older imports whose symbol still holds a bracketed name
     * (e.g. `GOLD (GOLD (NON EXPIRY))`) or whose Yahoo ticker points at the wrong instrument,
     * which left them without a price and valued at $0. Rows are updated in place (same id).
     */
    private suspend fun repairAssetIdentities() {
        val fixes = db.assetDao().getAll().mapNotNull { a ->
            if (a.isCustom || a.contractAddress != null) return@mapNotNull null
            val (sym, parsedName) = if (MarketTickers.hasEmbeddedName(a.symbol)) {
                MarketTickers.splitSymbolAndName(a.symbol)
            } else a.symbol to a.name
            val name = if (a.name.equals(a.symbol, ignoreCase = true)) parsedName else a.name
            val yahoo = if (a.type == AssetType.CRYPTO || a.type == AssetType.FIAT) {
                a.yahooSymbol
            } else MarketTickers.yahooTicker(sym, a.type, a.yahooSymbol?.takeUnless { MarketTickers.hasEmbeddedName(it) })
            val fixed = a.copy(symbol = sym, name = name, yahooSymbol = yahoo)
            fixed.takeIf { it != a }
        }
        if (fixes.isNotEmpty()) db.assetDao().upsertAll(fixes)
    }

    /**
     * Crypto bought via CSV or wallet sync under a bare symbol has no CoinGecko id, so if Binance does
     * not list it nothing prices it. Look the id up once, store it, and price it via DefiLlama.
     */
    private suspend fun resolveUnpricedCrypto(
        activeAssets: List<AssetEntity>,
        pricedIds: Set<String>,
        fxRatesFromUsd: Map<String, Double>
    ): Map<String, LiveQuote> {
        val orphans = activeAssets.filter {
            it.type == AssetType.CRYPTO && !it.isCustom && it.contractAddress == null &&
                it.coinGeckoId.isNullOrBlank() && it.id !in pricedIds && it.id !in geckoLookupAttempted
        }.take(5)
        if (orphans.isEmpty()) return emptyMap()
        val currentPrefs = prefs.current()
        val resolved = orphans.mapNotNull { a ->
            geckoLookupAttempted.add(a.id)
            val geckoId = marketService.lookupCoinGeckoId(a.symbol, a.name, currentPrefs) ?: return@mapNotNull null
            a.copy(coinGeckoId = geckoId)
        }
        if (resolved.isEmpty()) return emptyMap()
        db.assetDao().upsertAll(resolved)
        return marketService.refreshAssetQuotes(resolved, fxRatesFromUsd).first
    }

    private suspend fun resolveOrCreateAsset(rawSymbol: String, rawName: String, type: AssetType): AssetEntity {
        val (cleanSym, parsedName) = MarketTickers.splitSymbolAndName(rawSymbol)
        val name = if (rawName.equals(rawSymbol, ignoreCase = true)) parsedName else rawName
        val matches = db.assetDao().findBySymbol(cleanSym)
        val exact = matches.firstOrNull { it.type == type && it.name.equals(name, ignoreCase = true) }
            ?: matches.firstOrNull { it.type == type }
            ?: matches.firstOrNull()
        if (exact != null) return exact

        val id = when (type) {
            AssetType.CRYPTO -> "sym:${cleanSym.lowercase()}"
            AssetType.FIAT -> "fiat:$cleanSym"
            else -> "${type.name.lowercase()}:$cleanSym"
        }
        db.assetDao().getById(id)?.let { return it }
        val entity = AssetEntity(
            id = id,
            symbol = cleanSym,
            name = name.ifBlank { cleanSym },
            type = type,
            yahooSymbol = if (type in setOf(AssetType.STOCK, AssetType.FUND, AssetType.COMMODITY, AssetType.INDEX, AssetType.FOREX)) {
                MarketTickers.yahooTicker(cleanSym, type, null)
            } else null,
            currentPriceUsd = if (cleanSym in setOf("USD", "USDT", "USDC", "DAI", "FDUSD", "BUSD", "USDE")) 1.0 else 0.0,
            accentColor = SeedAssets.deterministicColor(cleanSym)
        )
        db.assetDao().insertIgnore(entity)
        return db.assetDao().getById(id) ?: entity
    }

    private suspend fun resolveOrCreateTokenAsset(
        chain: Blockchain,
        contract: String,
        symbol: String,
        name: String,
        decimals: Int,
        imageUrl: String?,
        priceUsdHint: Double?
    ): AssetEntity {
        val trimmedContract = contract.trim()
        val lowerContract = trimmedContract.lowercase()
        val storedContract = if (chain.isEvm) lowerContract else trimmedContract
        // Check known canonical asset first (so USDC on Base & USDC on Ethereum aggregate nicely as USDC!)
        val known = SeedAssets.popularEvmTokens[chain]?.firstOrNull { it.contract.equals(lowerContract, true) }
            ?: SeedAssets.popularSplTokens.entries.firstOrNull { it.key.equals(trimmedContract, true) }?.value
        if (known != null) {
            db.assetDao().getById(known.assetId)?.let { return it }
        }

        db.assetDao().findByContract(lowerContract, chain)?.let { existing ->
            if (priceUsdHint != null && priceUsdHint > 0.0) {
                db.assetDao().updateMarketQuote(existing.id, priceUsdHint, null, imageUrl = imageUrl)
                return existing.copy(currentPriceUsd = priceUsdHint, imageUrl = imageUrl ?: existing.imageUrl)
            }
            return existing
        }

        val id = "token:${chain.llamaSlug}:$lowerContract"
        val entity = AssetEntity(
            id = id,
            symbol = symbol.uppercase(),
            name = name.ifBlank { symbol.uppercase() },
            type = AssetType.CRYPTO,
            contractAddress = storedContract,
            blockchain = chain,
            decimals = decimals,
            imageUrl = imageUrl,
            currentPriceUsd = priceUsdHint?.coerceAtLeast(0.0) ?: 0.0,
            accentColor = SeedAssets.deterministicColor(symbol),
            lastUpdatedMillis = System.currentTimeMillis()
        )
        db.assetDao().insertIgnore(entity)
        return db.assetDao().getById(id) ?: entity
    }

    private fun inferAssetType(symbol: String): AssetType = when (symbol.uppercase()) {
        in setOf("USD", "EUR", "GBP", "CHF", "JPY", "CAD", "AUD", "PLN", "SEK", "BRL", "INR") -> AssetType.FIAT
        in MarketTickers.commoditySymbols -> AssetType.COMMODITY
        else -> AssetType.CRYPTO
    }

    private suspend fun updateBtcEthHealthFromDb(refreshedAt: Long? = null, source: String? = null) {
        val btc = db.assetDao().getById("bitcoin")?.currentPriceUsd ?: 0.0
        val eth = db.assetDao().getById("ethereum")?.currentPriceUsd ?: 0.0
        _marketHealth.update {
            it.copy(
                btcPriceUsd = btc,
                ethPriceUsd = eth,
                lastPriceRefreshMillis = refreshedAt ?: it.lastPriceRefreshMillis,
                lastPriceSource = source ?: it.lastPriceSource
            )
        }
    }

    private suspend fun recordCurrentPortfolioSnapshots() {
        val allTxs = db.transactionDao().getAllAscending()
        if (allTxs.isEmpty()) return
        val assetsById = db.assetDao().getAll().associateBy { it.id }
        val method = prefs.current().costBasisMethod
        val fx = _marketHealth.value.fxRatesFromUsd
        // Hourly bucket to avoid unbounded row growth
        val bucket = (System.currentTimeMillis() / 3_600_000L) * 3_600_000L

        val allSummary = PortfolioCalculator.computeSummary(allTxs, assetsById, method, fx)
        db.portfolioSnapshotDao().upsert(
            PortfolioSnapshotEntity(0L, bucket, allSummary.totalValueUsd.toDouble(), allSummary.totalCostBasisUsd.toDouble())
        )
        for ((pid, pTxs) in allTxs.groupBy { it.portfolioId }) {
            val s = PortfolioCalculator.computeSummary(pTxs, assetsById, method, fx)
            db.portfolioSnapshotDao().upsert(
                PortfolioSnapshotEntity(pid, bucket, s.totalValueUsd.toDouble(), s.totalCostBasisUsd.toDouble())
            )
        }
    }

    private fun encodeChartPoints(points: List<ChartPoint>): String =
        buildJsonArray {
            for (p in points) {
                add(buildJsonArray {
                    add(kotlinx.serialization.json.JsonPrimitive(p.timestampMillis))
                    add(kotlinx.serialization.json.JsonPrimitive(p.value))
                })
            }
        }.toString()

    private fun decodeChartPoints(raw: String): List<ChartPoint> =
        runCatching {
            json.parseToJsonElement(raw).jsonArray.mapNotNull { el ->
                val pair = el.jsonArray
                val ts = pair.getOrNull(0)?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                val v = pair.getOrNull(1)?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                ChartPoint(ts, v)
            }
        }.getOrDefault(emptyList())
}
