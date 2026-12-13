package io.horizontalsystems.bankwallet

import com.anwang.safewallet.safekit.netwok.SafeProvider
import com.tencent.mmkv.MMKV
import io.horizontalsystems.bankwallet.core.AppBankWalletServices
import io.horizontalsystems.bankwallet.core.adapters.nft.Safe4NftAdapter
import io.horizontalsystems.bankwallet.core.bankConfig
import io.horizontalsystems.bankwallet.core.managers.WalletRecordWriter
import io.horizontalsystems.bankwallet.core.providers.AppConfigProvider
import io.horizontalsystems.bankwallet.core.providers.nft.NftContractAssetsProvider
import io.horizontalsystems.bankwallet.core.providers.nft.NftMetadataResolver
import io.horizontalsystems.bankwallet.core.providers.nft.Safe4NftAssetsService
import io.horizontalsystems.walletkit.core.providers.nft.Safe4NftActionDetector
import io.horizontalsystems.walletkit.core.managers.NftAdapterManager
import io.horizontalsystems.walletkit.core.managers.NftMetadataSyncer
import io.horizontalsystems.walletkit.core.managers.getEvmKitManager
import io.horizontalsystems.walletkit.chain.evm.EvmChainPlugin
import io.horizontalsystems.walletkit.chain.tron.TronChainPlugin
import io.horizontalsystems.walletkit.core.managers.EvmBlockchainManager
import io.horizontalsystems.bankwallet.core.chain.SafeChainPlugin
import io.horizontalsystems.walletkit.chain.bitcoin.BitcoinCashChainPlugin
import io.horizontalsystems.walletkit.chain.bitcoin.BitcoinChainPlugin
import io.horizontalsystems.walletkit.chain.bitcoin.DashChainPlugin
import io.horizontalsystems.walletkit.chain.bitcoin.DogecoinChainPlugin
import io.horizontalsystems.walletkit.chain.bitcoin.ECashChainPlugin
import io.horizontalsystems.walletkit.chain.bitcoin.LitecoinChainPlugin
import io.horizontalsystems.walletkit.chain.monero.MoneroChainPlugin
import io.horizontalsystems.walletkit.chain.zano.ZanoChainPlugin
import io.horizontalsystems.walletkit.chain.solana.SolanaChainPlugin
import io.horizontalsystems.walletkit.chain.near.NearChainPlugin
import io.horizontalsystems.walletkit.chain.xrp.XrpChainPlugin
import io.horizontalsystems.walletkit.chain.stellar.StellarChainPlugin
import io.horizontalsystems.walletkit.chain.thorchain.MayachainChainPlugin
import io.horizontalsystems.walletkit.chain.thorchain.ThorchainChainPlugin
import io.horizontalsystems.walletkit.chain.ton.TonChainPlugin
import io.horizontalsystems.walletkit.chain.zcash.ZcashChainPlugin
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.LegacyFragmentNav
import io.horizontalsystems.walletkit.core.chain.ChainRegistry
import io.horizontalsystems.walletkit.core.ILocalStorage
import io.horizontalsystems.walletkit.core.providers.IAppConfigProvider
import io.horizontalsystems.bankwallet.modules.safe4.SafeInfoManager
import io.horizontalsystems.bankwallet.modules.safe4.node.LockRecordManager
import io.horizontalsystems.bankwallet.modules.safe4.registerSafe4TabContent
import io.horizontalsystems.bankwallet.modules.safe4.src20.SRCLockManager
import io.horizontalsystems.bankwallet.modules.safe4.src20.SyncSafe4Tokens
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.walletkit.modules.safe4.Safe4TestNetController

/**
 * Concrete Application for this app. The composition root ([App]) lives in :core;
 * :app only supplies the flavor/BuildConfig-backed configuration.
 */
class MainApp : App() {
    override fun onCreate() {
        // 与 safewallet3 一致：未捕获异常写入本地 crash_logs.txt，再交给系统默认处理
        val walletRecordWriter = WalletRecordWriter(this)
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            walletRecordWriter.writeCrashLog(thread, throwable)
            defaultHandler?.uncaughtException(thread, throwable)
        }

        // Must run before any MMKV.defaultMMKV() / mmkvWithID() usage (e.g. MainActivity, NFT cache).
        MMKV.initialize(this)
        // Resolve SRC20 logos as early as possible (balance / coin list paint during init).
        io.horizontalsystems.walletkit.core.Src20LogoResolver.resolve =
            io.horizontalsystems.bankwallet.modules.safe4.src20.SyncSafe4Tokens::getLogo
        // Never let corrupt MMKV/API-key cache abort Application creation on covering install.
        runCatching { io.horizontalsystems.bankwallet.net.ApiKeyUtil.initApiKey() }
            .onFailure { android.util.Log.e("MainApp", "initApiKey failed", it) }
        runCatching {
            io.horizontalsystems.walletkit.core.managers.loadEvmTransactionSourcePreferenceFromStorage()
        }
        super.onCreate()
        LegacyFragmentNav.termsFragmentId = R.id.termsFragment
        LegacyFragmentNav.transactionSourceSettingFragmentId = R.id.transactionSourceSettingFragment
        LegacyFragmentNav.dappRevokeFragmentId = R.id.dappRevokeFragment
        LegacyFragmentNav.restoreMnemonicFragmentHdId = R.id.restoreMnemonicFragmentHd
        registerSafe4TabContent()
        io.horizontalsystems.bankwallet.modules.market.safetweets.registerMarketTweetsContent()
        registerSafe4TestNetSwitchHooks()
        // 跨链 gate API 在 safewallet.anwang.com（与 safewallet3 一致），勿用 safe4Api
        AppBankWalletServices.safeProvider = SafeProvider(SAFE_GATE_BASE_URL)
        SafeInfoManager.startNet()
        AppBankWalletServices.nftAdapterManager = NftAdapterManager(
            walletManager,
            evmBlockchainManager,
            customAdapterFactory = { nftKey ->
                // SAFE4 SRC721 不走 nftKit，用 insight 接口拉持仓
                if (nftKey.blockchainType != BlockchainType.SafeFour) {
                    null
                } else if (evmBlockchainManager.getBlockchain(BlockchainType.SafeFour) == null) {
                    null
                } else {
                    val evmKitWrapper = evmBlockchainManager
                        .getEvmKitManager(BlockchainType.SafeFour)
                        .getEvmKitWrapper(nftKey.account, BlockchainType.SafeFour)
                    Safe4NftAdapter(evmKitWrapper)
                }
            }
        )
        AppBankWalletServices.nftMetadataResolver = NftMetadataResolver(evmBlockchainManager)
        AppBankWalletServices.nftMetadataSyncer = NftMetadataSyncer(
            AppBankWalletServices.nftAdapterManager,
            nftMetadataManager,
            nftStorage,
        ).also { it.start() }
        AppBankWalletServices.nftContractAssetsProvider = NftContractAssetsProvider(evmBlockchainManager)
        Safe4NftActionDetector.isNftContract = Safe4NftAssetsService::isNftContract
        // Warm SRC20 logo / MarketKit cache from DB so icons appear before network sync.
        runCatching { SyncSafe4Tokens.warmCacheFromDb() }
            .onFailure { android.util.Log.e("MainApp", "warmCacheFromDb failed", it) }
    }

    private fun registerSafe4TestNetSwitchHooks() {
        Safe4TestNetController.onBeforeSwitch = {
            LockRecordManager.cancelAllSyncTasks()
            SRCLockManager.cancelSync()
        }
        Safe4TestNetController.onAfterSwitch = {
            // 主网/测试网切换后按 netType 重新拉取 gate 配置
            AppBankWalletServices.safeProvider = SafeProvider(SAFE_GATE_BASE_URL)
            SafeInfoManager.startNet()
            LockRecordManager.switchNetwork()
            SRCLockManager.syncLockInfo()
            // Refresh SRC20 asset list / logo cache for the new network
            SyncSafe4Tokens.syncOnStartup()
            // 主网/测试网 NFT 索引与持仓隔离，切换后清空并重新同步
            Safe4NftAssetsService.resetCaches()
            runCatching { AppBankWalletServices.nftAdapterManager.refresh() }
        }
    }

    companion object {
        /** SafeInfo / USDT 跨链开关接口基址（非 safe4 节点 API） */
        const val SAFE_GATE_BASE_URL = "https://safewallet.anwang.com/"
    }

    override fun createAppConfigProvider(localStorage: ILocalStorage): IAppConfigProvider =
        AppConfigProvider(java.util.Random().nextInt(2), localStorage).also { config ->
            io.horizontalsystems.uniswapkit.TradeManager.safeSwapv2Safe4Router = config.safeSwapv2Safe4Router
            io.horizontalsystems.uniswapkit.TradeManager.safeSwapv2Safe4Factory = config.safeSwapv2Safe4Factory
            io.horizontalsystems.uniswapkit.TradeManager.safeSwapv2Safe4CodeHash = config.safeSwapv2Safe4CodeHash
        }

    override fun registerChainPlugins() {
        // EVM chains come first so BlockchainType.supported keeps its pre-plugin order.
        EvmBlockchainManager.blockchainTypes.forEach { blockchainType ->
            ChainRegistry.register(EvmChainPlugin(blockchainType))
        }
        // Tron right after the EVM chains keeps its pre-plugin position in BlockchainType.supported.
        ChainRegistry.register(TronChainPlugin())
        ChainRegistry.register(BitcoinChainPlugin())
        ChainRegistry.register(BitcoinCashChainPlugin())
        ChainRegistry.register(ECashChainPlugin())
        ChainRegistry.register(LitecoinChainPlugin())
        ChainRegistry.register(DashChainPlugin())
        ChainRegistry.register(DogecoinChainPlugin())
        ChainRegistry.register(SafeChainPlugin())
        // Registration order defines the tail of BlockchainType.supported:
        // bitcoin, bitcoinCash, ecash, litecoin, dash, dogecoin, monero, zano, zcash, …
        // (SAFE3 stays registered for adapters but is filtered out of `supported`; Coin Manager lists it last.)
        ChainRegistry.register(MoneroChainPlugin({ App.instance }, { App.moneroNodeManager }))
        ChainRegistry.register(ZanoChainPlugin({ App.zanoNodeManager }, { App.backgroundManager }))
        ChainRegistry.register(ZcashChainPlugin({ App.instance }, { App.zcashEndpointManager }, { App.localStorage }))
        ChainRegistry.register(SolanaChainPlugin({ BuildConfig.ALCHEMY_API_KEY }, { BuildConfig.SOLANA_JUPITER_API_KEY }))
        ChainRegistry.register(StellarChainPlugin())
        ChainRegistry.register(XrpChainPlugin())
        ChainRegistry.register(NearChainPlugin())
        ChainRegistry.register(TonChainPlugin())
        ChainRegistry.register(ThorchainChainPlugin())
        ChainRegistry.register(MayachainChainPlugin())
    }
}
