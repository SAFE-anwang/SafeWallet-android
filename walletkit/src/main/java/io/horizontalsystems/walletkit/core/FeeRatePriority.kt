package io.horizontalsystems.walletkit.core

sealed class FeeRatePriority {
    data object LOW : FeeRatePriority()
    data object RECOMMENDED : FeeRatePriority()
    data object HIGH : FeeRatePriority()
    data class Custom(val feeRate: Int) : FeeRatePriority()
}
