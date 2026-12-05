package io.horizontalsystems.bankwallet.modules.settings.security.fallbackblock

import androidx.lifecycle.ViewModel
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.IAccountManager
import io.horizontalsystems.walletkit.core.IAdapterManager
import io.horizontalsystems.walletkit.core.IBlockFallbackAdapter
import io.horizontalsystems.walletkit.core.managers.AdapterManager
import io.horizontalsystems.walletkit.core.managers.WalletManager
import io.horizontalsystems.marketkit.models.Blockchain
import io.horizontalsystems.marketkit.models.BlockchainType
import io.reactivex.Observable
import io.reactivex.ObservableEmitter
import io.reactivex.ObservableOnSubscribe
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.schedulers.Schedulers

class FallbackBlockViewModel(
    val walletManager: WalletManager,
    val accountManager: IAccountManager,
    val adapterManager: IAdapterManager
) : ViewModel() {

    private var disposables: CompositeDisposable = CompositeDisposable()
    val itemsTime = mutableListOf<FallbackTimeViewItem>()
    val items = mutableListOf<FallbackViewItem>()

    init {
        itemsTime.add(FallbackTimeViewItem(R.string.fallback_block_time_2, 2024, 12))
        itemsTime.add(FallbackTimeViewItem(R.string.fallback_block_time_1, 2024, 3))
        itemsTime.add(FallbackTimeViewItem(R.string.fallback_block_time_3, 2023, 12))

        items.add(
            FallbackViewItem(
                Blockchain(BlockchainType.Safe, App.instance.getString(R.string.fallback_block_type, "SAFE"), null),
                R.drawable.ic_safe_20
            )
        )
        items.add(
            FallbackViewItem(
                Blockchain(BlockchainType.Dogecoin, App.instance.getString(R.string.fallback_block_type, "DOGE"), null),
                R.drawable.ic_dogecoin
            )
        )
    }

    override fun onCleared() {
        disposables.clear()
    }

    fun fallback(block: Blockchain, year: Int, month: Int) {
        disposables.add(
            Observable.create(object : ObservableOnSubscribe<String> {
                override fun subscribe(emitter: ObservableEmitter<String>) {
                    val wallet = when (block.type) {
                        is BlockchainType.Safe -> walletManager.activeWallets.find {
                            it.coin.uid == "safe-coin" && it.token.blockchainType == BlockchainType.Safe
                        }
                        else -> walletManager.activeWallets.find {
                            it.token.blockchainType == BlockchainType.Dogecoin
                        }
                    } ?: return

                    try {
                        adapterManager.getAdapterForWallet<IBlockFallbackAdapter>(wallet)
                            ?.fallbackBlock(year, month)
                        (App.adapterManager as AdapterManager).preloadAdapters()
                    } catch (_: Exception) {
                    }
                }
            }).subscribeOn(Schedulers.io()).subscribe()
        )
    }

    data class FallbackViewItem(
        val blockchain: Blockchain,
        val icon: Int
    )

    data class FallbackTimeViewItem(
        val nameRes: Int,
        val year: Int,
        val month: Int
    )
}