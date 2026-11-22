package io.horizontalsystems.bankwallet.entities.transactionrecords.evm

import io.horizontalsystems.walletkit.entities.transactionrecords.evm.ContractCallTransactionRecord
import java.math.BigInteger

/** Legacy Safe line-lock UI reads calldata/value from contract calls when present. */
val ContractCallTransactionRecord.evmInput: ByteArray?
    get() = null

val ContractCallTransactionRecord.evmValue: BigInteger
    get() = mainValue?.decimalValue?.toBigInteger() ?: BigInteger.ZERO
