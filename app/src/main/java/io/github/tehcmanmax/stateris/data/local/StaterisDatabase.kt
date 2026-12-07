package io.github.tehcmanmax.stateris.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        PortfolioEntity::class,
        AssetEntity::class,
        TransactionEntity::class,
        TrackedWalletEntity::class,
        WalletTokenStateEntity::class,
        PriceAlertEntity::class,
        PriceHistoryCacheEntity::class,
        PortfolioSnapshotEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class StaterisDatabase : RoomDatabase() {
    abstract fun portfolioDao(): PortfolioDao
    abstract fun assetDao(): AssetDao
    abstract fun transactionDao(): TransactionDao
    abstract fun trackedWalletDao(): TrackedWalletDao
    abstract fun walletTokenStateDao(): WalletTokenStateDao
    abstract fun priceAlertDao(): PriceAlertDao
    abstract fun priceHistoryCacheDao(): PriceHistoryCacheDao
    abstract fun portfolioSnapshotDao(): PortfolioSnapshotDao

    companion object {
        fun build(context: Context): StaterisDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                StaterisDatabase::class.java,
                "stateris.db"
            ).build()
    }
}
