package io.horizontalsystems.bankwallet.modules.main

import android.annotation.SuppressLint
import android.content.Intent
import android.app.AlertDialog
import android.graphics.Color
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View.GONE
import android.view.View.VISIBLE
import android.widget.Toast
import android.os.Handler
import android.util.Log
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.NavHostFragment
import com.google.gson.Gson
import com.tencent.mmkv.MMKV
import com.xuexiang.xupdate.XUpdate
import com.xuexiang.xupdate.entity.UpdateEntity
import com.xuexiang.xupdate.entity.UpdateError.ERROR.CHECK_NO_NEW_VERSION
import com.xuexiang.xupdate.listener.IUpdateParseCallback
import com.xuexiang.xupdate.proxy.IUpdateParser
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.bankwallet.core.KeystoreAuthLogger
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.BaseActivity
import io.horizontalsystems.walletkit.core.slideFromBottom
import io.horizontalsystems.walletkit.core.slideFromBottomForResult
import io.horizontalsystems.walletkit.hideKeyboard
import io.horizontalsystems.walletkit.helpers.HudHelper
import io.horizontalsystems.walletkit.modules.keystore.KeyStoreActivity
import io.horizontalsystems.walletkit.modules.main.MainActivityViewModel
import io.horizontalsystems.walletkit.modules.main.MainModule
import io.horizontalsystems.walletkit.modules.main.MainScreenValidationError
import io.horizontalsystems.walletkit.modules.pin.ui.PinUnlock
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.bankwallet.modules.intro.IntroActivity
import io.horizontalsystems.bankwallet.modules.tonconnect.TonConnectNewFragment
import io.horizontalsystems.dapp.core.HSDAppEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import io.horizontalsystems.bankwallet.entities.UpgradeVersion
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.bankwallet.modules.safe4.Safe4Module
import io.horizontalsystems.bankwallet.modules.safe4.node.LockRecordManager
import io.horizontalsystems.bankwallet.modules.safe4.safeprice.SRC20InfoService
import io.horizontalsystems.bankwallet.modules.safe4.src20.SRCLockManager
import io.horizontalsystems.bankwallet.modules.safe4.src20.SyncSafe4Tokens
import io.horizontalsystems.marketkit.models.CoinPrice
import io.horizontalsystems.walletkit.modules.theme.ThemeType
import io.reactivex.schedulers.Schedulers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

class MainActivity : BaseActivity() {

    private lateinit var pinLockComposeView: ComposeView
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private val viewModel by viewModels<MainActivityViewModel> {
        MainActivityViewModel.Factory()
    }

    private var showPinLockScreen by mutableStateOf(false)

    override fun onResume() {
        super.onResume()
        KeystoreAuthLogger.info("MainAct", "onResume → triggering validate()")
        validate()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.setIntent(intent)
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        KeystoreAuthLogger.init(applicationContext)
        KeystoreAuthLogger.info("MainAct", "onCreate | logFile=${KeystoreAuthLogger.getLogFile()?.absolutePath}")

        if (App.localStorage.currentTheme == ThemeType.Blue) {
            setTheme(R.style.Theme_AppTheme_DayNightBlue)
            window.statusBarColor = getColor(R.color.safe_blue)
        }
        setContentView(R.layout.activity_main)

        // Align with safewallet2 MainActivityViewModel.updateSRC20Price():
        // SRC20 prices come from Safe4 /list/market/prices (not HS MarketKit)
        updateSRC20Price()

        pinLockComposeView = findViewById(R.id.pinLockComposeView)

        val navHost =
            supportFragmentManager.findFragmentById(R.id.fragmentContainerView) as NavHostFragment
        val navController = navHost.navController

        navController.setGraph(R.navigation.main_graph, intent.extras)
        navController.addOnDestinationChangedListener { _, _, _ ->
            currentFocus?.hideKeyboard(this)
        }

        viewModel.navigateToMainLiveData.observe(this) {
            if (it != null) {
                navController.popBackStack(navController.graph.startDestinationId, false)
                viewModel.onNavigatedToMain()
            }
        }

        viewModel.wcEvent.observe(this) { wcEvent ->
            if (wcEvent != null) {
                when (wcEvent) {
                    is HSDAppEvent.SessionRequest -> {
                        navController.slideFromBottom(R.id.wcRequestFragment)
                    }

                    is HSDAppEvent.SessionProposal -> {
                        if (!MainModule.isOpenDapp) {
                            navController.slideFromBottom(R.id.wcSessionBottomSheetDialog)
                        }
                    }

                    is HSDAppEvent.Error -> {
                        navHost.view?.let {
                            HudHelper.showErrorMessage(it, wcEvent.throwable.message ?: "Error")
                        }
                    }

                    is HSDAppEvent.SessionSettled -> {
                        navHost.view?.let {
                            HudHelper.showSuccessMessage(it, getString(R.string.Hud_Text_Connected))
                        }
                    }

                    else -> {}
                }

                viewModel.onWcEventHandled()
            }
        }

        viewModel.setIntent(intent)

        pinLockComposeView.setContent {
            ComposeAppTheme {
                PinUnlock(isLocked = showPinLockScreen)
            }
        }

        observeLockState()

        startUpgradeVersion()
        App.accountManager.activeAccount
        Thread(
            Runnable {
                Thread.sleep(2000)
                SyncSafe4Tokens.getTokens()
            }
        ).start()
        Handler(mainLooper).postDelayed(
            Runnable {
                SRCLockManager.syncLockInfo()
            },
            10000
        )
        viewModel.viewModelScope.launch {
            LockRecordManager.newProposalRecordState.collectLatest {
                if (it && MMKV.defaultMMKV()?.decodeBool("not_hint_new_proposal", false) == false) {
                    withContext(Dispatchers.Main) {
                        val dialog = AlertDialog.Builder(this@MainActivity)
                            .setTitle("提案")
                            .setMessage("有新的提案，是否查看?")
                            .setPositiveButton("查看"
                            ) { p0, p1 ->
                                LockRecordManager.updateProposalStatus()
                                p0.dismiss()
                                Safe4Module.handlerNode(Safe4Module.SafeFourType.Proposal, navController)
                            }
                            .setNegativeButton("不在提醒") { p0, p1 ->
                                MMKV.defaultMMKV()?.encode("not_hint_new_proposal", true)
                                LockRecordManager.updateProposalStatus()
                                p0.dismiss()
                            }.create()
                        if (App.localStorage.currentTheme == ThemeType.Blue) {
                            dialog.setOnShowListener {
                                // 获取按钮并修改颜色
                                val positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                                val negativeButton = dialog.getButton(AlertDialog.BUTTON_NEGATIVE)

                                positiveButton.setTextColor(Color.BLACK)
                                negativeButton.setTextColor(Color.GRAY)
                            }
                        }
                        dialog.show()
                    }
                }

            }
        }
    }

    private fun observeLockState() {
        scope.launch {
            App.pinComponent.isLockedFlow.collect { isLocked ->
                // Skip if already in the desired state to avoid redundant recomposition
                if (showPinLockScreen == isLocked) return@collect

                showPinLockScreen = isLocked
                pinLockComposeView.visibility = if (isLocked) { VISIBLE } else { GONE }

                if (isLocked) {
                    // Hide the keyboard so it doesn't end up on top of / behind the pin-unlock
                    // screen when a screen underneath requests focus while the app is locked.
                    currentFocus?.hideKeyboard(this@MainActivity)
                }
            }
        }
    }

    private fun closeAfterDelay() {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        handler.postDelayed({
            finish()
        }, 1000)
    }

    private fun validate() = try {
        KeystoreAuthLogger.info("MainAct", "validate() → calling viewModel.validate()...")
        viewModel.validate()
        KeystoreAuthLogger.info("MainAct", "validate() → ALL CHECKS PASSED")
    } catch (e: MainScreenValidationError.NoSystemLock) {
        KeystoreAuthLogger.warning("MainAct", "validate() → NoSystemLock | redirect to KeyStoreActivity")
        KeyStoreActivity.startForNoSystemLock(this)
        finish()
    } catch (e: MainScreenValidationError.KeyInvalidated) {
        KeystoreAuthLogger.warning("MainAct", "validate() → KeyInvalidated | redirect to KeyStoreActivity")
        KeyStoreActivity.startForInvalidKey(this)
        finish()
    } catch (e: MainScreenValidationError.UserAuthentication) {
        KeystoreAuthLogger.warning("MainAct", "validate() → UserAuthentication | redirect to KeyStoreActivity")
        KeyStoreActivity.startForUserAuthentication(this)
        finish()
    } catch (e: MainScreenValidationError.Welcome) {
        // Intro is hosted inside MainFragment → Nav3(EntryPage); do not leave MainActivity.
        KeystoreAuthLogger.info("MainAct", "validate() → Welcome | staying on MainFragment/Nav3 intro")
    } catch (e: MainScreenValidationError.KeystoreRuntimeException) {
        KeystoreAuthLogger.error("MainAct", "validate() → KeystoreRuntimeException | showing Toast & finishing")
        Toast.makeText(this, R.string.Alert_KeystoreAuthFailedDescription, Toast.LENGTH_LONG).show()
        finish()
    }


    fun openSend(wallet: Wallet) {
        /*startActivity(Intent(this, SendActivity::class.java).apply {
        putExtra(SendActivity.WALLET, wallet)
    })*/
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        LockRecordManager.exit()
    }

    private fun startUpgradeVersion() {
        XUpdate.get()
                .isWifiOnly(false) // By default, only version updates are checked under WiFi
                .isGet(true) // The default setting uses Get request to check versions
                .isAutoMode(false) // The default setting is non automatic mode
                .setOnUpdateFailureListener { error ->
                    // Set listening for version update errors
                    if (error.code != CHECK_NO_NEW_VERSION) {          // Handling different errors

                    }
                }
                .supportSilentInstall(true) // Set whether silent installation is supported. The default is true
                .setIUpdateHttpService(OKHttpUpdateHttpService()) // This must be set! Realize the network request function.
                .init(this.application)
       val build =  XUpdate.newBuild(this)
                .updateUrl("https://safewallet.anwang.com/v1/getLatestApp")
                .updateParser(object : IUpdateParser {
                    override fun parseJson(json: String?): UpdateEntity? {
                        Log.e("VersionUpdate", "json=$json")
                        val gson = Gson()
                        val result = gson.fromJson<UpgradeVersion>(json, UpgradeVersion::class.java)
                        if (result != null) {
                            return UpdateEntity()
                                    .setHasUpdate(getVersionCode() < result.versionCode)
                                    .setIsIgnorable(true)
                                    .setVersionCode(result.versionCode)
                                    .setVersionName(result.version)
                                    .setUpdateContent(result.upgradeMsg)
                                    .setDownloadUrl(result.url)
                        }
                        return null
                    }

                    override fun parseJson(json: String?, callback: IUpdateParseCallback?) {

                    }

                    override fun isAsyncParser(): Boolean {
                        return false
                    }
                })
        if (App.localStorage.currentTheme == ThemeType.Blue) {
            build.promptButtonTextColor(Color.BLACK)
        }
        build.update()
    }

    private fun getVersionCode(): Int {
        try {
            val packageManager = packageManager
            val packageInfo = packageManager.getPackageInfo(packageName, 0)
            return packageInfo.versionCode
        } catch (e: PackageManager.NameNotFoundException) {

        }
        return 0
    }

    /**
     * Port of safewallet2 MainActivityViewModel.updateSRC20Price().
     * Pulls SRC20 quotes from Safe4 market API and injects into MarketKit
     * as custom-safe4-coin|eip20:{address} — separate from HS coin prices.
     */
    private fun updateSRC20Price() {
        scope.launch(Dispatchers.IO) {
            try {
                val currencyCode = App.currencyManager.baseCurrency.code
                // Native safe4-coin via MarketKit Safe API (safe-anwang) — same feed as BEP20/ERC20 SAFE
                try {
                    App.marketKit.refreshCoinPrices(currencyCode)
                    seedSafe4FromSafeCoin(currencyCode)
                } catch (e: Exception) {
                    Log.e("MainActivity", "refreshCoinPrices failed", e)
                }

                val service = SRC20InfoService()
                service.itemsObservable
                    .subscribeOn(Schedulers.io())
                    .subscribe({ list ->
                        val now = System.currentTimeMillis() / 1000
                        val prices = mutableListOf<CoinPrice>()
                        list.forEach { item ->
                            val price = item.price.toBigDecimalOrNull() ?: return@forEach
                            val change = item.change.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO
                            val addr = item.address.lowercase()
                            prices.add(
                                CoinPrice(
                                    "custom-safe4-coin|eip20:$addr",
                                    currencyCode,
                                    price,
                                    change,
                                    change,
                                    now
                                )
                            )
                            // WSAFE / native wrapper — also feed native safe4-coin
                            if (addr == "0x0000000000000000000000000000000000001101") {
                                prices.add(
                                    CoinPrice("safe4-coin", currencyCode, price, change, change, now)
                                )
                                prices.add(
                                    CoinPrice("safe-coin", currencyCode, price, change, change, now)
                                )
                            }
                        }
                        if (prices.isNotEmpty()) {
                            App.marketKit.saveCoinPrice(prices)
                        }
                        // Ensure native Safe4 row has a price even when WSAFE is absent from SRC20 list
                        seedSafe4FromSafeCoin(currencyCode)
                    }, { e ->
                        Log.e("MainActivity", "updateSRC20Price failed", e)
                    })
                service.getPrice()
            } catch (e: Exception) {
                Log.e("MainActivity", "updateSRC20Price error", e)
            }
        }
    }

    /** Persist safe-coin spot as safe4-coin so the native Safe4 row is not N/A. */
    private fun seedSafe4FromSafeCoin(currencyCode: String) {
        try {
            val safe = App.marketKit.coinPrice("safe-coin", currencyCode) ?: return
            val now = System.currentTimeMillis() / 1000
            App.marketKit.saveCoinPrice(
                listOf(
                    safe.copy(coinUid = "safe4-coin", currencyCode = currencyCode, timestamp = now)
                )
            )
        } catch (e: Exception) {
            Log.e("MainActivity", "seedSafe4FromSafeCoin failed", e)
        }
    }
}
