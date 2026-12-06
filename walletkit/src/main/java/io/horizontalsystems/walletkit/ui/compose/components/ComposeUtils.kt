package io.horizontalsystems.walletkit.ui.compose.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.alternativeImageUrl
import io.horizontalsystems.walletkit.core.iconPlaceholder
import io.horizontalsystems.walletkit.core.imagePlaceholder
import io.horizontalsystems.walletkit.core.imageUrl
import io.horizontalsystems.walletkit.modules.market.Value
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.marketkit.SafeExtend.isSafeCoin
import io.horizontalsystems.marketkit.SafeExtend.isSafeFourCustomCoin
import io.horizontalsystems.marketkit.SafeExtend.isSafeIcon
import io.horizontalsystems.marketkit.models.Coin
import io.horizontalsystems.marketkit.models.Token
import io.horizontalsystems.walletkit.core.Src20LogoResolver
import java.math.BigDecimal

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
) {
    val customLogo = coin?.uid?.takeIf { it.isSafeFourCustomCoin() }?.let { uid ->
        Src20LogoResolver.resolve(uid)?.takeIf { it.isNotBlank() }
            ?: coin.image?.takeIf { it.isNotBlank() }
    }
    when {
        !customLogo.isNullOrBlank() -> HsImage(
            url = customLogo,
            alternativeUrl = coin?.alternativeImageUrl,
            placeholder = coin?.imagePlaceholder ?: R.drawable.ic_safe_20,
            modifier = modifier.clip(CircleShape),
            colorFilter = colorFilter
        )
        coin != null && coin.isSafeCoin() -> Image(
            painter = painterResource(R.drawable.ic_safe_20),
            contentDescription = null,
            modifier = modifier.clip(CircleShape),
            colorFilter = colorFilter
        )
        else -> HsImage(
            url = coin?.imageUrl,
            alternativeUrl = coin?.alternativeImageUrl,
            placeholder = coin?.imagePlaceholder,
            modifier = modifier.clip(CircleShape),
            colorFilter = colorFilter
        )
    }
}

@Composable
fun CoinImage(
    token: Token?,
    modifier: Modifier,
    colorFilter: ColorFilter? = null
) {
    val coin = token?.coin
    val customLogo = coin?.uid?.takeIf { it.isSafeFourCustomCoin() }?.let { uid ->
        Src20LogoResolver.resolve(uid)?.takeIf { it.isNotBlank() }
            ?: coin.image?.takeIf { it.isNotBlank() }
    }
    when {
        !customLogo.isNullOrBlank() -> HsImageCircle(
            modifier,
            customLogo,
            coin?.alternativeImageUrl,
            token?.iconPlaceholder ?: R.drawable.ic_safe_20,
            colorFilter
        )
        coin != null && coin.isSafeCoin() -> Image(
            painter = painterResource(R.drawable.ic_safe_20),
            contentDescription = null,
            modifier = modifier.clip(CircleShape),
            colorFilter = colorFilter
        )
        else -> HsImageCircle(
            modifier,
            coin?.imageUrl,
            coin?.alternativeImageUrl,
            token?.iconPlaceholder,
            colorFilter
        )
    }
}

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
    val primaryUrl = url?.takeIf { it.isNotBlank() }
    val altUrl = alternativeUrl?.takeIf { it.isNotBlank() }

    if (primaryUrl.isSafeIcon()) {
        Image(
            painter = painterResource(R.drawable.ic_safe_20),
            contentDescription = null,
            modifier = modifier,
            colorFilter = colorFilter,
            contentScale = ContentScale.FillBounds
        )
        return
    }

    when {
        primaryUrl != null -> Image(
            painter = rememberAsyncImagePainter(
                model = primaryUrl,
                placeholder = painterResource(fallback),
                error = altUrl?.let {
                    rememberAsyncImagePainter(
                        model = it,
                        placeholder = painterResource(fallback),
                        error = painterResource(fallback)
                    )
                } ?: painterResource(fallback),
            ),
            contentDescription = null,
            modifier = modifier,
            colorFilter = colorFilter,
            contentScale = ContentScale.FillBounds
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
