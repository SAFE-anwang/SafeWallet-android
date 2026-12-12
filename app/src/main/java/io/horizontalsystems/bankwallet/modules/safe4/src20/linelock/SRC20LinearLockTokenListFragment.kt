package io.horizontalsystems.bankwallet.modules.safe4.src20.linelock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import androidx.navigation.NavController
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.BaseComposeFragment
import io.horizontalsystems.walletkit.core.getInput
import io.horizontalsystems.walletkit.core.shorten
import io.horizontalsystems.walletkit.core.slideFromRight
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.walletkit.ui.compose.components.AppBar
import io.horizontalsystems.walletkit.ui.compose.components.CellUniversalLawrenceSection
import io.horizontalsystems.walletkit.ui.compose.components.CoinImage
import io.horizontalsystems.walletkit.ui.compose.components.HsBackButton
import io.horizontalsystems.walletkit.ui.compose.components.ListEmptyView
import io.horizontalsystems.walletkit.ui.compose.components.RowUniversal
import io.horizontalsystems.walletkit.ui.compose.components.body_leah
import io.horizontalsystems.walletkit.ui.compose.components.subhead2_grey

class SRC20LinearLockTokenListFragment : BaseComposeFragment() {
    @Composable
    override fun GetContent(navController: NavController) {
        val input = navController.getInput<SRC20LinearLockModule.Input>() ?: return
        val viewModel by viewModels<SRC20LinearLockTokenListViewModel> {
            SRC20LinearLockModule.TokenListFactory(input.safe4Wallet)
        }
        TokenListScreen(navController, viewModel, input.safe4Wallet)
    }
}

@Composable
private fun TokenListScreen(
    navController: NavController,
    viewModel: SRC20LinearLockTokenListViewModel,
    safe4Wallet: Wallet,
) {
    val uiState = viewModel.uiState
    Column(modifier = Modifier.background(ComposeAppTheme.colors.tyler)) {
        AppBar(
            title = stringResource(R.string.SRC20_Linear_Lock),
            navigationIcon = { HsBackButton(onClick = { navController.popBackStack() }) }
        )
        Scaffold(backgroundColor = ComposeAppTheme.colors.tyler) { padding ->
            if (uiState.items.isEmpty()) {
                ListEmptyView(
                    text = stringResource(R.string.SRC20_Linear_Lock_No_Tokens),
                    icon = R.drawable.ic_no_data
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                ) {
                    Spacer(Modifier.height(12.dp))
                    CellUniversalLawrenceSection(uiState.items) { item ->
                        TokenRow(
                            item = item,
                            onClick = {
                                navController.slideFromRight(
                                    R.id.src20LinearLockSendFragment,
                                    SRC20LinearLockModule.Input(safe4Wallet, item.wallet)
                                )
                            }
                        )
                    }
                    Spacer(Modifier.height(32.dp))
                }
            }
        }
    }
}

@Composable
private fun TokenRow(
    item: SRC20LinearLockModule.TokenItem,
    onClick: () -> Unit,
) {
    val balanceText = App.numberFormatter.formatCoinShort(
        item.balance,
        item.wallet.coin.code,
        item.wallet.token.decimals
    )
    RowUniversal(
        modifier = Modifier.padding(horizontal = 16.dp),
        onClick = onClick,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoinImage(
            token = item.wallet.token,
            modifier = Modifier.size(32.dp)
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            body_leah(
                text = item.wallet.coin.code,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(1.dp))
            subhead2_grey(
                text = item.contract.shorten(8),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        body_leah(
            text = balanceText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            modifier = Modifier.padding(start = 8.dp),
            painter = painterResource(R.drawable.ic_arrow_right),
            contentDescription = null,
            tint = ComposeAppTheme.colors.grey
        )
    }
}
