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
    fun `auto detects chains from address prefix`() {
        assertTrue(Blockchain.ETHEREUM in AddressValidator.detectChains("0xd8dA6BF26964aF9D7eEd9e03E53415D37aA96045"))
        assertTrue(Blockchain.BITCOIN in AddressValidator.detectChains("bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4"))
        assertTrue(Blockchain.TRON in AddressValidator.detectChains("TR7NHqjeKQxGTCi8q8ZY4pL8otSzgjLj6t"))
        assertTrue(Blockchain.XRP in AddressValidator.detectChains("rDsbeomae4FXwgQTJp9Rs64Qg9vDiTCdBv"))
    }
}
