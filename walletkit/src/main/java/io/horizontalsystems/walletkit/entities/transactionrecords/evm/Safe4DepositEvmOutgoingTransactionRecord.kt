package io.horizontalsystems.walletkit.entities.transactionrecords.evm

import io.horizontalsystems.walletkit.entities.TransactionValue
import io.horizontalsystems.walletkit.modules.transactions.TransactionSource
import io.horizontalsystems.marketkit.models.Token

/**
 * Safe4 deposit (line-lock) outgoing transfer.
 * Ported from safewallet2 — required so deposit decorations show amount in the tx list.
 */
class Safe4DepositEvmOutgoingTransactionRecord(
    transaction: EvmTransactionInfo,
    baseToken: Token,
    source: TransactionSource,
    to: String,
    value: TransactionValue,
    sentToSelf: Boolean,
    protected: Boolean = false
) : EvmOutgoingTransactionRecord(
    transaction = transaction,
    baseToken = baseToken,
    source = source,
    to = to,
    value = value,
    sentToSelf = sentToSelf,
    protected = protected
)