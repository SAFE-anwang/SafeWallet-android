package io.horizontalsystems.walletkit.modules.safe4

import android.os.Parcelable
import androidx.room.Entity
import com.google.gson.annotations.SerializedName
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.TokenQuery
import io.horizontalsystems.marketkit.models.TokenType
import io.horizontalsystems.walletkit.core.Src20LogoResolver
import io.horizontalsystems.walletkit.core.customCoinUid
import io.horizontalsystems.walletkit.modules.safe4.src20.DeployType
import kotlinx.parcelize.Parcelize

@Parcelize
@Entity(primaryKeys = ["address"])
data class CustomToken(
    @SerializedName("address") val address: String,
    @SerializedName("symbol") val symbol: String,
    @SerializedName("creator") val creator: String,
    @SerializedName("chainId") val chainId: String,
    @SerializedName("decimals") val decimals: String,
    @SerializedName("name") val name: String,
    @SerializedName("type") val type: Int,
    @SerializedName("logoURI") val logoURI: String = "",
    @SerializedName("version") val version: String? = ""
) : Parcelable {

    fun getDeployType(): DeployType {
        return DeployType.valueOf(type)
    }

    fun getTypeForVersion(): DeployType {
        val v = version.orEmpty()
        return when {
            v.contains("SRC20-mintable", ignoreCase = true) -> DeployType.SRC20Mintable
            v.contains("SRC20-burnable", ignoreCase = true) -> DeployType.SRC20Burnable
            // API /list/token often omits version; fall back to on-chain/API type field.
            v.isBlank() -> getDeployType()
            else -> DeployType.SRC20
        }
    }

    /**
     * 推广完成：接口/库表有 logoURI，或本地刚推广写入的图标缓存。
     */
    fun isPromoted(): Boolean {
        if (logoURI.isNotBlank()) return true
        val coinUid = TokenQuery(
            BlockchainType.SafeFour,
            TokenType.Eip20(address.lowercase())
        ).customCoinUid
        return !Src20LogoResolver.resolve(coinUid).isNullOrBlank()
    }

    /**
     * 币种管理列表 / 名称搜索可见性：
     * - 已推广：所有钱包可见；
     * - 创建者 == 当前钱包：本人发行（含未推广）可见；
     * - 其余未推广：不展示、不可搜；可通过「添加代币」合约地址手动加入后显示。
     */
    fun isVisibleInCoinManager(walletAddress: String?): Boolean {
        if (isPromoted()) return true
        val me = walletAddress?.lowercase() ?: return false
        return creator.equals(me, ignoreCase = true)
    }

}
