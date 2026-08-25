package io.horizontalsystems.walletkit.modules.send


import io.horizontalsystems.hodler.LockTimeInterval
import io.horizontalsystems.walletkit.core.HSCaution
import io.horizontalsystems.walletkit.entities.Address
import io.horizontalsystems.walletkit.modules.safe4.src20.approve.ApproveState
import java.math.BigDecimal

data class SendUiState(
    val availableBalance: BigDecimal,
    val amountCaution: HSCaution?,
    val canBeSend: Boolean,
    val showAddressInput: Boolean,
    val address: Address,
    val lockTimeInterval: LockTimeInterval? = null,
    val lockAmountError: Boolean = false,
    val approveState: ApproveState? = null
)
