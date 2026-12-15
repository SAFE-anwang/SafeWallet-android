package io.horizontalsystems.walletkit.modules.configuredtoken

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.horizontalsystems.marketkit.SafeExtend.isSafeCoin
import io.horizontalsystems.marketkit.SafeExtend.isSafeFourCustomCoin
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.IAccountManager
import io.horizontalsystems.walletkit.core.alternativeImageUrl
import io.horizontalsystems.walletkit.core.assetUrl
import io.horizontalsystems.walletkit.core.displayCode
import io.horizontalsystems.walletkit.core.nep141TokenUrl
import io.horizontalsystems.walletkit.core.xrpAssetUrl
import io.horizontalsystems.walletkit.core.eip20TokenUrl
import io.horizontalsystems.walletkit.core.iconPlaceholder
import io.horizontalsystems.walletkit.core.imageUrl
import io.horizontalsystems.walletkit.core.jettonUrl
import io.horizontalsystems.walletkit.core.localIconRes
import io.horizontalsystems.walletkit.core.managers.RestoreSettingsManager
import io.horizontalsystems.walletkit.modules.market.ImageSource
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.Token
import io.horizontalsystems.marketkit.models.TokenType

class ConfiguredTokenInfoViewModel(
    private val token: Token,
    private val accountManager: IAccountManager,
    private val restoreSettingsManager: RestoreSettingsManager
) : ViewModel() {

    val uiState: ConfiguredTokenInfoUiState

    init {
        val platformImageUrl = token.blockchain.type.imageUrl
        val platformImageRes = token.blockchain.type.localIconRes
        val type = when (val type = token.type) {
            is TokenType.Eip20 -> {
                ConfiguredTokenInfoType.Contract(
                    type.address, platformImageUrl, token.blockchain.eip20TokenUrl(type.address), platformImageRes
                )
            }
            is TokenType.Spl -> {
                ConfiguredTokenInfoType.Contract(
                    type.address, platformImageUrl, token.blockchain.eip20TokenUrl(type.address), platformImageRes
                )
            }
            is TokenType.Jetton -> {
                ConfiguredTokenInfoType.Contract(
                    type.address, platformImageUrl, token.blockchain.jettonUrl(type.address), platformImageRes
                )
            }
            is TokenType.Asset -> {
                ConfiguredTokenInfoType.Contract(
                    "${type.code}-${type.issuer}", platformImageUrl, token.blockchain.assetUrl(type.code, type.issuer), platformImageRes
                )
            }
            is TokenType.XrpAsset -> {
                ConfiguredTokenInfoType.Contract(
                    "${type.displayCode}.${type.issuer}", platformImageUrl, token.blockchain.xrpAssetUrl(type), platformImageRes
                )
            }
            is TokenType.Nep141 -> {
                ConfiguredTokenInfoType.Contract(
                    type.contractId, platformImageUrl, token.blockchain.nep141TokenUrl(type.contractId), platformImageRes
                )
            }
            is TokenType.Derived -> {
                ConfiguredTokenInfoType.Bips(token.blockchain.name)
            }
            is TokenType.AddressTyped -> {
                ConfiguredTokenInfoType.Bch
            }
            TokenType.Native -> when (token.blockchainType) {
                BlockchainType.Monero,
                BlockchainType.Zcash,
                BlockchainType.Zano -> {
                    ConfiguredTokenInfoType.BirthdayHeight(getBirthdayHeight(token))
                }
                else -> null
            }
            is TokenType.ZanoAsset -> {
                ConfiguredTokenInfoType.Contract(type.reference, platformImageUrl, null, platformImageRes)
            }
            is TokenType.ThorchainAsset -> {
                ConfiguredTokenInfoType.Contract(type.denom, platformImageUrl, null, platformImageRes)
            }
            is TokenType.Unsupported -> null
        }

        // Match ManageWalletsViewModel: CDN has no safe4-coin / Safe4USDT icons.
        val iconSource = when {
            token.coin.uid.isSafeFourCustomCoin() -> {
                val url = token.coin.imageUrl
                if (url.isNotBlank()) {
                    ImageSource.Remote(url, token.iconPlaceholder, token.coin.alternativeImageUrl)
                } else {
                    ImageSource.Local(R.drawable.ic_safe_20)
                }
            }
            token.coin.isSafeCoin() -> ImageSource.Local(R.drawable.ic_safe_20)
            else -> ImageSource.Remote(
                token.coin.imageUrl,
                token.iconPlaceholder,
                token.coin.alternativeImageUrl
            )
        }

        uiState = ConfiguredTokenInfoUiState(
            iconSource = iconSource,
            title = token.coin.code,
            subtitle = token.coin.name,
            tokenInfoType = type
        )
    }

    private fun getBirthdayHeight(token: Token): Long? {
        val account = accountManager.activeAccount ?: return null
        val restoreSettings = restoreSettingsManager.settings(account, token.blockchainType)

        return restoreSettings.birthdayHeight
    }

    class Factory(private val token: Token) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ConfiguredTokenInfoViewModel(
                token,
                App.accountManager,
                App.restoreSettingsManager
            ) as T
        }
    }

}

data class ConfiguredTokenInfoUiState(
    val iconSource: ImageSource,
    val title: String,
    val subtitle: String,
    val tokenInfoType: ConfiguredTokenInfoType?
)

sealed class ConfiguredTokenInfoType {
    data class Contract(
        val reference: String,
        val platformImageUrl: String,
        val explorerUrl: String?,
        /** Bundled chain icon when CDN has none (SAFE / SAFE4 / DOGE). */
        val platformImageRes: Int? = null,
    ) : ConfiguredTokenInfoType()

    data class Bips(val blockchainName: String): ConfiguredTokenInfoType()
    object Bch: ConfiguredTokenInfoType()
    data class BirthdayHeight(val height: Long?): ConfiguredTokenInfoType()
}
