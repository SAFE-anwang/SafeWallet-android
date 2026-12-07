package io.horizontalsystems.walletkit.modules.safe4

import android.os.Parcelable
import androidx.room.Entity
import com.google.gson.annotations.SerializedName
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

}
