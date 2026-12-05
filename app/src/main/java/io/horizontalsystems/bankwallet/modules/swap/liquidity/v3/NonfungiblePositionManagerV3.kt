package com.example.pancakeswap.contract.v3

import android.util.Log
import org.web3j.abi.FunctionEncoder
import org.web3j.abi.TypeReference
import org.web3j.abi.datatypes.Function
import org.web3j.abi.datatypes.generated.Uint256
import org.web3j.crypto.Credentials
import org.web3j.crypto.RawTransaction
import org.web3j.crypto.TransactionEncoder
import org.web3j.protocol.Web3j
import org.web3j.protocol.core.methods.response.TransactionReceipt
import org.web3j.tx.gas.ContractGasProvider
import org.web3j.utils.Numeric
import com.example.pancakeswap.data.model.LiquidityParams
import com.example.pancakeswap.data.model.LiquidityResult
import kotlinx.coroutines.delay
import java.math.BigInteger

class NonfungiblePositionManagerV3(
    private val positionManagerAddress: String,
    private val web3j: Web3j,
    private val credentials: Credentials,
    private val gasProvider: ContractGasProvider,
    private val chainId: Long = 1L,
    private val value: BigInteger = BigInteger.ZERO,
    private val eip1559: Boolean = true,
) {
    
    companion object {
        const val FUNC_MINT = "mint"
        const val TRANSFER_EVENT_SIGNATURE = "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef"
    }
    
    suspend fun mint(params: LiquidityParams.V3): LiquidityResult {
        return try {
            val function = buildMintFunction(params)
            val encodedFunction = FunctionEncoder.encode(function)
            sendMint(encodedFunction)
        } catch (e: Exception) {
            LiquidityResult(success = false, errorMessage = e.message)
        }
    }

    suspend fun mint(data: String): LiquidityResult {
        return try {
            sendMint(data)
        } catch (e: Exception) {
            LiquidityResult(success = false, errorMessage = e.message)
        }
    }

    private suspend fun sendMint(data: String): LiquidityResult {
        val sendResult = sendTransaction(positionManagerAddress, data)
        val txHash = sendResult.txHash
        if (txHash == null) {
            return LiquidityResult(
                success = false,
                errorMessage = sendResult.error ?: "Failed to send transaction"
            )
        }

        val (receipt, waitError) = waitForTransactionReceipt(txHash)
        if (receipt == null) {
            return LiquidityResult(
                success = false,
                transactionHash = txHash,
                errorMessage = waitError ?: "Confirmation timeout"
            )
        }
        if (!receipt.isStatusOK) {
            return LiquidityResult(
                success = false,
                transactionHash = txHash,
                errorMessage = "Transaction reverted on-chain"
            )
        }

        val tokenId = parseTokenIdFromReceipt(receipt)

        return LiquidityResult(
            success = true,
            transactionHash = txHash,
            tokenId = tokenId
        )
    }

    private fun buildMintFunction(params: LiquidityParams.V3): Function {
        val token0 = params.tokenA.address.eip55
        val token1 = params.tokenB.address.eip55

        // 确保 token0 < token1（按地址排序）
        val (actualToken0, actualToken1) = if (token0.lowercase() < token1.lowercase()) {
            Pair(token0, token1)
        } else {
            Pair(token1, token0)
        }
        
        val (actualAmount0, actualAmount1) = if (token0.lowercase() < token1.lowercase()) {
            Pair(params.amount0Desired, params.amount1Desired)
        } else {
            Pair(params.amount1Desired, params.amount0Desired)
        }
        
        val (actualAmount0Min, actualAmount1Min) = if (token0.lowercase() < token1.lowercase()) {
            Pair(params.amount0Min, params.amount1Min)
        } else {
            Pair(params.amount1Min, params.amount0Min)
        }
        
        return Function(
            FUNC_MINT,
            listOf(
                org.web3j.abi.datatypes.Address(actualToken0),
                org.web3j.abi.datatypes.Address(actualToken1),
                Uint256(params.fee.value),
                Uint256(params.tickLower),
                Uint256(params.tickUpper),
                Uint256(actualAmount0),
                Uint256(actualAmount1),
                Uint256(actualAmount0Min),
                Uint256(actualAmount1Min),
                org.web3j.abi.datatypes.Address(params.recipient),
                Uint256(params.deadline)
            ),
            listOf(
                TypeReference.create(Uint256::class.java),
                TypeReference.create(org.web3j.abi.datatypes.generated.Uint128::class.java),
                TypeReference.create(Uint256::class.java),
                TypeReference.create(Uint256::class.java)
            )
        )
    }
    
    private fun parseTokenIdFromReceipt(receipt: TransactionReceipt): BigInteger? {
        receipt.logs.forEach { log ->
            val logObj = log as? org.web3j.protocol.core.methods.response.Log
            if (logObj?.topics?.isNotEmpty() == true && 
                logObj.topics[0] == TRANSFER_EVENT_SIGNATURE &&
                logObj.topics.size >= 4) {
                return BigInteger(logObj.topics[3].substring(2), 16)
            }
        }
        return null
    }
    
    private data class SendResult(val txHash: String?, val error: String?)

    private suspend fun sendTransaction(to: String, data: String): SendResult {
        val nonce = web3j.ethGetTransactionCount(
            credentials.address,
            org.web3j.protocol.core.DefaultBlockParameterName.PENDING
        ).send().transactionCount

        val gasLimit = gasProvider.getGasLimit()
        val rawTransaction = if (eip1559) {
            buildEip1559Transaction(nonce, gasLimit, to, data)
        } else {
            buildLegacyTransaction(nonce, gasLimit, to, data)
        }

        Log.d(
            "addLiquidity",
            "send tx from=${credentials.address} nonce=$nonce gasLimit=$gasLimit chainId=$chainId value=$value eip1559=$eip1559 to=$to"
        )

        val signedMessage = TransactionEncoder.signMessage(rawTransaction, chainId, credentials)
        val hexValue = Numeric.toHexString(signedMessage)

        val ethSendTransaction = web3j.ethSendRawTransaction(hexValue).send()
        if (ethSendTransaction.hasError()) {
            val message = ethSendTransaction.error?.message ?: "eth_sendRawTransaction failed"
            Log.e("addLiquidity", "sendRaw error=$message data=${ethSendTransaction.error?.data}")
            return SendResult(null, message)
        }

        return SendResult(ethSendTransaction.transactionHash, null)
    }

    private fun buildEip1559Transaction(
        nonce: BigInteger,
        gasLimit: BigInteger,
        to: String,
        data: String
    ): RawTransaction {
        val latest = web3j.ethGetBlockByNumber(
            org.web3j.protocol.core.DefaultBlockParameterName.LATEST,
            false
        ).send().block
        val baseFee = latest.baseFeePerGas
            ?: gasProvider.getGasPrice()
        val priorityFee = try {
            web3j.ethMaxPriorityFeePerGas().send().maxPriorityFeePerGas
        } catch (_: Exception) {
            BigInteger.valueOf(1_500_000_000L) // 1.5 gwei
        }
        val minTip = BigInteger.valueOf(1_000_000_000L) // 1 gwei
        var tip = if (priorityFee > minTip) priorityFee else minTip
        // Prefer ~1.125*baseFee + tip (enough for next block); avoid 2x which over-reserves ETH.
        var maxFee = baseFee.multiply(BigInteger.valueOf(9)).divide(BigInteger.valueOf(8)).add(tip)

        // Nodes reserve maxFee * gasLimit from balance. Cap to what the wallet can afford.
        val balance = web3j.ethGetBalance(
            credentials.address,
            org.web3j.protocol.core.DefaultBlockParameterName.LATEST
        ).send().balance
        val spendable = balance.subtract(value).max(BigInteger.ZERO)
        if (gasLimit > BigInteger.ZERO) {
            val affordable = spendable.divide(gasLimit)
            val minIncludable = baseFee.add(minTip)
            when {
                affordable < minIncludable -> {
                    Log.e(
                        "addLiquidity",
                        "ETH balance too low: balance=$balance need>=${minIncludable.multiply(gasLimit)}"
                    )
                }
                maxFee > affordable -> {
                    Log.w("addLiquidity", "clamp maxFee $maxFee -> $affordable (balance=$balance)")
                    maxFee = affordable
                    val maxTip = maxFee.subtract(baseFee).max(BigInteger.ZERO)
                    if (tip > maxTip) tip = maxTip
                }
            }
        }
        Log.d("addLiquidity", "eip1559 baseFee=$baseFee tip=$tip maxFee=$maxFee balance=$balance")
        return RawTransaction.createTransaction(
            chainId,
            nonce,
            gasLimit,
            to,
            value,
            data,
            tip,
            maxFee
        )
    }

    private fun buildLegacyTransaction(
        nonce: BigInteger,
        gasLimit: BigInteger,
        to: String,
        data: String
    ): RawTransaction {
        var gasPrice = gasProvider.getGasPrice()
        // eth_gasPrice can lag behind baseFee; bump so the tx is includable.
        try {
            val latest = web3j.ethGetBlockByNumber(
                org.web3j.protocol.core.DefaultBlockParameterName.LATEST,
                false
            ).send().block
            latest.baseFeePerGas?.let { baseFee ->
                val minPrice = baseFee.multiply(BigInteger.valueOf(12)).divide(BigInteger.valueOf(10))
                if (gasPrice < minPrice) {
                    Log.w("addLiquidity", "legacy gasPrice $gasPrice < baseFee*1.2 $minPrice, bumping")
                    gasPrice = minPrice
                }
            }
        } catch (_: Exception) {
        }
        Log.d("addLiquidity", "legacy gasPrice=$gasPrice")
        return RawTransaction.createTransaction(
            nonce,
            gasPrice,
            gasLimit,
            to,
            value,
            data
        )
    }
    
    private suspend fun waitForTransactionReceipt(
        txHash: String,
        maxAttempts: Int = 45
    ): Pair<TransactionReceipt?, String?> {
        var attempts = 0
        var missingFromMempool = 0
        while (attempts < maxAttempts) {
            val receipt = web3j.ethGetTransactionReceipt(txHash).send()
            if (receipt.transactionReceipt.isPresent) {
                return receipt.transactionReceipt.get() to null
            }
            // Infura may return a hash for a tx that is immediately dropped (e.g. gasPrice < baseFee).
            val pending = web3j.ethGetTransactionByHash(txHash).send()
            if (!pending.transaction.isPresent) {
                missingFromMempool++
                if (missingFromMempool >= 3) {
                    Log.e("addLiquidity", "tx $txHash dropped from mempool")
                    return null to "Transaction dropped (gas fee too low or replaced)"
                }
            } else {
                missingFromMempool = 0
            }
            delay(2000)
            attempts++
        }
        return null to "Confirmation timeout"
    }
}