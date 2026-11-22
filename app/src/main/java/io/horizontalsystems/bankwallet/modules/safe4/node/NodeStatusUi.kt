package io.horizontalsystems.bankwallet.modules.safe4.node

import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.walletkit.modules.safe4.node.NodeStatus
import io.horizontalsystems.walletkit.ui.compose.TranslatableString

fun NodeStatus.title(): TranslatableString {
    return when (this) {
        NodeStatus.Online -> TranslatableString.ResString(R.string.Safe_Four_Node_Online)
        NodeStatus.Exception -> TranslatableString.ResString(R.string.Safe_Four_Node_Exception)
        else -> TranslatableString.PlainString("")
    }
}
