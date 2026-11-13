package io.horizontalsystems.walletkit.core.managers

import io.horizontalsystems.ethereumkit.models.FullTransaction
import io.horizontalsystems.ethereumkit.models.GasPrice
import io.horizontalsystems.ethereumkit.models.TransactionData
import io.reactivex.Single
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

fun EvmKitWrapper.sendSingle(
    transactionData: TransactionData,
    gasPrice: GasPrice,
    gasLimit: Long,
    nonce: Long?,
    mevProtectionEnabled: Boolean,
    lockTime: Int? = null,
): Single<FullTransaction> = Single.create { emitter ->
    GlobalScope.launch {
        try {
            val tx = send(transactionData, gasPrice, gasLimit, nonce, mevProtectionEnabled, lockTime)
            emitter.onSuccess(tx)
        } catch (t: Throwable) {
            emitter.onError(t)
        }
    }
}