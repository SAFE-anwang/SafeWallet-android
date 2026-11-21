package io.horizontalsystems.walletkit.core.providers.nft

import io.horizontalsystems.walletkit.core.toHexString
import io.horizontalsystems.ethereumkit.contracts.ContractMethodHelper
import java.util.concurrent.ConcurrentHashMap

/**
 * 识别 SAFE4 链上 SRC721 的铸造 / 销毁 / 转账交易。
 *
 * 判定依据是交易 input 的方法选择器，方法 id 在运行时由
 * [ContractMethodHelper.getMethodId] 计算，不硬编码魔数。
 * 同时要求目标合约存在于 `nft/tokens` 索引中，避免与同签名的普通合约调用混淆。
 */
object Safe4NftActionDetector {

    var isNftContract: (String) -> Boolean = { false }

    enum class NftAction {
        /** 铸造：mint / adminMint 等 */
        Mint,

        /** 销毁：burn（SRC721Burnable） */
        Burn,

        /** 推广：setLogo 付费上传 logo（对应 SRC721Service.setLogo） */
        Promote,

        /**
         * 转账：safeTransferFrom / transferFrom。
         *
         * 方向（发送 / 接收）由调用方结合交易上下文判断：
         * 本钱包发起的合约调用是「发送」，他人调用转入本钱包（外部合约调用）是「接收」。
         */
        Transfer,
    }

    private val mintSignatures = listOf(
        "mint(address,uint256)",
        "mint(address,uint256,uint256)",
        "adminMint(address,uint256)",
        "adminMint(address,uint256,uint256)",
        "mint(uint256)",
        "mint(uint256,uint256)",
        "safeMint(address,uint256)",
        "mintTo(address,uint256)",
    )

    private val burnSignatures = listOf(
        "burn(uint256)",
        "burn(address,uint256)",
    )

    private val promoteSignatures = listOf(
        "setLogo(bytes)",
    )

    private val transferSignatures = listOf(
        "safeTransferFrom(address,address,uint256)",
        "safeTransferFrom(address,address,uint256,bytes)",
        "transferFrom(address,address,uint256)",
    )

    private val actionByMethodId: Map<String, NftAction> by lazy {
        val result = ConcurrentHashMap<String, NftAction>()
        mintSignatures.forEach { signature ->
            selector(signature)?.let { result[it] = NftAction.Mint }
        }
        burnSignatures.forEach { signature ->
            selector(signature)?.let { result[it] = NftAction.Burn }
        }
        promoteSignatures.forEach { signature ->
            selector(signature)?.let { result[it] = NftAction.Promote }
        }
        transferSignatures.forEach { signature ->
            selector(signature)?.let { result[it] = NftAction.Transfer }
        }
        result
    }

    private fun selector(signature: String): String? = try {
        ContractMethodHelper.getMethodId(signature).toHexString()
    } catch (e: Throwable) {
        null
    }

    fun detect(contractTo: String?, input: ByteArray?): NftAction? {
        val to = contractTo ?: return null
        val callInput = input?.takeIf { it.size >= 4 } ?: return null

        if (!isNftContract(to)) return null

        return actionByMethodId[callInput.copyOfRange(0, 4).toHexString()]
    }
}