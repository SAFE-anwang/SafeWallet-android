package io.horizontalsystems.walletkit.core.managers

import android.net.Uri
import io.horizontalsystems.ethereumkit.models.RpcSource
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.providers.IAppConfigProvider
import io.horizontalsystems.walletkit.core.storage.BlockchainSettingsStorage
import io.horizontalsystems.walletkit.core.storage.EvmSyncSourceStorage
import io.horizontalsystems.walletkit.entities.EvmSyncSource
import io.horizontalsystems.walletkit.entities.EvmSyncSourceRecord
import io.horizontalsystems.marketkit.models.BlockchainType
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.net.URI

class EvmSyncSourceManager(
    private val appConfigProvider: IAppConfigProvider,
    private val blockchainSettingsStorage: BlockchainSettingsStorage,
    private val evmSyncSourceStorage: EvmSyncSourceStorage,
) {

    // Each event names a different blockchain whose kit must restart, so a deep
    // buffer instead of conflation: dropping an event would skip that restart.
    // 64 matches the Channel.BUFFERED capacity the replaced Rx asFlow() bridge
    // used, so only the overflow behavior changed (drop oldest vs block, which
    // could ANR). tryEmit stays non-blocking; sources change one at a time in
    // practice, so overflow is unreachable.
    private val _syncSourceFlow = MutableSharedFlow<BlockchainType>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val syncSourceFlow = _syncSourceFlow.asSharedFlow()

    private val _syncSourcesUpdatedFlow =
        MutableSharedFlow<BlockchainType>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val syncSourcesUpdatedFlow = _syncSourcesUpdatedFlow.asSharedFlow()

    fun defaultSyncSources(blockchainType: BlockchainType): List<EvmSyncSource> {
        return when (blockchainType) {
            BlockchainType.Ethereum -> listOf(
                evmSyncSource(
                    blockchainType,
                    "Chainstack",
                    listOf(URI(appConfigProvider.blocksDecodedEthereumRpc))
                ),
                evmSyncSource(
                    blockchainType,
                    "LlamaNodes",
                    listOf(URI("https://eth.llamarpc.com"))
                )
            )

            // Paid Chainstack first (remote ApiKeyUtil cache, else built-in auth URL) —
            // matches Ethereum. Public nodes remain as fallbacks.
            BlockchainType.BinanceSmartChain -> listOf(
                evmSyncSource(
                    blockchainType,
                    "Chainstack",
                    listOf(RpcSource.bscRpcHttp().uris.first())
                ),
                evmSyncSource(
                    blockchainType,
                    "Binance",
                    listOf(URI("https://bsc-dataseed.binance.org/"), URI("https://bsc-dataseed1.defibit.io/"), URI("https://bsc-dataseed1.ninicoin.io/"), URI("https://bsc-dataseed2.defibit.io/"), URI("https://bsc-dataseed3.defibit.io/"), URI("https://bsc-dataseed4.defibit.io/"), URI("https://bsc-dataseed2.ninicoin.io/"), URI("https://bsc-dataseed3.ninicoin.io/"), URI("https://bsc-dataseed4.ninicoin.io/"), URI("https://bsc-dataseed1.binance.org/"), URI("https://bsc-dataseed2.binance.org/"), URI("https://bsc-dataseed3.binance.org/"), URI("https://bsc-dataseed4.binance.org/"))
                ),
                /*evmSyncSource(
                    blockchainType,
                    "BlockRazor",
                    listOf(URI("https://unstoppable.bsc.blockrazor.xyz"))
                ),*/
                evmSyncSource(
                    blockchainType,
                    "48club",
                    listOf(URI("https://unstoppable.rpc.48.club"))
                ),
                evmSyncSource(
                    blockchainType,
                    "BSC RPC",
                    listOf(URI("https://bscrpc.com"))
                ),
                evmSyncSource(
                    blockchainType,
                    "Omnia",
                    listOf(URI("https://endpoints.omniatech.io/v1/bsc/mainnet/public"))
                )
            )

            BlockchainType.Polygon -> listOf(
                evmSyncSource(
                    blockchainType,
                    "Chainstack",
                    listOf(RpcSource.polygonRpcHttp().uris.first())
                ),
                evmSyncSource(
                    blockchainType,
                    "Polygon RPC",
                    listOf(URI("https://polygon.drpc.org"), URI("https://1rpc.io/matic"))
                ),
                evmSyncSource(
                    blockchainType,
                    "PublicNode",
                    listOf(URI("https://polygon-bor-rpc.publicnode.com"))
                )
            )

            BlockchainType.Avalanche -> listOf(
                evmSyncSource(
                    blockchainType,
                    "Chainstack",
                    listOf(RpcSource.avaxNetworkHttp().uris.first())
                ),
                evmSyncSource(
                    blockchainType,
                    "Avax Network",
                    listOf(URI("https://api.avax.network/ext/bc/C/rpc"))
                ),
                evmSyncSource(
                    blockchainType,
                    "PublicNode",
                    listOf(URI("https://avalanche-c-chain-rpc.publicnode.com"))
                )
            )

            BlockchainType.Optimism -> listOf(
                evmSyncSource(
                    blockchainType,
                    "Chainstack",
                    listOf(RpcSource.optimismRpcHttp().uris.first())
                ),
                evmSyncSource(
                    blockchainType,
                    "Optimism",
                    listOf(URI("https://mainnet.optimism.io"))
                ),
                evmSyncSource(
                    blockchainType,
                    "PublicNode",
                    listOf(URI("https://optimism-rpc.publicnode.com"))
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
                ),
                evmSyncSource(
                    blockchainType,
                    "dRPC",
                    listOf(URI("https://zksync.drpc.org"))
                )
            )

            // Public RPC first: Alchemy-only default leaves an empty URI list when the
            // Alchemy key is blank and breaks kit creation / balance sync.
            BlockchainType.RobinhoodChain -> buildList {
                add(
                    evmSyncSource(
                        blockchainType,
                        "Robinhood Chain",
                        listOf(URI("https://rpc.mainnet.chain.robinhood.com"))
                    )
                )
                val alchemyUris = appConfigProvider.alchemyApiKey
                    .filter { it.isNotBlank() }
                    .map { URI("https://robinhood-mainnet.g.alchemy.com/v2/$it") }
                if (alchemyUris.isNotEmpty()) {
                    add(
                        evmSyncSource(
                            blockchainType,
                            "Alchemy",
                            alchemyUris,
                            displayUrl = "https://robinhood-mainnet.g.alchemy.com"
                        )
                    )
                }
            }

            // The official rpc.mainnet.arc.io (and its QuickNode mirror) sit behind Cloudflare
            // geo-blocking, so keyless providers reachable everywhere come first.
            BlockchainType.Arc -> buildList {
                add(
                    evmSyncSource(
                        blockchainType,
                        "PublicNode",
                        listOf(URI("https://arc-rpc.publicnode.com"))
                    )
                )
                add(
                    evmSyncSource(
                        blockchainType,
                        "dRPC",
                        listOf(URI("https://arc.drpc.org"), URI("https://rpc.drpc.mainnet.arc.io"))
                    )
                )
                add(
                    evmSyncSource(
                        blockchainType,
                        "Blockdaemon",
                        listOf(URI("https://rpc.blockdaemon.mainnet.arc.io"))
                    )
                )
                val alchemyUris = appConfigProvider.alchemyApiKey
                    .filter { it.isNotBlank() }
                    .map { URI("https://arc-mainnet.g.alchemy.com/v2/$it") }
                if (alchemyUris.isNotEmpty()) {
                    add(
                        evmSyncSource(
                            blockchainType,
                            "Alchemy",
                            alchemyUris,
                            displayUrl = "https://arc-mainnet.g.alchemy.com"
                        )
                    )
                }
                add(
                    evmSyncSource(
                        blockchainType,
                        "Arc",
                        listOf(URI("https://rpc.mainnet.arc.io"))
                    )
                )
            }

            BlockchainType.ArbitrumOne -> listOf(
                evmSyncSource(
                    blockchainType,
                    "Chainstack",
                    listOf(RpcSource.arbitrumOneRpcHttp().uris.first())
                ),
                evmSyncSource(
                    blockchainType,
                    "Arbitrum",
                    listOf(URI("https://arb1.arbitrum.io/rpc"))
                ),
                evmSyncSource(
                    blockchainType,
                    "PublicNode",
                    listOf(URI("https://arbitrum-one-rpc.publicnode.com"))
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
                    "dRPC",
                    listOf(URI("https://gnosis.drpc.org"))
                )
            )

            BlockchainType.Fantom -> listOf(
                evmSyncSource(
                    blockchainType,
                    "Chainstack",
                    listOf(RpcSource.fantomRpcHttp().uris.first())
                ),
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
                    "dRPC",
                    listOf(URI("https://fantom.drpc.org"))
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

            BlockchainType.SafeFour -> {
                val rpcUrl = if (App.localStorage.isSafe4TestNet) {
                    "https://safe4testnet.anwang.com/rpc"
                } else {
                    "https://safe4.anwang.com/rpc"
                }
                listOf(
                    evmSyncSource(
                        blockchainType,
                        "SAFE",
                        listOf(URI(rpcUrl))
                    )
                )
            }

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
        displayUrl: String? = null,
    ) =
        EvmSyncSource(
            id = "${blockchainType.uid}|${name}|${uris.joinToString(separator = ",") { it.toString() }}",
            name = name,
            uris = uris,
            displayUrl = displayUrl,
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
        _syncSourceFlow.tryEmit(blockchainType)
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
            _syncSourceFlow.tryEmit(blockchainType)
        }

        _syncSourcesUpdatedFlow.tryEmit(blockchainType)
    }

    /** Notify kits/settings that the effective sync source for [blockchainType] changed (e.g. Safe4 testnet toggle). */
    fun resync(blockchainType: BlockchainType) {
        _syncSourceFlow.tryEmit(blockchainType)
        _syncSourcesUpdatedFlow.tryEmit(blockchainType)
    }

}
