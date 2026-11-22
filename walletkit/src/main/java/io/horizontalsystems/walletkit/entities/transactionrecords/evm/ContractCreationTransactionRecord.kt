package io.horizontalsystems.walletkit.entities.transactionrecords.evm

import io.horizontalsystems.walletkit.modules.transactions.TransactionSource
import io.horizontalsystems.marketkit.models.Token

class ContractCreationTransactionRecord(
    transaction: EvmTransactionInfo,
    baseToken: Token,
    source: TransactionSource,
    /** Deployment init code; distinguishes SRC721 vs SRC20 deploy on SAFE4. */
    val deploymentInput: ByteArray?,
    protected: Boolean
) : EvmTransactionRecord(transaction, baseToken, source, protected)
