package io.horizontalsystems.bankwallet.modules.send.evm.confirmation

import androidx.lifecycle.ViewModel
import io.horizontalsystems.walletkit.core.managers.EvmKitWrapper

class EvmKitWrapperHoldingViewModel(val evmKitWrapper: EvmKitWrapper): ViewModel()
