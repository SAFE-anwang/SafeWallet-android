package io.horizontalsystems.bankwallet.modules.safe4.src20.linelock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import androidx.navigation.NavController
import androidx.navigation.navGraphViewModels
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.bankwallet.entities.Address
import io.horizontalsystems.bankwallet.modules.address.HSAddressInput
import io.horizontalsystems.bankwallet.modules.amount.AmountInputModeModule
import io.horizontalsystems.bankwallet.modules.amount.AmountInputModeViewModel
import io.horizontalsystems.bankwallet.modules.amount.HSAmountInput
import io.horizontalsystems.bankwallet.modules.availablebalance.AvailableBalance
import io.horizontalsystems.bankwallet.modules.safe4.node.proposal.create.ButtonDatePickerView
import io.horizontalsystems.bankwallet.modules.send.evm.SendEvmModule
import io.horizontalsystems.bankwallet.modules.send.evm.confirmation.EvmKitWrapperHoldingViewModel
import io.horizontalsystems.bankwallet.modules.send.evm.confirmation.SendEvmConfirmationModule
import io.horizontalsystems.core.helpers.HudHelper
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.BaseComposeFragment
import io.horizontalsystems.walletkit.core.ISendEthereumAdapter
import io.horizontalsystems.walletkit.core.getInput
import io.horizontalsystems.walletkit.core.slideFromRight
import io.horizontalsystems.walletkit.modules.amount.AmountInputType
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.walletkit.ui.compose.components.AppBar
import io.horizontalsystems.walletkit.ui.compose.components.ButtonPrimaryYellow
import io.horizontalsystems.walletkit.ui.compose.components.FormsInput
import io.horizontalsystems.walletkit.ui.compose.components.HsBackButton
import io.horizontalsystems.walletkit.ui.compose.components.body_bran

class SRC20LinearLockSendFragment : BaseComposeFragment() {
    @Composable
    override fun GetContent(navController: NavController) {
        val input = navController.getInput<SRC20LinearLockModule.Input>()
        val tokenWallet = input?.tokenWallet
        val safe4Wallet = input?.safe4Wallet
        if (tokenWallet == null || safe4Wallet == null) {
            navController.popBackStack()
            return
        }
        val viewModel by viewModels<SRC20LinearLockSendViewModel> {
            SRC20LinearLockModule.LockFactory(tokenWallet, safe4Wallet)
        }
        val amountInputModeViewModel by viewModels<AmountInputModeViewModel> {
            AmountInputModeModule.Factory(tokenWallet.coin.uid)
        }
        val adapter = App.adapterManager.getAdapterForWallet<ISendEthereumAdapter>(safe4Wallet)
            ?: return
        val factory = SendEvmModule.Factory(safe4Wallet, Address(viewModel.receiveAddress()), false, adapter)
        val evmKitWrapperViewModel by navGraphViewModels<EvmKitWrapperHoldingViewModel>(
            R.id.src20LinearLockSendFragment
        ) { factory }
        @Suppress("UNUSED_VARIABLE")
        val initiate = evmKitWrapperViewModel

        LockSendScreen(amountInputModeViewModel, viewModel, navController)
    }
}

@Composable
private fun LockSendScreen(
    amountInputModeViewModel: AmountInputModeViewModel,
    viewModel: SRC20LinearLockSendViewModel,
    navController: NavController,
) {
    val wallet = viewModel.tokenWallet
    val uiState = viewModel.uiState
    val view = LocalView.current
    val focusRequester = remember { FocusRequester() }

    Column(modifier = Modifier.background(ComposeAppTheme.colors.tyler)) {
        AppBar(
            title = stringResource(R.string.SRC20_Linear_Lock),
            navigationIcon = { HsBackButton { navController.popBackStack() } }
        )
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(12.dp))
            AvailableBalance(
                coinCode = wallet.coin.code,
                coinDecimal = viewModel.coinMaxAllowedDecimals,
                fiatDecimal = viewModel.fiatMaxAllowedDecimals,
                availableBalance = uiState.availableBalance,
                amountInputType = AmountInputType.COIN,
                rate = viewModel.coinRate?.value
            )

            Spacer(Modifier.height(12.dp))
            HSAddressInput(
                modifier = Modifier.padding(horizontal = 16.dp),
                initial = Address(viewModel.receiveAddress()),
                tokenQuery = wallet.token.tokenQuery,
                coinCode = wallet.coin.code,
                error = uiState.addressError,
            ) { viewModel.onEnterAddress(it) }

            Spacer(Modifier.height(12.dp))
            body_bran(
                modifier = Modifier.padding(start = 16.dp),
                text = stringResource(R.string.Safe4_Every_Time_Lock_Amount)
            )
            HSAmountInput(
                modifier = Modifier.padding(horizontal = 16.dp),
                focusRequester = focusRequester,
                availableBalance = uiState.availableBalance,
                caution = uiState.amountCaution,
                coinCode = wallet.coin.code,
                coinDecimal = viewModel.coinMaxAllowedDecimals,
                fiatDecimal = viewModel.fiatMaxAllowedDecimals,
                onClickHint = { amountInputModeViewModel.onToggleInputType() },
                onValueChange = { viewModel.onEnterAmount(it) },
                inputType = amountInputModeViewModel.inputType,
                rate = viewModel.coinRate
            )
            Text(
                modifier = Modifier.padding(start = 16.dp),
                text = stringResource(R.string.SAFE4_Line_Lock_Amount_Hint),
                color = ComposeAppTheme.colors.redD,
                style = ComposeAppTheme.typography.caption,
                maxLines = 1,
            )

            Spacer(Modifier.height(8.dp))
            body_bran(modifier = Modifier.padding(start = 16.dp), text = stringResource(R.string.Safe4_Lock_Times))
            FormsInput(
                modifier = Modifier.padding(horizontal = 16.dp),
                initial = uiState.times,
                enabled = true,
                pasteEnabled = false,
                hint = "",
                maxLength = 20,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            ) { viewModel.onEnterLockTimes(it) }

            Spacer(Modifier.height(8.dp))
            body_bran(modifier = Modifier.padding(start = 16.dp), text = stringResource(R.string.Safe4_Starting_Month))
            Column(Modifier.padding(horizontal = 16.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, ComposeAppTheme.colors.steel20, RoundedCornerShape(8.dp))
                        .background(ComposeAppTheme.colors.lawrence),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ButtonDatePickerView(
                        value = stringResource(R.string.Safe_Four_Proposal_Create_Time_Hint),
                        onValueChange = { viewModel.onEnterStartTime(it) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            body_bran(modifier = Modifier.padding(start = 16.dp), text = stringResource(R.string.Safe4_Interval_Month))
            FormsInput(
                modifier = Modifier.padding(horizontal = 16.dp),
                initial = uiState.intervalMonth,
                enabled = true,
                pasteEnabled = false,
                hint = "",
                maxLength = 20,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            ) { viewModel.onEnterLockInterval(it) }

            uiState.tips?.let {
                Spacer(Modifier.height(8.dp))
                body_bran(modifier = Modifier.padding(start = 16.dp), text = it)
            }
            uiState.approveError?.let {
                Text(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    text = it,
                    color = ComposeAppTheme.colors.redD,
                    style = ComposeAppTheme.typography.caption
                )
            }

            if (uiState.needApprove) {
                ButtonPrimaryYellow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    title = stringResource(uiState.approveHint),
                    onClick = { viewModel.approve() },
                    enabled = uiState.canApprove
                )
            }

            ButtonPrimaryYellow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 24.dp),
                title = stringResource(R.string.Send_DialogProceed),
                onClick = {
                    if (!viewModel.hasConnection()) {
                        HudHelper.showErrorMessage(view, R.string.Hud_Text_NoInternet)
                        return@ButtonPrimaryYellow
                    }
                    viewModel.getSendData()?.let { data ->
                        navController.slideFromRight(
                            R.id.sendLineLockConfirmationFragment,
                            SendEvmConfirmationModule.Input(data, R.id.src20LinearLockSendFragment)
                        )
                    }
                },
                enabled = uiState.sendEnable
            )
        }
    }
}
