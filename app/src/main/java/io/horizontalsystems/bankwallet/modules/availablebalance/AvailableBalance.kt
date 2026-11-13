package io.horizontalsystems.bankwallet.modules.availablebalance

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.walletkit.modules.amount.AmountInputType
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import java.math.BigDecimal

@Composable
fun AvailableBalance(
    coinCode: String,
    coinDecimal: Int,
    fiatDecimal: Int,
    availableBalance: BigDecimal?,
    amountInputType: AmountInputType,
    rate: BigDecimal?,
) {
    val balanceText = availableBalance?.let {
        when (amountInputType) {
            AmountInputType.COIN -> App.numberFormatter.formatCoinFull(it, coinCode, coinDecimal)
            AmountInputType.CURRENCY -> rate?.let { r ->
                App.numberFormatter.formatFiatFull(it.multiply(r), App.currencyManager.baseCurrency.symbol)
            } ?: App.numberFormatter.formatCoinFull(it, coinCode, coinDecimal)
        }
    } ?: "---"

    Text(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        text = stringResource(R.string.Send_Available, balanceText),
        style = ComposeAppTheme.typography.caption,
        color = ComposeAppTheme.colors.grey,
    )
}