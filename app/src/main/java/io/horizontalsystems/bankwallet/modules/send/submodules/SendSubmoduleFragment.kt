package io.horizontalsystems.bankwallet.modules.send.submodules

import androidx.fragment.app.Fragment
import io.horizontalsystems.walletkit.core.BaseFragment

abstract class SendSubmoduleFragment : BaseFragment() {
    abstract fun init()
}
