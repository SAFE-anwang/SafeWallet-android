package io.horizontalsystems.walletkit.modules.dapp.service

import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.Clearable
import io.horizontalsystems.walletkit.core.managers.ActiveAccountState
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class DAppService(
    val service: DAppApiService,
    private val safe4DAppService: Safe4DAppService? = null
): Clearable {

    companion object {
        private const val TAG = "DAppService"
        private const val ALLOWED_SUBTYPE = "DEX"
        private const val SAFE4_SUBTYPE = "SAFE DApp"
    }

    /** HTTP / defaults: keep DEX only. Chain SAFE DApps are merged separately. */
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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastActiveAccountId: String? = App.accountManager.activeAccount?.id

    private var filterDAppType = FilterDAppType.ALL

    /**
     * After chain switch or Safe4 manage sync, reload market list so SAFE-tab items
     * match the current network.
     */
    private val chainChangeListener: () -> Unit = {
        syncData()
    }

    init {
        // Seed so filter tabs work before HTTP finishes
        synchronized(allDAppList) {
            allDAppList.addAll(getDefaultRecommends())
        }
        setFilterType(FilterDAppType.ALL)

        if (safe4DAppService != null) {
            Safe4DAppModule.addChainChangeListener(chainChangeListener)
        }
        // Unpromoted DApps are creator-only; rematch mineIds when the active wallet changes.
        scope.launch {
            App.accountManager.activeAccountStateFlow.collect { state ->
                val accountId = (state as? ActiveAccountState.ActiveAccount)?.account?.id
                if (accountId == lastActiveAccountId) return@collect
                lastActiveAccountId = accountId
                Log.d(TAG, "active account changed -> rematch chain DApps")
                rematchChainDApps()
            }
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
                synchronized(allDAppList) {
                    allDAppList.clear()
                    allDAppList.addAll(onlyDex(it))
                    mergeChainDApps()
                }
                setFilterType(filterDAppType)
            }, {
                synchronized(allDAppList) {
                    allDAppList.clear()
                    allDAppList.addAll(getDefaultRecommends())
                    mergeChainDApps()
                }
                setFilterType(filterDAppType)
            })
            .let {
                dAppDataDisposable = it
            }
    }

    /**
     * Merge on-chain Safe4 DApps into the market list.
     *
     * Visibility (matches safewallet3):
     * - Promoted (on-chain logo uploaded) → visible to every wallet in Market > Dapp
     * - Unpromoted (no logo) → only visible when current Safe4 address is the creator
     *   (id ∈ [Safe4DAppService.fetchMineDAppIds]); other wallets must not see them
     *
     * Must run after API/default items are loaded; call on an IO scheduler.
     */
    private fun mergeChainDApps() {
        val safe4Service = safe4DAppService ?: return
        try {
            val chainDApps = safe4Service.fetchAllChainDApps()
            Log.d(TAG, "mergeChainDApps: chain returned ${chainDApps.size} dApps")
            val mineIds = safe4Service.fetchMineDAppIds()

            val existingKeys = allDAppList.map { "${it.name}|${it.dlink}" }.toSet()
            val chainItems = chainDApps.mapNotNull { info ->
                val key = "${info.name}|${info.runUrl}"
                if (key in existingKeys) return@mapNotNull null

                val id = info.id.toString()
                val hasLogo = try {
                    safe4Service.fetchAndCacheLogo(id) != null
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to check logo for DApp $id", e)
                    false
                }
                // No logo and not issued by this wallet → hide from Market Dapp list
                if (!hasLogo && id !in mineIds) {
                    Log.d(TAG, "mergeChainDApps: skip unpromoted non-mine id=$id name=${info.name}")
                    return@mapNotNull null
                }
                DAppItem(
                    type = "SAFE",
                    subType = SAFE4_SUBTYPE,
                    name = info.name ?: "",
                    desc = info.description ?: "",
                    descEN = info.description ?: "",
                    icon = info.gitUrl ?: "",
                    dlink = info.runUrl ?: "",
                    md5Code = null,
                    keywords = info.keyword,
                    chainId = id
                )
            }
            if (chainItems.isNotEmpty()) {
                allDAppList.addAll(chainItems)
                Log.d(TAG, "mergeChainDApps: added ${chainItems.size}, total=${allDAppList.size}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch chain DApps", e)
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

    /**
     * Drop previously merged SAFE chain DApps and re-merge for the current wallet.
     * Keeps HTTP/DEX items; only creator visibility for unpromoted apps needs refresh.
     */
    private fun rematchChainDApps() {
        if (safe4DAppService == null) return
        synchronized(allDAppList) {
            allDAppList.removeAll { it.subType.equals(SAFE4_SUBTYPE, ignoreCase = true) }
            mergeChainDApps()
        }
        setFilterType(filterDAppType)
    }

    override fun clear() {
        dAppDataDisposable?.dispose()
        Safe4DAppModule.removeChainChangeListener(chainChangeListener)
        scope.cancel()
    }

    fun search(name: String) {
        service.getListByName(name)
            .doOnSubscribe { searchItemsObservable.onNext(DataState.Loading) }
            .subscribeIO({ apiItems ->
                val merged = onlyDex(apiItems).toMutableList()
                // Include on-chain SAFE DApps that match the query (same visibility as mergeChainDApps)
                val q = name.trim()
                if (q.isNotEmpty() && safe4DAppService != null) {
                    try {
                        val existing = merged.map { "${it.name}|${it.dlink}" }.toSet()
                        val mineIds = safe4DAppService.fetchMineDAppIds()
                        safe4DAppService.fetchAllChainDApps().forEach { info ->
                            val n = info.name.orEmpty()
                            val url = info.runUrl.orEmpty()
                            if (!n.contains(q, ignoreCase = true) && !url.contains(q, ignoreCase = true)) {
                                return@forEach
                            }
                            val id = info.id.toString()
                            val key = "$n|$url"
                            if (key in existing) return@forEach
                            val hasLogo = try {
                                safe4DAppService.fetchAndCacheLogo(id) != null
                            } catch (_: Exception) {
                                false
                            }
                            if (!hasLogo && id !in mineIds) return@forEach
                            merged.add(
                                DAppItem(
                                    type = "SAFE",
                                    subType = SAFE4_SUBTYPE,
                                    name = n,
                                    desc = info.description ?: "",
                                    descEN = info.description ?: "",
                                    icon = info.gitUrl ?: "",
                                    dlink = url,
                                    md5Code = null,
                                    keywords = info.keyword,
                                    chainId = id
                                )
                            )
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "search merge chain DApps failed", e)
                    }
                }
                searchItemsObservable.onNext(DataState.Success(merged))
            }, {
                searchItemsObservable.onNext(DataState.Error(it))
            })
            .let { }
    }

    fun refresh() {
        syncData()
    }
}