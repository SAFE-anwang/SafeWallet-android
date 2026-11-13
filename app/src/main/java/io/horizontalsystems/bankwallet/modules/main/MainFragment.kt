package io.horizontalsystems.bankwallet.modules.main

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import io.horizontalsystems.walletkit.core.BaseComposeFragment
import io.horizontalsystems.walletkit.modules.nav3.EntryPage
import io.horizontalsystems.walletkit.modules.nav3.Nav3

/**
 * Fragment host for the Compose Nav3 stack. Keeps the existing XML main_graph
 * start destination while the rest of the app migrates off Fragment Navigation.
 */
class MainFragment : BaseComposeFragment() {

    @Composable
    override fun GetContent(navController: NavController) {
        Nav3(EntryPage)
    }
}