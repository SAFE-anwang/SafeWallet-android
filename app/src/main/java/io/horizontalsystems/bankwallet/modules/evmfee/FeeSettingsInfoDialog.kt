package io.horizontalsystems.bankwallet.modules.evmfee

import android.os.Bundle
import android.os.Parcelable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import io.horizontalsystems.walletkit.ui.compose.components.InfoTextBody
import io.horizontalsystems.walletkit.ui.extensions.BaseComposableBottomSheetFragment
import io.horizontalsystems.walletkit.ui.extensions.BottomSheetHeader
import kotlinx.parcelize.Parcelize

class FeeSettingsInfoDialog : BaseComposableBottomSheetFragment() {

    private val input: Input by lazy {
        requireArguments().getParcelable(INPUT_KEY)!!
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        return ComposeView(requireContext()).apply {
            setContent {
                ComposeAppTheme {
                    FeeSettingsInfoScreen(input.title, input.text) { close() }
                }
            }
        }
    }

    @Parcelize
    data class Input(val title: String, val text: String) : Parcelable

    companion object {
        private const val INPUT_KEY = "input"

        fun newInstance(input: Input): FeeSettingsInfoDialog =
            FeeSettingsInfoDialog().apply {
                arguments = Bundle().apply { putParcelable(INPUT_KEY, input) }
            }
    }
}

@Composable
fun FeeSettingsInfoScreen(title: String?, text: String?, onCloseClick: () -> Unit) {
    BottomSheetHeader(
        iconPainter = painterResource(R.drawable.ic_info_24),
        iconTint = ColorFilter.tint(ComposeAppTheme.colors.grey),
        title = title ?: "",
        onCloseClick = onCloseClick
    ) {
        InfoTextBody(text = text ?: "")
        Spacer(modifier = Modifier.height(52.dp))
    }
}
