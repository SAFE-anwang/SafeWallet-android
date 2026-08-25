package io.horizontalsystems.walletkit.ui.compose.components

import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter

import coil.imageLoader
import io.horizontalsystems.marketkit.SafeExtend.isSafeCoin
import io.horizontalsystems.walletkit.core.alternativeImageUrl
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.iconPlaceholder
import io.horizontalsystems.walletkit.core.imagePlaceholder
import io.horizontalsystems.walletkit.core.imageUrl
import io.horizontalsystems.walletkit.modules.market.Value
import io.horizontalsystems.walletkit.modules.safe4.src20.SyncSafe4Tokens
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.marketkit.models.Coin
import io.horizontalsystems.marketkit.models.Token
import java.math.BigDecimal
import kotlin.math.log

@Composable
fun diffColor(value: BigDecimal?) : Color {
    val diff = value ?: BigDecimal.ZERO
    return when {
        diff.signum() == 0 -> ComposeAppTheme.colors.grey
        diff.signum() >= 0 -> ComposeAppTheme.colors.remus
        else -> ComposeAppTheme.colors.lucian
    }
}

@Composable
fun formatValueAsDiff(value: Value): String =
    App.numberFormatter.formatValueAsDiff(value)

@Composable
fun diffText(diff: BigDecimal?): String {
    if (diff == null) return ""
    val sign = when {
        diff == BigDecimal.ZERO -> ""
        diff >= BigDecimal.ZERO -> "+"
        else -> "-"
    }
    return App.numberFormatter.format(diff.abs(), 0, 2, sign, "%")
}

@Composable
fun CoinImage(
    coin: Coin?,
    modifier: Modifier,
    colorFilter: ColorFilter? = null
) = HsImage(
    url = coin?.imageUrl,
    alternativeUrl = coin?.alternativeImageUrl,
    placeholder = coin?.imagePlaceholder,
    modifier = modifier.clip(CircleShape),
    colorFilter = colorFilter
)

@Composable
fun CoinImage(
    token: Token?,
    modifier: Modifier,
    colorFilter: ColorFilter? = null
) = HsImageCircle(
    modifier,
    token?.coin?.imageUrl,
    token?.coin?.alternativeImageUrl,
    token?.iconPlaceholder,
    colorFilter
)

@Composable
fun HsImageCircle(
    modifier: Modifier,
    url: String?,
    alternativeUrl: String? = null,
    placeholder: Int? = null,
    colorFilter: ColorFilter? = null
) {
    HsImage(
        url = url,
        alternativeUrl = alternativeUrl,
        placeholder = placeholder,
        modifier = modifier.clip(CircleShape),
        colorFilter = colorFilter
    )
}

@Composable
fun HsImage(
    url: String?,
    alternativeUrl: String? = null,
    placeholder: Int? = null,
    modifier: Modifier,
    colorFilter: ColorFilter? = null
) {
    val fallback = placeholder ?: R.drawable.coin_placeholder

    when {
        url != null -> Image(
            painter = rememberAsyncImagePainter(
                model = url,
                placeholder = painterResource(fallback),
                error = alternativeUrl?.let {
                    rememberAsyncImagePainter(
                        model = it,
                        placeholder = painterResource(fallback),
                        error = painterResource(fallback)
                    )
                } ?: painterResource(fallback),
                onError = {

                }
            ),
            contentDescription = null,
            modifier = modifier
                .background(Color.White, CircleShape)
                .clip(CircleShape),
            colorFilter = colorFilter,
            contentScale = ContentScale.FillBounds,
        )

        else -> Image(
            painter = painterResource(fallback),
            contentDescription = null,
            modifier = modifier,
            colorFilter = colorFilter
        )
    }
}

@Composable
fun CoinImageSafe(
    uid: String,
    iconUrl: String?,
    placeholder: Int? = null,
    colorFilter: ColorFilter? = null,
    size: Dp = 32.dp,
    modifier: Modifier = Modifier
) {
    Log.d("CoinImageSafe", "iconUrl: $iconUrl")
    if (uid.isSafeCoin()) {
        val logo = SyncSafe4Tokens.getLogo(uid)
        if (!logo.isNullOrEmpty()) {
            HsImage(
                url = logo,
                placeholder = placeholder,
                modifier = modifier
                    .size(size),
                colorFilter = colorFilter
            )
        } else if (iconUrl?.isNotEmpty() == true && !iconUrl.endsWith("/safe4-coin@3x.png") && !iconUrl.endsWith("/safe-coin@3x.png")) {
            HsImage(
                url = iconUrl,
                placeholder = placeholder,
                modifier = modifier
                    .size(size).clip(CircleShape),
                colorFilter = colorFilter
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.logo_safe_24),
                contentDescription = null,
                modifier = modifier
                    .size(size),
                colorFilter = colorFilter
            )
        }
    } else {
        HsImage(
            url = iconUrl,
            placeholder = placeholder,
            modifier = Modifier
                .size(size),
            colorFilter = colorFilter,
        )
    }
}

@Composable
fun CoinImageSafe(
    uid: String,
    painter: Painter,
    placeholder: Int? = null,
    colorFilter: ColorFilter? = null,
    size: Dp = 32.dp,
    modifier: Modifier = Modifier
) {
    if (uid.isSafeCoin()) {
        val logo = SyncSafe4Tokens.getLogo(uid)
        if (!logo.isNullOrEmpty()) {
            HsImage(
                url = logo,
                placeholder = placeholder,
                modifier = modifier
                    .size(size),
                colorFilter = colorFilter
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.logo_safe_24),
                contentDescription = null,
                modifier = modifier
                    .size(size),
                colorFilter = colorFilter
            )
        }
    } else {
        Image(
            painter = painter,
            contentDescription = null,
            modifier = modifier
                .size(size),
            colorFilter = colorFilter
        )
    }
}

@Composable
fun NftIcon(
    modifier: Modifier = Modifier,
    iconUrl: String?,
    placeholder: Int? = null,
    colorFilter: ColorFilter? = null
) {
    val fallback = placeholder ?: R.drawable.ic_platform_placeholder_24
    when {
        iconUrl != null -> Image(
            painter = rememberAsyncImagePainter(
                model = iconUrl,
                error = painterResource(fallback)
            ),
            contentDescription = null,
            modifier = modifier
                .clip(RoundedCornerShape(8.dp))
                .size(32.dp),
            colorFilter = colorFilter,
            contentScale = ContentScale.Crop
        )

        else -> Image(
            painter = painterResource(fallback),
            contentDescription = null,
            modifier = modifier.size(32.dp),
            colorFilter = colorFilter
        )
    }
}
