package io.horizontalsystems.walletkit.core.managers

import android.net.Uri

import io.horizontalsystems.ethereumkit.models.RpcSource
import io.horizontalsystems.ethereumkit.models.TransactionSource
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.providers.AppConfigProvider
import io.horizontalsystems.walletkit.core.providers.IAppConfigProvider
import io.horizontalsystems.walletkit.core.storage.BlockchainSettingsStorage
import io.horizontalsystems.walletkit.core.storage.EvmSyncSourceStorage
import io.horizontalsystems.walletkit.entities.EvmSyncSource
import io.horizontalsystems.walletkit.entities.EvmSyncSourceRecord
import io.horizontalsystems.marketkit.models.BlockchainType
import io.reactivex.Observable
import io.reactivex.subjects.PublishSubject
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.net.URI

class EvmSyncSourceManager(
    private val appConfigProvider: IAppConfigProvider,
    private val blockchainSettingsStorage: BlockchainSettingsStorage,
    private val evmSyncSourceStorage: EvmSyncSourceStorage,
) {

    private val syncSourceSubject = PublishSubject.create<BlockchainType>()

    private val _syncSourcesUpdatedFlow =
        MutableSharedFlow<BlockchainType>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val syncSourcesUpdatedFlow = _syncSourcesUpdatedFlow.asSharedFlow()

    private fun defaultTransactionSource(blockchainType: BlockchainType): TransactionSource {
        return when (blockchainType) {
            BlockchainType.Ethereum -> TransactionSource.ethereum(listOf(appConfigProvider.etherscanApiKey))
            BlockchainType.BinanceSmartChain -> TransactionSource.binance(listOf(appConfigProvider.bscscanApiKey))
            BlockchainType.Avalanche -> TransactionSource.avalanche(listOf(appConfigProvider.bscscanApiKey))
            BlockchainType.Optimism -> TransactionSource.optimism(listOf(appConfigProvider.bscscanApiKey))
            BlockchainType.Base -> TransactionSource.base(listOf(appConfigProvider.bscscanApiKey))
            BlockchainType.Polygon-> TransactionSource.polygon(listOf(appConfigProvider.polygonscanApiKey))
            BlockchainType.ArbitrumOne -> TransactionSource.arbitrumOne(listOf(appConfigProvider.arbiscanApiKey))
            BlockchainType.Gnosis -> TransactionSource.gnosis(listOf(appConfigProvider.gnosisscanApiKey))
            BlockchainType.Fantom -> TransactionSource.fantom(listOf(appConfigProvider.ftmscanApiKey))
            BlockchainType.ZkSync -> TransactionSource.zkSync(appConfigProvider.otherScanApiKey)
            BlockchainType.Tron -> TransactionSource.ethereum(emptyList()) // unused for Tron; TronKitManager handles its own TransactionSource
            BlockchainType.SafeFour -> TransactionSource.safeFourscan(appConfigProvider.bscscanApiKey)
            else -> throw Exception("Non-supported EVM blockchain")
        }
    }

    val syncSourceObservable: Observable<BlockchainType>
        get() = syncSourceSubject

    fun defaultSyncSources(blockchainType: BlockchainType): List<EvmSyncSource> {
        return when (blockchainType) {
            BlockchainType.Ethereum -> listOf(
                evmSyncSource(
                    blockchainType,
                    "BlocksDecoded",
                    listOf(URI(appConfigProvider.blocksDecodedEthereumRpc))
                ),
                /*evmSyncSource(
                    blockchainType,
                    "LlamaNodes",
<<<<<<< HEAD:app/src/main/java/io/horizontalsystems/bankwallet/core/managers/EvmSyncSourceManager.kt
                    RpcSource.Http(listOf(URI("https://eth.llamarpc.com")), null),
                    defaultTransactionSource(blockchainType)
                )*/
=======
                    listOf(URI("https://eth.llamarpc.com"))
                )
>>>>>>> upstream/master:walletkit/src/main/java/io/horizontalsystems/walletkit/core/managers/EvmSyncSourceManager.kt
            )

            BlockchainType.BinanceSmartChain -> listOf(
                /*evmSyncSource(
                    blockchainType,
                    "Binance",
<<<<<<< HEAD:app/src/main/java/io/horizontalsystems/bankwallet/core/managers/EvmSyncSourceManager.kt
                    RpcSource.binanceSmartChainHttp(),
                    defaultTransactionSource(blockchainType)
                ),*/
                /*evmSyncSource(
=======
                    listOf(URI("https://bsc-dataseed.binance.org/"), URI("https://bsc-dataseed1.defibit.io/"), URI("https://bsc-dataseed1.ninicoin.io/"), URI("https://bsc-dataseed2.defibit.io/"), URI("https://bsc-dataseed3.defibit.io/"), URI("https://bsc-dataseed4.defibit.io/"), URI("https://bsc-dataseed2.ninicoin.io/"), URI("https://bsc-dataseed3.ninicoin.io/"), URI("https://bsc-dataseed4.ninicoin.io/"), URI("https://bsc-dataseed1.binance.org/"), URI("https://bsc-dataseed2.binance.org/"), URI("https://bsc-dataseed3.binance.org/"), URI("https://bsc-dataseed4.binance.org/"))
                ),
                evmSyncSource(
>>>>>>> upstream/master:walletkit/src/main/java/io/horizontalsystems/walletkit/core/managers/EvmSyncSourceManager.kt
                    blockchainType,
                    "BlockRazor",
                    listOf(URI("https://unstoppable.bsc.blockrazor.xyz"))
                ),
                evmSyncSource(
                    blockchainType,
                    "48club",
<<<<<<< HEAD:app/src/main/java/io/horizontalsystems/bankwallet/core/managers/EvmSyncSourceManager.kt
                    RpcSource.Http(listOf(URI("https://unstoppable.rpc.48.club")), null),
                    defaultTransactionSource(blockchainType)
                ),*/
=======
                    listOf(URI("https://unstoppable.rpc.48.club"))
                ),
>>>>>>> upstream/master:walletkit/src/main/java/io/horizontalsystems/walletkit/core/managers/EvmSyncSourceManager.kt
                evmSyncSource(
                    blockchainType,
                    "BSC RPC",
                    listOf(URI("https://bscrpc.com"))
                ),
                evmSyncSource(
                        BlockchainType.BinanceSmartChain,
                        "p2pify",
                        RpcSource.p2pifyRpcHttp(),
                        defaultTransactionSource(BlockchainType.BinanceSmartChain)
                )/*,
                evmSyncSource(
                    blockchainType,
                    "Omnia",
<<<<<<< HEAD:app/src/main/java/io/horizontalsystems/bankwallet/core/managers/EvmSyncSourceManager.kt
                    RpcSource.Http(listOf(URI("https://endpoints.omniatech.io/v1/bsc/mainnet/public")), null),
                    defaultTransactionSource(blockchainType)
                )*/
=======
                    listOf(URI("https://endpoints.omniatech.io/v1/bsc/mainnet/public"))
                )
>>>>>>> upstream/master:walletkit/src/main/java/io/horizontalsystems/walletkit/core/managers/EvmSyncSourceManager.kt
            )

            BlockchainType.Polygon -> listOf(
                evmSyncSource(
                    blockchainType,
                    "Polygon RPC",
                    listOf(URI("https://polygon.drpc.org"), URI("https://1rpc.io/matic"))
                ),
                evmSyncSource(
                    blockchainType,
                    "LlamaNodes",
                    listOf(URI("https://polygon.llamarpc.com"))
                )
            )

            BlockchainType.Avalanche -> listOf(
                evmSyncSource(
                    blockchainType,
                    "Avax Network",
                    listOf(URI("https://api.avax.network/ext/bc/C/rpc"))
                ),
                evmSyncSource(
                    blockchainType,
                    "PublicNode",
                    listOf(URI("https://avalanche-evm.publicnode.com"))
                )
            )

            BlockchainType.Optimism -> listOf(
                evmSyncSource(
                    blockchainType,
                    "Optimism",
                    listOf(URI("https://mainnet.optimism.io"))
                ),
                evmSyncSource(
                    blockchainType,
                    "Omnia",
                    listOf(URI("https://endpoints.omniatech.io/v1/op/mainnet/public"))
                )
            )

            BlockchainType.Base -> listOf(
                evmSyncSource(
                    blockchainType,
                    "PublicNode",
                    listOf(URI("https://base-rpc.publicnode.com"))
                ),
                evmSyncSource(
                    blockchainType,
                    "dRPC",
                    listOf(URI("https://base.drpc.org"))
                ),
                evmSyncSource(
                    blockchainType,
                    "Base",
                    listOf(URI("https://mainnet.base.org"))
                ),
            )

            BlockchainType.ZkSync -> listOf(
                evmSyncSource(
                    blockchainType,
                    "ZKsync",
                    listOf(URI("https://mainnet.era.zksync.io"))
                )
            )

            BlockchainType.ArbitrumOne -> listOf(
                evmSyncSource(
                    blockchainType,
                    "Arbitrum",
                    listOf(URI("https://arb1.arbitrum.io/rpc"))
                ),
                evmSyncSource(
                    blockchainType,
                    "Omnia",
                    listOf(URI("https://endpoints.omniatech.io/v1/arbitrum/one/public"))
                )
            )

            BlockchainType.Gnosis -> listOf(
                evmSyncSource(
                    blockchainType,
                    "Gnosis Chain",
                    listOf(URI("https://rpc.gnosischain.com"))
                ),
                evmSyncSource(
                    blockchainType,
                    "Ankr",
                    listOf(URI("https://rpc.ankr.com/gnosis"))
                )
            )

            BlockchainType.Fantom -> listOf(
                evmSyncSource(
                    blockchainType,
                    "Fantom Chain",
                    listOf(URI("https://rpc.fantom.network"))
                ),
                evmSyncSource(
                    blockchainType,
                    "Fantom Chain (Mirror)",
                    listOf(URI("https://rpcapi.fantom.network/"))
                ),
                evmSyncSource(
                    blockchainType,
                    "Ankr",
                    listOf(URI("https://rpc.ankr.com/fantom"))
                )
            )

            BlockchainType.Tron -> listOf(
                evmSyncSource(
                    blockchainType,
                    "TronGrid",
                    listOf(URI("https://api.trongrid.io/"))
                ),
                evmSyncSource(
                    blockchainType,
                    "Pocket Network",
                    listOf(URI("https://tron.api.pocket.network"))
                )
            )

            BlockchainType.SafeFour -> listOf(
                    evmSyncSource(
                            blockchainType,
                            "SAFE4",
                            RpcSource.safeFourHttp(App.localStorage.isSafe4TestNet),
                            defaultTransactionSource(blockchainType)
                    )
            )

            else -> listOf()
        }
    }

    fun customSyncSources(blockchainType: BlockchainType): List<EvmSyncSource> {
        val records = evmSyncSourceStorage.evmSyncSources(blockchainType)
        return try {
            records.mapNotNull { record ->
                val uri = Uri.parse(record.url)
                val isWebSocket = when (uri.scheme) {
                    "http",
                    "https" -> false

                    "ws",
                    "wss" -> true

                    else -> return@mapNotNull null
                }
                EvmSyncSource(
                    id = blockchainType.uid + "|" + record.url,
                    name = uri.host ?: "",
                    uris = listOf(URI(record.url)),
                    isWebSocket = isWebSocket,
                    auth = record.auth,
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun evmSyncSource(
        blockchainType: BlockchainType,
        name: String,
        uris: List<URI>,
    ) =
        EvmSyncSource(
            id = "${blockchainType.uid}|${name}|${uris.joinToString(separator = ",") { it.toString() }}",
            name = name,
            uris = uris,
        )

    fun allSyncSources(blockchainType: BlockchainType): List<EvmSyncSource> =
        defaultSyncSources(blockchainType) + customSyncSources(blockchainType)

    fun getSyncSource(blockchainType: BlockchainType): EvmSyncSource {
        val syncSources = allSyncSources(blockchainType)

        val syncSourceUrl = blockchainSettingsStorage.evmSyncSourceUrl(blockchainType)
        val syncSource = syncSources.firstOrNull { it.uri.toString() == syncSourceUrl }

        return syncSource ?: syncSources[0]
    }

    fun getHttpSyncSource(blockchainType: BlockchainType): EvmSyncSource? {
        val syncSources = allSyncSources(blockchainType)
        blockchainSettingsStorage.evmSyncSourceUrl(blockchainType)?.let { url ->
            syncSources.firstOrNull { it.uri.toString() == url && it.isHttp }?.let { syncSource ->
                return syncSource
            }
        }

        return syncSources.firstOrNull { it.isHttp }
    }

    fun save(syncSource: EvmSyncSource, blockchainType: BlockchainType) {
        blockchainSettingsStorage.save(syncSource.uri.toString(), blockchainType)
        syncSourceSubject.onNext(blockchainType)
    }

    fun saveSyncSource(blockchainType: BlockchainType, url: String, auth: String?) {
        val record = EvmSyncSourceRecord(
            blockchainTypeUid = blockchainType.uid,
            url = url,
            auth = auth
        )

        evmSyncSourceStorage.save(record)

        customSyncSources(blockchainType).firstOrNull { it.uri.toString() == url }?.let {
            save(it, blockchainType)
        }

        _syncSourcesUpdatedFlow.tryEmit(blockchainType)
    }

    fun delete(syncSource: EvmSyncSource, blockchainType: BlockchainType) {
        val isCurrent = getSyncSource(blockchainType) == syncSource

        evmSyncSourceStorage.delete(blockchainType.uid, syncSource.uri.toString())

        if (isCurrent) {
            syncSourceSubject.onNext(blockchainType)
        }

        _syncSourcesUpdatedFlow.tryEmit(blockchainType)
    }

    fun resync(blockchainType: BlockchainType) {
        syncSourceSubject.onNext(blockchainType)
    }

}
