package io.horizontalsystems.walletkit.modules.managewallets

import androidx.lifecycle.viewModelScope
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.core.Clearable
import io.horizontalsystems.walletkit.core.ViewModelUiState
import io.horizontalsystems.walletkit.core.alternativeImageUrl
import io.horizontalsystems.walletkit.core.badge
import io.horizontalsystems.walletkit.core.iconPlaceholder
import io.horizontalsystems.walletkit.core.imageUrl
import io.horizontalsystems.walletkit.core.providers.Translator
import io.horizontalsystems.walletkit.core.supportedCoinManager
import io.horizontalsystems.walletkit.core.title
import io.horizontalsystems.walletkit.modules.market.ImageSource
import io.horizontalsystems.walletkit.modules.restoreaccount.restoreblockchains.CoinViewItem
import io.horizontalsystems.walletkit.modules.tokenselect.SelectChainTab
import io.horizontalsystems.marketkit.SafeExtend.isSafeCoin
import io.horizontalsystems.marketkit.SafeExtend.isSafeFourCustomCoin
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.Token
import kotlinx.coroutines.launch

class ManageWalletsViewModel(
    private val service: ManageWalletsService,
    private val clearables: List<Clearable>
) : ViewModelUiState<ManageWalletsViewModel.ManageWalletsUiState>() {

    private var coinItems: List<CoinViewItem<Token>> = listOf()
    private var searchQuery = ""
    private val allTab = SelectChainTab(title = Translator.getString(R.string.Market_All), null)
    private var selectedChainTab: SelectChainTab = allTab
    private var availableBlockchainTypes: List<BlockchainType>? =
        BlockchainType.supportedCoinManager

    val addTokenEnabled: Boolean
        get() = service.accountType?.canAddTokens ?: false

    init {
        viewModelScope.launch {
            service.itemsFlow.collect {
                sync(it)
            }
        }
    }

    override fun createState() = ManageWalletsUiState(
        items = coinItems,
        searchQuery = searchQuery,
        selectedTab = selectedChainTab,
        tabs = getTabs()
    )

    fun onTabSelected(tab: SelectChainTab) {
        selectedChainTab = tab
        sync(service.items)
    }

    private fun getTabs(): List<SelectChainTab> {
        val currentAvailableBlockchainTypes = availableBlockchainTypes
        if (currentAvailableBlockchainTypes.isNullOrEmpty() || currentAvailableBlockchainTypes.size == 1) {
            return emptyList()
        }

        return listOf(allTab) + currentAvailableBlockchainTypes.map { blockchainType ->
            SelectChainTab(
                title = blockchainType.title,
                blockchainType = blockchainType
            )
        }
    }

    private fun sync(items: List<ManageWalletsService.Item>) {
        coinItems = items
            .filter { matchesSelectedTab(it.token.blockchainType) }
            .map { viewItem(it) }
        emitState()
    }

    /** Match safewallet3: Bitcoin tab also includes BCH/LTC/DASH/DOGE family coins. */
    private fun matchesSelectedTab(type: BlockchainType): Boolean {
        val selected = selectedChainTab.blockchainType ?: return true
        if (type == selected) return true
        if (selected == BlockchainType.Bitcoin) {
            return type == BlockchainType.BitcoinCash
                || type == BlockchainType.Litecoin
                || type == BlockchainType.Dash
                || type == BlockchainType.Dogecoin
                || type == BlockchainType.ECash
        }
        return false
    }

    private fun viewItem(
        item: ManageWalletsService.Item,
    ) = CoinViewItem(
        item = item.token,
        imageSource = when {
            item.token.coin.uid.isSafeFourCustomCoin() -> {
                val url = item.token.coin.imageUrl
                if (url.isNotBlank()) {
                    ImageSource.Remote(url, item.token.iconPlaceholder, item.token.coin.alternativeImageUrl)
                } else {
                    ImageSource.Local(R.drawable.ic_safe_20)
                }
            }
            item.token.coin.isSafeCoin() -> {
                // CDN has no safe4-coin / safe-coin icons; use the bundled SAFE asset.
                ImageSource.Local(R.drawable.ic_safe_20)
            }
            else -> ImageSource.Remote(
                item.token.coin.imageUrl,
                item.token.iconPlaceholder,
                item.token.coin.alternativeImageUrl
            )
        },
        title = item.token.coin.code,
        subtitle = item.token.coin.name,
        enabled = item.enabled,
        hasInfo = item.hasInfo,
        label = item.token.badge
    )

    fun enable(token: Token) {
        service.enable(token)
    }

    fun disable(token: Token) {
        service.disable(token)
    }

    fun updateFilter(filter: String) {
        service.setFilter(filter)
    }

    override fun onCleared() {
        clearables.forEach(Clearable::clear)
    }

    data class ManageWalletsUiState(
        val items: List<CoinViewItem<Token>>,
        val searchQuery: String,
        val selectedTab: SelectChainTab,
        val tabs: List<SelectChainTab>,
    )
}
