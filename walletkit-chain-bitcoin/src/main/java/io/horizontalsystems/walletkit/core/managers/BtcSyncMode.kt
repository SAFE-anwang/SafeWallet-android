package io.horizontalsystems.walletkit.core.managers

import io.horizontalsystems.bitcoincore.BitcoinCore.SyncMode
import io.horizontalsystems.walletkit.entities.AccountOrigin
import io.horizontalsystems.walletkit.entities.BtcRestoreMode
import io.horizontalsystems.marketkit.models.BlockchainType

private val blockchairSyncEnabledBlockchains =
    listOf(
        BlockchainType.Bitcoin,
        BlockchainType.BitcoinCash,
        BlockchainType.Litecoin,
        BlockchainType.Dash,
        BlockchainType.Dogecoin,
        BlockchainType.ECash,
    )

/** Maps the stored restore mode to the kit's sync mode; lives with the kits in the chain module. */
fun BtcBlockchainManager.syncMode(blockchainType: BlockchainType, accountOrigin: AccountOrigin): SyncMode {
    if (accountOrigin == AccountOrigin.Created && blockchainType in blockchairSyncEnabledBlockchains) {
        return SyncMode.Blockchair()
    }

    // Dogecoin / eCash: no viable Hybrid peer IBD (eCash peers dropped BIP37 bloom).
    if (blockchainType == BlockchainType.Dogecoin || blockchainType == BlockchainType.ECash) {
        return when (restoreMode(blockchainType)) {
            BtcRestoreMode.Blockchair, BtcRestoreMode.Hybrid -> SyncMode.Blockchair()
            BtcRestoreMode.Blockchain -> SyncMode.Full()
        }
    }

    return when (restoreMode(blockchainType)) {
        BtcRestoreMode.Blockchair -> SyncMode.Blockchair()
        BtcRestoreMode.Hybrid -> SyncMode.Api()
        BtcRestoreMode.Blockchain -> SyncMode.Full()
    }
}
