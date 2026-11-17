package io.horizontalsystems.bankwallet.modules.safe4

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.findNavController
import io.horizontalsystems.walletkit.modules.safe4.Safe4TabContent

fun registerSafe4TabContent() {
    Safe4TabContent.content = {
        Safe4MainTab()
    }
}

@Composable
private fun Safe4MainTab() {
    val viewModel: Safe4ViewModel = viewModel(factory = Safe4Module.Factory())
    // Safe4 still navigates via main_graph fragment destinations; use the
    // NavHost NavController from MainFragment, not a graph-less instance.
    val view = LocalView.current
    val navController = remember(view) { view.findNavController() }
    Safe4Screen(viewModel = viewModel, navController = navController, onClick = { })
}
