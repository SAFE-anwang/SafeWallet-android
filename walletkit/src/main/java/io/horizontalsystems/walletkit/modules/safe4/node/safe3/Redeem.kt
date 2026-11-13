package io.horizontalsystems.walletkit.modules.safe4.node.safe3

import androidx.room.Entity

@Entity(primaryKeys = ["address"])
data class Redeem(
    val address: String,
    val existAvailable: Boolean,
    val existLocked: Boolean,
    val existMasterNode: Boolean,
    val success: Boolean,
    val chainType: Int = 0
)
