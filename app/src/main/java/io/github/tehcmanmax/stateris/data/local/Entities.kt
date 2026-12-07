package io.github.tehcmanmax.stateris.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.tehcmanmax.stateris.domain.model.AlertCondition
import io.github.tehcmanmax.stateris.domain.model.AssetType
import io.github.tehcmanmax.stateris.domain.model.Blockchain
import io.github.tehcmanmax.stateris.domain.model.TransactionWay

@Entity(tableName = "portfolios")
data class PortfolioEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val colorHex: Long = 0xFF3B82F6L,
    val iconName: String = "vault",
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "assets",
    indices = [
        Index(value = ["symbol"]),
        Index(value = ["coinGeckoId"]),
        Index(value = ["contractAddress", "blockchain"])
    ]
)
data class AssetEntity(
    @PrimaryKey val id: String,
    val symbol: String,
    val name: String,
    val type: AssetType = AssetType.CRYPTO,
    val coinGeckoId: String? = null,
    val coinPaprikaId: String? = null,
    val binanceSymbol: String? = null,
    val yahooSymbol: String? = null,
    val contractAddress: String? = null,
    val blockchain: Blockchain? = null,
    val decimals: Int = 8,
    val imageUrl: String? = null,
    val currentPriceUsd: Double = 0.0,
    val change24hPct: Double = 0.0,
    val high24hUsd: Double = 0.0,
    val low24hUsd: Double = 0.0,
    val marketCapUsd: Double = 0.0,
    val marketCapRank: Int? = null,
    val volume24hUsd: Double = 0.0,
    val circulatingSupply: Double = 0.0,
    val sparkline7d: List<Double> = emptyList(),
    val lastUpdatedMillis: Long = 0L,
    val isWatchlisted: Boolean = false,
    val isCustom: Boolean = false,
    val accentColor: Long = 0xFF3B82F6L
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = PortfolioEntity::class,
            parentColumns = ["id"],
            childColumns = ["portfolioId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = AssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["assetId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["portfolioId"]),
        Index(value = ["assetId"]),
        Index(value = ["walletId"]),
        Index(value = ["timestampMillis"]),
        Index(value = ["externalTxId"], unique = true)
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val portfolioId: Long,
    val assetId: String,
    val way: TransactionWay,
    val baseAmount: String,          // Exact BigDecimal string
    val quoteAmount: String? = null, // Total quote paid/received
    val quoteCurrency: String? = "USD",
    val unitPriceUsd: String? = null, // Explicit/derived USD price per base unit at execution
    val feeAmount: String? = null,
    val feeCurrency: String? = null,
    val feeUsd: String? = null,
    val exchange: String? = null,
    val sentFrom: String? = null,
    val sentTo: String? = null,
    val broker: String? = null,
    val notes: String? = null,
    val syncHolding: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis(),
    val walletId: Long? = null,
    val externalTxId: String? = null, // Deduplication key for auto-detected wallet txs or CSV imports
    val txHash: String? = null,
    val isAutoDetected: Boolean = false,
    val isPending: Boolean = false
)

@Entity(
    tableName = "tracked_wallets",
    foreignKeys = [
        ForeignKey(
            entity = PortfolioEntity::class,
            parentColumns = ["id"],
            childColumns = ["portfolioId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["portfolioId"]),
        Index(value = ["blockchain", "address"], unique = true)
    ]
)
data class TrackedWalletEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val portfolioId: Long,
    val label: String,
    val blockchain: Blockchain,
    val address: String,
    val autoSyncEnabled: Boolean = true,
    val notifyOnInflow: Boolean = true,
    val lastSyncedMillis: Long = 0L,
    val lastSyncedBlock: Long = 0L,
    val lastNativeBalance: String = "0",
    val lastEstimatedValueUsd: Double = 0.0,
    val detectedTxCount: Int = 0,
    val lastProvider: String? = null,
    val lastSyncStatus: String = "Pending first sync",
    val lastError: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "wallet_token_states",
    foreignKeys = [
        ForeignKey(
            entity = TrackedWalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["walletId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    primaryKeys = ["walletId", "tokenKey"]
)
data class WalletTokenStateEntity(
    val walletId: Long,
    val tokenKey: String, // "native" or lowercase contract/mint address
    val assetId: String,
    val symbol: String,
    val balance: String,  // Exact BigDecimal plain string
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "price_alerts",
    foreignKeys = [
        ForeignKey(
            entity = AssetEntity::class,
            parentColumns = ["id"],
            childColumns = ["assetId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["assetId"])]
)
data class PriceAlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val assetId: String,
    val condition: AlertCondition,
    val targetValue: Double, // USD price or 24h % magnitude
    val enabled: Boolean = true,
    val repeating: Boolean = false,
    val lastTriggeredMillis: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "price_history_cache",
    primaryKeys = ["assetId", "rangeKey"]
)
data class PriceHistoryCacheEntity(
    val assetId: String,
    val rangeKey: String,
    val pointsJson: String, // JSON array of [timestampMillis, priceUsd]
    val fetchedAtMillis: Long
)

@Entity(
    tableName = "portfolio_snapshots",
    primaryKeys = ["portfolioId", "bucketTimestampMillis"]
)
data class PortfolioSnapshotEntity(
    val portfolioId: Long, // 0L = ALL combined
    val bucketTimestampMillis: Long,
    val totalValueUsd: Double,
    val costBasisUsd: Double
)
