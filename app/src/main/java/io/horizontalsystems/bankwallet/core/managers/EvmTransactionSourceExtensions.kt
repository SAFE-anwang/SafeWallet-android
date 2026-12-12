package io.horizontalsystems.walletkit.core.managers

import android.util.Log
import com.tencent.mmkv.MMKV
import io.horizontalsystems.marketkit.models.BlockchainType

const val KEY_TRANSACTION_SOURCE = "KEY_TRANSACTION_SOURCE"
/** safewallet3 MMKV key — still read for upgrade continuity. */
const val KEY_TRANSACTION_SOURCE_LEGACY = "evm_transaction_source"

const val ID_ETHERSCAN = 0
const val ID_CHAINSTACK = 1

private val switchableChains = listOf(
    BlockchainType.Ethereum,
    BlockchainType.BinanceSmartChain,
    BlockchainType.Polygon,
    BlockchainType.Avalanche,
    BlockchainType.Optimism,
    BlockchainType.ArbitrumOne,
    BlockchainType.Base,
    BlockchainType.Gnosis,
    BlockchainType.Fantom,
    BlockchainType.ZkSync,
)

fun loadEvmTransactionSourcePreferenceFromStorage() {
    try {
        val mmkv = MMKV.defaultMMKV() ?: return
        // Unset → paid Chainstack (same default as EvmSyncSourceManager for these EVM chains).
        val stored = mmkv.decodeInt(KEY_TRANSACTION_SOURCE, -1).let { v ->
            if (v >= 0) v else mmkv.decodeInt(KEY_TRANSACTION_SOURCE_LEGACY, ID_CHAINSTACK)
        }
        EvmTransactionSourcePreference.useChainstack = stored == ID_CHAINSTACK
    } catch (_: Throwable) {
        EvmTransactionSourcePreference.useChainstack = true
    }
}

/**
 * Persist global Etherscan/Chainstack choice and restart EVM kits so history re-syncs.
 */
fun EvmSyncSourceManager.saveTransactionSourceForAllChains(useChainstack: Boolean) {
    EvmTransactionSourcePreference.useChainstack = useChainstack
    try {
        val value = if (useChainstack) ID_CHAINSTACK else ID_ETHERSCAN
        MMKV.defaultMMKV()?.encode(KEY_TRANSACTION_SOURCE, value)
        MMKV.defaultMMKV()?.encode(KEY_TRANSACTION_SOURCE_LEGACY, value)
    } catch (e: Throwable) {
        Log.e("EvmTxSource", "saveTransactionSource: failed to persist switch: $e")
    }

    switchableChains.forEach { blockchainType ->
        try {
            if (useChainstack && chainstackTransactionSource(blockchainType) == null) {
                Log.w("EvmTxSource", "skip $blockchainType: chainstack source unavailable")
                return@forEach
            }
            resync(blockchainType)
        } catch (e: Throwable) {
            Log.e("EvmTxSource", "switch transaction source failed for $blockchainType: $e")
        }
    }
}