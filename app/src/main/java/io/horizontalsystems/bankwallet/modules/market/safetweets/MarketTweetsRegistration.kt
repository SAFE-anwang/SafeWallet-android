package io.horizontalsystems.bankwallet.modules.market.safetweets

import io.horizontalsystems.walletkit.modules.market.safetweets.MarketTweetsContent

fun registerMarketTweetsContent() {
    MarketTweetsContent.content = {
        CoinTweetsScreen()
    }
}
