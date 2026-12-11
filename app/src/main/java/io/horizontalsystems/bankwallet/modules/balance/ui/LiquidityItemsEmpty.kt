package io.horizontalsystems.bankwallet.modules.balance.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.bankwallet.modules.swap.liquidity.add.AddLiquidityModule
import io.horizontalsystems.bankwallet.modules.swap.liquidity.list.LiquidityListViewModel
import io.horizontalsystems.walletkit.core.slideFromRight
import io.horizontalsystems.walletkit.ui.compose.HSSwipeRefresh
import io.horizontalsystems.walletkit.ui.compose.components.ButtonPrimaryYellow
import io.horizontalsystems.walletkit.ui.compose.components.ScreenMessageWithAction

@Composable
fun LiquidityItemsEmpty(
    navController: NavController,
    viewModel: LiquidityListViewModel? = null,
    queryFailed: Boolean = false,
) {
    val refreshing = viewModel?.uiState?.isRefreshing == true
    HSSwipeRefresh(
        refreshing = refreshing,
        onRefresh = { viewModel?.refresh() }
    ) {
        ScreenMessageWithAction(
            text = stringResource(
                if (queryFailed) R.string.Liquidity_QueryFailed else R.string.Liquidity_NoAlert
            ),
            icon = R.drawable.ic_add_to_wallet_2_48,
            actionsComposable = {
                if (queryFailed) {
                    ButtonPrimaryYellow(
                        modifier = Modifier
                            .padding(horizontal = 48.dp)
                            .fillMaxWidth(),
                        title = stringResource(R.string.Button_Retry),
                        onClick = { viewModel?.refresh() }
                    )
                } else {
                    ButtonPrimaryYellow(
                        modifier = Modifier
                            .padding(horizontal = 48.dp)
                            .fillMaxWidth(),
                        title = stringResource(R.string.Liquidity_Add),
                        onClick = {
                            val token = viewModel?.getAddLiquidityToken()
                            if (token != null) {
                                navController.slideFromRight(
                                    R.id.addLiquidityFragment,
                                    AddLiquidityModule.prepareParams(token)
                                )
                            }
                        }
                    )
                }
            }
        )
    }
}
