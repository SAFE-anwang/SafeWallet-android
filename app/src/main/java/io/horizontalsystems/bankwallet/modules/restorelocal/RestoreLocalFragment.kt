package io.horizontalsystems.bankwallet.modules.restorelocal

import android.os.Parcelable
import io.horizontalsystems.walletkit.core.stats.StatPage
import kotlinx.parcelize.Parcelize

/** Legacy fragment navigation arg holder; routes to [io.horizontalsystems.walletkit.modules.restorelocal.RestoreLocalPage]. */
object RestoreLocalFragment {
    @Parcelize
    data class Input(
        val popOffOnSuccess: Int,
        val popOffInclusive: Boolean,
        val jsonFile: String,
        val fileName: String?,
        val statPage: StatPage,
    ) : Parcelable
}
