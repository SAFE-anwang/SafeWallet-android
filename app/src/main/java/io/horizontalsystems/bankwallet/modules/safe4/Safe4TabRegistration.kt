package io.horizontalsystems.bankwallet.modules.safe4

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.horizontalsystems.walletkit.modules.nav3.HSNavigation
import io.horizontalsystems.walletkit.modules.safe4.Safe4TabContent

fun registerSafe4TabContent() {
    Safe4TabContent.content = { navigation ->
        Safe4MainTab(navigation)
    }
}

@Composable
private fun Safe4MainTab(navigation: HSNavigation) {
    val viewModel: Safe4ViewModel = viewModel(factory = Safe4Module.Factory())
    val context = LocalContext.current
    val navController = remember(context) { NavController(context) }
    Safe4Screen(viewModel = viewModel, navController = navController, onClick = { })
}