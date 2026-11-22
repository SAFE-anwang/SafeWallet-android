package io.horizontalsystems.bankwallet.core.adapters.nft

import android.util.Log
import io.horizontalsystems.walletkit.core.managers.EvmKitWrapper
import io.horizontalsystems.bankwallet.core.providers.nft.Safe4NftAssetsService
import io.horizontalsystems.walletkit.entities.nft.EvmNftRecord
import io.horizontalsystems.walletkit.entities.nft.NftRecord
import io.horizontalsystems.walletkit.entities.nft.NftUid
import io.horizontalsystems.ethereumkit.api.core.RpcBlockchainSafe4
import io.horizontalsystems.ethereumkit.contracts.ContractMethodHelper
import io.horizontalsystems.ethereumkit.models.Address
import io.horizontalsystems.ethereumkit.models.TransactionData
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.nftkit.models.NftType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigInteger
import io.horizontalsystems.walletkit.core.adapters.nft.INftAdapter

/**
 * SAFE4 SRC721 NFT 适配器。
 *
 * 数据来源为 SAFE4 insight 接口（[Safe4NftAssetsService]）：
 * 1. 先取账户持有的 NFT 合约列表（含数量）；
 * 2. 再逐个合约取资产明细（tokenId / tokenValue），转换为 [EvmNftRecord]。
 *
 * 合集名称取 insight `nft/tokens` 接口（见 [Safe4NftAssetsService.fetchCollectionName]），
 * 写入 [EvmNftRecord.tokenName] 供列表页直接展示；
 * 单个 NFT 的名称与图片由 NftMetadataResolver 依据 tokenURI 解析补充。
 */
class Safe4NftAdapter(
    private val evmKitWrapper: EvmKitWrapper,
) : INftAdapter {

    override val userAddress = evmKitWrapper.evmKit.receiveAddress.hex

    private val recordsFlow = MutableStateFlow<List<NftRecord>>(emptyList())
    override val nftRecordsFlow: Flow<List<NftRecord>> = recordsFlow
    override val nftRecords: List<NftRecord>
        get() = recordsFlow.value

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun nftRecord(nftUid: NftUid): NftRecord? {
        return recordsFlow.value.firstOrNull { it.nftUid == nftUid }
    }

    override fun sync() {
        scope.launch {
            // 上一次的同步结果，接口失败时用于兜底，避免数据被清空
            val previous = recordsFlow.value

            // 先加载全网络合约索引，一次请求拿到所有合集的 name / symbol
            withContext(Dispatchers.IO) {
                Safe4NftAssetsService.fetchTokens()
            }

            // 合约列表请求失败（返回 null）时直接保留上次结果。
            // 若在这里或空列表，已展示的合集与资产会一起消失，用户侧就是「加载数据失败」
            val contracts = withContext(Dispatchers.IO) {
                Safe4NftAssetsService.fetchAssets(userAddress)
            } ?: return@launch

            val records = mutableListOf<NftRecord>()

            contracts.forEach { contract ->
                val contractAddress = contract.token
                if (contractAddress.isBlank()) return@forEach

                val collectionName = Safe4NftAssetsService
                    .fetchCollectionName(contractAddress)

                val assets = withContext(Dispatchers.IO) {
                    Log.d("Safe4NftAdapter", "fetchAssetsOfToken: $contractAddress")
                    Safe4NftAssetsService.fetchAssetsOfToken(userAddress, contractAddress)
                }

                // 明细请求失败时沿用该合约上次的资产，避免单个合集变空
                // 注意 previous 是 NftRecord，合约地址在 nftUid 上
                if (assets == null) {
                    records.addAll(
                        previous.filter { it.nftUid.contractAddress.equals(contractAddress, true) }
                    )
                    return@forEach
                }

                assets
                    .filter { it.isErc721 }
                    .forEach { asset ->
                        val tokenId = asset.tokenId ?: return@forEach
                        records.add(
                            EvmNftRecord(
                                blockchainType = BlockchainType.SafeFour,
                                nftType = NftType.Eip721,
                                contractAddress = contractAddress,
                                tokenId = tokenId,
                                tokenName = collectionName,
                                balance = asset.balance
                            )
                        )
                    }

                // 明细接口未返回 tokenId（如仅返回数量）时记录日志便于排查
                if (assets.isEmpty() && (contract.count ?: 0) > 0) {
                    Log.w("Safe4NftAdapter", "no asset detail for $contractAddress")
                }
            }

            recordsFlow.value = records.distinctBy { it.nftUid.uid }
        }
    }

    /**
     * 用最新的合约资产结果替换该合约下的记录，其余合约保持不变。
     *
     * 供合集详情页在单独拉取到最新明细后回写：适配器实例常驻内存，
     * 不更新的话，已销毁（如 tokenId=0 已 burn）或已转出的资产会作为旧记录
     * 在下次进入页面时先显示一次。
     *
     * [records] 为空表示该合约下已无资产，此时会清掉该合约的全部记录。
     */
    override fun updateContractRecords(contractAddress: String, records: List<NftRecord>) {
        val others = recordsFlow.value.filterNot {
            it.nftUid.contractAddress.equals(contractAddress, ignoreCase = true)
        }
        recordsFlow.value = (others + records).distinctBy { it.nftUid.uid }
        Log.d(
            "Safe4NftAdapter",
            "updateContractRecords: $contractAddress → ${records.size} 条，" +
                    "总记录 ${recordsFlow.value.size} 条"
        )
    }

    override fun transferEip721TransactionData(
        contractAddress: String,
        to: Address,
        tokenId: String
    ): TransactionData? {
        val tokenIdBigInt = tokenId.toBigIntegerOrNull() ?: return null
        val data = ContractMethodHelper.encodedABI(
            ContractMethodHelper.getMethodId("safeTransferFrom(address,address,uint256)"),
            listOf(
                Address(userAddress),
                to,
                tokenIdBigInt
            )
        )
        return TransactionData(Address(contractAddress), BigInteger.ZERO, data)
    }

    override fun transferEip1155TransactionData(
        contractAddress: String,
        to: Address,
        tokenId: String,
        value: BigInteger
    ): TransactionData? = null
}
