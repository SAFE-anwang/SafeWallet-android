package io.horizontalsystems.bankwallet.entities.transactionrecords.evm

import io.horizontalsystems.walletkit.core.adapters.toEvmTransactionInfo
import io.horizontalsystems.walletkit.core.managers.SpamManager
import io.horizontalsystems.walletkit.entities.TransactionValue
import io.horizontalsystems.walletkit.modules.transactions.TransactionSource
import io.horizontalsystems.ethereumkit.models.Transaction
import io.horizontalsystems.marketkit.models.Token
import io.horizontalsystems.walletkit.entities.transactionrecords.evm.EvmTransactionRecord

class Safe4DepositEvmIncomingTransactionRecord(
    val transaction: Transaction,
    baseToken: Token,
    source: TransactionSource,
    spamManager: SpamManager,
    val from: String,
    val value: TransactionValue
) : EvmTransactionRecord(
    transaction = transaction.toEvmTransactionInfo(),
    baseToken = baseToken,
    source = source,
    protected = false,
    foreignTransaction = true,
    spam = false,
) {

    override val mainValue = value

}
