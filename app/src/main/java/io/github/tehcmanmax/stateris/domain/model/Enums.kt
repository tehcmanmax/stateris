package io.github.tehcmanmax.stateris.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class AssetType(val label: String, val shortLabel: String) {
    CRYPTO("Cryptocurrency", "Crypto"),
    STOCK("Stock", "Stock"),
    FUND("ETF / Fund", "Fund"),
    INDEX("Index", "Index"),
    COMMODITY("Commodity", "Commodity"),
    FOREX("Forex", "FX"),
    FIAT("Fiat Cash", "Fiat");

    companion object {
        fun parse(raw: String?): AssetType {
            val normalized = raw?.trim()?.uppercase() ?: return CRYPTO
            return when (normalized) {
                "CRYPTO", "CRYPTOCURRENCY", "COIN", "TOKEN", "ICO", "DEFI" -> CRYPTO
                "STOCK", "STOCKS", "EQUITY", "EQUITIES", "SHARE", "SHARES" -> STOCK
                "FUND", "FUNDS", "ETF", "ETFS", "MUTUAL_FUND", "MUTUAL FUND" -> FUND
                "INDEX", "INDICES", "INDEXES" -> INDEX
                "COMMODITY", "COMMODITIES", "METAL", "METALS", "GOLD" -> COMMODITY
                "FOREX", "FX" -> FOREX
                "FIAT", "CASH", "CURRENCY" -> FIAT
                else -> entries.firstOrNull { it.name == normalized } ?: CRYPTO
            }
        }
    }
}

@Serializable
enum class TransactionWay(
    val label: String,
    val csvCode: String,
    val addsQuantity: Boolean,
    val removesQuantity: Boolean,
    val isIncome: Boolean = false
) {
    BUY("Buy", "BUY", true, false),
    SELL("Sell", "SELL", false, true),
    DEPOSIT("Deposit", "DEPOSIT", true, false),
    WITHDRAW("Withdraw", "WITHDRAW", false, true),
    TRANSFER("Transfer", "TRANSFER", false, false),
    DIVIDEND("Dividend", "DIVIDEND", false, false, true),
    AIRDROP("Airdrop", "DEPOSIT", true, false, true),
    STAKING("Staking", "DEPOSIT", true, false, true),
    MINING("Mining", "MINING", true, false, true),
    FORK("Fork", "FORK", true, false, true),
    OTHER("Other", "OTHER", true, false);

    companion object {
        fun parse(raw: String?): TransactionWay = parseOrNull(raw) ?: OTHER

        /** Returns null for blank or unrecognized values so importers can flag them instead of guessing. */
        fun parseOrNull(raw: String?): TransactionWay? {
            val v = raw?.trim()?.uppercase()?.replace("-", "_")?.replace(" ", "_")
                ?.takeIf { it.isNotEmpty() } ?: return null
            return when (v) {
                "BUY", "BOUGHT", "PURCHASE", "BID", "TRADE_BUY", "MARKET_BUY", "LIMIT_BUY",
                "KAUF", "KAUFEN", "GEKAUFT" -> BUY
                "SELL", "SOLD", "SALE", "ASK", "TRADE_SELL", "MARKET_SELL", "LIMIT_SELL",
                "VERKAUF", "VERKAUFEN", "VERKAUFT" -> SELL
                "DEPOSIT", "RECEIVE", "RECEIVED", "IN", "INFLOW", "TRANSFER_IN", "SEND_IN",
                "EINZAHLUNG", "EINGANG", "ERHALTEN" -> DEPOSIT
                "WITHDRAW", "WITHDRAWAL", "SEND", "SENT", "OUT", "OUTFLOW", "TRANSFER_OUT", "SPEND",
                "AUSZAHLUNG", "AUSGANG", "GESENDET" -> WITHDRAW
                "TRANSFER", "MOVE", "INTERNAL", "SELF_TRANSFER", "ÜBERTRAGUNG", "UEBERTRAGUNG", "UMBUCHUNG" -> TRANSFER
                "DIVIDEND", "DIVIDENDS", "CASH_DIVIDEND", "DISTRIBUTION", "DIVIDENDE" -> DIVIDEND
                "AIRDROP", "GIFT", "BONUS", "REWARD", "CASHBACK" -> AIRDROP
                "STAKING", "STAKE_REWARD", "STAKING_REWARD", "INTEREST", "YIELD", "EARN" -> STAKING
                "MINING", "MINED", "POW" -> MINING
                "FORK", "HARD_FORK", "CHAIN_SPLIT" -> FORK
                else -> entries.firstOrNull { it.name == v }
            }
        }
    }
}

@Serializable
enum class CostBasisMethod(val title: String, val description: String) {
    WAC("Weighted Average (WAC)", "Blends all acquisition lots into a single average cost per unit."),
    FIFO("First In, First Out (FIFO)", "Sells the oldest acquired units first for realized P/L."),
    LIFO("Last In, First Out (LIFO)", "Sells the most recently acquired units first for realized P/L.")
}

@Serializable
enum class Blockchain(
    val displayName: String,
    val badge: String,
    val llamaSlug: String,
    val nativeSymbol: String,
    val nativeAssetId: String,
    val nativeDecimals: Int,
    val evmChainId: Int?,
    val syncCapability: String,
    val accentHex: Long,
    val explorerAddressUrl: String,
    val explorerTxUrl: String
) {
    BITCOIN(
        "Bitcoin", "BTC", "bitcoin", "BTC", "bitcoin", 8, null,
        "Full tx history (Mempool / Blockstream)", 0xFFF7931AL,
        "https://mempool.space/address/", "https://mempool.space/tx/"
    ),
    ETHEREUM(
        "Ethereum", "ETH", "ethereum", "ETH", "ethereum", 18, 1,
        "Full tx + ERC-20 history (Blockscout)", 0xFF627EEAL,
        "https://eth.blockscout.com/address/", "https://eth.blockscout.com/tx/"
    ),
    SOLANA(
        "Solana", "SOL", "solana", "SOL", "solana", 9, null,
        "Native + SPL tokens & inflows (Solana RPC)", 0xFF14F195L,
        "https://solscan.io/account/", "https://solscan.io/tx/"
    ),
    BASE(
        "Base", "BASE", "base", "ETH", "ethereum", 18, 8453,
        "Auto inflow + ERC-20 scanner (PublicNode RPC)", 0xFF0052FFL,
        "https://base.blockscout.com/address/", "https://base.blockscout.com/tx/"
    ),
    ARBITRUM(
        "Arbitrum One", "ARB", "arbitrum", "ETH", "ethereum", 18, 42161,
        "Auto inflow + ERC-20 scanner (PublicNode RPC)", 0xFF28A0F0L,
        "https://arbitrum.blockscout.com/address/", "https://arbitrum.blockscout.com/tx/"
    ),
    OPTIMISM(
        "Optimism", "OP", "optimism", "ETH", "ethereum", 18, 10,
        "Full tx + ERC-20 history (Blockscout)", 0xFFFF0420L,
        "https://explorer.optimism.io/address/", "https://explorer.optimism.io/tx/"
    ),
    POLYGON(
        "Polygon PoS", "POL", "polygon", "POL", "polygon-ecosystem-token", 18, 137,
        "Auto inflow + ERC-20 scanner (PublicNode RPC)", 0xFF8247E5L,
        "https://polygon.blockscout.com/address/", "https://polygon.blockscout.com/tx/"
    ),
    BSC(
        "BNB Smart Chain", "BNB", "bsc", "BNB", "binancecoin", 18, 56,
        "Auto inflow + BEP-20 scanner (PublicNode RPC)", 0xFFF3BA2FL,
        "https://bscscan.com/address/", "https://bscscan.com/tx/"
    ),
    AVALANCHE(
        "Avalanche C-Chain", "AVAX", "avax", "AVAX", "avalanche-2", 18, 43114,
        "Full tx + ERC-20 history (Routescan)", 0xFFE84142L,
        "https://snowtrace.io/address/", "https://snowtrace.io/tx/"
    ),
    ZKSYNC(
        "zkSync Era", "ZK", "era", "ETH", "ethereum", 18, 324,
        "Full tx + ERC-20 history (Blockscout)", 0xFF4E529AL,
        "https://zksync.blockscout.com/address/", "https://zksync.blockscout.com/tx/"
    ),
    LITECOIN(
        "Litecoin", "LTC", "litecoin", "LTC", "litecoin", 8, null,
        "Full tx history (Litecoinspace)", 0xFFBFBBBFL,
        "https://litecoinspace.org/address/", "https://litecoinspace.org/tx/"
    ),
    TRON(
        "TRON", "TRX", "tron", "TRX", "tron", 6, null,
        "Native + TRC-20 history (TronGrid)", 0xFFFF0013L,
        "https://tronscan.org/#/address/", "https://tronscan.org/#/transaction/"
    ),
    XRP(
        "XRP Ledger", "XRP", "ripple", "XRP", "ripple", 6, null,
        "Full tx history (XRPL Cluster)", 0xFF38BDF8L,
        "https://xrpscan.com/account/", "https://xrpscan.com/tx/"
    ),
    DOGECOIN(
        "Dogecoin", "DOGE", "dogecoin", "DOGE", "dogecoin", 8, null,
        "Balance & inflow watcher (BlockCypher)", 0xFFC2A633L,
        "https://dogechain.info/address/", "https://dogechain.info/tx/"
    );

    val isEvm: Boolean get() = evmChainId != null
}

@Serializable
enum class TimeRange(val label: String, val durationMillis: Long, val geckoDays: String, val binanceInterval: String, val binanceLimit: Int) {
    H1("1H", 3_600_000L, "1", "1m", 60),
    D1("24H", 86_400_000L, "1", "15m", 96),
    W1("1W", 7L * 86_400_000L, "7", "2h", 84),
    M1("1M", 30L * 86_400_000L, "30", "8h", 90),
    M3("3M", 90L * 86_400_000L, "90", "1d", 90),
    Y1("1Y", 365L * 86_400_000L, "365", "3d", 122),
    ALL("ALL", 5L * 365L * 86_400_000L, "max", "1w", 200)
}

@Serializable
enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light")
}

/** Accent colour used for buttons, selection, charts and highlights. */
enum class AccentPalette(val label: String) {
    COBALT("Cobalt"),
    EMERALD("Emerald"),
    GOLD("Gold"),
    VIOLET("Violet"),
    ROSE("Rose"),
    TEAL("Teal"),
    GRAPHITE("Graphite")
}

/** Background family used when the app is dark. */
enum class DarkStyle(val label: String) {
    GRAPHITE("Graphite"),
    MIDNIGHT("Midnight"),
    OLED("Pure black")
}

enum class HoldingSort(val label: String) {
    VALUE_DESC("Highest value"),
    VALUE_ASC("Lowest value"),
    CHANGE_24H_DESC("Top 24h gainers"),
    CHANGE_24H_ASC("Top 24h losers"),
    PROFIT_DESC("Highest profit"),
    PROFIT_PCT_DESC("Highest ROI %"),
    NAME_ASC("Name (A–Z)")
}

@Serializable
enum class DisplayCurrency(val code: String, val symbol: String, val displayName: String, val isCrypto: Boolean = false) {
    USD("USD", "$", "US Dollar"),
    EUR("EUR", "€", "Euro"),
    GBP("GBP", "£", "British Pound"),
    CHF("CHF", "CHF ", "Swiss Franc"),
    JPY("JPY", "¥", "Japanese Yen"),
    CAD("CAD", "C$", "Canadian Dollar"),
    AUD("AUD", "A$", "Australian Dollar"),
    PLN("PLN", "zł", "Polish Złoty"),
    SEK("SEK", "kr", "Swedish Krona"),
    BRL("BRL", "R$", "Brazilian Real"),
    INR("INR", "₹", "Indian Rupee"),
    BTC("BTC", "₿", "Bitcoin", isCrypto = true),
    ETH("ETH", "Ξ", "Ethereum", isCrypto = true);

    companion object {
        fun fromCode(code: String): DisplayCurrency =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: USD
    }
}

@Serializable
enum class AlertCondition(val label: String) {
    ABOVE("Price rises above"),
    BELOW("Price drops below"),
    CHANGE_24H_UP("24h change above %"),
    CHANGE_24H_DOWN("24h change below -%")
}

@Serializable
/** How often the full JSON backup is written to the user's backup folder. */
enum class BackupFrequency(val label: String, val days: Long) {
    OFF("Off", 0L),
    DAILY("Daily", 1L),
    WEEKLY("Weekly", 7L),
    MONTHLY("Monthly", 30L)
}

enum class SyncInterval(val label: String, val minutes: Long) {
    MANUAL("Manual only", 0L),
    MIN_15("Every 15 min", 15L),
    MIN_30("Every 30 min", 30L),
    HOUR_1("Every hour", 60L),
    HOUR_4("Every 4 hours", 240L),
    HOUR_12("Every 12 hours", 720L)
}
