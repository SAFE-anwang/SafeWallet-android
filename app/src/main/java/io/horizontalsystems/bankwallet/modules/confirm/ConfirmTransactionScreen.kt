package io.horizontalsystems.bankwallet.modules.confirm

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import io.horizontalsystems.walletkit.modules.confirm.ConfirmTransactionScreen as WkConfirmTransactionScreen

@Composable
fun ConfirmTransactionScreen(
    title: String = "",
    initialLoading: Boolean = false,
    onClickBack: (() -> Unit)? = null,
    onClickFeeSettings: (() -> Unit)? = null,
    onClickSettings: (() -> Unit)? = null,
    onClickClose: (() -> Unit)? = null,
    onClickNonceSettings: (() -> Unit)? = null,
    onClickSlippageSettings: (() -> Unit)? = null,
    onClickRecipientSettings: (() -> Unit)? = null,
    buttonsSlot: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) = WkConfirmTransactionScreen(
    title = title.ifEmpty { androidx.compose.ui.res.stringResource(io.horizontalsystems.walletkit.R.string.Swap_Confirm_Title) },
    initialLoading = initialLoading,
    onClickBack = onClickBack ?: onClickClose,
    onClickFeeSettings = onClickFeeSettings ?: onClickSettings,
    onClickNonceSettings = onClickNonceSettings,
    onClickSlippageSettings = onClickSlippageSettings,
    onClickRecipientSettings = onClickRecipientSettings,
    buttonsSlot = buttonsSlot,
    content = content,
)
