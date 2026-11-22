package io.horizontalsystems.walletkit.modules.send.evm.v2

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.core.chain.SendChainSettings
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.modules.hodler.HSHodlerInput
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.walletkit.ui.compose.components.CellUniversalLawrenceSection
import io.horizontalsystems.walletkit.ui.compose.components.InfoText
import io.horizontalsystems.walletkit.ui.compose.components.VSpacer
import java.math.BigDecimal

/**
 * Safe4 TimeLock block on the send form, ported from safewallet3 [SendEvmScreen].
 */
@Composable
fun Safe4SendFormTimeLock(
    wallet: Wallet,
    settings: EvmSendSettings?,
    amount: BigDecimal?,
    isPrivateSend: Boolean,
    onChangeSettings: (SendChainSettings?) -> Unit,
) {
    if (!EvmSendSettings.timeLockSupported(wallet.token) || isPrivateSend) return

    val current = settings ?: EvmSendSettings()
    val lockAmountError = EvmSendSettings.lockAmountTooSmall(amount, current)

    VSpacer(16.dp)
    CellUniversalLawrenceSection(
        listOf {
            HSHodlerInput(
                lockTimeIntervals = EvmSendSettings.lockTimeIntervals(),
                lockTimeInterval = current.lockTimeInterval,
                onSelect = {
                    onChangeSettings(current.copy(lockTimeInterval = it))
                }
            )
        }
    )
    InfoText(
        text = stringResource(R.string.Send_Safe_Four_Hodler_Description),
    )
    if (lockAmountError) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            modifier = Modifier.padding(start = 16.dp),
            text = stringResource(id = R.string.Safe_Four_Vote_Amount_Error),
            color = ComposeAppTheme.colors.redD,
            style = ComposeAppTheme.typography.caption,
            maxLines = 1,
        )
    }
}
