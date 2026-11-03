package io.horizontalsystems.walletkit.modules.sendevmtransaction

import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.core.ethereum.CautionViewItem
import io.horizontalsystems.walletkit.core.iconPlaceholder
import io.horizontalsystems.walletkit.core.imageUrl
import io.horizontalsystems.walletkit.core.shorten
import io.horizontalsystems.walletkit.core.stats.StatPage
import io.horizontalsystems.walletkit.modules.evmfee.Cautions
import io.horizontalsystems.walletkit.modules.multiswap.ui.DataField
import io.horizontalsystems.walletkit.modules.multiswap.ui.DataFieldFee
import io.horizontalsystems.walletkit.modules.send.SendModule
import io.horizontalsystems.walletkit.modules.evmfee.EvmFeeCellViewModel
import io.horizontalsystems.walletkit.modules.fee.FeeCell
import io.horizontalsystems.walletkit.modules.send.evm.settings.SendEvmNonceViewModel
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.walletkit.ui.compose.components.ButtonSecondaryDefault
import io.horizontalsystems.walletkit.ui.compose.components.CellUniversalLawrenceSection
import io.horizontalsystems.walletkit.ui.compose.components.CoinImage
import io.horizontalsystems.walletkit.ui.compose.components.CoinImageSafe
import io.horizontalsystems.walletkit.ui.compose.components.HFillSpacer
import io.horizontalsystems.walletkit.ui.compose.components.HSpacer
import io.horizontalsystems.walletkit.ui.compose.components.NftIcon
import io.horizontalsystems.walletkit.ui.compose.components.RowUniversal
import io.horizontalsystems.walletkit.ui.compose.components.TransactionInfoAddressCell
import io.horizontalsystems.walletkit.ui.compose.components.TransactionInfoContactCell
import io.horizontalsystems.walletkit.ui.compose.components.VSpacer
import io.horizontalsystems.walletkit.ui.compose.components.caption_grey
import io.horizontalsystems.walletkit.ui.compose.components.cell.SectionUniversalLawrence
import io.horizontalsystems.walletkit.ui.compose.components.VSpacer
import io.horizontalsystems.walletkit.ui.compose.components.headline2_leah
import io.horizontalsystems.walletkit.ui.compose.components.subhead1_grey
import io.horizontalsystems.walletkit.ui.compose.components.subhead1_leah
import io.horizontalsystems.walletkit.ui.compose.components.subhead2_grey
import io.horizontalsystems.walletkit.ui.compose.components.subhead2_leah
import io.horizontalsystems.walletkit.ui.helpers.TextHelper
import io.horizontalsystems.walletkit.uiv3.components.cell.CellMiddleInfo
import io.horizontalsystems.walletkit.uiv3.components.cell.CellPrimary
import io.horizontalsystems.walletkit.uiv3.components.cell.CellRightInfo
import io.horizontalsystems.walletkit.uiv3.components.cell.hs
import io.horizontalsystems.core.helpers.HudHelper
import io.horizontalsystems.marketkit.SafeExtend.isSafeCoin
import io.horizontalsystems.marketkit.models.Blockchain
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.marketkit.models.Coin
import io.horizontalsystems.marketkit.models.Token
import io.horizontalsystems.walletkit.R
import io.horizontalsystems.walletkit.core.shorten
import io.horizontalsystems.walletkit.core.stats.StatPage
import io.horizontalsystems.walletkit.helpers.HudHelper
import io.horizontalsystems.walletkit.modules.multiswap.ui.DataFieldFee
import io.horizontalsystems.walletkit.modules.nav3.HSNavigation
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.walletkit.ui.compose.components.ButtonSecondaryDefault
import io.horizontalsystems.walletkit.ui.compose.components.CellUniversalLawrenceSection
import io.horizontalsystems.walletkit.ui.compose.components.CoinImage
import io.horizontalsystems.walletkit.ui.compose.components.NftIcon
import io.horizontalsystems.walletkit.ui.compose.components.RowUniversal
import io.horizontalsystems.walletkit.ui.compose.components.headline2_leah
import io.horizontalsystems.walletkit.ui.compose.components.subhead1_grey
import io.horizontalsystems.walletkit.ui.compose.components.subhead1_leah
import io.horizontalsystems.walletkit.ui.compose.components.subhead2_grey
import io.horizontalsystems.walletkit.ui.helpers.TextHelper
import io.horizontalsystems.walletkit.uiv3.components.cell.CellMiddleInfo
import io.horizontalsystems.walletkit.uiv3.components.cell.CellPrimary
import io.horizontalsystems.walletkit.uiv3.components.cell.CellRightInfo
import io.horizontalsystems.walletkit.uiv3.components.cell.hs


@Composable
fun SectionView(viewItems: List<ViewItem>, navigation: HSNavigation, statPage: StatPage) {
    Box {
        CellUniversalLawrenceSection(viewItems) { item ->
            when (item) {
                is ViewItem.Subhead -> Subhead(item)
                is ViewItem.Value -> TitleValue(item)
                is ViewItem.Amount -> Amount(item)
                is ViewItem.AmountMulti -> AmountMulti(item)
                is ViewItem.AmountWithTitle -> AmountWithTitle(item)
                is ViewItem.NftAmount -> NftAmount(item)
                is ViewItem.Address -> AddressCell(address = item.address, contact = item.contact)
                is ViewItem.Input -> TitleValueHex(item.title, item.value.shorten(), item.value)
                is ViewItem.TokenItem -> Token(item)
                is ViewItem.Fee -> DataFieldFee(
                    navigation,
                    item.networkFee.primary.getFormattedPlain() ?: "---",
                    item.networkFee.secondary?.getFormattedPlain()
                )
                // Alert is only produced in the WalletConnect request flow (rendered by DataBlock);
                // it does not appear in these EVM section views.
                is ViewItem.Alert -> {}
            }
        }
        if (viewItems.size == 2) {
            Icon(
                painter = painterResource(id = R.drawable.ic_arrow_down_20),
                contentDescription = null,
                tint = ComposeAppTheme.colors.grey,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 57.dp) //top cell is 67.dp - iconWidth/2(which is equal 10.dp)
                    .clip(CircleShape)
                    .background(ComposeAppTheme.colors.lawrence)
            )
        }
    }
}

@Composable
fun AddressCell(
    address: String,
    contact: String?,
    domain: String? = null,
) {
    val image = if (contact != null) R.drawable.user_wrapped_32 else R.drawable.wallet_wrapped_32
    val label = contact ?: domain
    val description = if (label != null) address else null
    CellPrimary(
        left = {
            Image(
                painter = painterResource(image),
                modifier = Modifier.size(32.dp),
                contentDescription = null
            )
        },
        middle = {
            CellMiddleInfo(
                eyebrow = (label ?: address).hs(color = ComposeAppTheme.colors.leah),
                subtitle = description?.hs
            )
        },
    )
}

@Composable
fun Subhead(item: ViewItem.Subhead) {
    RowUniversal(
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        item.iconRes?.let {
            Icon(
                modifier = Modifier.padding(end = 16.dp),
                painter = painterResource(id = it),
                contentDescription = null,
                tint = ComposeAppTheme.colors.grey
            )
        }
        headline2_leah(
            text = item.title
        )
        Spacer(Modifier.weight(1f))
        subhead1_grey(
            text = item.value
        )
    }
}

@Composable
fun TitleValue(item: ViewItem.Value) {
    RowUniversal(
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        subhead2_grey(
            text = item.title
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = item.value,
            maxLines = 1,
            style = ComposeAppTheme.typography.subhead,
            color = setColorByType(item.type)
        )
    }
}

@Composable
fun Amount(item: ViewItem.Amount) {
    RowUniversal(
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        CoinImageSafe(
            uid = if (item.isSafe) "safe4-coin" else item.token.coin.uid,
            iconUrl = if (item.isSafe) null else item.token.coin.imageUrl,
            placeholder = item.token.iconPlaceholder
        )
        Text(
            text = item.coinAmount,
            maxLines = 1,
            style = ComposeAppTheme.typography.subhead,
            color = setColorByType(item.type)
        )
        Spacer(Modifier.weight(1f))
        subhead2_grey(
            text = item.fiatAmount ?: ""
        )
    }
}

@Composable
fun AmountWithTitle(item: ViewItem.AmountWithTitle) {
    CellPrimary(
        left = {
            CoinImageSafe(
                uid = item.token.coin.uid,
                iconUrl = item.token.coin.imageUrl,
                placeholder = item.token.iconPlaceholder
            )
        },
        middle = {
            CellMiddleInfo(
                eyebrow = item.title.hs(color = ComposeAppTheme.colors.leah),
                subtitle = (item.badge ?: stringResource(id =R.string.CoinPlatforms_Native)).hs
            )
        },
        right = {
            CellRightInfo(
                eyebrow = item.coinAmount.hs(color = ComposeAppTheme.colors.leah),
                subtitle = item.fiatAmount?.hs
            )
        }
    )
}

@Composable
fun NftAmount(item: ViewItem.NftAmount) {
    RowUniversal(
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        NftIcon(
            modifier = Modifier.padding(end = 16.dp),
            iconUrl = item.iconUrl,
        )
        Text(
            text = item.amount,
            maxLines = 1,
            style = ComposeAppTheme.typography.subheadR,
            color = setColorByType(item.type)
        )
    }
}

@Composable
fun Token(item: ViewItem.TokenItem) {
    RowUniversal(
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        CoinImageSafe(
            uid = item.token.coin.uid,
            iconUrl = item.token.coin.imageUrl,
            placeholder = item.token.iconPlaceholder
        )
        subhead1_leah(item.token.coin.code)
    }
}

@Composable
fun TitleValueHex(
    title: String,
    valueTitle: String,
    value: String,
) {
    val localView = LocalView.current
    RowUniversal(
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        subhead2_grey(
            text = title
        )
        Spacer(Modifier.weight(1f))
        ButtonSecondaryDefault(
            modifier = Modifier.height(28.dp),
            title = valueTitle,
            onClick = {
                TextHelper.copyText(value)
                HudHelper.showSuccessMessage(localView, R.string.Hud_Text_Copied)
            }
        )
    }
}

@Composable
fun setColorByType(type: ValueType) =
    when (type) {
        ValueType.Regular -> ComposeAppTheme.colors.leah
        ValueType.Disabled -> ComposeAppTheme.colors.grey
        ValueType.Outgoing -> ComposeAppTheme.colors.leah
        ValueType.Incoming -> ComposeAppTheme.colors.remus
        ValueType.Warning -> ComposeAppTheme.colors.jacob
        ValueType.Forbidden -> ComposeAppTheme.colors.lucian
    }

@Preview
@Composable
private fun Preview_Subhead() {
    val item = ViewItem.Subhead("Title", "Value", R.drawable.ic_arrow_down_left_24)
    ComposeAppTheme {
        Subhead(item)
    }
}

@Preview
@Composable
private fun Preview_TitleValue() {
    val item = ViewItem.Value("Title", "Value", ValueType.Incoming)
    ComposeAppTheme {
        TitleValue(item)
    }
}

@Preview
@Composable
private fun Preview_Amount() {
    val token = Token(
        coin = Coin("uid", "KuCoin", "KCS"),
        blockchain = Blockchain(BlockchainType.Ethereum, "Ethereum", null),
        type = TokenType.Eip20("eef"),
        decimals = 18
    )
    val item = ViewItem.Amount(
        "$0.99",
        "0.104 KCS (est)",
        ValueType.Outgoing,
        token
    )
    ComposeAppTheme {
        Amount(item)
    }
}


@Composable
fun SendEvmTransactionView(
    transactionViewModel: SendEvmTransactionViewModel,
    feeCellViewModel: EvmFeeCellViewModel,
    nonceViewModel: SendEvmNonceViewModel,
    navController: NavController,
) {

    val items by transactionViewModel.viewItemsLiveData.observeAsState(listOf())
    val fee by feeCellViewModel.feeLiveData.observeAsState(null)
    val viewState by feeCellViewModel.viewStateLiveData.observeAsState()

    Column {
        items.forEach { sectionViewItem ->
            SectionView(sectionViewItem.viewItems, navController, StatPage.Send)
        }

        NonceView(nonceViewModel)

        Spacer(Modifier.height(16.dp))
        RowUniversal(
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
//                listOf {
            FeeCell(
                title = stringResource(R.string.FeeSettings_NetworkFee),
                info = stringResource(R.string.FeeSettings_NetworkFee_Info),
                value = fee,
                viewState = viewState,
                navController = navController
            )
        }
//            )

        val cautions by transactionViewModel.cautionsLiveData.observeAsState()
        cautions?.let {
            Cautions(it)
        }
    }
}



@Composable
private fun AmountMulti(item: ViewItem.AmountMulti) {
    RowUniversal(
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        CoinImageSafe(
            uid = item.token.coin.uid,
            iconUrl = item.token.coin.imageUrl,
            placeholder = item.token.iconPlaceholder
        )
        Column(
            modifier = Modifier
                .padding(start = 16.dp)
                .fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.amounts[0].coinAmount,
                    maxLines = 1,
                    style = ComposeAppTheme.typography.subheadB,
                    color = setColorByType(item.type)
                )
                Spacer(Modifier.weight(1f))
                subhead2_grey(
                    text = item.amounts[0].fiatAmount ?: ""
                )
            }
            if (item.amounts.size > 1) {
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    caption_grey(
                        text = item.amounts[1].coinAmount
                    )
                    Spacer(Modifier.weight(1f))
                    caption_grey(
                        text = item.amounts[1].fiatAmount ?: ""
                    )
                }
            }
        }
    }
}


@Composable
private fun NonceView(nonceViewModel: SendEvmNonceViewModel) {
    val uiState = nonceViewModel.uiState
    if (!uiState.showInConfirmation) return
    val nonce = uiState.nonce ?: return

    Spacer(Modifier.height(16.dp))
    CellUniversalLawrenceSection(
        listOf {
            RowUniversal(
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                subhead2_grey(
                    text = stringResource(id = R.string.Send_Confirmation_Nonce)
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = nonce.toString(),
                    maxLines = 1,
                    style = ComposeAppTheme.typography.subheadB,
                    color = setColorByType(ValueType.Regular)
                )
            }
        }
    )
}


@Preview
@Composable
private fun Preview_TitleValueHex() {
    ComposeAppTheme {
        TitleValueHex("Title", "ValueShort", "ValueLong")
    }
}
