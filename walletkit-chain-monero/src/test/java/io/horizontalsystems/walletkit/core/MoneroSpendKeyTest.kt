package io.horizontalsystems.walletkit.core

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneroSpendKeyTest {

    // https://moneroexamples.github.io/spendkey/
    @Test
    fun toMnemonic_knownSpendKey() {
        val spendKey = "6ee02ef8647856f4080882a1ec4fabee19ec047ca24d3abb13c0ce589a46f702"
        val words = MoneroSpendKey.toMnemonic(spendKey)
        assertEquals(
            listOf(
                "vinegar", "talent", "sorry", "hybrid", "ultimate", "template",
                "nimbly", "jukebox", "axes", "inactive", "veered", "toenail",
                "pride", "plotting", "chrome", "victim", "agnostic", "science",
                "bailed", "paddles", "wounded", "peaches", "king", "laptop", "king"
            ),
            words
        )
    }
}
