package io.horizontalsystems.walletkit.modules.settings.security.fallbackblock

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.modules.nav3.HSNavigation
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.walletkit.ui.compose.components.CellUniversalLawrenceSection
import io.horizontalsystems.walletkit.ui.compose.components.TextImportantWarning
import io.horizontalsystems.walletkit.ui.compose.components.body_leah
import io.horizontalsystems.walletkit.ui.extensions.BottomSheetHeader
import io.horizontalsystems.walletkit.ui.extensions.HSBottomSheet
import io.horizontalsystems.walletkit.uiv3.components.controls.ButtonStyle
import io.horizontalsystems.walletkit.uiv3.components.controls.ButtonVariant
import io.horizontalsystems.walletkit.uiv3.components.controls.HSButton
import kotlinx.serialization.Serializable

@Serializable
data class FallbackBlockSelectSheet(
    val coinName: String,
    val blockchainTypeUid: String,
    val iconRes: Int,
) : HSBottomSheet() {

    @Composable
    override fun GetContent(navigation: HSNavigation) {
        val viewModel = viewModel<FallbackBlockViewModel>(factory = FallbackBlockModule.Factory())
        BottomSheetHeader(
            iconPainter = painterResource(R.drawable.ic_back),
            title = stringResource(R.string.fallback_block, coinName),
            onCloseClick = { navigation.removeLastOrNull() },
            iconTint = ColorFilter.tint(ComposeAppTheme.colors.jacob)
        ) {
            Spacer(Modifier.height(12.dp))
            CellUniversalLawrenceSection(viewModel.itemsTime, showFrame = true) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable {
                            navigation.slideFromBottom(
                                FallbackBlockConfirmSheet(
                                    coinName = coinName,
                                    blockchainTypeUid = blockchainTypeUid,
                                    iconRes = iconRes,
                                    year = item.year,
                                    month = item.month,
                                )
                            )
                        }
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(modifier = Modifier.width(16.dp))
                    body_leah(text = stringResource(item.nameRes))
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(44.dp))
        }
    }
}

@Serializable
data class FallbackBlockConfirmSheet(
    val coinName: String,
    val blockchainTypeUid: String,
    val iconRes: Int,
    val year: Int,
    val month: Int,
) : HSBottomSheet() {

    @Composable
    override fun GetContent(navigation: HSNavigation) {
        val viewModel = viewModel<FallbackBlockViewModel>(factory = FallbackBlockModule.Factory())
        BottomSheetHeader(
            iconPainter = painterResource(iconRes),
            title = stringResource(R.string.fallback_block_alert_title, coinName),
            onCloseClick = { navigation.removeLastOrNull() },
            iconTint = ColorFilter.tint(ComposeAppTheme.colors.jacob)
        ) {
            TextImportantWarning(
                title = stringResource(R.string.fallback_block_title),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                text = stringResource(R.string.fallback_Warning)
            )
            Spacer(Modifier.height(8.dp))
            HSButton(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, top = 12.dp, end = 24.dp),
                title = stringResource(R.string.Alert_fallback),
                onClick = {
                    val blockchain = viewModel.items
                        .firstOrNull { it.blockchain.type.uid == blockchainTypeUid }
                        ?.blockchain
                    if (blockchain != null) {
                        viewModel.fallback(blockchain, year, month)
                    }
                    navigation.removeLastOrNull()
                    if (navigation.backStack.lastOrNull() is FallbackBlockSelectSheet) {
                        navigation.removeLastOrNull()
                    }
                }
            )
            HSButton(
                variant = ButtonVariant.Secondary,
                style = ButtonStyle.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, top = 12.dp, end = 24.dp),
                title = stringResource(R.string.Alert_fallback_Cancel),
                onClick = { navigation.removeLastOrNull() }
            )
            Spacer(Modifier.height(32.dp))
        }
    }
}
