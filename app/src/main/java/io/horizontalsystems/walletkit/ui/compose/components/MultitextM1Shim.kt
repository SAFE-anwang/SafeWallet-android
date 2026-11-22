package io.horizontalsystems.walletkit.ui.compose.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun MultitextM1(
    modifier: Modifier = Modifier,
    title: @Composable () -> Unit,
    subtitle: @Composable () -> Unit,
) {
    Column(modifier = modifier) {
        title()
        subtitle()
    }
}
