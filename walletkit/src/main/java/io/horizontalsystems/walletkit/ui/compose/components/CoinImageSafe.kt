package io.horizontalsystems.walletkit.ui.compose.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import io.horizontalsystems.marketkit.SafeExtend.isSafeCoin
import io.horizontalsystems.marketkit.SafeExtend.isSafeIcon
import io.horizontalsystems.walletkit.R

@Composable
fun CoinImageSafe(
    uid: String,
    iconUrl: String?,
    placeholder: Int?,
    modifier: Modifier = Modifier,
) {
    if (uid.isSafeCoin() || iconUrl.isSafeIcon()) {
        Image(
            painter = painterResource(R.drawable.ic_safe_20),
            contentDescription = null,
            modifier = modifier.clip(CircleShape)
        )
    } else {
        HsImage(
            url = iconUrl,
            placeholder = placeholder,
            modifier = modifier,
        )
    }
}