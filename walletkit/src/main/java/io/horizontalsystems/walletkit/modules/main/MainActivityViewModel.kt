package io.horizontalsystems.walletkit.modules.main

import android.content.Intent
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope

import io.horizontalsystems.core.IKeyStoreManager
import io.horizontalsystems.core.ISystemInfoManager
import io.horizontalsystems.core.security.KeyStoreValidationError
import io.horizontalsystems.dapp.core.HSDAppEvent
import io.horizontalsystems.marketkit.models.CoinPrice
import io.horizontalsystems.tonkit.models.SignTransaction
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.IAccountManager
import io.horizontalsystems.walletkit.core.ILocalStorage
import io.horizontalsystems.walletkit.core.KeystoreAuthLogger
import io.horizontalsystems.walletkit.core.managers.DAppRequestEntityWrapper
import io.horizontalsystems.walletkit.core.managers.TonConnectManager
import io.horizontalsystems.walletkit.core.managers.UserManager
import io.horizontalsystems.walletkit.core.ViewModelUiState
import io.horizontalsystems.walletkit.IKeyStoreManager
import io.horizontalsystems.walletkit.ISystemInfoManager
import io.horizontalsystems.walletkit.modules.safe4.node.LockRecordManager
import io.horizontalsystems.walletkit.modules.safe4.safeprice.SRC20InfoService
import io.horizontalsystems.walletkit.modules.walletconnect.WCDelegate
import io.horizontalsystems.walletkit.security.KeyStoreValidationError
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.rx2.collect

class MainActivityViewModel(
    private val userManager: UserManager,
    private val accountManager: IAccountManager,
    private val systemInfoManager: ISystemInfoManager,
    private val keyStoreManager: IKeyStoreManager,
    private val localStorage: ILocalStorage
) : ViewModelUiState<MainUIState>() {

    val navigateToMainLiveData = MutableLiveData<String?>(null)
    val wcEvent = MutableLiveData<HSDAppEvent?>()
    val intentLiveData = MutableLiveData<Intent?>()

    var mainShowedOnce = localStorage.mainShowedOnceFlow.value

    override fun createState() = MainUIState(
        mainShowedOnce = mainShowedOnce
    )

    init {
        viewModelScope.launch {
            localStorage.mainShowedOnceFlow.collect {
                mainShowedOnce = it
                emitState()
            }
        }

        viewModelScope.launch {
            userManager.currentUserLevelFlow.collect {
                navigateToMainLiveData.postValue(UUID.randomUUID().toString())
            }
        }
        viewModelScope.launch {
            WCDelegate.walletEvents.collect {
                wcEvent.value = it
            }
        }

        viewModelScope.launch {
            accountManager.activeAccountStateFlow.collect {
                LockRecordManager.switchWallet()
            }
        }
        updateSRC20Price()
    }

    fun onWcEventHandled() {
        wcEvent.value = null
    }

    fun reEmitPendingWcEventIfNeeded() {
        if (wcEvent.value != null) return

        WCDelegate.sessionRequestEvent?.let {
            wcEvent.value = HSDAppEvent.SessionRequest(it)
            return
        }
        WCDelegate.sessionProposalEvent?.let {
            wcEvent.value = HSDAppEvent.SessionProposal(it)
        }
    }

    fun validate() {
        KeystoreAuthLogger.info("MainVM", "validate() called | systemLockOff=${systemInfoManager.isSystemLockOff}")

        if (systemInfoManager.isSystemLockOff) {
            KeystoreAuthLogger.warning("MainVM", "No system lock set")
            throw MainScreenValidationError.NoSystemLock()
        }

        try {
            KeystoreAuthLogger.info("MainVM", "Calling keyStoreManager.validateKeyStore()...")
            keyStoreManager.validateKeyStore()
            // Reset retry counter on successful validation
            KeystoreAuthLogger.info("MainVM", "validateKeyStore() PASSED | resetting retryCount from $keyStoreAuthRetryCount to 0")
            keyStoreAuthRetryCount = 0
        } catch (e: KeyStoreValidationError.UserNotAuthenticated) {
            keyStoreAuthRetryCount++
            KeystoreAuthLogger.warning("MainVM", "validateKeyStore() → UserNotAuthenticated | retryCount=$keyStoreAuthRetryCount/$MAX_KEYSTORE_AUTH_RETRY", e)
            if (keyStoreAuthRetryCount > MAX_KEYSTORE_AUTH_RETRY) {
                KeystoreAuthLogger.error("MainVM", "Retry count EXCEEDED max ($MAX_KEYSTORE_AUTH_RETRY) | throwing KeystoreRuntimeException")
                throw MainScreenValidationError.KeystoreRuntimeException()
            }
            throw MainScreenValidationError.UserAuthentication()
        } catch (e: KeyStoreValidationError.KeyIsInvalid) {
            KeystoreAuthLogger.warning("MainVM", "validateKeyStore() → KeyIsInvalid", e)
            throw MainScreenValidationError.KeyInvalidated()
        } catch (e: RuntimeException) {
            KeystoreAuthLogger.error("MainVM", "validateKeyStore() → RuntimeException", e)
            throw MainScreenValidationError.KeystoreRuntimeException()
        }

        if (accountManager.isAccountsEmpty && !localStorage.mainShowedOnce) {
            KeystoreAuthLogger.info("MainVM", "accounts empty & first launch → Welcome")
            throw MainScreenValidationError.Welcome()
        }

        KeystoreAuthLogger.info("MainVM", "validate() ALL CHECKS PASSED")
    }

    companion object {
        private const val MAX_KEYSTORE_AUTH_RETRY = 3
        private var keyStoreAuthRetryCount = 0
    }

    fun onNavigatedToMain() {
        navigateToMainLiveData.postValue(null)
    }

    fun setIntent(intent: Intent) {
        intentLiveData.postValue(intent)
    }

    fun intentHandled() {
        intentLiveData.postValue(null)
    }

    private fun updateSRC20Price() {
        viewModelScope.launch(Dispatchers.IO) {
            val service = SRC20InfoService()
            service.getPrice()
            service.itemsObservable.collect {
                val prices = it.map {
                    CoinPrice(
                        "custom-safe4-coin|eip20:${it.address.lowercase()}", "USD", it.price.toBigDecimal(), it.change.toBigDecimal(), it.change.toBigDecimal(), System.currentTimeMillis()/1000
                    )
                }
                App.marketKit.saveCoinPrice(prices)
            }
        }
    }

    class Factory : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainActivityViewModel(
                App.userManager,
                App.accountManager,
                App.systemInfoManager,
                App.keyStoreManager,
                App.localStorage,
            ) as T
        }
    }
}

data class MainUIState(val mainShowedOnce: Boolean)

sealed class MainScreenValidationError : Exception() {
    class Unlock : MainScreenValidationError()
    class NoSystemLock : MainScreenValidationError()
    class KeyInvalidated : MainScreenValidationError()
    class UserAuthentication : MainScreenValidationError()
    class KeystoreRuntimeException : MainScreenValidationError()
}
