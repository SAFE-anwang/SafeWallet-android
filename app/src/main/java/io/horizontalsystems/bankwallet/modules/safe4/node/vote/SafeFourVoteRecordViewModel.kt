package io.horizontalsystems.bankwallet.modules.safe4.node.vote

import android.os.Parcelable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import cash.z.ecc.android.sdk.ext.collectWith
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.HSCaution
import io.horizontalsystems.walletkit.core.ISendEthereumAdapter
import io.horizontalsystems.walletkit.core.ViewModelUiState
import io.horizontalsystems.walletkit.core.adapters.BaseEvmAdapter
import io.horizontalsystems.walletkit.core.managers.ConnectivityManager
import io.horizontalsystems.walletkit.core.subscribeIO
import io.horizontalsystems.walletkit.entities.Wallet
import io.horizontalsystems.walletkit.modules.amount.SendAmountService
import io.horizontalsystems.bankwallet.modules.safe4.node.NodeCovertFactory
import io.horizontalsystems.walletkit.modules.safe4.node.NodeInfo
import io.horizontalsystems.bankwallet.modules.safe4.node.NodeViewItem
import io.horizontalsystems.bankwallet.modules.safe4.node.SafeFourNodeService
import io.horizontalsystems.walletkit.modules.xrate.XRateService
import io.horizontalsystems.marketkit.models.Token
import io.reactivex.disposables.CompositeDisposable
import kotlinx.android.parcel.Parcelize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.BigInteger

class SafeFourVoteRecordViewModel(
    private val service: SafeFourVoteRecordService,
    private val walletAddress: String
) : ViewModelUiState<VoteRecordUiState>() {

    private var voteRecords: List<VoteRecordInfo>? = null

    private val disposables = CompositeDisposable()

    init {

        service.itemsObservable.subscribeIO{
            voteRecords = it
            emitState()
        }
        .let {
            disposables.add(it)
        }
        viewModelScope.launch(Dispatchers.IO) {
            service.load()
        }
    }

    override fun createState() = VoteRecordUiState(
            NodeCovertFactory.covertVoteRecord(voteRecords, walletAddress)
        )


    fun onBottomReached() {
        viewModelScope.launch(Dispatchers.IO) {
            service.loadNext()
        }
    }

}


data class VoteRecordInfo(
        val address: String,
        val lockValue: BigInteger
)

data class VoteRecordView(
        val index: Int,
        val address: String,
        val lockValue: String,
        val isMine: Boolean
)

data class VoteRecordUiState (
        val voteRecords: List<VoteRecordView>? = null
)
