package io.github.tehcmanmax.stateris.domain.engine

import io.github.tehcmanmax.stateris.domain.model.Blockchain
import java.security.MessageDigest

data class AddressValidationResult(
    val isValid: Boolean,
    val normalizedAddress: String,
    val message: String? = null,
    val detectedChains: List<Blockchain> = emptyList()
)

object AddressValidator {

    private val evmRegex = Regex("^0x[a-fA-F0-9]{40}$")
    private val btcLegacyRegex = Regex("^[13][a-km-zA-HJ-NP-Z1-9]{25,34}$")
    private val btcBech32Regex = Regex("^(bc1)[qpzry9x8gf2tvdw0s3jn54khce6mua7l]{25,87}$", RegexOption.IGNORE_CASE)
    private val ltcLegacyRegex = Regex("^[LM3][a-km-zA-HJ-NP-Z1-9]{26,34}$")
    private val ltcBech32Regex = Regex("^(ltc1)[qpzry9x8gf2tvdw0s3jn54khce6mua7l]{25,87}$", RegexOption.IGNORE_CASE)
    private val solanaRegex = Regex("^[1-9A-HJ-NP-Za-km-z]{32,44}$")
    private val tronRegex = Regex("^T[1-9A-HJ-NP-Za-km-z]{33}$")
    private val xrpRegex = Regex("^r[1-9A-HJ-NP-Za-km-z]{24,34}$")
    private val dogeRegex = Regex("^[DA9][a-km-zA-HJ-NP-Z1-9]{25,34}$")

    fun detectChains(rawAddress: String): List<Blockchain> {
        val addr = rawAddress.trim()
        if (addr.isEmpty()) return emptyList()
        return buildList {
            if (evmRegex.matches(addr)) {
                addAll(
                    listOf(
                        Blockchain.ETHEREUM,
                        Blockchain.BASE,
                        Blockchain.ARBITRUM,
                        Blockchain.OPTIMISM,
                        Blockchain.POLYGON,
                        Blockchain.BSC,
                        Blockchain.AVALANCHE,
                        Blockchain.ZKSYNC
                    )
                )
            }
            if ((btcBech32Regex.matches(addr) && isSingleCaseBech32(addr)) || btcLegacyRegex.matches(addr)) {
                add(Blockchain.BITCOIN)
            }
            if ((ltcBech32Regex.matches(addr) && isSingleCaseBech32(addr)) || ltcLegacyRegex.matches(addr)) {
                add(Blockchain.LITECOIN)
            }
            if (tronRegex.matches(addr)) {
                add(Blockchain.TRON)
            }
            if (xrpRegex.matches(addr)) {
                add(Blockchain.XRP)
            }
            if (dogeRegex.matches(addr)) {
                add(Blockchain.DOGECOIN)
            }
            if (isValidSolanaAddress(addr)) {
                add(Blockchain.SOLANA)
            }
        }
    }

    fun looksLikeSeedPhraseOrPrivateKey(input: String): Boolean {
        val trimmed = input.trim()
        val words = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.size in listOf(12, 15, 18, 21, 24) && words.all { it.all(Char::isLetter) }) {
            return true
        }
        // Raw 64-hex private key (with or without 0x)
        if (Regex("^(0x)?[a-fA-F0-9]{64}$").matches(trimmed)) {
            return true
        }
        // Bitcoin WIF private key
        if (Regex("^[5KL][1-9A-HJ-NP-Za-km-z]{50,51}$").matches(trimmed)) {
            return true
        }
        // BIP-32/44/49/84 extended private keys (total Base58 length >= 100)
        if (Regex("^(xprv|yprv|zprv|tprv|uprv|vprv|Ltpv|Mtpv)[1-9A-HJ-NP-Za-km-z]{96,}$").matches(trimmed)) {
            return true
        }
        // Solana CLI JSON byte-array keypairs (32-byte seed or 64-byte keypair)
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
            val inner = trimmed.substring(1, trimmed.length - 1).trim()
            if (inner.isNotEmpty()) {
                val parts = inner.split(",")
                if (parts.size == 32 || parts.size == 64) {
                    val allValidBytes = parts.all { part ->
                        val value = part.trim().toIntOrNull()
                        value != null && value in 0..255
                    }
                    if (allValidBytes) return true
                }
            }
        }
        return false
    }

    fun validate(rawAddress: String, chain: Blockchain): AddressValidationResult {
        val trimmed = rawAddress.trim()
        if (trimmed.isEmpty()) {
            return AddressValidationResult(false, "", "Enter a public wallet address.")
        }
        if (looksLikeSeedPhraseOrPrivateKey(trimmed)) {
            return AddressValidationResult(
                isValid = false,
                normalizedAddress = "",
                message = "Security block: That looks like a seed phrase or private key. Stateris is watch-only — paste only a PUBLIC address."
            )
        }

        val detected = detectChains(trimmed)

        return when {
            chain.isEvm -> {
                if (!evmRegex.matches(trimmed)) {
                    AddressValidationResult(
                        false, trimmed,
                        "EVM addresses must start with 0x followed by 40 hex characters.",
                        detected
                    )
                } else {
                    AddressValidationResult(true, trimmed, null, detected)
                }
            }
            chain == Blockchain.BITCOIN -> {
                if (btcBech32Regex.matches(trimmed) && isSingleCaseBech32(trimmed)) {
                    AddressValidationResult(true, trimmed.lowercase(), null, detected)
                } else if (btcLegacyRegex.matches(trimmed) && verifyBase58CheckIfPossible(trimmed)) {
                    AddressValidationResult(true, trimmed, null, detected)
                } else {
                    AddressValidationResult(
                        false, trimmed,
                        "Invalid Bitcoin address. Supports bc1 (SegWit/Taproot), 1..., and 3...",
                        detected
                    )
                }
            }
            chain == Blockchain.LITECOIN -> {
                if (ltcBech32Regex.matches(trimmed) && isSingleCaseBech32(trimmed)) {
                    AddressValidationResult(true, trimmed.lowercase(), null, detected)
                } else if (ltcLegacyRegex.matches(trimmed) && verifyBase58CheckIfPossible(trimmed)) {
                    AddressValidationResult(true, trimmed, null, detected)
                } else {
                    AddressValidationResult(
                        false, trimmed,
                        "Invalid Litecoin address. Supports ltc1..., L..., M..., or 3...",
                        detected
                    )
                }
            }
            chain == Blockchain.SOLANA -> {
                if (isValidSolanaAddress(trimmed)) {
                    AddressValidationResult(true, trimmed, null, detected)
                } else {
                    AddressValidationResult(
                        false, trimmed,
                        "Invalid Solana address (expected 32-byte Base58 public key).",
                        detected
                    )
                }
            }
            chain == Blockchain.TRON -> {
                if (tronRegex.matches(trimmed) && verifyBase58CheckIfPossible(trimmed)) {
                    AddressValidationResult(true, trimmed, null, detected)
                } else {
                    AddressValidationResult(
                        false, trimmed,
                        "Invalid TRON address (starts with T, 34 Base58 characters).",
                        detected
                    )
                }
            }
            chain == Blockchain.XRP -> {
                if (xrpRegex.matches(trimmed)) {
                    AddressValidationResult(true, trimmed, null, detected)
                } else {
                    AddressValidationResult(
                        false, trimmed,
                        "Invalid XRP Ledger classic address (starts with r, 25–35 chars).",
                        detected
                    )
                }
            }
            chain == Blockchain.DOGECOIN -> {
                if (dogeRegex.matches(trimmed) && verifyBase58CheckIfPossible(trimmed)) {
                    AddressValidationResult(true, trimmed, null, detected)
                } else {
                    AddressValidationResult(
                        false, trimmed,
                        "Invalid Dogecoin address (starts with D, A, or 9).",
                        detected
                    )
                }
            }
            else -> AddressValidationResult(false, trimmed, "Unsupported chain.", detected)
        }
    }

    fun shortenAddress(address: String, prefixLen: Int = 6, suffixLen: Int = 4): String {
        val clean = address.trim()
        return if (clean.length <= prefixLen + suffixLen + 3) clean
        else "${clean.take(prefixLen)}…${clean.takeLast(suffixLen)}"
    }

    private fun isSingleCaseBech32(input: String): Boolean =
        input == input.lowercase() || input == input.uppercase()

    private fun isValidSolanaAddress(addr: String): Boolean =
        solanaRegex.matches(addr) && decodeBase58(addr)?.size == 32

    private fun verifyBase58CheckIfPossible(input: String): Boolean {
        val decoded = decodeBase58(input) ?: return false
        if (decoded.size < 5) return false
        val payload = decoded.copyOfRange(0, decoded.size - 4)
        val checksum = decoded.copyOfRange(decoded.size - 4, decoded.size)
        val sha = MessageDigest.getInstance("SHA-256")
        val hash = sha.digest(sha.digest(payload))
        return checksum.contentEquals(hash.copyOfRange(0, 4))
    }

    private const val BASE58_ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"

    private fun decodeBase58(input: String): ByteArray? {
        if (input.isEmpty()) return null
        val input58 = ByteArray(input.length)
        for (i in input.indices) {
            val idx = BASE58_ALPHABET.indexOf(input[i])
            if (idx < 0) return null
            input58[i] = idx.toByte()
        }
        var zeros = 0
        while (zeros < input58.size && input58[zeros].toInt() == 0) zeros++
        val decoded = ByteArray(input.length)
        var outputStart = decoded.size
        var inputStart = zeros
        while (inputStart < input58.size) {
            var remainder = 0
            for (i in inputStart until input58.size) {
                val digit = input58[i].toInt() and 0xFF
                val temp = remainder * 58 + digit
                input58[i] = (temp / 256).toByte()
                remainder = temp % 256
            }
            decoded[--outputStart] = remainder.toByte()
            if (input58[inputStart].toInt() == 0) inputStart++
        }
        while (outputStart < decoded.size && decoded[outputStart].toInt() == 0) outputStart++
        return decoded.copyOfRange(outputStart - zeros, decoded.size)
    }
}
