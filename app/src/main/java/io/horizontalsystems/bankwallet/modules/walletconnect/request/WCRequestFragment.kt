package io.horizontalsystems.bankwallet.modules.walletconnect.request

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.DialogFragment
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.walletkit.modules.nav3.BottomSheetSceneStrategy
import io.horizontalsystems.walletkit.modules.nav3.HSNavigation
import io.horizontalsystems.walletkit.modules.nav3.HSPage
import io.horizontalsystems.walletkit.modules.nav3.rememberResultEventBusNavEntryDecorator
import io.horizontalsystems.walletkit.modules.nav3.rememberSharedViewModelStoreNavEntryDecorator
import io.horizontalsystems.walletkit.modules.walletconnect.request.WCRequestSheet
import io.horizontalsystems.walletkit.ui.compose.ComposeAppTheme
import kotlinx.serialization.Serializable

/**
 * Fragment Navigation bridge for WalletConnect request UI.
 *
 * Hosts [WCRequestSheet] in a dialog so it appears above DAppBrowse's WebView.
 * Main Nav3 sheets would otherwise render under the DApp fragment.
 */
class WCRequestFragment : DialogFragment() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_TITLE, R.style.BottomDialog)
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            attributes = attributes.apply {
                dimAmount = 0.5f
                // Keep above WebView surfaces in the DApp browser.
                flags = flags or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
            }
        }
        dialog?.setCanceledOnTouchOutside(false)
    }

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
                    WcRequestNavHost(
                        onFinished = {
                            if (isAdded) {
                                dismissAllowingStateLoss()
                            }
                        }
                    )
                }
            }
        }
    }
}

@Serializable
private data object WcRequestHostRoot : HSPage() {
    @Composable
    override fun GetContent(navigation: HSNavigation) {
        Box(Modifier.fillMaxSize())
    }
}

@Composable
private fun WcRequestNavHost(onFinished: () -> Unit) {
    // Sentinel under the sheet so removeLastOrNull() can pop WCRequestSheet; when only the
    // root remains we dismiss this dialog (HSNavigation refuses to empty the stack).
    val backStack = remember { NavBackStack<HSPage>(WcRequestHostRoot, WCRequestSheet) }
    val hsNavigation = remember { HSNavigation(backStack) }
    val eventBusNavEntryDecorator = rememberResultEventBusNavEntryDecorator<HSPage>()
    val bottomSheetStrategy = remember { BottomSheetSceneStrategy<HSPage>() }

    LaunchedEffect(backStack.size) {
        if (backStack.size <= 1) {
            onFinished()
        }
    }

    NavDisplay(
        modifier = Modifier.fillMaxSize(),
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberSharedViewModelStoreNavEntryDecorator(),
            eventBusNavEntryDecorator,
        ),
        backStack = backStack,
        onBack = {
            if (backStack.size > 1) {
                hsNavigation.removeLastOrNull()
            } else {
                onFinished()
            }
        },
        sceneStrategies = listOf(bottomSheetStrategy),
        entryProvider = { screen ->
            eventBusNavEntryDecorator.setResultKey(screen.resultKey)
            NavEntry(
                key = screen,
                contentKey = screen.contentKey(),
                metadata = screen.getMetadata()
            ) {
                screen.GetContent(hsNavigation)
            }
        }
    )
}