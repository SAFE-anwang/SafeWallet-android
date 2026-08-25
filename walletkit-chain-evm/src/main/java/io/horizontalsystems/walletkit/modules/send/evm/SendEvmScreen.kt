package io.horizontalsystems.walletkit.modules.send.evm

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

import androidx.navigation.NavController
import io.horizontalsystems.bankwallet.core.providers.Translator
import io.horizontalsystems.bankwallet.core.slideFromBottomForResult
import io.horizontalsystems.bankwallet.core.slideFromRight
import io.horizontalsystems.bankwallet.entities.Address
import io.horizontalsystems.bankwallet.entities.Wallet
import io.horizontalsystems.bankwallet.modules.address.AddressParserModule
import io.horizontalsystems.bankwallet.modules.address.AddressParserViewModel
import io.horizontalsystems.bankwallet.modules.address.HSAddressCell
import io.horizontalsystems.bankwallet.modules.address.HSAddressInput
import io.horizontalsystems.bankwallet.modules.amount.AmountInputModeViewModel
import io.horizontalsystems.bankwallet.modules.amount.HSAmountInput
import io.horizontalsystems.bankwallet.modules.availablebalance.AvailableBalance
import io.horizontalsystems.bankwallet.modules.hodler.HSHodlerInput
import io.horizontalsystems.bankwallet.modules.send.AddressRiskyBottomSheetAlert
import io.horizontalsystems.bankwallet.modules.send.evm.confirmation.SendEvmConfirmationFragment
import io.horizontalsystems.bankwallet.modules.send.SendScreen
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.bankwallet.ui.compose.components.ButtonPrimaryYellow
import io.horizontalsystems.bankwallet.ui.compose.components.CellUniversalLawrenceSection
import io.horizontalsystems.bankwallet.ui.compose.components.InfoText
import io.horizontalsystems.bankwallet.ui.compose.components.VSpacer
import io.horizontalsystems.bankwallet.ui.compose.ComposeAppTheme
import io.horizontalsystems.core.helpers.HudHelper
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.walletkit.core.providers.Translator
import io.horizontalsystems.walletkit.entities.Address
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.helpers.HudHelper
import io.horizontalsystems.walletkit.modules.address.AddressParserModule
import io.horizontalsystems.walletkit.modules.address.AddressParserViewModel
import io.horizontalsystems.walletkit.modules.address.HSAddressCell
import io.horizontalsystems.walletkit.modules.amount.AmountInputModeViewModel
import io.horizontalsystems.walletkit.modules.amount.HSAmountInput
import io.horizontalsystems.walletkit.modules.availablebalance.AvailableBalance
import io.horizontalsystems.walletkit.modules.nav3.HSNavigation
import io.horizontalsystems.walletkit.modules.nav3.HSPage
import io.horizontalsystems.walletkit.modules.send.AddressRiskySheet
import io.horizontalsystems.walletkit.modules.send.evm.confirmation.SendEvmConfirmationPage
import io.horizontalsystems.walletkit.modules.send.SendScreen
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.ui.compose.components.ButtonPrimaryYellow
import io.horizontalsystems.walletkit.ui.compose.components.VSpacer
import java.math.BigDecimal
import kotlin.reflect.KClass

@Composable
fun SendEvmScreen(
    title: String,
    navigation: HSNavigation,
    amountInputModeViewModel: AmountInputModeViewModel,
    viewModel: SendEvmViewModel,
    address: Address,
    wallet: Wallet,
    amount: BigDecimal?,
    hideAddress: Boolean,
    riskyAddress: Boolean,
    sendEntryPointDestId: KClass<out HSPage>,
) {
    val uiState = viewModel.uiState

    val availableBalance = uiState.availableBalance
    val amountCaution = uiState.amountCaution
    val proceedEnabled = uiState.canBeSend
    val amountInputType = amountInputModeViewModel.inputType

    val lockTimeIntervals = viewModel.lockTimeIntervals
    val lockTimeEnabled = viewModel.isLockTimeEnabled
    val lockTimeInterval = uiState.lockTimeInterval

    val paymentAddressViewModel = viewModel<AddressParserViewModel>(
        factory = AddressParserModule.Factory(wallet.token, amount)
    )
    val amountUnique = paymentAddressViewModel.amountUnique
    val view = LocalView.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    SendScreen(
        title = title,
        onBack = { navigation.removeLastOrNull() }
    ) {
        VSpacer(16.dp)
        if (uiState.showAddressInput) {
            HSAddressCell(
                title = stringResource(R.string.Send_Confirmation_To),
                value = uiState.address.hex,
                riskyAddress = riskyAddress,
            ) {
                navigation.removeLastOrNull()
            }
            VSpacer(16.dp)
        }

            HSAmountInput(
                modifier = Modifier.padding(horizontal = 16.dp),
                focusRequester = focusRequester,
                availableBalance = availableBalance,
                caution = amountCaution,
                coinCode = wallet.coin.code,
                coinDecimal = viewModel.coinMaxAllowedDecimals,
                fiatDecimal = viewModel.fiatMaxAllowedDecimals,
                onClickHint = {
                    amountInputModeViewModel.onToggleInputType()
                },
                onValueChange = {
                    viewModel.onEnterAmount(it)
                },
                inputType = amountInputType,
                rate = viewModel.coinRate,
                amountUnique = amountUnique
            )
            if (uiState.lockAmountError) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    modifier = Modifier.padding(start = 16.dp),
                    text = stringResource(id = R.string.Safe_Four_Vote_Amount_Error),
                    color = ComposeAppTheme.colors.redD,
                    style = ComposeAppTheme.typography.caption,
                    maxLines = 1,
                )
            }

        VSpacer(8.dp)
        AvailableBalance(
            coinCode = wallet.coin.code,
            coinDecimal = viewModel.coinMaxAllowedDecimals,
            fiatDecimal = viewModel.fiatMaxAllowedDecimals,
            availableBalance = availableBalance,
            amountInputType = amountInputType,
            rate = viewModel.coinRate
        )

        if (lockTimeEnabled) {
            Spacer(Modifier.height(32.dp))
            CellUniversalLawrenceSection(
                listOf {
                    HSHodlerInput(
                        lockTimeIntervals = lockTimeIntervals,
                        lockTimeInterval = lockTimeInterval,
                        onSelect = {
                            viewModel.onEnterLockTimeInterval(it)
                        }
                    )
                }
            )
            InfoText(
                text = stringResource(R.string.Send_Safe_Four_Hodler_Description),
            )
        }

        uiState.approveState?.let {
            if (lockTimeInterval != null && uiState.approveState.needApprove && !uiState.approveState.approveSuccess) {
                ButtonPrimaryYellow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    title = stringResource(uiState.approveState.hint),
                    onClick = {
                        if (uiState.approveState.canApprove) {
                            viewModel.approve()
                        }
                    },
                    enabled = uiState.approveState.canApprove
                )
            }
        }

        val forResult = navigation.slideFromBottomForResult<AddressRiskySheet.Result>(
            {
                AddressRiskySheet(
                    AddressRiskySheet.Input(
                        alertText = Translator.getString(R.string.Send_RiskyAddress_AlertText)
                    )
                )
            }
        ) {
            openSendConfirm(
                viewModel,
                navigation,
                sendEntryPointDestId
            )
        }

        ButtonPrimaryYellow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            title = stringResource(R.string.Button_Next),
            onClick = {
                val sendData = viewModel.getSendData() ?: return@ButtonPrimaryYellow
                if (!viewModel.hasConnection()) {
                    HudHelper.showErrorMessage(view, R.string.Hud_Text_NoInternet)
                } else if (riskyAddress) {
                    keyboardController?.hide()
                    forResult()
                } else {
                    openSendConfirm(
                        viewModel,
                        navigation,
                        sendEntryPointDestId
                    )
                }
            },
            enabled = proceedEnabled
        )
    }
}

private fun openSendConfirm(
    viewModel: SendEvmViewModel,
    navigation: HSNavigation,
    sendEntryPointDestId: KClass<out HSPage>
) {
    val blockchainType = viewModel.wallet.token.blockchainType
    viewModel.getSendData()?.let {
        navigation.slideFromRight(
            SendEvmConfirmationPage(SendEvmConfirmationPage.Input(
                sendData = it,
                blockchainType = blockchainType,
                sendEntryPointDestId = sendEntryPointDestId
            ))
        )
    }
}
