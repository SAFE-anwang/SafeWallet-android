package io.horizontalsystems.walletkit.core

import io.horizontalsystems.monerokit.MoneroMnemonic
import io.horizontalsystems.monerokit.model.WalletManager

/**
 * In-memory bridge from a 32-byte Monero private spend key (hex) to the classic 25-word
 * Electrum-style mnemonic that monero-kit's [Seed.Electrum] expects. Account storage keeps
 * the raw spend key ([AccountType.MoneroPrivateKey]); this encoding is not persisted.
 */
object MoneroSpendKey {

    private const val RADIX = 1626

    fun toMnemonic(spendKeyHex: String): List<String> {
        val hex = spendKeyHex.trim().removePrefix("0x").removePrefix("0X")
        val bytes = hex.hexToByteArray()
        require(bytes.size == 32) { "Monero spend key must be 32 bytes" }

        val wordList = MoneroMnemonic.wordList
        val dataWords = ArrayList<String>(24)
        var offset = 0
        while (offset < 32) {
            // wallet2 encodes each 4-byte little-endian chunk as three base-1626 words
            val value = (bytes[offset].toLong() and 0xff) or
                ((bytes[offset + 1].toLong() and 0xff) shl 8) or
                ((bytes[offset + 2].toLong() and 0xff) shl 16) or
                ((bytes[offset + 3].toLong() and 0xff) shl 24)
            val w1 = (value % RADIX).toInt()
            val w2 = (((value / RADIX) + w1) % RADIX).toInt()
            val w3 = ((((value / RADIX) / RADIX) + w2) % RADIX).toInt()
            dataWords.add(wordList[w1])
            dataWords.add(wordList[w2])
            dataWords.add(wordList[w3])
            offset += 4
        }

        return dataWords + MoneroMnemonic.checksumWord(dataWords)
    }

    /**
     * Returns a 25-word mnemonic when [spendKeyHex] round-trips through wallet2 key derivation.
     */
    fun mnemonicIfValid(spendKeyHex: String): List<String>? = try {
        val words = toMnemonic(spendKeyHex)
        MoneroMnemonic.validateChecksum(words)
        val recovered = WalletManager.getPrivateSpendKey(words.joinToString(" "), "")
        if (recovered.equals(spendKeyHex.trim().removePrefix("0x").removePrefix("0X"), ignoreCase = true)) {
            words
        } else {
            null
        }
    } catch (_: Throwable) {
        null
    }
}