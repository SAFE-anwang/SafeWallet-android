package io.horizontalsystems.walletkit.modules.safe4

import androidx.compose.runtime.Composable
import io.horizontalsystems.walletkit.modules.nav3.HSNavigation

/**
 * App-owned Safe4 tab UI is registered here so :walletkit MainPage does not
 * depend on :app. [MainApp] should assign [content] during startup.
 */
object Safe4TabContent {
    var content: (@Composable (HSNavigation) -> Unit)? = null
}

@Composable
fun Safe4Screen(navigation: HSNavigation) {
    val body = Safe4TabContent.content
    if (body != null) {
        body(navigation)
    }
}
