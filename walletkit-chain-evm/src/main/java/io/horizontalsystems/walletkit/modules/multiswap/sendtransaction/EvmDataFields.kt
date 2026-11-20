package io.horizontalsystems.walletkit.modules.multiswap.sendtransaction

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.modules.multiswap.QuoteInfoRow
import io.horizontalsystems.walletkit.modules.multiswap.ui.DataField
import io.horizontalsystems.walletkit.modules.nav3.HSNavigation
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.walletkit.uiv3.components.cell.hs

/** Safe4 TimeLock days applied to the transfer. */
data class DataFieldEvmTimeLock(val days: Int) : DataField {
    @Composable
    override fun GetContent(navigation: HSNavigation) {
        QuoteInfoRow(
            title = stringResource(R.string.Send_TimeLock),
            value = stringResource(R.string.Period_Days, days.toString())
                .hs(ComposeAppTheme.colors.leah),
        )
    }
}
