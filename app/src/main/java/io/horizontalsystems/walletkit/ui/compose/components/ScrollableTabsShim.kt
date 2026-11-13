package io.horizontalsystems.walletkit.ui.compose.components

import androidx.compose.runtime.Composable
import io.horizontalsystems.bankwallet.ui.compose.components.TabItem as BwTabItem

@Composable
fun <T> ScrollableTabs(tabs: List<BwTabItem<T>>, onClick: (T) -> Unit) =
    io.horizontalsystems.bankwallet.ui.compose.components.ScrollableTabs(tabs, onClick)
