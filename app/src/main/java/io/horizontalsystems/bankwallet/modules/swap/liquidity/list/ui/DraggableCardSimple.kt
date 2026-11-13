package io.horizontalsystems.bankwallet.modules.swap.liquidity.list.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun DraggableCardSimple(
    key: Int,
    isRevealed: Boolean,
    cardOffset: Float,
    onReveal: () -> Unit,
    onConceal: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier) {
        content()
    }
}