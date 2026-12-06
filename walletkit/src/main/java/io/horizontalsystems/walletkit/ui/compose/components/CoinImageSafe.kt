package io.horizontalsystems.walletkit.ui.compose.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import io.horizontalsystems.marketkit.SafeExtend.isSafeCoin
import io.horizontalsystems.marketkit.SafeExtend.isSafeFourCustomCoin
import io.horizontalsystems.marketkit.SafeExtend.isSafeIcon
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.core.Src20LogoResolver

@Composable
fun CoinImageSafe(
    uid: String,
    iconUrl: String?,
    placeholder: Int?,
    modifier: Modifier = Modifier,
) {
    // SRC20 / custom Safe4 tokens: prefer MMKV / Coin.image over the generic SAFE glyph.
    if (uid.isSafeFourCustomCoin()) {
        val resolved = Src20LogoResolver.resolve(uid)?.takeIf { it.isNotBlank() }
            ?: iconUrl?.takeIf { it.isRealLogoUrl() }
        if (!resolved.isNullOrBlank()) {
            HsImage(
                url = resolved,
                placeholder = placeholder ?: R.drawable.ic_safe_20,
                modifier = modifier,
            )
            return
        }
        Image(
            painter = painterResource(R.drawable.ic_safe_20),
            contentDescription = null,
            modifier = modifier.clip(CircleShape)
        )
        return
    }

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

private fun String.isRealLogoUrl(): Boolean {
    if (isBlank() || isSafeIcon()) return false
    return startsWith("http") || startsWith("file:") || startsWith("content:")
}
