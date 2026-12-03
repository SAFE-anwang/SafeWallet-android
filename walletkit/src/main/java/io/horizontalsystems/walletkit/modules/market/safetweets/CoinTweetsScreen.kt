package io.horizontalsystems.walletkit.modules.market.safetweets

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.ui.compose.components.ListEmptyView

/**
 * App-owned SAFE tweets UI is registered here so :walletkit MarketScreen does not
 * depend on :app. [MainApp] should assign [content] during startup.
 */
object MarketTweetsContent {
    var content: (@Composable () -> Unit)? = null
}

@Composable
fun CoinTweetsScreen() {
    val body = MarketTweetsContent.content
    if (body != null) {
        body()
    } else {
        ListEmptyView(
            text = stringResource(R.string.EmptyResults),
            icon = R.drawable.ic_not_found
        )
    }
}
