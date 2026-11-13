package io.horizontalsystems.walletkit.modules.dapp

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.modules.nav3.HSNavigation
import io.horizontalsystems.walletkit.ui.compose.components.ListEmptyView

@Composable
fun DAppFragment2(navigation: HSNavigation) {
    ListEmptyView(
        text = stringResource(R.string.EmptyResults),
        icon = R.drawable.ic_not_found
    )
}
