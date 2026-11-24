package io.horizontalsystems.walletkit.modules.restoreaccount

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.findNavController
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.core.LegacyFragmentNav
import io.horizontalsystems.walletkit.core.slideFromRight
import io.horizontalsystems.walletkit.modules.manageaccounts.ManageAccountsModule
import io.horizontalsystems.walletkit.modules.nav3.HSNavigation
import io.horizontalsystems.walletkit.modules.nav3.HSPage
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.walletkit.ui.compose.components.CellUniversalLawrenceSection
import io.horizontalsystems.walletkit.ui.compose.components.RowUniversal
import io.horizontalsystems.walletkit.ui.compose.components.VSpacer
import io.horizontalsystems.walletkit.ui.compose.components.body_leah
import io.horizontalsystems.walletkit.uiv3.components.HSScaffold
import kotlinx.serialization.Serializable

/**
 * 恢复助记词前的钱包类型选择（与 safewallet3 SelectWalletTypeFragment 一致）。
 * 顺序：身份钱包(HD) / SafeWallet / ImToken / 比特派 / 安宝 / Token Pocket / SAFE3 钱包
 */
@Serializable
data class SelectWalletTypePage(
    val input: ManageAccountsModule.Input
) : HSPage(screenshotEnabled = false) {

    @Composable
    override fun GetContent(navigation: HSNavigation) {
        SelectWalletTypeScreen(navigation = navigation, input = input)
    }
}

private enum class RestoreWalletKind(
    @StringRes val titleRes: Int,
    @DrawableRes val iconRes: Int,
) {
    HD(R.string.Restore_HD_Wallet, R.drawable.logo_safe_24),
    SafeWallet(R.string.Restore_Safe_Wallet, R.drawable.logo_safe_24),
    ImToken(R.string.Restore_ImToken_Wallet, R.drawable.logo_safe_24),
    BitPie(R.string.Restore_BitPie_Wallet, R.drawable.logo_safe_24),
    AnBao(R.string.Restore_SafeGem_Wallet, R.drawable.logo_safe_24),
    TokenPocket(R.string.Restore_Token_Pocket_Wallet, R.drawable.logo_safe_24),
    SAFE3(R.string.Restore_SAFE3_Wallet, R.drawable.logo_safe_24),
}

@Composable
private fun SelectWalletTypeScreen(
    navigation: HSNavigation,
    input: ManageAccountsModule.Input,
) {
    val view = LocalView.current
    val fragmentNavController = remember(view) { view.findNavController() }

    HSScaffold(
        title = stringResource(R.string.Restore_Select_Wallet),
        onBack = navigation::removeLastOrNull,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            VSpacer(12.dp)
            RestoreWalletKind.entries.forEach { kind ->
                CellUniversalLawrenceSection(
                    listOf {
                        RowUniversal(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            onClick = {
                                when (kind) {
                                    RestoreWalletKind.HD -> {
                                        val dest = LegacyFragmentNav.restoreMnemonicFragmentHdId
                                        check(dest != 0) {
                                            "LegacyFragmentNav.restoreMnemonicFragmentHdId must be set by the app"
                                        }
                                        // HD 恢复仍走 Fragment（含 BIP 路径选择）
                                        fragmentNavController.slideFromRight(dest)
                                    }
                                    RestoreWalletKind.AnBao -> {
                                        navigation.slideFromRight(
                                            RestoreAccountPage(
                                                input.copy(isAnBaoWallet = true, isSafe3Wallet = false)
                                            )
                                        )
                                    }
                                    RestoreWalletKind.SAFE3 -> {
                                        navigation.slideFromRight(
                                            RestoreAccountPage(
                                                input.copy(isAnBaoWallet = false, isSafe3Wallet = true)
                                            )
                                        )
                                    }
                                    else -> {
                                        navigation.slideFromRight(
                                            RestoreAccountPage(
                                                input.copy(isAnBaoWallet = false, isSafe3Wallet = false)
                                            )
                                        )
                                    }
                                }
                            }
                        ) {
                            Image(
                                modifier = Modifier.size(24.dp),
                                painter = painterResource(kind.iconRes),
                                contentDescription = null,
                            )
                            body_leah(
                                text = stringResource(kind.titleRes),
                                maxLines = 1,
                                modifier = Modifier
                                    .padding(horizontal = 16.dp)
                                    .weight(1f)
                            )
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_right),
                                contentDescription = null,
                                tint = ComposeAppTheme.colors.grey
                            )
                        }
                    }
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
            VSpacer(32.dp)
        }
    }
}