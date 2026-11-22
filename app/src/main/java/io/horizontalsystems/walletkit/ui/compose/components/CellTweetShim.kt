package io.horizontalsystems.walletkit.ui.compose.components

import androidx.compose.runtime.Composable
import io.horizontalsystems.bankwallet.modules.coin.tweets.TweetViewItem
import io.horizontalsystems.bankwallet.ui.compose.components.CellTweet as BwCellTweet

@Composable
fun CellTweet(tweet: TweetViewItem, onClick: (TweetViewItem) -> Unit) =
    BwCellTweet(tweet, onClick)