package io.horizontalsystems.bankwallet.modules.safe4.src20.linelock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import androidx.navigation.NavController
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.bankwallet.modules.safe4.node.withdraw.WithdrawConfirmationDialog
import io.horizontalsystems.bankwallet.modules.send.SendResult
import io.horizontalsystems.core.SnackbarDuration
import io.horizontalsystems.core.helpers.HudHelper
import io.horizontalsystems.walletkit.core.BaseComposeFragment
import io.horizontalsystems.walletkit.core.getInput
import io.horizontalsystems.walletkit.core.shorten
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.walletkit.ui.compose.components.AppBar
import io.horizontalsystems.walletkit.ui.compose.components.ButtonPrimaryYellow2
import io.horizontalsystems.walletkit.ui.compose.components.CellUniversalLawrenceSection
import io.horizontalsystems.walletkit.ui.compose.components.HsBackButton
import io.horizontalsystems.walletkit.ui.compose.components.ListEmptyView
import io.horizontalsystems.walletkit.ui.compose.components.RowUniversal
import io.horizontalsystems.walletkit.ui.compose.components.body_leah
import io.horizontalsystems.walletkit.ui.compose.components.subhead2_grey
import io.horizontalsystems.walletkit.ui.compose.components.subhead2_lucian
import io.horizontalsystems.walletkit.ui.compose.components.subhead2_remus

class SRC20LinearLockRecordsFragment : BaseComposeFragment() {
    @Composable
    override fun GetContent(navController: NavController) {
        val input = navController.getInput<SRC20LinearLockModule.Input>() ?: return
        val viewModel by viewModels<SRC20LinearLockRecordsViewModel> {
            SRC20LinearLockModule.RecordsFactory(input.safe4Wallet)
        }
        RecordsScreen(navController, viewModel)
    }
}

@Composable
private fun RecordsScreen(
    navController: NavController,
    viewModel: SRC20LinearLockRecordsViewModel,
) {
    val uiState = viewModel.uiState
    val sendResult by viewModel.sendResultFlow.collectAsState()
    val view = LocalView.current
    var pendingWithdraw by remember { mutableStateOf<SRC20LinearLockModule.RecordItem?>(null) }

    when (val result = sendResult) {
        SendResult.Sending -> HudHelper.showInProcessMessage(
            view, R.string.SAFE4_Withdraw_Send_Sending, SnackbarDuration.INDEFINITE
        )
        is SendResult.Sent -> {
            HudHelper.showSuccessMessage(view, R.string.SAFE4_Withdraw_Send_Success, SnackbarDuration.LONG)
            viewModel.sendResult = null
        }
        is SendResult.Failed -> {
            HudHelper.showErrorMessage(view, result.caution.getString())
            viewModel.sendResult = null
        }
        null -> Unit
    }

    pendingWithdraw?.let { item ->
        WithdrawConfirmationDialog(
            content = stringResource(R.string.SAFE4_Withdraw_Local_Hint),
            onOKClick = {
                pendingWithdraw = null
                viewModel.withdraw(item)
            },
            onCancelClick = { pendingWithdraw = null }
        )
    }

    Column(modifier = Modifier.background(ComposeAppTheme.colors.tyler)) {
        AppBar(
            title = stringResource(R.string.SRC20_Linear_Lock_Records),
            navigationIcon = { HsBackButton(onClick = { navController.popBackStack() }) }
        )
        Scaffold(backgroundColor = ComposeAppTheme.colors.tyler) { padding ->
            when {
                uiState.loading && uiState.items.isEmpty() -> {
                    ListEmptyView(
                        text = stringResource(R.string.Transactions_WaitForSync),
                        icon = R.drawable.ic_clock
                    )
                }
                uiState.items.isEmpty() -> {
                    ListEmptyView(
                        text = stringResource(R.string.SRC20_Linear_Lock_No_Records),
                        icon = R.drawable.ic_no_data
                    )
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Spacer(Modifier.height(12.dp))
                        CellUniversalLawrenceSection(uiState.items) { item ->
                            RecordRow(
                                item = item,
                                withdrawEnabled = item.withdrawEnable && !uiState.withdrawing,
                                onWithdraw = { pendingWithdraw = item },
                            )
                        }
                        Spacer(Modifier.height(32.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordRow(
    item: SRC20LinearLockModule.RecordItem,
    withdrawEnabled: Boolean,
    onWithdraw: () -> Unit,
) {
    RowUniversal(
        modifier = Modifier.padding(horizontal = 16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            body_leah(
                text = stringResource(R.string.Safe_Four_Node_Vote_Record_ID) + "：" + item.id,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            subhead2_grey(
                text = item.contract.shorten(8),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.withdrawEnable) {
                    subhead2_remus(text = stringResource(R.string.SRC20_Linear_Lock_Unlocked))
                } else {
                    subhead2_lucian(text = stringResource(R.string.SRC20_Linear_Lock_Locked))
                    Spacer(Modifier.width(8.dp))
                    subhead2_grey(
                        text = stringResource(
                            R.string.SRC20_Linear_Lock_Unlock_At,
                            item.unlockHeight.toString()
                        )
                    )
                }
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            body_leah(
                text = item.amountText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.withdrawEnable) {
                Spacer(Modifier.height(8.dp))
                ButtonPrimaryYellow2(
                    modifier = Modifier.height(28.dp),
                    title = stringResource(R.string.SAFE4_Withdraw),
                    onClick = onWithdraw,
                    enabled = withdrawEnabled,
                )
            }
        }
    }
}
