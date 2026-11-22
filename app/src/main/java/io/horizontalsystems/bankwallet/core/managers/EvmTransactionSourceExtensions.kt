package io.horizontalsystems.walletkit.core.managers

import com.tencent.mmkv.MMKV
const val KEY_TRANSACTION_SOURCE = "KEY_TRANSACTION_SOURCE"

fun EvmSyncSourceManager.saveTransactionSourceForAllChains(useChainstack: Boolean) {
    MMKV.defaultMMKV()?.encode(KEY_TRANSACTION_SOURCE, if (useChainstack) 1 else 0)
}
