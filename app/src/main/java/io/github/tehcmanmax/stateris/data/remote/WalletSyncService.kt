package io.github.tehcmanmax.stateris.data.remote

import io.github.tehcmanmax.stateris.data.local.TrackedWalletEntity
import io.github.tehcmanmax.stateris.data.local.WalletTokenStateEntity
import io.github.tehcmanmax.stateris.data.preferences.UserPreferences
import io.github.tehcmanmax.stateris.data.repository.SeedAssets
import io.github.tehcmanmax.stateris.domain.engine.NumberFormatter
import io.github.tehcmanmax.stateris.domain.model.Blockchain
import io.github.tehcmanmax.stateris.domain.model.TransactionWay
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.time.Instant

data class DetectedWalletTx(
    val externalTxId: String,
    val txHash: String?,
    val way: TransactionWay,
    val symbol: String,
    val tokenName: String,
    val contractAddress: String?, // null = native coin
    val decimals: Int,
    val amount: BigDecimal,
    val feeAmount: BigDecimal? = null,
    val feeSymbol: String? = null,
    val timestampMillis: Long,
    val counterparty: String? = null,
    val isPending: Boolean = false,
    val unitPriceUsdHint: Double? = null,
    val imageUrl: String? = null,
    val notes: String? = null
)

data class DetectedTokenBalance(
    val tokenKey: String, // "native" or lowercase contract/mint
    val symbol: String,
    val name: String,
    val contractAddress: String?,
    val decimals: Int,
    val balance: BigDecimal,
    val imageUrl: String? = null
)

data class ChainSyncOutput(
    val providerUsed: String,
    val nativeBalance: BigDecimal,
    val latestBlock: Long,
    val transactions: List<DetectedWalletTx>,
    val tokenBalances: List<DetectedTokenBalance>
)

/**
 * Multi-chain watch-only wallet sync engine.
 * Works 100% keyless & free across 14 blockchains, automatically detecting native & token inflows/outflows.
 * Supports optional user-supplied Etherscan V2 API key and custom Solana RPC for extra historical depth.
 */
class WalletSyncService(private val http: HttpHelper) {

    suspend fun syncWallet(
        wallet: TrackedWalletEntity,
        previousStates: Map<String, WalletTokenStateEntity>,
        prefs: UserPreferences
    ): ChainSyncOutput {
        val raw = when (wallet.blockchain) {
            Blockchain.BITCOIN -> syncEsplora(
                wallet = wallet,
                endpoints = listOf(
                    "Mempool.space" to "https://mempool.space/api",
                    "Blockstream" to "https://blockstream.info/api"
                )
            )
            Blockchain.LITECOIN -> syncEsplora(
                wallet = wallet,
                endpoints = listOf("Litecoinspace" to "https://litecoinspace.org/api")
            )
            Blockchain.ETHEREUM -> syncEvm(
                wallet, previousStates, prefs,
                blockscoutBase = "https://eth.blockscout.com/api/v2",
                routescanChainId = 1,
                rpcUrl = "https://ethereum-rpc.publicnode.com"
            )
            Blockchain.OPTIMISM -> syncEvm(
                wallet, previousStates, prefs,
                blockscoutBase = "https://explorer.optimism.io/api/v2",
                routescanChainId = null,
                rpcUrl = "https://optimism-rpc.publicnode.com"
            )
            Blockchain.ZKSYNC -> syncEvm(
                wallet, previousStates, prefs,
                blockscoutBase = "https://zksync.blockscout.com/api/v2",
                routescanChainId = null,
                rpcUrl = "https://mainnet.era.zksync.io"
            )
            Blockchain.AVALANCHE -> syncEvm(
                wallet, previousStates, prefs,
                blockscoutBase = null,
                routescanChainId = 43114,
                rpcUrl = "https://avalanche-c-chain-rpc.publicnode.com"
            )
            Blockchain.BASE -> syncEvm(
                wallet, previousStates, prefs,
                blockscoutBase = null,
                routescanChainId = null,
                rpcUrl = "https://base-rpc.publicnode.com"
            )
            Blockchain.ARBITRUM -> syncEvm(
                wallet, previousStates, prefs,
                blockscoutBase = null,
                routescanChainId = null,
                rpcUrl = "https://arbitrum-one-rpc.publicnode.com"
            )
            Blockchain.POLYGON -> syncEvm(
                wallet, previousStates, prefs,
                blockscoutBase = null,
                routescanChainId = null,
                rpcUrl = "https://polygon-bor-rpc.publicnode.com"
            )
            Blockchain.BSC -> syncEvm(
                wallet, previousStates, prefs,
                blockscoutBase = null,
                routescanChainId = null,
                rpcUrl = "https://bsc-rpc.publicnode.com"
            )
            Blockchain.SOLANA -> syncSolana(wallet, previousStates, prefs)
            Blockchain.TRON -> syncTron(wallet)
            Blockchain.XRP -> syncXrpl(wallet)
            Blockchain.DOGECOIN -> syncDogecoin(wallet)
        }

        val filteredTxs = if (prefs.hideSpamTokens) {
            raw.transactions.filterNot { it.contractAddress != null && looksLikeSpamToken(it.symbol, it.tokenName) }
        } else raw.transactions

        val filteredBalances = if (prefs.hideSpamTokens) {
            raw.tokenBalances.filterNot { it.contractAddress != null && looksLikeSpamToken(it.symbol, it.name) }
        } else raw.tokenBalances

        return raw.copy(transactions = filteredTxs, tokenBalances = filteredBalances)
    }

    // -------------------------------------------------------------------------
    // Bitcoin & Litecoin (Esplora API: Mempool.space / Blockstream / Litecoinspace)
    // -------------------------------------------------------------------------
    private suspend fun syncEsplora(
        wallet: TrackedWalletEntity,
        endpoints: List<Pair<String, String>>
    ): ChainSyncOutput {
        val addr = wallet.address.trim()
        val chain = wallet.blockchain
        var lastErr: Throwable? = null

        for ((name, base) in endpoints) {
            try {
                val info = http.getJson("$base/address/$addr").asObj() ?: error("Empty address info")
                val cs = info.obj("chain_stats")
                val ms = info.obj("mempool_stats")
                val confirmedSat = (cs?.lng("funded_txo_sum") ?: 0L) - (cs?.lng("spent_txo_sum") ?: 0L)
                val mempoolSat = (ms?.lng("funded_txo_sum") ?: 0L) - (ms?.lng("spent_txo_sum") ?: 0L)
                val totalBal = scaleUnits(BigInteger.valueOf((confirmedSat + mempoolSat).coerceAtLeast(0L)), chain.nativeDecimals)

                val txsArr = http.getJson("$base/address/$addr/txs").asArr()
                val detected = mutableListOf<DetectedWalletTx>()
                val now = System.currentTimeMillis()

                txsArr?.forEach { el ->
                    val tx = el.asObj() ?: return@forEach
                    val txid = tx.str("txid") ?: return@forEach
                    val status = tx.obj("status")
                    val confirmed = status?.get("confirmed")?.asPrim()?.content == "true"
                    val tsMillis = (status?.lng("block_time")?.times(1000L)) ?: now
                    val feeSat = tx.lng("fee") ?: 0L

                    var receivedSat = 0L
                    var spentSat = 0L
                    tx.arr("vout")?.forEach { v ->
                        val vo = v.asObj() ?: return@forEach
                        if (vo.str("scriptpubkey_address").equals(addr, ignoreCase = true)) {
                            receivedSat += vo.lng("value") ?: 0L
                        }
                    }
                    tx.arr("vin")?.forEach { v ->
                        val prev = v.asObj()?.obj("prevout") ?: return@forEach
                        if (prev.str("scriptpubkey_address").equals(addr, ignoreCase = true)) {
                            spentSat += prev.lng("value") ?: 0L
                        }
                    }

                    val netSat = receivedSat - spentSat
                    if (netSat == 0L) return@forEach

                    val isInflow = netSat > 0L
                    val absSat = if (isInflow) netSat else (-netSat - feeSat).coerceAtLeast(0L)
                    val amount = scaleUnits(BigInteger.valueOf(if (absSat == 0L) -netSat else absSat), chain.nativeDecimals)
                    if (amount <= BigDecimal.ZERO) return@forEach

                    detected.add(
                        DetectedWalletTx(
                            externalTxId = "w:${wallet.id}:${chain.name}:$txid:native",
                            txHash = txid,
                            way = if (isInflow) TransactionWay.DEPOSIT else TransactionWay.WITHDRAW,
                            symbol = chain.nativeSymbol,
                            tokenName = chain.displayName,
                            contractAddress = null,
                            decimals = chain.nativeDecimals,
                            amount = amount,
                            feeAmount = if (!isInflow && feeSat > 0) scaleUnits(BigInteger.valueOf(feeSat), chain.nativeDecimals) else null,
                            feeSymbol = if (!isInflow && feeSat > 0) chain.nativeSymbol else null,
                            timestampMillis = tsMillis,
                            isPending = !confirmed,
                            notes = if (!confirmed) "Unconfirmed ${chain.displayName} mempool tx" else "Auto-synced ${chain.displayName} tx"
                        )
                    )
                }

                return ChainSyncOutput(
                    providerUsed = name,
                    nativeBalance = totalBal,
                    latestBlock = 0L,
                    transactions = detected,
                    tokenBalances = listOf(
                        DetectedTokenBalance("native", chain.nativeSymbol, chain.displayName, null, chain.nativeDecimals, totalBal)
                    )
                )
            } catch (e: Throwable) {
                lastErr = e
            }
        }
        throw lastErr ?: IllegalStateException("Failed to sync ${chain.displayName}")
    }

    // -------------------------------------------------------------------------
    // EVM Chains (Blockscout v2 -> Etherscan V2 (if key) -> Routescan -> PublicNode RPC)
    // -------------------------------------------------------------------------
    private suspend fun syncEvm(
        wallet: TrackedWalletEntity,
        previousStates: Map<String, WalletTokenStateEntity>,
        prefs: UserPreferences,
        blockscoutBase: String?,
        routescanChainId: Int?,
        rpcUrl: String
    ): ChainSyncOutput {
        val chain = wallet.blockchain
        val addr = wallet.address.trim()

        // 1. Optional user-supplied Etherscan V2 API key (full history across ALL EVM chains!)
        if (prefs.etherscanApiKey.isNotBlank() && chain.evmChainId != null) {
            runCatching {
                return syncEtherscanCompatible(
                    wallet = wallet,
                    providerName = "Etherscan V2",
                    baseUrl = "https://api.etherscan.io/v2/api?chainid=${chain.evmChainId}&apikey=${prefs.etherscanApiKey}"
                )
            }
        }

        // 2. Blockscout v2 (free, keyless, full native + ERC-20 history & balances)
        if (blockscoutBase != null) {
            runCatching {
                return syncBlockscoutV2(wallet, blockscoutBase)
            }
        }

        // 3. Routescan Etherscan-compatible endpoint (free, keyless, e.g. Avalanche & Ethereum)
        if (routescanChainId != null) {
            runCatching {
                return syncEtherscanCompatible(
                    wallet = wallet,
                    providerName = "Routescan",
                    baseUrl = "https://api.routescan.io/v2/network/mainnet/evm/$routescanChainId/etherscan/api?"
                )
            }
        }

        // 4. Keyless PublicNode JSON-RPC + ERC-20 balanceOf + eth_getLogs Transfer inflow scanner!
        return syncEvmViaRpc(wallet, previousStates, rpcUrl, "PublicNode RPC")
    }

    private suspend fun syncBlockscoutV2(wallet: TrackedWalletEntity, base: String): ChainSyncOutput {
        val chain = wallet.blockchain
        val addr = wallet.address.trim()
        val lowerAddr = addr.lowercase()

        val info = http.getJson("$base/addresses/$addr").asObj() ?: error("Blockscout empty")
        val coinBalWei = parseBigInt(info.str("coin_balance"))
        val nativeBal = scaleUnits(coinBalWei, chain.nativeDecimals)
        val latestBlock = info.lng("block_number_balance_updated_at") ?: 0L

        val detected = mutableListOf<DetectedWalletTx>()
        val tokenBalances = mutableListOf(
            DetectedTokenBalance("native", chain.nativeSymbol, chain.displayName, null, chain.nativeDecimals, nativeBal)
        )

        // Native transactions
        runCatching {
            val items = http.getJson("$base/addresses/$addr/transactions").asObj()?.arr("items")
            items?.forEach { el ->
                val tx = el.asObj() ?: return@forEach
                if (tx.str("status") == "error") return@forEach
                val hash = tx.str("hash") ?: return@forEach
                val from = tx.obj("from")?.str("hash")?.lowercase()
                val to = tx.obj("to")?.str("hash")?.lowercase()
                val valueWei = parseBigInt(tx.str("value"))
                if (valueWei <= BigInteger.ZERO) return@forEach
                val isIn = to == lowerAddr && from != lowerAddr
                val isOut = from == lowerAddr && to != lowerAddr
                if (!isIn && !isOut) return@forEach
                val ts = parseIsoMillis(tx.str("timestamp")) ?: System.currentTimeMillis()
                val feeWei = parseBigInt(tx.obj("fee")?.str("value"))
                val histRate = tx.dbl("historic_exchange_rate")
                detected.add(
                    DetectedWalletTx(
                        externalTxId = "w:${wallet.id}:${chain.name}:$hash:native",
                        txHash = hash,
                        way = if (isIn) TransactionWay.DEPOSIT else TransactionWay.WITHDRAW,
                        symbol = chain.nativeSymbol,
                        tokenName = if (chain.nativeSymbol == "ETH") "Ethereum" else chain.displayName,
                        contractAddress = null,
                        decimals = chain.nativeDecimals,
                        amount = scaleUnits(valueWei, chain.nativeDecimals),
                        feeAmount = if (isOut && feeWei > BigInteger.ZERO) scaleUnits(feeWei, chain.nativeDecimals) else null,
                        feeSymbol = if (isOut && feeWei > BigInteger.ZERO) chain.nativeSymbol else null,
                        timestampMillis = ts,
                        counterparty = if (isIn) from else to,
                        unitPriceUsdHint = histRate,
                        notes = "Auto-synced on ${chain.displayName}"
                    )
                )
            }
        }

        // ERC-20 token transfers
        runCatching {
            val items = http.getJson("$base/addresses/$addr/token-transfers?type=ERC-20")
                .asObj()?.arr("items")
            items?.forEachIndexed { idx, el ->
                val tr = el.asObj() ?: return@forEachIndexed
                val hash = tr.str("tx_hash") ?: tr.str("transaction_hash") ?: return@forEachIndexed
                val logIdx = tr.str("log_index") ?: idx.toString()
                val from = tr.obj("from")?.str("hash")?.lowercase()
                val to = tr.obj("to")?.str("hash")?.lowercase()
                val isIn = to == lowerAddr && from != lowerAddr
                val isOut = from == lowerAddr && to != lowerAddr
                if (!isIn && !isOut) return@forEachIndexed
                val token = tr.obj("token") ?: return@forEachIndexed
                if (token.str("type")?.contains("721") == true || token.str("type")?.contains("1155") == true) return@forEachIndexed
                val contract = token.str("address")?.lowercase() ?: token.str("address_hash")?.lowercase() ?: return@forEachIndexed
                val sym = token.str("symbol")?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEachIndexed
                val name = token.str("name")?.trim()?.takeIf { it.isNotEmpty() } ?: sym
                val decimals = (token.str("decimals")?.toIntOrNull()
                    ?: tr.obj("total")?.str("decimals")?.toIntOrNull()
                    ?: 18).coerceIn(0, 36)
                val rawVal = parseBigInt(tr.obj("total")?.str("value"))
                if (rawVal <= BigInteger.ZERO) return@forEachIndexed
                val amt = scaleUnits(rawVal, decimals)
                if (amt <= BigDecimal.ZERO) return@forEachIndexed
                val ts = parseIsoMillis(tr.str("timestamp")) ?: System.currentTimeMillis()
                detected.add(
                    DetectedWalletTx(
                        externalTxId = "w:${wallet.id}:${chain.name}:$hash:erc20:$contract:$logIdx",
                        txHash = hash,
                        way = if (isIn) TransactionWay.DEPOSIT else TransactionWay.WITHDRAW,
                        symbol = sym.uppercase(),
                        tokenName = name,
                        contractAddress = contract,
                        decimals = decimals,
                        amount = amt,
                        timestampMillis = ts,
                        counterparty = if (isIn) from else to,
                        unitPriceUsdHint = token.dbl("exchange_rate"),
                        imageUrl = token.str("icon_url"),
                        notes = "ERC-20 transfer on ${chain.displayName}"
                    )
                )
            }
        }

        // Token balances snapshot
        runCatching {
            val items = http.getJson("$base/addresses/$addr/token-balances").asArr()
            items?.forEach { el ->
                val o = el.asObj() ?: return@forEach
                val token = o.obj("token") ?: return@forEach
                if (token.str("type")?.equals("ERC-20", ignoreCase = true) != true) return@forEach
                val contract = token.str("address")?.lowercase() ?: token.str("address_hash")?.lowercase() ?: return@forEach
                val sym = token.str("symbol")?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEach
                val name = token.str("name")?.trim()?.takeIf { it.isNotEmpty() } ?: sym
                val dec = (token.str("decimals")?.toIntOrNull() ?: 18).coerceIn(0, 36)
                val bal = scaleUnits(parseBigInt(o.str("value")), dec)
                if (bal > BigDecimal.ZERO) {
                    tokenBalances.add(DetectedTokenBalance(contract, sym.uppercase(), name, contract, dec, bal, token.str("icon_url")))
                }
            }
        }

        return ChainSyncOutput("Blockscout v2", nativeBal, latestBlock, detected, tokenBalances)
    }

    private suspend fun syncEtherscanCompatible(
        wallet: TrackedWalletEntity,
        providerName: String,
        baseUrl: String
    ): ChainSyncOutput {
        val chain = wallet.blockchain
        val addr = wallet.address.trim()
        val lowerAddr = addr.lowercase()
        val sep = if (baseUrl.endsWith("?")) "" else "&"

        val balRes = http.getJson("${baseUrl}${sep}module=account&action=balance&address=$addr&tag=latest").asObj()
        if (balRes?.str("status") != "1") {
            error("$providerName balance error: ${balRes?.str("message") ?: balRes?.str("result") ?: "unknown"}")
        }
        val nativeBal = scaleUnits(parseBigInt(balRes.str("result")), chain.nativeDecimals)
        val detected = mutableListOf<DetectedWalletTx>()
        var maxBlock = wallet.lastSyncedBlock

        // Normal native txs
        val txRes = http.getJson(
            "${baseUrl}${sep}module=account&action=txlist&address=$addr&startblock=0&endblock=99999999&page=1&offset=50&sort=desc"
        ).asObj()
        if (txRes?.str("status") == "0" && !txRes.str("message").equals("No transactions found", ignoreCase = true)) {
            error("$providerName txlist error: ${txRes.str("message") ?: txRes.str("result") ?: "unknown"}")
        }
        txRes?.arr("result")?.forEach { el ->
            val o = el.asObj() ?: return@forEach
            if (o.str("isError") == "1") return@forEach
            val hash = o.str("hash") ?: return@forEach
            val blk = o.str("blockNumber")?.toLongOrNull() ?: 0L
            if (blk > maxBlock) maxBlock = blk
            val from = o.str("from")?.lowercase()
            val to = o.str("to")?.lowercase()
            val valWei = parseBigInt(o.str("value"))
            if (valWei <= BigInteger.ZERO) return@forEach
            val isIn = to == lowerAddr && from != lowerAddr
            val isOut = from == lowerAddr && to != lowerAddr
            if (!isIn && !isOut) return@forEach
            val ts = (o.str("timeStamp")?.toLongOrNull() ?: 0L) * 1000L
            val gasUsed = parseBigInt(o.str("gasUsed"))
            val gasPrice = parseBigInt(o.str("gasPrice"))
            val feeWei = gasUsed.multiply(gasPrice)
            detected.add(
                DetectedWalletTx(
                    externalTxId = "w:${wallet.id}:${chain.name}:$hash:native",
                    txHash = hash,
                    way = if (isIn) TransactionWay.DEPOSIT else TransactionWay.WITHDRAW,
                    symbol = chain.nativeSymbol,
                    tokenName = if (chain.nativeSymbol == "ETH") "Ethereum" else chain.displayName,
                    contractAddress = null,
                    decimals = chain.nativeDecimals,
                    amount = scaleUnits(valWei, chain.nativeDecimals),
                    feeAmount = if (isOut && feeWei > BigInteger.ZERO) scaleUnits(feeWei, chain.nativeDecimals) else null,
                    feeSymbol = if (isOut && feeWei > BigInteger.ZERO) chain.nativeSymbol else null,
                    timestampMillis = if (ts > 0) ts else System.currentTimeMillis(),
                    counterparty = if (isIn) from else to,
                    notes = "Auto-synced via $providerName (${chain.displayName})"
                )
            )
        }

        // ERC-20 token transfers
        runCatching {
            val tokRes = http.getJson(
                "${baseUrl}${sep}module=account&action=tokentx&address=$addr&page=1&offset=50&sort=desc"
            ).asObj()
            val occurrenceCounts = mutableMapOf<String, Int>()
            tokRes?.arr("result")?.forEach { el ->
                val o = el.asObj() ?: return@forEach
                val hash = o.str("hash") ?: return@forEach
                val contract = o.str("contractAddress")?.lowercase() ?: return@forEach
                val from = o.str("from")?.lowercase()
                val to = o.str("to")?.lowercase()
                val isIn = to == lowerAddr && from != lowerAddr
                val isOut = from == lowerAddr && to != lowerAddr
                if (!isIn && !isOut) return@forEach
                val dec = (o.str("tokenDecimal")?.toIntOrNull() ?: 18).coerceIn(0, 36)
                val rawValue = o.str("value")?.trim().orEmpty()
                val amt = scaleUnits(parseBigInt(rawValue), dec)
                if (amt <= BigDecimal.ZERO) return@forEach
                val sym = o.str("tokenSymbol")?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEach
                val name = o.str("tokenName")?.trim()?.takeIf { it.isNotEmpty() } ?: sym
                val ts = (o.str("timeStamp")?.toLongOrNull() ?: 0L) * 1000L
                val transferKey = o.str("logIndex")?.trim()?.takeIf { it.isNotEmpty() } ?: run {
                    val scopeKey = "$hash|$contract|${from.orEmpty()}|${to.orEmpty()}|$rawValue"
                    val occ = (occurrenceCounts[scopeKey] ?: 0) + 1
                    occurrenceCounts[scopeKey] = occ
                    "${from.orEmpty()}:${to.orEmpty()}:$rawValue:$occ"
                }
                detected.add(
                    DetectedWalletTx(
                        externalTxId = "w:${wallet.id}:${chain.name}:$hash:erc20:$contract:$transferKey",
                        txHash = hash,
                        way = if (isIn) TransactionWay.DEPOSIT else TransactionWay.WITHDRAW,
                        symbol = sym.uppercase(),
                        tokenName = name,
                        contractAddress = contract,
                        decimals = dec,
                        amount = amt,
                        timestampMillis = if (ts > 0) ts else System.currentTimeMillis(),
                        counterparty = if (isIn) from else to,
                        notes = "Token transfer on ${chain.displayName}"
                    )
                )
            }
        }

        return ChainSyncOutput(
            providerUsed = providerName,
            nativeBalance = nativeBal,
            latestBlock = maxBlock,
            transactions = detected,
            tokenBalances = listOf(
                DetectedTokenBalance("native", chain.nativeSymbol, chain.displayName, null, chain.nativeDecimals, nativeBal)
            )
        )
    }

    /**
     * Keyless EVM JSON-RPC sync:
     * 1. Reads current block number & native balance (`eth_getBalance`)
     * 2. Reads popular ERC-20 token balances (`balanceOf`)
     * 3. Scans recent ERC-20 `Transfer` logs to the tracked address via `eth_getLogs`
     * 4. Diffs against [previousStates] to automatically record exact inflows & outflows!
     */
    private suspend fun syncEvmViaRpc(
        wallet: TrackedWalletEntity,
        previousStates: Map<String, WalletTokenStateEntity>,
        rpcUrl: String,
        providerName: String
    ): ChainSyncOutput {
        val chain = wallet.blockchain
        val addr = wallet.address.trim().lowercase()
        val paddedAddr = "0x" + addr.removePrefix("0x").padStart(64, '0')
        val now = System.currentTimeMillis()

        val blockHex = rpcCall(rpcUrl, "eth_blockNumber", "[]")
        val latestBlock = parseHexLong(blockHex)

        val balHex = rpcCall(rpcUrl, "eth_getBalance", "[\"$addr\",\"latest\"]")
        val nativeBal = scaleUnits(parseHexBigInt(balHex), chain.nativeDecimals)

        val detected = mutableListOf<DetectedWalletTx>()
        val tokenBalances = mutableListOf(
            DetectedTokenBalance("native", chain.nativeSymbol, chain.displayName, null, chain.nativeDecimals, nativeBal)
        )

        val isFirstSync = previousStates.isEmpty() && wallet.lastSyncedMillis == 0L
        val prevNative = previousStates["native"]?.let { NumberFormatter.safeBigDecimal(it.balance) }
            ?: NumberFormatter.safeBigDecimal(wallet.lastNativeBalance)

        val nativeDiff = nativeBal.subtract(prevNative)
        val tinyThreshold = BigDecimal("0.0000001")
        if (isFirstSync && nativeBal > tinyThreshold) {
            detected.add(
                DetectedWalletTx(
                    externalTxId = "w:${wallet.id}:${chain.name}:initial:native",
                    txHash = null,
                    way = TransactionWay.DEPOSIT,
                    symbol = chain.nativeSymbol,
                    tokenName = if (chain.nativeSymbol == "ETH") "Ethereum" else chain.displayName,
                    contractAddress = null,
                    decimals = chain.nativeDecimals,
                    amount = nativeBal,
                    timestampMillis = now,
                    notes = "Initial on-chain ${chain.displayName} balance (RPC snapshot)"
                )
            )
        } else if (!isFirstSync && nativeDiff.abs() > tinyThreshold) {
            val isIn = nativeDiff > BigDecimal.ZERO
            detected.add(
                DetectedWalletTx(
                    externalTxId = "w:${wallet.id}:${chain.name}:rpc:$latestBlock:native:${if (isIn) "in" else "out"}",
                    txHash = null,
                    way = if (isIn) TransactionWay.DEPOSIT else TransactionWay.WITHDRAW,
                    symbol = chain.nativeSymbol,
                    tokenName = if (chain.nativeSymbol == "ETH") "Ethereum" else chain.displayName,
                    contractAddress = null,
                    decimals = chain.nativeDecimals,
                    amount = nativeDiff.abs(),
                    timestampMillis = now,
                    notes = "Auto-detected ${chain.displayName} balance ${if (isIn) "inflow" else "outflow"} at block #$latestBlock"
                )
            )
        }

        // Scan ERC-20 Transfer(from, to, value) inflows via eth_getLogs for recent blocks (up to 4,000 blocks per sync)
        val transferContractsSeen = mutableSetOf<String>()
        val fromBlock = if (wallet.lastSyncedBlock > 0L) {
            maxOf(wallet.lastSyncedBlock + 1L, latestBlock - 4000L)
        } else {
            (latestBlock - 2000L).coerceAtLeast(0L)
        }
        if (latestBlock >= fromBlock && latestBlock > 0L) {
            runCatching {
                val fromHex = "0x${fromBlock.toString(16)}"
                val toHex = "0x${latestBlock.toString(16)}"
                val params = "[{\"fromBlock\":\"$fromHex\",\"toBlock\":\"$toHex\",\"topics\":[\"$ERC20_TRANSFER_TOPIC\",null,\"$paddedAddr\"]}]"
                val res = http.postJson(
                    rpcUrl,
                    "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"eth_getLogs\",\"params\":$params}",
                    retries = 0
                ).asObj()?.arr("result")
                val knownByAddr = SeedAssets.popularEvmTokens[chain].orEmpty().associateBy { it.contract.lowercase() }
                res?.take(25)?.forEach { el ->
                    val log = el.asObj() ?: return@forEach
                    val contract = log.str("address")?.lowercase() ?: return@forEach
                    val txHash = log.str("transactionHash") ?: return@forEach
                    val logIdx = log.str("logIndex") ?: "0x0"
                    val rawVal = parseHexBigInt(log.str("data"))
                    if (rawVal <= BigInteger.ZERO) return@forEach
                    val known = knownByAddr[contract]
                    val symbol = known?.symbol ?: readErc20Symbol(rpcUrl, contract) ?: return@forEach
                    val decimals = known?.decimals ?: readErc20Decimals(rpcUrl, contract)
                    val amt = scaleUnits(rawVal, decimals)
                    if (amt <= BigDecimal.ZERO) return@forEach
                    transferContractsSeen.add(contract)
                    if (!isFirstSync) {
                        val fromTopic = log.arr("topics")?.getOrNull(1)?.asPrim()?.content
                        val fromAddr = fromTopic?.takeLast(40)?.let { "0x$it" }
                        detected.add(
                            DetectedWalletTx(
                                externalTxId = "w:${wallet.id}:${chain.name}:$txHash:erc20:$contract:$logIdx",
                                txHash = txHash,
                                way = TransactionWay.DEPOSIT,
                                symbol = symbol.uppercase(),
                                tokenName = known?.name ?: symbol,
                                contractAddress = contract,
                                decimals = decimals,
                                amount = amt,
                                timestampMillis = now,
                                counterparty = fromAddr,
                                notes = "Auto-detected ERC-20 inflow on ${chain.displayName}"
                            )
                        )
                    }
                }
            }
        }

        // Check live ERC-20 balances for popular tokens on this chain
        val callData = "0x70a08231" + addr.removePrefix("0x").padStart(64, '0')
        val knownTokens = SeedAssets.popularEvmTokens[chain].orEmpty()
        for (tok in knownTokens) {
            runCatching {
                val resHex = rpcCall(rpcUrl, "eth_call", "[{\"to\":\"${tok.contract}\",\"data\":\"$callData\"},\"latest\"]")
                val bal = scaleUnits(parseHexBigInt(resHex), tok.decimals)
                val key = tok.contract.lowercase()
                if (bal > BigDecimal.ZERO || key in previousStates) {
                    tokenBalances.add(DetectedTokenBalance(key, tok.symbol, tok.name, key, tok.decimals, bal))
                }
                val prev = previousStates[key]?.let { NumberFormatter.safeBigDecimal(it.balance) } ?: BigDecimal.ZERO
                val diff = bal.subtract(prev)
                if (isFirstSync && bal > tinyThreshold) {
                    detected.add(
                        DetectedWalletTx(
                            externalTxId = "w:${wallet.id}:${chain.name}:initial:erc20:$key",
                            txHash = null,
                            way = TransactionWay.DEPOSIT,
                            symbol = tok.symbol,
                            tokenName = tok.name,
                            contractAddress = key,
                            decimals = tok.decimals,
                            amount = bal,
                            timestampMillis = now,
                            notes = "Initial on-chain ${tok.symbol} balance (${chain.displayName})"
                        )
                    )
                } else if (!isFirstSync && diff.abs() > tinyThreshold && key !in transferContractsSeen) {
                    val isIn = diff > BigDecimal.ZERO
                    detected.add(
                        DetectedWalletTx(
                            externalTxId = "w:${wallet.id}:${chain.name}:rpc:$latestBlock:erc20:$key:${if (isIn) "in" else "out"}",
                            txHash = null,
                            way = if (isIn) TransactionWay.DEPOSIT else TransactionWay.WITHDRAW,
                            symbol = tok.symbol,
                            tokenName = tok.name,
                            contractAddress = key,
                            decimals = tok.decimals,
                            amount = diff.abs(),
                            timestampMillis = now,
                            notes = "Auto-detected ${tok.symbol} ${if (isIn) "inflow" else "outflow"} on ${chain.displayName}"
                        )
                    )
                }
            }
        }

        return ChainSyncOutput(providerName, nativeBal, latestBlock, detected, tokenBalances)
    }

    // -------------------------------------------------------------------------
    // Solana (Official RPC + PublicNode failover: SOL + SPL tokens + tx inflows)
    // -------------------------------------------------------------------------
    private suspend fun syncSolana(
        wallet: TrackedWalletEntity,
        previousStates: Map<String, WalletTokenStateEntity>,
        prefs: UserPreferences
    ): ChainSyncOutput {
        val addr = wallet.address.trim()
        val rpcs = buildList {
            if (prefs.customSolanaRpcUrl.isNotBlank()) add("Custom Solana RPC" to prefs.customSolanaRpcUrl)
            add("Solana RPC" to "https://api.mainnet-beta.solana.com")
            add("PublicNode SOL" to "https://solana-rpc.publicnode.com")
        }
        var lastErr: Throwable? = null
        val now = System.currentTimeMillis()
        val isFirstSync = previousStates.isEmpty() && wallet.lastSyncedMillis == 0L

        for ((name, url) in rpcs) {
            try {
                val balObj = http.postJson(
                    url,
                    "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"getBalance\",\"params\":[\"$addr\"]}"
                ).asObj()?.obj("result") ?: error("Empty SOL balance")
                val lamports = balObj.lng("value") ?: 0L
                val slot = balObj.obj("context")?.lng("slot") ?: 0L
                val solBal = scaleUnits(BigInteger.valueOf(lamports), 9)

                val balances = mutableListOf(
                    DetectedTokenBalance("native", "SOL", "Solana", null, 9, solBal)
                )
                val detected = mutableListOf<DetectedWalletTx>()

                // SPL token balances
                var splFetchSucceeded = false
                runCatching {
                    val tokRes = http.postJson(
                        url,
                        "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"getTokenAccountsByOwner\",\"params\":[\"$addr\",{\"programId\":\"TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA\"},{\"encoding\":\"jsonParsed\"}]}"
                    ).asObj()?.obj("result")?.arr("value")
                    if (tokRes != null) {
                        splFetchSucceeded = true
                        tokRes.forEach { el ->
                            val info = el.asObj()?.obj("account")?.obj("data")?.obj("parsed")?.obj("info") ?: return@forEach
                            val mint = info.str("mint") ?: return@forEach
                            val tokAmt = info.obj("tokenAmount") ?: return@forEach
                            val dec = tokAmt.intVal("decimals") ?: 0
                            val raw = parseBigInt(tokAmt.str("amount"))
                            if (raw <= BigInteger.ZERO) return@forEach
                            val bal = scaleUnits(raw, dec)
                            val known = SeedAssets.popularSplTokens[mint]
                            val sym = known?.symbol ?: mint.take(6).uppercase()
                            val tokName = known?.name ?: "SPL Token (${mint.take(6)}…)"
                            balances.add(DetectedTokenBalance(mint.lowercase(), sym, tokName, mint, dec, bal))
                        }
                    }
                }

                // Recent signatures + transaction balance deltas (up to 12 most recent txs)
                var parsedAnyTx = false
                runCatching {
                    val sigs = http.postJson(
                        url,
                        "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"getSignaturesForAddress\",\"params\":[\"$addr\",{\"limit\":12}]}"
                    ).asObj()?.arr("result")
                    sigs?.forEach { sEl ->
                        val sObj = sEl.asObj() ?: return@forEach
                        val err = sObj["err"]
                        if (err != null && err !is kotlinx.serialization.json.JsonNull) return@forEach
                        val sig = sObj.str("signature") ?: return@forEach
                        val blockTime = (sObj.lng("blockTime") ?: (now / 1000L)) * 1000L
                        val txRes = runCatching {
                            http.postJson(
                                url,
                                "{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"getTransaction\",\"params\":[\"$sig\",{\"encoding\":\"jsonParsed\",\"maxSupportedTransactionVersion\":0}]}",
                                retries = 0
                            ).asObj()?.obj("result")
                        }.getOrNull() ?: return@forEach
                        val meta = txRes.obj("meta") ?: return@forEach
                        val keys = txRes.obj("transaction")?.obj("message")?.arr("accountKeys") ?: return@forEach
                        val myIdx = keys.indexOfFirst { k ->
                            k.asObj()?.str("pubkey") == addr || k.asPrim()?.content == addr
                        }
                        if (myIdx >= 0) {
                            val pre = meta.arr("preBalances")?.getOrNull(myIdx)?.asPrim()?.content?.toLongOrNull() ?: 0L
                            val post = meta.arr("postBalances")?.getOrNull(myIdx)?.asPrim()?.content?.toLongOrNull() ?: 0L
                            val fee = if (myIdx == 0) meta.lng("fee") ?: 0L else 0L
                            val delta = post - pre
                            if (delta > 5_000L) {
                                parsedAnyTx = true
                                detected.add(
                                    DetectedWalletTx(
                                        externalTxId = "w:${wallet.id}:SOLANA:$sig:native",
                                        txHash = sig,
                                        way = TransactionWay.DEPOSIT,
                                        symbol = "SOL",
                                        tokenName = "Solana",
                                        contractAddress = null,
                                        decimals = 9,
                                        amount = scaleUnits(BigInteger.valueOf(delta), 9),
                                        timestampMillis = blockTime,
                                        notes = "Auto-synced Solana inflow"
                                    )
                                )
                            } else if (delta < -(fee + 5_000L)) {
                                parsedAnyTx = true
                                val netOut = (-delta - fee).coerceAtLeast(0L)
                                detected.add(
                                    DetectedWalletTx(
                                        externalTxId = "w:${wallet.id}:SOLANA:$sig:native",
                                        txHash = sig,
                                        way = TransactionWay.WITHDRAW,
                                        symbol = "SOL",
                                        tokenName = "Solana",
                                        contractAddress = null,
                                        decimals = 9,
                                        amount = scaleUnits(BigInteger.valueOf(netOut), 9),
                                        feeAmount = if (fee > 0) scaleUnits(BigInteger.valueOf(fee), 9) else null,
                                        feeSymbol = if (fee > 0) "SOL" else null,
                                        timestampMillis = blockTime,
                                        notes = "Auto-synced Solana outflow"
                                    )
                                )
                            }
                        }
                    }
                }

                // Fallback / SPL balance delta detection so inflows are never missed even if RPC throttles getTransaction
                val tiny = BigDecimal("0.000001")
                for (b in balances) {
                    val prev = previousStates[b.tokenKey]?.let { NumberFormatter.safeBigDecimal(it.balance) } ?: BigDecimal.ZERO
                    val diff = b.balance.subtract(prev)
                    if (b.tokenKey == "native" && parsedAnyTx && !isFirstSync) continue
                    if (isFirstSync && b.balance > tiny && (b.tokenKey != "native" || !parsedAnyTx)) {
                        detected.add(
                            DetectedWalletTx(
                                externalTxId = "w:${wallet.id}:SOLANA:initial:${b.tokenKey}",
                                txHash = null,
                                way = TransactionWay.DEPOSIT,
                                symbol = b.symbol,
                                tokenName = b.name,
                                contractAddress = b.contractAddress,
                                decimals = b.decimals,
                                amount = b.balance,
                                timestampMillis = now,
                                notes = "Initial Solana ${b.symbol} balance"
                            )
                        )
                    } else if (!isFirstSync && diff.abs() > tiny && b.tokenKey != "native") {
                        val isIn = diff > BigDecimal.ZERO
                        detected.add(
                            DetectedWalletTx(
                                externalTxId = "w:${wallet.id}:SOLANA:slot:$slot:${b.tokenKey}:${if (isIn) "in" else "out"}",
                                txHash = null,
                                way = if (isIn) TransactionWay.DEPOSIT else TransactionWay.WITHDRAW,
                                symbol = b.symbol,
                                tokenName = b.name,
                                contractAddress = b.contractAddress,
                                decimals = b.decimals,
                                amount = diff.abs(),
                                timestampMillis = now,
                                notes = "Auto-detected SPL ${b.symbol} ${if (isIn) "inflow" else "outflow"}"
                            )
                        )
                    }
                }

                if (!isFirstSync && splFetchSucceeded) {
                    val presentKeys = balances.map { it.tokenKey }.toSet()
                    for ((tokenKey, prevState) in previousStates) {
                        if (tokenKey == "native" || tokenKey in presentKeys) continue
                        val prevBal = NumberFormatter.safeBigDecimal(prevState.balance)
                        if (prevBal > tiny) {
                            val known = SeedAssets.popularSplTokens.entries.firstOrNull {
                                it.key.equals(tokenKey, ignoreCase = true)
                            }
                            val contract = known?.key ?: tokenKey
                            val sym = known?.value?.symbol ?: prevState.symbol.ifBlank { tokenKey.take(6).uppercase() }
                            val tokName = known?.value?.name ?: "SPL Token (${contract.take(6)}…)"
                            val dec = known?.value?.decimals ?: 9
                            detected.add(
                                DetectedWalletTx(
                                    externalTxId = "w:${wallet.id}:SOLANA:slot:$slot:$tokenKey:out",
                                    txHash = null,
                                    way = TransactionWay.WITHDRAW,
                                    symbol = sym,
                                    tokenName = tokName,
                                    contractAddress = contract,
                                    decimals = dec,
                                    amount = prevBal,
                                    timestampMillis = now,
                                    notes = "Auto-detected SPL $sym outflow"
                                )
                            )
                            balances.add(
                                DetectedTokenBalance(tokenKey, sym, tokName, contract, dec, BigDecimal.ZERO)
                            )
                        }
                    }
                }

                return ChainSyncOutput(name, solBal, slot, detected, balances)
            } catch (e: Throwable) {
                lastErr = e
            }
        }
        throw lastErr ?: IllegalStateException("Failed to sync Solana wallet")
    }

    // -------------------------------------------------------------------------
    // TRON (TronGrid public REST API: TRX + TRC-20)
    // -------------------------------------------------------------------------
    private suspend fun syncTron(wallet: TrackedWalletEntity): ChainSyncOutput {
        val addr = wallet.address.trim()
        val acct = http.getJson("https://api.trongrid.io/v1/accounts/$addr")
            .asObj()?.arr("data")?.firstOrNull()?.asObj()
        val trxBal = scaleUnits(BigInteger.valueOf(acct?.lng("balance") ?: 0L), 6)
        val detected = mutableListOf<DetectedWalletTx>()

        // TRC-20 transfers
        runCatching {
            val trc20 = http.getJson("https://api.trongrid.io/v1/accounts/$addr/transactions/trc20?limit=40")
                .asObj()?.arr("data")
            val occurrenceCounts = mutableMapOf<String, Int>()
            trc20?.forEach { el ->
                val o = el.asObj() ?: return@forEach
                val txId = o.str("transaction_id") ?: return@forEach
                val from = o.str("from")
                val to = o.str("to")
                val isIn = to.equals(addr, true) && !from.equals(addr, true)
                val isOut = from.equals(addr, true) && !to.equals(addr, true)
                if (!isIn && !isOut) return@forEach
                val info = o.obj("token_info") ?: return@forEach
                val contract = info.str("address") ?: return@forEach
                val sym = info.str("symbol")?.uppercase() ?: return@forEach
                val name = info.str("name") ?: sym
                val dec = (info.intVal("decimals") ?: 6).coerceIn(0, 36)
                val rawValue = o.str("value")?.trim().orEmpty()
                val amt = scaleUnits(parseBigInt(rawValue), dec)
                if (amt <= BigDecimal.ZERO) return@forEach
                val ts = o.lng("block_timestamp") ?: System.currentTimeMillis()
                val scopeKey = "$txId|$contract|${from.orEmpty()}|${to.orEmpty()}|$rawValue"
                val occ = (occurrenceCounts[scopeKey] ?: 0) + 1
                occurrenceCounts[scopeKey] = occ
                val transferKey = "${from.orEmpty()}:${to.orEmpty()}:$rawValue:$occ"
                detected.add(
                    DetectedWalletTx(
                        externalTxId = "w:${wallet.id}:TRON:$txId:trc20:$contract:$transferKey",
                        txHash = txId,
                        way = if (isIn) TransactionWay.DEPOSIT else TransactionWay.WITHDRAW,
                        symbol = sym,
                        tokenName = name,
                        contractAddress = contract,
                        decimals = dec,
                        amount = amt,
                        timestampMillis = ts,
                        counterparty = if (isIn) from else to,
                        notes = "TRC-20 transfer on TRON"
                    )
                )
            }
        }

        // Native TRX balance fallback if no TRX txs parsed
        if (trxBal > BigDecimal.ZERO) {
            detected.add(
                DetectedWalletTx(
                    externalTxId = "w:${wallet.id}:TRON:initial:native",
                    txHash = null,
                    way = TransactionWay.DEPOSIT,
                    symbol = "TRX",
                    tokenName = "TRON",
                    contractAddress = null,
                    decimals = 6,
                    amount = trxBal,
                    timestampMillis = System.currentTimeMillis(),
                    notes = "Initial TRON native balance"
                )
            )
        }

        return ChainSyncOutput(
            providerUsed = "TronGrid",
            nativeBalance = trxBal,
            latestBlock = 0L,
            transactions = detected,
            tokenBalances = listOf(DetectedTokenBalance("native", "TRX", "TRON", null, 6, trxBal))
        )
    }

    // -------------------------------------------------------------------------
    // XRP Ledger (xrplcluster.com public JSON-RPC)
    // -------------------------------------------------------------------------
    private suspend fun syncXrpl(wallet: TrackedWalletEntity): ChainSyncOutput {
        val addr = wallet.address.trim()
        val info = http.postJson(
            "https://xrplcluster.com",
            "{\"method\":\"account_info\",\"params\":[{\"account\":\"$addr\",\"ledger_index\":\"validated\"}]}"
        ).asObj()?.obj("result")
        val balDrops = parseBigInt(info?.obj("account_data")?.str("Balance"))
        val xrpBal = scaleUnits(balDrops, 6)
        val detected = mutableListOf<DetectedWalletTx>()

        val txRes = http.postJson(
            "https://xrplcluster.com",
            "{\"method\":\"account_tx\",\"params\":[{\"account\":\"$addr\",\"limit\":40}]}"
        ).asObj()?.obj("result")?.arr("transactions")

        // Ripple epoch starts 2000-01-01T00:00:00Z = 946684800 Unix seconds
        val rippleEpochOffset = 946_684_800L
        txRes?.forEach { el ->
            val wrap = el.asObj() ?: return@forEach
            val tx = wrap.obj("tx") ?: wrap.obj("tx_json") ?: return@forEach
            val meta = wrap.obj("meta")
            if (meta?.str("TransactionResult") != "tesSUCCESS") return@forEach
            if (tx.str("TransactionType") != "Payment") return@forEach
            val hash = tx.str("hash") ?: wrap.str("hash") ?: return@forEach
            val from = tx.str("Account")
            val to = tx.str("Destination")
            val isIn = to.equals(addr, true) && !from.equals(addr, true)
            val isOut = from.equals(addr, true) && !to.equals(addr, true)
            if (!isIn && !isOut) return@forEach
            val delivered = meta.str("delivered_amount") ?: tx.str("Amount") ?: return@forEach
            val drops = delivered.toBigIntegerOrNull() ?: return@forEach
            val amt = scaleUnits(drops, 6)
            if (amt <= BigDecimal.ZERO) return@forEach
            val feeDrops = parseBigInt(tx.str("Fee"))
            val ts = ((tx.lng("date") ?: 0L) + rippleEpochOffset) * 1000L
            detected.add(
                DetectedWalletTx(
                    externalTxId = "w:${wallet.id}:XRP:$hash:native",
                    txHash = hash,
                    way = if (isIn) TransactionWay.DEPOSIT else TransactionWay.WITHDRAW,
                    symbol = "XRP",
                    tokenName = "XRP",
                    contractAddress = null,
                    decimals = 6,
                    amount = amt,
                    feeAmount = if (isOut && feeDrops > BigInteger.ZERO) scaleUnits(feeDrops, 6) else null,
                    feeSymbol = if (isOut && feeDrops > BigInteger.ZERO) "XRP" else null,
                    timestampMillis = if (ts > rippleEpochOffset * 1000L) ts else System.currentTimeMillis(),
                    counterparty = if (isIn) from else to,
                    notes = "Auto-synced XRP Ledger payment"
                )
            )
        }

        return ChainSyncOutput(
            providerUsed = "XRPL Cluster",
            nativeBalance = xrpBal,
            latestBlock = info?.lng("ledger_index") ?: 0L,
            transactions = detected,
            tokenBalances = listOf(DetectedTokenBalance("native", "XRP", "XRP", null, 6, xrpBal))
        )
    }

    // -------------------------------------------------------------------------
    // Dogecoin (BlockCypher public API)
    // -------------------------------------------------------------------------
    private suspend fun syncDogecoin(wallet: TrackedWalletEntity): ChainSyncOutput {
        val addr = wallet.address.trim()
        val obj = http.getJson("https://api.blockcypher.com/v1/doge/main/addrs/$addr?limit=25").asObj()
            ?: error("Empty BlockCypher response")
        val finalBal = scaleUnits(parseBigInt(obj.str("final_balance")), 8)
        val detected = mutableListOf<DetectedWalletTx>()

        obj.arr("txrefs")?.forEach { el ->
            val r = el.asObj() ?: return@forEach
            val hash = r.str("tx_hash") ?: return@forEach
            val isIn = (r.intVal("tx_output_n") ?: -1) >= 0
            val sat = parseBigInt(r.str("value"))
            if (sat <= BigInteger.ZERO) return@forEach
            val ts = parseIsoMillis(r.str("confirmed")) ?: System.currentTimeMillis()
            val idx = if (isIn) "o${r.intVal("tx_output_n")}" else "i${r.intVal("tx_input_n")}"
            detected.add(
                DetectedWalletTx(
                    externalTxId = "w:${wallet.id}:DOGE:$hash:$idx",
                    txHash = hash,
                    way = if (isIn) TransactionWay.DEPOSIT else TransactionWay.WITHDRAW,
                    symbol = "DOGE",
                    tokenName = "Dogecoin",
                    contractAddress = null,
                    decimals = 8,
                    amount = scaleUnits(sat, 8),
                    timestampMillis = ts,
                    notes = "Auto-synced Dogecoin tx"
                )
            )
        }

        return ChainSyncOutput(
            providerUsed = "BlockCypher",
            nativeBalance = finalBal,
            latestBlock = 0L,
            transactions = detected,
            tokenBalances = listOf(DetectedTokenBalance("native", "DOGE", "Dogecoin", null, 8, finalBal))
        )
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------
    private suspend fun rpcCall(url: String, method: String, paramsJson: String): String {
        val res = http.postJson(
            url,
            "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"$method\",\"params\":$paramsJson}",
            retries = 1
        ).asObj() ?: error("Empty RPC response")
        res.obj("error")?.let { err ->
            error("RPC error: ${err.str("message") ?: err.toString()}")
        }
        return res.str("result") ?: "0x0"
    }

    private suspend fun readErc20Decimals(rpcUrl: String, contract: String): Int =
        runCatching {
            val hex = rpcCall(rpcUrl, "eth_call", "[{\"to\":\"$contract\",\"data\":\"0x313ce567\"},\"latest\"]")
            parseHexLong(hex).toInt().coerceIn(0, 36)
        }.getOrDefault(18)

    private suspend fun readErc20Symbol(rpcUrl: String, contract: String): String? =
        runCatching {
            val hex = rpcCall(rpcUrl, "eth_call", "[{\"to\":\"$contract\",\"data\":\"0x95d89b41\"},\"latest\"]")
                .removePrefix("0x")
            if (hex.length < 64) return null
            val bytes = hex.chunked(2).mapNotNull { it.toIntOrNull(16)?.toByte() }.toByteArray()
            val text = if (bytes.size >= 96) {
                val len = BigInteger(1, bytes.copyOfRange(32, 64)).toInt().coerceIn(0, (bytes.size - 64).coerceAtMost(24))
                String(bytes.copyOfRange(64, 64 + len), Charsets.UTF_8)
            } else {
                String(bytes, Charsets.UTF_8).trim { it <= ' ' || it == '\u0000' }
            }
            text.filter { it.isLetterOrDigit() || it in setOf('.', '-', '_') }.take(12).takeIf { it.isNotEmpty() }
        }.getOrNull()

    private fun parseHexLong(hex: String?): Long {
        val clean = hex?.removePrefix("0x")?.trim().orEmpty()
        return clean.toLongOrNull(16) ?: 0L
    }

    private fun parseHexBigInt(hex: String?): BigInteger {
        val clean = hex?.removePrefix("0x")?.trim().orEmpty()
        if (clean.isEmpty()) return BigInteger.ZERO
        return runCatching { BigInteger(clean, 16) }.getOrDefault(BigInteger.ZERO)
    }

    private fun parseBigInt(raw: String?): BigInteger {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return BigInteger.ZERO
        return if (clean.startsWith("0x", ignoreCase = true)) parseHexBigInt(clean)
        else clean.toBigIntegerOrNull() ?: BigInteger.ZERO
    }

    private fun scaleUnits(raw: BigInteger, decimals: Int): BigDecimal {
        if (raw == BigInteger.ZERO) return BigDecimal.ZERO
        return BigDecimal(raw).movePointLeft(decimals.coerceIn(0, 36))
            .setScale(decimals.coerceAtMost(12), RoundingMode.DOWN)
            .stripTrailingZeros()
    }

    private fun parseIsoMillis(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        return runCatching { Instant.parse(raw.trim()).toEpochMilli() }.getOrNull()
    }

    private fun looksLikeSpamToken(symbol: String, name: String): Boolean {
        val combined = "$symbol $name".lowercase()
        if (symbol.length > 16) return true
        val badSubstrings = listOf(
            "http://", "https://", "www.", ".com", ".net", ".org", ".io/", ".xyz", ".fi/",
            "t.me/", "claim", "airdrop", "reward", "voucher", "visit ", "redeem", "bonus"
        )
        return badSubstrings.any { combined.contains(it) }
    }

    companion object {
        // keccak256("Transfer(address,address,uint256)")
        private const val ERC20_TRANSFER_TOPIC =
            "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef"
    }
}
