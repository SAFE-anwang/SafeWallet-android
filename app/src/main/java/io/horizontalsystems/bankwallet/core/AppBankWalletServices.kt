package io.horizontalsystems.bankwallet.core

import com.anwang.safewallet.safekit.netwok.SafeProvider
import io.horizontalsystems.bankwallet.core.providers.AppConfigProvider
import io.horizontalsystems.bankwallet.core.providers.nft.NftContractAssetsProvider
import io.horizontalsystems.bankwallet.core.providers.nft.NftMetadataResolver
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.managers.NftAdapterManager
import io.horizontalsystems.walletkit.core.managers.NftMetadataSyncer

object AppBankWalletServices {
    lateinit var nftAdapterManager: NftAdapterManager
    lateinit var nftMetadataResolver: NftMetadataResolver
    lateinit var nftMetadataSyncer: NftMetadataSyncer
    lateinit var safeProvider: SafeProvider
    lateinit var nftContractAssetsProvider: NftContractAssetsProvider
}

val App.Companion.nftAdapterManager: NftAdapterManager
    get() = AppBankWalletServices.nftAdapterManager

val App.Companion.nftMetadataResolver: NftMetadataResolver
    get() = AppBankWalletServices.nftMetadataResolver

val App.Companion.nftMetadataSyncer: NftMetadataSyncer
    get() = AppBankWalletServices.nftMetadataSyncer

/** Safe-specific URLs and config live on the app [AppConfigProvider] implementation. */
val App.Companion.bankConfig: AppConfigProvider
    get() = appConfigProvider as AppConfigProvider

val App.Companion.safeProvider: SafeProvider
    get() = AppBankWalletServices.safeProvider

val App.Companion.nftContractAssetsProvider: NftContractAssetsProvider
    get() = AppBankWalletServices.nftContractAssetsProvider
