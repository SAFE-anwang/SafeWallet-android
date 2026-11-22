package io.horizontalsystems.walletkit.modules.send.evm.settings

import android.os.Parcelable
import androidx.annotation.IdRes
import androidx.core.os.bundleOf
import kotlinx.parcelize.Parcelize

object SendEvmSettingsFragment {
    private const val NAV_GRAPH_ID = "nav_graph_id"

    @Parcelize
    data class Input(@IdRes val navGraphId: Int) : Parcelable

    fun prepareParams(@IdRes navGraphId: Int) = bundleOf(NAV_GRAPH_ID to navGraphId)
}
