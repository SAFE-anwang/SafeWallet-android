package io.horizontalsystems.bankwallet.core.providers.nft

import io.horizontalsystems.ethereumkit.models.Transaction
import io.horizontalsystems.walletkit.core.providers.nft.Safe4NftActionDetector as WalletKitSafe4NftActionDetector

typealias Safe4NftActionDetector = WalletKitSafe4NftActionDetector

fun detectSafe4NftAction(transaction: Transaction): WalletKitSafe4NftActionDetector.NftAction? =
    WalletKitSafe4NftActionDetector.detect(transaction.to?.hex, transaction.input)