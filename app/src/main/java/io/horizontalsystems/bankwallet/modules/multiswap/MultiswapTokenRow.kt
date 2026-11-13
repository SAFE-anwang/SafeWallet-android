package io.horizontalsystems.bankwallet.modules.multiswap

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.horizontalsystems.walletkit.entities.Currency
import io.horizontalsystems.marketkit.models.Token
import java.math.BigDecimal

@Composable
fun TokenRow(
    token: Token,
    amount: BigDecimal?,
    fiatAmount: BigDecimal?,
    currency: Currency,
    borderTop: Boolean = false,
    title: String? = null,
    amountColor: Color? = null,
) = io.horizontalsystems.walletkit.modules.multiswap.TokenRow(
    token = token,
    amount = amount,
    fiatAmount = fiatAmount,
    currency = currency,
)

@Composable
fun TokenRowUnlimited(
    token: Token,
    borderTop: Boolean = false,
    title: String? = null,
    amountColor: Color? = null,
) = io.horizontalsystems.walletkit.modules.multiswap.TokenRow(
    token = token,
    amount = null,
    fiatAmount = null,
    currency = io.horizontalsystems.walletkit.core.App.currencyManager.baseCurrency,
)
