package io.horizontalsystems.walletkit.modules.safe4.dapp

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.anwang.contracts.additions.DAppManager
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.Clearable
import io.horizontalsystems.walletkit.core.EvmKitAccess
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.ethereumkit.models.Chain
import io.horizontalsystems.walletkit.modules.swap.liquidity.util.Connect
import io.horizontalsystems.marketkit.models.BlockchainType
import io.reactivex.subjects.BehaviorSubject
import org.web3j.abi.datatypes.Address
import org.web3j.protocol.Web3j
import java.io.File
import java.math.BigInteger

class Safe4DAppService : Clearable {

    companion object {
        private const val TAG = "Safe4DAppService"
        private const val DRAFT_KEY = "safe4_dapp_draft"
    }

    private val gson = Gson()
    private val prefs by lazy {
        App.instance.getSharedPreferences("safe4_dapp_prefs", Context.MODE_PRIVATE)
    }

    /**
     * 当前链标识：0=主网，1=测试网。
     * 与 RedeemStorage / NodeInfo 等模块的 chainType 约定保持一致。
     */
    private fun currentChainType(): Int = if (App.localStorage.isSafe4TestNet) 1 else 0

    private var boundChainType: Int = -1

    /**
     * 递增世代号：链切换或主动取消时作废进行中的 sync / fetch，
     * 防止旧链后台线程写回新链缓存（主网/测试网数据互串的根因）。
     */
    @Volatile
    private var syncGeneration = 0

    /** 当前链的 web3j 与 DAppManager，链切换时整体替换 */
    private var bound: Pair<Web3j, DAppManager>? = null

    /**
     * 取当前链的 web3j / DAppManager，必要时重建绑定。
     *
     * 原先用 `by lazy` 缓存，切换测试网开关后仍指向旧链，
     * 会把测试网的 dApp 读到主网（反之亦然）。这里改为每次校验链标识。
     * 返回值以整体 Pair 形式持有，避免取值与重置之间的空窗。
     */
    @Synchronized
    private fun chain(): Pair<Web3j, DAppManager> {
        val chainType = currentChainType()
        val current = bound
        if (chainType != boundChainType || current == null) {
            val safeChain = if (chainType == 1) Chain.SafeFourTestNet else Chain.SafeFour
            val web3j = Connect.connect(safeChain)
            val created = Pair(web3j, DAppManager(web3j, safeChain.id.toLong()))
            boundChainType = chainType
            bound = created
            return created
        }
        return current
    }

    /** 快照当前链的 DAppManager，整次 RPC 会话内不得再经 [chain] 重取，避免中途切链串数据。 */
    private fun snapshotManager(expectedChainType: Int): DAppManager? {
        if (currentChainType() != expectedChainType) return null
        val manager = chain().second
        if (currentChainType() != expectedChainType) return null
        return manager
    }

    private fun isStale(generation: Int, expectedChainType: Int): Boolean {
        return generation != syncGeneration || currentChainType() != expectedChainType
    }

    /** 写操作（登记/更新/删除）使用当前链绑定；读枚举请用 [snapshotManager]。 */
    private val dAppManager: DAppManager get() = chain().second

    // BehaviorSubject so late ViewModel subscribers still receive the last list
    // (PublishSubject dropped the init cache emission and left the manage page empty).
    private val dAppsSubject = BehaviorSubject.createDefault<List<ManagedDAppItem>>(emptyList())
    private var cachedDApps = mutableListOf<ManagedDAppItem>()

    init {
        // 1. Load local cache immediately on main thread (fast, no network)
        val wallet = getActiveSafe4Wallet()
        if (wallet != null) {
            cachedDApps.addAll(getStoredDApps(wallet))
            logDApps("init(缓存)", cachedDApps)
        }
        dAppsSubject.onNext(cachedDApps.toList())

        // 2. Then sync chain data in background (may be slow)
        if (wallet != null) {
            Thread {
                try {
                    syncChainDApps()
                } catch (e: Exception) {
                    Log.e(TAG, "init chain sync error", e)
                    emitCached()
                }
            }.start()
        }
    }

    private fun emitCached() {
        dAppsSubject.onNext(cachedDApps.toList())
    }

    /**
     * Sync DApps from chain into local cache. Must be called on background thread.
     * Only fetches DApps owned by the current wallet (management page).
     */
    private fun syncChainDApps() {
        val generation = syncGeneration
        val expectedChainType = currentChainType()
        val currentWallet = getActiveSafe4Wallet()
        if (currentWallet == null) {
            Log.w(TAG, "syncChainDApps: no active SAFE4 wallet")
            emitCached()
            return
        }

        try {
            val result = fetchMineChainDAppsWithIds(expectedChainType)
            if (result == null) {
                Log.d(TAG, "syncChainDApps: fetch discarded/stale, emit cache")
                emitCached()
                return
            }
            if (isStale(generation, expectedChainType)) {
                Log.d(TAG, "syncChainDApps: stale after fetch, discard (gen=$generation)")
                emitCached()
                return
            }
            val chainDApps = result.dApps
            val allChainIds = result.allIds
            val localDApps = getStoredDApps(currentWallet, expectedChainType)
            val merged = mergeChainAndLocal(chainDApps, localDApps, currentWallet)

            // Preserve only chain IDs that exist but getInfo failed (e.g. after logo update).
            // Temp items (non-numeric id = txHash) are NOT preserved — they are replaced by real chain data.
            val mergedIds = merged.map { it.id }.toSet()
            val preservedLocal = localDApps.filter { local ->
                local.id !in mergedIds && local.id in allChainIds  // chain ID with failed getInfo
            }

            if (isStale(generation, expectedChainType)) {
                Log.d(TAG, "syncChainDApps: stale before write, discard (gen=$generation)")
                emitCached()
                return
            }

            cachedDApps.clear()
            cachedDApps.addAll(merged)
            cachedDApps.addAll(preservedLocal)
            saveDApps(currentWallet, cachedDApps, expectedChainType)
            logDApps("syncChainDApps", cachedDApps)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync chain DApps", e)
            if (isStale(generation, expectedChainType)) {
                emitCached()
                return
            }
        }

        if (isStale(generation, expectedChainType)) {
            emitCached()
            return
        }

        emitCached()

        // Background fetch logos for all DApps (gitUrl is GitHub URL, actual logo is on-chain)
        cacheAllLogos(cachedDApps.toList(), expectedChainType)

        // Refresh market DApp list (issued Safe4 dApps appear under SAFE / ALL tabs)
        Safe4DAppModule.notifyMarketRefresh()
    }

    /**
     * Get the current wallet's EVM hex address.
     */
    private fun getWalletAddress(): String {
        val wallet = getActiveSafe4Wallet()
            ?: throw IllegalStateException("No active SAFE4 wallet")
        App.adapterManager.getReceiveAdapterForWallet(wallet)?.receiveAddress?.let { return it }
        return EvmKitAccess.getReceiveAddressHex(wallet.account, BlockchainType.SafeFour)
            ?: throw IllegalStateException("No SAFE4 adapter")
    }

    /**
     * Result containing both successfully fetched DApps and all chain IDs (including failed).
     */
    private data class FetchResult(
        val dApps: List<com.anwang.types.dapp.DAppInfo>,
        val allIds: Set<String>
    )

    /**
     * Fetch DApps and track all IDs even if getInfo fails for some.
     * @return null if chain switched mid-fetch (caller must discard).
     */
    private fun fetchMineChainDAppsWithIds(expectedChainType: Int = currentChainType()): FetchResult? {
        val manager = snapshotManager(expectedChainType) ?: return null
        val address = getWalletAddress()
        val total = manager.getMineNum(Address(address))
        Log.d(TAG, "fetchMineChainDAppsWithIds: chain=${chainLabel(expectedChainType)}, address=$address, total=$total")
        if (currentChainType() != expectedChainType) return null
        if (total == BigInteger.ZERO) return FetchResult(emptyList(), emptySet())

        val pageSize = BigInteger.valueOf(10)
        val allIds = mutableListOf<BigInteger>()
        var start = BigInteger.ZERO

        while (start < total) {
            if (currentChainType() != expectedChainType) return null
            val ids = manager.getMineIDs(Address(address), start, pageSize)
            if (ids.isEmpty()) break
            allIds.addAll(ids)
            start += BigInteger.valueOf(ids.size.toLong())
        }

        val dApps = allIds.mapNotNull { id ->
            if (currentChainType() != expectedChainType) return null
            try {
                manager.getInfo(id)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get DApp info for id=$id", e)
                null
            }
        }

        if (currentChainType() != expectedChainType) return null
        return FetchResult(
            dApps = dApps,
            allIds = allIds.map { it.toString() }.toSet()
        )
    }

    /**
     * Fetch all DApps from chain using getNum + getIDs + getInfo.
     * Used by market page to show all DApps.
     * Returns empty if chain switched mid-fetch.
     */
    fun fetchAllChainDApps(expectedChainType: Int = currentChainType()): List<com.anwang.types.dapp.DAppInfo> {
        val manager = snapshotManager(expectedChainType) ?: return emptyList()
        val total = manager.getNum()
        Log.d(TAG, "fetchAllChainDApps: chain=${chainLabel(expectedChainType)}, total=$total")
        if (currentChainType() != expectedChainType) return emptyList()
        if (total == BigInteger.ZERO) return emptyList()

        val pageSize = BigInteger.valueOf(50)
        val allIds = mutableListOf<BigInteger>()
        var start = BigInteger.ZERO

        while (start < total) {
            if (currentChainType() != expectedChainType) return emptyList()
            val ids = manager.getIDs(start, pageSize)
            if (ids.isEmpty()) break
            allIds.addAll(ids)
            start += BigInteger.valueOf(ids.size.toLong())
        }

        val dApps = allIds.mapNotNull { id ->
            if (currentChainType() != expectedChainType) return emptyList()
            try {
                manager.getInfo(id)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get DApp info for id=$id", e)
                null
            }
        }
        if (currentChainType() != expectedChainType) return emptyList()
        return dApps
    }

    /**
     * 查询当前钱包在链上登记的 dApp id 集合（getMineNum / getMineIDs）。
     *
     * [com.anwang.types.dapp.DAppInfo] 不含 owner 字段，合约只提供按地址反查的
     * mine 接口，因此用它判定「某个链上 dApp 是否为当前钱包发行」。
     * 无 SAFE4 钱包或查询失败时返回空集合——按「非本人发行」处理，
     * 未上传 logo 的 dApp 将不会出现在该钱包的列表里。
     */
    fun fetchMineDAppIds(): Set<String> {
        val expectedChainType = currentChainType()
        val manager = snapshotManager(expectedChainType) ?: return emptySet()
        val address = try {
            getWalletAddress()
        } catch (e: Exception) {
            Log.d(TAG, "fetchMineDAppIds: 无 SAFE4 钱包: $e")
            return emptySet()
        }
        return try {
            val total = manager.getMineNum(Address(address))
            if (total == BigInteger.ZERO) return emptySet()

            val ids = mutableListOf<BigInteger>()
            var start = BigInteger.ZERO
            val pageSize = BigInteger.valueOf(50)
            while (start < total) {
                if (currentChainType() != expectedChainType) return emptySet()
                val batch = manager.getMineIDs(Address(address), start, pageSize)
                if (batch.isEmpty()) break
                ids.addAll(batch)
                start += BigInteger.valueOf(batch.size.toLong())
            }
            if (currentChainType() != expectedChainType) return emptySet()
            ids.map { it.toString() }.toSet()
        } catch (e: Exception) {
            Log.e(TAG, "fetchMineDAppIds failed", e)
            emptySet()
        }
    }

    /** 当前链标签，便于在日志中区分主网与测试网 */
    private fun chainLabel(chainType: Int = currentChainType()): String =
        if (chainType == 1) "TESTNET" else "MAINNET"

    /** 调试日志：打印本地 dApp 的名称与 URL */
    private fun logDApps(source: String, dApps: List<ManagedDAppItem>) {
        Log.d(TAG, "$source: chain=${chainLabel()}, count=${dApps.size}")
        dApps.forEachIndexed { index, dapp ->
            Log.d(TAG, "$source[$index]: id=${dapp.id}, name=${dapp.name}, url=${dapp.url}")
        }
    }


    /**
     * Merge chain DAppInfo list with local ManagedDAppItem list.
     * Chain data provides: id, name, contractAddr, runUrl(=url), officialUrl, officialEmail, description, gitUrl(=iconUrl), isFrozen(=status), keyword, fraudNum
     * Local data provides: category (extra UI fields)
     */
    private fun mergeChainAndLocal(
        chainDApps: List<com.anwang.types.dapp.DAppInfo>,
        localDApps: List<ManagedDAppItem>,
        wallet: Wallet
    ): List<ManagedDAppItem> {
        val localMap = localDApps.associateBy { it.id }

        return chainDApps.mapNotNull { info ->
            try {
                val id = info.id.toString()
                val local = localMap[id]

                ManagedDAppItem(
                    id = id,
                    name = info.name ?: "",
                    url = info.runUrl ?: "",
                    description = info.description ?: "",
                    category = local?.category ?: "",
                    iconUrl = info.gitUrl ?: local?.iconUrl ?: "",
                    contractAddr = info.contractAddr?.toString() ?: "",
                    officialUrl = info.officialUrl ?: "",
                    officialEmail = info.officialEmail ?: "",
                    officialAccount = info.officialAccount?.toString() ?: "",
                    keyword = info.keyword ?: "",
                    status = if (info.isFrozen == true) "frozen" else "active",
                    fraudNum = (info.fraudNum ?: BigInteger.ZERO).toLong(),
                    createdAt = local?.createdAt ?: System.currentTimeMillis(),
                    updatedAt = local?.updatedAt ?: System.currentTimeMillis(),
                    walletAddress = wallet.account.name
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to merge DApp: ${info.id}", e)
                null
            }
        }
    }

    /**
     * Get private key for signing transactions via EvmKitAccess (installed by chain-evm).
     */
    private fun getPrivateKey(): String {
        return EvmKitAccess.getPrivateKeyHex(BlockchainType.SafeFour)
            ?: throw IllegalStateException("No signer available for SafeFour")
    }

    fun getActiveSafe4Wallet(): Wallet? {
        return App.walletManager.activeWallets.firstOrNull { wallet ->
            wallet.token.blockchainType == BlockchainType.SafeFour
        }
    }

    /** 缓存 key 按链隔离，避免测试网的 dApp 在主网被读出来 */
    private fun getDAppsKey(wallet: Wallet, chainType: Int = currentChainType()): String {
        return "safe4_dapps_${chainType}_${wallet.account.id}"
    }

    private fun getStoredDApps(
        wallet: Wallet,
        chainType: Int = currentChainType()
    ): List<ManagedDAppItem> {
        return try {
            val key = getDAppsKey(wallet, chainType)
            val json = prefs.getString(key, null)
            if (json.isNullOrEmpty()) return emptyList()

            val listType = object : TypeToken<List<ManagedDAppItem>>() {}.type
            gson.fromJson(json, listType) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveDApps(
        wallet: Wallet,
        dApps: List<ManagedDAppItem>,
        chainType: Int = currentChainType()
    ) {
        try {
            val key = getDAppsKey(wallet, chainType)
            val json = gson.toJson(dApps)
            prefs.edit { putString(key, json) }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save DApps", e)
        }
    }

    /**
     * Register DApp on chain via smart contract.
     * Fields mapping:
     *   name → name, contractAddr → contractAddr, url → runUrl, description → description,
     *   iconUrl → gitUrl (stored as metadata on chain), officialUrl → officialUrl, officialEmail → officialEmail
     */
    fun registerDApp(
        name: String,
        url: String,
        description: String,
        iconUrl: String,
        contractAddr: String,
        officialUrl: String,
        officialEmail: String
    ): ManagedDAppItem {
        val wallet = getActiveSafe4Wallet()
            ?: throw IllegalStateException("No active SAFE4 wallet")

        val privateKey = getPrivateKey()

        // Register on chain
        val addrObj = if (contractAddr.isNotBlank()) Address(contractAddr) else Address.DEFAULT
        val txHash = dAppManager.register(
            privateKey,
            name,
            addrObj,
            url,                    // runUrl
            description,
            iconUrl,                // gitUrl - store iconUrl metadata here
            officialUrl,
            officialEmail
        )

        Log.i(TAG, "DApp registered on chain, txHash=$txHash")

        // Return a temporary item (with txHash as id, will be corrected by subsequent refresh)
        val tempItem = ManagedDAppItem(
            id = txHash,
            name = name,
            url = url,
            description = description,
            category = "",
            iconUrl = iconUrl,
            contractAddr = contractAddr,
            officialUrl = officialUrl,
            officialEmail = officialEmail,
            officialAccount = "",
            keyword = "",
            status = "active",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            walletAddress = wallet.account.name
        )

        // Immediately add to in-memory cache and notify UI, so manage page shows the new item right away.
        // Do NOT persist temp item (id=txHash) — chain sync will replace it with the real numeric id.
        cachedDApps.add(0, tempItem)
        dAppsSubject.onNext(cachedDApps.toList())

        // After chain tx, delay 5s then reload from chain with retry (up to 3 times)
        // to ensure the new DApp is indexed and assigned a real numeric id.
        Thread {
            syncChainDAppsWithRetry()
        }.start()

        return tempItem
    }

    /**
     * Sync chain DApps with retry. Waits 5s initially, then retries up to 3 times
     * if the result is empty, with 5s between each attempt.
     */
    private fun syncChainDAppsWithRetry(maxRetries: Int = 3, delayMs: Long = 5000) {
        val generation = syncGeneration
        val expectedChainType = currentChainType()
        // Initial delay to let chain index the new transaction
        Thread.sleep(delayMs)
        if (isStale(generation, expectedChainType)) return

        for (attempt in 1..maxRetries) {
            if (isStale(generation, expectedChainType)) return
            syncChainDApps()
            if (isStale(generation, expectedChainType)) return
            val count = cachedDApps.size
            if (count > 0) {
                Log.i(TAG, "Chain sync succeeded after register, dApps count=$count, attempt=$attempt")
                return
            }
            if (attempt < maxRetries) {
                Log.w(TAG, "Chain sync returned empty after register, retry $attempt/$maxRetries after ${delayMs}ms")
                Thread.sleep(delayMs)
            }
        }
        Log.e(TAG, "Chain sync still empty after $maxRetries retries")
    }

    /**
     * Update DApp on chain via individual field setters.
     * Only calls chain APIs for fields that actually changed from the original values.
     */
    fun updateDApp(
        id: String,
        name: String,
        url: String,
        description: String,
        iconUrl: String,
        contractAddr: String,
        officialUrl: String,
        officialEmail: String,
        officialAccount: String,
        keyword: String,
        existing: ManagedDAppItem
    ): ManagedDAppItem {
        val wallet = getActiveSafe4Wallet()
            ?: throw IllegalStateException("No active SAFE4 wallet")

        val privateKey = getPrivateKey()

        // Convert id to BigInteger for chain calls
        val bigIntId = try {
            BigInteger(id)
        } catch (e: NumberFormatException) {
            throw IllegalArgumentException("Invalid DApp id for chain update: $id")
        }

        // Only update fields that actually changed
        if (name != existing.name) {
            dAppManager.setName(privateKey, bigIntId, name)
            Log.i(TAG, "DApp name updated, id=$id")
        }
        if (url != existing.url) {
            dAppManager.setRunUrl(privateKey, bigIntId, url)
            Log.i(TAG, "DApp runUrl updated, id=$id")
        }
        if (description != existing.description) {
            dAppManager.setDescription(privateKey, bigIntId, description)
            Log.i(TAG, "DApp description updated, id=$id")
        }
        if (iconUrl != existing.iconUrl) {
            dAppManager.setGitUrl(privateKey, bigIntId, iconUrl)
            Log.i(TAG, "DApp gitUrl updated, id=$id")
        }
        if (contractAddr != existing.contractAddr && contractAddr.isNotBlank()) {
            dAppManager.setContractAddr(privateKey, bigIntId, Address(contractAddr))
            Log.i(TAG, "DApp contractAddr updated, id=$id")
        }
        if (officialUrl != existing.officialUrl) {
            dAppManager.setOfficialUrl(privateKey, bigIntId, officialUrl)
            Log.i(TAG, "DApp officialUrl updated, id=$id")
        }
        if (officialEmail != existing.officialEmail) {
            dAppManager.setOfficialEmail(privateKey, bigIntId, officialEmail)
            Log.i(TAG, "DApp officialEmail updated, id=$id")
        }
        if (officialAccount != existing.officialAccount && officialAccount.isNotBlank()) {
            dAppManager.setOfficialAccount(privateKey, bigIntId, Address(officialAccount))
            Log.i(TAG, "DApp officialAccount updated, id=$id")
        }
        if (keyword != existing.keyword) {
            dAppManager.setKeyword(privateKey, bigIntId, keyword)
            Log.i(TAG, "DApp keyword updated, id=$id")
        }
        Log.i(TAG, "DApp updated on chain, id=$id")

        // Update local cache
        val index = cachedDApps.indexOfFirst { it.id == id }
        if (index >= 0) {
            val updated = cachedDApps[index].copy(
                name = name,
                url = url,
                description = description,
                iconUrl = iconUrl,
                contractAddr = contractAddr,
                officialUrl = officialUrl,
                officialEmail = officialEmail,
                officialAccount = officialAccount,
                keyword = keyword,
                updatedAt = System.currentTimeMillis()
            )
            cachedDApps[index] = updated
            saveDApps(wallet, cachedDApps)
            dAppsSubject.onNext(cachedDApps.toList())
            return updated
        }

        // If not found locally, refresh from chain
        refresh()
        val refreshed = cachedDApps.find { it.id == id }
            ?: throw IllegalArgumentException("DApp not found after chain update")
        return refreshed
    }

    fun removeDApp(id: String) {
        val wallet = getActiveSafe4Wallet()
            ?: throw IllegalStateException("No active SAFE4 wallet")

        val privateKey = getPrivateKey()
        val bigIntId = try {
            BigInteger(id)
        } catch (e: NumberFormatException) {
            throw IllegalArgumentException("Invalid DApp id for chain removal: $id")
        }

        // Remove from chain
        dAppManager.remove(privateKey, bigIntId)
        Log.i(TAG, "DApp removed from chain, id=$id")

        cachedDApps.removeAll { it.id == id }
        saveDApps(wallet, cachedDApps)
        dAppsSubject.onNext(cachedDApps.toList())
    }

    /**
     * Get the payment amount required for setting a DApp logo.
     */
    fun getLogoPayAmount(): BigInteger {
        return dAppManager.getLogoPayAmount()
    }

    /**
     * Check if a runUrl is already registered on chain.
     */
    fun isRunUrlExists(url: String): Boolean {
        return try {
            dAppManager.existRunUrl(url)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to check existRunUrl: $url", e)
            false
        }
    }

    /**
     * Update DApp logo on chain. Logo must be <= 128KB.
     */
    fun setLogo(id: String, logoBytes: ByteArray): String {
        val privateKey = getPrivateKey()
        val bigIntId = try {
            BigInteger(id)
        } catch (e: NumberFormatException) {
            throw IllegalArgumentException("Invalid DApp id for setLogo: $id")
        }
        return dAppManager.setLogo(privateKey, bigIntId, logoBytes)
    }

    // region Logo cache

    /**
     * logo 缓存目录按链区分。
     * 测试网与主网的 dApp id 都是各自链上的自增序号，不隔离会互相覆盖图片。
     */
    private fun logoCacheDir(chainType: Int = currentChainType()): File {
        val dir = File(App.instance.cacheDir, "dapp_logos/$chainType")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun getLogoFile(id: String, chainType: Int = currentChainType()): File =
        File(logoCacheDir(chainType), "${id}.png")

    /**
     * Get DApp logo bytes from chain.
     */
    fun getLogo(id: String, chainType: Int = currentChainType()): ByteArray? {
        val bigIntId = try {
            BigInteger(id)
        } catch (e: NumberFormatException) {
            return null
        }
        val manager = snapshotManager(chainType) ?: return null
        return try {
            manager.getLogo(bigIntId)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get logo for id=$id", e)
            null
        }
    }

    /**
     * Get cached logo file path for a DApp. Returns file absolute path if cached, null otherwise.
     */
    fun getCachedLogoPath(id: String, chainType: Int = currentChainType()): String? {
        val file = getLogoFile(id, chainType)
        return if (file.exists() && file.length() > 0) file.absolutePath else null
    }

    /**
     * Get cached logo bytes for a DApp. Returns bytes if cached, null otherwise.
     */
    fun getCachedLogoBytes(id: String): ByteArray? {
        val file = getLogoFile(id)
        return if (file.exists() && file.length() > 0) file.readBytes() else null
    }

    /**
     * Cache logo bytes to local file immediately (e.g. after successful upload).
     */
    fun cacheLogoForId(id: String, bytes: ByteArray) {
        try {
            getLogoFile(id).writeBytes(bytes)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to cache logo for id=$id", e)
        }
    }

    /**
     * Fetch logo from chain and cache to local file. Returns cached file path or null.
     */
    fun fetchAndCacheLogo(id: String, chainType: Int = currentChainType()): String? {
        if (currentChainType() != chainType) return null
        // Check cache first
        val cached = getCachedLogoPath(id, chainType)
        if (cached != null) return cached

        val bytes = getLogo(id, chainType)
        if (bytes != null && bytes.isNotEmpty()) {
            if (currentChainType() != chainType) return null
            try {
                getLogoFile(id, chainType).writeBytes(bytes)
                return getLogoFile(id, chainType).absolutePath
            } catch (e: Exception) {
                Log.e(TAG, "Failed to write logo cache for id=$id", e)
            }
        }
        return null
    }

    /**
     * Background fetch and cache logos for all DApps that don't have cached logos.
     */
    fun cacheAllLogos(dApps: List<ManagedDAppItem>, chainType: Int = currentChainType()) {
        Thread {
            dApps.forEach { dapp ->
                if (currentChainType() != chainType) return@Thread
                if (dapp.id.toBigIntegerOrNull() != null) {
                    try {
                        fetchAndCacheLogo(dapp.id, chainType)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to cache logo for DApp ${dapp.id}", e)
                    }
                }
            }
        }.start()
    }

    /** Background logo cache by numeric chain ids (market list merge). */
    fun cacheLogosByIds(ids: List<String>, chainType: Int = currentChainType()) {
        Thread {
            ids.distinct().forEach { id ->
                if (currentChainType() != chainType) return@Thread
                if (id.toBigIntegerOrNull() != null) {
                    try {
                        fetchAndCacheLogo(id, chainType)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to cache logo for DApp $id", e)
                    }
                }
            }
        }.start()
    }

    fun getCachedManagedDApps(): List<ManagedDAppItem> = cachedDApps.toList()

    fun getCachedManagedDAppIds(): Set<String> =
        cachedDApps.map { it.id }.filter { id -> id.all { it.isDigit() } }.toSet()

    // endregion

    /**
     * 链切换后重置状态。
     *
     * 清空内存缓存、丢弃旧的链绑定，再按新链读取缓存并重新同步。
     * 由 [io.horizontalsystems.bankwallet.modules.blockchainsettings.BlockchainSettingsViewModel]
     * 在切换测试网开关时调用，否则旧链的 dApp 会残留在新链列表中。
     */
    fun onChainChanged() {
        // 先作废一切进行中的旧链 sync / logo 拉取，再清缓存换绑
        syncGeneration++
        Log.d(TAG, "onChainChanged: 链已切换为 ${chainLabel()}，重置 dApp 缓存与链绑定 (gen=$syncGeneration)")
        cachedDApps.clear()
        boundChainType = -1
        bound = null

        val wallet = getActiveSafe4Wallet()
        if (wallet != null) {
            cachedDApps.addAll(getStoredDApps(wallet))
            logDApps("onChainChanged(缓存)", cachedDApps)
        }
        dAppsSubject.onNext(cachedDApps.toList())

        if (wallet != null) {
            Thread {
                try {
                    syncChainDApps()
                } catch (e: Exception) {
                    Log.e(TAG, "onChainChanged sync error", e)
                }
            }.start()
        }
    }

    fun getDApps(): List<ManagedDAppItem> = cachedDApps

    fun getDAppsObservable() = dAppsSubject

    fun refresh() {
        Thread {
            try {
                syncChainDApps()
            } catch (e: Exception) {
                Log.e(TAG, "refresh error", e)
                emitCached()
            }
        }.start()
    }

    // region Draft save/load for registration form

    private fun draftKey(chainType: Int = currentChainType()): String = "${DRAFT_KEY}_$chainType"

    fun saveDraftDApp(state: Safe4DAppModule.RegisterUiState) {
        try {
            val json = gson.toJson(DraftDApp.fromRegisterState(state))
            prefs.edit { putString(draftKey(), json) }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save DApp draft", e)
        }
    }

    fun loadDraftDApp(): Safe4DAppModule.RegisterUiState? {
        return try {
            val json = prefs.getString(draftKey(), null)
            if (json.isNullOrEmpty()) return null
            val draft = gson.fromJson(json, DraftDApp::class.java)
            draft?.toRegisterState()
        } catch (e: Exception) {
            null
        }
    }

    fun clearDraftDApp() {
        prefs.edit { remove(draftKey()) }
    }

    // endregion

    override fun clear() {
        // 释放链绑定，下次使用时按当前链重新建立。
        // 保留内存缓存，避免返回页面时列表闪空；链切换由 onChainChanged 处理。
        boundChainType = -1
        bound = null
    }
}

private data class DraftDApp(
    val name: String = "",
    val url: String = "",
    val description: String = "",
    val iconUrl: String = "",
    val contractAddr: String = "",
    val officialUrl: String = "",
    val officialEmail: String = "",
    val keyword: String = ""
) {
    companion object {
        fun fromRegisterState(state: Safe4DAppModule.RegisterUiState): DraftDApp {
            return DraftDApp(
                name = state.name,
                url = state.url,
                description = state.description,
                iconUrl = state.iconUrl,
                contractAddr = state.contractAddr,
                officialUrl = state.officialUrl,
                officialEmail = state.officialEmail,
                keyword = state.keyword
            )
        }
    }

    fun toRegisterState(): Safe4DAppModule.RegisterUiState {
        return Safe4DAppModule.RegisterUiState(
            name = name,
            url = url,
            description = description,
            iconUrl = iconUrl,
            contractAddr = contractAddr,
            officialUrl = officialUrl,
            officialEmail = officialEmail,
            keyword = keyword
        )
    }
}
