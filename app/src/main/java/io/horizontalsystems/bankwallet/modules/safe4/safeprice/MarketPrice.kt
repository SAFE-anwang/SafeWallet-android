package io.horizontalsystems.bankwallet.modules.safe4.safeprice

import com.google.gson.annotations.SerializedName

data class MarketPrice(
    val address: String,
    val decimals: Int,
    val name: String,
    val symbol: String,
    val price: String,
    val change: String,
    val logoURI: String = "",
    @SerializedName(value = "usdtReserves", alternate = ["quoteReservers"])
    val usdtReserves: String = "",
)
