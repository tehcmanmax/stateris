package io.github.tehcmanmax.stateris.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import io.github.tehcmanmax.stateris.domain.model.Blockchain
import kotlinx.coroutines.flow.Flow

@Dao
interface PortfolioDao {
    @Query("SELECT * FROM portfolios ORDER BY isDefault DESC, createdAt ASC")
    fun observeAll(): Flow<List<PortfolioEntity>>

    @Query("SELECT * FROM portfolios ORDER BY isDefault DESC, createdAt ASC")
    suspend fun getAll(): List<PortfolioEntity>

    @Query("SELECT * FROM portfolios WHERE id = :id")
    suspend fun getById(id: Long): PortfolioEntity?

    @Query("SELECT COUNT(*) FROM portfolios")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(portfolio: PortfolioEntity): Long

    @Update
    suspend fun update(portfolio: PortfolioEntity)

    @Delete
    suspend fun delete(portfolio: PortfolioEntity)

    @Query("DELETE FROM portfolios")
    suspend fun deleteAll()
}

@Dao
interface AssetDao {
    @Query("SELECT * FROM assets ORDER BY CASE WHEN marketCapRank IS NULL THEN 999999 ELSE marketCapRank END ASC, symbol ASC")
    fun observeAll(): Flow<List<AssetEntity>>

    @Query("SELECT * FROM assets WHERE isWatchlisted = 1 ORDER BY CASE WHEN marketCapRank IS NULL THEN 999999 ELSE marketCapRank END ASC, symbol ASC")
    fun observeWatchlist(): Flow<List<AssetEntity>>

    @Query("SELECT * FROM assets WHERE id = :id")
    fun observeById(id: String): Flow<AssetEntity?>

    @Query("SELECT * FROM assets WHERE id = :id")
    suspend fun getById(id: String): AssetEntity?

    @Query("SELECT * FROM assets")
    suspend fun getAll(): List<AssetEntity>

    @Query("SELECT * FROM assets WHERE LOWER(symbol) = LOWER(:symbol) ORDER BY CASE WHEN marketCapRank IS NULL THEN 999999 ELSE marketCapRank END ASC")
    suspend fun findBySymbol(symbol: String): List<AssetEntity>

    @Query("SELECT * FROM assets WHERE LOWER(contractAddress) = LOWER(:contract) AND blockchain = :chain LIMIT 1")
    suspend fun findByContract(contract: String, chain: Blockchain): AssetEntity?

    @Query("SELECT * FROM assets WHERE id IN (SELECT DISTINCT assetId FROM transactions) OR isWatchlisted = 1 OR id IN (SELECT DISTINCT assetId FROM price_alerts)")
    suspend fun getActiveAndWatched(): List<AssetEntity>

    @Query("SELECT * FROM assets WHERE LOWER(symbol) LIKE '%' || LOWER(:query) || '%' OR LOWER(name) LIKE '%' || LOWER(:query) || '%' ORDER BY CASE WHEN LOWER(symbol) = LOWER(:query) THEN 0 WHEN LOWER(symbol) LIKE LOWER(:query) || '%' THEN 1 ELSE 2 END, CASE WHEN marketCapRank IS NULL THEN 999999 ELSE marketCapRank END ASC LIMIT 80")
    suspend fun searchLocal(query: String): List<AssetEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(assets: List<AssetEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(asset: AssetEntity): Long

    // @Upsert updates rows in place. REPLACE would delete + re-insert, which breaks the
    // transactions -> assets foreign key (and cascades away price alerts).
    @Upsert
    suspend fun upsert(asset: AssetEntity)

    @Upsert
    suspend fun upsertAll(assets: List<AssetEntity>)

    @Query("UPDATE assets SET isWatchlisted = :watched WHERE id = :assetId")
    suspend fun setWatchlisted(assetId: String, watched: Boolean)

    @Query("""
        UPDATE assets SET
            currentPriceUsd = :priceUsd,
            change24hPct = COALESCE(:change24hPct, change24hPct),
            high24hUsd = CASE WHEN :high24hUsd > 0 THEN :high24hUsd ELSE high24hUsd END,
            low24hUsd = CASE WHEN :low24hUsd > 0 THEN :low24hUsd ELSE low24hUsd END,
            volume24hUsd = CASE WHEN :volume24hUsd > 0 THEN :volume24hUsd ELSE volume24hUsd END,
            marketCapUsd = CASE WHEN :marketCapUsd > 0 THEN :marketCapUsd ELSE marketCapUsd END,
            marketCapRank = COALESCE(:rank, marketCapRank),
            circulatingSupply = CASE WHEN :supply > 0 THEN :supply ELSE circulatingSupply END,
            imageUrl = COALESCE(:imageUrl, imageUrl),
            lastUpdatedMillis = :updatedAt
        WHERE id = :id
    """)
    suspend fun updateMarketQuote(
        id: String,
        priceUsd: Double,
        change24hPct: Double?,
        high24hUsd: Double = 0.0,
        low24hUsd: Double = 0.0,
        volume24hUsd: Double = 0.0,
        marketCapUsd: Double = 0.0,
        rank: Int? = null,
        supply: Double = 0.0,
        imageUrl: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE assets SET sparkline7d = :sparkline WHERE id = :id")
    suspend fun updateSparkline(id: String, sparkline: List<Double>)

    @Query("SELECT COUNT(*) FROM assets")
    suspend fun count(): Int
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY timestampMillis DESC, id DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE portfolioId = :portfolioId ORDER BY timestampMillis DESC, id DESC")
    fun observeByPortfolio(portfolioId: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE assetId = :assetId ORDER BY timestampMillis DESC, id DESC")
    fun observeByAsset(assetId: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE walletId = :walletId ORDER BY timestampMillis DESC, id DESC")
    fun observeByWallet(walletId: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY timestampMillis ASC, id ASC")
    suspend fun getAllAscending(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE portfolioId = :portfolioId ORDER BY timestampMillis ASC, id ASC")
    suspend fun getByPortfolioAscending(portfolioId: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT externalTxId FROM transactions WHERE externalTxId IS NOT NULL")
    suspend fun getAllExternalIds(): List<String>

    @Query("SELECT COUNT(*) FROM transactions WHERE walletId = :walletId")
    suspend fun countByWallet(walletId: Long): Int

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(tx: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(txs: List<TransactionEntity>): List<Long>

    @Update
    suspend fun update(tx: TransactionEntity)

    @Query("UPDATE transactions SET isPending = 0, timestampMillis = :ts, notes = :notes WHERE externalTxId = :extId AND isPending = 1")
    suspend fun confirmPendingByExternalId(extId: String, ts: Long, notes: String?): Int

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transactions WHERE walletId = :walletId AND isAutoDetected = 1")
    suspend fun deleteAutoDetectedByWallet(walletId: Long)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface TrackedWalletDao {
    @Query("SELECT * FROM tracked_wallets ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<TrackedWalletEntity>>

    @Query("SELECT * FROM tracked_wallets ORDER BY createdAt DESC")
    suspend fun getAll(): List<TrackedWalletEntity>

    @Query("SELECT * FROM tracked_wallets WHERE autoSyncEnabled = 1")
    suspend fun getAutoSyncEnabled(): List<TrackedWalletEntity>

    @Query("SELECT * FROM tracked_wallets WHERE id = :id")
    suspend fun getById(id: Long): TrackedWalletEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(wallet: TrackedWalletEntity): Long

    @Update
    suspend fun update(wallet: TrackedWalletEntity)

    @Query("DELETE FROM tracked_wallets WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM tracked_wallets")
    suspend fun deleteAll()
}

@Dao
interface WalletTokenStateDao {
    @Query("SELECT * FROM wallet_token_states WHERE walletId = :walletId")
    suspend fun getByWallet(walletId: Long): List<WalletTokenStateEntity>

    @Query("SELECT * FROM wallet_token_states")
    fun observeAll(): Flow<List<WalletTokenStateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(states: List<WalletTokenStateEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: WalletTokenStateEntity)

    @Query("DELETE FROM wallet_token_states WHERE walletId = :walletId")
    suspend fun deleteByWallet(walletId: Long)
}

@Dao
interface PriceAlertDao {
    @Query("SELECT * FROM price_alerts ORDER BY enabled DESC, createdAt DESC")
    fun observeAll(): Flow<List<PriceAlertEntity>>

    @Query("SELECT * FROM price_alerts WHERE assetId = :assetId ORDER BY createdAt DESC")
    fun observeByAsset(assetId: String): Flow<List<PriceAlertEntity>>

    @Query("SELECT * FROM price_alerts WHERE enabled = 1")
    suspend fun getEnabled(): List<PriceAlertEntity>

    @Query("SELECT * FROM price_alerts")
    suspend fun getAll(): List<PriceAlertEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(alert: PriceAlertEntity): Long

    @Update
    suspend fun update(alert: PriceAlertEntity)

    @Query("DELETE FROM price_alerts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM price_alerts")
    suspend fun deleteAll()
}

@Dao
interface PriceHistoryCacheDao {
    @Query("SELECT * FROM price_history_cache WHERE assetId = :assetId AND rangeKey = :rangeKey")
    suspend fun get(assetId: String, rangeKey: String): PriceHistoryCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: PriceHistoryCacheEntity)

    @Query("DELETE FROM price_history_cache WHERE fetchedAtMillis < :olderThanMillis")
    suspend fun prune(olderThanMillis: Long)
}

@Dao
interface PortfolioSnapshotDao {
    @Query("SELECT * FROM portfolio_snapshots WHERE portfolioId = :portfolioId AND bucketTimestampMillis >= :sinceMillis ORDER BY bucketTimestampMillis ASC")
    fun observeSince(portfolioId: Long, sinceMillis: Long): Flow<List<PortfolioSnapshotEntity>>

    @Query("SELECT * FROM portfolio_snapshots WHERE portfolioId = :portfolioId ORDER BY bucketTimestampMillis ASC")
    suspend fun getByPortfolio(portfolioId: Long): List<PortfolioSnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(snapshot: PortfolioSnapshotEntity)

    @Query("DELETE FROM portfolio_snapshots")
    suspend fun deleteAll()
}
