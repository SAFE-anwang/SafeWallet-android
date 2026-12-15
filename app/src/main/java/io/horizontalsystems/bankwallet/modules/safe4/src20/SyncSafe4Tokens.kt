package io.horizontalsystems.bankwallet.modules.safe4.src20

import android.util.Log
import com.tencent.mmkv.MMKV
import io.horizontalsystems.ethereumkit.api.core.RpcBlockchainSafe4
import io.horizontalsystems.ethereumkit.decorations.Constants
import io.horizontalsystems.marketkit.SafeExtend
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.Coin
import io.horizontalsystems.marketkit.models.TokenEntity
import io.horizontalsystems.marketkit.models.TokenQuery
import io.horizontalsystems.marketkit.models.TokenType
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.ISendEthereumAdapter
import io.horizontalsystems.walletkit.core.customCoinUid
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.modules.safe4.CustomToken
import io.horizontalsystems.walletkit.modules.safe4.src20.DeployType
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

object SyncSafe4Tokens {

    private const val TAG = "SyncSafe4Tokens"
    private val syncing = AtomicBoolean(false)

    /**
     * App start / network switch: warm logos from DB immediately, then pull /list/token
     * once the Safe4 adapter is ready (retry briefly — adapters often lag cold start).
     */
    fun syncOnStartup(maxAttempts: Int = 12, delayMs: Long = 1500L) {
        runCatching { warmCacheFromDb() }
            .onFailure { Log.e(TAG, "warmCacheFromDb failed", it) }

        Thread({
            repeat(maxAttempts) { attempt ->
                if (trySyncFromNetwork()) {
                    Log.d(TAG, "startup network sync started (attempt=${attempt + 1})")
                    return@Thread
                }
                try {
                    Thread.sleep(delayMs)
                } catch (_: InterruptedException) {
                    return@Thread
                }
            }
            Log.w(TAG, "startup network sync gave up after $maxAttempts attempts (adapter not ready)")
        }, "safe4-token-sync").start()
    }

    /** Legacy entry used by managers / promote; kicks a single network attempt. */
    fun getTokens() {
        if (!trySyncFromNetwork()) {
            Log.w(TAG, "getTokens skipped: Safe4 wallet/adapter not ready")
        }
    }

    fun getLogo(coinUid: String): String? {
        val mmkv = MMKV.defaultMMKV() ?: return null
        return mmkv.getString(coinUid.lowercase(), null)
            ?.takeIf { it.isNotBlank() }
            ?: mmkv.getString(coinUid, null)?.takeIf { it.isNotBlank() }
    }

    fun getContract(address: String) {
        Constants.deployContracts = App.appDatabase.customTokenDao().getAll()
            .filter { it.creator.equals(address, ignoreCase = true) }
            .map { it.address.lowercase() }
    }

    /**
     * Restore MMKV + MarketKit from CustomToken rows so balance/manager icons work
     * before the network sync finishes.
     */
    fun warmCacheFromDb() {
        App.marketKit.ensureSafeFourDisplay()
        val tokens = App.appDatabase.customTokenDao().getAll()
        Log.d(TAG, "warmCacheFromDb count=${tokens.size}")
        tokens.forEach { token ->
            val address = token.address.lowercase()
            // Official WSAFE / USDT stay on built-in coin uids — skip custom-* reinsert.
            if (SafeExtend.isSafeWsafe(address) || SafeExtend.isSafeUsdt(address)) return@forEach
            val tokenQuery = TokenQuery(BlockchainType.SafeFour, TokenType.Eip20(address))
            val coinUid = tokenQuery.customCoinUid
            SafeExtend.deployCoinHash[coinUid] = token.name

            val logo = token.logoURI.takeIf { it.isNotBlank() } ?: getLogo(coinUid)
            if (!logo.isNullOrBlank()) {
                val existing = getLogo(coinUid)
                // Prefer http(s) from DB (API logoURI); keep existing local file only as fallback
                when {
                    logo.startsWith("http") ->
                        MMKV.defaultMMKV()?.putString(coinUid.lowercase(), logo)
                    existing.isNullOrBlank() ->
                        MMKV.defaultMMKV()?.putString(coinUid.lowercase(), logo)
                }
            }

            if (!logo.isNullOrBlank()) {
                runCatching {
                    App.marketKit.insertCoin(
                        Coin(
                            uid = coinUid,
                            name = token.name,
                            code = token.symbol,
                            marketCapRank = null,
                            coinGeckoId = null,
                            image = getLogo(coinUid) ?: logo
                        )
                    )
                    App.marketKit.insertTokenEntity(
                        TokenEntity(
                            coinUid,
                            "safe4-coin",
                            "eip20",
                            token.decimals.toIntOrNull() ?: 18,
                            address
                        )
                    )
                }
            }
        }

        App.accountManager.activeAccount?.let { account ->
            val receive = App.walletManager.activeWallets
                .firstOrNull {
                    it.account == account &&
                        it.token.blockchainType == BlockchainType.SafeFour &&
                        it.token.type is TokenType.Native
                }
                ?.let {
                    (App.adapterManager.getAdapterForWallet(it) as? ISendEthereumAdapter)
                        ?.evmKitWrapper?.evmKit?.receiveAddress?.hex
                }
            if (receive != null) {
                getContract(receive)
            }
        }
    }

    private fun trySyncFromNetwork(): Boolean {
        if (!syncing.compareAndSet(false, true)) {
            // Busy: let syncOnStartup keep retrying (e.g. after network switch).
            Log.d(TAG, "trySyncFromNetwork: already in flight")
            return false
        }
        return try {
            val safeWallet = findSafe4NativeWallet() ?: return false.also {
                syncing.set(false)
            }
            val adapter = App.adapterManager.getAdapterForWallet(safeWallet) as? ISendEthereumAdapter
                ?: return false.also { syncing.set(false) }
            val blockchain = adapter.evmKitWrapper.evmKit.blockchain as? RpcBlockchainSafe4
                ?: return false.also { syncing.set(false) }

            getContract(adapter.evmKitWrapper.evmKit.receiveAddress.hex)
            val service = SRC20Service(DeployType.SRC20, blockchain.web3j)
            SyncSafe4TokensService(service, adapter.evmKitWrapper.evmKit).getTokens {
                syncing.set(false)
            }
            true
        } catch (e: Exception) {
            syncing.set(false)
            Log.e(TAG, "trySyncFromNetwork failed", e)
            false
        }
    }

    private fun findSafe4NativeWallet(): Wallet? {
        return App.walletManager.activeWallets.firstOrNull {
            it.token.blockchainType == BlockchainType.SafeFour &&
                it.coin.uid == "safe4-coin" &&
                it.token.type == TokenType.Native
        }
    }

    /**
     * After on-chain setLogo succeeds, persist a local icon immediately so
     * 资产管理 / 余额列表 show it without waiting for /list/token to index logoURI.
     */
    fun applyLocalPromotion(token: CustomToken, logoBytes: ByteArray): CustomToken {
        val address = token.address
        val localUri = cacheLogoFile(address, logoBytes)
        val remoteUri = expectedRemoteLogoUri(address)
        val updated = token.copy(logoURI = localUri, address = address.lowercase())

        val tokenQuery = TokenQuery(BlockchainType.SafeFour, TokenType.Eip20(address.lowercase()))
        val coinUid = tokenQuery.customCoinUid
        SafeExtend.deployCoinHash[coinUid] = token.name
        MMKV.defaultMMKV()?.putString(coinUid.lowercase(), localUri)
        MMKV.defaultMMKV()?.putString("${coinUid.lowercase()}_remote", remoteUri)

        runCatching {
            App.appDatabase.customTokenDao().insert(updated)
            App.appDatabase.customTokenDao().updateLogo(localUri, address.lowercase())
        }.onFailure { Log.e(TAG, "persist CustomToken logo failed", it) }

        runCatching {
            App.marketKit.removeTokenEntity(coinUid, address.lowercase())
            App.marketKit.insertCoin(
                Coin(
                    uid = coinUid,
                    name = token.name,
                    code = token.symbol,
                    marketCapRank = null,
                    coinGeckoId = null,
                    image = localUri
                )
            )
            App.marketKit.insertTokenEntity(
                TokenEntity(
                    coinUid,
                    "safe4-coin",
                    "eip20",
                    token.decimals.toIntOrNull() ?: 18,
                    address.lowercase()
                )
            )
        }.onFailure { Log.e(TAG, "marketKit logo insert failed", it) }

        Log.d(TAG, "applyLocalPromotion address=$address local=$localUri remote=$remoteUri")
        return updated.copy(logoURI = localUri)
    }

    private fun cacheLogoFile(address: String, bytes: ByteArray): String {
        val dir = File(App.instance.filesDir, "src20_logos")
        if (!dir.exists()) dir.mkdirs()
        // JPEG bytes from promotion compress; use .jpg so Coil sniffing is reliable.
        val file = File(dir, "${address.lowercase()}.jpg")
        file.writeBytes(bytes)
        // Also drop any legacy .img from earlier builds
        File(dir, "${address.lowercase()}.img").takeIf { it.exists() }?.delete()
        return "file://${file.absolutePath}"
    }

    private fun expectedRemoteLogoUri(address: String): String {
        val host = if (App.localStorage.isSafe4TestNet) {
            "https://safe4testnet.anwang.com"
        } else {
            "https://safe4.anwang.com"
        }
        return "$host/static_assets/token_logos/$address.png"
    }
}
