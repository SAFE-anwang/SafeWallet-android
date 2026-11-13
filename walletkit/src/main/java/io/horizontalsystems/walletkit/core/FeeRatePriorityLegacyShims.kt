package io.horizontalsystems.walletkit.core

val FeeRatePriority.Custom.value: Long
    get() = feeRate.toLong()

val FeeRatePriority.Custom.range: LongRange
    get() = feeRate.toLong()..feeRate.toLong()