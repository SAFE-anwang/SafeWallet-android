package io.horizontalsystems.bankwallet.entities.transactionrecords.evm

import io.horizontalsystems.walletkit.entities.TransactionValue
import io.horizontalsystems.walletkit.entities.transactionrecords.evm.ContractCallTransactionRecord
import java.math.BigInteger

/**
 * SAFE4 线性锁仓记录 UI 需要原始 calldata / 原生转账金额（wei）。
 * walletkit 的 ContractCallTransactionRecord 已保留 [callInput]；
 * 金额从 outgoing 原生 CoinValue 还原，等价于 safewallet3 的 transaction.value。
 */
val ContractCallTransactionRecord.evmInput: ByteArray?
    get() = callInput

val ContractCallTransactionRecord.evmValue: BigInteger
    get() {
        for (event in outgoingEvents) {
            val coinValue = event.value as? TransactionValue.CoinValue ?: continue
            val decimal = coinValue.decimalValue.abs()
            return decimal.movePointRight(coinValue.decimals).stripTrailingZeros().toBigInteger()
        }
        val main = mainValue ?: return BigInteger.ZERO
        val decimal = main.decimalValue?.abs() ?: return BigInteger.ZERO
        val decimals = main.decimals ?: 18
        return decimal.movePointRight(decimals).stripTrailingZeros().toBigInteger()
    }
