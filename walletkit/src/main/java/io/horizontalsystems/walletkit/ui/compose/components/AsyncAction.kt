package io.horizontalsystems.walletkit.ui.compose.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import io.horizontalsystems.walletkit.core.isCoroutineCancellation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Single-flight launcher for button clicks that start a coroutine.
 *
 * [run] disables re-entry until the running block completes, which prevents a
 * same-frame double tap from launching the work twice (the button's `enabled`
 * gate only updates on the next recomposition, so an in-handler guard is still
 * required). Use [inProgress] to drive the button's `enabled`/title.
 *
 * Uses a [SupervisorJob] scope that is cancelled on dispose only when no work is
 * in flight, so navigation away while sending does not surface
 * "StandaloneCoroutine was cancelled" as a user-visible failure.
 */
@Stable
class AsyncAction(private val scope: CoroutineScope) {
    var inProgress by mutableStateOf(false)
        private set

    fun run(block: suspend () -> Unit) {
        if (inProgress) return
        inProgress = true
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                // explicit coroutine cancellation — not a user-facing error
            } catch (e: Throwable) {
                if (!e.isCoroutineCancellation()) {
                    throw e
                }
            } finally {
                inProgress = false
            }
        }
    }
}

class AsyncActionViewModel : ViewModel() {
    private val supervisorJob = SupervisorJob()
    val scope = CoroutineScope(Dispatchers.Main.immediate + supervisorJob)

    internal var action: AsyncAction? = null

    override fun onCleared() {
        if (action?.inProgress != true) {
            supervisorJob.cancel()
        }
    }
}

@Composable
fun rememberAsyncAction(): AsyncAction {
    val vm = viewModel<AsyncActionViewModel>()
    return remember(vm) {
        AsyncAction(vm.scope).also { vm.action = it }
    }
}