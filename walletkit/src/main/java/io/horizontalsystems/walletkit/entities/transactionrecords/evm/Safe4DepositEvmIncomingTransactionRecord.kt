package io.horizontalsystems.walletkit.entities.transactionrecords.evm

import io.horizontalsystems.walletkit.entities.TransactionValue
import io.horizontalsystems.walletkit.modules.transactions.TransactionSource
import io.horizontalsystems.marketkit.models.Token

/**
 * Safe4 deposit (line-lock) incoming transfer.
 * Ported from safewallet2 — required so deposit decorations show amount in the tx list.
 */
class Safe4DepositEvmIncomingTransactionRecord(
    transaction: EvmTransactionInfo,
    baseToken: Token,
    source: TransactionSource,
    from: String,
    value: TransactionValue,
    isSpam: Boolean = false,
    protected: Boolean = false
) : EvmIncomingTransactionRecord(
    transaction = transaction,
    baseToken = baseToken,
    source = source,
    from = from,
    value = value,
    isSpam = isSpam,
    protected = protected
)