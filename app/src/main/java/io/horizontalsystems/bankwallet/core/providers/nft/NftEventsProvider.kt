package io.horizontalsystems.bankwallet.core.providers.nft

import io.horizontalsystems.walletkit.core.managers.MarketKitWrapper
import io.horizontalsystems.walletkit.entities.nft.NftEventMetadata
import io.horizontalsystems.walletkit.entities.nft.NftUid

class NftEventsProvider(
    @Suppress("unused") private val marketKit: MarketKitWrapper,
) {
    suspend fun assetEventsMetadata(
        nftUid: NftUid,
        cursor: String?,
        limit: Int?,
    ): Pair<List<NftEventMetadata>, String?> {
        return emptyList<NftEventMetadata>() to null
    }
}
