package io.github.tehcmanmax.stateris.data.remote

import io.github.tehcmanmax.stateris.BuildConfig
import io.github.tehcmanmax.stateris.data.local.AssetEntity
import io.github.tehcmanmax.stateris.data.preferences.UserPreferences
import io.github.tehcmanmax.stateris.data.repository.SeedAssets
import io.github.tehcmanmax.stateris.domain.engine.MarketTickers
import io.github.tehcmanmax.stateris.domain.model.AssetType
import io.github.tehcmanmax.stateris.domain.model.Blockchain
import io.github.tehcmanmax.stateris.domain.model.ChartPoint
import io.github.tehcmanmax.stateris.domain.model.TimeRange
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class LiveQuote(
    val assetId: String,
    val priceUsd: Double,
    val change24hPct: Double? = null,
    val high24hUsd: Double = 0.0,
    val low24hUsd: Double = 0.0,
    val volume24hUsd: Double = 0.0,
    val marketCapUsd: Double = 0.0,
    val rank: Int? = null,
    val supply: Double = 0.0,
    val imageUrl: String? = null,
    val sparkline7d: List<Double> = emptyList()
)

data class MarketRefreshBatch(
    val quotes: Map<String, LiveQuote>,
    val discoveredAssets: List<AssetEntity>,
    val sourceLabel: String
)

data class FxRefreshResult(
    val ratesFromUsd: Map<String, Double>,
    val sourceLabel: String
)

/**
 * Resilient, zero-cost, high-quota market data client with automatic multi-provider failover.
 * Runs directly on each device (per-user IP rate limits scale linearly with users!), backed by:
 * 1. Binance Data API (6000 weight/min, no geo-block market-data mirror)
 * 2. DefiLlama Coins API (batch prices for CoinGecko IDs + EVM/Solana contract addresses)
 * 3. CoinGecko Public API (optional user Demo key, logos + ranks + 7d sparklines)
 * 4. CoinPaprika Public API (keyless fallback)
 * 5. Yahoo Finance v8 (stocks, ETFs, indices, commodities, forex)
 * 6. Frankfurter / open.er-api.com (ECB fiat FX rates)
 * 7. GitHub Pages free Fastly CDN static snapshot (or optional Cloudflare Worker proxy)
 */
class MarketDataService(private val http: HttpHelper) {

    private fun encode(s: String): String = URLEncoder.encode(s, StandardCharsets.UTF_8.name())

    private fun geckoHeaders(prefs: UserPreferences): Map<String, String> =
        if (prefs.coinGeckoApiKey.isNotBlank()) mapOf("x-cg-demo-api-key" to prefs.coinGeckoApiKey)
        else emptyMap()

    suspend fun fetchTopCryptoMarkets(prefs: UserPreferences, limit: Int = 100): MarketRefreshBatch {
        // 1. Optional custom Cloudflare Worker proxy if configured
        if (prefs.customProxyBaseUrl.isNotBlank()) {
            runCatching {
                val url = "${prefs.customProxyBaseUrl}/api/markets?per_page=$limit"
                val parsed = parseCoinGeckoMarkets(http.getJson(url))
                if (parsed.discoveredAssets.isNotEmpty()) {
                    return parsed.copy(sourceLabel = "Custom Edge Proxy")
                }
            }
        }

        // 2. CoinGecko top markets with 7d sparkline + icons
        runCatching {
            val url = "https://api.coingecko.com/api/v3/coins/markets" +
                "?vs_currency=usd&order=market_cap_desc&per_page=$limit&page=1" +
                "&sparkline=true&price_change_percentage=24h"
            val parsed = parseCoinGeckoMarkets(http.getJson(url, geckoHeaders(prefs)))
            if (parsed.discoveredAssets.isNotEmpty()) {
                return parsed.copy(sourceLabel = "CoinGecko + Live")
            }
        }

        // 3. GitHub Pages free Fastly CDN snapshot (no rate limits, updated via GitHub Actions)
        runCatching {
            val batch = fetchFromGitHubPagesSnapshot()
            if (batch.quotes.isNotEmpty()) return batch
        }

        // 4. CoinPaprika keyless fallback
        runCatching {
            val arr = http.getJson("https://api.coinpaprika.com/v1/tickers?quotes=USD").asArr()
            if (arr != null) {
                val quotes = mutableMapOf<String, LiveQuote>()
                val assets = mutableListOf<AssetEntity>()
                for (el in arr.take(limit)) {
                    val o = el.asObj() ?: continue
                    val paprikaId = o.str("id") ?: continue
                    val symbol = o.str("symbol")?.uppercase() ?: continue
                    val name = o.str("name") ?: symbol
                    val rank = o.intVal("rank")?.takeIf { it > 0 }
                    val usd = o.obj("quotes")?.obj("USD") ?: continue
                    val price = usd.dbl("price") ?: continue
                    val chg = usd.dbl("percent_change_24h") ?: 0.0
                    val vol = usd.dbl("volume_24h") ?: 0.0
                    val mcap = usd.dbl("market_cap") ?: 0.0
                    val supply = o.dbl("circulating_supply") ?: 0.0
                    val mappedSeed = SeedAssets.initialCatalog.firstOrNull {
                        it.coinPaprikaId == paprikaId || (it.type == AssetType.CRYPTO && it.symbol.equals(symbol, true))
                    }
                    val id = mappedSeed?.id ?: "cp:$paprikaId"
                    quotes[id] = LiveQuote(id, price, chg, 0.0, 0.0, vol, mcap, rank, supply)
                    assets.add(
                        AssetEntity(
                            id = id,
                            symbol = symbol,
                            name = name,
                            type = AssetType.CRYPTO,
                            coinGeckoId = mappedSeed?.coinGeckoId,
                            coinPaprikaId = paprikaId,
                            binanceSymbol = mappedSeed?.binanceSymbol,
                            currentPriceUsd = price,
                            change24hPct = chg,
                            volume24hUsd = vol,
                            marketCapUsd = mcap,
                            marketCapRank = rank,
                            circulatingSupply = supply,
                            accentColor = mappedSeed?.accentColor ?: SeedAssets.deterministicColor(symbol),
                            lastUpdatedMillis = System.currentTimeMillis()
                        )
                    )
                }
                if (quotes.isNotEmpty()) {
                    return MarketRefreshBatch(quotes, assets, "CoinPaprika")
                }
            }
        }

        return MarketRefreshBatch(emptyMap(), emptyList(), "Offline cache")
    }

    /**
     * Ultra-fast batch price refresh for tracked/watched assets using Binance Data API (6000 weight/min!)
     * + DefiLlama (covers contract addresses & long-tail coins in 1 single request)
     * + Yahoo Finance for stocks/ETFs/indices/commodities.
     */
    suspend fun refreshAssetQuotes(
        assets: List<AssetEntity>,
        fxRatesFromUsd: Map<String, Double>
    ): Pair<Map<String, LiveQuote>, String> {
        val result = mutableMapOf<String, LiveQuote>()
        val sources = linkedSetOf<String>()

        // A. Fiat holdings derived straight from FX rates
        for (asset in assets.filter { it.type == AssetType.FIAT }) {
            val code = asset.symbol.uppercase()
            val rate = fxRatesFromUsd[code]
            val usdPrice = if (code == "USD") 1.0 else if (rate != null && rate > 0.0) 1.0 / rate else asset.currentPriceUsd
            result[asset.id] = LiveQuote(asset.id, usdPrice, 0.0)
        }

        val cryptoAssets = assets.filter { it.type == AssetType.CRYPTO && !it.isCustom }

        // B. Binance Data API batch ticker/24hr (one single call for up to 100 pairs!)
        val binanceMap = cryptoAssets.mapNotNull { a ->
            val pair = a.binanceSymbol?.trim()?.takeIf { it.isNotEmpty() }
            pair?.let { it to a }
        }.groupBy({ it.first }, { it.second })

        if (binanceMap.isNotEmpty()) {
            val chunks = binanceMap.keys.toList().chunked(80)
            for (chunk in chunks) {
                runCatching {
                    val symbolsJson = chunk.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }
                    val url = "https://data-api.binance.vision/api/v3/ticker/24hr?symbols=${encode(symbolsJson)}"
                    val arr = http.getJson(url, retries = 0).asArr() ?: return@runCatching
                    for (el in arr) {
                        val o = el.asObj() ?: continue
                        val sym = o.str("symbol") ?: continue
                        val price = o.dbl("lastPrice")?.takeIf { it > 0.0 } ?: continue
                        val chg = o.dbl("priceChangePercent")
                        val high = o.dbl("highPrice") ?: 0.0
                        val low = o.dbl("lowPrice") ?: 0.0
                        val vol = o.dbl("quoteVolume") ?: 0.0
                        binanceMap[sym]?.forEach { asset ->
                            result[asset.id] = LiveQuote(
                                assetId = asset.id,
                                priceUsd = price,
                                change24hPct = chg,
                                high24hUsd = high,
                                low24hUsd = low,
                                volume24hUsd = vol
                            )
                        }
                    }
                    sources.add("Binance")
                }
            }
        }

        // C. DefiLlama batch prices for remaining crypto assets (including on-chain contract tokens!)
        val remainingCrypto = cryptoAssets.filter { it.id !in result }
        if (remainingCrypto.isNotEmpty()) {
            val llamaKeys = mutableMapOf<String, AssetEntity>()
            for (a in remainingCrypto) {
                val key = when {
                    !a.contractAddress.isNullOrBlank() && a.blockchain != null ->
                        "${a.blockchain.llamaSlug}:${a.contractAddress}"
                    !a.coinGeckoId.isNullOrBlank() -> "coingecko:${a.coinGeckoId}"
                    else -> null
                }
                if (key != null) llamaKeys[key] = a
            }
            for (chunk in llamaKeys.keys.toList().chunked(60)) {
                val joined = chunk.joinToString(",") { encode(it) }
                runCatching {
                    val coinsObj = http.getJson("https://coins.llama.fi/prices/current/$joined")
                        .asObj()?.obj("coins") ?: return@runCatching
                    val pctObj = runCatching {
                        http.getJson("https://coins.llama.fi/percentage/$joined", retries = 0)
                            .asObj()?.obj("coins")
                    }.getOrNull()

                    for ((key, el) in coinsObj) {
                        val asset = llamaKeys[key] ?: llamaKeys.entries.firstOrNull {
                            it.key.equals(key, ignoreCase = true)
                        }?.value ?: continue
                        val o = el.asObj() ?: continue
                        val price = o.dbl("price")?.takeIf { it > 0.0 } ?: continue
                        val pct = pctObj?.dbl(key)
                        result[asset.id] = LiveQuote(
                            assetId = asset.id,
                            priceUsd = price,
                            change24hPct = pct
                        )
                    }
                    sources.add("DefiLlama")
                }
            }
        }

        // D. Yahoo Finance for stocks, ETFs, indices, commodities, forex
        val tradAssets = assets.filter {
            it.type in setOf(AssetType.STOCK, AssetType.FUND, AssetType.INDEX, AssetType.COMMODITY, AssetType.FOREX) &&
                !it.isCustom
        }
        for (a in tradAssets) {
            val ticker = MarketTickers.yahooTicker(a.symbol, a.type, a.yahooSymbol) ?: continue
            runCatching {
                val quote = fetchYahooQuote(a.id, ticker, fxRatesFromUsd)
                if (quote != null) {
                    result[a.id] = quote
                    sources.add("Yahoo Finance")
                }
            }
        }

        return result to (if (sources.isEmpty()) "Cached" else sources.joinToString(" · "))
    }

    /** Batch token USD price lookup via DefiLlama (`chain:address`). Free, zero key, high quota. */
    suspend fun fetchContractPricesUsd(
        chain: Blockchain,
        contracts: List<String>
    ): Map<String, Pair<Double, String?>> {
        if (contracts.isEmpty()) return emptyMap()
        val out = mutableMapOf<String, Pair<Double, String?>>()
        for (chunk in contracts.distinctBy { it.lowercase() }.chunked(50)) {
            val joined = chunk.joinToString(",") { encode("${chain.llamaSlug}:$it") }
            runCatching {
                val coinsObj = http.getJson("https://coins.llama.fi/prices/current/$joined")
                    .asObj()?.obj("coins") ?: return@runCatching
                for ((k, v) in coinsObj) {
                    val addr = k.substringAfter(':').lowercase()
                    val o = v.asObj() ?: continue
                    val price = o.dbl("price")?.takeIf { it >= 0.0 } ?: continue
                    val symbol = o.str("symbol")
                    out[addr] = price to symbol
                }
            }
        }
        return out
    }

    suspend fun fetchFxRates(): FxRefreshResult {
        runCatching {
            val obj = http.getJson("https://api.frankfurter.dev/v1/latest?base=USD").asObj()
            val ratesObj = obj?.obj("rates")
            if (ratesObj != null && ratesObj.isNotEmpty()) {
                val map = mutableMapOf("USD" to 1.0)
                for ((k, v) in ratesObj) {
                    v.asPrim()?.content?.toDoubleOrNull()?.let { map[k.uppercase()] = it }
                }
                return FxRefreshResult(map, "Frankfurter (ECB)")
            }
        }
        runCatching {
            val obj = http.getJson("https://open.er-api.com/v6/latest/USD").asObj()
            val ratesObj = obj?.obj("rates")
            if (ratesObj != null && ratesObj.isNotEmpty()) {
                val map = mutableMapOf("USD" to 1.0)
                for ((k, v) in ratesObj) {
                    v.asPrim()?.content?.toDoubleOrNull()?.let { map[k.uppercase()] = it }
                }
                return FxRefreshResult(map, "ExchangeRate-API")
            }
        }
        return FxRefreshResult(
            mapOf(
                "USD" to 1.0, "EUR" to 0.92, "GBP" to 0.79, "CHF" to 0.88,
                "JPY" to 150.0, "CAD" to 1.38, "AUD" to 1.53, "PLN" to 4.02,
                "SEK" to 10.6, "BRL" to 5.7, "INR" to 84.5
            ),
            "Offline fallback"
        )
    }

    suspend fun fetchPriceHistory(
        asset: AssetEntity,
        range: TimeRange,
        prefs: UserPreferences,
        fxRatesFromUsd: Map<String, Double> = emptyMap()
    ): List<ChartPoint> {
        if (asset.type == AssetType.FIAT) {
            val now = System.currentTimeMillis()
            val start = now - range.durationMillis
            return listOf(ChartPoint(start, asset.currentPriceUsd), ChartPoint(now, asset.currentPriceUsd))
        }

        if (asset.type != AssetType.CRYPTO) {
            val ticker = MarketTickers.yahooTicker(asset.symbol, asset.type, asset.yahooSymbol) ?: return emptyList()
            return fetchYahooHistory(ticker, range, fxRatesFromUsd)
        }

        // 1. Binance klines (extremely fast, high free quota, no API key)
        val pair = asset.binanceSymbol?.trim()?.takeIf { it.isNotEmpty() }
        if (pair != null && asset.contractAddress == null) {
            runCatching {
                val url = "https://data-api.binance.vision/api/v3/klines" +
                    "?symbol=$pair&interval=${range.binanceInterval}&limit=${range.binanceLimit}"
                val arr = http.getJson(url, retries = 0).asArr()
                if (arr != null && arr.size >= 2) {
                    val pts = arr.mapNotNull { el ->
                        val row = el.asArr() ?: return@mapNotNull null
                        val ts = row.getOrNull(0)?.asPrim()?.content?.toLongOrNull() ?: return@mapNotNull null
                        val close = row.getOrNull(4)?.asPrim()?.content?.toDoubleOrNull() ?: return@mapNotNull null
                        ChartPoint(ts, close)
                    }
                    if (pts.size >= 2) return pts
                }
            }
        }

        // 2. CoinGecko market_chart
        val cgId = asset.coinGeckoId
        if (!cgId.isNullOrBlank()) {
            runCatching {
                val url = "https://api.coingecko.com/api/v3/coins/${encode(cgId)}/market_chart" +
                    "?vs_currency=usd&days=${range.geckoDays}"
                val prices = http.getJson(url, geckoHeaders(prefs)).asObj()?.arr("prices")
                if (prices != null && prices.size >= 2) {
                    val pts = prices.mapNotNull { el ->
                        val row = el.asArr() ?: return@mapNotNull null
                        val ts = row.getOrNull(0)?.asPrim()?.content?.toDoubleOrNull()?.toLong() ?: return@mapNotNull null
                        val p = row.getOrNull(1)?.asPrim()?.content?.toDoubleOrNull() ?: return@mapNotNull null
                        ChartPoint(ts, p)
                    }
                    val cutoff = if (range == TimeRange.H1) System.currentTimeMillis() - 3_600_000L else 0L
                    val filtered = pts.filter { it.timestampMillis >= cutoff }
                    if (filtered.size >= 2) return downsample(filtered, 96)
                }
            }
        }

        // 3. DefiLlama chart for contract tokens
        if (!asset.contractAddress.isNullOrBlank() && asset.blockchain != null) {
            runCatching {
                val key = "${asset.blockchain.llamaSlug}:${asset.contractAddress}"
                val startSec = (System.currentTimeMillis() - range.durationMillis) / 1000L
                val span = 48
                val period = when (range) {
                    TimeRange.H1, TimeRange.D1 -> "1h"
                    TimeRange.W1 -> "4h"
                    TimeRange.M1 -> "1d"
                    else -> "3d"
                }
                val url = "https://coins.llama.fi/chart/${encode(key)}?start=$startSec&span=$span&period=$period"
                val coinsObj = http.getJson(url).asObj()?.obj("coins")
                val coinEntry = coinsObj?.obj(key)
                    ?: coinsObj?.entries?.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value?.asObj()
                val prices = coinEntry?.arr("prices")
                if (prices != null && prices.size >= 2) {
                    return prices.mapNotNull { el ->
                        val o = el.asObj() ?: return@mapNotNull null
                        val ts = (o.lng("timestamp") ?: return@mapNotNull null) * 1000L
                        val p = o.dbl("price") ?: return@mapNotNull null
                        ChartPoint(ts, p)
                    }
                }
            }
        }

        // 4. Fallback to local 7d sparkline scaled to range
        if (asset.sparkline7d.size >= 2) {
            val now = System.currentTimeMillis()
            val start = now - range.durationMillis
            val step = (now - start) / (asset.sparkline7d.size - 1).coerceAtLeast(1)
            return asset.sparkline7d.mapIndexed { idx, p -> ChartPoint(start + step * idx, p) }
        }
        return emptyList()
    }

    /**
     * Finds the CoinGecko id for a crypto asset that was created from a bare symbol (CSV import,
     * wallet sync) and so has no price source. Only ranked coins with an exact symbol match are
     * accepted, preferring a name match, so a look-alike token with the same ticker is not picked.
     */
    suspend fun lookupCoinGeckoId(symbol: String, name: String, prefs: UserPreferences): String? = runCatching {
        val sym = symbol.trim().uppercase()
        val coins = http.getJson(
            "https://api.coingecko.com/api/v3/search?query=${encode(sym)}",
            geckoHeaders(prefs)
        ).asObj()?.arr("coins") ?: return@runCatching null
        val candidates = coins.mapNotNull { el ->
            val o = el.asObj() ?: return@mapNotNull null
            val id = o.str("id") ?: return@mapNotNull null
            if (!o.str("symbol").equals(sym, ignoreCase = true)) return@mapNotNull null
            val rank = o.intVal("market_cap_rank") ?: return@mapNotNull null
            Triple(id, o.str("name").orEmpty(), rank)
        }
        val nameMatch = candidates.filter { it.second.equals(name.trim(), ignoreCase = true) }
        (nameMatch.ifEmpty { candidates }).minByOrNull { it.third }?.first
    }.getOrNull()

    /** Universal remote search across CoinGecko (crypto), DefiLlama (0x contracts), and Yahoo Finance (stocks/ETFs). */
    suspend fun searchRemoteAssets(query: String, prefs: UserPreferences): List<AssetEntity> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val found = mutableListOf<AssetEntity>()

        // Direct EVM contract address lookup across major chains via DefiLlama
        if (Regex("^0x[a-fA-F0-9]{40}$").matches(q)) {
            val chains = listOf(
                Blockchain.ETHEREUM, Blockchain.BASE, Blockchain.ARBITRUM,
                Blockchain.OPTIMISM, Blockchain.POLYGON, Blockchain.BSC, Blockchain.AVALANCHE
            )
            val keys = chains.joinToString(",") { encode("${it.llamaSlug}:$q") }
            runCatching {
                val coins = http.getJson("https://coins.llama.fi/prices/current/$keys")
                    .asObj()?.obj("coins") ?: return@runCatching
                for ((k, v) in coins) {
                    val slug = k.substringBefore(':')
                    val chain = chains.firstOrNull { it.llamaSlug == slug } ?: continue
                    val o = v.asObj() ?: continue
                    val symbol = o.str("symbol")?.uppercase() ?: continue
                    val price = o.dbl("price") ?: 0.0
                    val dec = o.intVal("decimals") ?: 18
                    found.add(
                        AssetEntity(
                            id = "token:${chain.llamaSlug}:${q.lowercase()}",
                            symbol = symbol,
                            name = "$symbol (${chain.displayName})",
                            type = AssetType.CRYPTO,
                            contractAddress = q.lowercase(),
                            blockchain = chain,
                            decimals = dec,
                            currentPriceUsd = price,
                            accentColor = chain.accentHex,
                            lastUpdatedMillis = System.currentTimeMillis()
                        )
                    )
                }
            }
            if (found.isNotEmpty()) return found
        }

        // CoinGecko crypto search
        runCatching {
            val coins = http.getJson(
                "https://api.coingecko.com/api/v3/search?query=${encode(q)}",
                geckoHeaders(prefs)
            ).asObj()?.arr("coins")
            coins?.take(20)?.forEach { el ->
                val o = el.asObj() ?: return@forEach
                val id = o.str("id") ?: return@forEach
                val sym = o.str("symbol")?.uppercase() ?: return@forEach
                val name = o.str("name") ?: sym
                val rank = o.intVal("market_cap_rank")
                val img = o.str("large") ?: o.str("thumb")
                found.add(
                    AssetEntity(
                        id = id,
                        symbol = sym,
                        name = name,
                        type = AssetType.CRYPTO,
                        coinGeckoId = id,
                        binanceSymbol = inferBinancePair(sym),
                        imageUrl = img,
                        marketCapRank = rank,
                        accentColor = SeedAssets.deterministicColor(sym)
                    )
                )
            }
        }

        // Yahoo Finance stocks / ETFs / indices / commodities / forex
        runCatching {
            val quotes = http.getJson(
                "https://query1.finance.yahoo.com/v1/finance/search?q=${encode(q)}&quotesCount=10&newsCount=0",
                retries = 0
            ).asObj()?.arr("quotes")
            quotes?.forEach { el ->
                val o = el.asObj() ?: return@forEach
                val quoteType = o.str("quoteType")?.uppercase() ?: return@forEach
                val type = when (quoteType) {
                    "EQUITY" -> AssetType.STOCK
                    "ETF", "MUTUALFUND" -> AssetType.FUND
                    "INDEX" -> AssetType.INDEX
                    "FUTURE" -> AssetType.COMMODITY
                    "CURRENCY" -> AssetType.FOREX
                    else -> return@forEach
                }
                val sym = o.str("symbol") ?: return@forEach
                val name = o.str("shortname") ?: o.str("longname") ?: sym
                found.add(
                    AssetEntity(
                        id = "${type.name.lowercase()}:$sym",
                        symbol = sym.substringBefore('.').removePrefix("^").uppercase(),
                        name = name,
                        type = type,
                        yahooSymbol = sym,
                        accentColor = SeedAssets.deterministicColor(sym)
                    )
                )
            }
        }

        return found.distinctBy { it.id }
    }

    suspend fun fetchFromGitHubPagesSnapshot(): MarketRefreshBatch {
        val obj = http.getJson(BuildConfig.SNAPSHOT_FEED_URL, retries = 0).asObj()
            ?: return MarketRefreshBatch(emptyMap(), emptyList(), "Snapshot empty")
        val arr = obj.arr("assets") ?: return MarketRefreshBatch(emptyMap(), emptyList(), "Snapshot empty")
        val quotes = mutableMapOf<String, LiveQuote>()
        val assets = mutableListOf<AssetEntity>()
        val now = System.currentTimeMillis()
        for (el in arr) {
            val o = el.asObj() ?: continue
            val id = o.str("id") ?: continue
            val symbol = o.str("symbol")?.uppercase() ?: continue
            val name = o.str("name") ?: symbol
            val price = o.dbl("price_usd") ?: continue
            val chg = o.dbl("change_24h_pct") ?: 0.0
            val high = o.dbl("high_24h") ?: 0.0
            val low = o.dbl("low_24h") ?: 0.0
            val vol = o.dbl("volume_24h") ?: 0.0
            val mcap = o.dbl("market_cap") ?: 0.0
            val rank = o.intVal("rank")
            val supply = o.dbl("circulating_supply") ?: 0.0
            val img = o.str("image")
            val sp = o.arr("sparkline")?.mapNotNull { it.asPrim()?.content?.toDoubleOrNull() } ?: emptyList()
            quotes[id] = LiveQuote(id, price, chg, high, low, vol, mcap, rank, supply, img, sp)
            val seed = SeedAssets.initialCatalog.firstOrNull { it.id == id }
            assets.add(
                AssetEntity(
                    id = id,
                    symbol = symbol,
                    name = name,
                    type = AssetType.CRYPTO,
                    coinGeckoId = id,
                    binanceSymbol = seed?.binanceSymbol ?: inferBinancePair(symbol),
                    imageUrl = img,
                    currentPriceUsd = price,
                    change24hPct = chg,
                    high24hUsd = high,
                    low24hUsd = low,
                    volume24hUsd = vol,
                    marketCapUsd = mcap,
                    marketCapRank = rank,
                    circulatingSupply = supply,
                    sparkline7d = sp,
                    accentColor = seed?.accentColor ?: SeedAssets.deterministicColor(symbol),
                    lastUpdatedMillis = now
                )
            )
        }
        return MarketRefreshBatch(quotes, assets, "GitHub Pages CDN")
    }

    private fun parseCoinGeckoMarkets(root: kotlinx.serialization.json.JsonElement): MarketRefreshBatch {
        val arr = root.asArr() ?: return MarketRefreshBatch(emptyMap(), emptyList(), "CoinGecko")
        val quotes = mutableMapOf<String, LiveQuote>()
        val assets = mutableListOf<AssetEntity>()
        val now = System.currentTimeMillis()
        for (el in arr) {
            val o = el.asObj() ?: continue
            val id = o.str("id") ?: continue
            val symbol = o.str("symbol")?.uppercase() ?: continue
            val name = o.str("name") ?: symbol
            val price = o.dbl("current_price") ?: continue
            val chg = o.dbl("price_change_percentage_24h") ?: 0.0
            val high = o.dbl("high_24h") ?: 0.0
            val low = o.dbl("low_24h") ?: 0.0
            val vol = o.dbl("total_volume") ?: 0.0
            val mcap = o.dbl("market_cap") ?: 0.0
            val rank = o.intVal("market_cap_rank")
            val supply = o.dbl("circulating_supply") ?: 0.0
            val img = o.str("image")
            val rawSpark = o.obj("sparkline_in_7d")?.arr("price")
                ?.mapNotNull { it.asPrim()?.content?.toDoubleOrNull() } ?: emptyList()
            val spark = downsampleDoubles(rawSpark, 32)
            quotes[id] = LiveQuote(id, price, chg, high, low, vol, mcap, rank, supply, img, spark)
            val seed = SeedAssets.initialCatalog.firstOrNull { it.id == id }
            assets.add(
                AssetEntity(
                    id = id,
                    symbol = symbol,
                    name = name,
                    type = AssetType.CRYPTO,
                    coinGeckoId = id,
                    coinPaprikaId = seed?.coinPaprikaId,
                    binanceSymbol = seed?.binanceSymbol ?: inferBinancePair(symbol),
                    imageUrl = img,
                    currentPriceUsd = price,
                    change24hPct = chg,
                    high24hUsd = high,
                    low24hUsd = low,
                    volume24hUsd = vol,
                    marketCapUsd = mcap,
                    marketCapRank = rank,
                    circulatingSupply = supply,
                    sparkline7d = spark,
                    accentColor = seed?.accentColor ?: SeedAssets.deterministicColor(symbol),
                    lastUpdatedMillis = now
                )
            )
        }
        return MarketRefreshBatch(quotes, assets, "CoinGecko")
    }

    private suspend fun fetchYahooQuote(
        assetId: String,
        ticker: String,
        fxRatesFromUsd: Map<String, Double>
    ): LiveQuote? {
        val url = "https://query1.finance.yahoo.com/v8/finance/chart/${encode(ticker)}?range=7d&interval=1d"
        val res = http.getJson(url, retries = 0).asObj()?.obj("chart")?.arr("result")
            ?.firstOrNull()?.asObj() ?: return null
        val meta = res.obj("meta") ?: return null
        val rawPrice = meta.dbl("regularMarketPrice")?.takeIf { it > 0.0 } ?: return null
        val prevClose = meta.dbl("chartPreviousClose") ?: meta.dbl("previousClose") ?: rawPrice
        val chgPct = if (prevClose > 0.0) ((rawPrice - prevClose) / prevClose) * 100.0 else 0.0
        val rawHigh = meta.dbl("regularMarketDayHigh") ?: 0.0
        val rawLow = meta.dbl("regularMarketDayLow") ?: 0.0
        val vol = meta.dbl("regularMarketVolume") ?: 0.0
        val rawCloses = res.obj("indicators")?.arr("quote")?.firstOrNull()?.asObj()
            ?.arr("close")?.mapNotNull { it.asPrim()?.content?.toDoubleOrNull() } ?: emptyList()

        val toUsdFactor = yahooToUsdFactor(meta.str("currency"), fxRatesFromUsd) ?: return null

        return LiveQuote(
            assetId = assetId,
            priceUsd = rawPrice * toUsdFactor,
            change24hPct = chgPct,
            high24hUsd = rawHigh * toUsdFactor,
            low24hUsd = rawLow * toUsdFactor,
            volume24hUsd = vol,
            sparkline7d = rawCloses.map { it * toUsdFactor }
        )
    }

    private fun yahooToUsdFactor(currencyRaw: String?, fxRatesFromUsd: Map<String, Double>): Double? {
        val currency = currencyRaw?.trim()
        return when {
            currency.isNullOrBlank() || currency.equals("USD", ignoreCase = true) -> 1.0
            currency == "GBp" || currency.equals("GBX", ignoreCase = true) -> {
                val gbpPerUsd = fxRatesFromUsd["GBP"]?.takeIf { it.isFinite() && it > 0.0 } ?: return null
                1.0 / (100.0 * gbpPerUsd)
            }
            else -> {
                val rate = fxRatesFromUsd[currency.uppercase()]?.takeIf { it.isFinite() && it > 0.0 } ?: return null
                1.0 / rate
            }
        }
    }

    private suspend fun fetchYahooHistory(
        ticker: String,
        range: TimeRange,
        fxRatesFromUsd: Map<String, Double>
    ): List<ChartPoint> {
        val (yr, yi) = when (range) {
            TimeRange.H1 -> "1d" to "5m"
            TimeRange.D1 -> "1d" to "15m"
            TimeRange.W1 -> "5d" to "1h"
            TimeRange.M1 -> "1mo" to "1d"
            TimeRange.M3 -> "3mo" to "1d"
            TimeRange.Y1 -> "1y" to "1wk"
            TimeRange.ALL -> "5y" to "1mo"
        }
        val url = "https://query1.finance.yahoo.com/v8/finance/chart/${encode(ticker)}?range=$yr&interval=$yi"
        return runCatching {
            val res = http.getJson(url, retries = 0).asObj()?.obj("chart")?.arr("result")
                ?.firstOrNull()?.asObj() ?: return emptyList()
            val toUsdFactor = yahooToUsdFactor(res.obj("meta")?.str("currency"), fxRatesFromUsd) ?: return emptyList()
            val timestamps = res.arr("timestamp")?.mapNotNull { it.asPrim()?.content?.toLongOrNull() } ?: return emptyList()
            val closes = res.obj("indicators")?.arr("quote")?.firstOrNull()?.asObj()?.arr("close") ?: return emptyList()
            val pts = timestamps.indices.mapNotNull { i ->
                val c = closes.getOrNull(i)?.asPrim()?.content?.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return@mapNotNull null
                ChartPoint(timestamps[i] * 1000L, c * toUsdFactor)
            }
            if (range == TimeRange.H1) {
                val cutoff = (pts.lastOrNull()?.timestampMillis ?: System.currentTimeMillis()) - 3_600_000L
                pts.filter { it.timestampMillis >= cutoff }.ifEmpty { pts.takeLast(12) }
            } else pts
        }.getOrDefault(emptyList())
    }

    private fun inferBinancePair(symbol: String): String? {
        val up = symbol.uppercase()
        if (up in setOf("USDT", "USD", "EUR", "GBP", "STETH", "WETH", "USDE", "DAI", "XMR", "KAS")) return null
        if (!up.all { it.isLetterOrDigit() } || up.length > 10) return null
        return "${up}USDT"
    }

    private fun downsample(list: List<ChartPoint>, target: Int): List<ChartPoint> {
        if (list.size <= target) return list
        val step = (list.size - 1).toDouble() / (target - 1).toDouble()
        return (0 until target).map { list[(it * step).toInt().coerceAtMost(list.lastIndex)] }
    }

    private fun downsampleDoubles(list: List<Double>, target: Int): List<Double> {
        if (list.size <= target) return list
        val step = (list.size - 1).toDouble() / (target - 1).toDouble()
        return (0 until target).map { list[(it * step).toInt().coerceAtMost(list.lastIndex)] }
    }
}
