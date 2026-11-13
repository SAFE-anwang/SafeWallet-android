package io.horizontalsystems.walletkit.modules.market.safetweets

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.ui.compose.components.ListEmptyView

@Composable
fun CoinTweetsScreen() {
    ListEmptyView(
        text = stringResource(R.string.EmptyResults),
        icon = R.drawable.ic_not_found
    )
}
