package io.horizontalsystems.walletkit.core

import android.os.Parcelable
import androidx.annotation.IdRes
import kotlinx.parcelize.Parcelize

/**
 * Legacy Navigation Component destination ids from the app nav graph.
 * The app shell must assign these (e.g. from [io.horizontalsystems.bankwallet.R]) at startup.
 */
object LegacyFragmentNav {
    @IdRes
    var termsFragmentId: Int = 0
}

@Parcelize
data class TermsNavigationResult(val termsAccepted: Boolean) : Parcelable
