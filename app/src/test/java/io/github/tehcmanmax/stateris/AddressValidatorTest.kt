package io.github.tehcmanmax.stateris

import io.github.tehcmanmax.stateris.domain.engine.AddressValidator
import io.github.tehcmanmax.stateris.domain.model.Blockchain
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressValidatorTest {

    @Test
    fun `validates public addresses across major chains`() {
        assertTrue(AddressValidator.validate("0xd8dA6BF26964aF9D7eEd9e03E53415D37aA96045", Blockchain.ETHEREUM).isValid)
        assertTrue(AddressValidator.validate("0xd8dA6BF26964aF9D7eEd9e03E53415D37aA96045", Blockchain.BASE).isValid)
        assertTrue(AddressValidator.validate("1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa", Blockchain.BITCOIN).isValid)
        assertTrue(AddressValidator.validate("bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4", Blockchain.BITCOIN).isValid)
        assertTrue(AddressValidator.validate("ltc1q2n9x5q3g4h7k8j2m4p6r8t0v2w4x6y8z0a2c4e", Blockchain.LITECOIN).isValid)
        assertTrue(AddressValidator.validate("vines1vzrYbzLMRdu58ou5XTby4qAqVRLmqo36NKPTg", Blockchain.SOLANA).isValid)
        assertTrue(AddressValidator.validate("TR7NHqjeKQxGTCi8q8ZY4pL8otSzgjLj6t", Blockchain.TRON).isValid)
        assertTrue(AddressValidator.validate("rDsbeomae4FXwgQTJp9Rs64Qg9vDiTCdBv", Blockchain.XRP).isValid)
    }

    @Test
    fun `rejects invalid bitcoin checksum and malformed EVM address`() {
        assertFalse(AddressValidator.validate("1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNb", Blockchain.BITCOIN).isValid)
        assertFalse(AddressValidator.validate("0x12345", Blockchain.ETHEREUM).isValid)
    }

    @Test
    fun `blocks accidental seed phrases and private keys`() {
        val phrase12 = "abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon about"
        val hexPrivKey = "0x4c0883a69102937d6231471b5dbb6204fe5129617082792ae468d01a3f362318"
        val wif = "5HueCGU8rMjxEXxiPuD5BDku4MkFqeZyd4dZ1jvhTVqvbTLvyTJ"

        assertTrue(AddressValidator.looksLikeSeedPhraseOrPrivateKey(phrase12))
        assertTrue(AddressValidator.looksLikeSeedPhraseOrPrivateKey(hexPrivKey))
        assertTrue(AddressValidator.looksLikeSeedPhraseOrPrivateKey(wif))

        val res = AddressValidator.validate(phrase12, Blockchain.ETHEREUM)
        assertFalse(res.isValid)
        assertTrue(res.message!!.contains("watch-only", ignoreCase = true))
    }

    @Test
    fun `blocks extended private keys and solana json keypairs`() {
        val base58Body = "9s21ZrQH143K3QTDL4LXw2F7HEK3wJUD2nW2nRk4stbPy6cq3jPPqjiChkVvvNKmPGJxWUtg6LnF5kejMRNNU3TGtRBeJgk33yuGBxrMPHi"
        val prefixes = listOf("xprv", "yprv", "zprv", "tprv", "uprv", "vprv", "Ltpv", "Mtpv")
        prefixes.forEach { prefix ->
            val key = prefix + base58Body
            assertTrue("Expected $prefix key to be blocked", AddressValidator.looksLikeSeedPhraseOrPrivateKey(key))
            val res = AddressValidator.validate(key, Blockchain.BITCOIN)
            assertFalse(res.isValid)
            assertTrue(res.message!!.contains("watch-only", ignoreCase = true))
        }

        val solanaKeypair64 = (0 until 64).joinToString(prefix = "[", postfix = "]") { (it * 3 % 256).toString() }
        val solanaSeed32 = (0 until 32).joinToString(prefix = "[", postfix = "]") { (it * 7 % 256).toString() }
        assertTrue(AddressValidator.looksLikeSeedPhraseOrPrivateKey(solanaKeypair64))
        assertTrue(AddressValidator.looksLikeSeedPhraseOrPrivateKey(solanaSeed32))
        val solRes = AddressValidator.validate(solanaKeypair64, Blockchain.SOLANA)
        assertFalse(solRes.isValid)
        assertTrue(solRes.message!!.contains("watch-only", ignoreCase = true))

        // Out-of-range byte or wrong length is not treated as a Solana keypair
        val outOfRange = (0 until 64).joinToString(prefix = "[", postfix = "]") { if (it == 0) "256" else "1" }
        assertFalse(AddressValidator.looksLikeSeedPhraseOrPrivateKey(outOfRange))
        assertFalse(AddressValidator.looksLikeSeedPhraseOrPrivateKey("[1, 2, 3]"))

        // Valid watch-only addresses still pass
        assertFalse(AddressValidator.looksLikeSeedPhraseOrPrivateKey("bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4"))
        assertFalse(AddressValidator.looksLikeSeedPhraseOrPrivateKey("vines1vzrYbzLMRdu58ou5XTby4qAqVRLmqo36NKPTg"))
        assertTrue(AddressValidator.validate("bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4", Blockchain.BITCOIN).isValid)
        assertTrue(AddressValidator.validate("vines1vzrYbzLMRdu58ou5XTby4qAqVRLmqo36NKPTg", Blockchain.SOLANA).isValid)
    }

    @Test
    fun `auto detects chains from address prefix`() {
        assertTrue(Blockchain.ETHEREUM in AddressValidator.detectChains("0xd8dA6BF26964aF9D7eEd9e03E53415D37aA96045"))
        assertTrue(Blockchain.BITCOIN in AddressValidator.detectChains("bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4"))
        assertTrue(Blockchain.TRON in AddressValidator.detectChains("TR7NHqjeKQxGTCi8q8ZY4pL8otSzgjLj6t"))
        assertTrue(Blockchain.XRP in AddressValidator.detectChains("rDsbeomae4FXwgQTJp9Rs64Qg9vDiTCdBv"))
    }

    @Test
    fun `solana requires 32-byte base58 decoded length in validate and detectChains`() {
        // 25-byte addresses from other chains must not match Solana
        val nonSolana25Byte = listOf(
            "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa", // BTC
            "LKKHMBjCU89fyFNgSRprDoD8Jb25N8uWvd", // LTC
            "D5ERdEN1gsouFSs7zsq7VYJxyWP6dP28H1", // DOGE
            "TR7NHqjeKQxGTCi8q8ZY4pL8otSzgjLj6t", // TRON
            "rDsbeomae4FXwgQTJp9Rs64Qg9vDiTCdBv"  // XRP
        )
        for (addr in nonSolana25Byte) {
            assertFalse("Expected $addr not to be detected as Solana", Blockchain.SOLANA in AddressValidator.detectChains(addr))
            assertFalse("Expected $addr to fail Solana validation", AddressValidator.validate(addr, Blockchain.SOLANA).isValid)
        }

        // Valid 32-byte Solana addresses starting with '1' or '3' must be accepted and detected
        val solStartingWith1 = "1thX6LZfHDZZKUs92febYZhYRcXddmzfzF2NvTkPNE"
        val solStartingWith3 = "32886NrsNk8dpJvi8H24WPuRTqNji8gyWhEt8EEKNXCa"
        for (addr in listOf(solStartingWith1, solStartingWith3)) {
            assertTrue("Expected $addr to be detected as Solana", Blockchain.SOLANA in AddressValidator.detectChains(addr))
            assertTrue("Expected $addr to pass Solana validation", AddressValidator.validate(addr, Blockchain.SOLANA).isValid)
        }
    }

    @Test
    fun `verifies base58check checksum for litecoin legacy, tron, and dogecoin`() {
        val validLtc = "LKKHMBjCU89fyFNgSRprDoD8Jb25N8uWvd"
        val badLtc = "LKKHMBjCU89fyFNgSRprDoD8Jb25N8uWve"
        assertTrue(AddressValidator.validate(validLtc, Blockchain.LITECOIN).isValid)
        assertFalse(AddressValidator.validate(badLtc, Blockchain.LITECOIN).isValid)

        val validTron = "TR7NHqjeKQxGTCi8q8ZY4pL8otSzgjLj6t"
        val badTron = "TR7NHqjeKQxGTCi8q8ZY4pL8otSzgjLj6u"
        assertTrue(AddressValidator.validate(validTron, Blockchain.TRON).isValid)
        assertFalse(AddressValidator.validate(badTron, Blockchain.TRON).isValid)

        val validDoge = "D5ERdEN1gsouFSs7zsq7VYJxyWP6dP28H1"
        val badDoge = "D5ERdEN1gsouFSs7zsq7VYJxyWP6dP28H2"
        assertTrue(AddressValidator.validate(validDoge, Blockchain.DOGECOIN).isValid)
        assertFalse(AddressValidator.validate(badDoge, Blockchain.DOGECOIN).isValid)
    }

    @Test
    fun `rejects mixed-case bech32 addresses for bitcoin and litecoin`() {
        val upperBtc = "BC1QW508D6QEJXTDG4Y5R3ZARVARY0C5XW7KV8F3T4"
        val mixedBtc = "Bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4"
        assertTrue(AddressValidator.validate(upperBtc, Blockchain.BITCOIN).isValid)
        assertFalse(AddressValidator.validate(mixedBtc, Blockchain.BITCOIN).isValid)
        assertFalse(Blockchain.BITCOIN in AddressValidator.detectChains(mixedBtc))

        val upperLtc = "LTC1Q2N9X5Q3G4H7K8J2M4P6R8T0V2W4X6Y8Z0A2C4E"
        val mixedLtc = "ltc1Q2n9x5q3g4h7k8j2m4p6r8t0v2w4x6y8z0a2c4e"
        assertTrue(AddressValidator.validate(upperLtc, Blockchain.LITECOIN).isValid)
        assertFalse(AddressValidator.validate(mixedLtc, Blockchain.LITECOIN).isValid)
        assertFalse(Blockchain.LITECOIN in AddressValidator.detectChains(mixedLtc))
    }
}
