package io.horizontalsystems.bankwallet.modules.multiswap.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.modules.multiswap.FeeRow
import io.horizontalsystems.walletkit.modules.nav3.HSNavigation

@Composable
fun DataFieldFee(
    navigation: HSNavigation,
    primary: String,
    secondary: String?,
) = io.horizontalsystems.walletkit.modules.multiswap.ui.DataFieldFee(navigation, primary, secondary)

@Composable
fun DataFieldFee(
    navController: NavController,
    primary: String,
    secondary: String?,
) {
    FeeRow(
        title = stringResource(id = R.string.FeeSettings_NetworkFee),
        valueFiat = secondary,
        valueToken = primary,
        fiatFirst = true,
        onInfoClick = null,
    )
}
