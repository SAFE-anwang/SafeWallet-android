package io.horizontalsystems.bankwallet.modules.safe4.dapp

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import io.horizontalsystems.bankwallet.R
import io.horizontalsystems.walletkit.core.BaseComposeFragment
import io.horizontalsystems.walletkit.core.getInput
import io.horizontalsystems.walletkit.core.slideFromRight

class Safe4DAppRegisterFragment : BaseComposeFragment() {

    @Composable
    override fun GetContent(navController: NavController) {
        val existingDApp = navController.getInput<ManagedDAppItem>()
        val input = Safe4DAppModule.RegisterInput(
            existingDApp = existingDApp,
            walletAddress = ""
        )
        Log.d("Safe4DAppRegisterFragment", "input: $input")

        Safe4DAppRegisterScreen(
            navController = navController,
            viewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                factory = Safe4DAppModule.FactoryRegister(input)
            )
        )
    }

    companion object {
        fun handler(navController: NavController, existingDApp: ManagedDAppItem? = null) {
            navController.slideFromRight(R.id.safe4DAppRegisterFragment, existingDApp)
        }
    }
}
