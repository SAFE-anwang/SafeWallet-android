package io.horizontalsystems.bankwallet.modules.nftv2.send

import android.os.Parcelable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.navGraphViewModels
import coil.compose.AsyncImage
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.bankwallet.modules.address.HSAddressInput
import io.horizontalsystems.bankwallet.modules.send.evm.SendEvmData
import io.horizontalsystems.bankwallet.modules.send.evm.confirmation.EvmKitWrapperHoldingViewModel
import io.horizontalsystems.bankwallet.modules.send.evm.confirmation.SendEvmConfirmationModule
import io.horizontalsystems.marketkit.models.BlockchainType
import io.horizontalsystems.nftkit.models.NftType
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.BaseComposeFragment
import io.horizontalsystems.walletkit.core.getEvmKitManager
import io.horizontalsystems.walletkit.core.slideFromRight
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.walletkit.ui.compose.components.ButtonPrimaryYellow
import io.horizontalsystems.walletkit.ui.compose.components.VSpacer
import io.horizontalsystems.walletkit.ui.compose.components.body_leah
import io.horizontalsystems.walletkit.ui.compose.components.subhead2_grey
import io.horizontalsystems.walletkit.uiv3.components.HSScaffold
import kotlinx.parcelize.Parcelize

class SendNftFragment : BaseComposeFragment() {

    @Composable
    override fun GetContent(navController: NavController) {
        withInput<Input>(navController) { input ->
            val account = App.accountManager.activeAccount
            if (account == null) {
                navController.popBackStack()
                return@withInput
            }

            val holdingFactory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val evmKitWrapper = App.evmBlockchainManager
                        .getEvmKitManager(input.blockchainType)
                        .getEvmKitWrapper(account, input.blockchainType)
                    return EvmKitWrapperHoldingViewModel(evmKitWrapper) as T
                }
            }
            // Shared with SendEvmConfirmationFragment via sendNavId = R.id.sendNftFragment
            val evmKitWrapperViewModel by navGraphViewModels<EvmKitWrapperHoldingViewModel>(
                R.id.sendNftFragment
            ) { holdingFactory }
            @Suppress("UNUSED_VARIABLE")
            val initiateLazyViewModel = evmKitWrapperViewModel

            SendNftScreen(navController, input)
        }
    }

    @Parcelize
    data class Input(
        val blockchainType: BlockchainType,
        val contractAddress: String,
        val tokenId: String,
        val collectionName: String,
        val imageUrl: String?,
        val nftTypeName: String,
    ) : Parcelable {
        val nftType: NftType
            get() = try {
                NftType.valueOf(nftTypeName)
            } catch (e: Throwable) {
                NftType.Eip721
            }
    }
}

@Composable
private fun SendNftScreen(
    navController: NavController,
    input: SendNftFragment.Input
) {
    val viewModel = viewModel<SendNftViewModel>(
        factory = SendNftViewModel.Factory(
            input.blockchainType,
            input.contractAddress,
            input.tokenId,
            input.nftType
        )
    )
    val uiState = viewModel.uiState

    HSScaffold(
        title = stringResource(R.string.Nft_Send_Title),
        onBack = { navController.popBackStack() },
        bottomBar = {
            ButtonPrimaryYellow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                title = stringResource(R.string.Send_DialogProceed),
                enabled = uiState.proceedEnabled,
                onClick = {
                    val transactionData = viewModel.buildTransactionData() ?: return@ButtonPrimaryYellow
                    val sendData = SendEvmData(
                        transactionData = transactionData,
                        additionalInfo = SendEvmData.AdditionalInfo.Send(
                            SendEvmData.SendInfo(
                                nftShortMeta = SendEvmData.NftShortMeta(
                                    nftName = "${input.collectionName} #${input.tokenId}",
                                    previewImageUrl = input.imageUrl
                                )
                            )
                        )
                    )
                    navController.slideFromRight(
                        R.id.sendEvmConfirmationFragment,
                        SendEvmConfirmationModule.Input(
                            sendData,
                            R.id.sendNftFragment,
                            R.id.nftCollectionFragment
                        )
                    )
                }
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // NFT 信息摘要
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ComposeAppTheme.colors.lawrence)
                    .padding(12.dp)
            ) {
                if (input.imageUrl != null) {
                    AsyncImage(
                        model = input.imageUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
                VSpacer(0.dp)
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    body_leah(text = "${input.collectionName} #${input.tokenId}")
                    subhead2_grey(text = input.nftTypeName)
                }
            }

            VSpacer(24.dp)

            // 接收地址输入
            HSAddressInput(
                modifier = Modifier.fillMaxWidth(),
                tokenQuery = viewModel.tokenQuery,
                coinCode = viewModel.coinCode,
                onValueChange = viewModel::onAddressChange
            )
        }
    }
}