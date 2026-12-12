package io.horizontalsystems.bankwallet.modules.safe4.src20.linelock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import io.horizontalsystems.walletkit.ui.compose.components.ButtonPrimaryYellow
import io.horizontalsystems.walletkit.ui.compose.components.CellUniversalLawrenceSection
import io.horizontalsystems.walletkit.ui.compose.components.HsBackButton
import io.horizontalsystems.walletkit.ui.compose.components.HsCheckbox
import io.horizontalsystems.walletkit.ui.compose.components.ListEmptyView
import io.horizontalsystems.walletkit.ui.compose.components.RowUniversal
import io.horizontalsystems.walletkit.ui.compose.components.body_leah
import io.horizontalsystems.walletkit.ui.compose.components.subhead2_grey

class SRC20LinearLockWithdrawFragment : BaseComposeFragment() {
    @Composable
    override fun GetContent(navController: NavController) {
        val input = navController.getInput<SRC20LinearLockModule.Input>() ?: return
        val viewModel by viewModels<SRC20LinearLockWithdrawViewModel> {
            SRC20LinearLockModule.WithdrawFactory(input.safe4Wallet)
        }
        WithdrawScreen(navController, viewModel)
    }
}

@Composable
private fun WithdrawScreen(
    navController: NavController,
    viewModel: SRC20LinearLockWithdrawViewModel,
) {
    val uiState = viewModel.uiState
    val sendResult by viewModel.sendResultFlow.collectAsState()
    val view = LocalView.current
    var showConfirm by remember { mutableStateOf(false) }
    var withdrawAll by remember { mutableStateOf(false) }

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

    if (showConfirm) {
        WithdrawConfirmationDialog(
            content = stringResource(
                if (withdrawAll) R.string.SAFE4_Withdraw_ALL_Local_Hint
                else R.string.SAFE4_Withdraw_Local_Hint
            ),
            onOKClick = {
                showConfirm = false
                if (withdrawAll) viewModel.withdrawAll() else viewModel.withdrawSelected()
            },
            onCancelClick = { showConfirm = false }
        )
    }

    Column(modifier = Modifier.background(ComposeAppTheme.colors.tyler)) {
        AppBar(
            title = stringResource(R.string.SRC20_Linear_Lock_Withdraw),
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
                        text = stringResource(R.string.SRC20_Linear_Lock_No_Withdraw),
                        icon = R.drawable.ic_no_data
                    )
                }
                else -> {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(padding)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Spacer(Modifier.height(12.dp))
                            CellUniversalLawrenceSection(
                                listOf {
                                    RowUniversal(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        onClick = {
                                            val allChecked = uiState.items
                                                .filter { it.withdrawEnable }
                                                .all { it.checked }
                                            viewModel.toggleAll(!allChecked)
                                        }
                                    ) {
                                        HsCheckbox(
                                            checked = uiState.items
                                                .filter { it.withdrawEnable }
                                                .let { it.isNotEmpty() && it.all { row -> row.checked } },
                                            onCheckedChange = { viewModel.toggleAll(it) }
                                        )
                                        Spacer(Modifier.width(16.dp))
                                        body_leah(text = stringResource(R.string.Menu_Item_Select_All))
                                    }
                                }
                            )
                            Spacer(Modifier.height(12.dp))
                            CellUniversalLawrenceSection(uiState.items) { item ->
                                WithdrawRow(
                                    item = item,
                                    onToggle = { viewModel.toggle(item.id) }
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                        ButtonPrimaryYellow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            title = stringResource(R.string.SAFE4_Withdraw),
                            onClick = {
                                withdrawAll = false
                                showConfirm = true
                            },
                            enabled = uiState.enableWithdraw
                        )
                        ButtonPrimaryYellow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            title = stringResource(R.string.SRC20_Linear_Lock_Withdraw_All),
                            onClick = {
                                withdrawAll = true
                                showConfirm = true
                            },
                            enabled = uiState.enableWithdrawAll
                        )
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WithdrawRow(
    item: SRC20LinearLockModule.RecordItem,
    onToggle: () -> Unit,
) {
    RowUniversal(
        modifier = Modifier.padding(horizontal = 16.dp),
        onClick = onToggle,
    ) {
        HsCheckbox(
            checked = item.checked,
            onCheckedChange = { onToggle() }
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            body_leah(
                text = "${item.symbol}  #${item.id}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            subhead2_grey(
                text = item.contract.shorten(8),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        body_leah(
            text = item.amountText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
