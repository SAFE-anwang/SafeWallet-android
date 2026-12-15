package io.horizontalsystems.bankwallet.modules.safe4

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import androidx.navigation.NavController
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.bankwallet.core.bankConfig
import io.horizontalsystems.walletkit.core.BaseFragment
import io.horizontalsystems.bankwallet.core.providers.AppConfigProvider
import io.horizontalsystems.walletkit.core.slideFromRight
import io.horizontalsystems.bankwallet.modules.main.WebViewActivity
import io.horizontalsystems.bankwallet.modules.safe4.node.Safe3Badge
import io.horizontalsystems.bankwallet.modules.tg.StartTelegramsService
import io.horizontalsystems.walletkit.modules.theme.ThemeType
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.walletkit.ui.compose.TranslatableString
import io.horizontalsystems.walletkit.ui.compose.components.AppBar
import io.horizontalsystems.walletkit.ui.compose.components.CellSingleLineLawrenceSection
import io.horizontalsystems.walletkit.ui.compose.components.HsBackButton
import io.horizontalsystems.walletkit.ui.compose.components.MenuItem
import io.horizontalsystems.walletkit.ui.helpers.LinkHelper
import io.horizontalsystems.core.findNavController
/*
class Safe4Fragment : BaseFragment() {

    private val viewModel by viewModels<Safe4ViewModel> { Safe4Module.Factory() }

    private var startTelegramService: StartTelegramsService? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnLifecycleDestroyed(viewLifecycleOwner)
            )
            setContent {
                ComposeAppTheme {
                    Safe4Screen(viewModel, findNavController()) {
                        openLink(it)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        startTelegramService?.stopCheckLoginStatus()
    }

    private fun openLink(url: String) {
        context?.let {
            when(url) {
                App.bankConfig.appTelegramLink -> {
                    joinTelegramGroup(url)
                }
                App.bankConfig.supportEmail -> {
                    val intent = Intent(Intent.ACTION_VIEW)
                    intent.data = Uri.parse(url)
                    requireActivity().startActivity(intent)
                }
                App.bankConfig.safeBSCPancakeswap,
                App.bankConfig.safeEthUniswap -> {
                    val bundle = Bundle()
                    bundle.putString("url", url)
                    bundle.putString("name", url.subSequence(8, url.length).toString())
                    findNavController().slideFromRight(R.id.dappBrowseFragment, bundle)
                }
                else -> {
                    startActivity(Intent(requireActivity(), WebViewActivity::class.java).apply {
                        putExtra("url", url)
                        putExtra("name", url.subSequence(8, url.length))
                    })
                }
            }
        }

    }

    private fun joinTelegramGroup(groupLink: String) {
        if (startTelegramService == null) {
            startTelegramService = StartTelegramsService(requireActivity())
        }
        startTelegramService?.join(groupLink)
    }
}*/

@Composable
fun Safe4Screen(
    viewModel: Safe4ViewModel,
    navController: NavController,
    onClick: (String) -> Unit
) {
    ComposeAppTheme {
        Surface(color = ComposeAppTheme.colors.tyler) {
            Column {
                AppBar(
                        title = stringResource(R.string.Safe4_Title),
                )

                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Safe4Sections(viewModel, navController, onClick)
                    // Main bottom NavigationBar is 56.dp and overlays tab content.
                    Spacer(modifier = Modifier.height(72.dp))
                }
            }
        }
    }
}

@Composable
private fun Safe4Sections(
    viewModel: Safe4ViewModel,
    navController: NavController,
    onClick: (String) -> Unit
) {

    Text(
        text = stringResource(R.string.SAFE4_Line_Lock),
        style = ComposeAppTheme.typography.subheadB,
        color = ComposeAppTheme.colors.leah,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 16.dp)
    )

    Spacer(Modifier.height(10.dp))

    CellSingleLineLawrenceSection(
        listOf ({
            HsSettingCell(
                R.string.Safe4_Line_Locked,
                R.mipmap.ic_app_color,
                showAlert = false,
                onClick = {
                    if (!RepeatClickUtils.isRepeat) {
                        Safe4Module.handlerSafe4LineLock(navController)
                    }
                }
            )
        },{
            HsSettingCell(
                R.string.Safe4_Lock_Info,
                R.mipmap.ic_app_color,
                showAlert = false,
                onClick = {
                    if (!RepeatClickUtils.isRepeat) {
                        Safe4Module.handlerSafe4LineInfo(navController)
                    }
                }
            )
        }/*,{
            HsSettingCell(
                R.string.SAFE4_Line_Lock_Unlock_Records,
                R.mipmap.ic_app_color,
                showAlert = false,
                onClick = {
                    if (!RepeatClickUtils.isRepeat) {
                        Safe4Module.handlerSafe4LineUnlockInfo(navController)
                    }
                }
            )
        }*/)
    )

    Spacer(Modifier.height(25.dp))

    Text(
        text = stringResource(R.string.SRC20_Linear_Lock_Section),
        style = ComposeAppTheme.typography.subheadB,
        color = ComposeAppTheme.colors.leah,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 16.dp)
    )

    Spacer(Modifier.height(10.dp))

    CellSingleLineLawrenceSection(
        listOf(
            {
                HsSettingCell(
                    R.string.SRC20_Linear_Lock,
                    R.mipmap.ic_app_color,
                    onClick = { Safe4Module.handlerSrc20LinearLock(navController) }
                )
            },
            {
                HsSettingCell(
                    R.string.SRC20_Linear_Lock_Records,
                    R.mipmap.ic_app_color,
                    onClick = { Safe4Module.handlerSrc20LinearLockRecords(navController) }
                )
            },
            {
                HsSettingCell(
                    R.string.SRC20_Linear_Lock_Withdraw,
                    R.mipmap.ic_app_color,
                    onClick = { Safe4Module.handlerSrc20LinearLockWithdraw(navController) }
                )
            }
        )
    )

    Spacer(Modifier.height(25.dp))
    Safe3Cell(R.string.Safe4_Locked)

    Spacer(Modifier.height(10.dp))

    CellSingleLineLawrenceSection(
        listOf (/*{
            HsSettingCell(
                R.string.Safe4_Line_Locked,
                R.mipmap.ic_app_color,
                showAlert = false,
                onClick = {
                    if (!RepeatClickUtils.isRepeat) {
                        Safe4Module.handlerLineLock(navController)
                    }
                }
            )
        },*/{
            HsSettingCell(
                R.string.Safe4_Lock_Info,
                R.mipmap.ic_app_color,
                showAlert = false,
                onClick = {
                    if (!RepeatClickUtils.isRepeat) {
                        Safe4Module.handlerLineInfo()
                    }
                }
            )
        })
    )

    Spacer(Modifier.height(25.dp))
    Text(
            text = stringResource(R.string.Safe_Four),
            style = ComposeAppTheme.typography.subheadB,
            color = ComposeAppTheme.colors.leah,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 16.dp)
    )

    Spacer(Modifier.height(10.dp))
    CellSingleLineLawrenceSection(
            listOf ({
                HsSettingCell(
                        R.string.Safe_Four_Super_Node,
                        R.mipmap.ic_app_color,
                        showAlert = false,
                        onClick = {
                            Safe4Module.handlerNode(Safe4Module.SafeFourType.SuperNode, navController)
                        }
                )
            },{
                HsSettingCell(
                        R.string.Safe_Four_Master_Node,
                        R.mipmap.ic_app_color,
                        showAlert = false,
                        onClick = {
                            Safe4Module.handlerNode(Safe4Module.SafeFourType.MasterNode, navController)
                        }
                )
            },{
                HsSettingCell(
                        R.string.Safe_Four_Proposal,
                        R.mipmap.ic_app_color,
                        showAlert = false,
                        onClick = {
                            Safe4Module.handlerNode(Safe4Module.SafeFourType.Proposal, navController)
                        }
                )
            },{
                HsSettingCell(
                    R.string.Safe_Four_Lock,
                    R.mipmap.ic_app_color,
                    showAlert = false,
                    onClick = {
                        Safe4Module.handlerNode(Safe4Module.SafeFourType.Locked, navController)
                    }
                )
            }, {
                HsSettingCellForSafe(
                    R.mipmap.ic_app_color,
                    "SAFE",
                    "SAFE3",
                    "4",
                    onClick = {
                        Safe4Module.handlerNode(Safe4Module.SafeFourType.Redeem, navController)
                    }
                )
                /*HsSettingCell(
                        R.string.Redeem_Safe3_Title,
                        R.mipmap.ic_app_color,
                        showAlert = false,
                        onClick = {
                            Safe4Module.handlerNode(Safe4Module.SafeFourType.Redeem, navController)
                        }
                )*/
            },{
                HsSettingCell(
                        R.string.Get_Safe3_Test_Coin,
                        R.mipmap.ic_app_color,
                        showAlert = false,
                        onClick = {
                            Safe4Module.getSafe3TestCoin(navController)
                        }
                )
            })
    )

    Spacer(Modifier.height(25.dp))

    Text(
        text = stringResource(R.string.SAFE4_Withdraw),
        style = ComposeAppTheme.typography.subheadB,
        color = ComposeAppTheme.colors.leah,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 16.dp)
    )

    Spacer(Modifier.height(10.dp))

    CellSingleLineLawrenceSection(
        listOf (
            {
                HsSettingCell(
                    R.string.SAFE4_Withdraw_Master_Node,
                    R.mipmap.ic_app_color,
                    onClick = {
                        Safe4Module.handlerWithdraw(Safe4Module.WithdrawType.MasterNode, navController)
                    }
                )
            },
            {
                HsSettingCell(
                    R.string.SAFE4_Withdraw_Super_Node,
                    R.mipmap.ic_app_color,
                    onClick = {
                        Safe4Module.handlerWithdraw(Safe4Module.WithdrawType.SuperNode, navController)
                    }
                )
            },
            {
                HsSettingCell(
                    R.string.SAFE4_Withdraw_Proposal,
                    R.mipmap.ic_app_color,
                    onClick = {
                        Safe4Module.handlerWithdraw(Safe4Module.WithdrawType.Proposal, navController)
                    }
                )
            },
            {
                HsSettingCell(
                    R.string.SAFE4_Withdraw_Profit,
                    R.mipmap.ic_app_color,
                    onClick = {
                        Safe4Module.handlerWithdraw(Safe4Module.WithdrawType.Profit, navController)
                    }
                )
            },
            {
                HsSettingCell(
                    R.string.SAFE4_Withdraw_Locked,
                    R.mipmap.ic_app_color,
                    onClick = {
                        Safe4Module.handlerWithdraw(Safe4Module.WithdrawType.Vote, navController)
                    }
                )
            }
        )
    )

    Spacer(Modifier.height(25.dp))


    Text(
        text = stringResource(R.string.Safe4_Cross_Chain_erc20),
        style = ComposeAppTheme.typography.subheadB,
        color = ComposeAppTheme.colors.leah,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 16.dp)
    )

    Spacer(Modifier.height(10.dp))

    CellSingleLineLawrenceSection(
        listOf (
            {
                HsSettingCellForEth(
                    R.mipmap.ic_app_color,
                    "SAFE",
                    "ERC20",
                    "4",
                    onClick = {
                        if (!RepeatClickUtils.isRepeat) {
                            Safe4Module.handlerSafe42eth(Safe4Module.ChainType.ETH, navController)
                        }
                    }
                )
            },
            {
                HsSettingCellForSafe(
                    R.mipmap.ic_app_color,
                    "SAFE",
                    "ERC20",
                    "4",
                    onClick = {
                        Safe4Module.handlerEth2safe4(Safe4Module.ChainType.ETH, navController)
                    }
                )
            },
            {
                HsSettingCell(
                    R.string.Safe4_Safe_ETH_Contract,
                    R.mipmap.ic_app_color,
                    showAlert = false,
                    onClick = {
                        onClick(App.bankConfig.safeEthContract)
                    }
                )
            },
            {
                HsSettingCell(
                    R.string.Safe4_Safe_ETH_Uniswap,
                    R.mipmap.ic_app_color,
                    showAlert = false,
                    onClick = {
                        onClick(App.bankConfig.safeEthUniswap)
                    }
                )
            }
        )
    )

    Spacer(Modifier.height(25.dp))

    Text(
        text = stringResource(R.string.Safe4_Cross_Chain_bep20),
        style = ComposeAppTheme.typography.subheadB,
        color = ComposeAppTheme.colors.leah,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 16.dp)
    )

    Spacer(Modifier.height(10.dp))

    CellSingleLineLawrenceSection(
        listOf (
            {
                HsSettingCellForEth(
                    R.mipmap.ic_app_color,
                    "SAFE",
                    "BEP20",
                    "4",
                    onClick = {
                        Safe4Module.handlerSafe42eth(Safe4Module.ChainType.BSC, navController)
                    }
                )
            },
            {
                HsSettingCellForSafe(
                    R.mipmap.ic_app_color,
                    "SAFE",
                    "BEP20",
                    "4",
                    onClick = {
                        Safe4Module.handlerEth2safe4(Safe4Module.ChainType.BSC, navController)
                    }
                )
            },
            {
                HsSettingCell(
                    R.string.Safe4_Safe_BSC_Contract,
                    R.mipmap.ic_app_color,
                    showAlert = false,
                    onClick = {
                        onClick(App.bankConfig.safeBSCContract)
                    }
                )
            },
            {
                HsSettingCell(
                    R.string.Safe4_Safe_BSC_Pancakeswap,
                    R.mipmap.ic_app_color,
                    showAlert = false,
                    onClick = {
                        onClick(App.bankConfig.safeBSCPancakeswap)
                    }
                )
            }
        )
    )

    Spacer(Modifier.height(25.dp))

    Text(
        text = stringResource(R.string.Safe4_Cross_Chain_matic),
        style = ComposeAppTheme.typography.subheadB,
        color = ComposeAppTheme.colors.leah,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 16.dp)
    )

    Spacer(Modifier.height(10.dp))

    CellSingleLineLawrenceSection(
        listOf (
            {
                HsSettingCellForEth(
                    R.mipmap.ic_app_color,
                    "SAFE",
                    "MATIC",
                    "4",
                    onClick = {
                        Safe4Module.handlerSafe42eth(Safe4Module.ChainType.MATIC, navController)
                    }
                )
            },
            {
                HsSettingCellForSafe(
                    R.mipmap.ic_app_color,
                    "SAFE",
                    "MATIC",
                    "4",
                    onClick = {
                        Safe4Module.handlerEth2safe4(Safe4Module.ChainType.MATIC, navController)
                    }
                )
            },
            {
                HsSettingCell(
                    R.string.Safe4_Safe4_BSC_Contract,
                    R.mipmap.ic_app_color,
                    showAlert = false,
                    onClick = {
                        onClick(App.bankConfig.safeMaticContract)
                    }
                )
            }
        )
    )

    Spacer(Modifier.height(25.dp))

    Text(
        text = stringResource(R.string.Safe4_Cross_Chain_Usdt_ETH),
        style = ComposeAppTheme.typography.subheadB,
        color = ComposeAppTheme.colors.leah,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 16.dp)
    )

    Spacer(Modifier.height(10.dp))
    CellSingleLineLawrenceSection(
        listOf (
            {
                HsSettingCellForUsdt(
                    R.mipmap.ic_app_color,
                    "SAFE",
                    "ETH",
                    onClick = {
                        Safe4Module.handlerSafe42Usdt(Safe4Module.ChainType.ETH, navController)
                    }
                )
            },
            {
                HsSettingCellForUsdt(
                    R.mipmap.ic_app_color,
                    "ETH",
                    "SAFE",
                    onClick = {
                        Safe4Module.handlerUsdtToSafe4(Safe4Module.ChainType.ETH, navController)
                    }
                )
            },
            {
                HsSettingCell(
                    R.string.Safe4_Safe4_BSC_Contract,
                    R.mipmap.ic_app_color,
                    showAlert = false,
                    onClick = {
                        onClick(App.bankConfig.safe4UsdtContract)
                    }
                )
            }
        )
    )

    Spacer(Modifier.height(25.dp))

    Text(
        text = stringResource(R.string.Safe4_Cross_Chain_Usdt_BSC),
        style = ComposeAppTheme.typography.subheadB,
        color = ComposeAppTheme.colors.leah,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 16.dp)
    )

    Spacer(Modifier.height(10.dp))

    CellSingleLineLawrenceSection(
        listOf (
            {
                HsSettingCellForUsdt(
                    R.mipmap.ic_app_color,
                    "SAFE",
                    "BSC",
                    onClick = {
                        Safe4Module.handlerSafe42Usdt(Safe4Module.ChainType.BSC, navController)
                    }
                )
            },
            {
                HsSettingCellForUsdt(
                    R.mipmap.ic_app_color,
                    "BSC",
                    "SAFE",
                    onClick = {
                        Safe4Module.handlerUsdtToSafe4(Safe4Module.ChainType.BSC, navController)
                    }
                )
            },
            {
                HsSettingCell(
                    R.string.Safe4_Safe4_BSC_Contract,
                    R.mipmap.ic_app_color,
                    showAlert = false,
                    onClick = {
                        onClick(App.bankConfig.safe4UsdtContract)
                    }
                )
            }
        )
    )

    /*Spacer(Modifier.height(25.dp))

    Text(
        text = stringResource(R.string.Safe4_Cross_Chain_Usdt_TRON),
        style = ComposeAppTheme.typography.subhead1,
        color = ComposeAppTheme.colors.leah,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 16.dp)
    )

    Spacer(Modifier.height(10.dp))

    CellSingleLineLawrenceSection(
        listOf (
            {
                HsSettingCellForUsdt(
                    R.mipmap.ic_app_color,
                    "SAFE",
                    "TRON",
                    onClick = {
                        Safe4Module.handlerSafe42Usdt(Safe4Module.ChainType.TRON, navController)
                    }
                )
            },
            {
                HsSettingCellForUsdt(
                    R.mipmap.ic_app_color,
                    "TRON",
                    "SAFE",
                    onClick = {
                        Safe4Module.handlerUsdtToSafe4(Safe4Module.ChainType.TRON, navController)
                    }
                )
            },
            {
                HsSettingCell(
                    R.string.Safe4_Safe4_BSC_Contract,
                    R.mipmap.ic_app_color,
                    showAlert = false,
                    onClick = {
                        onClick(App.bankConfig.safe4UsdtContract)
                    }
                )
            }
        )
    )

    Spacer(Modifier.height(25.dp))

    Text(
        text = stringResource(R.string.Safe4_Cross_Chain_Usdt_SOL),
        style = ComposeAppTheme.typography.subhead1,
        color = ComposeAppTheme.colors.leah,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 16.dp)
    )

    Spacer(Modifier.height(10.dp))

    CellSingleLineLawrenceSection(
        listOf (
            {
                HsSettingCellForUsdt(
                    R.mipmap.ic_app_color,
                    "SAFE",
                    "SOL",
                    onClick = {
                        Safe4Module.handlerSafe42Usdt(Safe4Module.ChainType.SOL, navController)
                    }
                )
            },
            {
                HsSettingCellForUsdt(
                    R.mipmap.ic_app_color,
                    "SOL",
                    "SAFE",
                    onClick = {
                        Safe4Module.handlerUsdtToSafe4(Safe4Module.ChainType.SOL, navController)
                    }
                )
            },
            {
                HsSettingCell(
                    R.string.Safe4_Safe4_BSC_Contract,
                    R.mipmap.ic_app_color,
                    showAlert = false,
                    onClick = {
                        onClick(App.bankConfig.safe4UsdtContract)
                    }
                )
            }
        )
    )*/


    Spacer(Modifier.height(25.dp))

    Text(
        text = stringResource(R.string.SAFE4_Swap),
        style = ComposeAppTheme.typography.subheadB,
        color = ComposeAppTheme.colors.leah,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 16.dp)
    )

    Spacer(Modifier.height(10.dp))

    CellSingleLineLawrenceSection(
        listOf (
            {
                HsSettingCellForSRC(
                    R.mipmap.ic_app_color,
                    onClick = {
                        Safe4Module.handlerSafe42SRC( navController)
                    }
                )
            }
        )
    )

    Spacer(Modifier.height(25.dp))

    Text(
        text = stringResource(R.string.Safe4_DApp_Section_Title),
        style = ComposeAppTheme.typography.subheadB,
        color = ComposeAppTheme.colors.leah,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 16.dp)
    )

    Spacer(Modifier.height(10.dp))

    CellSingleLineLawrenceSection(
        listOf({
            HsSettingCell(
                R.string.Safe4_DApp_Manage_Title,
                R.mipmap.ic_app_color,
                showAlert = false,
                onClick = {
                    Safe4Module.handlerDAppManage(navController)
                }
            )
        })
    )

    Spacer(Modifier.height(25.dp))


    Text(
        text = stringResource(R.string.SRC20_Deploy_Title),
        style = ComposeAppTheme.typography.subheadB,
        color = ComposeAppTheme.colors.leah,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 16.dp)
    )

    Spacer(Modifier.height(10.dp))

    CellSingleLineLawrenceSection(
        listOf (
            {
                HsSettingCell(
                    R.string.SRC20_Deploy_One_Click_Issu,
                    R.mipmap.ic_app_color,
                    onClick = {
                        Safe4Module.src20Deploy(true, navController)
                    }
                )
            },
            {
                HsSettingCell(
                    R.string.SRC20_Deploy_Promotion,
                    R.mipmap.ic_app_color,
                    onClick = {

                        Safe4Module.src20Deploy(false, navController)
                    }
                )
            }
        )
    )

    Spacer(Modifier.height(25.dp))

    Text(
        text = stringResource(R.string.Nft_Issue_Section_Title),
        style = ComposeAppTheme.typography.subheadB,
        color = ComposeAppTheme.colors.leah,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 16.dp)
    )

    Spacer(Modifier.height(10.dp))

    CellSingleLineLawrenceSection(
        listOf(
            {
                HsSettingCell(
                    R.string.Nft_Issue_Action,
                    R.mipmap.ic_app_color,
                    onClick = {
                        Safe4Module.nftDeploy(true, navController)
                    }
                )
            },
            {
                HsSettingCell(
                    R.string.Nft_Manage_Action,
                    R.mipmap.ic_app_color,
                    onClick = {
                        Safe4Module.nftDeploy(false, navController)
                    }
                )
            }
        )
    )

    Spacer(Modifier.height(25.dp))

    Text(
        text = stringResource(R.string.Safe4_Safe_Basic_Info),
        style = ComposeAppTheme.typography.subheadB,
        color = ComposeAppTheme.colors.leah,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 16.dp)
    )

    Spacer(Modifier.height(10.dp))

    CellSingleLineLawrenceSection(
        listOf ({
            HsSettingCell(
                R.string.Safe4_Safe_Homepage,
                R.mipmap.ic_app_color,
                showAlert = false,
                onClick = {
                    onClick(App.bankConfig.appWebPageLink)
                }
            )
        },{
            Safe3HsSettingCell(
                R.string.Safe4_Safe_Block_Explorer,
                R.mipmap.ic_app_color,
                showAlert = false,
                onClick = {
                    onClick(App.bankConfig.safeBlockExplorer)
                }
            )
        },{
            Safe3HsSettingCell(
                R.string.Safe4_Safe_Across_Chain_Explorer,
                R.mipmap.ic_app_color,
                showAlert = false,
                onClick = {
                    onClick(App.bankConfig.safeAcrossChainExplorer)
                }
            )
        },{
            HsSettingCell(
                R.string.Safe4_Safe4_Block_Explorer,
                R.mipmap.ic_app_color,
                showAlert = false,
                onClick = {
                    onClick(App.bankConfig.safe4BlockExplorer)
                }
            )
        },{
            HsSettingCell(
                R.string.Safe4_Safe4_Across_Chain_Explorer,
                R.mipmap.ic_app_color,
                showAlert = false,
                onClick = {
                    onClick(App.bankConfig.safe4AcrossChainExplorer)
                }
            )
        },{
            HsSettingCell(
                R.string.Safe4_Safe_Coingecko,
                R.mipmap.ic_app_color,
                showAlert = false,
                onClick = {
                    onClick(App.bankConfig.safeCoinGecko)
                }
            )
        },{
            HsSettingCell(
                    R.string.Safe4_Safe_coinmarketcap,
                    R.mipmap.ic_app_color,
                    showAlert = false,
                    onClick = {
                        onClick(App.bankConfig.safeCoinMarketCap)
                    }
            )
        },{
            HsSettingCell(
                R.string.Safe4_Safe_BEP20_Coingecko,
                R.mipmap.ic_app_color,
                showAlert = false,
                onClick = {
                    onClick(App.bankConfig.safeSafeBEP20)
                }
            )
        })
    )

    Spacer(Modifier.height(32.dp))

}



@Composable
fun Safe3Cell(
    @StringRes title: Int,
    isBlueBg: Boolean = false
) {
    Row {
        Text(
            text = "SAFE",
            style = ComposeAppTheme.typography.body,
            color = ComposeAppTheme.colors.leah,
            maxLines = 1,
            modifier = Modifier.padding(start = 16.dp)
        )
        Safe3Badge(isBlueBg)
        Text(
            text = stringResource(title),
            style = ComposeAppTheme.typography.subheadB,
            color = ComposeAppTheme.colors.leah,
            maxLines = 1
        )
    }
}

@Composable
fun HsSettingCell(
    @StringRes title: Int,
    @DrawableRes icon: Int,
    value: String? = null,
    showAlert: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .clickable(onClick = { onClick.invoke() }),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            modifier = Modifier.size(20.dp),
            painter = painterResource(id = icon),
            contentDescription = null,
        )
        Text(
            text = stringResource(title),
            style = ComposeAppTheme.typography.body,
            color = ComposeAppTheme.colors.leah,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(Modifier.weight(1f))
        value?.let {
            Text(
                text = it,
                style = ComposeAppTheme.typography.subheadB,
                color = ComposeAppTheme.colors.leah,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
        if (showAlert) {
            Image(
                modifier = Modifier.size(20.dp),
                painter = painterResource(id = R.drawable.ic_attention_red_20),
                contentDescription = null,
            )
            Spacer(Modifier.width(12.dp))
        }
        Image(
            modifier = Modifier.size(20.dp),
            painter = painterResource(id = R.drawable.ic_arrow_right),
            contentDescription = null,
        )
    }

}

@Composable
fun Safe3HsSettingCell(
    @StringRes title: Int,
    @DrawableRes icon: Int,
    value: String? = null,
    showAlert: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .clickable(onClick = { onClick.invoke() }),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            modifier = Modifier.size(20.dp),
            painter = painterResource(id = icon),
            contentDescription = null,
        )
        Safe3Cell(title, true)
        Spacer(Modifier.weight(1f))
        value?.let {
            Text(
                text = it,
                style = ComposeAppTheme.typography.subheadB,
                color = ComposeAppTheme.colors.leah,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
        if (showAlert) {
            Image(
                modifier = Modifier.size(20.dp),
                painter = painterResource(id = R.drawable.ic_attention_red_20),
                contentDescription = null,
            )
            Spacer(Modifier.width(12.dp))
        }
        Image(
            modifier = Modifier.size(20.dp),
            painter = painterResource(id = R.drawable.ic_arrow_right),
            contentDescription = null,
        )
    }

}


@Composable
fun HsSettingCellForEth(
    @DrawableRes icon: Int,
    coinName: String,
    chainName: String,
    safe4: String = "",
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .clickable(onClick = { onClick.invoke() }),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            modifier = Modifier.size(20.dp),
            painter = painterResource(id = icon),
            contentDescription = null,
        )
        Text(
            text = coinName,
            style = ComposeAppTheme.typography.body,
            color = ComposeAppTheme.colors.leah,
            maxLines = 1,
            modifier = Modifier.padding(start = 16.dp)
        )
        Text(
            text = "=>",
            style = ComposeAppTheme.typography.body,
            color = ComposeAppTheme.colors.leah,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Text(
            text = coinName,
            style = ComposeAppTheme.typography.body,
            color = ComposeAppTheme.colors.leah,
            maxLines = 1,
            modifier = Modifier.padding(start = 2.dp)
        )
        Box(
            modifier = Modifier
                .padding(start = 6.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (App.localStorage.currentTheme == ThemeType.Blue) ComposeAppTheme.colors.blade else ComposeAppTheme.colors.leah)
        ) {
            Text(
                modifier = Modifier.padding(
                    start = 4.dp,
                    end = 4.dp,
                    bottom = 1.dp
                ),
                text = chainName,
                color = ComposeAppTheme.colors.lawrence,
                style = ComposeAppTheme.typography.microSB,
                maxLines = 1,
            )
        }
        Spacer(Modifier.weight(1f))

        Image(
            modifier = Modifier.size(20.dp),
            painter = painterResource(id = R.drawable.ic_arrow_right),
            contentDescription = null,
        )
    }
}


@Composable
fun HsSettingCellForUsdt(
    @DrawableRes icon: Int,
    coinName: String,
    chainName: String,
    symbol: String = "USDT",
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .clickable(onClick = { onClick.invoke() }),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            modifier = Modifier.size(20.dp),
            painter = painterResource(id = icon),
            contentDescription = null,
        )
        Text(
            text = symbol,
            style = ComposeAppTheme.typography.body,
            color = ComposeAppTheme.colors.leah,
            maxLines = 1,
            modifier = Modifier.padding(start = 16.dp)
        )
        Box(
                modifier = Modifier
                    .padding(start = 6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (App.localStorage.currentTheme == ThemeType.Blue) ComposeAppTheme.colors.blade else ComposeAppTheme.colors.leah)
                ) {
            Text(
                modifier = Modifier.padding(
                    start = 4.dp,
                    end = 4.dp,
                    bottom = 1.dp
                ),
                text = coinName,
                color = ComposeAppTheme.colors.lawrence,
                style = ComposeAppTheme.typography.microSB,
                maxLines = 1,
            )
        }
        Text(
            text = "=>",
            style = ComposeAppTheme.typography.body,
            color = ComposeAppTheme.colors.leah,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Text(
            text = symbol,
            style = ComposeAppTheme.typography.body,
            color = ComposeAppTheme.colors.leah,
            maxLines = 1,
            modifier = Modifier.padding(start = 2.dp)
        )
        Box(
            modifier = Modifier
                .padding(start = 6.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (App.localStorage.currentTheme == ThemeType.Blue) ComposeAppTheme.colors.blade else ComposeAppTheme.colors.leah)
        ) {
            Text(
                modifier = Modifier.padding(
                    start = 4.dp,
                    end = 4.dp,
                    bottom = 1.dp
                ),
                text = chainName,
                color = ComposeAppTheme.colors.lawrence,
                style = ComposeAppTheme.typography.microSB,
                maxLines = 1,
            )
        }
        Spacer(Modifier.weight(1f))

        Image(
            modifier = Modifier.size(20.dp),
            painter = painterResource(id = R.drawable.ic_arrow_right),
            contentDescription = null,
        )
    }
}


@Composable
fun HsSettingCellForSafe(
    @DrawableRes icon: Int,
    coinName: String,
    chainName: String,
    safe4: String = "",
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .clickable(onClick = { onClick.invoke() }),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            modifier = Modifier.size(20.dp),
            painter = painterResource(id = icon),
            contentDescription = null,
        )
        Text(
            text = coinName,
            style = ComposeAppTheme.typography.body,
            color = ComposeAppTheme.colors.leah,
            maxLines = 1,
            modifier = Modifier.padding(start = 16.dp)
        )
        Box(
            modifier = Modifier
                .padding(start = 6.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (App.localStorage.currentTheme == ThemeType.Blue) ComposeAppTheme.colors.blade else ComposeAppTheme.colors.leah)
        ) {
            Text(
                modifier = Modifier.padding(
                    start = 4.dp,
                    end = 4.dp,
                    bottom = 1.dp
                ),
                text = chainName,
                color = ComposeAppTheme.colors.lawrence,
                style = ComposeAppTheme.typography.microSB,
                maxLines = 1,
            )
        }
        Text(
            text = "=>",
            style = ComposeAppTheme.typography.body,
            color = ComposeAppTheme.colors.leah,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Text(
            text = coinName,
            style = ComposeAppTheme.typography.body,
            color = ComposeAppTheme.colors.leah,
            maxLines = 1,
            modifier = Modifier.padding(end = 6.dp)
        )
        Spacer(Modifier.weight(1f))

        Image(
            modifier = Modifier.size(20.dp),
            painter = painterResource(id = R.drawable.ic_arrow_right),
            contentDescription = null,
        )
    }
}



@Composable
fun HsSettingCellForSRC(
    @DrawableRes icon: Int,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .clickable(onClick = { onClick.invoke() }),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            modifier = Modifier.size(20.dp),
            painter = painterResource(id = icon),
            contentDescription = null,
        )
        Text(
            text = "SAFE",
            style = ComposeAppTheme.typography.body,
            color = ComposeAppTheme.colors.leah,
            maxLines = 1,
            modifier = Modifier.padding(start = 16.dp)
        )
        /*Box(
            modifier = Modifier
                .padding(start = 6.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(ComposeAppTheme.colors.jeremy)
        ) {
            Text(
                modifier = Modifier.padding(
                    start = 4.dp,
                    end = 4.dp,
                    bottom = 1.dp
                ),
                text = "SAFE",
                color = ComposeAppTheme.colors.bran,
                style = ComposeAppTheme.typography.microSB,
                maxLines = 1,
            )
        }*/
        Text(
            text = "<=>",
            style = ComposeAppTheme.typography.body,
            color = ComposeAppTheme.colors.leah,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Text(
            text = "SAFE",
            style = ComposeAppTheme.typography.body,
            color = ComposeAppTheme.colors.leah,
            maxLines = 1,
            modifier = Modifier.padding(start = 2.dp)
        )
        Box(
            modifier = Modifier
                .padding(start = 6.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (App.localStorage.currentTheme == ThemeType.Blue) ComposeAppTheme.colors.blade else ComposeAppTheme.colors.leah)
        ) {
            Text(
                modifier = Modifier.padding(
                    start = 4.dp,
                    end = 4.dp,
                    bottom = 1.dp
                ),
                text = "SRC20",
                color = ComposeAppTheme.colors.lawrence,
                style = ComposeAppTheme.typography.microSB,
                maxLines = 1,
            )
        }
        Spacer(Modifier.weight(1f))

        Image(
            modifier = Modifier.size(20.dp),
            painter = painterResource(id = R.drawable.ic_arrow_right),
            contentDescription = null,
        )
    }
}

