package io.horizontalsystems.walletkit.modules.send.evm.v2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.horizontalsystems.hodler.LockTimeInterval
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.core.stringResId
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.modules.hodler.HSHodlerInput
import io.horizontalsystems.walletkit.modules.nav3.HSNavigation
import io.horizontalsystems.walletkit.modules.nav3.HSPage
import io.horizontalsystems.walletkit.modules.send.v2.SendSettingsCard
import io.horizontalsystems.walletkit.modules.send.v2.SendViewModel
import io.horizontalsystems.walletkit.modules.send.v2.SendV2Page
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.walletkit.ui.compose.TranslatableString
import io.horizontalsystems.walletkit.ui.compose.components.InfoText
import io.horizontalsystems.walletkit.ui.compose.components.MenuItem
import io.horizontalsystems.walletkit.ui.compose.components.VSpacer
import io.horizontalsystems.walletkit.uiv3.components.HSScaffold
import io.horizontalsystems.walletkit.uiv3.components.menu.MenuGroup
import io.horizontalsystems.walletkit.uiv3.components.menu.MenuItemX
import kotlinx.serialization.Serializable

/**
 * Safe4 TimeLock settings behind the send screen's settings icon.
 * Mirrors safewallet3's send-page hodler control for the Send V2 stack.
 */
@Serializable
data class SendEvmSettingsPage(val wallet: Wallet) : HSPage() {

    @Composable
    override fun GetContent(navigation: HSNavigation) {
        val sendViewModel = navigation.viewModelForScreen<SendViewModel>(
            SendV2Page::class,
            SendViewModel.Factory(wallet),
        )
        val settings = sendViewModel.uiState.chainSettings as? EvmSendSettings ?: EvmSendSettings()
        val privateSend = sendViewModel.uiState.isPrivateSend
        val timeLockAvailable = EvmSendSettings.timeLockSupported(wallet.token) && !privateSend
        val modified = settings.lockTimeInterval != null

        var showLockTimeMenu by remember { mutableStateOf(false) }

        HSScaffold(
            title = stringResource(R.string.Send_Advanced),
            onBack = navigation::removeLastOrNull,
            menuItems = listOf(
                MenuItem(
                    title = TranslatableString.ResString(R.string.Button_Reset),
                    enabled = modified,
                    tint = ComposeAppTheme.colors.jacob,
                    onClick = { sendViewModel.onChangeChainSettings(null) },
                )
            )
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                VSpacer(12.dp)
                SendSettingsCard(
                    listOf {
                        HSHodlerInput(
                            lockTimeIntervals = EvmSendSettings.lockTimeIntervals(),
                            lockTimeInterval = settings.lockTimeInterval.takeIf { timeLockAvailable },
                            enabled = timeLockAvailable,
                            onSelect = {
                                sendViewModel.onChangeChainSettings(
                                    settings.copy(lockTimeInterval = it)
                                )
                            }
                        )
                    }
                )
                InfoText(
                    text = if (privateSend) {
                        stringResource(R.string.Send_Hodler_PrivateSendUnavailable)
                    } else {
                        stringResource(R.string.Send_Safe_Four_Hodler_Description)
                    }
                )
                Spacer(Modifier.height(32.dp))
            }

            if (showLockTimeMenu && timeLockAvailable) {
                val intervals: List<LockTimeInterval?> = EvmSendSettings.lockTimeIntervals()
                MenuGroup(
                    title = stringResource(R.string.Send_TimeLock),
                    items = intervals.map {
                        MenuItemX(stringResource(it.stringResId()), it == settings.lockTimeInterval, it)
                    },
                    onDismissRequest = { showLockTimeMenu = false },
                    onSelectItem = {
                        sendViewModel.onChangeChainSettings(settings.copy(lockTimeInterval = it))
                        showLockTimeMenu = false
                    }
                )
            }
        }
    }
}
