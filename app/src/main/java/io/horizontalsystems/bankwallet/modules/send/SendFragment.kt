package io.horizontalsystems.bankwallet.modules.send

import android.os.Parcelable
import io.horizontalsystems.walletkit.entities.Wallet
import kotlinx.parcelize.Parcelize

/**
 * Navigation input for legacy Safe send flow ([io.horizontalsystems.bankwallet.modules.safe4.safesend.SafeSendFragment]).
 */
object SendFragment {
    @Parcelize
    data class Input(
        val wallet: Wallet?,
        val title: String = "",
    ) : Parcelable
}
