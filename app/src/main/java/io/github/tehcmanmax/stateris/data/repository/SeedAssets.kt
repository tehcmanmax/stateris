package io.github.tehcmanmax.stateris.data.repository

import io.github.tehcmanmax.stateris.data.local.AssetEntity
import io.github.tehcmanmax.stateris.domain.model.AssetType
import io.github.tehcmanmax.stateris.domain.model.Blockchain

data class KnownToken(
    val contract: String,
    val assetId: String,
    val symbol: String,
    val name: String,
    val decimals: Int,
    val coinGeckoId: String? = null
)

object SeedAssets {

    private fun crypto(
        id: String,
        symbol: String,
        name: String,
        rank: Int,
        binance: String?,
        paprika: String?,
        accent: Long,
        fallbackPrice: Double,
        decimals: Int = 8,
        img: String? = null
    ) = AssetEntity(
        id = id,
        symbol = symbol,
        name = name,
        type = AssetType.CRYPTO,
        coinGeckoId = id,
        coinPaprikaId = paprika,
        binanceSymbol = binance,
        decimals = decimals,
        imageUrl = img,
        currentPriceUsd = fallbackPrice,
        marketCapRank = rank,
        accentColor = accent,
        isWatchlisted = rank in setOf(1, 2, 3, 5)
    )

    private fun trad(
        id: String,
        symbol: String,
        name: String,
        type: AssetType,
        yahoo: String?,
        accent: Long,
        fallbackPrice: Double
    ) = AssetEntity(
        id = id,
        symbol = symbol,
        name = name,
        type = type,
        yahooSymbol = yahoo,
        currentPriceUsd = fallbackPrice,
        accentColor = accent,
        decimals = if (type == AssetType.FIAT) 2 else 4
    )

    val initialCatalog: List<AssetEntity> = listOf(
        // Top Cryptocurrencies (fallback prices are immediately replaced on first live refresh)
        crypto("bitcoin", "BTC", "Bitcoin", 1, "BTCUSDT", "btc-bitcoin", 0xFFF7931AL, 92000.0, 8),
        crypto("ethereum", "ETH", "Ethereum", 2, "ETHUSDT", "eth-ethereum", 0xFF627EEAL, 3150.0, 18),
        crypto("tether", "USDT", "Tether", 3, null, "usdt-tether", 0xFF26A17BL, 1.0, 6),
        crypto("ripple", "XRP", "XRP", 4, "XRPUSDT", "xrp-xrp", 0xFF38BDF8L, 2.20, 6),
        crypto("binancecoin", "BNB", "BNB", 5, "BNBUSDT", "bnb-binance-coin", 0xFFF3BA2FL, 660.0, 18),
        crypto("solana", "SOL", "Solana", 6, "SOLUSDT", "sol-solana", 0xFF14F195L, 185.0, 9),
        crypto("usd-coin", "USDC", "USD Coin", 7, "USDCUSDT", "usdc-usd-coin", 0xFF2775CAL, 1.0, 6),
        crypto("dogecoin", "DOGE", "Dogecoin", 8, "DOGEUSDT", "doge-dogecoin", 0xFFC2A633L, 0.24, 8),
        crypto("cardano", "ADA", "Cardano", 9, "ADAUSDT", "ada-cardano", 0xFF0033ADL, 0.78, 6),
        crypto("tron", "TRX", "TRON", 10, "TRXUSDT", "trx-tron", 0xFFFF0013L, 0.25, 6),
        crypto("staked-ether", "STETH", "Lido Staked Ether", 11, null, "steth-lido-staked-ether", 0xFF00A3FFL, 3145.0, 18),
        crypto("wrapped-bitcoin", "WBTC", "Wrapped Bitcoin", 12, "WBTCUSDT", "wbtc-wrapped-bitcoin", 0xFFF09242L, 91950.0, 8),
        crypto("chainlink", "LINK", "Chainlink", 13, "LINKUSDT", "link-chainlink", 0xFF2A5ADAL, 19.50, 18),
        crypto("avalanche-2", "AVAX", "Avalanche", 14, "AVAXUSDT", "avax-avalanche", 0xFFE84142L, 32.0, 18),
        crypto("sui", "SUI", "Sui", 15, "SUIUSDT", "sui-sui", 0xFF4DA2FFL, 3.40, 9),
        crypto("stellar", "XLM", "Stellar", 16, "XLMUSDT", "xlm-stellar", 0xFF7D00FFL, 0.34, 7),
        crypto("the-open-network", "TON", "Toncoin", 17, "TONUSDT", "ton-toncoin", 0xFF0098EAL, 4.80, 9),
        crypto("hedera-hashgraph", "HBAR", "Hedera", 18, "HBARUSDT", "hbar-hedera-hashgraph", 0xFF94A3B8L, 0.22, 8),
        crypto("shiba-inu", "SHIB", "Shiba Inu", 19, "SHIBUSDT", "shib-shiba-inu", 0xFFFFA409L, 0.000018, 18),
        crypto("litecoin", "LTC", "Litecoin", 20, "LTCUSDT", "ltc-litecoin", 0xFFBFBBBFL, 105.0, 8),
        crypto("polkadot", "DOT", "Polkadot", 21, "DOTUSDT", "dot-polkadot", 0xFFE6007AL, 6.20, 10),
        crypto("bitcoin-cash", "BCH", "Bitcoin Cash", 22, "BCHUSDT", "bch-bitcoin-cash", 0xFF0AC18EL, 420.0, 8),
        crypto("uniswap", "UNI", "Uniswap", 23, "UNIUSDT", "uni-uniswap", 0xFFFF007AL, 9.80, 18),
        crypto("dai", "DAI", "Dai", 24, null, "dai-dai", 0xFFF5AC37L, 1.0, 18),
        crypto("pepe", "PEPE", "Pepe", 25, "PEPEUSDT", "pepe-pepe", 0xFF3D9941L, 0.000012, 18),
        crypto("aave", "AAVE", "Aave", 26, "AAVEUSDT", "aave-new", 0xFFB6509EL, 260.0, 18),
        crypto("monero", "XMR", "Monero", 27, null, "xmr-monero", 0xFFFF6600L, 210.0, 12),
        crypto("near", "NEAR", "NEAR Protocol", 28, "NEARUSDT", "near-near-protocol", 0xFF00C08BL, 4.50, 18),
        crypto("bittensor", "TAO", "Bittensor", 29, "TAOUSDT", "tao-bittensor", 0xFFE2E8F0L, 420.0, 9),
        crypto("aptos", "APT", "Aptos", 30, "APTUSDT", "apt-aptos", 0xFF2DD4BFL, 7.80, 8),
        crypto("ethena", "ENA", "Ethena", 31, "ENAUSDT", "ena-ethena", 0xFF64748BL, 0.65, 18),
        crypto("internet-computer", "ICP", "Internet Computer", 32, "ICPUSDT", "icp-internet-computer", 0xFF29ABE2L, 9.20, 8),
        crypto("polygon-ecosystem-token", "POL", "Polygon", 33, "POLUSDT", "pol-polygon-ecosystem-token", 0xFF8247E5L, 0.42, 18),
        crypto("render-token", "RENDER", "Render", 34, "RENDERUSDT", "rndr-render-token", 0xFFEF4444L, 6.40, 18),
        crypto("arbitrum", "ARB", "Arbitrum", 35, "ARBUSDT", "arb-arbitrum", 0xFF28A0F0L, 0.72, 18),
        crypto("optimism", "OP", "Optimism", 36, "OPUSDT", "op-optimism", 0xFFFF0420L, 1.55, 18),
        crypto("cosmos", "ATOM", "Cosmos Hub", 37, "ATOMUSDT", "atom-cosmos", 0xFF6F7390L, 6.50, 6),
        crypto("filecoin", "FIL", "Filecoin", 38, "FILUSDT", "fil-filecoin", 0xFF0090FFL, 4.40, 18),
        crypto("vechain", "VET", "VeChain", 39, "VETUSDT", "vet-vechain", 0xFF15BDFFL, 0.042, 18),
        crypto("kaspa", "KAS", "Kaspa", 40, null, "kas-kaspa", 0xFF49EACBL, 0.12, 8),
        crypto("algorand", "ALGO", "Algorand", 41, "ALGOUSDT", "algo-algorand", 0xFFCBD5E1L, 0.28, 6),
        crypto("injective-protocol", "INJ", "Injective", 42, "INJUSDT", "inj-injective-protocol", 0xFF00F2FEL, 19.0, 18),
        crypto("maker", "MKR", "Maker", 43, "MKRUSDT", "mkr-maker", 0xFF1AAB9BL, 1480.0, 18),
        crypto("dogwifcoin", "WIF", "dogwifhat", 44, "WIFUSDT", "wif-dogwifhat", 0xFFC08457L, 1.35, 6),
        crypto("zcash", "ZEC", "Zcash", 45, "ZECUSDT", "zec-zcash", 0xFFF4B728L, 46.0, 8),
        crypto("weth", "WETH", "Wrapped Ether", 46, null, "weth-weth", 0xFFEC4899L, 3150.0, 18),
        crypto("ethena-usde", "USDE", "Ethena USDe", 47, null, "usde-ethena-usde", 0xFF334155L, 1.0, 18),
        crypto("pancakeswap-token", "CAKE", "PancakeSwap", 48, "CAKEUSDT", "cake-pancakeswap", 0xFFD1884FL, 2.30, 18),

        // Stocks & ETFs (Yahoo Finance)
        trad("stock:AAPL", "AAPL", "Apple Inc.", AssetType.STOCK, "AAPL", 0xFF94A3B8L, 230.0),
        trad("stock:MSFT", "MSFT", "Microsoft Corp.", AssetType.STOCK, "MSFT", 0xFF00A4EFL, 430.0),
        trad("stock:NVDA", "NVDA", "NVIDIA Corp.", AssetType.STOCK, "NVDA", 0xFF76B900L, 138.0),
        trad("stock:GOOGL", "GOOGL", "Alphabet Inc.", AssetType.STOCK, "GOOGL", 0xFF4285F4L, 180.0),
        trad("stock:AMZN", "AMZN", "Amazon.com Inc.", AssetType.STOCK, "AMZN", 0xFFFF9900L, 210.0),
        trad("stock:META", "META", "Meta Platforms", AssetType.STOCK, "META", 0xFF0668E1L, 595.0),
        trad("stock:TSLA", "TSLA", "Tesla Inc.", AssetType.STOCK, "TSLA", 0xFFE31937L, 320.0),
        trad("stock:COIN", "COIN", "Coinbase Global", AssetType.STOCK, "COIN", 0xFF0052FFL, 260.0),
        trad("stock:MSTR", "MSTR", "Strategy Inc.", AssetType.STOCK, "MSTR", 0xFFD9232EL, 340.0),
        trad("fund:VOO", "VOO", "Vanguard S&P 500 ETF", AssetType.FUND, "VOO", 0xFF96151DL, 548.0),
        trad("fund:SPY", "SPY", "SPDR S&P 500 ETF", AssetType.FUND, "SPY", 0xFF10B981L, 598.0),
        trad("fund:QQQ", "QQQ", "Invesco QQQ Trust", AssetType.FUND, "QQQ", 0xFF3B82F6L, 512.0),
        trad("fund:IBIT", "IBIT", "iShares Bitcoin Trust", AssetType.FUND, "IBIT", 0xFFF59E0BL, 54.0),
        trad("fund:VWCE", "VWCE", "Vanguard FTSE All-World", AssetType.FUND, "VWCE.DE", 0xFF6366F1L, 142.0),
        trad("commodity:GLD", "GLD", "SPDR Gold Shares", AssetType.COMMODITY, "GLD", 0xFFEAB308L, 248.0),
        trad("commodity:SLV", "SLV", "iShares Silver Trust", AssetType.COMMODITY, "SLV", 0xFFCBD5E1L, 29.5),
        trad("index:SPX", "SPX", "S&P 500 Index", AssetType.INDEX, "^GSPC", 0xFF06B6D4L, 5990.0),

        // Fiat Cash Holdings
        trad("fiat:USD", "USD", "US Dollar", AssetType.FIAT, null, 0xFF10B981L, 1.0),
        trad("fiat:EUR", "EUR", "Euro", AssetType.FIAT, null, 0xFF2563EBL, 1.08),
        trad("fiat:GBP", "GBP", "British Pound", AssetType.FIAT, null, 0xFF7C3AEDL, 1.26),
        trad("fiat:CHF", "CHF", "Swiss Franc", AssetType.FIAT, null, 0xFFDC2626L, 1.13),
        trad("fiat:JPY", "JPY", "Japanese Yen", AssetType.FIAT, null, 0xFFEC4899L, 0.0067),
        trad("fiat:CAD", "CAD", "Canadian Dollar", AssetType.FIAT, null, 0xFFEF4444L, 0.72),
        trad("fiat:AUD", "AUD", "Australian Dollar", AssetType.FIAT, null, 0xFF0EA5E9L, 0.65),
        trad("fiat:PLN", "PLN", "Polish Złoty", AssetType.FIAT, null, 0xFFF43F5EL, 0.25)
    )

    /** Popular ERC-20 / BEP-20 contracts scanned automatically via keyless JSON-RPC balanceOf. */
    val popularEvmTokens: Map<Blockchain, List<KnownToken>> = mapOf(
        Blockchain.ETHEREUM to listOf(
            KnownToken("0xdac17f958d2ee523a2206206994597c13d831ec7", "tether", "USDT", "Tether", 6, "tether"),
            KnownToken("0xa0b86991c6218b36c1d19d4a2e9eb0ce3606eb48", "usd-coin", "USDC", "USD Coin", 6, "usd-coin"),
            KnownToken("0x2260fac5e5542a773aa44fbcfedf7c193bc2c599", "wrapped-bitcoin", "WBTC", "Wrapped Bitcoin", 8, "wrapped-bitcoin"),
            KnownToken("0xc02aaa39b223fe8d0a0e5c4f27ead9083c756cc2", "weth", "WETH", "Wrapped Ether", 18, "weth"),
            KnownToken("0xae7ab96520de3a18e5e111b5eaab095312d7fe84", "staked-ether", "STETH", "Lido Staked Ether", 18, "staked-ether"),
            KnownToken("0x6b175474e89094c44da98b954eedeac495271d0f", "dai", "DAI", "Dai", 18, "dai"),
            KnownToken("0x514910771af9ca656af840dff83e8264ecf986ca", "chainlink", "LINK", "Chainlink", 18, "chainlink"),
            KnownToken("0x1f9840a85d5af5bf1d1762f925bdaddc4201f984", "uniswap", "UNI", "Uniswap", 18, "uniswap"),
            KnownToken("0x7fc66500c84a76ad7e9c93437bfc5ac33e2ddae9", "aave", "AAVE", "Aave", 18, "aave"),
            KnownToken("0x4c9edd5852cd905f086c759e8383e09bff1e68b3", "ethena-usde", "USDE", "Ethena USDe", 18, "ethena-usde")
        ),
        Blockchain.BASE to listOf(
            KnownToken("0x833589fcd6edb6e08f4c7c32d4f71b54bdA02913", "usd-coin", "USDC", "USD Coin", 6, "usd-coin"),
            KnownToken("0x4200000000000000000000000000000000000006", "weth", "WETH", "Wrapped Ether", 18, "weth"),
            KnownToken("0xcbb7c0000ab88b473b1f5afd9ef808440eed33bf", "bitcoin", "cbBTC", "Coinbase Wrapped BTC", 8, "coinbase-wrapped-btc"),
            KnownToken("0x50c5725949a6f0c72e6c4a641f24049a917db0cb", "dai", "DAI", "Dai", 18, "dai"),
            KnownToken("0xfde4c96c8593536e31f229ea8f37b2ada2699bb2", "tether", "USDT", "Tether", 6, "tether")
        ),
        Blockchain.ARBITRUM to listOf(
            KnownToken("0xaf88d065e77c8cc2239327c5edb3a432268e5831", "usd-coin", "USDC", "USD Coin", 6, "usd-coin"),
            KnownToken("0xfd086bc7cd5c481dcc9c85ebe478a1c0b69fcbb9", "tether", "USDT", "Tether", 6, "tether"),
            KnownToken("0x912ce59144191c1204e64559fe8253a0e49e6548", "arbitrum", "ARB", "Arbitrum", 18, "arbitrum"),
            KnownToken("0x2f2a2543b76a4166549f7aaab2e75bef0aefc5b0", "wrapped-bitcoin", "WBTC", "Wrapped Bitcoin", 8, "wrapped-bitcoin"),
            KnownToken("0x82af49447d8a07e3bd95bd0d56f35241523fbab1", "weth", "WETH", "Wrapped Ether", 18, "weth"),
            KnownToken("0xda10009cbd5d07dd0cecc66161fc93d7c9000da1", "dai", "DAI", "Dai", 18, "dai"),
            KnownToken("0xf97f4df75117a78c1a5a0dbb814af92458539fb4", "chainlink", "LINK", "Chainlink", 18, "chainlink")
        ),
        Blockchain.OPTIMISM to listOf(
            KnownToken("0x0b2c639c533813f4aa9d7837caf62653d097ff85", "usd-coin", "USDC", "USD Coin", 6, "usd-coin"),
            KnownToken("0x94b008aa00579c1307b0ef2c499ad98a8ce58e58", "tether", "USDT", "Tether", 6, "tether"),
            KnownToken("0x4200000000000000000000000000000000000042", "optimism", "OP", "Optimism", 18, "optimism"),
            KnownToken("0x68f180fcce6836688e9084f035309e29bf0a2095", "wrapped-bitcoin", "WBTC", "Wrapped Bitcoin", 8, "wrapped-bitcoin"),
            KnownToken("0x4200000000000000000000000000000000000006", "weth", "WETH", "Wrapped Ether", 18, "weth")
        ),
        Blockchain.POLYGON to listOf(
            KnownToken("0x3c499c542cef5e3811e1192ce70d8cc03d5c3359", "usd-coin", "USDC", "USD Coin", 6, "usd-coin"),
            KnownToken("0xc2132d05d31c914a87c6611c10748aeb04b58e8f", "tether", "USDT", "Tether", 6, "tether"),
            KnownToken("0x7ceb23fd6bc0add59e62ac25578270cff1b9f619", "weth", "WETH", "Wrapped Ether", 18, "weth"),
            KnownToken("0x1bfd67037b42cf73acf2047067bd4f2c47d9bfd6", "wrapped-bitcoin", "WBTC", "Wrapped Bitcoin", 8, "wrapped-bitcoin"),
            KnownToken("0x8f3cf7ad23cd3cadbd9735aff958023239c6a063", "dai", "DAI", "Dai", 18, "dai")
        ),
        Blockchain.BSC to listOf(
            KnownToken("0x55d398326f99059ff775485246999027b3197955", "tether", "USDT", "Tether", 18, "tether"),
            KnownToken("0x8ac76a51cc950d9822d68b83fe1ad97b32cd580d", "usd-coin", "USDC", "USD Coin", 18, "usd-coin"),
            KnownToken("0x7130d2a12b9bcbfae4f2634d864a1df1ce3ead9c", "bitcoin", "BTCB", "Bitcoin BEP20", 18, "binance-bitcoin"),
            KnownToken("0x2170ed0880ac9a755fd29b2688956bd959f933f8", "ethereum", "ETH", "Ethereum BEP20", 18, "ethereum"),
            KnownToken("0x0e09fabb73bd3ade0a17ecc321fd13a19e81ce82", "pancakeswap-token", "CAKE", "PancakeSwap", 18, "pancakeswap-token")
        ),
        Blockchain.AVALANCHE to listOf(
            KnownToken("0xb97ef9ef8734c71904d8002f8b6bc66dd9c48a6e", "usd-coin", "USDC", "USD Coin", 6, "usd-coin"),
            KnownToken("0x9702230a8ea53601f5cd2dc00fdbc13d4df4a8c7", "tether", "USDT", "Tether", 6, "tether"),
            KnownToken("0x152b9d0fdc40c096757f570a51e494bd4b943e50", "bitcoin", "BTC.b", "Bitcoin.b", 8, "bitcoin-avalanche-bridged-btc-b"),
            KnownToken("0x49d5c2bdffac6ce2bfdb6640f4f80f226bc10bab", "weth", "WETH.e", "Wrapped Ether", 18, "weth")
        )
    )

    val popularSplTokens: Map<String, KnownToken> = mapOf(
        "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v" to KnownToken("EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v", "usd-coin", "USDC", "USD Coin", 6, "usd-coin"),
        "Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB" to KnownToken("Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB", "tether", "USDT", "Tether", 6, "tether"),
        "EKpQGSJtjMFqKZ9KQanSqYXRcF8fBopzLHYxdM65zcjm" to KnownToken("EKpQGSJtjMFqKZ9KQanSqYXRcF8fBopzLHYxdM65zcjm", "dogwifcoin", "WIF", "dogwifhat", 6, "dogwifcoin"),
        "JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN" to KnownToken("JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN", "jupiter-exchange-solana", "JUP", "Jupiter", 6, "jupiter-exchange-solana"),
        "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263" to KnownToken("DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263", "bonk", "BONK", "Bonk", 5, "bonk"),
        "So11111111111111111111111111111111111111112" to KnownToken("So11111111111111111111111111111111111111112", "solana", "SOL", "Wrapped SOL", 9, "solana"),
        "mSoLzYCxHdYgdzU16g5QSh3i5K3z3KZK7ytfqcJm7So" to KnownToken("mSoLzYCxHdYgdzU16g5QSh3i5K3z3KZK7ytfqcJm7So", "msol", "mSOL", "Marinade Staked SOL", 9, "msol"),
        "J1toso1uCk3RLmjorhTtrVwY9HJ7X8V9yYac6Y7kGCPn" to KnownToken("J1toso1uCk3RLmjorhTtrVwY9HJ7X8V9yYac6Y7kGCPn", "jito-staked-sol", "JitoSOL", "Jito Staked SOL", 9, "jito-staked-sol"),
        "rndrizKT3MK1iimdxRdWabcF7Zg7AR5T4nud4EkHBof" to KnownToken("rndrizKT3MK1iimdxRdWabcF7Zg7AR5T4nud4EkHBof", "render-token", "RENDER", "Render", 8, "render-token")
    )

    fun deterministicColor(seed: String): Long {
        val colors = listOf(
            0xFF3B82F6L, 0xFF22D3EEL, 0xFF10B981L, 0xFF8B5CF6L,
            0xFFF59E0BL, 0xFFF43F5EL, 0xFF06B6D4L, 0xFFEC4899L,
            0xFF6366F1L, 0xFF14B8A6L, 0xFF84CC16L, 0xFFF97316L
        )
        val idx = (seed.uppercase().hashCode() and 0x7FFFFFFF) % colors.size
        return colors[idx]
    }
}
