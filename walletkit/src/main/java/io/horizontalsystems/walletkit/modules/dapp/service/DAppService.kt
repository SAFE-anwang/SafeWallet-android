package io.horizontalsystems.walletkit.modules.dapp.service

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.Clearable
import io.horizontalsystems.walletkit.core.subscribeIO
import io.horizontalsystems.walletkit.entities.DataState
import io.horizontalsystems.walletkit.modules.dapp.DAppItem
import io.horizontalsystems.walletkit.modules.dapp.FilterDAppType
import io.horizontalsystems.walletkit.modules.safe4.dapp.Safe4DAppModule
import io.horizontalsystems.walletkit.modules.safe4.dapp.Safe4DAppService
import io.reactivex.disposables.Disposable
import io.reactivex.subjects.BehaviorSubject
import java.io.BufferedReader
import java.io.InputStreamReader

class DAppService(
    val service: DAppApiService,
    private val safe4DAppService: Safe4DAppService? = null
): Clearable {

    companion object {
        private const val ALLOWED_SUBTYPE = "DEX"
    }

    /** Market 列表只展示 subType=DEX，丢掉接口脏数据（TEST/T/null 等）。 */
    private fun onlyDex(items: List<DAppItem>): List<DAppItem> =
        items.filter { it.subType.equals(ALLOWED_SUBTYPE, ignoreCase = true) }

    val allDAppList: ArrayList<DAppItem> = ArrayList()
    val dAppItemsObservable: BehaviorSubject<DataState<List<DAppItem>>> =
        BehaviorSubject.create()
    val recommendsItemsObservable: BehaviorSubject<DataState<List<DAppItem>>> =
        BehaviorSubject.create()
    val searchItemsObservable: BehaviorSubject<DataState<List<DAppItem>>> =
        BehaviorSubject.create()

    private var dAppDataDisposable: Disposable? = null
    private var recommendsDisposable: Disposable? = null

    private var filterDAppType = FilterDAppType.ALL

    private val chainChangeListener: () -> Unit = {
        syncData()
    }

    init {
        // Seed so filter tabs work before HTTP finishes
        allDAppList.addAll(getDefaultRecommends())
        setFilterType(FilterDAppType.ALL)

        if (safe4DAppService != null) {
            Safe4DAppModule.addChainChangeListener(chainChangeListener)
        }
        syncData()
    }

    private fun syncData() {
        dAppDataDisposable?.dispose()

        service.getAllList()
            .doOnSubscribe {
                // Keep showing current list while refreshing; only show Loading on first load
                if (allDAppList.isEmpty()) {
                    dAppItemsObservable.onNext(DataState.Loading)
                }
            }
            .subscribeIO({
                allDAppList.clear()
                allDAppList.addAll(onlyDex(it))
                setFilterType(filterDAppType)
            }, {
                allDAppList.clear()
                allDAppList.addAll(getDefaultRecommends())
                setFilterType(filterDAppType)
            })
            .let {
                dAppDataDisposable = it
            }
    }

    fun getChainDAppLogoPath(chainId: String): String? {
        return safe4DAppService?.getCachedLogoPath(chainId)
    }

    fun getDefaultRecommends(): List<DAppItem> {
        try {
            val gson = Gson()
            val inputStream = App.instance.assets.open("dapp_default_list")
            val bufferedReader = BufferedReader(InputStreamReader(inputStream))
            val jsonString = bufferedReader.readText()
            val listType = object : TypeToken<List<DAppItem>>() {}.type
            val parsed: List<DAppItem> = gson.fromJson(jsonString, listType) ?: emptyList()
            return onlyDex(parsed)
        } catch (e: Exception) {
        }
        return listOf()
    }

    private fun typeMatches(itemType: String?, filter: FilterDAppType): Boolean {
        return when (filter) {
            FilterDAppType.ALL -> true
            FilterDAppType.ETH -> itemType == "ETH"
            // Legacy data / labels may use EOS for the BSC tab
            FilterDAppType.BSC -> itemType == "BSC" || itemType == "EOS"
            FilterDAppType.SAFE -> itemType == "SAFE"
        }
    }

    fun filteredItems(f: FilterDAppType): List<DAppItem> {
        return synchronized(allDAppList) {
            allDAppList.filter { typeMatches(it.type, f) }
        }
    }

    fun setFilterType(f: FilterDAppType) {
        filterDAppType = f
        dAppItemsObservable.onNext(DataState.Success(filteredItems(f)))
    }

    override fun clear() {
        dAppDataDisposable?.dispose()
        Safe4DAppModule.removeChainChangeListener(chainChangeListener)
    }

    fun search(name: String) {
        service.getListByName(name)
            .doOnSubscribe { searchItemsObservable.onNext(DataState.Loading) }
            .subscribeIO({
                searchItemsObservable.onNext(DataState.Success(onlyDex(it)))
            }, {
                searchItemsObservable.onNext(DataState.Error(it))
            })
            .let { }
    }

    fun refresh() {
        syncData()
    }
}
