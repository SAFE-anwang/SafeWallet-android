package io.horizontalsystems.walletkit.modules.dapp

import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.annotations.SerializedName
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.core.subscribeIO
import io.horizontalsystems.walletkit.entities.DataState
import io.horizontalsystems.walletkit.entities.ViewState
import io.horizontalsystems.walletkit.modules.dapp.service.DAppService
import io.reactivex.disposables.CompositeDisposable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class DAppViewModel(
    private val service: DAppService
): ViewModel() {

    val dAppList = MutableLiveData<Map<String, List<DAppItem>>>()
    val recommendsAppList = MutableLiveData<Map<String, List<DAppItem>>>()
    val viewState = MutableLiveData<ViewState>(ViewState.Loading)
    val filterTypesLiveData = MutableLiveData<List<Filter<FilterDAppType>>>()
    val syncingLiveData = MutableLiveData<Boolean>()

    private val disposables = CompositeDisposable()

    lateinit var tempListApp: List<DAppItem>

    init {
        filterTypesLiveData.postValue(listOf(
            Filter(FilterDAppType.ALL, true),
            Filter(FilterDAppType.ETH, false),
            Filter(FilterDAppType.BSC, false),
            Filter(FilterDAppType.SAFE, false),
        ))
        // Seed UI immediately from defaults (same idea as safewallet2)
        val defaults = service.getDefaultRecommends()
        if (defaults.isNotEmpty()) {
            groupDAppData(defaults)
            viewState.postValue(ViewState.Success)
        }
        service.dAppItemsObservable
            .subscribeIO { dAppItemDataState ->
                // DataState.Loading.viewState is null — must handle Loading explicitly
                when (dAppItemDataState) {
                    is DataState.Loading -> {
                        if (dAppList.value.isNullOrEmpty()) {
                            viewState.postValue(ViewState.Loading)
                        }
                    }
                    is DataState.Error ->
                        viewState.postValue(ViewState.Error(dAppItemDataState.error))
                    is DataState.Success -> {
                        viewState.postValue(ViewState.Success)
                        groupDAppData(dAppItemDataState.data)
                    }
                }
            }
            .let {
                disposables.add(it)
            }
    }

    private fun groupDAppData(datas: List<DAppItem>) {
        // Gson / chain payloads may leave name/subType null despite non-null Kotlin types
        datas.forEach {
            it.iconPlaceholder = when (it.name.orEmpty().lowercase()) {
                "uniswap" -> R.drawable.ic_uniswap
                "sushi" -> R.drawable.sushi
                "safeswap" -> R.drawable.safe
                else -> null
            }
        }
        val items = datas.groupBy { it.subType.orEmpty() }
        dAppList.postValue(items)
    }

    fun setFilterDAppType(filterType: FilterDAppType) {
        filterTypesLiveData.postValue(
            listOf(
                Filter(FilterDAppType.ALL, filterType == FilterDAppType.ALL),
                Filter(FilterDAppType.ETH, filterType == FilterDAppType.ETH),
                Filter(FilterDAppType.BSC, filterType == FilterDAppType.BSC),
                Filter(FilterDAppType.SAFE, filterType == FilterDAppType.SAFE),
            )
        )
        // Apply filter to UI immediately (avoid blank tab while Rx posts on IO)
        groupDAppData(service.filteredItems(filterType))
        viewState.postValue(ViewState.Success)
        service.setFilterType(filterType)
    }

    override fun onCleared() {
        service.clear()
    }

    fun getListForType(subType: String) {
        return
    }

    fun getChainDAppLogoPath(chainId: String): String? {
        return service.getChainDAppLogoPath(chainId)
    }

    fun onErrorClick() {
        refresh()
    }

    fun refresh() {
        service.refresh()

        viewModelScope.launch {
            syncingLiveData.postValue(true)
            delay(1000)
            syncingLiveData.postValue(false)
        }
    }
}

data class DAppItem(
    @SerializedName("type") val type: String,
    @SerializedName("subType") val subType: String,
    @SerializedName("name") val name: String,
    @SerializedName("desc") val desc: String?,
    @SerializedName("descEN") val descEN: String?,
    @SerializedName("icon") val icon: String,
    @SerializedName("dlink") val dlink: String,
    @SerializedName("md5Code") val md5Code: String?,
    @SerializedName("keywords") val keywords: String? = null,
    var iconPlaceholder: Int? = null,
    @SerializedName("chainId") val chainId: String? = null
)

enum class FilterDAppType {
    ALL, ETH, BSC, SAFE;

    val title: Int
        get() = when (this) {
            ETH -> R.string.DApp_ETH
            BSC -> R.string.DApp_EOS
            SAFE -> R.string.DApp_SAFE
            ALL -> R.string.DApp_ALL
        }

    val type: String
        get() = when (this) {
            ETH -> "ETH"
            BSC -> "EOS"
            SAFE -> "SAFE"
            else -> "ALL"
        }
}

data class Filter<T>(val item: T, val selected: Boolean)