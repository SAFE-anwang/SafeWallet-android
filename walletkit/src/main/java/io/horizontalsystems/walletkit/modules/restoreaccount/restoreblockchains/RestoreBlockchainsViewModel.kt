package io.horizontalsystems.walletkit.modules.restoreaccount.restoreblockchains

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import io.horizontalsystems.marketkit.SafeExtend.isSafeCoin
import io.horizontalsystems.marketkit.models.Blockchain
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.core.Clearable
import io.horizontalsystems.walletkit.core.description
import io.horizontalsystems.walletkit.core.imageUrl
import io.horizontalsystems.walletkit.modules.market.ImageSource
import kotlinx.coroutines.launch

class RestoreBlockchainsViewModel(
    private val service: RestoreBlockchainsService,
    private val clearables: List<Clearable>
) : ViewModel() {

    val viewItemsLiveData = MutableLiveData<List<CoinViewItem<Blockchain>>>()
    val disableBlockchainLiveData = MutableLiveData<String>()
    var restored by mutableStateOf(false)
        private set
    val restoreEnabledLiveData: LiveData<Boolean>
        get() = service.canRestore.asLiveData()

    init {
        viewModelScope.launch {
            service.itemsFlow.collect {
                sync(it)
            }
        }

        viewModelScope.launch {
            service.cancelEnableBlockchainFlow.collect {
                disableBlockchainLiveData.postValue(it.uid)
            }
        }

        sync(service.items)
    }

    private fun sync(items: List<RestoreBlockchainsService.Item>) {
        val viewItems = items.map { viewItem(it) }
        viewItemsLiveData.postValue(viewItems)
    }

    private fun viewItem(
        item: RestoreBlockchainsService.Item,
    ): CoinViewItem<Blockchain> {
        // SAFE / SAFE4 无 CDN 图标，使用本地 safe.png（与 safewallet3 一致）
        val imageSource = if (item.blockchain.uid.isSafeCoin()) {
            ImageSource.Local(R.drawable.safe)
        } else {
            ImageSource.Remote(
                item.blockchain.type.imageUrl,
                R.drawable.ic_platform_placeholder_32
            )
        }
        return CoinViewItem(
            item = item.blockchain,
            imageSource = imageSource,
            title = item.blockchain.name,
            subtitle = if (item.blockchain.uid == "dogecoin") "" else item.blockchain.description,
            enabled = item.enabled,
            hasSettings = item.hasSettings,
            hasInfo = false
        )
    }

    fun enable(blockchain: Blockchain) {
        service.enable(blockchain)
    }

    fun disable(blockchain: Blockchain) {
        service.disable(blockchain)
    }

    fun onClickSettings(blockchain: Blockchain) {
        service.configure(blockchain)
    }

    fun onRestore() {
        service.restore()
        restored = true
    }

    override fun onCleared() {
        clearables.forEach(Clearable::clear)
    }
}
