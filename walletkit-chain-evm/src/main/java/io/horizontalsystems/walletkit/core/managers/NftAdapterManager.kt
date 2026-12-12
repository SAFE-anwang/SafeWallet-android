package io.horizontalsystems.walletkit.core.managers

import io.horizontalsystems.walletkit.core.adapters.nft.EvmNftAdapter
import io.horizontalsystems.walletkit.core.adapters.nft.INftAdapter
import io.horizontalsystems.walletkit.core.supportedNftTypes
import io.horizontalsystems.walletkit.core.supports
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.entities.nft.NftKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * @param customAdapterFactory 可选：为特定链创建专用 NFT 适配器（如 SAFE4 SRC721）。
 * 返回非 null 时跳过 nftKit / [supportedNftTypes] 通用路径。
 */
class NftAdapterManager(
    private val walletManager: WalletManager,
    private val evmBlockchainManager: EvmBlockchainManager,
    private val customAdapterFactory: ((NftKey) -> INftAdapter?)? = null,
) {
    private val _adaptersUpdatedFlow = MutableStateFlow<Map<NftKey, INftAdapter>>(mapOf())
    private var adaptersMap = ConcurrentHashMap<NftKey, INftAdapter>()
    private val coroutineScope = CoroutineScope(Dispatchers.IO)

    val adaptersUpdatedFlow = _adaptersUpdatedFlow.asStateFlow()

    init {
        coroutineScope.launch {
            // SharedFlow 无 replay：Manager 若在钱包列表已发出后才创建，会漏掉首包，
            // 因此先用当前 activeWallets 初始化一次。
            initAdapters(walletManager.activeWallets)
            walletManager.activeWalletsUpdatedFlow.collect {
                initAdapters(it)
            }
        }
    }

    fun adapter(nftKey: NftKey): INftAdapter? {
        return adaptersMap[nftKey]
    }

    fun refresh() {
        coroutineScope.launch {
            adaptersMap.values.forEach { it.sync() }
        }
    }

    @Synchronized
    private fun initAdapters(wallets: List<Wallet>) {
        val currentAdapters = adaptersMap.toMutableMap()
        adaptersMap.clear()

        val nftKeys = wallets.map { NftKey(it.account, it.token.blockchainType) }.distinct()

        for (nftKey in nftKeys) {
            val existing = currentAdapters.remove(nftKey)
            if (existing != null) {
                adaptersMap[nftKey] = existing
                continue
            }

            // 专用适配器（SAFE4 等）：不依赖 nftKit
            val custom = customAdapterFactory?.invoke(nftKey)
            if (custom != null) {
                adaptersMap[nftKey] = custom
                custom.sync()
                continue
            }

            if (nftKey.blockchainType.supportedNftTypes.isEmpty()) continue

            // Monero / Tron / etc. accounts must not reach EvmKitManager.
            if (!nftKey.blockchainType.supports(nftKey.account.type)) continue

            if (evmBlockchainManager.getBlockchain(nftKey.blockchainType) != null) {
                val evmKitManager = EvmKitManagerRegistry.getEvmKitManager(nftKey.blockchainType)
                val evmKitWrapper = evmKitManager.getEvmKitWrapper(nftKey.account, nftKey.blockchainType)

                val nftKit = evmKitWrapper.nftKit
                if (nftKit != null) {
                    adaptersMap[nftKey] = EvmNftAdapter(
                        nftKey.blockchainType,
                        nftKit,
                        evmKitWrapper.evmKit.receiveAddress
                    )
                } else {
                    evmKitManager.unlink(nftKey.account)
                }
            }
        }

        currentAdapters.forEach { (nftKey, _) ->
            EvmKitManagerRegistry.getEvmKitManager(nftKey.blockchainType).unlink(nftKey.account)
        }

        _adaptersUpdatedFlow.update { adaptersMap.toMap() }
    }
}
