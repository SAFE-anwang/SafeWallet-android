package io.horizontalsystems.bankwallet.entities

sealed class DataState<out T> {
    data class Success<out T>(val data: T) : DataState<T>()
    data class Error(val error: Throwable) : DataState<Nothing>()
    object Loading : DataState<Nothing>()

    val loading: Boolean
        get() = this is Loading

    val dataOrNull: T?
        get() = (this as? Success)?.data

    val errorOrNull: Throwable?
        get() = (this as? Error)?.error

    val viewState: ViewState?
        get() = when (this) {
            is Error -> ViewState.Error(error)
            is Success -> ViewState.Success
            else -> null
        }
}

fun <T> io.horizontalsystems.walletkit.entities.DataState<T>.toBankWallet(): DataState<T> = when (this) {
    is io.horizontalsystems.walletkit.entities.DataState.Success -> DataState.Success(data)
    is io.horizontalsystems.walletkit.entities.DataState.Error -> DataState.Error(error)
    io.horizontalsystems.walletkit.entities.DataState.Loading -> DataState.Loading
}

fun <T> DataState<T>.toWalletKit(): io.horizontalsystems.walletkit.entities.DataState<T> = when (this) {
    is DataState.Success -> io.horizontalsystems.walletkit.entities.DataState.Success(data)
    is DataState.Error -> io.horizontalsystems.walletkit.entities.DataState.Error(error)
    DataState.Loading -> io.horizontalsystems.walletkit.entities.DataState.Loading
}
