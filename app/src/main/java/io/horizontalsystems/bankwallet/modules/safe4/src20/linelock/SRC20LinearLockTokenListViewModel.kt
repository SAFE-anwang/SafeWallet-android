package io.horizontalsystems.bankwallet.modules.safe4.src20.linelock

import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.ViewModelUiState
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.TokenType
import java.math.BigDecimal

class SRC20LinearLockTokenListViewModel(
    private val safe4Wallet: Wallet,
) : ViewModelUiState<SRC20LinearLockTokenListViewModel.UiState>() {

    private var items: List<SRC20LinearLockModule.TokenItem> = emptyList()

    init {
        refresh()
    }

    fun refresh() {
        items = App.walletManager.activeWallets
            .filter {
                it.account == safe4Wallet.account &&
                    it.token.blockchainType is BlockchainType.SafeFour &&
                    it.token.type is TokenType.Eip20 &&
                    // LP tokens are not lockable SRC20 assets (same as balance list).
                    it.token.coin.code != "safeswap-V2"
            }
            .mapNotNull { wallet ->
                val contract = (wallet.token.type as TokenType.Eip20).address
                val balance = App.adapterManager.getBalanceAdapterForWallet(wallet)
                    ?.balanceData?.available
                    ?: BigDecimal.ZERO
                if (balance <= BigDecimal.ZERO) return@mapNotNull null
                SRC20LinearLockModule.TokenItem(wallet, balance, contract)
            }
            .sortedByDescending { it.balance }
        emitState()
    }

    override fun createState() = UiState(items)

    data class UiState(val items: List<SRC20LinearLockModule.TokenItem>)
}
