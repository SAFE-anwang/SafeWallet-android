package io.horizontalsystems.bankwallet.modules.swap.liquidity.list

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.navGraphViewModels
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.core.findNavController
import io.horizontalsystems.walletkit.CustomSnackbar
import io.horizontalsystems.walletkit.SnackbarDuration
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.BaseFragment
import io.horizontalsystems.walletkit.helpers.HudHelper
import io.horizontalsystems.walletkit.modules.send.SendResult
import io.horizontalsystems.bankwallet.modules.swap.liquidity.list.ui.RemoveLiquidityCard
import io.horizontalsystems.bankwallet.modules.swap.liquidity.list.ui.RemoveLiquidityV3Card
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.walletkit.ui.compose.TranslatableString
import io.horizontalsystems.walletkit.ui.compose.components.*
import io.horizontalsystems.walletkit.ui.extensions.ConfirmationDialog

class RemoveLiquidityFragment : BaseFragment() {

    val mainViewModel by navGraphViewModels<LiquidityListViewModel>(R.id.listLiquidity) {
        LiquidityListModule.Factory()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnLifecycleDestroyed(viewLifecycleOwner)
            )
            try {
                setContent {
                    ComposeAppTheme {
                        RemoveLiquidityForAccount(
                            findNavController(),
                            mainViewModel
                        ) { index, item ->
                            if (mainViewModel.amountCaution == null) {
                                confirm(index, item, mainViewModel)
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                Toast.makeText(
                    App.instance, t.message ?: t.javaClass.simpleName, Toast.LENGTH_SHORT
                ).show()
                findNavController().popBackStack()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mainViewModel.reset()
    }

    private fun confirm(index: Int, item: LiquidityViewItem, mainViewModel: LiquidityListViewModel) {
        ConfirmationDialog.show(
            title = getString(R.string.liquidity_remove_title),
            warningText = getString(R.string.Liquidity_Remove_Confirm),
            actionButtonTitle = getString(R.string.Liquidity_Remove_Confirm_OK),
            transparentButtonTitle = getString(R.string.Liquidity_Remove_Confirm_Cancel),
            fragmentManager = childFragmentManager,
            listener = object : ConfirmationDialog.Listener {
                override fun onActionButtonClick() {
                    if (item.isV3) {
                        mainViewModel.removeV3Liquidity(index, item)
                    } else {
                        mainViewModel.removeLiquidity(index, item.walletA, item.addressA, item.walletB, item.addressB)
                    }
                }

                override fun onTransparentButtonClick() {

                }

                override fun onCancelButtonClick() {

                }
            }
        )
    }

}


@Composable
fun RemoveLiquidityForAccount(
    navController: NavController,
    viewModel: LiquidityListViewModel,
    removeCallback: (Int, LiquidityViewItem) -> Unit
) {
    val view = LocalView.current
    val sendResult = viewModel.removeSendResult
    var snackbarInProcess by remember { mutableStateOf<CustomSnackbar?>(null) }

    when (val result = sendResult) {
        SendResult.Sending -> {
            if (snackbarInProcess == null) {
                snackbarInProcess = HudHelper.showInProcessMessage(
                    view,
                    R.string.Send_Sending,
                    SnackbarDuration.INDEFINITE
                )
            }
        }
        is SendResult.Sent -> {
            snackbarInProcess?.dismiss()
            snackbarInProcess = null
            HudHelper.showSuccessMessage(
                view,
                R.string.Hud_Text_Done,
                SnackbarDuration.LONG
            )
            viewModel.clearRemoveSendResult()
            Handler(Looper.getMainLooper()).postDelayed({
                navController.popBackStack(R.id.listLiquidity, true)
            }, 1200)
        }
        is SendResult.Failed -> {
            snackbarInProcess?.dismiss()
            snackbarInProcess = null
            HudHelper.showErrorMessage(view, result.caution.s.toString())
            viewModel.clearRemoveSendResult()
        }
        null -> Unit
    }

    DisposableEffect(Unit) {
        onDispose {
            snackbarInProcess?.dismiss()
        }
    }

    val isSending = sendResult is SendResult.Sending

    Surface(color = ComposeAppTheme.colors.tyler) {
        Column {
            AppBar(
                title = stringResource(R.string.liquidity_remove_title),
                menuItems = listOf(
                    MenuItem(
                        title = TranslatableString.ResString(R.string.Button_Close),
                        icon = R.drawable.ic_close,
                        onClick = {
                            navController.popBackStack()
                        }
                    )
                )
            )

            val uiState = viewModel.uiState
            val tempItem = viewModel.tempItem!!

            if (tempItem.isV3) {
                RemoveLiquidityV3Card(
                    viewItem = tempItem
                )
            } else {
                RemoveLiquidityCard(
                    viewItem = tempItem
                )
            }

            Spacer(modifier = Modifier.padding(top = 8.dp))

            Spacer(modifier = Modifier.width(8.dp))

            PercentBar(
                modifier = Modifier.align(Alignment.Start),
                select = uiState.selectPercent,
                enabled = !isSending,
            ) {
                viewModel.setRemovePercent(it)
            }
            Row(
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
            ) {
                ButtonPrimaryYellow(
                        modifier = Modifier.weight(1f),
                        title = stringResource(R.string.liquidity_remove_title),
                        onClick = {
                            removeCallback.invoke(viewModel.tempIndex!!, tempItem)
                        },
                        enabled = !isSending
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            VSpacer(32.dp)
        }
    }
}


@Composable
private fun PercentBar(
        modifier: Modifier = Modifier,
        select: Int = 25,
        percents: List<Int> = listOf(25, 50, 75, 100),
        enabled: Boolean = true,
        onClick: (Int) -> Unit
) {
    Box(modifier = modifier) {
        BoxTyler44(borderTop = true) {
            Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceAround
            ) {
                percents.forEach { percent ->
                    val buttonColors = if (percent == select) {
                        SecondaryButtonDefaults.buttonColors(backgroundColor = ComposeAppTheme.colors.yellowD)
                    } else {
                        SecondaryButtonDefaults.buttonColors()
                    }
                    ButtonSecondary(
                            onClick = { if (enabled) onClick.invoke(percent) },
                            buttonColors = buttonColors,
                            enabled = enabled,
                    ) {
                        subhead1_leah(text = "$percent%")
                    }
                }
            }
        }
    }
}
