package io.horizontalsystems.bankwallet.entities.transactionrecords.evm

import io.horizontalsystems.walletkit.core.adapters.toEvmTransactionInfo
import io.horizontalsystems.walletkit.entities.TransactionValue
import io.horizontalsystems.walletkit.modules.transactions.TransactionSource
import io.horizontalsystems.ethereumkit.models.Transaction
import io.horizontalsystems.marketkit.models.Token
import io.horizontalsystems.walletkit.entities.transactionrecords.evm.EvmTransactionRecord

class Safe4DepositEvmOutgoingTransactionRecord(
    val transaction: Transaction,
    baseToken: Token,
    source: TransactionSource,
    val to: String,
    val value: TransactionValue,
    val sentToSelf: Boolean
) : EvmTransactionRecord(
    transaction = transaction.toEvmTransactionInfo(),
    baseToken = baseToken,
    source = source,
    protected = false,
) {

    override val mainValue = value

}
