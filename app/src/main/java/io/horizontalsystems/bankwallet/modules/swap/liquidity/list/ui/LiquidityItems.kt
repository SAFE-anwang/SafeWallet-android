package io.horizontalsystems.bankwallet.modules.swap.liquidity.list.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.walletkit.modules.rateapp.RateAppModule
import io.horizontalsystems.walletkit.modules.rateapp.RateAppViewModel
import io.horizontalsystems.bankwallet.modules.swap.liquidity.list.LiquidityListViewModel
import io.horizontalsystems.bankwallet.modules.swap.liquidity.list.LiquidityUiState
import io.horizontalsystems.bankwallet.modules.swap.liquidity.list.LiquidityViewItem
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.walletkit.ui.compose.HSSwipeRefresh
import io.horizontalsystems.walletkit.ui.compose.components.*
import io.horizontalsystems.core.helpers.HudHelper

@Composable
fun NoteError(
    modifier: Modifier = Modifier,
    text: String,
    onClick: (() -> Unit)
) {
    Note(
        modifier = modifier.clickable(onClick = onClick),
        text = text,
        title = stringResource(id = R.string.AccountRecovery_Note),
        icon = R.drawable.ic_attention_20,
        borderColor = ComposeAppTheme.colors.lucian,
        backgroundColor = ComposeAppTheme.colors.red20,
        textColor = ComposeAppTheme.colors.lucian,
        iconColor = ComposeAppTheme.colors.lucian
    )
}

@Composable
fun Note(
    modifier: Modifier = Modifier,
    text: String,
    title: String,
    @DrawableRes icon: Int,
    iconColor: Color,
    borderColor: Color,
    backgroundColor: Color,
    textColor: Color,
    onClose: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .background(backgroundColor)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                painter = painterResource(id = icon),
                contentDescription = null,
                tint = iconColor
            )
            Text(
                modifier = Modifier.weight(1f),
                text = title,
                color = textColor,
                style = ComposeAppTheme.typography.subheadB
            )
            onClose?.let {
                HsIconButton(
                    modifier = Modifier.size(20.dp),
                    onClick = onClose
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_close),
                        tint = iconColor,
                        contentDescription = null,
                    )
                }
            }
        }
        if (text.isNotEmpty()) {
            subhead2_leah(text = text)
        }
    }
}

@Composable
fun LiquidityItems(
    liquidityViewItems: List<LiquidityViewItem>,
    viewModel: LiquidityListViewModel,
    navController: NavController,
    uiState: LiquidityUiState,
    removeCallback: (Int, LiquidityViewItem) -> Unit
) {
    val rateAppViewModel = viewModel<RateAppViewModel>(
        factory = io.horizontalsystems.walletkit.modules.rateapp.RateAppModule.Factory(),
    )
    DisposableEffect(true) {
        rateAppViewModel.onBalancePageActive()
        onDispose {
            rateAppViewModel.onBalancePageInactive()
        }
    }

    Column {
        Wallets(liquidityViewItems, viewModel, navController, uiState, removeCallback)
    }
}

@Composable
fun Wallets(
    liquidityViewItems: List<LiquidityViewItem>,
    viewModel: LiquidityListViewModel,
    navController: NavController,
    uiState: LiquidityUiState,
    removeCallback: (Int, LiquidityViewItem) -> Unit
) {
    var revealedCardId by remember { mutableStateOf<Int?>(null) }

    val listState = rememberSaveable(
        saver = LazyListState.Saver
    ) {
        LazyListState()
    }

    HSSwipeRefresh(
        refreshing = uiState.isRefreshing,
        onRefresh = {
            viewModel.refresh()
        }
    ) {
        LazyColumn(
            modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ComposeAppTheme.colors.lawrence),
            state = listState,
            contentPadding = PaddingValues(top = 8.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(liquidityViewItems, key = { _, item ->
                if (item.isV3 && item.tokenId != null) {
                    item.tokenId.hashCode()
                } else {
                    item.walletA.hashCode().or(item.walletB.hashCode())
                }
            }) { index, item ->
                if (item.isV3) {
                    LiquidityV3Card(
                        index,
                        viewItem = item,
                        viewModel = viewModel,
                        navController = navController,
                        removeCallback = removeCallback
                    )
                } else {
                    LiquidityCardSwipable(
                        index,
                        viewItem = item,
                        viewModel = viewModel,
                        navController = navController,
                        revealed = revealedCardId == item.walletA.hashCode().or(item.walletB.hashCode()),
                        onReveal = { walletHashCode ->
                            if (revealedCardId != walletHashCode) {
                                revealedCardId = walletHashCode
                            }
                        },
                        onConceal = {
                            revealedCardId = null
                        },
                        removeCallback = removeCallback
                    )
                }
            }
        }
    }
}


