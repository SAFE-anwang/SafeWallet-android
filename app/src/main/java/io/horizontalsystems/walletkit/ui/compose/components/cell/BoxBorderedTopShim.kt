package io.horizontalsystems.walletkit.ui.compose.components.cell

import androidx.compose.runtime.Composable
import io.horizontalsystems.walletkit.uiv3.components.BoxBordered

@Composable
fun BoxBorderedTop(content: @Composable () -> Unit) {
    BoxBordered(top = true) {
        content()
    }
}
