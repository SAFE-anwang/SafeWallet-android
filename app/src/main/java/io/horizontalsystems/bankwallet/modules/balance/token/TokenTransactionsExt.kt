package io.horizontalsystems.bankwallet.modules.balance.token

import io.horizontalsystems.walletkit.modules.balance.token.TokenTransactionsService
import io.horizontalsystems.walletkit.modules.transactions.TransactionItem
import io.reactivex.Observable
import kotlinx.coroutines.rx2.asObservable

val TokenTransactionsService.itemsObservable: Observable<List<TransactionItem>>
    get() = itemsFlow.asObservable()
