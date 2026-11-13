package io.horizontalsystems.walletkit.core

import io.horizontalsystems.ethereumkit.models.FullTransaction
import io.horizontalsystems.ethereumkit.models.RawTransaction
import io.horizontalsystems.ethereumkit.models.Signature

interface MerkleTransactionAdapter {
    suspend fun send(rawTransaction: RawTransaction, signature: Signature): FullTransaction

    companion object {
        private const val PROTECTED_KEY = "protected"

        fun isProtected(transaction: FullTransaction): Boolean =
            transaction.extra[PROTECTED_KEY] == true
    }
}