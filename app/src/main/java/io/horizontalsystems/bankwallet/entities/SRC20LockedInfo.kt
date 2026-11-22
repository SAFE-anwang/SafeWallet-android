package io.horizontalsystems.bankwallet.entities

import androidx.room.Entity
import java.math.BigInteger

@Entity(primaryKeys = ["id", "contract"])
data class SRC20LockedInfo(
    val id: String,
    val address: String,
    val amount: BigInteger,
    val lockDay: Int,
    val startHeight: Long,
    val unlockHeight: Long,
    val contract: String,
    val chainType: Int = 0
)

fun SRC20LockedInfo.toWalletKit(): io.horizontalsystems.walletkit.entities.SRC20LockedInfo =
    io.horizontalsystems.walletkit.entities.SRC20LockedInfo(
        id,
        address,
        amount,
        lockDay,
        startHeight,
        unlockHeight,
        contract,
        chainType,
    )
