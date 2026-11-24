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

    /** EVM 浏览器 / 交易数据源设置 */
    @IdRes
    var transactionSourceSettingFragmentId: Int = 0

    /** 合约授权管理（Revoke） */
    @IdRes
    var dappRevokeFragmentId: Int = 0

    /** 身份钱包(HD) 助记词恢复 */
    @IdRes
    var restoreMnemonicFragmentHdId: Int = 0
}

@Parcelize
data class TermsNavigationResult(val termsAccepted: Boolean) : Parcelable
