package io.horizontalsystems.bankwallet.modules.safe4

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.findNavController
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.bankwallet.core.bankConfig
import io.horizontalsystems.bankwallet.modules.main.WebViewActivity
import io.horizontalsystems.bankwallet.modules.tg.StartTelegramsService
import io.horizontalsystems.walletkit.core.App
import io.horizontalsystems.walletkit.core.slideFromRight
import io.horizontalsystems.walletkit.modules.dapp.DAppBrowseFragment
import io.horizontalsystems.walletkit.modules.safe4.Safe4TabContent
import io.horizontalsystems.walletkit.ui.helpers.LinkHelper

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
    val context = LocalContext.current
    val navController = remember(view) { view.findNavController() }
    Safe4Screen(
        viewModel = viewModel,
        navController = navController,
        onClick = { url -> openSafe4Link(context, navController, url) },
    )
}

private fun openSafe4Link(context: Context, navController: NavController, url: String) {
    val bankConfig = App.bankConfig
    when (url) {
        bankConfig.appTelegramLink -> {
            val activity = context.findActivity()
            if (activity != null) {
                StartTelegramsService(activity).join(url)
            } else {
                LinkHelper.openTelegram(context, url)
            }
        }
        bankConfig.supportEmail -> {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
        bankConfig.safeBSCPancakeswap,
        bankConfig.safeEthUniswap -> {
            val name = url.removePrefix("https://").removePrefix("http://")
            navController.slideFromRight(
                R.id.dappBrowseFragment,
                DAppBrowseFragment.Input(url, name),
            )
        }
        else -> {
            val name = url.removePrefix("https://").removePrefix("http://")
            context.startActivity(Intent(context, WebViewActivity::class.java).apply {
                putExtra("url", url)
                putExtra("name", name)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            })
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
