package io.horizontalsystems.walletkit.modules.safe4.node

import android.os.Parcelable
import androidx.room.Entity
import io.horizontalsystems.walletkit.entities.Address
import kotlinx.parcelize.Parcelize
import kotlinx.parcelize.RawValue
import java.math.BigInteger

/**
 * 节点缓存实体（超级节点与主节点共用一张表，用 [type] 区分：0=超级节点，1=主节点）。
 *
 * 主键必须是 [id]+[type]+[chainType] 的复合主键：
 * 超级节点与主节点的 id 都由链上从 1 开始各自编号，若仅用 id 作主键，
 * 主节点会与同 id 的超级节点互相覆盖（REPLACE），导致缓存数据缺失。
 */
@Entity(
    primaryKeys = ["id", "type", "chainType"]
)
data class NodeInfo(
    val id: Int,
    val addr: String,
    val creator: String,
    val enode: String,
    val description: String,
    val isOfficial: Boolean,
    val state: NodeStatus,
    val founders: List<NodeMemberInfo>,
    val incentivePlan: NodeIncentivePlan,
    val lastRewardHeight: Long,
    val createHeight: Long,
    val updateHeight: Long,
    val name: String = "",
    val isEdit: Boolean = false,
    var totalVoteNum: BigInteger = BigInteger.ZERO,
    var totalAmount: BigInteger = BigInteger.ZERO,
    var allVoteNum: BigInteger = BigInteger.ZERO,
    var availableLimit: BigInteger = BigInteger.ZERO,
    var type: Int = 0,
    var sortOrder: Int = 0,
    val chainType: Int = 0
)

@Parcelize
data class NodeMemberInfo(
    val lockID: Long,
    val addr: @RawValue Address,
    val amount: BigInteger,
    val height: Long
) : Parcelable

@Parcelize
data class NodeIncentivePlan(
    val creator: Int,
    val partner: Int,
    val voter: Int
) : Parcelable

sealed class NodeStatus {
    object Online : NodeStatus()
    object Exception : NodeStatus()

    companion object {
        fun get(state: Int): NodeStatus {
            return if (state == 1) Online else Exception
        }

        fun convert(status: NodeStatus): Int {
            return if (status == Online) 1 else 0
        }
    }
}
