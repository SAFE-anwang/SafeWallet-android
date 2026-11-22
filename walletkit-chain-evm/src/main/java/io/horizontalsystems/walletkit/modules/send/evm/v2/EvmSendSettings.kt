package io.horizontalsystems.walletkit.modules.send.evm.v2

import io.horizontalsystems.hodler.LockTimeInterval
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.Token
import io.horizontalsystems.marketkit.models.TokenType
import io.horizontalsystems.walletkit.core.chain.SendChainSettings

/**
 * Per-send Safe4 TimeLock choice from the send form / settings page.
 * Only native SAFE supports TimeLock; SRC20 tokens do not.
 * Days sent on-chain are [LockTimeInterval.value] * 30, matching safewallet3.
 */
data class EvmSendSettings(
    val lockTimeInterval: LockTimeInterval? = null,
) : SendChainSettings {

    /** On-chain lock days, or null when TimeLock is off. */
    fun lockTimeDays(): Int? = lockTimeInterval?.value()?.times(30)

    companion object {
        fun timeLockSupported(token: Token): Boolean =
            token.blockchainType == BlockchainType.SafeFour && token.type is TokenType.Native

        fun timeLockSupported(blockchainType: BlockchainType): Boolean =
            blockchainType == BlockchainType.SafeFour

        fun lockTimeIntervals(): List<LockTimeInterval?> =
            listOf(null) + LockTimeInterval.entries

        /** Minimum whole-coin amount required when TimeLock is enabled (safewallet3 rule). */
        fun lockAmountTooSmall(amount: java.math.BigDecimal?, settings: EvmSendSettings?): Boolean {
            if (settings?.lockTimeInterval == null) return false
            val whole = amount?.toInt() ?: 0
            return whole < 1
        }
    }
}
