package io.horizontalsystems.bankwallet.modules.send

import io.horizontalsystems.walletkit.core.HSCaution
import io.horizontalsystems.walletkit.entities.transactionrecords.TransactionRecord

sealed class SendResult {
    object Sending : SendResult()
    class Sent(val transactionRecord: TransactionRecord? = null, val txHash: String? = null) : SendResult()
    class Failed(val caution: HSCaution, val expected: Boolean = false) : SendResult()
}